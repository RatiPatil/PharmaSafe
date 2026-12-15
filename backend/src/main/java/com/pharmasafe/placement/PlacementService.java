package com.pharmasafe.placement;

import com.pharmasafe.entity.User;
import com.pharmasafe.repository.UserRepository;
import com.pharmasafe.service.UserAccessService;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly=true)
public class PlacementService {
  private final JdbcTemplate db;
  private final UserRepository users;
  private final PasswordEncoder encoder;
  public PlacementService(JdbcTemplate db,UserRepository users,PasswordEncoder encoder){this.db=db;this.users=users;this.encoder=encoder;}
  record Actor(long id,String role,Long college,Long company,Long student){}
  public record CompanyInput(@NotBlank @Size(max=180) String name,@NotNull @Size(max=500) String website,@NotNull @Size(max=3000) String description){}
  public record AccountInput(@NotBlank @Pattern(regexp="[A-Za-z][A-Za-z0-9._-]{3,63}") String username,@NotBlank @Size(max=128) String fullName,@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(min=12,max=72) String password,@NotBlank String kind,@NotNull @Positive Long scopeId){}
  public record JobInput(@NotBlank @Size(max=160) String title,@NotBlank String domain,@NotBlank @Pattern(regexp="FULL_TIME|INTERNSHIP") String employmentType,@NotBlank @Size(max=160) String location,@NotNull @Size(max=160) String compensation,@NotBlank @Size(max=5000) String description,@NotBlank @Size(max=3000) String requirements,@Min(1) @Max(10000) int vacancies,@NotNull Instant deadline,boolean allColleges,@NotNull @Size(max=100) Set<@Positive Long> collegeIds,@Positive Long companyId){
    public JobInput(String title,String domain,String employmentType,String location,String compensation,String description,String requirements,int vacancies,Instant deadline,boolean allColleges,Set<Long> collegeIds){this(title,domain,employmentType,location,compensation,description,requirements,vacancies,deadline,allColleges,collegeIds,null);}
  }
  public record CollegeJobInput(@NotNull @Positive Long companyId,@NotBlank @Size(max=160) String title,@NotBlank String domain,@NotBlank @Pattern(regexp="FULL_TIME|INTERNSHIP") String employmentType,@NotBlank @Size(max=160) String location,@NotNull @Size(max=160) String compensation,@NotBlank @Size(max=5000) String description,@NotBlank @Size(max=3000) String requirements,@Min(1) @Max(10000) int vacancies,@NotNull Instant deadline){}
  public record ApplyInput(boolean consent,boolean shareTraining,@NotNull @Size(max=2000) String statement){}
  private static final Set<String> DOMAINS=Set.of("ROLE_CASE_PROCESSOR","ROLE_MEDICAL_REVIEWER","ROLE_QUALITY_REVIEWER","ROLE_SAFETY_MANAGER","ROLE_REPORTING_SPECIALIST","ROLE_AUDITOR","ROLE_PV_ANALYST");
  long scalar(String sql,Object...args){return db.queryForObject(sql,Long.class,args);}
  Long id(Map<String,Object> row,String name){return ((Number)row.get(name)).longValue();}
  List<Map<String,Object>> rows(String sql,Object...args){return db.queryForList(sql,args);}
  Map<String,Object> one(String sql,Object...args){var list=rows(sql,args);if(list.isEmpty())throw new AccessDeniedException("Placement scope unavailable");return list.get(0);}
  Actor actor(String name){
    var u=users.findByUsername(name).orElseThrow(()->new AccessDeniedException("Account unavailable"));
    if(!u.isEnabled()||!u.isApproved()||u.isLocked())throw new AccessDeniedException("Account unavailable");
    return switch(u.getRole()){
      case "ROLE_ADMIN" -> new Actor(u.getId(),u.getRole(),null,null,null);
      case "ROLE_PLACEMENT_OFFICER" -> new Actor(u.getId(),u.getRole(),id(one("SELECT p.college_id FROM placement_officers p JOIN edu_colleges c ON c.id=p.college_id WHERE p.user_id=? AND p.active AND c.active",u.getId()),"college_id"),null,null);
      case "ROLE_RECRUITER" -> new Actor(u.getId(),u.getRole(),null,id(one("SELECT p.company_id FROM placement_recruiters p JOIN placement_companies c ON c.id=p.company_id WHERE p.user_id=? AND p.active AND c.status='VERIFIED' AND c.college_owner_id IS NULL",u.getId()),"company_id"),null);
      case "ROLE_STUDENT" -> {var s=one("SELECT s.id,s.college_id FROM edu_students s JOIN edu_colleges c ON c.id=s.college_id WHERE s.user_id=? AND c.active",u.getId());yield new Actor(u.getId(),u.getRole(),id(s,"college_id"),null,id(s,"id"));}
      default -> throw new AccessDeniedException("Placement role required");
    };
  }
  void role(Actor a,String r){if(!a.role.equals(r))throw new AccessDeniedException("Placement permission required");}
  void event(Actor a,String action,long id){db.update("INSERT INTO placement_events(actor_id,action,subject_id) VALUES(?,?,?)",a.id,action,id);}
  public Map<String,Object> overview(String name){
    var a=actor(name);var data=new LinkedHashMap<String,Object>();data.put("role",a.role);data.put("collegeId",a.college);data.put("companyId",a.company);
    data.put("colleges",a.role.equals("ROLE_ADMIN")||a.company!=null?rows("SELECT id,code,name FROM edu_colleges WHERE active ORDER BY name"):a.college==null?List.of():rows("SELECT id,code,name FROM edu_colleges WHERE id=?",a.college));
    data.put("companies",a.role.equals("ROLE_ADMIN")?rows("SELECT id,name,website,description,status,college_owner_id FROM placement_companies ORDER BY id DESC LIMIT 100"):a.company!=null?rows("SELECT id,name,website,description,status,college_owner_id FROM placement_companies WHERE id=?",a.company):a.role.equals("ROLE_PLACEMENT_OFFICER")?rows("SELECT id,name,website,description,status,college_owner_id FROM placement_companies WHERE college_owner_id=? OR EXISTS(SELECT 1 FROM placement_company_colleges cc WHERE cc.company_id=placement_companies.id AND cc.college_id=?) ORDER BY id DESC LIMIT 100",a.college,a.college):List.of());
    String base="SELECT j.id,j.company_id,j.college_owner_id,j.title,j.domain,j.employment_type,j.location,j.compensation,j.description,j.requirements,j.vacancies,j.deadline,j.status,c.name AS company_name FROM placement_jobs j JOIN placement_companies c ON c.id=j.company_id ";
    String scope=" WHERE j.status='OPEN' AND j.deadline>CURRENT_TIMESTAMP AND c.status='VERIFIED' AND (j.all_colleges OR EXISTS(SELECT 1 FROM placement_job_colleges x WHERE x.job_id=j.id AND x.college_id=?))";
    String tail=" ORDER BY j.id DESC LIMIT 100";
    data.put("jobs",a.role.equals("ROLE_ADMIN")?rows(base+tail):a.company!=null?rows(base+" WHERE j.company_id=? AND j.college_owner_id IS NULL"+tail,a.company):a.role.equals("ROLE_PLACEMENT_OFFICER")?rows(base+" WHERE j.college_owner_id=? OR (j.status='OPEN' AND j.deadline>CURRENT_TIMESTAMP AND c.status='VERIFIED' AND (j.all_colleges OR EXISTS(SELECT 1 FROM placement_job_colleges x WHERE x.job_id=j.id AND x.college_id=?)))"+tail,a.college,a.college):rows(base+scope+tail,a.college));
    String apps="SELECT p.id,p.job_id,j.college_owner_id,p.status,p.created_at,p.share_training,j.title,c.name AS company_name,ec.name AS college_name";
    String joins=" FROM placement_applications p JOIN placement_jobs j ON j.id=p.job_id JOIN placement_companies c ON c.id=j.company_id JOIN edu_colleges ec ON ec.id=p.college_id ";
    // Recruiters receive applicant details only while the student has an unwithdrawn application.
    data.put("applications",a.student!=null?rows(apps+joins+"WHERE p.student_id=? ORDER BY p.id DESC LIMIT 100",a.student):
      a.company!=null?rows(apps+",u.full_name AS applicant_name,p.statement"+joins+"JOIN edu_students s ON s.id=p.student_id JOIN users u ON u.id=s.user_id WHERE j.company_id=? AND j.college_owner_id IS NULL AND p.status='APPLIED' ORDER BY p.id DESC LIMIT 100",a.company):
      a.college!=null?rows(apps+",u.full_name AS applicant_name,s.student_code,CASE WHEN j.college_owner_id=p.college_id AND p.status='APPLIED' THEN p.statement END AS statement"+joins+"JOIN edu_students s ON s.id=p.student_id JOIN users u ON u.id=s.user_id WHERE p.college_id=? ORDER BY p.id DESC LIMIT 100",a.college):rows(apps+joins+"ORDER BY p.id DESC LIMIT 100"));
    if(a.student!=null)data.put("passport",rows("SELECT domain,count(*) AS completed FROM edu_tasks WHERE student_id=? AND status='COMPLETED' AND NOT archived GROUP BY domain ORDER BY domain",a.student));
    if(a.company!=null)data.put("sharedTraining",rows("SELECT p.id AS application_id,t.domain,count(*) AS completed FROM placement_applications p JOIN placement_jobs j ON j.id=p.job_id JOIN edu_tasks t ON t.student_id=p.student_id WHERE j.company_id=? AND j.college_owner_id IS NULL AND p.status='APPLIED' AND p.share_training AND t.status='COMPLETED' AND NOT t.archived GROUP BY p.id,t.domain ORDER BY p.id,t.domain",a.company));
    if(a.role.equals("ROLE_ADMIN"))data.put("accounts",rows("SELECT u.id,u.username,u.full_name,u.role,u.enabled,COALESCE(ec.name,c.name) AS scope_name FROM users u LEFT JOIN placement_officers po ON po.user_id=u.id LEFT JOIN edu_colleges ec ON ec.id=po.college_id LEFT JOIN placement_recruiters pr ON pr.user_id=u.id LEFT JOIN placement_companies c ON c.id=pr.company_id WHERE u.role IN ('ROLE_PLACEMENT_OFFICER','ROLE_RECRUITER') ORDER BY u.id DESC LIMIT 100"));
    return data;
  }
  @Transactional public long createCompany(String name,CompanyInput d){var a=actor(name);role(a,"ROLE_ADMIN");if(!d.website.isBlank()&&!d.website.matches("https://[^\\s]+"))throw new IllegalArgumentException("Use an HTTPS website");long id=scalar("INSERT INTO placement_companies(name,website,description,created_by) VALUES(?,?,?,?) RETURNING id",d.name.trim(),d.website.trim(),d.description.trim(),a.id);event(a,"COMPANY_CREATED",id);return id;}
  @Transactional public void verify(String name,long id){var a=actor(name);int updated;if(a.role.equals("ROLE_ADMIN"))updated=db.update("UPDATE placement_companies SET status='VERIFIED',verified_by=?,verified_at=CURRENT_TIMESTAMP WHERE id=? AND college_owner_id IS NULL AND status IN ('PENDING','SUSPENDED')",a.id,id);else{role(a,"ROLE_PLACEMENT_OFFICER");updated=db.update("UPDATE placement_companies SET status='VERIFIED',verified_by=?,verified_at=CURRENT_TIMESTAMP WHERE id=? AND college_owner_id=? AND status IN ('PENDING','SUSPENDED')",a.id,id,a.college);}if(updated!=1)throw new IllegalStateException("Company cannot be verified in this scope");event(a,"COMPANY_VERIFIED",id);}
  @Transactional public long createAccount(String name,AccountInput d){
    var a=actor(name);role(a,"ROLE_ADMIN");boolean officer="OFFICER".equals(d.kind);if(!officer&&!"RECRUITER".equals(d.kind))throw new IllegalArgumentException("Unsupported placement role");
    one(officer?"SELECT id FROM edu_colleges WHERE id=? AND active":"SELECT id FROM placement_companies WHERE id=? AND status='VERIFIED' AND college_owner_id IS NULL",d.scopeId);
    UserAccessService.validatePassword(d.password);String username=d.username.toLowerCase(Locale.ROOT);String email=d.email.toLowerCase(Locale.ROOT);
    if(users.existsByUsername(username)||users.existsByEmailIgnoreCase(email)||users.findStudentLoginName(username).isPresent())throw new ResponseStatusException(HttpStatus.CONFLICT,"Account already exists");
    var u=new User(username,encoder.encode(d.password),officer?"ROLE_PLACEMENT_OFFICER":"ROLE_RECRUITER");u.setFullName(d.fullName.trim());u.setEmail(email);u.setDepartment("Placement");u.setApprovedBy(a.id);u.setApprovedAt(Instant.now());users.saveAndFlush(u);
    db.update(officer?"INSERT INTO placement_officers(user_id,college_id,appointed_by) VALUES(?,?,?)":"INSERT INTO placement_recruiters(user_id,company_id,appointed_by) VALUES(?,?,?)",u.getId(),d.scopeId,a.id);event(a,"ACCOUNT_CREATED",u.getId());return u.getId();
  }
  @Transactional public void disableAccount(String name,long id){
    var a=actor(name);role(a,"ROLE_ADMIN");
    var u=users.findById(id).orElseThrow(()->new AccessDeniedException("Placement account unavailable"));
    if(!Set.of("ROLE_PLACEMENT_OFFICER","ROLE_RECRUITER").contains(u.getRole()))throw new AccessDeniedException("Placement account required");
    if(!u.isEnabled())throw new IllegalStateException("Placement account is already disabled");
    u.setEnabled(false);u.revokeSessions();users.saveAndFlush(u);event(a,"ACCOUNT_DISABLED",id);
  }
  @Transactional public void suspendCompany(String name,long id){
    var a=actor(name);int updated;if(a.role.equals("ROLE_ADMIN"))updated=db.update("UPDATE placement_companies SET status='SUSPENDED' WHERE id=? AND status='VERIFIED'",id);else{role(a,"ROLE_PLACEMENT_OFFICER");updated=db.update("UPDATE placement_companies SET status='SUSPENDED' WHERE id=? AND college_owner_id=? AND status='VERIFIED'",id,a.college);}
    if(updated!=1)throw new IllegalStateException("Company is not verified");
    event(a,"COMPANY_SUSPENDED",id);
  }
  @Transactional public long createCollegeCompany(String name,CompanyInput d){actor(name);throw new AccessDeniedException("Only Super Admin may register companies");}
  @Transactional public long createCollegeJob(String name,CollegeJobInput d){var a=actor(name);role(a,"ROLE_PLACEMENT_OFFICER");
    if(!DOMAINS.contains(d.domain)||!d.deadline.isAfter(Instant.now()))throw new IllegalArgumentException("Select a valid domain and future deadline");
    one("SELECT id FROM placement_companies WHERE id=? AND status='VERIFIED' AND (college_owner_id=? OR EXISTS(SELECT 1 FROM placement_company_colleges cc WHERE cc.company_id=placement_companies.id AND cc.college_id=?))",d.companyId,a.college,a.college);
    long id=scalar("INSERT INTO placement_jobs(company_id,created_by,title,domain,employment_type,location,compensation,description,requirements,vacancies,deadline,all_colleges,college_owner_id) VALUES(?,?,?,?,?,?,?,?,?,?,?,FALSE,?) RETURNING id",d.companyId,a.id,d.title.trim(),d.domain,d.employmentType,d.location.trim(),d.compensation.trim(),d.description.trim(),d.requirements.trim(),d.vacancies,Timestamp.from(d.deadline),a.college);
    db.update("INSERT INTO placement_job_colleges(job_id,college_id) VALUES(?,?)",id,a.college);event(a,"COLLEGE_JOB_PUBLISHED",id);return id;
  }
  @Transactional public long createJob(String name,JobInput d){
    var a=actor(name);boolean admin=a.role.equals("ROLE_ADMIN");if(!admin)role(a,"ROLE_RECRUITER");
    Long company=admin?d.companyId:a.company;
    if(company==null||!admin&&d.companyId!=null&&!company.equals(d.companyId))throw new AccessDeniedException("Choose your authorized company");
    one("SELECT id FROM placement_companies WHERE id=? AND status='VERIFIED' AND college_owner_id IS NULL",company);
    if(!DOMAINS.contains(d.domain)||!d.deadline.isAfter(Instant.now())||d.allColleges&&!d.collegeIds.isEmpty()||!d.allColleges&&d.collegeIds.isEmpty())throw new IllegalArgumentException("Choose a domain, future deadline and valid college scope");
    var assigned=rows("SELECT college_id FROM placement_company_colleges WHERE company_id=?",company).stream().map(r->id(r,"college_id")).collect(java.util.stream.Collectors.toSet());
    Set<Long> colleges=d.allColleges&&!assigned.isEmpty()?assigned:d.collegeIds;
    boolean all=d.allColleges&&assigned.isEmpty();
    if(!assigned.isEmpty()&&!assigned.containsAll(colleges))throw new AccessDeniedException("College is outside the company assignment");
    for(long college:colleges)one("SELECT id FROM edu_colleges WHERE id=? AND active",college);
    long id=scalar("INSERT INTO placement_jobs(company_id,created_by,title,domain,employment_type,location,compensation,description,requirements,vacancies,deadline,all_colleges) VALUES(?,?,?,?,?,?,?,?,?,?,?,?) RETURNING id",company,a.id,d.title.trim(),d.domain,d.employmentType,d.location.trim(),d.compensation.trim(),d.description.trim(),d.requirements.trim(),d.vacancies,Timestamp.from(d.deadline),all);
    for(long college:colleges)db.update("INSERT INTO placement_job_colleges(job_id,college_id) VALUES(?,?)",id,college);event(a,"JOB_PUBLISHED",id);return id;
  }
  @Transactional public void closeJob(String name,long id){var a=actor(name);int updated;if(a.company!=null)updated=db.update("UPDATE placement_jobs SET status='CLOSED' WHERE id=? AND company_id=? AND college_owner_id IS NULL AND status='OPEN'",id,a.company);else{role(a,"ROLE_PLACEMENT_OFFICER");updated=db.update("UPDATE placement_jobs SET status='CLOSED' WHERE id=? AND college_owner_id=? AND status='OPEN'",id,a.college);}if(updated!=1)throw new AccessDeniedException("Job unavailable");event(a,"JOB_CLOSED",id);}
  @Transactional public long apply(String name,long job,ApplyInput d){var a=actor(name);role(a,"ROLE_STUDENT");if(!d.consent)throw new IllegalArgumentException("Explicit application consent required");
    one("SELECT j.id FROM placement_jobs j JOIN placement_companies c ON c.id=j.company_id WHERE j.id=? AND j.status='OPEN' AND j.deadline>CURRENT_TIMESTAMP AND c.status='VERIFIED' AND (j.all_colleges OR EXISTS(SELECT 1 FROM placement_job_colleges pc WHERE pc.job_id=j.id AND pc.college_id=?)) FOR UPDATE OF j",job,a.college);
    if(scalar("SELECT count(*) FROM placement_applications WHERE job_id=? AND student_id=?",job,a.student)>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"An application already exists");
    long id=scalar("INSERT INTO placement_applications(job_id,student_id,college_id,share_training,statement) VALUES(?,?,?,?,?) RETURNING id",job,a.student,a.college,d.shareTraining,d.statement.trim());event(a,"APPLICATION_CREATED",id);db.update("INSERT INTO placement_notifications(recipient_id,category,message) SELECT r.user_id,'APPLICATION','A new candidate application was received.' FROM placement_jobs j JOIN placement_recruiters r ON r.company_id=j.company_id WHERE j.id=? AND r.active AND j.college_owner_id IS NULL",job);db.update("INSERT INTO placement_notifications(recipient_id,category,message) SELECT p.user_id,'APPLICATION','A new college opportunity application was received.' FROM placement_jobs j JOIN placement_officers p ON p.college_id=j.college_owner_id WHERE j.id=? AND p.active",job);return id;
  }
  @Transactional public void withdraw(String name,long id){var a=actor(name);role(a,"ROLE_STUDENT");if(db.update("UPDATE placement_applications SET status='WITHDRAWN',withdrawn_at=CURRENT_TIMESTAMP WHERE id=? AND student_id=? AND status='APPLIED' AND NOT EXISTS(SELECT 1 FROM placement_offers o JOIN placement_offer_responses r ON r.offer_id=o.id WHERE o.application_id=placement_applications.id AND r.decision='ACCEPTED')",id,a.student)!=1)throw new AccessDeniedException("Application unavailable");event(a,"APPLICATION_WITHDRAWN",id);}
}
