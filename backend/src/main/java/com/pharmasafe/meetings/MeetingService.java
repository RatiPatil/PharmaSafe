package com.pharmasafe.meetings;

import com.pharmasafe.education.*;
import com.pharmasafe.entity.User;
import com.pharmasafe.repository.UserRepository;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class MeetingService {
  @PersistenceContext EntityManager em;
  private final UserRepository users;
  private final EducationAccess access;
  private final EducationDomains domains;
  private final MeetingVideo video;
  private final MeetingMessageDelivery delivery;

  public MeetingService(
      UserRepository users, EducationAccess access, EducationDomains domains, MeetingVideo video,MeetingMessageDelivery delivery) {
    this.users = users;
    this.access = access;
    this.domains = domains;
    this.video = video;
    this.delivery=delivery;
  }

  public record Input(
      @NotBlank @Size(max = 160) String title,
      @NotBlank @Size(max = 4000) String description,
      @NotBlank @Size(max = 4000) String agenda,
      @Size(max = 2000) String instructions,
      @NotNull Instant startsAt,
      @NotNull Instant endsAt,
      @NotBlank @Size(max = 64) String timeZone,
      @NotNull @Pattern(regexp = "INSTANT|SCHEDULED") String meetingType,
      @NotNull @Pattern(regexp = "JAAS|EXTERNAL") String provider,
      @Size(max=1000) String externalUrl,
      @Size(max=100) Set<@Positive Long> collegeIds,
      @Positive Long collegeId,
      @Size(max = 32) String domain,
      @NotNull @Size(max = 500) Set<@Positive Long> participantIds,
      boolean selectAll,
      @NotNull @Pattern(regexp = "STUDENTS|COLLEGE_ADMINS|DOMAIN_ADMINS|COMBINED") String audience,
      boolean hostApproval,
      @NotBlank @Pattern(regexp = "[a-fA-F0-9-]{36}") String requestId) {}

  public record Update(
      @PositiveOrZero long rowVersion,
      @NotBlank @Size(max = 160) String title,
      @NotBlank @Size(max = 4000) String description,
      @NotBlank @Size(max = 4000) String agenda,
      @Size(max = 2000) String instructions,
      @NotNull Instant startsAt,
      @NotNull Instant endsAt,
      @NotBlank @Size(max = 64) String timeZone, @Size(max=1000) String externalUrl) {}

  public record Revision(
      @PositiveOrZero long rowVersion, @NotBlank @Size(max = 2000) String reason) {}

  record Actor(User user, Long college, String domain) {}

  private Actor actor(String name) {
    var u =
        users.findByUsername(name).orElseThrow(() -> new AccessDeniedException("Sign in required"));
    if (!Set.of("ROLE_ADMIN", "ROLE_DOMAIN_ADMIN", "ROLE_COLLEGE_ADMIN", "ROLE_STUDENT")
            .contains(u.getRole())
        || !u.isEnabled()
        || u.isLocked()
        || !"APPROVED".equals(u.getAccountStatus())
        || !access.enabled(u)) throw new AccessDeniedException("Active meeting authority required");
    Long c = null;
    String d = null;
    if (u.getRole().equals("ROLE_COLLEGE_ADMIN")) {
      c =
          em.createQuery(
                  "select a.college.id from EduCollegeAdmin a where a.user.id=:u and a.active=true",
                  Long.class)
              .setParameter("u", u.getId())
              .getSingleResult();
    }
    if (u.getRole().equals("ROLE_STUDENT")) {
      c =
          em.createQuery("select s.college.id from EduStudent s where s.user.id=:u", Long.class)
              .setParameter("u", u.getId())
              .getSingleResult();
    }
    if (u.getRole().equals("ROLE_DOMAIN_ADMIN")) {
      d =
          em.createQuery(
                  "select a from EduDomainAdmin a where a.user.id=:u and a.active=true",
                  EduDomainAdmin.class)
              .setParameter("u", u.getId())
              .getSingleResult()
              .domain;
    }
    return new Actor(u, c, d);
  }

  private boolean root(Actor a) {
    return a.user.getRole().equals("ROLE_ADMIN");
  }

  private boolean student(Actor a) {
    return a.user.getRole().equals("ROLE_STUDENT");
  }

  private void manager(Actor a) {
    if (student(a)) throw new AccessDeniedException("Students cannot manage meetings");
  }

  private <T> T find(Class<T> type, Long id, boolean lock) {
    var v = lock ? em.find(type, id, LockModeType.PESSIMISTIC_WRITE) : em.find(type, id);
    if (v == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found");
    return v;
  }

  private void scope(Actor a, Long college, String domain) {
    if (a.college != null && college != null && !a.college.equals(college))
      throw new AccessDeniedException("College is outside your scope");
    if (college != null && !find(EduCollege.class, college, false).active)
      throw new IllegalArgumentException("College is inactive");
    if (domain != null) {
      if (domains.all.stream().noneMatch(d -> d.code().equals(domain)))
        throw new IllegalArgumentException("Choose a valid domain");
    }
    if (a.domain != null && !a.domain.equals(domain))
      throw new AccessDeniedException("Choose your authorized domain");
  }

  private List<User> eligible(Actor a, Long college, String domain, String audience) {
    manager(a);
    scope(a, college, domain);
    if(a.college!=null)college=a.college;
    String role = a.user.getRole();
    if (role.equals("ROLE_COLLEGE_ADMIN") && !audience.equals("STUDENTS")
        || role.equals("ROLE_DOMAIN_ADMIN") && !audience.equals("COLLEGE_ADMINS")
        || root(a) && !Set.of("STUDENTS", "COLLEGE_ADMINS", "DOMAIN_ADMINS", "COMBINED").contains(audience))
      throw new AccessDeniedException("Audience is not permitted for your role");
    List<User> result = new ArrayList<>();
    if (audience.equals("STUDENTS")) {
      String q =
          "select s.user from EduStudent s where s.college.active=true"+(college==null?"":" and s.college.id=:c")+" and exists(select d.id from"
              + " EduMembership d where d.student.id=s.id and d.status='APPROVED'"
              + (domain == null ? "" : " and d.domain=:d")
              + ")";
      var query = em.createQuery(q, User.class);
      if(college!=null)query.setParameter("c",college);
      if (domain != null) query.setParameter("d", domain);
      result.addAll(query.getResultList());
    } else {
      if (Set.of("COLLEGE_ADMINS", "COMBINED").contains(audience)) {
        var q =
            em.createQuery(
                "select a.user from EduCollegeAdmin a where a.active=true and a.college.active=true"
                    + (college == null ? "" : " and a.college.id=:c"),
                User.class);
        if (college != null) q.setParameter("c", college);
        result.addAll(q.getResultList());
      }
      if (Set.of("DOMAIN_ADMINS", "COMBINED").contains(audience)) {
        var dq =
            em.createQuery(
                "select a.user from EduDomainAdmin a where a.active=true"
                    + (domain == null ? "" : " and (a.domain is null or a.domain=:d)"),
                User.class);
        if (domain != null) dq.setParameter("d", domain);
        result.addAll(dq.getResultList());
      }
    }
    return result.stream()
        .filter(
            u ->
                !u.getId().equals(a.user.getId())
                    && u.isEnabled()
                    && !u.isLocked()
                    && "APPROVED".equals(u.getAccountStatus())
                    && access.enabled(u))
        .distinct()
        .sorted(Comparator.comparing(User::getId))
        .toList();
  }

  private List<User> eligibleColleges(Actor a,Long college,Set<Long> collegeIds,String domain,String audience){
    if(collegeIds==null||collegeIds.isEmpty())return eligible(a,college,domain,audience);
    if(college!=null||collegeIds.size()>100)throw new IllegalArgumentException("Choose a valid college selection");
    var result=new LinkedHashMap<Long,User>();
    for(Long id:collegeIds){
      if(id==null||id<=0)throw new IllegalArgumentException("Invalid college");
      for(User u:eligible(a,id,domain,audience))result.put(u.getId(),u);
    }
    return result.values().stream().sorted(Comparator.comparing(User::getId)).toList();
  }

  private String externalLink(String input){
    try{
      var uri=java.net.URI.create(Objects.requireNonNullElse(input,"").trim());
      if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||uri.toString().length()>1000)throw new IllegalArgumentException();
      return uri.toString();
    }catch(IllegalArgumentException e){throw new IllegalArgumentException("Enter a valid HTTPS meeting link");}
  }

  public Map<String, Object> options(
      String name, Long college, String domain, String audience, String search, int page) {
    return options(name,college,domain,audience,search,page,null);
  }

  public Map<String,Object> options(String name,Long college,String domain,String audience,String search,int page,Set<Long> collegeIds){
    var a = actor(name);
    manager(a);
    if (page < 0 || page > 100000 || search.length() > 100)
      throw new IllegalArgumentException("Invalid participant search");
    if (domain == null) domain = a.domain;
    var all = eligibleColleges(a,college,collegeIds,domain,audience);
    String term = search.trim().toLowerCase(Locale.ROOT);
    var filtered =
        all.stream()
            .filter(
                u -> (display(u) + " " + u.getUsername()).toLowerCase(Locale.ROOT).contains(term))
            .toList();
    var colleges =
        em.createQuery(
            "select c from EduCollege c where c.active=true"
                + (a.college == null ? "" : " and c.id=:c"),
            EduCollege.class);
    if (a.college != null) colleges.setParameter("c", a.college);
    return Map.of(
        "participants",
        filtered.stream()
            .skip((long) page * 25)
            .limit(25)
            .map(
                u ->
                    Map.of(
                        "id",
                        u.getId(),
                        "name",
                        display(u),
                        "username",
                        u.getUsername(),
                        "role",
                        u.getRole()))
            .toList(),
        "total",
        filtered.size(),
        "eligibleTotal",
        all.size(),
        "assignedDomain",
        a.domain == null ? "" : a.domain,
        "page",
        page,
        "colleges",
        colleges.getResultList().stream().map(c -> Map.of("id", c.id, "name", c.name)).toList(),
        "domains",
        domains.all.stream()
            .filter(d -> a.domain == null || a.domain.equals(d.code()))
            .map(d -> Map.of("code", d.code(), "name", d.name()))
            .toList());
  }

  private String display(User u) {
    return Objects.requireNonNullElse(u.getFullName(), u.getUsername());
  }

  private MeetingParticipant participant(Meeting m, User u) {
    return em.createQuery(
            "select p from MeetingParticipant p where p.meeting.id=:m and p.user.id=:u",
            MeetingParticipant.class)
        .setParameter("m", m.id)
        .setParameter("u", u.getId())
        .getResultStream()
        .findFirst()
        .orElse(null);
  }

  private boolean manage(Actor a, Meeting m) {
    return root(a) || m.organizer.getId().equals(a.user.getId());
  }

  private void visible(Actor a, Meeting m) {
    if (student(a)) {
      var q =
          em.createQuery(
                  "select count(d) from EduMembership d where d.student.user.id=:u and"
                      + " d.status='APPROVED'"
                      + (m.domain == null ? "" : " and d.domain=:domain"),
                  Long.class)
              .setParameter("u", a.user.getId());
      if (m.domain != null) q.setParameter("domain", m.domain);
      if (q.getSingleResult() == 0)
        throw new AccessDeniedException("Approved student domain access is required");
    }
    if (a.domain != null && m.domain!=null && !a.domain.equals(m.domain))
      throw new AccessDeniedException("Meeting is outside your domain");
    if (!root(a) && !manage(a, m) && participant(m, a.user) == null)
      throw new AccessDeniedException("You are not invited to this meeting");
    if (a.college != null && m.college != null && !a.college.equals(m.college.id))
      throw new AccessDeniedException("Meeting is outside your college");
  }

  private Meeting allowed(Actor a, Long id, boolean write) {
    var m = find(Meeting.class, id, write);
    visible(a, m);
    return m;
  }

  private void editing(Actor a, Meeting m, long version) {
    if (!manage(a, m))
      throw new AccessDeniedException("Only the organizer or Super Admin can manage this meeting");
    if (m.rowVersion != version)
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Meeting changed; refresh and try again");
  }

  private String state(Meeting m) {
    return Set.of("SCHEDULED", "ONGOING").contains(m.status) && !m.endsAt.isAfter(Instant.now())
        ? "COMPLETED"
        : m.status;
  }

  private void times(Instant start, Instant end, String zone, boolean future) {
    try {
      if (!ZoneId.getAvailableZoneIds().contains(zone))
        throw new IllegalArgumentException("Invalid IANA zone");
      ZoneId.of(zone);
    } catch (Exception e) {
      throw new IllegalArgumentException("Choose a valid IANA time zone");
    }
    if (!end.isAfter(start) || Duration.between(start, end).compareTo(Duration.ofHours(8)) > 0)
      throw new IllegalArgumentException(
          "Meeting duration must be positive and at most eight hours");
    if (future && start.isBefore(Instant.now().minusSeconds(60))
        || start.isAfter(Instant.now().plus(Duration.ofDays(365))))
      throw new IllegalArgumentException("Choose a start time within the next year");
    if (!end.isAfter(Instant.now()))
      throw new IllegalArgumentException("Meeting must end in the future");
  }

  private void conflicts(List<User> people, Instant start, Instant end, Long except) {
    for (var u : people.stream().sorted(Comparator.comparing(User::getId)).toList())
      em.find(User.class, u.getId(), LockModeType.PESSIMISTIC_WRITE);
    for (var u : people) {
      var q =
          em.createQuery(
                  "select count(m) from Meeting m where m.status in ('SCHEDULED','ONGOING') and"
                      + " m.startsAt<:end and m.endsAt>:start and (m.organizer.id=:u or"
                      + " exists(select p.id from MeetingParticipant p where p.meeting.id=m.id and"
                      + " p.user.id=:u))"
                      + (except == null ? "" : " and m.id<>:except"),
                  Long.class)
              .setParameter("end", end)
              .setParameter("start", start)
              .setParameter("u", u.getId());
      if (except != null) q.setParameter("except", except);
      if (q.getSingleResult() > 0)
        throw new ResponseStatusException(
            HttpStatus.CONFLICT,
            "Scheduling conflict for " + display(u) + ". Choose another time.");
    }
  }

  private void event(Meeting m, User actor, String action, String detail) {
    var e = new MeetingEvent();
    e.meeting = m;
    e.actor = actor;
    e.action = action;
    e.detail = detail;
    e.createdAt = Instant.now();
    em.persist(e);
  }

  private void notify(Meeting m, String kind) {
    em.flush();
    var recipients =
        new ArrayList<>(
            em.createQuery(
                    "select p.user from MeetingParticipant p where p.meeting.id=:m", User.class)
                .setParameter("m", m.id)
                .getResultList());
    recipients.add(m.organizer);
    for (var u : recipients) {
      if (em.createQuery(
                  "select count(n) from MeetingNotification n where n.meeting.id=:m and"
                      + " n.user.id=:u and n.kind=:k and n.revision=:v",
                  Long.class)
              .setParameter("m", m.id)
              .setParameter("u", u.getId())
              .setParameter("k", kind)
              .setParameter("v", m.rowVersion)
              .getSingleResult()
          == 0) {
        var n = new MeetingNotification();
        n.meeting = m;
        n.user = u;
        n.kind = kind;
        n.revision = m.rowVersion;
        n.createdAt = Instant.now();
        em.persist(n);
      }
    }
  }

  @Transactional
  public Map<String, Object> create(String name, Input d) {
    var a = actor(name);
    manager(a);
    em.find(User.class, a.user.getId(), LockModeType.PESSIMISTIC_WRITE);
    var prior =
        em.createQuery("select m from Meeting m where m.publicId=:id", Meeting.class)
            .setParameter("id", d.requestId)
            .getResultStream()
            .findFirst();
    if (prior.isPresent()) {
      if (!prior.get().organizer.getId().equals(a.user.getId()))
        throw new AccessDeniedException("Request ID belongs to another organizer");
      return view(a, prior.get());
    }
    scope(a, d.collegeId, d.domain);
    Instant start = d.meetingType.equals("INSTANT") ? Instant.now() : d.startsAt;
    times(start, d.endsAt, d.timeZone, true);
    Long college = a.college != null ? a.college : d.collegeId;
    var choices = eligibleColleges(a,d.collegeId,d.collegeIds,d.domain,d.audience);
    if (choices.size() > 500 && d.selectAll)
      throw new IllegalArgumentException("Select at most 500 participants per meeting");
    var ids = choices.stream().map(User::getId).collect(java.util.stream.Collectors.toSet());
    if (!ids.containsAll(d.participantIds))
      throw new AccessDeniedException("A participant is outside the selected audience");
    var selected =
        choices.stream().filter(u -> d.selectAll || d.participantIds.contains(u.getId())).toList();
    if (selected.isEmpty())
      throw new IllegalArgumentException("Select at least one eligible participant");
    var people = new ArrayList<>(selected);
    people.add(a.user);
    conflicts(people, start, d.endsAt, null);
    var m = new Meeting();
    m.publicId = d.requestId;
    m.title = d.title.trim();
    m.description = d.description.trim();
    m.agenda = d.agenda.trim();
    m.instructions = Objects.requireNonNullElse(d.instructions, "").trim();
    m.organizer = a.user;
    m.organizerName = display(a.user);
    m.organizerRole = a.user.getRole();
    m.college = college == null ? null : find(EduCollege.class, college, false);
    m.domain = d.domain;
    m.startsAt = start;
    m.endsAt = d.endsAt;
    m.timeZone = d.timeZone;
    m.meetingType = d.meetingType;
    m.provider = d.provider;
    if("EXTERNAL".equals(d.provider))m.externalUrl=externalLink(d.externalUrl);
    if(d.collegeIds!=null)m.targetCollegeIds.addAll(d.collegeIds);
    m.roomId = "ps" + UUID.randomUUID().toString().replace("-", "");
    m.status = "SCHEDULED";
    m.hostApproval = d.hostApproval && !"EXTERNAL".equals(d.provider);
    m.createdAt = Instant.now();
    m.updatedAt = m.createdAt;
    em.persist(m);
    for (var u : selected) {
      var p = new MeetingParticipant();
      p.meeting = m;
      p.user = u;
      p.name = display(u);
      p.role = u.getRole();
      p.admission = "INVITED";
      p.invitedAt = m.createdAt;
      em.persist(p);
    }
    event(m, a.user, "CREATED", m.meetingType + " meeting; " + selected.size() + " invitations");
    notify(m, "INVITED");
    return view(a, m);
  }

  @Transactional
  public Map<String, Object> update(String name, Long id, Update d) {
    var a = actor(name);
    var m = allowed(a, id, true);
    editing(a, m, d.rowVersion);
    if (!state(m).equals("SCHEDULED"))
      throw new IllegalArgumentException("Only upcoming meetings can be rescheduled");
    times(d.startsAt, d.endsAt, d.timeZone, true);
    var people =
        new ArrayList<>(
            em.createQuery(
                    "select p.user from MeetingParticipant p where p.meeting.id=:m", User.class)
                .setParameter("m", m.id)
                .getResultList());
    people.add(m.organizer);
    conflicts(people, d.startsAt, d.endsAt, m.id);
    String old = m.startsAt + " – " + m.endsAt;
    m.title = d.title.trim();
    m.description = d.description.trim();
    m.agenda = d.agenda.trim();
    m.instructions = Objects.requireNonNullElse(d.instructions, "").trim();
    m.startsAt = d.startsAt;
    m.endsAt = d.endsAt;
    m.timeZone = d.timeZone;
    if("EXTERNAL".equals(m.provider))m.externalUrl=externalLink(d.externalUrl);
    m.updatedAt = Instant.now();
    event(m, a.user, "RESCHEDULED", old + " → " + m.startsAt + " – " + m.endsAt);
    notify(m, "RESCHEDULED");
    return view(a, m);
  }

  @Transactional
  public Map<String, Object> transition(String name, Long id, String action, Revision d) {
    var a = actor(name);
    var m = allowed(a, id, true);
    editing(a, m, d.rowVersion);
    String state = state(m);
    if (action.equals("start")) {
      if (m.externalUrl==null&&!video.ready())
        throw new ResponseStatusException(
            HttpStatus.SERVICE_UNAVAILABLE,
            "Configure private JaaS video before starting a meeting");
      if (!state.equals("SCHEDULED") || Instant.now().isBefore(m.startsAt.minusSeconds(600)))
        throw new IllegalArgumentException("Meeting cannot start yet");
      m.status = "ONGOING";
    } else if (action.equals("cancel")) {
      if (!state.equals("SCHEDULED"))
        throw new IllegalArgumentException("Only upcoming meetings may be cancelled");
      m.status = "CANCELLED";
    } else if (action.equals("end")) {
      if (!state.equals("ONGOING"))
        throw new IllegalArgumentException("Only ongoing meetings may end");
      m.status = "COMPLETED";
      closeAll(m);
    } else throw new IllegalArgumentException("Unknown meeting action");
    m.updatedAt = Instant.now();
    event(m, a.user, action.toUpperCase(Locale.ROOT), d.reason);
    notify(m, action.equals("start") ? "STARTING" : action.equals("end") ? "ENDED" : "CANCELLED");
    return view(a, m);
  }

  private Map<String, Object> view(Actor a, Meeting m) {
    var out = new LinkedHashMap<String, Object>();
    out.put("id", m.id);
    out.put("meetingId", m.publicId);
    out.put("title", m.title);
    out.put("description", m.description);
    out.put("agenda", m.agenda);
    out.put("instructions", m.instructions);
    out.put("organizerId", m.organizer.getId());
    out.put("organizerName", m.organizerName);
    out.put("organizerRole", m.organizerRole);
    out.put("collegeId", m.college == null ? null : m.college.id);
    out.put("collegeName", m.college == null ? null : m.college.name);
    out.put("domain", m.domain);
    out.put("startsAt", m.startsAt);
    out.put("endsAt", m.endsAt);
    out.put("timeZone", m.timeZone);
    out.put("meetingType", m.meetingType);
    out.put("provider", m.provider);
    out.put("externalUrl",m.externalUrl);
    out.put("collegeIds",new ArrayList<>(m.targetCollegeIds));
    out.put("status", state(m));
    out.put("createdAt", m.createdAt);
    out.put("updatedAt", m.updatedAt);
    out.put("rowVersion", m.rowVersion);
    out.put("canManage", manage(a, m));
    out.put("hostApproval", m.hostApproval);
    out.put(
        "participantCount",
        em.createQuery(
                "select count(p) from MeetingParticipant p where p.meeting.id=:m", Long.class)
            .setParameter("m", m.id)
            .getSingleResult());
    out.put("videoConfigured", m.externalUrl!=null||video.ready());
    out.put("myMeeting", m.organizer.getId().equals(a.user.getId()));
    return out;
  }

  private String statusClause(String status) {
    return status.equals("COMPLETED")
        ? "(m.status='COMPLETED' or (m.status in ('SCHEDULED','ONGOING') and m.endsAt<=:now))"
        : status.equals("CANCELLED")
            ? "m.status='CANCELLED'"
            : "(m.status='" + status + "' and m.endsAt>:now)";
  }

  private long meetingCount(String where, Map<String, Object> params) {
    var q = em.createQuery("select count(m) from Meeting m" + where, Long.class);
    params.forEach(
        (k, v) -> {
          if (q.getParameters().stream().anyMatch(p -> k.equals(p.getName()))) q.setParameter(k, v);
        });
    return q.getSingleResult();
  }

  public Map<String, Object> list(String name, String category, String search, int page) {
    var a = actor(name);
    if (page < 0
        || page > 100000
        || search.length() > 100
        || !Set.of("ALL", "MY", "UPCOMING", "ONGOING", "PAST", "CANCELLED").contains(category))
      throw new IllegalArgumentException("Invalid meeting filters");
    String where =
        root(a)
            ? " where 1=1"
            : " where (m.organizer.id=:u or exists(select p.id from MeetingParticipant p where"
                + " p.meeting.id=m.id and p.user.id=:u))";
    Map<String, Object> params = new HashMap<>();
    if (!root(a)) params.put("u", a.user.getId());
    if (a.domain != null) {
      where += " and (m.domain is null or m.domain=:domain)";
      params.put("domain", a.domain);
    }
    if (a.college != null) {
      where += " and (m.college is null or m.college.id=:college)";
      params.put("college", a.college);
    }
    if (student(a)) {
      where +=
          " and exists(select d.id from EduMembership d where d.student.user.id=:student and"
              + " d.status='APPROVED' and (m.domain is null or d.domain=m.domain))";
      params.put("student", a.user.getId());
    }
    params.put("now", Instant.now());
    var counts = new LinkedHashMap<String, Long>();
    for (String state : List.of("SCHEDULED", "ONGOING", "COMPLETED", "CANCELLED"))
      counts.put(state, meetingCount(where + " and " + statusClause(state), params));
    if (category.equals("MY")) {
      where += " and m.organizer.id=:owner";
      params.put("owner", a.user.getId());
    } else if (!category.equals("ALL")) {
      String status =
          switch (category) {
            case "UPCOMING" -> "SCHEDULED";
            case "PAST" -> "COMPLETED";
            default -> category;
          };
      where += " and " + statusClause(status);
    }
    if (!search.isBlank()) {
      where +=
          " and (lower(m.title) like :term escape '\\' or lower(m.organizerName) like :term escape"
              + " '\\')";
      params.put(
          "term",
          "%"
              + search
                  .toLowerCase(Locale.ROOT)
                  .replace("\\", "\\\\")
                  .replace("%", "\\%")
                  .replace("_", "\\_")
              + "%");
    }
    var q =
        em.createQuery(
            "select m from Meeting m" + where + " order by m.startsAt desc,m.id desc",
            Meeting.class);
    params.forEach(
        (k, v) -> {
          if (q.getParameters().stream().anyMatch(p -> k.equals(p.getName()))) q.setParameter(k, v);
        });
    long total = meetingCount(where, params);
    return Map.of(
        "content",
        q.setFirstResult(page * 20).setMaxResults(20).getResultList().stream()
            .map(m -> view(a, m))
            .toList(),
        "totalElements",
        total,
        "totalPages",
        (total + 19) / 20,
        "page",
        page,
        "statistics",
        counts,
        "total",
        counts.values().stream().mapToLong(Long::longValue).sum(),
        "videoConfigured",
        video.ready());
  }

  public Map<String, Object> detail(String name, Long id) {
    var a = actor(name);
    var m = allowed(a, id, false);
    var out = view(a, m);
    var ps =
        em.createQuery(
                "select p from MeetingParticipant p where p.meeting.id=:m order by p.id",
                MeetingParticipant.class)
            .setParameter("m", id)
            .getResultList();
    out.put(
        "participants",
        ps.stream()
            .filter(p -> manage(a, m) || p.user.getId().equals(a.user.getId()))
            .map(
                p ->
                    Map.of(
                        "id",
                        p.user.getId(),
                        "name",
                        p.name,
                        "role",
                        p.role,
                        "admission",
                        p.admission))
            .toList());
    out.put(
        "history",
        manage(a, m)
            ? em
                .createQuery(
                    "select e from MeetingEvent e where e.meeting.id=:m order by e.id desc",
                    MeetingEvent.class)
                .setParameter("m", id)
                .getResultList()
                .stream()
                .map(
                    e ->
                        Map.of(
                            "action",
                            e.action,
                            "detail",
                            e.detail,
                            "at",
                            e.createdAt,
                            "actor",
                            display(e.actor)))
                .toList()
            : List.of());
    return out;
  }

  @Transactional
  public Map<String, Object> join(String name, Long id) {
    var a = actor(name);
    var m = allowed(a, id, true);
    if (!state(m).equals("ONGOING"))
      return Map.of(
          "waiting",
          true,
          "message",
          state(m).equals("SCHEDULED")
              ? "Waiting for the organizer to start the meeting"
              : "This meeting has ended or was cancelled");
    boolean host = manage(a, m);
    var p = participant(m, a.user);
    if (!host && m.hostApproval && !p.admission.equals("APPROVED")) {
      p.admission = "WAITING";
      return Map.of("waiting", true, "message", "Waiting for host approval");
    }
    if(m.externalUrl!=null)return Map.of("waiting",false,"externalUrl",m.externalUrl);
    var result = new LinkedHashMap<>(video.ticket(m, a.user, host));
    result.put("waiting", false);
    return result;
  }

  @Transactional
  public Map<String, Object> admit(String name, Long id, Long userId) {
    var a = actor(name);
    var m = allowed(a, id, true);
    if (!manage(a, m) || !state(m).equals("ONGOING"))
      throw new AccessDeniedException("Only a meeting host may admit participants");
    var p = participant(m, find(User.class, userId, false));
    if (p == null || !p.admission.equals("WAITING"))
      throw new IllegalArgumentException("Participant is not waiting");
    p.admission = "APPROVED";
    event(m, a.user, "ADMITTED", "Participant " + userId);
    return detail(name, id);
  }

  private void closeAll(Meeting m) {
    for (var s :
        em.createQuery(
                "select s from MeetingAttendance s where s.meeting.id=:m and s.leftAt is null",
                MeetingAttendance.class)
            .setParameter("m", m.id)
            .getResultList())
      s.leftAt = min(Instant.now(), min(s.lastSeenAt.plusSeconds(35), m.endsAt));
  }

  private Instant min(Instant a, Instant b) {
    return a.isBefore(b) ? a : b;
  }

  @Transactional
  public Map<String, Object> presence(String name, Long id, String action, String session) {
    var a = actor(name);
    var m = allowed(a, id, true);
    if(m.externalUrl!=null)throw new IllegalArgumentException("External meeting attendance is managed by the meeting provider");
    var now = Instant.now();
    boolean host = manage(a, m);
    var p = participant(m, a.user);
    if (action.equals("joined")) {
      if (!state(m).equals("ONGOING") || !host && m.hostApproval && !p.admission.equals("APPROVED"))
        throw new AccessDeniedException("Join the authorized active meeting first");
      if (m.externalUrl==null&&!video.ready())
        throw new ResponseStatusException(
            HttpStatus.SERVICE_UNAVAILABLE, "Video is not configured");
      var old =
          em.createQuery(
                  "select s from MeetingAttendance s where s.meeting.id=:m and s.user.id=:u and"
                      + " s.leftAt is null",
                  MeetingAttendance.class)
              .setParameter("m", id)
              .setParameter("u", a.user.getId())
              .getResultList();
      for (var s : old) s.leftAt = s.lastSeenAt;
      em.flush();
      var s = new MeetingAttendance();
      s.meeting = m;
      s.user = a.user;
      s.sessionId = UUID.randomUUID().toString();
      s.joinedAt = now;
      s.lastSeenAt = now;
      s.source = "AUTHENTICATED_CLIENT";
      em.persist(s);
      return Map.of("sessionId", s.sessionId);
    }
    if (!Set.of("heartbeat", "left").contains(action) || session == null || session.length() > 36)
      throw new IllegalArgumentException("Invalid attendance session");
    var s =
        em.createQuery(
                "select s from MeetingAttendance s where s.meeting.id=:m and s.user.id=:u and"
                    + " s.sessionId=:s",
                MeetingAttendance.class)
            .setParameter("m", id)
            .setParameter("u", a.user.getId())
            .setParameter("s", session)
            .getResultStream()
            .findFirst()
            .orElseThrow(() -> new AccessDeniedException("Attendance session not found"));
    if (s.leftAt == null) {
      if (now.isAfter(s.lastSeenAt.plusSeconds(90)))
        s.leftAt = min(s.lastSeenAt.plusSeconds(35), m.endsAt);
      else {
        s.lastSeenAt = min(now, m.endsAt);
        if (action.equals("left") || !state(m).equals("ONGOING")) s.leftAt = s.lastSeenAt;
      }
    }
    return Map.of("closed", s.leftAt != null);
  }

  public List<Map<String, Object>> attendance(String name, Long id) {
    var a = actor(name);
    var m = allowed(a, id, false);
    if (!manage(a, m))
      throw new AccessDeniedException(
          "Attendance reports are restricted to the organizer and Super Admin");
    var ps =
        new ArrayList<>(
            em.createQuery(
                    "select p.user from MeetingParticipant p where p.meeting.id=:m", User.class)
                .setParameter("m", id)
                .getResultList());
    ps.add(m.organizer);
    return ps.stream()
        .map(
            u -> {
              var sessions =
                  em.createQuery(
                          "select s from MeetingAttendance s where s.meeting.id=:m and s.user.id=:u"
                              + " order by s.joinedAt",
                          MeetingAttendance.class)
                      .setParameter("m", id)
                      .setParameter("u", u.getId())
                      .getResultList();
              long seconds =
                  sessions.stream()
                      .mapToLong(
                          s ->
                              Math.max(
                                  0,
                                  Duration.between(
                                          s.joinedAt,
                                          s.leftAt == null
                                              ? min(
                                                  Instant.now(),
                                                  min(s.lastSeenAt.plusSeconds(35), m.endsAt))
                                              : s.leftAt)
                                      .getSeconds()))
                      .sum();
              Map<String, Object> r = new LinkedHashMap<>();
              r.put("userId", u.getId());
              r.put("name", display(u));
              r.put("role", u.getRole());
              r.put(
                  "status",
                  !sessions.isEmpty()
                      ? "ATTENDED"
                      : state(m).equals("COMPLETED")
                          ? "ABSENT"
                          : state(m).equals("ONGOING") ? "NOT_JOINED" : "INVITED");
              r.put("totalSeconds", seconds);
              r.put(
                  "sessions",
                  sessions.stream()
                      .map(
                          s -> {
                            var v = new LinkedHashMap<String, Object>();
                            v.put("joinedAt", s.joinedAt);
                            v.put("leftAt", s.leftAt);
                            v.put("lastSeenAt", s.lastSeenAt);
                            v.put("source", s.source);
                            return v;
                          })
                      .toList());
              return r;
            })
        .toList();
  }

  public List<Map<String, Object>> notifications(String name) {
    var a = actor(name);
    return em
        .createQuery(
            "select n from MeetingNotification n where n.user.id=:u order by n.id desc",
            MeetingNotification.class)
        .setParameter("u", a.user.getId())
        .setMaxResults(100)
        .getResultList()
        .stream()
        .filter(
            n -> {
              try {
                visible(a, n.meeting);
                return true;
              } catch (AccessDeniedException e) {
                return false;
              }
            })
        .map(
            n -> {
              Map<String, Object> v = new LinkedHashMap<>();
              v.put("id", n.id);
              v.put("meetingId", n.meeting.id);
              v.put("title", n.meeting.title);
              v.put("externalUrl",Set.of("SCHEDULED","ONGOING").contains(state(n.meeting))?n.meeting.externalUrl:null);
              v.put("kind", n.kind);
              v.put("createdAt", n.createdAt);
              v.put("startsAt", n.meeting.startsAt);
              v.put("read", n.readAt != null);
              return v;
            })
        .toList();
  }

  public record MessageInput(@NotNull @Positive Long participantId,@NotBlank @Pattern(regexp="EMAIL|SMS|WHATSAPP") String channel,@Size(max=500) String message){}
  @Transactional
  public Map<String,Object> sendMessage(String name,Long meetingId,MessageInput input){
    var a=actor(name);var m=allowed(a,meetingId,false);
    if(!manage(a,m))throw new AccessDeniedException("Only the meeting organizer or Super Admin may send invitations");
    if(!Set.of("SCHEDULED","ONGOING").contains(state(m)))throw new IllegalArgumentException("Meeting is no longer active");
    var user=find(User.class,input.participantId,false);
    if(participant(m,user)==null||!user.isEnabled()||!user.isApproved()||user.isLocked()||!access.enabled(user))throw new AccessDeniedException("Recipient is outside the active invitation scope");
    // Recheck current college/domain access before sending a private link.
    visible(actor(user.getUsername()),m);
    if(!delivery.configured(input.channel))throw new IllegalStateException("The selected communication provider is not configured");
    String address=input.channel.equals("EMAIL")?user.getEmail():user.getMobileNumber();
    if(!input.channel.equals("EMAIL")&&(address==null||address.isBlank())){
      var phones=em.createQuery("select p.phone from EduStudentCareerProfile p, EduStudent s where p.studentId=s.id and s.user.id=:u",String.class).setParameter("u",user.getId()).getResultList();
      if(!phones.isEmpty())address=phones.get(0);
    }
    String message="PharmaSafe meeting: "+m.title+"\nStart: "+m.startsAt+" ("+m.timeZone+")"
      +(m.externalUrl==null?"":"\nMeeting link: "+m.externalUrl)+"\n"+Objects.requireNonNullElse(input.message,"").trim();
    try{
      delivery.send(input.channel,address,"PharmaSafe meeting invitation",message);
      event(m,a.user,"MESSAGE_ACCEPTED",input.channel+" participant "+user.getId());
      return Map.of("status","ACCEPTED","participantId",user.getId());
    }catch(Exception e){
      if(e instanceof InterruptedException)Thread.currentThread().interrupt();
      event(m,a.user,"MESSAGE_FAILED",input.channel+" participant "+user.getId());
      return Map.of("status","FAILED","participantId",user.getId(),"message","Delivery could not be confirmed. Verify the contact details and provider.");
    }
  }

  @Transactional
  public void readNotification(String name, Long id) {
    var a = actor(name);
    var n = find(MeetingNotification.class, id, true);
    if (!n.user.getId().equals(a.user.getId()))
      throw new AccessDeniedException("Notification belongs to another user");
    n.readAt = Instant.now();
  }

  @Transactional
  public void maintenance() {
    var now = Instant.now();
    for (var id :
        em.createQuery(
                "select m.id from Meeting m where m.status in ('SCHEDULED','ONGOING')", Long.class)
            .getResultList()) {
      var m = find(Meeting.class, id, true);
      if (!m.endsAt.isAfter(now)) {
        m.status = "COMPLETED";
        m.updatedAt = now;
        closeAll(m);
        event(m, m.organizer, "EXPIRED", "Scheduled end reached");
        notify(m, "ENDED");
      } else if (m.status.equals("SCHEDULED") && !m.startsAt.isAfter(now.plusSeconds(600)))
        notify(m, "STARTS_SOON");
    }
    for (var s :
        em.createQuery(
                "select s from MeetingAttendance s where s.leftAt is null and s.lastSeenAt<:cutoff",
                MeetingAttendance.class)
            .setParameter("cutoff", now.minusSeconds(90))
            .getResultList()) s.leftAt = min(s.lastSeenAt.plusSeconds(35), s.meeting.endsAt);
  }
}
