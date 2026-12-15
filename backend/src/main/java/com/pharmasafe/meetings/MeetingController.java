package com.pharmasafe.meetings;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/meetings")
public class MeetingController {
  private final MeetingService service;
  private final com.pharmasafe.service.AccessRateLimiter limiter;

  public MeetingController(
      MeetingService service, com.pharmasafe.service.AccessRateLimiter limiter) {
    this.service = service;
    this.limiter = limiter;
  }

  @GetMapping
  public Map<String, Object> list(
      Authentication a,
      @RequestParam(defaultValue = "ALL") String category,
      @RequestParam(defaultValue = "") String search,
      @RequestParam(defaultValue = "0") int page) {
    return service.list(a.getName(), category, search, page);
  }

  @GetMapping("/options")
  public Map<String, Object> options(
      Authentication a,
      @RequestParam(required = false) Long collegeId,
      @RequestParam(required = false) String domain,
      @RequestParam String audience,
      @RequestParam(defaultValue = "") String search,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(required=false) java.util.Set<Long> collegeIds) {
    return service.options(a.getName(), collegeId, domain, audience, search, page,collegeIds);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> create(
      Authentication a, @Valid @RequestBody MeetingService.Input input) {
    limiter.check(
        "meeting-create:" + com.pharmasafe.service.UserAccessService.hash(a.getName()), 60);
    return service.create(a.getName(), input);
  }

  @GetMapping("/{id}")
  public Map<String, Object> detail(Authentication a, @PathVariable Long id) {
    return service.detail(a.getName(), id);
  }

  @PutMapping("/{id}")
  public Map<String, Object> update(
      Authentication a, @PathVariable Long id, @Valid @RequestBody MeetingService.Update input) {
    return service.update(a.getName(), id, input);
  }

  @PostMapping("/{id}/{action:start|cancel|end}")
  public Map<String, Object> transition(
      Authentication a,
      @PathVariable Long id,
      @PathVariable String action,
      @Valid @RequestBody MeetingService.Revision input) {
    return service.transition(a.getName(), id, action, input);
  }

  @PostMapping("/{id}/join")
  public Map<String, Object> join(Authentication a, @PathVariable Long id) {
    limiter.check(
        "meeting-join:" + com.pharmasafe.service.UserAccessService.hash(a.getName()), 1200);
    return service.join(a.getName(), id);
  }

  @PostMapping("/{id}/admit/{userId}")
  public Map<String, Object> admit(
      Authentication a, @PathVariable Long id, @PathVariable Long userId) {
    return service.admit(a.getName(), id, userId);
  }

  public record Presence(
      @NotNull @Pattern(regexp = "joined|heartbeat|left") String action,
      @Size(max = 36) String sessionId) {}

  @PostMapping("/{id}/presence")
  public Map<String, Object> presence(
      Authentication a, @PathVariable Long id, @Valid @RequestBody Presence input) {
    return service.presence(a.getName(), id, input.action, input.sessionId);
  }

  @GetMapping("/{id}/attendance")
  public List<Map<String, Object>> attendance(Authentication a, @PathVariable Long id) {
    return service.attendance(a.getName(), id);
  }

  @PostMapping("/{id}/messages")
  public Map<String,Object> sendMessage(Authentication a,@PathVariable Long id,@Valid @RequestBody MeetingService.MessageInput input){
    return service.sendMessage(a.getName(),id,input);
  }

  @GetMapping("/notifications")
  public List<Map<String, Object>> notifications(Authentication a) {
    return service.notifications(a.getName());
  }

  @PostMapping("/notifications/{id}/read")
  public Map<String, Boolean> read(Authentication a, @PathVariable Long id) {
    service.readNotification(a.getName(), id);
    return Map.of("read", true);
  }
}
