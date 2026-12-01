package com.pharmasafe.education;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.stereotype.Component;

/**
 * Version 2 educational work specifications. Calculated evidence never replaces professional
 * review.
 */
@Component
public class IndustryWorkbench {
  public record Field(
      String key, String label, String type, boolean required, List<String> choices, int max) {}

  public record Spec(
      int version,
      String domain,
      String stage,
      String purpose,
      List<String> steps,
      List<Field> fields,
      String limitation) {}

  private Field text(String k, String l) {
    return new Field(
        k,
        l,
        "text",
        true,
        List.of(),
        k.equals("sourceReference")
            ? 255
            : Set.of("authority", "targetMedicine").contains(k)
                ? 128
                : k.equals("targetEvent") ? 200 : 1500);
  }

  private Field optional(String k, String l) {
    return new Field(k, l, "text", false, List.of(), 1500);
  }

  private Field number(String k, String l) {
    return new Field(k, l, "number", true, List.of(), 1000000000);
  }

  private Field date(String k, String l, boolean required) {
    return new Field(k, l, "date", required, List.of(), 10);
  }

  private Field choice(String k, String l, String... values) {
    return new Field(k, l, "select", true, List.of(values), 100);
  }

  private Field yes(String k, String l) {
    return choice(k, l, "Yes", "No");
  }

  private final EducationDomains domains;

  public IndustryWorkbench(EducationDomains domains) {
    this.domains = domains;
  }

  public Spec spec(String domain, String stage) {
    if (!domains.get(domain).stages().contains(stage))
      throw new IllegalArgumentException("Choose an assigned domain stage");
    List<Field> fields =
        switch (domain) {
          case "ROLE_CASE_PROCESSOR" ->
              List.of(
                  text("sourceReference", "Source document / training case reference"),
                  yes("patientIdentified", "Identifiable patient present"),
                  yes("reporterIdentified", "Identifiable reporter present"),
                  yes("drugIdentified", "Suspected medicine present"),
                  yes("eventIdentified", "Adverse event present"),
                  choice(
                      "duplicateDecision",
                      "Duplicate review decision",
                      "Not duplicate",
                      "Possible duplicate",
                      "Confirmed duplicate"),
                  optional("duplicateReference", "Related case reference when duplicate suspected"),
                  text(
                      "codingReference",
                      "Coding reference and dictionary version (or not coded with reason)"),
                  optional("followUpPlan", "Missing-information follow-up plan"));
          case "ROLE_MEDICAL_REVIEWER" ->
              List.of(
                  text("sourceReference", "Clinical case / source revision reference"),
                  choice(
                      "causalityMethod",
                      "Causality assessment method",
                      "WHO-UMC",
                      "Naranjo",
                      "Clinical judgement"),
                  choice(
                      "seriousnessCriterion",
                      "Seriousness criterion",
                      "Death",
                      "Life threatening",
                      "Hospitalisation",
                      "Disability",
                      "Congenital anomaly",
                      "Other medically important",
                      "None",
                      "Insufficient information"),
                  text("referenceLabel", "Reference safety information and version"),
                  choice(
                      "temporalRelationship",
                      "Temporal relationship",
                      "Compatible",
                      "Incompatible",
                      "Unknown"),
                  text("alternativeCauses", "Alternative causes and confounders considered"),
                  choice(
                      "medicalDecision",
                      "Medical disposition",
                      "Accept for next review",
                      "Return for clarification"),
                  optional("clarificationPlan", "Clarification / follow-up action"));
          case "ROLE_QUALITY_REVIEWER" ->
              List.of(
                  text("sourceReference", "Case revision and checklist reference"),
                  number("checksReviewed", "Number of checklist checks performed"),
                  number("findingsCount", "Number of discrepancies found"),
                  number("criticalCount", "Number of critical discrepancies"),
                  choice("qcDisposition", "QC disposition", "Pass", "Return for correction"),
                  optional("capaPlan", "Corrective action and prevention plan"),
                  optional("actionOwner", "Corrective action owner"),
                  date("targetDate", "Corrective action target date", false));
          case "ROLE_SAFETY_MANAGER" ->
              List.of(
                  date("periodStart", "Reporting period start", true),
                  date("periodEnd", "Reporting period end", true),
                  number("openingBacklog", "Opening backlog"),
                  number("receivedCount", "Work received in this period"),
                  number("completedCount", "Work completed in this period"),
                  number("overdueCount", "Outstanding work overdue"),
                  number("highPriorityCount", "Outstanding high-priority work"),
                  optional("escalationPlan", "Escalation, named owner and next action"));
          case "ROLE_REPORTING_SPECIALIST" ->
              List.of(
                  text("authority", "Target authority / reporting destination"),
                  choice("reportType", "Report type", "Initial", "Follow-up"),
                  date("dayZero", "Day zero / receipt date", true),
                  number("ruleDays", "Applicable calendar-day reporting interval"),
                  text("ruleBasis", "Applicable rule, jurisdiction and version"),
                  choice(
                      "submissionStatus",
                      "Recorded submission status",
                      "Prepared",
                      "Sent",
                      "Acknowledged",
                      "Rejected"),
                  date("submittedDate", "Actual submission date", false),
                  optional("ackReference", "Acknowledgement or rejection reference"));
          case "ROLE_AUDITOR" ->
              List.of(
                  text("scopeReference", "Audit scope, control and evidence reference"),
                  number("populationCount", "Records in the audit population"),
                  number("sampleCount", "Records sampled"),
                  number("findingsCount", "Audit findings recorded"),
                  number("criticalCount", "Critical audit findings"),
                  choice(
                      "independence",
                      "Independence declaration",
                      "Independent review",
                      "Conflict disclosed"),
                  optional("conflictDisclosure", "Conflict and mitigation disclosure"),
                  optional("actionOwner", "Finding action owner"),
                  date("targetDate", "Finding follow-up target date", false));
          case "ROLE_PV_ANALYST" ->
              List.of(
                  text("dataSource", "Dataset reference and extraction criteria"),
                  text("targetMedicine", "Target medicine name"),
                  text("targetEvent", "Target event / reaction name"),
                  date("extractionDate", "Dataset extraction date", true),
                  date("periodStart", "Observation period start", true),
                  date("periodEnd", "Observation period end", true),
                  choice(
                      "analysisUnit", "Deduplicated analysis unit", "Individual cases", "Reports"),
                  number("excludedDuplicates", "Duplicates excluded before these counts"),
                  number("a", "A: target medicine + target event"),
                  number("b", "B: target medicine + other events"),
                  number("c", "C: other medicines + target event"),
                  number("d", "D: other medicines + other events"),
                  choice(
                      "signalRecommendation",
                      "Analyst recommendation",
                      "No escalation",
                      "Further evaluation",
                      "Escalate for assessment"));
          default -> throw new IllegalArgumentException("Unsupported domain");
        };
    Set<String> requiredKeys =
        switch (stage) {
          case "Case intake", "Minimum criteria validation" ->
              Set.of(
                  "sourceReference",
                  "patientIdentified",
                  "reporterIdentified",
                  "drugIdentified",
                  "eventIdentified");
          case "Duplicate review" -> Set.of("sourceReference", "duplicateDecision");
          case "Medical coding" -> Set.of("sourceReference", "codingReference");
          case "Clinical source review" ->
              Set.of(
                  "sourceReference", "referenceLabel", "temporalRelationship", "alternativeCauses");
          case "Causality assessment" ->
              Set.of(
                  "sourceReference",
                  "causalityMethod",
                  "temporalRelationship",
                  "alternativeCauses");
          case "Expectedness review" -> Set.of("sourceReference", "referenceLabel");
          case "Workload planning" ->
              Set.of(
                  "periodStart", "periodEnd", "openingBacklog", "receivedCount", "completedCount");
          case "Reporting eligibility" -> Set.of("authority", "reportType", "dayZero", "ruleBasis");
          case "Timeline assessment" -> Set.of("authority", "dayZero", "ruleDays", "ruleBasis");
          case "Audit planning", "Evidence tracing" ->
              Set.of("scopeReference", "populationCount", "sampleCount", "independence");
          case "Analysis planning" ->
              Set.of(
                  "dataSource",
                  "targetMedicine",
                  "targetEvent",
                  "extractionDate",
                  "periodStart",
                  "periodEnd",
                  "analysisUnit");
          case "Case-series review" ->
              Set.of(
                  "dataSource",
                  "targetMedicine",
                  "targetEvent",
                  "extractionDate",
                  "periodStart",
                  "periodEnd",
                  "analysisUnit",
                  "excludedDuplicates");
          case "Trend analysis" ->
              Set.of(
                  "dataSource",
                  "targetMedicine",
                  "targetEvent",
                  "extractionDate",
                  "periodStart",
                  "periodEnd",
                  "analysisUnit",
                  "excludedDuplicates",
                  "a",
                  "b",
                  "c",
                  "d");
          default ->
              fields.stream()
                  .filter(Field::required)
                  .map(Field::key)
                  .collect(java.util.stream.Collectors.toSet());
        };
    fields =
        fields.stream()
            .map(
                f ->
                    new Field(
                        f.key, f.label, f.type, requiredKeys.contains(f.key), f.choices, f.max))
            .toList();
    String purpose =
        switch (domain) {
          case "ROLE_CASE_PROCESSOR" ->
              "Trace the source, verify minimum case criteria, review possible duplicates and"
                  + " document coding provenance.";
          case "ROLE_MEDICAL_REVIEWER" ->
              "Record a source-based medical assessment, explicit reasoning and a review"
                  + " disposition.";
          case "ROLE_QUALITY_REVIEWER" ->
              "Reconcile source and case data, quantify discrepancies and assign corrective"
                  + " action.";
          case "ROLE_SAFETY_MANAGER" ->
              "Reconcile workload movement, identify overdue/high-priority work and document"
                  + " escalation.";
          case "ROLE_REPORTING_SPECIALIST" ->
              "Document the applicable reporting rule, calculate its deadline and retain"
                  + " submission/acknowledgement evidence.";
          case "ROLE_AUDITOR" ->
              "Define a reproducible sample, trace control evidence and assign finding follow-up"
                  + " independently.";
          default ->
              "Define a deduplicated comparator dataset, compute exploratory disproportionality and"
                  + " document a signal-review recommendation.";
        };
    return new Spec(
        2,
        domain,
        stage,
        purpose,
        List.of(
            "Read the assigned source and instructions for: " + stage,
            "Complete the structured evidence and the domain narrative",
            "Calculate/check results; explain limitations and unresolved issues",
            "Submit for an authorized review; respond to returned-work feedback"),
        fields,
        domain.equals("ROLE_PV_ANALYST")
            ? "PRR/ROR are exploratory disproportionality measures, not incidence, proof of"
                + " causality or validated signals. Counts require independent source"
                + " verification."
            : domain.equals("ROLE_REPORTING_SPECIALIST")
                ? "The interval is supplied from an explicitly documented rule. No universal"
                    + " jurisdictional deadline or live regulatory transmission is assumed."
                : "Training workbench inspired by operational PV practice. Decisions require a"
                    + " qualified reviewer; no licensed dictionary or regulatory-system"
                    + " integration is implied.");
  }

  public Map<String, Object> evaluate(
      String domain, String stage, Map<String, String> input, boolean complete) {
    var spec = spec(domain, stage);
    var v = input == null ? Map.<String, String>of() : input;
    if (v.size() > 32) throw new IllegalArgumentException("Too many workbook fields");
    var names = spec.fields.stream().map(Field::key).toList();
    if (!names.containsAll(v.keySet()))
      throw new IllegalArgumentException("Workbook fields belong to another domain");
    var missing = new ArrayList<String>();
    for (var f : spec.fields) {
      String value = v.getOrDefault(f.key, "");
      if (value == null
          || value.length() > 3000
          || value.chars().anyMatch(c -> c < 32 && c != 10 && c != 13 && c != 9))
        throw new IllegalArgumentException("Invalid " + f.label);
      if (value.isBlank()) {
        if (f.required) missing.add(f.label);
        continue;
      }
      if (f.type.equals("number")) {
        if (!value.matches("[0-9]{1,10}") || Long.parseLong(value) > f.max)
          throw new IllegalArgumentException(
              "Enter a whole number from 0 to " + f.max + " for " + f.label);
      } else if (f.type.equals("date")) {
        try {
          if (!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) throw new IllegalArgumentException();
          LocalDate.parse(value);
        } catch (Exception e) {
          throw new IllegalArgumentException("Enter a valid date for " + f.label);
        }
      } else if (f.type.equals("select")) {
        if (!f.choices.contains(value))
          throw new IllegalArgumentException("Select a valid " + f.label);
      } else if (value.length() > f.max)
        throw new IllegalArgumentException("Maximum " + f.max + " characters for " + f.label);
    }
    if (complete && !missing.isEmpty())
      throw new IllegalArgumentException("Complete structured work: " + String.join(", ", missing));
    var out = new LinkedHashMap<String, Object>();
    out.put("readiness", missing.isEmpty() ? "Ready for review" : "Incomplete evidence");
    out.put("missingFields", missing);
    out.put("interpretation", spec.limitation);
    range(v, "periodStart", "periodEnd");
    switch (domain) {
      case "ROLE_CASE_PROCESSOR" -> {
        if (has(
            v, "patientIdentified", "reporterIdentified", "drugIdentified", "eventIdentified")) {
          boolean valid =
              List.of(
                      "patientIdentified",
                      "reporterIdentified",
                      "drugIdentified",
                      "eventIdentified")
                  .stream()
                  .allMatch(k -> v.get(k).equals("Yes"));
          out.put(
              "minimumCriteria",
              valid
                  ? "Four minimum criteria present"
                  : "Invalid/incomplete case: obtain follow-up");
          if (!valid)
            need(
                v,
                "followUpPlan",
                "Document the missing-information follow-up plan",
                complete,
                missing);
        }
        if (has(v, "duplicateDecision") && !v.get("duplicateDecision").equals("Not duplicate"))
          need(
              v,
              "duplicateReference",
              "Reference the possible/confirmed duplicate",
              complete,
              missing);
        out.put(
            "caseAdvance",
            "A reviewer must resolve validity and duplicate findings before case advancement");
      }
      case "ROLE_MEDICAL_REVIEWER" -> {
        if ("Return for clarification".equals(v.get("medicalDecision")))
          need(v, "clarificationPlan", "Record the clarification action", complete, missing);
        out.put("assessmentMethod", v.getOrDefault("causalityMethod", "Not recorded"));
        out.put("disposition", v.getOrDefault("medicalDecision", "Not recorded"));
      }
      case "ROLE_QUALITY_REVIEWER" -> {
        if (has(v, "checksReviewed", "findingsCount", "criticalCount")) {
          long checks = n(v, "checksReviewed"),
              findings = n(v, "findingsCount"),
              critical = n(v, "criticalCount");
          if (checks == 0 || critical > findings)
            throw new IllegalArgumentException(
                "At least one QC check is required; critical findings cannot exceed all findings");
          if (findings > 0 && "Pass".equals(v.get("qcDisposition")))
            throw new IllegalArgumentException(
                "Unresolved QC findings cannot receive a Pass disposition");
          if (findings > 0) {
            need(v, "capaPlan", "Document corrective and preventive actions", complete, missing);
            need(v, "actionOwner", "Assign a corrective action owner", complete, missing);
            need(v, "targetDate", "Set the corrective action target date", complete, missing);
          }
          out.put("checksReviewed", checks);
          out.put("findings", findings);
          out.put("criticalFindings", critical);
          out.put("disposition", v.getOrDefault("qcDisposition", "Not recorded"));
        }
      }
      case "ROLE_SAFETY_MANAGER" -> {
        if (has(v, "openingBacklog", "receivedCount", "completedCount")) {
          long total = n(v, "openingBacklog") + n(v, "receivedCount"),
              done = n(v, "completedCount"),
              remaining = total - done;
          if (remaining < 0)
            throw new IllegalArgumentException("Completed work cannot exceed available work");
          out.put("remainingBacklog", remaining);
          out.put("completionPercent", total == 0 ? 0 : round(100.0 * done / total));
          if (has(v, "overdueCount")) {
            long late = n(v, "overdueCount");
            if (late > remaining)
              throw new IllegalArgumentException("Overdue work cannot exceed remaining work");
            out.put("overduePercent", remaining == 0 ? 0 : round(100.0 * late / remaining));
          }
          if (has(v, "highPriorityCount") && n(v, "highPriorityCount") > remaining)
            throw new IllegalArgumentException("High-priority work cannot exceed remaining work");
          if (has(v, "overdueCount") && n(v, "overdueCount") > 0
              || has(v, "highPriorityCount") && n(v, "highPriorityCount") > 0)
            need(
                v,
                "escalationPlan",
                "Record escalation, owner and next action for outstanding priority work",
                complete,
                missing);
        }
      }
      case "ROLE_REPORTING_SPECIALIST" -> {
        if ("Prepared".equals(v.get("submissionStatus"))
            && (has(v, "submittedDate") || has(v, "ackReference")))
          throw new IllegalArgumentException(
              "Prepared work cannot claim an actual submission date or acknowledgement");
        if (has(v, "dayZero", "ruleDays")) {
          long days = n(v, "ruleDays");
          if (days < 1 || days > 365)
            throw new IllegalArgumentException(
                "Choose a documented reporting interval from 1 to 365 calendar days");
          LocalDate zero = LocalDate.parse(v.get("dayZero")), due = zero.plusDays(days);
          out.put("calculatedDueDate", due.toString());
          out.put("ruleCalendarDays", days);
          if (has(v, "submittedDate")) {
            LocalDate sent = LocalDate.parse(v.get("submittedDate"));
            if (sent.isBefore(zero))
              throw new IllegalArgumentException("Submission cannot precede day zero");
            out.put("daysFromDayZero", ChronoUnit.DAYS.between(zero, sent));
            out.put(
                "timeliness",
                sent.isAfter(due) ? "Late against supplied rule" : "Within supplied rule");
          } else
            out.put(
                "daysRemainingAtCalculation",
                ChronoUnit.DAYS.between(LocalDate.now(ZoneOffset.UTC), due));
        }
        if (has(v, "submissionStatus") && !v.get("submissionStatus").equals("Prepared"))
          need(v, "submittedDate", "Record the actual submission date", complete, missing);
        if (Set.of("Acknowledged", "Rejected").contains(v.getOrDefault("submissionStatus", "")))
          need(v, "ackReference", "Record acknowledgement/rejection evidence", complete, missing);
        out.put(
            "transmission",
            "User-recorded evidence; this workbench does not transmit reports to authorities");
      }
      case "ROLE_AUDITOR" -> {
        if (has(v, "populationCount", "sampleCount")) {
          long population = n(v, "populationCount"), sample = n(v, "sampleCount");
          if (population == 0 || sample == 0 || sample > population)
            throw new IllegalArgumentException("Use a non-empty sample within its population");
          out.put("sampleCoveragePercent", round(100.0 * sample / population));
        }
        if (has(v, "findingsCount")) {
          long findings = n(v, "findingsCount");
          out.put("findings", findings);
          if (has(v, "criticalCount")) {
            long critical = n(v, "criticalCount");
            if (critical > findings)
              throw new IllegalArgumentException("Critical findings cannot exceed all findings");
            out.put("criticalFindings", critical);
          }
          if (findings > 0) {
            need(v, "actionOwner", "Assign a finding action owner", complete, missing);
            need(v, "targetDate", "Set a finding follow-up target date", complete, missing);
          }
        }
        if ("Conflict disclosed".equals(v.get("independence")))
          need(
              v,
              "conflictDisclosure",
              "Explain the conflict and its mitigation",
              complete,
              missing);
      }
      case "ROLE_PV_ANALYST" -> {
        range(v, "periodEnd", "extractionDate");
        if (has(v, "a", "b", "c", "d")) {
          var metrics =
              com.pharmasafe.analytics.DisproportionalityCalculator.calculate(
                  n(v, "a"), n(v, "b"), n(v, "c"), n(v, "d"));
          if (!Boolean.TRUE.equals(metrics.get("estimable"))) {
            if (complete)
              throw new IllegalArgumentException(
                  "Disproportionality requires non-zero row and column totals");
            missing.add("Disproportionality requires non-zero row and column totals");
          }
          out.putAll(metrics);
        }
        out.put(
            "decisionAuthority",
            "Analyst recommendation requires independent clinical/signal review");
      }
      default -> throw new IllegalArgumentException("Unsupported domain");
    }
    out.put("readiness", missing.isEmpty() ? "Ready for review" : "Incomplete evidence");
    var result = new LinkedHashMap<String, Object>();
    result.put("version", 2);
    result.put("calculatedAtUtc", Instant.now().toString());
    result.put("domain", domain);
    result.put("stage", stage);
    result.put("inputs", new LinkedHashMap<>(v));
    result.put("outputs", out);
    return result;
  }

  private static boolean has(Map<String, String> v, String... keys) {
    return Arrays.stream(keys).allMatch(k -> v.get(k) != null && !v.get(k).isBlank());
  }

  private static long n(Map<String, String> v, String k) {
    return Long.parseLong(v.get(k));
  }

  private static void need(
      Map<String, String> v, String k, String message, boolean complete, List<String> missing) {
    if (!has(v, k)) {
      if (complete) throw new IllegalArgumentException(message);
      missing.add(message);
    }
  }

  private static void range(Map<String, String> v, String from, String to) {
    if (has(v, from, to) && LocalDate.parse(v.get(from)).isAfter(LocalDate.parse(v.get(to))))
      throw new IllegalArgumentException(
          "Date order is invalid: " + from + " must be on or before " + to);
  }

  private static double round(double value) {
    return Math.round(value * 10000.0) / 10000.0;
  }
}
