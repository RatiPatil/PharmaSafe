package com.pharmasafe.analytics;

import com.fasterxml.jackson.databind.*;
import com.pharmasafe.administration.AdminScope;
import com.pharmasafe.entity.*;
import com.pharmasafe.repository.*;
import com.pharmasafe.service.*;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(readOnly = true)
public class PvAnalysisService {
  public static final String ROLE = "ROLE_PV_ANALYST";
  private final PvCaseSeriesService seriesService;
  private final PvSeriesCaseRepository seriesMembers;
  private final PvAnalysisReviewRepository reviews;
  private final AdminScope access;
  private final UserRepository users;
  private final SafetyCaseRepository cases;
  private final PvAnalysisRepository records;
  private final ObjectMapper json;
  private final CasePdfRenderer renderer;
  private final AuditService audit;
  @PersistenceContext private EntityManager em;

  public PvAnalysisService(
      AdminScope a,
      UserRepository u,
      SafetyCaseRepository c,
      PvAnalysisRepository r,
      ObjectMapper j,
      CasePdfRenderer p,
      AuditService au,
      PvCaseSeriesService ss,
      PvSeriesCaseRepository sm,
      PvAnalysisReviewRepository rr) {
    seriesService = ss;
    seriesMembers = sm;
    reviews = rr;
    access = a;
    users = u;
    cases = c;
    records = r;
    json = j;
    renderer = p;
    audit = au;
  }

  public record Create(
      @NotBlank @Size(max = 160) String title,
      @NotBlank @Size(max = 3000) String objective,
      @NotBlank @Size(max = 5000) String findings,
      @NotBlank @Size(max = 3000) String recommendation,
      @Size(max = 64) String caseNumber,
      @Pattern(regexp = "|[a-f0-9-]{36}") String seriesId,
      @Pattern(regexp = "|[a-f0-9-]{36}") String supersedesId,
      @Size(max = 128) String targetProduct,
      @Size(max = 200) String targetReaction) {}

  private User actor(String username) {
    User u = access.actor(username);
    if (!Set.of(ROLE, "ROLE_SAFETY_MANAGER", "ROLE_ADMIN", "ROLE_SCOPED_ADMIN")
        .contains(u.getRole())) throw new AccessDeniedException("PV analytics access is required");
    if (AdminScope.isRoleAdmin(u)) access.role(username, ROLE);
    return u;
  }

  private Specification<PvAnalysisRecord> scope(User actor, Long userId) {
    if (ROLE.equals(actor.getRole()) && userId != null && !userId.equals(actor.getId()))
      throw new AccessDeniedException("Only your own analysis records are available");
    if (userId != null) {
      var target =
          users
              .findById(userId)
              .orElseThrow(() -> new EntityNotFoundException("Analyst not found"));
      if (!ROLE.equals(target.getRole()))
        throw new AccessDeniedException("Select a PV Analyst employee");
    }
    return (r, q, c) ->
        ROLE.equals(actor.getRole())
            ? c.equal(r.get("analyst").get("id"), actor.getId())
            : userId == null ? c.conjunction() : c.equal(r.get("analyst").get("id"), userId);
  }

  private Map<String, Long> distribution(String association, String attribute) {
    var cb = em.getCriteriaBuilder();
    var query = cb.createTupleQuery();
    var root = query.from(SafetyCase.class);
    var node = root.join(association);
    query
        .multiselect(node.get(attribute), cb.countDistinct(root))
        .where(
            association.equals("products")
                ? cb.and(
                    root.get("workflowState").in("Approved", "Locked", "Closed"),
                    cb.equal(node.get("productType"), "Suspect"))
                : root.get("workflowState").in("Approved", "Locked", "Closed"))
        .groupBy(node.get(attribute))
        .orderBy(cb.desc(cb.countDistinct(root)), cb.asc(node.get(attribute)));
    Map<String, Long> result = new LinkedHashMap<>();
    for (var row : em.createQuery(query).setMaxResults(20).getResultList())
      result.put(
          row.get(0) == null ? "Not recorded" : row.get(0).toString(),
          ((Number) row.get(1)).longValue());
    return result;
  }

  public Map<String, Object> trends(String username) {
    actor(username);
    Map<String, Object> v = new LinkedHashMap<>();
    v.put("scope", "Reviewed cases: Approved, Locked and Closed");
    v.put("generatedAt", Instant.now());
    v.put(
        "reviewedCases",
        cases.count((r, q, c) -> r.get("workflowState").in("Approved", "Locked", "Closed")));
    v.put("products", distribution("products", "productName"));
    v.put("reactions", distribution("events", "eventVerbatim"));
    v.put("outcomes", distribution("events", "outcome"));
    v.put(
        "interpretation",
        "Distinct case counts per category; categories may overlap. Spontaneous report counts do"
            + " not measure incidence or establish causality. These are descriptive trends, not"
            + " validated signals.");
    return v;
  }

  public record QuantitativeInput(
      @NotBlank @Size(max = 128) String targetProduct,
      @NotBlank @Size(max = 200) String targetReaction) {}

  public Map<String, Object> quantitative(
      String username, String seriesId, QuantitativeInput input) {
    var actor = actor(username);
    var source = seriesService.readable(seriesId, actor);
    if (input.targetProduct() == null
        || input.targetProduct().isBlank()
        || input.targetReaction() == null
        || input.targetReaction().isBlank())
      throw new IllegalArgumentException("Enter both exact target medicine and event names");
    try {
      var rows = json.readTree(source.getSnapshotJson()).path("caseListing");
      long a = 0, b = 0, c = 0, d = 0, excluded = 0;
      for (var row : rows) {
        if (!hasNamedValue(row.path("products")) || !hasNamedValue(row.path("reactions"))) {
          excluded++;
          continue;
        }
        boolean product = contains(row.path("products"), input.targetProduct()),
            event = contains(row.path("reactions"), input.targetReaction());
        if (product && event) a++;
        else if (product) b++;
        else if (event) c++;
        else d++;
      }
      var outputs = DisproportionalityCalculator.calculate(a, b, c, d);
      return Map.of(
          "targetProduct",
          input.targetProduct().trim(),
          "targetReaction",
          input.targetReaction().trim(),
          "seriesId",
          source.id,
          "seriesName",
          source.name,
          "sourcePdfSha256",
          source.pdfSha256,
          "excludedIncompleteCases",
          excluded,
          "counts",
          Map.of("a", a, "b", b, "c", c, "d", d),
          "outputs",
          outputs,
          "interpretation",
          "Exact, case-insensitive names and one case per cell within the frozen cohort."
              + " Co-occurrence is not drug-event attribution. Selection bias, sparse data and"
              + " confounding require independent review; these are not incidence rates or"
              + " validated signals.");
    } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
      throw new IllegalStateException("Stored cohort cannot be read", e);
    }
  }

  private boolean hasNamedValue(JsonNode values) {
    for (var value : values) if (!value.asText().isBlank()) return true;
    return false;
  }

  private boolean contains(JsonNode values, String target) {
    for (var value : values) if (value.asText().trim().equalsIgnoreCase(target.trim())) return true;
    return false;
  }

  private Map<String, Object> view(PvAnalysisRecord r) {
    var v = new LinkedHashMap<String, Object>();
    v.put("id", r.id);
    if (r.snapshotJson != null && !r.snapshotJson.isBlank())
      try {
        var old = json.readTree(r.snapshotJson);
        if (old.has("quantitativeReview"))
          v.put("quantitativeReview", json.convertValue(old.get("quantitativeReview"), Map.class));
      } catch (Exception e) {
        throw new IllegalStateException("Stored analysis snapshot cannot be read", e);
      }

    v.put("title", r.title);
    v.put("objective", r.objective);
    v.put("findings", r.findings);
    v.put("recommendation", r.recommendation);
    v.put("analyst", r.analyst.getFullName());
    v.put("username", r.analyst.getUsername());
    v.put("staffCode", r.analyst.getStaffCode());
    v.put("createdAt", r.createdAt);
    v.put("caseNumber", r.safetyCase == null ? null : r.safetyCase.getCaseNumber());
    v.put("sha256", r.pdfSha256);
    v.put("seriesId", r.series == null ? null : r.series.getId());
    v.put("seriesName", r.series == null ? null : r.series.getName());
    v.put("supersedesId", r.supersedesId);
    v.put("supersededById", records.findFirstBySupersedesId(r.id).map(vv -> vv.id).orElse(null));
    var latest = reviews.findFirstByAnalysisIdOrderByIdDesc(r.id).orElse(null);
    v.put("reviewStatus", latest == null ? "AWAITING_REVIEW" : latest.outcome);
    v.put("latestReviewId", latest == null ? 0 : latest.id);
    return v;
  }

  public Page<Map<String, Object>> list(String username, Long userId, int page) {
    var a = actor(username);
    return records
        .findAll(
            scope(a, userId),
            PageRequest.of(
                Math.max(0, page), 20, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"))))
        .map(this::view);
  }

  public Map<String, Object> workSummary(String username, Long userId) {
    var a = actor(username);
    var scoped = scope(a, userId);
    Long owner = ROLE.equals(a.getRole()) ? a.getId() : userId;
    return Map.of(
        "totalReports",
        records.count(scoped),
        "awaitingReview",
        records.countCurrentReviewState(owner, "AWAITING_REVIEW"),
        "returned",
        records.countCurrentReviewState(owner, "RETURNED"),
        "followUpRequired",
        records.countCurrentReviewState(owner, "FOLLOW_UP_REQUIRED"),
        "acknowledged",
        records.countCurrentReviewState(owner, "ACKNOWLEDGED"));
  }

  @Transactional(isolation = Isolation.REPEATABLE_READ)
  public Map<String, Object> create(String username, Create d) {
    var a = actor(username);
    if (!ROLE.equals(a.getRole()))
      throw new AccessDeniedException("Only a PV Analyst can author an analysis");
    var r = new PvAnalysisRecord();
    r.id = UUID.randomUUID().toString();
    r.analyst = a;
    r.title = d.title().trim();
    r.objective = d.objective().trim();
    r.findings = d.findings().trim();
    r.recommendation = d.recommendation().trim();
    r.createdAt = Instant.now();
    if (d.caseNumber() != null && !d.caseNumber().isBlank()) {
      r.safetyCase =
          cases
              .findByCaseNumberIgnoreCase(d.caseNumber().trim())
              .orElseThrow(() -> new EntityNotFoundException("Case not found"));
      if (!Set.of("Approved", "Locked", "Closed").contains(r.safetyCase.getWorkflowState()))
        throw new AccessDeniedException("Only reviewed cases may be linked");
    }
    if (d.seriesId() != null && !d.seriesId().isBlank()) {
      r.series = seriesService.readable(d.seriesId(), a);
      if (!r.series.getAnalyst().getId().equals(a.getId()))
        throw new AccessDeniedException("Use your own saved case series");
      if (r.safetyCase != null
          && !seriesMembers.existsBySeriesIdAndSafetyCaseId(r.series.getId(), r.safetyCase.getId()))
        throw new IllegalArgumentException(
            "The linked case must belong to the selected case series");
    }
    if (d.supersedesId() != null && !d.supersedesId().isBlank()) {
      var old =
          records
              .lockById(d.supersedesId())
              .orElseThrow(() -> new EntityNotFoundException("Previous analysis not found"));
      if (!old.analyst.getId().equals(a.getId()))
        throw new AccessDeniedException("Only your own analysis can be revised");
      var last = reviews.findFirstByAnalysisIdOrderByIdDesc(old.id).orElse(null);
      if (last == null || !Set.of("RETURNED", "FOLLOW_UP_REQUIRED").contains(last.outcome))
        throw new IllegalArgumentException(
            "The previous report must have a returned or follow-up review");
      if (records.findFirstBySupersedesId(old.id).isPresent())
        throw new org.springframework.web.server.ResponseStatusException(
            org.springframework.http.HttpStatus.CONFLICT,
            "This analysis already has a replacement");
      r.supersedesId = old.id;
    }
    var snapshot = json.createObjectNode();
    var control = snapshot.putObject("documentControl");
    control.put("documentKind", "PV_ANALYSIS");
    control.put("documentId", r.id);
    control.put("reportId", "PV-" + r.id);
    control.put("generatedBy", username);
    control.put("generatedAtUtc", r.createdAt.toString());
    control.put("finalDocument", false);
    snapshot.set("analysis", json.valueToTree(view(r)));
    if (r.series == null) snapshot.set("reviewedCaseTrends", json.valueToTree(trends(username)));
    else
      try {
        snapshot.set("frozenCaseSeries", json.readTree(r.series.getSnapshotJson()));
      } catch (Exception e) {
        throw new IllegalStateException("Stored case-series evidence is unreadable", e);
      }
    if (d.targetProduct() != null && !d.targetProduct().isBlank()
        || d.targetReaction() != null && !d.targetReaction().isBlank()) {
      if (r.series == null)
        throw new IllegalArgumentException(
            "Select a saved comparator case series for quantitative analysis");
      var quantitative =
          quantitative(
              username, r.series.id, new QuantitativeInput(d.targetProduct(), d.targetReaction()));
      var outputs = (Map<?, ?>) quantitative.get("outputs");
      if (!Boolean.TRUE.equals(outputs.get("estimable")))
        throw new IllegalArgumentException(
            "The selected cohort cannot estimate disproportionality; use a broader comparator"
                + " population");
      snapshot.set("quantitativeReview", json.valueToTree(quantitative));
    }
    snapshot.put(
        "reviewRoute",
        "Available to the Safety Manager and PV Analyst administration for evaluation; not a"
            + " clinical decision or regulatory submission.");
    try {
      r.snapshotJson = json.writeValueAsString(snapshot);
      byte[] source = r.snapshotJson.getBytes(StandardCharsets.UTF_8);
      r.pdfBytes = renderer.render(snapshot, source);
      r.pdfSha256 = hash(r.pdfBytes);
    } catch (java.io.IOException e) {
      throw new org.springframework.web.server.ResponseStatusException(
          org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR,
          "Analysis PDF generation failed; no analysis was saved",
          e);
    }
    records.saveAndFlush(r);
    audit.logAccountEvent(
        "PV_ANALYSIS_CREATED", username, "PV analysis " + r.id + "; staff=" + a.getStaffCode());
    return view(r);
  }

  private String hash(byte[] bytes) {
    try {
      return HexFormat.of()
          .formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  @Transactional
  public CaseDocumentService.Download download(String username, String id) {
    var a = actor(username);
    var r =
        records.findById(id).orElseThrow(() -> new EntityNotFoundException("Analysis not found"));
    if (ROLE.equals(a.getRole()) && !r.analyst.getId().equals(a.getId()))
      throw new AccessDeniedException("Analysis is outside your scope");
    if (!hash(r.pdfBytes).equals(r.pdfSha256))
      throw new IllegalStateException("Analysis PDF integrity verification failed");
    audit.logAccountEvent("PV_ANALYSIS_DOWNLOADED", username, "PV analysis " + id);
    return new CaseDocumentService.Download("PV-analysis-" + id + ".pdf", r.pdfBytes, r.pdfSha256);
  }
}
