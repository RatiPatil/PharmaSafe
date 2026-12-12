package com.pharmasafe.placement;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/placement/workflow")
public class PlacementWorkflowController {
  private final PlacementWorkflowService p;
  public PlacementWorkflowController(PlacementWorkflowService p){this.p=p;}
  private Map<String,Boolean> ok(){return Map.of("success",true);}
  @GetMapping public Map<String,Object> view(Authentication a,@RequestParam(required=false) String section){return p.overview(a.getName(),section);}
  @PostMapping("/drives") public Map<String,Long> drive(Authentication a,@Valid @RequestBody PlacementWorkflowService.Drive d){return Map.of("id",p.createDrive(a.getName(),d));}
  @PostMapping("/notifications/{id}/read") public Map<String,Boolean> read(Authentication a,@PathVariable long id){p.markRead(a.getName(),id);return ok();}
  @PostMapping("/drives/{id}/cancel") public Map<String,Boolean> cancel(Authentication a,@PathVariable long id,@Valid @RequestBody PlacementWorkflowService.Verification d){p.cancelDrive(a.getName(),id,d);return ok();}
  @PostMapping("/assessments/{id}/review") public Map<String,Boolean> review(Authentication a,@PathVariable long id,@Valid @RequestBody PlacementWorkflowService.Verification d){p.reviewAssessment(a.getName(),id,d);return ok();}
  @PostMapping("/drives/{id}/decision") public Map<String,Boolean> driveDecision(Authentication a,@PathVariable long id,@Valid @RequestBody PlacementWorkflowService.Decision d){p.decideDrive(a.getName(),id,d);return ok();}
  @PostMapping("/applications/{id}/stage") public Map<String,Long> stage(Authentication a,@PathVariable long id,@Valid @RequestBody PlacementWorkflowService.Stage d){return Map.of("id",p.stage(a.getName(),id,d));}
  @PostMapping("/applications/{id}/assessments") public Map<String,Long> assessment(Authentication a,@PathVariable long id,@Valid @RequestBody PlacementWorkflowService.Assessment d){return Map.of("id",p.assessment(a.getName(),id,d));}
  @PostMapping("/assessments/{id}/response") public Map<String,Boolean> answer(Authentication a,@PathVariable long id,@Valid @RequestBody PlacementWorkflowService.Response d){p.answer(a.getName(),id,d);return ok();}
  @PostMapping("/applications/{id}/interviews") public Map<String,Long> interview(Authentication a,@PathVariable long id,@Valid @RequestBody PlacementWorkflowService.Interview d){return Map.of("id",p.interview(a.getName(),id,d));}
  @PostMapping("/interviews/{id}/action") public Map<String,Boolean> interviewAction(Authentication a,@PathVariable long id,@Valid @RequestBody PlacementWorkflowService.InterviewAction d){p.interviewAction(a.getName(),id,d);return ok();}
  @PostMapping("/applications/{id}/offers") public Map<String,Long> offer(Authentication a,@PathVariable long id,@Valid @RequestBody PlacementWorkflowService.Offer d){return Map.of("id",p.offer(a.getName(),id,d));}
  @PostMapping("/offers/{id}/response") public Map<String,Boolean> respond(Authentication a,@PathVariable long id,@Valid @RequestBody PlacementWorkflowService.Decision d){p.respondOffer(a.getName(),id,d);return ok();}
  @PostMapping("/offers/{id}/outcomes") public Map<String,Long> outcome(Authentication a,@PathVariable long id,@Valid @RequestBody PlacementWorkflowService.Outcome d){return Map.of("id",p.outcome(a.getName(),id,d));}
  @PostMapping("/outcomes/{id}/verify") public Map<String,Boolean> verify(Authentication a,@PathVariable long id,@Valid @RequestBody PlacementWorkflowService.Verification d){p.verifyOutcome(a.getName(),id,d);return ok();}
  @PostMapping("/resumes") public Map<String,Long> resume(Authentication a,@Valid @RequestBody PlacementWorkflowService.Resume d){return Map.of("id",p.resume(a.getName(),d));}
  @PostMapping("/applications/{id}/resume") public Map<String,Boolean> share(Authentication a,@PathVariable long id,@Valid @RequestBody PlacementWorkflowService.Share d){p.share(a.getName(),id,d);return ok();}
  @PostMapping("/applications/{id}/resume/revoke") public Map<String,Boolean> revoke(Authentication a,@PathVariable long id){p.revoke(a.getName(),id);return ok();}
  @PostMapping("/jobs/{id}/save") public Map<String,Boolean> save(Authentication a,@PathVariable long id){p.saveJob(a.getName(),id);return ok();}
  @PostMapping("/jobs/{id}/unsave") public Map<String,Boolean> unsave(Authentication a,@PathVariable long id){p.unsaveJob(a.getName(),id);return ok();}
  private ResponseEntity<byte[]> pdf(String name,Map<String,Object> data)throws IOException{return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\""+name+".pdf\"").body(PlacementPdf.render(name,data));}
  @GetMapping("/resumes/{id}/pdf") public ResponseEntity<byte[]> resumePdf(Authentication a,@PathVariable long id)throws IOException{return pdf("resume",p.resumeData(a.getName(),id));}
  @GetMapping("/offers/{id}/pdf") public ResponseEntity<byte[]> offerPdf(Authentication a,@PathVariable long id)throws IOException{return pdf("offer",p.offerData(a.getName(),id));}
}
