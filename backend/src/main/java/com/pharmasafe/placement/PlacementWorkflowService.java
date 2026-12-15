package com.pharmasafe.placement;

import jakarta.validation.constraints.*;
import java.time.*;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true)
public class PlacementWorkflowService {
  private final PlacementService p;
  private final JdbcTemplate db;
  public PlacementWorkflowService(PlacementService p,JdbcTemplate db){this.p=p;this.db=db;}
  public record Drive(@Positive long jobId,@NotBlank @Size(max=160) String title,@Pattern(regexp="CAMPUS|POOLED|VIRTUAL|WALK_IN") @NotNull String mode,@NotNull Instant startsAt,@NotNull Instant endsAt,@NotBlank @Size(max=500) String venue,@NotNull @Size(max=3000) String instructions,@NotEmpty @Size(max=100) Set<@Positive Long> collegeIds){}
  public record Decision(@NotBlank @Size(max=24) String decision){}
  public record Stage(@NotBlank @Pattern(regexp="SCREENING|ASSESSMENT|INTERVIEW|SHORTLISTED|REJECTED") String stage,@NotBlank @Size(max=2000) String note){}
  public record Assessment(@NotBlank @Size(max=160) String title,@NotBlank @Size(max=5000) String instructions,@NotNull Instant deadline){}
  public record Response(@NotBlank @Size(max=10000) String response){}
  public record Interview(@NotBlank @Size(max=100) String roundName,@NotNull Instant startsAt,@Min(10) @Max(240) int durationMinutes,@NotNull @Pattern(regexp="ONLINE|ONSITE") String mode,@NotBlank @Size(max=500) String venue,@NotNull @Size(max=2000) String instructions){}
  public record InterviewAction(@NotBlank @Pattern(regexp="CONFIRMED|DECLINED|CANCELLED|COMPLETED") String action,@NotNull @Size(max=1000) String note){}
  public record Offer(@NotBlank @Size(max=160) String roleTitle,@NotBlank @Size(max=160) String compensation,@NotBlank @Size(max=160) String location,@NotBlank @Size(max=5000) String terms,@NotNull Instant responseDeadline,@NotNull LocalDate expectedJoining){}
  public record Outcome(@NotBlank @Pattern(regexp="JOINED|INTERNSHIP_COMPLETED|EMPLOYMENT_ENDED") String eventType,@NotNull LocalDate eventDate,@NotNull @Size(max=2000) String note){}
  public record Verification(@NotBlank @Size(max=2000) String note){}
  public record Resume(@NotBlank @Size(max=160) String headline,@NotNull @Size(max=2000) String summary,@NotBlank @Size(max=3000) String education,@NotBlank @Size(max=3000) String skills,@NotNull @Size(max=4000) String experience,@NotNull @Size(max=500) String contact){}
  public record Share(@Positive long resumeId){}
  private static final String JOINS=" JOIN placement_applications a ON a.id=";
  private static final String JOB=" JOIN placement_jobs j ON j.id=a.job_id JOIN placement_companies c ON c.id=j.company_id JOIN edu_colleges ec ON ec.id=a.college_id ";
  private record Scope(String sql,Object[] args){}
  private Scope scope(PlacementService.Actor a){
    if(a.student()!=null)return new Scope("a.student_id=?",new Object[]{a.student()});
    if(a.company()!=null)return new Scope("j.company_id=? AND j.college_owner_id IS NULL AND a.status='APPLIED'",new Object[]{a.company()});
    if(a.college()!=null)return new Scope("a.college_id=?",new Object[]{a.college()});
    return new Scope("1=1",new Object[]{});
  }
  private List<Map<String,Object>> scoped(PlacementService.Actor actor,String sql,String order){
    var s=scope(actor);return p.rows(sql+" WHERE "+s.sql+" ORDER BY "+order+" LIMIT 100",s.args);
  }
  private boolean privateDetails(PlacementService.Actor a){return a.student()!=null||a.company()!=null;}
  private void activeApp(PlacementService.Actor a,long app){
    if(a.company()!=null)p.one("SELECT a.id FROM placement_applications a JOIN placement_jobs j ON j.id=a.job_id WHERE a.id=? AND j.company_id=? AND j.college_owner_id IS NULL AND a.status='APPLIED' FOR UPDATE OF a",app,a.company());
    else if(a.role().equals("ROLE_PLACEMENT_OFFICER"))p.one("SELECT a.id FROM placement_applications a JOIN placement_jobs j ON j.id=a.job_id WHERE a.id=? AND j.college_owner_id=? AND a.college_id=? AND a.status='APPLIED' FOR UPDATE OF a",app,a.college(),a.college());
    else if(a.student()!=null)p.one("SELECT id FROM placement_applications WHERE id=? AND student_id=? AND status='APPLIED' FOR UPDATE",app,a.student());
    else throw new AccessDeniedException("Active applicant or company required");
  }
  private void publisher(PlacementService.Actor a){if(a.company()==null&&!a.role().equals("ROLE_PLACEMENT_OFFICER"))throw new AccessDeniedException("Owning placement publisher required");}
  private boolean officer(PlacementService.Actor a){return a.role().equals("ROLE_PLACEMENT_OFFICER");}
  private String privateField(PlacementService.Actor a,String column,String alias){return privateDetails(a)?","+column+" AS "+alias:officer(a)?",CASE WHEN j.college_owner_id=a.college_id AND a.status='APPLIED' THEN "+column+" END AS "+alias:"";}
  private long linked(PlacementService.Actor a,String sql,long id){
    long app=p.id(p.one(sql,id),"application_id");activeApp(a,app);return app;
  }
  private void future(Instant time){if(!time.isAfter(Instant.now()))throw new IllegalArgumentException("Choose a future date and time");}
  private void https(String mode,String venue){if(Set.of("VIRTUAL","ONLINE").contains(mode)&&!venue.matches("https://[^\\s]+"))throw new IllegalArgumentException("Online venue must be an HTTPS link");}
  private Timestamp ts(Instant time){return Timestamp.from(time);}
  private void noRejected(long app){
    if(p.scalar("SELECT count(*) FROM placement_stage_events WHERE application_id=? AND stage='REJECTED'",app)>0)throw new IllegalStateException("Recruitment has been closed for this application");
  }
  public Map<String,Object> overview(String name){
    return overview(name,null);
  }

  public Map<String,Object> overview(String name,String section){
    Set<String> fields = section==null ? null : switch(section){
      case "drives" -> Set.of("drives");
      case "stages" -> Set.of("stages");
      case "assessments" -> Set.of("assessments","stages");
      case "interviews" -> Set.of("interviews","stages");
      case "offers" -> Set.of("offers");
      case "outcomes" -> Set.of("offers","outcomes");
      case "resumes" -> Set.of("careerProfile","resumes","shares");
      case "saved" -> Set.of("savedJobs");
      case "reports" -> Set.of("reports");
      case "activity" -> Set.of("notifications","drives","assessments","interviews","offers","stages","shares");
      default -> throw new IllegalArgumentException("Unknown placement section");
    };
    var a=p.actor(name);boolean detail=privateDetails(a);var result=new LinkedHashMap<String,Object>();
    String drive="SELECT d.id,d.job_id,d.title,d.mode,d.starts_at,d.ends_at,c.name AS company_name,ec.name AS college_name,pc.college_id,pc.status,j.college_owner_id,dc.reason AS cancellation_reason"+((a.student()!=null||a.company()!=null||a.college()!=null)?",d.venue,d.instructions":"")+" FROM placement_drives d JOIN placement_jobs j ON j.id=d.job_id JOIN placement_companies c ON c.id=j.company_id JOIN placement_drive_colleges pc ON pc.drive_id=d.id JOIN edu_colleges ec ON ec.id=pc.college_id LEFT JOIN placement_drive_cancellations dc ON dc.drive_id=d.id";
    if(fields==null||fields.contains("drives")) result.put("drives",a.company()!=null?p.rows(drive+" WHERE j.company_id=? AND j.college_owner_id IS NULL ORDER BY d.starts_at DESC,pc.college_id LIMIT 100",a.company()):a.student()!=null?p.rows(drive+" WHERE pc.college_id=? AND pc.status='CONFIRMED' AND c.status='VERIFIED' AND ec.active ORDER BY d.starts_at DESC LIMIT 100",a.college()):a.college()!=null?p.rows(drive+" WHERE pc.college_id=? AND c.status='VERIFIED' ORDER BY d.starts_at DESC LIMIT 100",a.college()):p.rows(drive+" ORDER BY d.starts_at DESC LIMIT 100"));
    if(fields==null||fields.contains("stages")) result.put("stages",scoped(a,"SELECT x.id,x.application_id,j.college_owner_id,x.stage,x.created_at,j.title,c.name AS company_name"+privateField(a,"x.note","note")+" FROM placement_stage_events x"+JOINS+"x.application_id"+JOB,"x.id DESC"));
    if(fields==null||fields.contains("assessments")) result.put("assessments",scoped(a,"SELECT x.id,x.application_id,j.college_owner_id,x.title,x.deadline,j.title AS job_title,c.name AS company_name,r.submitted_at"+privateField(a,"x.instructions","instructions")+privateField(a,"r.response","response")+privateField(a,"rv.feedback","feedback")+" FROM placement_assessments x"+JOINS+"x.application_id"+JOB+" LEFT JOIN placement_assessment_responses r ON r.assessment_id=x.id LEFT JOIN placement_assessment_reviews rv ON rv.assessment_id=x.id","x.id DESC"));
    if(fields==null||fields.contains("interviews")) result.put("interviews",scoped(a,"SELECT x.id,x.application_id,j.college_owner_id,x.round_name,x.starts_at,x.duration_minutes,x.mode,j.title,c.name AS company_name,COALESCE((SELECT r.action FROM placement_interview_responses r WHERE r.interview_id=x.id ORDER BY r.id DESC LIMIT 1),'SCHEDULED') AS status"+privateField(a,"x.venue","venue")+privateField(a,"x.instructions","instructions")+" FROM placement_interviews x"+JOINS+"x.application_id"+JOB,"x.id DESC"));
    if(fields==null||fields.contains("offers")) result.put("offers",scoped(a,"SELECT x.id,x.application_id,j.college_owner_id,x.role_title,x.response_deadline,x.expected_joining,c.name AS company_name,j.employment_type,COALESCE(r.decision,'PENDING') AS decision"+privateField(a,"x.compensation","compensation")+privateField(a,"x.location","location")+privateField(a,"x.terms","terms")+" FROM placement_offers x"+JOINS+"x.application_id"+JOB+" LEFT JOIN placement_offer_responses r ON r.offer_id=x.id","x.id DESC"));
    if(fields==null||fields.contains("outcomes")) result.put("outcomes",scoped(a,"SELECT x.id,x.offer_id,o.application_id,x.event_type,x.event_date,o.role_title,c.name AS company_name,ec.name AS college_name,(v.outcome_id IS NOT NULL) AS verified"+(detail||a.college()!=null?",x.note":"")+(a.college()!=null&&a.student()==null?",u.full_name AS applicant_name,st.student_code":"")+" FROM placement_outcomes x JOIN placement_offers o ON o.id=x.offer_id"+JOINS+"o.application_id"+JOB+" JOIN edu_students st ON st.id=a.student_id JOIN users u ON u.id=st.user_id LEFT JOIN placement_outcome_verifications v ON v.outcome_id=x.id","x.id DESC"));
    if(fields==null||fields.contains("shares")) result.put("shares",a.student()!=null?scoped(a,"SELECT x.id,x.application_id,x.resume_id,x.revoked_at,j.title FROM placement_resume_shares x"+JOINS+"x.application_id"+JOB,"x.id DESC"):a.company()!=null?scoped(a,"SELECT x.id,x.application_id,x.resume_id,x.revoked_at,j.title FROM placement_resume_shares x"+JOINS+"x.application_id"+JOB,"x.id DESC"):officer(a)?p.rows("SELECT x.id,x.application_id,x.resume_id,x.revoked_at,j.title FROM placement_resume_shares x"+JOINS+"x.application_id"+JOB+" WHERE a.college_id=? AND j.college_owner_id=? AND a.status='APPLIED' AND x.revoked_at IS NULL ORDER BY x.id DESC LIMIT 100",a.college(),a.college()):List.of());
    if(a.company()!=null&&result.containsKey("shares"))result.put("shares",((List<?>)result.get("shares")).stream().filter(x->((Map<?,?>)x).get("revoked_at")==null).toList());
    if(fields==null||fields.contains("careerProfile")) result.put("careerProfile",a.student()!=null?p.rows("SELECT qualification,study_year,graduation_year,specialization,skills,languages,internship,certifications,project,career_goal FROM edu_student_career_profiles WHERE student_id=?",a.student()):List.of());
    if(fields==null||fields.contains("resumes")) result.put("resumes",a.student()!=null?p.rows("SELECT id,headline,summary,education,skills,experience,contact,created_at FROM placement_resumes WHERE student_id=? ORDER BY id DESC LIMIT 100",a.student()):List.of());
    if(fields==null||fields.contains("savedJobs")) result.put("savedJobs",a.student()!=null?p.rows("SELECT job_id FROM placement_saved_jobs WHERE student_id=? ORDER BY created_at DESC LIMIT 100",a.student()):List.of());
    var s=a.company()!=null?new Scope("j.company_id=? AND j.college_owner_id IS NULL",new Object[]{a.company()}):scope(a);
    if(fields==null||fields.contains("notifications")) result.put("notifications",p.rows("SELECT id,category,message,created_at,read_at FROM placement_notifications WHERE recipient_id=? ORDER BY id DESC LIMIT 100",a.id()));
    if(fields==null||fields.contains("reports")) result.put("reports",a.student()!=null ? List.of() : p.rows("SELECT ec.name AS college_name,c.name AS company_name,j.domain,count(DISTINCT a.id) AS applications,count(DISTINCT CASE WHEN a.status='WITHDRAWN' THEN a.id END) AS withdrawn,count(DISTINCT o.id) AS offers,count(DISTINCT CASE WHEN r.decision='ACCEPTED' THEN o.id END) AS accepted,count(DISTINCT CASE WHEN x.event_type='JOINED' AND v.outcome_id IS NOT NULL THEN a.student_id END) AS verified_joined FROM placement_applications a"+JOB+" LEFT JOIN placement_offers o ON o.application_id=a.id LEFT JOIN placement_offer_responses r ON r.offer_id=o.id LEFT JOIN placement_outcomes x ON x.offer_id=o.id LEFT JOIN placement_outcome_verifications v ON v.outcome_id=x.id WHERE "+s.sql+" GROUP BY ec.name,c.name,j.domain ORDER BY ec.name,c.name,j.domain LIMIT 500",s.args));
    return result;
  }
  private void notifyStudent(long app,String category,String message){
    db.update("INSERT INTO placement_notifications(recipient_id,category,message) SELECT s.user_id,?,? FROM placement_applications a JOIN edu_students s ON s.id=a.student_id WHERE a.id=? AND a.status='APPLIED'",category,message,app);
  }
  private void notifyRecruiters(long app,String category,String message){
    db.update("INSERT INTO placement_notifications(recipient_id,category,message) SELECT r.user_id,?,? FROM placement_applications a JOIN placement_jobs j ON j.id=a.job_id JOIN placement_recruiters r ON r.company_id=j.company_id JOIN users u ON u.id=r.user_id WHERE a.id=? AND r.active AND u.enabled AND j.college_owner_id IS NULL",category,message,app);db.update("INSERT INTO placement_notifications(recipient_id,category,message) SELECT p.user_id,?,? FROM placement_applications a JOIN placement_jobs j ON j.id=a.job_id JOIN placement_officers p ON p.college_id=j.college_owner_id WHERE a.id=? AND p.active",category,message,app);
  }
  @Transactional public void markRead(String name,long id){var a=p.actor(name);db.update("UPDATE placement_notifications SET read_at=CURRENT_TIMESTAMP WHERE id=? AND recipient_id=? AND read_at IS NULL",id,a.id());}
  @Transactional public void reviewAssessment(String name,long id,Verification d){
    var a=p.actor(name);publisher(a);long app=linked(a,"SELECT application_id FROM placement_assessments WHERE id=?",id);
    db.update("INSERT INTO placement_assessment_reviews(assessment_id,reviewer_id,feedback) VALUES(?,?,?)",id,a.id(),d.note.trim());p.event(a,"ASSESSMENT_REVIEWED",id);notifyStudent(app,"ASSESSMENT","Assessment feedback is available.");
  }
  @Transactional public void cancelDrive(String name,long id,Verification d){
    var a=p.actor(name);publisher(a);p.one("SELECT d.id FROM placement_drives d JOIN placement_jobs j ON j.id=d.job_id WHERE d.id=? AND "+(officer(a)?"j.college_owner_id=?":"j.company_id=? AND j.college_owner_id IS NULL")+" FOR UPDATE OF d",id,officer(a)?a.college():a.company());
    db.update("INSERT INTO placement_drive_cancellations(drive_id,cancelled_by,reason) VALUES(?,?,?)",id,a.id(),d.note.trim());
    db.update("INSERT INTO placement_notifications(recipient_id,category,message) SELECT p.user_id,'DRIVE','A recruitment drive has been cancelled.' FROM placement_drive_colleges dc JOIN placement_officers p ON p.college_id=dc.college_id WHERE dc.drive_id=? AND p.active",id);
    db.update("INSERT INTO placement_notifications(recipient_id,category,message) SELECT s.user_id,'DRIVE','A confirmed recruitment drive has been cancelled.' FROM placement_drive_colleges dc JOIN edu_students s ON s.college_id=dc.college_id WHERE dc.drive_id=? AND dc.status='CONFIRMED'",id);
    p.event(a,"DRIVE_CANCELLED",id);
  }
  @Transactional public long createDrive(String name,Drive d){
    var a=p.actor(name);boolean admin=a.role().equals("ROLE_ADMIN");if(!admin)publisher(a);future(d.startsAt);if(!d.endsAt.isAfter(d.startsAt))throw new IllegalArgumentException("End must be after start");https(d.mode,d.venue);
    if(admin)p.one("SELECT id FROM placement_jobs WHERE id=? AND status='OPEN' FOR UPDATE",d.jobId);else p.one("SELECT id FROM placement_jobs WHERE id=? AND "+(officer(a)?"college_owner_id=?":"company_id=? AND college_owner_id IS NULL")+" AND status='OPEN' FOR UPDATE",d.jobId,officer(a)?a.college():a.company());
    for(long c:d.collegeIds)p.one("SELECT id FROM edu_colleges WHERE active AND id=? AND EXISTS(SELECT 1 FROM placement_jobs j WHERE j.id=? AND (j.all_colleges OR EXISTS(SELECT 1 FROM placement_job_colleges jc WHERE jc.job_id=j.id AND jc.college_id=?)))",c,d.jobId,c);if(officer(a)&&!d.collegeIds.equals(Set.of(a.college())))throw new AccessDeniedException("College drives are restricted to your college");
    if(d.mode.equals("CAMPUS")&&d.collegeIds.size()!=1||d.mode.equals("POOLED")&&d.collegeIds.size()<2)throw new IllegalArgumentException("Campus needs one college; pooled needs two or more");
    long id=p.scalar("INSERT INTO placement_drives(job_id,title,mode,starts_at,ends_at,venue,instructions,created_by) VALUES(?,?,?,?,?,?,?,?) RETURNING id",d.jobId,d.title.trim(),d.mode,ts(d.startsAt),ts(d.endsAt),d.venue.trim(),d.instructions.trim(),a.id());
    for(long c:d.collegeIds){db.update("INSERT INTO placement_drive_colleges(drive_id,college_id) VALUES(?,?)",id,c);db.update("INSERT INTO placement_notifications(recipient_id,category,message) SELECT user_id,'DRIVE','New recruitment drive invitation.' FROM placement_officers WHERE college_id=? AND active",c);}p.event(a,"DRIVE_CREATED",id);return id;
  }
  @Transactional public void decideDrive(String name,long id,Decision d){
    var a=p.actor(name);p.role(a,"ROLE_PLACEMENT_OFFICER");if(!Set.of("CONFIRMED","DECLINED").contains(d.decision))throw new IllegalArgumentException("Choose confirmation or decline");
    p.one("SELECT d.id FROM placement_drives d JOIN placement_drive_colleges pc ON pc.drive_id=d.id WHERE d.id=? AND pc.college_id=? FOR UPDATE OF d",id,a.college());
    if(db.update("UPDATE placement_drive_colleges SET status=?,decided_by=?,decided_at=CURRENT_TIMESTAMP WHERE drive_id=? AND college_id=? AND status='INVITED' AND EXISTS(SELECT 1 FROM placement_drives x WHERE x.id=drive_id AND x.starts_at>CURRENT_TIMESTAMP AND NOT EXISTS(SELECT 1 FROM placement_drive_cancellations dc WHERE dc.drive_id=x.id))",d.decision,a.id(),id,a.college())!=1)throw new AccessDeniedException("Invitation unavailable");p.event(a,"DRIVE_"+d.decision,id);db.update("INSERT INTO placement_notifications(recipient_id,category,message) SELECT r.user_id,'DRIVE','A college responded to a drive invitation.' FROM placement_drives d JOIN placement_jobs j ON j.id=d.job_id JOIN placement_recruiters r ON r.company_id=j.company_id WHERE d.id=? AND r.active",id);if(d.decision.equals("CONFIRMED"))db.update("INSERT INTO placement_notifications(recipient_id,category,message) SELECT user_id,'DRIVE','A campus recruitment drive has been confirmed.' FROM edu_students WHERE college_id=?",a.college());
  }
  @Transactional public long stage(String name,long app,Stage d){
    var a=p.actor(name);publisher(a);activeApp(a,app);noRejected(app);
    if(p.scalar("SELECT count(*) FROM placement_offers WHERE application_id=?",app)>0)throw new IllegalStateException("Offer already issued");
    long id=p.scalar("INSERT INTO placement_stage_events(application_id,stage,note,recorded_by) VALUES(?,?,?,?) RETURNING id",app,d.stage,d.note.trim(),a.id());p.event(a,"STAGE_RECORDED",id);notifyStudent(app,"APPLICATION","Your recruitment timeline has an update.");return id;
  }
  @Transactional public long assessment(String name,long app,Assessment d){
    var a=p.actor(name);publisher(a);activeApp(a,app);noRejected(app);future(d.deadline);
    long id=p.scalar("INSERT INTO placement_assessments(application_id,title,instructions,deadline,created_by) VALUES(?,?,?,?,?) RETURNING id",app,d.title.trim(),d.instructions.trim(),ts(d.deadline),a.id());p.event(a,"ASSESSMENT_ASSIGNED",id);notifyStudent(app,"ASSESSMENT","A new assessment was assigned.");return id;
  }
  @Transactional public void answer(String name,long id,Response d){
    var a=p.actor(name);p.role(a,"ROLE_STUDENT");long app=linked(a,"SELECT application_id FROM placement_assessments WHERE id=?",id);noRejected(app);
    db.update("INSERT INTO placement_assessment_responses(assessment_id,student_id,response) VALUES(?,?,?)",id,a.student(),d.response.trim());p.event(a,"ASSESSMENT_SUBMITTED",id);notifyRecruiters(app,"ASSESSMENT","A candidate submitted an assessment.");
  }
  @Transactional public long interview(String name,long app,Interview d){
    var a=p.actor(name);publisher(a);activeApp(a,app);noRejected(app);future(d.startsAt);https(d.mode,d.venue);
    long id=p.scalar("INSERT INTO placement_interviews(application_id,round_name,starts_at,duration_minutes,mode,venue,instructions,created_by) VALUES(?,?,?,?,?,?,?,?) RETURNING id",app,d.roundName.trim(),ts(d.startsAt),d.durationMinutes,d.mode,d.venue.trim(),d.instructions.trim(),a.id());p.event(a,"INTERVIEW_SCHEDULED",id);notifyStudent(app,"INTERVIEW","An interview was scheduled.");return id;
  }
  @Transactional public void interviewAction(String name,long id,InterviewAction d){
    var a=p.actor(name);long app=linked(a,"SELECT application_id FROM placement_interviews WHERE id=?",id);noRejected(app);
    boolean student=a.student()!=null; if(student!=Set.of("CONFIRMED","DECLINED").contains(d.action))throw new AccessDeniedException("Interview action not allowed");
    var data=p.one("SELECT starts_at,COALESCE((SELECT action FROM placement_interview_responses WHERE interview_id=? ORDER BY id DESC LIMIT 1),'SCHEDULED') AS status FROM placement_interviews WHERE id=?",id,id);String status=(String)data.get("status");
    if(Set.of("CANCELLED","COMPLETED","DECLINED").contains(status)||student&&!status.equals("SCHEDULED"))throw new IllegalStateException("Interview action already recorded");
    if(student&&p.scalar("SELECT count(*) FROM placement_interviews WHERE id=? AND starts_at>CURRENT_TIMESTAMP",id)==0||d.action.equals("COMPLETED")&&p.scalar("SELECT count(*) FROM placement_interviews WHERE id=? AND starts_at<=CURRENT_TIMESTAMP",id)==0)throw new IllegalStateException("Interview action is outside its schedule");
    db.update("INSERT INTO placement_interview_responses(interview_id,action,actor_id,note) VALUES(?,?,?,?)",id,d.action,a.id(),d.note.trim());p.event(a,"INTERVIEW_"+d.action,id);if(student)notifyRecruiters(app,"INTERVIEW","A candidate updated interview attendance.");else notifyStudent(app,"INTERVIEW","Your interview status changed.");
  }
  @Transactional public long offer(String name,long app,Offer d){
    var a=p.actor(name);publisher(a);activeApp(a,app);noRejected(app);future(d.responseDeadline);
    if(d.expectedJoining.isBefore(d.responseDeadline.atZone(ZoneOffset.UTC).toLocalDate()))throw new IllegalArgumentException("Joining date must be on or after response deadline");
    long id=p.scalar("INSERT INTO placement_offers(application_id,role_title,compensation,location,terms,response_deadline,expected_joining,issued_by) VALUES(?,?,?,?,?,?,?,?) RETURNING id",app,d.roleTitle.trim(),d.compensation.trim(),d.location.trim(),d.terms.trim(),ts(d.responseDeadline),d.expectedJoining,a.id());p.event(a,"OFFER_ISSUED",id);notifyStudent(app,"OFFER","A written offer is available for your response.");return id;
  }
  @Transactional public void respondOffer(String name,long id,Decision d){
    var a=p.actor(name);p.role(a,"ROLE_STUDENT");long app=linked(a,"SELECT application_id FROM placement_offers WHERE id=?",id);
    if(!Set.of("ACCEPTED","DECLINED").contains(d.decision))throw new IllegalArgumentException("Choose acceptance or decline");
    db.update("INSERT INTO placement_offer_responses(offer_id,student_id,decision) VALUES(?,?,?)",id,a.student(),d.decision);p.event(a,"OFFER_"+d.decision,id);notifyRecruiters(app,"OFFER","A candidate responded to an offer.");
  }
  @Transactional public long outcome(String name,long id,Outcome d){
    var a=p.actor(name);p.role(a,"ROLE_STUDENT");linked(a,"SELECT application_id FROM placement_offers WHERE id=?",id);
    long result=p.scalar("INSERT INTO placement_outcomes(offer_id,event_type,event_date,note,reported_by) VALUES(?,?,?,?,?) RETURNING id",id,d.eventType,d.eventDate,d.note.trim(),a.id());p.event(a,"OUTCOME_REPORTED",result);db.update("INSERT INTO placement_notifications(recipient_id,category,message) SELECT user_id,'OUTCOME','A student reported a career event for verification.' FROM placement_officers WHERE college_id=? AND active",a.college());return result;
  }
  @Transactional public void verifyOutcome(String name,long id,Verification d){
    var a=p.actor(name);p.role(a,"ROLE_PLACEMENT_OFFICER");
    p.one("SELECT x.id FROM placement_outcomes x JOIN placement_offers o ON o.id=x.offer_id JOIN placement_applications a ON a.id=o.application_id WHERE x.id=? AND a.college_id=?",id,a.college());
    db.update("INSERT INTO placement_outcome_verifications(outcome_id,verified_by,note) VALUES(?,?,?)",id,a.id(),d.note.trim());p.event(a,"OUTCOME_VERIFIED",id);db.update("INSERT INTO placement_notifications(recipient_id,category,message) SELECT x.reported_by,'OUTCOME','Your college verified a career event.' FROM placement_outcomes x WHERE x.id=?",id);
  }
  @Transactional public long resume(String name,Resume d){
    var a=p.actor(name);p.role(a,"ROLE_STUDENT");
    long id=p.scalar("INSERT INTO placement_resumes(student_id,headline,summary,education,skills,experience,contact) VALUES(?,?,?,?,?,?,?) RETURNING id",a.student(),d.headline.trim(),d.summary.trim(),d.education.trim(),d.skills.trim(),d.experience.trim(),d.contact.trim());p.event(a,"RESUME_SAVED",id);return id;
  }
  @Transactional public void share(String name,long app,Share d){
    var a=p.actor(name);p.role(a,"ROLE_STUDENT");activeApp(a,app);
    p.one("SELECT id FROM placement_resumes WHERE id=? AND student_id=?",d.resumeId,a.student());
    db.update("UPDATE placement_resume_shares SET revoked_at=CURRENT_TIMESTAMP WHERE application_id=? AND revoked_at IS NULL",app);
    long id=p.scalar("INSERT INTO placement_resume_shares(application_id,resume_id) VALUES(?,?) RETURNING id",app,d.resumeId);p.event(a,"RESUME_SHARED",id);
  }
  @Transactional public void revoke(String name,long app){
    var a=p.actor(name);p.role(a,"ROLE_STUDENT");activeApp(a,app);
    if(db.update("UPDATE placement_resume_shares SET revoked_at=CURRENT_TIMESTAMP WHERE application_id=? AND revoked_at IS NULL",app)!=1)throw new IllegalStateException("No active shared resume");p.event(a,"RESUME_REVOKED",app);
  }
  public Map<String,Object> resumeData(String name,long id){
    var a=p.actor(name);String base="SELECT r.headline,r.summary,r.education,r.skills,r.experience,r.contact,u.full_name FROM placement_resumes r JOIN edu_students s ON s.id=r.student_id JOIN users u ON u.id=s.user_id ";
    if(a.student()!=null)return p.one(base+"WHERE r.id=? AND r.student_id=?",id,a.student());
    if(a.company()!=null)return p.one(base+"WHERE r.id=? AND EXISTS(SELECT 1 FROM placement_resume_shares x JOIN placement_applications a ON a.id=x.application_id JOIN placement_jobs j ON j.id=a.job_id WHERE x.resume_id=r.id AND x.revoked_at IS NULL AND a.status='APPLIED' AND j.company_id=? AND j.college_owner_id IS NULL)",id,a.company());
    if(officer(a))return p.one(base+"WHERE r.id=? AND EXISTS(SELECT 1 FROM placement_resume_shares x JOIN placement_applications a ON a.id=x.application_id JOIN placement_jobs j ON j.id=a.job_id WHERE x.resume_id=r.id AND x.revoked_at IS NULL AND a.status='APPLIED' AND a.college_id=? AND j.college_owner_id=?)",id,a.college(),a.college());
    throw new AccessDeniedException("Resume is private");
  }
  public Map<String,Object> offerData(String name,long id){
    var a=p.actor(name);if(!privateDetails(a)&&!officer(a))throw new AccessDeniedException("Offer is private");var s=officer(a)?new Scope("a.college_id=? AND j.college_owner_id=? AND a.status='APPLIED'",new Object[]{a.college(),a.college()}):scope(a);
    var args=new ArrayList<Object>();args.add(id);args.addAll(Arrays.asList(s.args));
    return p.one("SELECT u.full_name AS candidate_name,o.role_title,o.compensation,o.location,o.terms,o.response_deadline,o.expected_joining,c.name AS company_name,COALESCE(r.decision,'PENDING') AS decision FROM placement_offers o"+JOINS+"o.application_id"+JOB+" JOIN edu_students st ON st.id=a.student_id JOIN users u ON u.id=st.user_id LEFT JOIN placement_offer_responses r ON r.offer_id=o.id WHERE o.id=? AND "+s.sql,args.toArray());
  }
  @Transactional public void saveJob(String name,long id){
    var a=p.actor(name);p.role(a,"ROLE_STUDENT");p.one("SELECT j.id FROM placement_jobs j JOIN placement_companies c ON c.id=j.company_id WHERE j.id=? AND j.status='OPEN' AND j.deadline>CURRENT_TIMESTAMP AND c.status='VERIFIED' AND (j.all_colleges OR EXISTS(SELECT 1 FROM placement_job_colleges x WHERE x.job_id=j.id AND x.college_id=?))",id,a.college());
    db.update("INSERT INTO placement_saved_jobs(student_id,job_id) VALUES(?,?) ON CONFLICT DO NOTHING",a.student(),id);
  }
  @Transactional public void unsaveJob(String name,long id){var a=p.actor(name);p.role(a,"ROLE_STUDENT");db.update("DELETE FROM placement_saved_jobs WHERE student_id=? AND job_id=?",a.student(),id);}
}
