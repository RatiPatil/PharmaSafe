package com.pharmasafe.education;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class IndustryWorkbenchTest {
  final IndustryWorkbench work = new IndustryWorkbench(new EducationDomains());

  @SuppressWarnings("unchecked")
  Map<String, Object> outputs(String domain, Map<String, String> input) {
    return (Map<String, Object>)
        work.evaluate(
                domain,
                new EducationDomains()
                    .get(domain)
                    .stages()
                    .get(new EducationDomains().get(domain).stages().size() - 1),
                input,
                true)
            .get("outputs");
  }

  static Map<String, String> fixture(String domain) {
    var v = new LinkedHashMap<String, String>();
    var w = new IndustryWorkbench(new EducationDomains());
    for (var f : w.spec(domain, new EducationDomains().get(domain).stages().get(0)).fields()) {
      v.put(
          f.key(),
          switch (f.type()) {
            case "select" -> f.choices().get(0);
            case "date" ->
                f.key().equals("periodStart") || f.key().equals("dayZero")
                    ? "2026-01-01"
                    : f.key().equals("periodEnd") ? "2026-01-31" : "2026-02-01";
            case "number" -> "0";
            default -> "Synthetic source and documented rationale";
          });
    }
    switch (domain) {
      case "ROLE_QUALITY_REVIEWER" -> v.put("checksReviewed", "10");
      case "ROLE_SAFETY_MANAGER" -> {
        v.put("openingBacklog", "20");
        v.put("receivedCount", "10");
        v.put("completedCount", "5");
      }
      case "ROLE_REPORTING_SPECIALIST" -> {
        v.put("ruleDays", "15");
        v.put("submittedDate", "");
        v.put("ackReference", "");
      }
      case "ROLE_AUDITOR" -> {
        v.put("populationCount", "100");
        v.put("sampleCount", "10");
      }
      case "ROLE_PV_ANALYST" -> {
        v.put("a", "10");
        v.put("b", "90");
        v.put("c", "5");
        v.put("d", "95");
      }
      default -> {}
    }
    return v;
  }

  @Test
  void nonEstimablePreviewCannotClaimReadyForReview() {
    var values = fixture("ROLE_PV_ANALYST");
    values.put("a", "0");
    values.put("b", "0");
    var result = work.evaluate("ROLE_PV_ANALYST", "Trend analysis", values, false);
    var output = (java.util.Map<?, ?>) result.get("outputs");
    org.junit.jupiter.api.Assertions.assertEquals("Incomplete evidence", output.get("readiness"));
  }

  @Test
  void allSevenDomainsHaveValidatedSourceInputsAndRoleSpecificOutputs() {
    for (var d : new EducationDomains().all) {
      var result = work.evaluate(d.code(), d.stages().get(0), fixture(d.code()), true);
      assertEquals(2, result.get("version"));
      assertEquals(d.code(), result.get("domain"));
      assertTrue(result.containsKey("outputs"));
      assertThrows(
          IllegalArgumentException.class,
          () ->
              work.evaluate(
                  d.code(), d.stages().get(0), Map.of("foreignField", "untrusted"), false));
    }
  }

  @Test
  void pvUsesKnownTwoByTwoFormulaAndConfidenceInterval() {
    var v = fixture("ROLE_PV_ANALYST");
    var o = outputs("ROLE_PV_ANALYST", v);
    assertEquals(2.0, (double) o.get("proportionalReportingRatio"), .0001);
    assertEquals(2.1111, (double) o.get("reportingOddsRatio"), .0001);
    assertEquals(200L, o.get("analyzedUnits"));
    assertTrue((double) o.get("ror95Lower") < (double) o.get("reportingOddsRatio"));
    assertTrue((double) o.get("ror95Upper") > (double) o.get("reportingOddsRatio"));
    assertEquals("No correction required", o.get("zeroCellMethod"));
  }

  @Test
  void sparseTablesAreExplicitAndEmptyMarginalsCannotBecomeCompletedEvidence() {
    var v = fixture("ROLE_PV_ANALYST");
    v.put("a", "0");
    var o = outputs("ROLE_PV_ANALYST", v);
    assertTrue(o.get("zeroCellMethod").toString().contains("0.5"));
    assertTrue(Double.isFinite((double) o.get("reportingOddsRatio")));
    v.put("b", "0");
    assertThrows(IllegalArgumentException.class, () -> outputs("ROLE_PV_ANALYST", v));
    v.put("a", "1.5");
    assertThrows(IllegalArgumentException.class, () -> outputs("ROLE_PV_ANALYST", v));
    v.put("a", "-1");
    assertThrows(IllegalArgumentException.class, () -> outputs("ROLE_PV_ANALYST", v));
  }

  @Test
  void planningDoesNotRequireInventingAnalysisCountsAndDatesMustBeCoherent() {
    var v =
        new LinkedHashMap<String, String>(
            Map.of(
                "dataSource",
                "Synthetic dataset definition",
                "targetMedicine",
                "Synthetic medicine",
                "targetEvent",
                "Synthetic reaction",
                "extractionDate",
                "2026-02-01",
                "periodStart",
                "2026-01-01",
                "periodEnd",
                "2026-01-31",
                "analysisUnit",
                "Individual cases"));
    var result = work.evaluate("ROLE_PV_ANALYST", "Analysis planning", v, true);
    assertFalse(result.get("outputs").toString().contains("proportionalReportingRatio"));
    v.put("periodEnd", "2026-02-30");
    assertThrows(
        IllegalArgumentException.class,
        () -> work.evaluate("ROLE_PV_ANALYST", "Analysis planning", v, true));
  }

  @Test
  void qcFindingsNeedRealCorrectiveActionsAndCannotPassUnresolved() {
    var v = fixture("ROLE_QUALITY_REVIEWER");
    v.put("findingsCount", "2");
    v.put("criticalCount", "3");
    assertThrows(IllegalArgumentException.class, () -> outputs("ROLE_QUALITY_REVIEWER", v));
    v.put("criticalCount", "1");
    assertThrows(IllegalArgumentException.class, () -> outputs("ROLE_QUALITY_REVIEWER", v));
    v.put("qcDisposition", "Return for correction");
    v.put("actionOwner", "");
    assertThrows(IllegalArgumentException.class, () -> outputs("ROLE_QUALITY_REVIEWER", v));
    v.put("actionOwner", "Synthetic owner");
    assertEquals(2L, outputs("ROLE_QUALITY_REVIEWER", v).get("findings"));
  }

  @Test
  void workloadAuditAndReportingUseBoundedCountsAndDocumentedDeadline() {
    var v = fixture("ROLE_SAFETY_MANAGER");
    assertEquals(25L, outputs("ROLE_SAFETY_MANAGER", v).get("remainingBacklog"));
    v.put("completedCount", "31");
    assertThrows(IllegalArgumentException.class, () -> outputs("ROLE_SAFETY_MANAGER", v));
    var audit = fixture("ROLE_AUDITOR");
    assertEquals(10.0, outputs("ROLE_AUDITOR", audit).get("sampleCoveragePercent"));
    audit.put("sampleCount", "101");
    assertThrows(IllegalArgumentException.class, () -> outputs("ROLE_AUDITOR", audit));
    var reporting = fixture("ROLE_REPORTING_SPECIALIST");
    assertEquals(
        "2026-01-16", outputs("ROLE_REPORTING_SPECIALIST", reporting).get("calculatedDueDate"));
    reporting.put("submissionStatus", "Acknowledged");
    reporting.put("ackReference", "");
    assertThrows(
        IllegalArgumentException.class, () -> outputs("ROLE_REPORTING_SPECIALIST", reporting));
  }

  @Test
  void incompleteCaseCriteriaRequireFollowUpAndPreviewReportsConditionalGaps() {
    var v = fixture("ROLE_CASE_PROCESSOR");
    v.put("patientIdentified", "No");
    v.put("followUpPlan", "");
    assertThrows(IllegalArgumentException.class, () -> outputs("ROLE_CASE_PROCESSOR", v));
    var result = work.evaluate("ROLE_CASE_PROCESSOR", "Case intake", v, false);
    assertTrue(result.get("outputs").toString().contains("follow-up"));
    v.put("followUpPlan", "Request missing patient identifier from source");
    assertTrue(
        outputs("ROLE_CASE_PROCESSOR", v).get("minimumCriteria").toString().contains("follow-up"));
  }

  @Test
  void extremeSparseTablesDoNotSaturateIntegerRounding() {
    var out =
        com.pharmasafe.analytics.DisproportionalityCalculator.calculate(
            1000000000L, 0, 0, 1000000000L);
    assertTrue((double) out.get("reportingOddsRatio") > 3.9e18);
    assertTrue(Double.isFinite((double) out.get("ror95Upper")));
  }
}
