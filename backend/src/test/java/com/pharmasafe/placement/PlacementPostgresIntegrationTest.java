package com.pharmasafe.placement;

import com.pharmasafe.entity.User;
import com.pharmasafe.repository.UserRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="PLACEMENT_PG_TEST",matches="true")
class PlacementPostgresIntegrationTest {
  JdbcTemplate db;TransactionTemplate tx;UserRepository users;PlacementService base;PlacementWorkflowService workflow;
  private long id(String sql,Object...args){return db.queryForObject(sql,Long.class,args);}
  private <T> T transaction(Supplier<T> action){return tx.execute(s->action.get());}
  private void write(Runnable action){tx.executeWithoutResult(s->action.run());}
  private long user(String name,String role){
    long id=id("INSERT INTO users(username,password_hash,role,full_name) VALUES(?,?,?,?) RETURNING id",name,"synthetic",role,name);
    var u=new User(name,"synthetic",role);u.setId(id);u.setFullName(name);when(users.findByUsername(name)).thenReturn(Optional.of(u));return id;
  }
  private long college(String code){return id("INSERT INTO edu_colleges(code,name,active,created_at) VALUES(?,?,TRUE,CURRENT_TIMESTAMP) RETURNING id",code,code);}
  private long student(long user,long college,String code,String hash){
    return transaction(()->{
      long r=id("INSERT INTO edu_student_id_reservations(college_id,token_hash,expires_at,student_code) VALUES(?,?,CURRENT_TIMESTAMP+INTERVAL '1 hour',?) RETURNING id",college,hash,code);
      long s=id("INSERT INTO edu_students(user_id,college_id,reservation_id,student_code,created_at) VALUES(?,?,?,?,CURRENT_TIMESTAMP) RETURNING id",user,college,r,code);
      db.update("INSERT INTO edu_student_domains(student_id,domain,status,requested_at) SELECT ?,domain,'PENDING',CURRENT_TIMESTAMP FROM (SELECT DISTINCT domain FROM edu_domain_stages) x",s);return s;
    });
  }
  @Test void completeLifecycleAndTenantIsolation() throws Exception {
    var ds=new DriverManagerDataSource("jdbc:postgresql://localhost:5432/pharmasafe_placement_test","postgres","placement-ci-only");
    Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();
    db=new JdbcTemplate(ds);tx=new TransactionTemplate(new DataSourceTransactionManager(ds));users=mock(UserRepository.class);
    base=new PlacementService(db,users,mock(PasswordEncoder.class));workflow=new PlacementWorkflowService(base,db);
    long admin=user("placement-test-root","ROLE_ADMIN"),officer=user("placement-test-tpo","ROLE_PLACEMENT_OFFICER"),otherOfficer=user("placement-test-other-tpo","ROLE_PLACEMENT_OFFICER"),recruiter=user("placement-test-recruiter","ROLE_RECRUITER"),otherRecruiter=user("placement-test-other-recruiter","ROLE_RECRUITER");
    long su=user("placement-test-student","ROLE_STUDENT"),otherSu=user("placement-test-other-student","ROLE_STUDENT");
    long ca=college("LIFE-A"),cb=college("LIFE-B");student(su,ca,"LIFE-A-0001","a".repeat(64));student(otherSu,cb,"LIFE-B-0001","b".repeat(64));
    long company=transaction(()->base.createCompany("placement-test-root",new PlacementService.CompanyInput("Synthetic lifecycle employer","","")));
    long otherCompany=transaction(()->base.createCompany("placement-test-root",new PlacementService.CompanyInput("Synthetic other employer","","")));
    write(()->{base.verify("placement-test-root",company);base.verify("placement-test-root",otherCompany);});
    db.update("INSERT INTO placement_officers(user_id,college_id,appointed_by) VALUES(?,?,?),(?,?,?)",officer,ca,admin,otherOfficer,cb,admin);
    db.update("INSERT INTO placement_recruiters(user_id,company_id,appointed_by) VALUES(?,?,?),(?,?,?)",recruiter,company,admin,otherRecruiter,otherCompany,admin);
    long localAdmin=user("placement-test-college-admin","ROLE_COLLEGE_ADMIN");
    db.update("INSERT INTO edu_college_admins(user_id,college_id,active,assigned_at) VALUES(?,?,TRUE,CURRENT_TIMESTAMP)",localAdmin,ca);
    var registryAccess=mock(com.pharmasafe.education.EducationAccess.class);when(registryAccess.enabled(any(User.class))).thenReturn(true);
    var registry=new CompanyRegistryController(base,db,users,registryAccess);
    var rootAuth=new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("placement-test-root",null);
    var collegeAuth=new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("placement-test-college-admin",null);
    var studentAuth=new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("placement-test-student",null);
    var registration=new CompanyRegistryController.Input("Registered company","Pune","HR Contact","hr@example.test","+919876543210","https://example.test","Company profile","Recruitment requirements","Eligibility","Hiring details",Set.of(ca),Set.of("ROLE_PV_ANALYST"));
    long registered=transaction(()->registry.create(rootAuth,registration).get("id"));
    assertEquals(1,registry.list(collegeAuth).size());
    assertEquals("HR Contact",registry.list(collegeAuth).get(0).get("hr_name"));
    assertThrows(AccessDeniedException.class,()->registry.list(studentAuth));
    assertThrows(AccessDeniedException.class,()->registry.create(collegeAuth,registration));
    try(var pdf=org.apache.pdfbox.Loader.loadPDF(registry.pdf(rootAuth,new CompanyRegistryController.Export(Set.of(registered),false)).getBody())){
      assertTrue(new org.apache.pdfbox.text.PDFTextStripper().getText(pdf).contains("Registered company"));
    }
    long studentId=id("SELECT id FROM edu_students WHERE user_id=?",su),otherId=id("SELECT id FROM edu_students WHERE user_id=?",otherSu);
    long extraUser=user("placement-test-extra-student","ROLE_STUDENT"),extraId=student(extraUser,ca,"LIFE-A-0002","c".repeat(64));
    var credentials=new PlacementCredentials(db,users,new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(),mock(com.pharmasafe.service.AccessRateLimiter.class),base);
    assertEquals(2,credentials.issuanceDirectory("placement-test-college-admin","",0).size());
    assertThrows(AccessDeniedException.class,()->transaction(()->{try{return credentials.issuePdf("placement-test-college-admin",List.of(studentId,otherId),false);}catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}}));
    assertEquals(0L,id("SELECT count(*) FROM placement_student_credentials"));
    byte[] packet=transaction(()->{try{return credentials.issuePdf("placement-test-college-admin",List.of(studentId,extraId),false);}catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}});
    try(var pdf=org.apache.pdfbox.Loader.loadPDF(packet)){
      assertEquals(1,pdf.getNumberOfPages());var reader=new org.apache.pdfbox.text.PDFTextStripper();reader.setStartPage(1);reader.setEndPage(1);
      String first=reader.getText(pdf);assertTrue(first.contains("CAREER-LIFE-A-0001"));assertTrue(first.contains("placement-test-student"));assertTrue(first.contains("CAREER-LIFE-A-0002"));assertTrue(first.contains("Student name"));assertTrue(first.contains("College name"));assertFalse(first.contains("CAREER-LIFE-B-0001"));
      String password=java.util.regex.Pattern.compile("P![A-Za-z0-9_-]{24}").matcher(first).results().findFirst().orElseThrow().group();
      var login=transaction(()->credentials.authenticate("CAREER-LIFE-A-0001",password,"127.0.0.1"));assertEquals(su,login.user().getId().longValue());
      assertTrue(credentials.sessionValid(su,login.revision()));
      assertThrows(org.springframework.web.server.ResponseStatusException.class,()->transaction(()->{try{return credentials.issuePdf("placement-test-college-admin",List.of(studentId),false);}catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}}));
      transaction(()->{try{return credentials.issuePdf("placement-test-college-admin",List.of(studentId),true);}catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}});
      assertFalse(credentials.sessionValid(su,login.revision()));
    }
    assertThrows(org.springframework.web.server.ResponseStatusException.class,()->transaction(()->{try{return credentials.issueAllPdf("placement-test-college-admin");}catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}}));
    long newUser=user("placement-test-new-student","ROLE_STUDENT");student(newUser,ca,"LIFE-A-0003","d".repeat(64));
    byte[] allPacket=transaction(()->{try{return credentials.issueAllPdf("placement-test-college-admin");}catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}});
    try(var pdf=org.apache.pdfbox.Loader.loadPDF(allPacket)){var text=new org.apache.pdfbox.text.PDFTextStripper().getText(pdf);assertTrue(text.contains("CAREER-LIFE-A-0003"));assertFalse(text.contains("CAREER-LIFE-A-0001"));assertFalse(text.contains("CAREER-LIFE-B-0001"));}
    Instant tomorrow=Instant.now().plusSeconds(86400),later=tomorrow.plusSeconds(86400);
    long job=transaction(()->base.createJob("placement-test-recruiter",new PlacementService.JobInput("PV internship","ROLE_PV_ANALYST","INTERNSHIP","Pune","Training stipend","Synthetic role","Pharmacy study",2,later,false,Set.of(ca))));
    assertThrows(AccessDeniedException.class,()->transaction(()->base.apply("placement-test-other-student",job,new PlacementService.ApplyInput(true,false,""))));
    long app=transaction(()->base.apply("placement-test-student",job,new PlacementService.ApplyInput(true,true,"Synthetic application")));
    assertThrows(AccessDeniedException.class,()->transaction(()->workflow.stage("placement-test-other-recruiter",app,new PlacementWorkflowService.Stage("SCREENING","Unauthorized"))));
    long adminDrive=transaction(()->workflow.createDrive("placement-test-root",new PlacementWorkflowService.Drive(job,"Admin campus event","CAMPUS",tomorrow,later,"Campus","Instructions",Set.of(ca))));
    assertTrue(adminDrive>0);
    long drive=transaction(()->workflow.createDrive("placement-test-recruiter",new PlacementWorkflowService.Drive(job,"Campus event","CAMPUS",tomorrow,later,"Campus","Instructions",Set.of(ca))));
    assertThrows(AccessDeniedException.class,()->write(()->workflow.decideDrive("placement-test-other-tpo",drive,new PlacementWorkflowService.Decision("CONFIRMED"))));
    write(()->workflow.decideDrive("placement-test-tpo",drive,new PlacementWorkflowService.Decision("CONFIRMED")));
    transaction(()->workflow.stage("placement-test-recruiter",app,new PlacementWorkflowService.Stage("SCREENING","Human review")));
    long assessment=transaction(()->workflow.assessment("placement-test-recruiter",app,new PlacementWorkflowService.Assessment("Practical","Explain source evidence",tomorrow)));
    assertThrows(AccessDeniedException.class,()->write(()->workflow.answer("placement-test-other-student",assessment,new PlacementWorkflowService.Response("Unauthorized"))));
    write(()->workflow.answer("placement-test-student",assessment,new PlacementWorkflowService.Response("Synthetic evidence")));
    write(()->workflow.reviewAssessment("placement-test-recruiter",assessment,new PlacementWorkflowService.Verification("Human feedback")));
    long interview=transaction(()->workflow.interview("placement-test-recruiter",app,new PlacementWorkflowService.Interview("Technical",tomorrow,30,"ONLINE","https://example.test/meeting","Synthetic")));
    write(()->workflow.interviewAction("placement-test-student",interview,new PlacementWorkflowService.InterviewAction("CONFIRMED","")));
    long resume=transaction(()->workflow.resume("placement-test-student",new PlacementWorkflowService.Resume("Pharmacy student","Summary","Education","Skills","Projects","")));
    assertThrows(AccessDeniedException.class,()->workflow.resumeData("placement-test-recruiter",resume));
    write(()->workflow.share("placement-test-student",app,new PlacementWorkflowService.Share(resume)));
    assertEquals("Pharmacy student",workflow.resumeData("placement-test-recruiter",resume).get("headline"));
    assertThrows(AccessDeniedException.class,()->workflow.resumeData("placement-test-other-recruiter",resume));
    assertTrue(new String(PlacementPdf.render("resume",workflow.resumeData("placement-test-student",resume)),0,4).startsWith("%PDF"));
    write(()->workflow.revoke("placement-test-student",app));
    assertThrows(AccessDeniedException.class,()->workflow.resumeData("placement-test-recruiter",resume));
    long offer=transaction(()->workflow.offer("placement-test-recruiter",app,new PlacementWorkflowService.Offer("Intern","Training stipend","Pune","Synthetic terms",tomorrow,LocalDate.now(ZoneOffset.UTC).plusDays(3))));
    write(()->workflow.respondOffer("placement-test-student",offer,new PlacementWorkflowService.Decision("ACCEPTED")));
    long outcome=transaction(()->workflow.outcome("placement-test-student",offer,new PlacementWorkflowService.Outcome("JOINED",LocalDate.now(),"Synthetic joining")));
    assertThrows(AccessDeniedException.class,()->write(()->workflow.verifyOutcome("placement-test-other-tpo",outcome,new PlacementWorkflowService.Verification("Unauthorized"))));
    write(()->workflow.verifyOutcome("placement-test-tpo",outcome,new PlacementWorkflowService.Verification("Verified synthetic record")));
    transaction(()->workflow.outcome("placement-test-student",offer,new PlacementWorkflowService.Outcome("INTERNSHIP_COMPLETED",LocalDate.now(),"Synthetic completion")));
    write(()->workflow.saveJob("placement-test-student",job));
    var view=workflow.overview("placement-test-student");
    for(String key:List.of("drives","stages","assessments","interviews","offers","outcomes","resumes","shares","savedJobs","notifications"))assertFalse(((List<?>)view.get(key)).isEmpty(),key);
    assertTrue(((List<?>)view.get("reports")).isEmpty());
    assertEquals(Set.of("offers"),workflow.overview("placement-test-student","offers").keySet());
    assertEquals(Set.of("offers","outcomes"),workflow.overview("placement-test-student","outcomes").keySet());
    assertFalse(((List<?>)workflow.overview("placement-test-tpo").get("reports")).isEmpty());
    var other=workflow.overview("placement-test-other-recruiter");for(String key:List.of("stages","assessments","interviews","offers","outcomes","shares"))assertTrue(((List<?>)other.get(key)).isEmpty(),key);
    assertTrue(((List<?>)workflow.overview("placement-test-other-tpo").get("reports")).isEmpty());
    assertThrows(AccessDeniedException.class,()->workflow.offerData("placement-test-other-recruiter",offer));
  }
}
