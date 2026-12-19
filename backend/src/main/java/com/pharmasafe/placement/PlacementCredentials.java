package com.pharmasafe.placement;
import com.pharmasafe.entity.User;
import com.pharmasafe.repository.UserRepository;
import com.pharmasafe.service.AccessRateLimiter;
import com.pharmasafe.service.UserAccessService;
import java.security.SecureRandom;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
public class PlacementCredentials {
  public static final String AUTHORITY="ROLE_PLACEMENT_STUDENT";
  private final JdbcTemplate db; private final UserRepository users; private final PasswordEncoder encoder; private final AccessRateLimiter rate; private final PlacementService placement;
  private final SecureRandom random=new SecureRandom();
  public PlacementCredentials(JdbcTemplate db,UserRepository users,PasswordEncoder encoder,AccessRateLimiter rate,PlacementService placement){this.db=db;this.users=users;this.encoder=encoder;this.rate=rate;this.placement=placement;}
  public record Login(User user,long revision){}
  @Transactional(noRollbackFor=BadCredentialsException.class)
  public Login authenticate(String login,String password,String ip){
    String identifier=login.trim().toUpperCase(Locale.ROOT);
    rate.check("placement-login:"+UserAccessService.hash(ip),40);
    rate.check("placement-login-id:"+UserAccessService.hash(identifier),12);
    var rows=db.queryForList("SELECT p.student_id,p.password_hash,p.revision,p.active,p.failed_attempts,u.username,u.enabled,u.account_status,u.locked,c.active AS college_active FROM placement_student_credentials p JOIN edu_students s ON s.id=p.student_id JOIN users u ON u.id=s.user_id JOIN edu_colleges c ON c.id=p.college_id WHERE p.login_id=? FOR UPDATE OF p",identifier);
    if(rows.isEmpty()){encoder.matches(password,"$2a$10$7EqJtq98hPqEX7fNZaFWoO.6VupF1Hk/uYt1l585e1p9/5k6X.fS2");throw new BadCredentialsException("Invalid placement credentials");}
    var r=rows.get(0);long student=((Number)r.get("student_id")).longValue();
    boolean valid=Boolean.TRUE.equals(r.get("active"))&&Boolean.TRUE.equals(r.get("enabled"))&&Boolean.TRUE.equals(r.get("college_active"))&&"APPROVED".equals(r.get("account_status"))&&!Boolean.TRUE.equals(r.get("locked"))&&((Number)r.get("failed_attempts")).intValue()<3;
    boolean matches=encoder.matches(password,(String)r.get("password_hash"));
    if(!valid||!matches){if(valid)db.update("UPDATE placement_student_credentials SET failed_attempts=LEAST(3,failed_attempts+1) WHERE student_id=?",student);throw new BadCredentialsException("Invalid or inactive placement credentials. Contact your placement officer.");}
    db.update("UPDATE placement_student_credentials SET failed_attempts=0 WHERE student_id=?",student);
    return new Login(users.findByUsername((String)r.get("username")).orElseThrow(()->new BadCredentialsException("Invalid placement credentials")),((Number)r.get("revision")).longValue());
  }
  @Transactional(readOnly=true)
  public boolean sessionValid(long userId,long revision){return db.queryForObject("SELECT count(*) FROM placement_student_credentials p JOIN edu_students s ON s.id=p.student_id JOIN edu_colleges c ON c.id=p.college_id WHERE s.user_id=? AND p.revision=? AND p.active AND p.failed_attempts<3 AND c.active",Long.class,userId,revision)>0;}
  private PlacementService.Actor issuer(String name){
    var u=users.findByUsername(name).orElseThrow(()->new AccessDeniedException("Account unavailable"));
    if(!u.isEnabled()||!u.isApproved()||u.isLocked())throw new AccessDeniedException("Account unavailable");
    if("ROLE_COLLEGE_ADMIN".equals(u.getRole())){
      var scope=placement.one("SELECT a.college_id FROM edu_college_admins a JOIN edu_colleges c ON c.id=a.college_id WHERE a.user_id=? AND a.active AND c.active",u.getId());
      return new PlacementService.Actor(u.getId(),u.getRole(),placement.id(scope,"college_id"),null,null);
    }
    var a=placement.actor(name);placement.role(a,"ROLE_PLACEMENT_OFFICER");return a;
  }
  @Transactional(readOnly=true)
  public List<Map<String,Object>> issuanceDirectory(String name,String search,int page){
    var a=issuer(name);String term="%"+search.trim().toLowerCase(Locale.ROOT)+"%";
    return placement.rows("SELECT s.id,s.student_code,u.full_name,p.login_id,p.active,p.failed_attempts,(u.enabled AND u.account_status='APPROVED' AND NOT u.locked) AS eligible FROM edu_students s JOIN users u ON u.id=s.user_id WHERE s.college_id=? AND (lower(s.student_code) LIKE ? OR lower(COALESCE(u.full_name,'')) LIKE ?) ORDER BY s.id LIMIT 50 OFFSET ?",a.college(),term,term,Math.max(0,Math.min(page,10000))*50);
  }
  @Transactional
  public Map<String,Object> issue(String name,long student){
    var a=placement.actor(name);placement.role(a,"ROLE_PLACEMENT_OFFICER");return issueOne(a,student,true);
  }
  private Map<String,Object> issueOne(PlacementService.Actor a,long student,boolean resetExisting){
    var row=placement.one("SELECT s.student_code,u.full_name,c.name AS college_name FROM edu_students s JOIN users u ON u.id=s.user_id JOIN edu_colleges c ON c.id=s.college_id WHERE s.id=? AND s.college_id=? AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked AND c.active FOR UPDATE OF s",student,a.college());
    if(!resetExisting&&placement.scalar("SELECT count(*) FROM placement_student_credentials WHERE student_id=?",student)>0)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"A selected student already has placement credentials. Use explicit reset to issue a replacement.");
    String login="CAREER-"+row.get("student_code");byte[] bytes=new byte[18];random.nextBytes(bytes);String password="P!"+Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    db.update("INSERT INTO placement_student_credentials(student_id,college_id,login_id,password_hash,issued_by) VALUES(?,?,?,?,?) ON CONFLICT(student_id) DO UPDATE SET password_hash=EXCLUDED.password_hash,active=TRUE,revision=placement_student_credentials.revision+1,failed_attempts=0,issued_by=EXCLUDED.issued_by,issued_at=CURRENT_TIMESTAMP",student,a.college(),login,encoder.encode(password),a.id());
    placement.event(a,"STUDENT_PLACEMENT_CREDENTIAL_ISSUED",student);
    return Map.of("loginId",login,"initialPassword",password,"studentName",Objects.toString(row.get("full_name"),row.get("student_code").toString()),"studentCode",row.get("student_code"),"collegeName",row.get("college_name"));
  }
  @Transactional(rollbackFor=java.io.IOException.class)
  public byte[] issuePdf(String name,List<Long> ids,boolean resetExisting) throws java.io.IOException{
    var a=issuer(name);
    if(ids==null||ids.isEmpty()||ids.size()>5000||ids.stream().anyMatch(id->id==null||id<=0)||new HashSet<>(ids).size()!=ids.size())throw new IllegalArgumentException("Select 1 to 5000 distinct students");
    if(resetExisting&&ids.size()!=1)throw new IllegalArgumentException("Password recovery is individual only");
    // Stable lock order avoids concurrent batch deadlocks; any invalid row rolls back the entire batch.
    var receipts=new ArrayList<Map<String,Object>>();
    for(long id:ids.stream().sorted().toList())receipts.add(issueOne(a,id,resetExisting));
    return PlacementCredentialPdf.render(receipts);
  }
  @Transactional(rollbackFor=java.io.IOException.class)
  public byte[] issueAllPdf(String name) throws java.io.IOException{
    var a=issuer(name);
    // Serialize whole-college batches with each other. Per-student locks also protect selected issuance.
    placement.one("SELECT id FROM edu_colleges WHERE id=? AND active FOR UPDATE",a.college());
    var ids=placement.rows("SELECT s.id FROM edu_students s JOIN users u ON u.id=s.user_id WHERE s.college_id=? AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked AND NOT EXISTS(SELECT 1 FROM placement_student_credentials p WHERE p.student_id=s.id) ORDER BY s.id",a.college());
    if(ids.isEmpty())throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"No eligible students without placement credentials");
    var receipts=new ArrayList<Map<String,Object>>();
    for(var row:ids){long id=placement.id(row,"id");placement.one("SELECT id FROM edu_students WHERE id=? AND college_id=? FOR UPDATE",id,a.college());if(placement.scalar("SELECT count(*) FROM placement_student_credentials WHERE student_id=?",id)==0)receipts.add(issueOne(a,id,false));}
    if(receipts.isEmpty())throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"No new credentials to issue");
    return PlacementCredentialPdf.renderRegister(receipts);
  }
  @Transactional public void revoke(String name,long student){var a=placement.actor(name);placement.role(a,"ROLE_PLACEMENT_OFFICER");if(db.update("UPDATE placement_student_credentials SET active=FALSE,revision=revision+1,issued_by=? WHERE student_id=? AND college_id=? AND active",a.id(),student,a.college())!=1)throw new AccessDeniedException("Credential unavailable");placement.event(a,"STUDENT_PLACEMENT_CREDENTIAL_REVOKED",student);}
  @Transactional(readOnly=true) public List<Map<String,Object>> directory(String name,String search,int page){
    var a=placement.actor(name);placement.role(a,"ROLE_PLACEMENT_OFFICER");String term="%"+search.trim().toLowerCase(Locale.ROOT)+"%";
    return db.queryForList("SELECT s.id,s.student_code,u.full_name,cp.qualification,cp.graduation_year,cp.target_domain,u.username AS login_id,(u.enabled AND u.account_status='APPROVED' AND NOT u.locked) AS active,u.failed_login_attempts AS failed_attempts, (SELECT count(*) FROM placement_applications x WHERE x.student_id=s.id AND x.status='APPLIED') AS applications,(SELECT count(*) FROM placement_offers o JOIN placement_applications x ON x.id=o.application_id WHERE x.student_id=s.id) AS offers,(SELECT count(*) FROM placement_outcomes x JOIN placement_outcome_verifications v ON v.outcome_id=x.id JOIN placement_offers o ON o.id=x.offer_id JOIN placement_applications ap ON ap.id=o.application_id WHERE ap.student_id=s.id AND x.event_type='JOINED') AS verified_joined FROM edu_students s JOIN users u ON u.id=s.user_id LEFT JOIN edu_student_career_profiles cp ON cp.student_id=s.id LEFT JOIN placement_student_credentials p ON p.student_id=s.id WHERE s.college_id=? AND (lower(s.student_code) LIKE ? OR lower(COALESCE(u.full_name,'')) LIKE ?) ORDER BY s.id LIMIT 50 OFFSET ?",a.college(),term,term,Math.max(0,Math.min(page,10000))*50);
  }
  @Transactional(readOnly=true) public Map<String,Object> student(String name,long id){
    var a=placement.actor(name);placement.role(a,"ROLE_PLACEMENT_OFFICER");var profile=placement.one("SELECT s.student_code,u.full_name,cp.qualification,cp.graduation_year,cp.target_domain FROM edu_students s JOIN users u ON u.id=s.user_id LEFT JOIN edu_student_career_profiles cp ON cp.student_id=s.id WHERE s.id=? AND s.college_id=?",id,a.college());
    var result=new LinkedHashMap<String,Object>();result.put("profile",profile);
    result.put("training",placement.rows("SELECT domain,count(*) AS completed FROM edu_tasks WHERE student_id=? AND status='COMPLETED' AND NOT archived GROUP BY domain",id));
    result.put("applications",placement.rows("SELECT a.id,j.title,c.name AS company_name,a.status,a.created_at,COALESCE((SELECT stage FROM placement_stage_events e WHERE e.application_id=a.id ORDER BY e.id DESC LIMIT 1),'APPLIED') AS stage,(SELECT count(*) FROM placement_assessments q WHERE q.application_id=a.id) AS assessments,(SELECT count(*) FROM placement_interviews q WHERE q.application_id=a.id) AS interviews,(SELECT count(*) FROM placement_offers q WHERE q.application_id=a.id) AS offers,(SELECT count(*) FROM placement_outcomes x JOIN placement_offer_responses r ON r.offer_id=x.offer_id JOIN placement_offers o ON o.id=r.offer_id JOIN placement_outcome_verifications v ON v.outcome_id=x.id WHERE o.application_id=a.id AND x.event_type='JOINED') AS verified_joined FROM placement_applications a JOIN placement_jobs j ON j.id=a.job_id JOIN placement_companies c ON c.id=j.company_id WHERE a.student_id=? AND a.college_id=? ORDER BY a.id DESC LIMIT 100",id,a.college()));return result;
  }
}
