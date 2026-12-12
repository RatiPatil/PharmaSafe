package com.pharmasafe.education;

import com.pharmasafe.analytics.DisproportionalityCalculator;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/** Immutable version 3 training source packets; never reads or writes clinical patient records. */
public final class PracticalWorkbench {
  private PracticalWorkbench() {}
  public record Row(String id, String source, String expected, List<String> choices) {}
  public record Packet(String title, String context, String actionLabel, List<Row> rows) {}
  public record Spec(int version, String domain, String stage, String purpose, List<String> steps,
      List<IndustryWorkbench.Field> fields, String limitation, Packet packet) {}
  private static Row row(String id, String source, String expected, String... options) {
    return new Row(id, source, expected, List.of(options));
  }
  private static Row check(String id, String source, String expected) {
    return row(id, source, expected, "Matches", "Discrepancy", "Missing evidence");
  }
  private static Packet packet(String domain) {
    return switch (domain) {
      case "ROLE_CASE_PROCESSOR" -> new Packet("Intake desk · PS-TRAIN-01",
          "A fictional spontaneous report: patient P-03, reporter HCP-07, training medicine Alpha, rash on 12 May after starting on 10 May. Report received 13 May. No outcome supplied. Compare with archived training references.",
          "Intake decision", List.of(
          row("patient","Source: patient P-03 identified","Present","Present","Missing"),
          row("reporter","Source: reporter HCP-07 identified","Present","Present","Missing"),
          row("medicine","Source: medicine Alpha identified","Present","Present","Missing"),
          row("event","Source: rash reported","Present","Present","Missing"),
          row("duplicate","Archive T-11: same patient, product, event and onset; different reporter","Possible match","Possible match","No match"),
          row("outcome","Outcome omitted from report","Request follow-up","Request follow-up","Documented")));
      case "ROLE_MEDICAL_REVIEWER" -> new Packet("Clinical review desk · PS-TRAIN-02",
          "Fictional patient P-08 started training medicine Beta on 1 June; nausea on 3 June; symptoms improved after stopping on 5 June. Concurrent viral illness reported. No hospitalisation or other documented serious criterion. Training reference label v1 lists nausea.",
          "Evidence assessment", List.of(
          row("timeline","Treatment started before symptom onset","Compatible","Compatible","Incompatible","Unknown"),
          row("dechallenge","Improvement reported after stopping","Positive","Positive","Negative","Unknown"),
          row("alternative","Concurrent viral illness","Present","Present","Absent","Unknown"),
          row("seriousness","No serious criterion documented in supplied record","Not documented","Documented","Not documented","Unknown"),
          row("expectedness","Training label v1 explicitly lists nausea","Listed","Listed","Not listed","Unknown")));
      case "ROLE_QUALITY_REVIEWER" -> new Packet("Quality control desk · PS-TRAIN-03",
          "Reconcile the source report against the prepared case. Mark mismatches or missing evidence; record a correction plan in your rationale.",
          "Reconciliation", List.of(
          check("patient","Source: P-17 | Case: P-17","Matches"),
          check("receipt","Source: 14 July | Case: 16 July","Discrepancy"),
          check("product","Source: Gamma 10 mg | Case: Gamma 10 mg","Matches"),
          check("event","Source: dizziness | Case: headache","Discrepancy"),
          check("outcome","Source: recovered | Case: blank","Missing evidence"),
          check("review","Source: reviewer sign-off required | Case: sign-off absent","Missing evidence")));
      case "ROLE_SAFETY_MANAGER" -> new Packet("Operations queue · PS-TRAIN-04",
          "Training SOP: overdue open work must be escalated; high-priority open work due today must be expedited; other open work is routine; closed work needs no allocation. Queue snapshot as of 10 August 2026.",
          "Allocation priority", List.of(
          row("Q01","Open · due 9 August · routine","Escalate","Escalate","Expedite","Routine","No action"),
          row("Q02","Open · due 10 August · high priority","Expedite","Escalate","Expedite","Routine","No action"),
          row("Q03","Open · due 14 August · routine","Routine","Escalate","Expedite","Routine","No action"),
          row("Q04","Closed · due 8 August · high priority","No action","Escalate","Expedite","Routine","No action"),
          row("Q05","Open · due 8 August · high priority","Escalate","Escalate","Expedite","Routine","No action")));
      case "ROLE_REPORTING_SPECIALIST" -> new Packet("Submission desk · PS-TRAIN-05",
          "Fictional training authority and SOP R-01 v1: deadline = day zero + 10 calendar days (all dates in 2026). Only a recorded receipt acknowledgement confirms acceptance. No live authority transmission occurs.",
          "Reporting status", List.of(
          row("R01","Day zero 1 Sep · recorded sent 10 Sep · receipt accepted","Within rule","Within rule","Late","Not sent"),
          row("R02","Day zero 1 Sep · recorded sent 13 Sep · receipt rejected","Late","Within rule","Late","Not sent"),
          row("R03","Day zero 5 Sep · draft only · no receipt","Not sent","Within rule","Late","Not sent"),
          row("R04","Day zero 8 Sep · recorded sent 18 Sep · acknowledgement pending","Within rule","Within rule","Late","Not sent")));
      case "ROLE_AUDITOR" -> new Packet("Audit evidence desk · PS-TRAIN-06",
          "Training control A-01: each sampled record needs source trace, authorised reviewer and dated change history. Evaluate the specified control evidence, not the clinical decision.",
          "Control finding", List.of(
          row("A01","Source trace present; reviewer authorised; dated history present","Conforms","Conforms","Finding","Insufficient evidence"),
          row("A02","Source attachment missing; reviewer authorised; dated history present","Finding","Conforms","Finding","Insufficient evidence"),
          row("A03","Source present; reviewer not authorised; dated history present","Finding","Conforms","Finding","Insufficient evidence"),
          row("A04","Source present; reviewer authorised; change history inaccessible","Insufficient evidence","Conforms","Finding","Insufficient evidence")));
      case "ROLE_PV_ANALYST" -> new Packet("Signal screening desk · PS-TRAIN-07",
          "Fictional line listing. Target medicine Alpha; target event rash. One unique case per row; T09 repeats T01 and must be excluded. Classify each record into the 2×2 table.",
          "Cohort classification", List.of(
          pv("T01","Alpha · rash","A"), pv("T02","Alpha · rash","A"),
          pv("T03","Alpha · rash","A"), pv("T04","Alpha · nausea","B"),
          pv("T05","Beta · rash","C"), pv("T06","Beta · nausea","D"),
          pv("T07","Beta · dizziness","D"), pv("T08","Gamma · nausea","D"),
          pv("T09","Duplicate of T01 · Alpha · rash","Exclude duplicate")));
      default -> throw new IllegalArgumentException("Unsupported practical domain");
    };
  }
  private static Row pv(String id, String source, String expected) {
    return row(id, source, expected, "A","B","C","D","Exclude duplicate");
  }
  // Do not expose the training reference decisions in the task API.
  private static Packet publicPacket(Packet p) {
    return new Packet(p.title,p.context,p.actionLabel,p.rows.stream()
        .map(r -> new Row(r.id,r.source,null,r.choices)).toList());
  }
  public static Spec spec(String domain, String stage) {
    var p=packet(domain);
    String deliverable=switch(stage) {
      case "Case intake","Minimum criteria validation" -> "Prepare a valid intake record and identify missing minimum criteria.";
      case "Duplicate review" -> "Compare the archive reference and justify the duplicate disposition.";
      case "Medical coding" -> "Record verbatim terms and a proposed training coding reference; do not invent licensed codes.";
      case "Case narrative" -> "Write a chronological, source-attributed narrative and follow-up plan.";
      case "Clinical source review" -> "Reconstruct the clinical timeline and identify missing evidence.";
      case "Causality assessment" -> "Explain temporal association, dechallenge and alternative causes without claiming proof.";
      case "Expectedness review" -> "Compare the event with the supplied training label and identify its version.";
      case "Medical conclusion" -> "Document a provisional assessment and outstanding medical questions.";
      case "Completeness review","Source verification" -> "Reconcile case fields against the source and identify gaps.";
      case "Quality findings","Quality conclusion" -> "Document discrepancies, proposed corrective actions, owner and review disposition.";
      case "Workload planning" -> "Allocate the queue to named training owners and justify priorities.";
      case "Risk review","Escalation planning","Operations summary" -> "Prioritise outstanding risks, document escalation and summarise the queue.";
      case "Reporting eligibility" -> "Document the fictional rule and identify records requiring reporting review.";
      case "Timeline assessment" -> "Calculate each due date under the supplied training rule.";
      case "Report preparation","Submission checklist" -> "Prepare a mock dispatch checklist with due dates and acknowledgement follow-up.";
      case "Audit planning","Evidence tracing" -> "Define scope, sample and trace each record to the supplied control.";
      case "Control evaluation","Audit findings" -> "Write control findings, evidence references and corrective action follow-up.";
      case "Analysis planning","Case-series review" -> "Define the target, unit of analysis, selection criteria and duplicate handling.";
      case "Trend analysis","Analysis conclusion" -> "Interpret the calculated comparison, limitations and next review action.";
      default -> throw new IllegalArgumentException("Unsupported practical stage");
    };
    var fields=new ArrayList<IndustryWorkbench.Field>();
    for(var r:p.rows) fields.add(new IndustryWorkbench.Field("row_"+r.id,r.id+" — "+p.actionLabel,"select",true,r.choices,100));
    switch(domain) {
      case "ROLE_CASE_PROCESSOR" -> {
        fields.add(text("verbatimEvent","Verbatim adverse event from the source",200));
        fields.add(text("intakeRecord","Patient / reporter / product / receipt references and source timeline",1500));
      }
      case "ROLE_MEDICAL_REVIEWER" -> {
        fields.add(select("assessment","Provisional evidence interpretation","Possible association","Insufficient evidence","Alternative explanation requires review"));
        fields.add(text("clinicalTimeline","Chronological clinical timeline and evidence gaps",1500));
      }
      case "ROLE_QUALITY_REVIEWER" -> {
        fields.add(select("disposition","QC disposition","Return for correction","Accept for review"));
        fields.add(text("correctionLog","Correction log: record ID, correction, owner and verification",1500));
      }
      case "ROLE_SAFETY_MANAGER" -> {
        fields.add(text("allocation","Queue allocation: record ID, training owner and target time",1500));
        fields.add(text("escalation","Escalation owner and monitoring plan",1500));
      }
      case "ROLE_REPORTING_SPECIALIST" -> {
        for(var r:p.rows) fields.add(new IndustryWorkbench.Field("due_"+r.id,"Calculated due date — "+r.id,"date",true,List.of(),10));
        fields.add(text("receiptTracking","Receipt tracking: rejected/pending records and next actions",1500));
      }
      case "ROLE_AUDITOR" -> {
        fields.add(text("findingRegister","Finding register: control, evidence ID, finding, owner and follow-up",1500));
        fields.add(select("independence","Independence declaration","Independent review","Conflict disclosed"));
      }
      case "ROLE_PV_ANALYST" -> {
        fields.add(text("cohortDefinition","Selection criteria, analysis unit and duplicate handling",1500));
        fields.add(select("recommendation","Screening recommendation","Review source and continue monitoring","Escalate for independent evaluation","Insufficient evidence"));
      }
    }
    fields.add(new IndustryWorkbench.Field("deliverable","Stage deliverable and reasoning","text",true,List.of(),3000));
    fields.add(new IndustryWorkbench.Field("nextAction","Next action, limitations and evidence references","text",true,List.of(),1500));
    return new Spec(3,domain,stage,deliverable,List.of("Inspect the supplied training source packet","Record a decision for every source row","Complete the stage deliverable and next action","Validate, save or submit for authorized review"),
        List.copyOf(fields),"Fictional educational evidence only. Reference alignment is a learning check, not a clinical or regulatory decision.",publicPacket(p));
  }
  private static IndustryWorkbench.Field text(String key,String label,int max) {
    return new IndustryWorkbench.Field(key,label,"text",true,List.of(),max);
  }
  private static IndustryWorkbench.Field select(String key,String label,String... choices) {
    return new IndustryWorkbench.Field(key,label,"select",true,List.of(choices),100);
  }
  public static Map<String,Object> evaluate(String domain,String stage,Map<String,String> input,boolean complete) {
    var spec=spec(domain,stage); var p=packet(domain);
    var v=input==null?Map.<String,String>of():input;
    if(!spec.fields.stream().map(IndustryWorkbench.Field::key).toList().containsAll(v.keySet())) throw new IllegalArgumentException("Unknown practical workbook field");
    var missing=new ArrayList<String>();
    for(var f:spec.fields) {
      String value=v.getOrDefault(f.key(),"");
      if(value==null||value.length()>f.max()||value.chars().anyMatch(c->c<32&&c!=9&&c!=10&&c!=13)) throw new IllegalArgumentException("Invalid "+f.label());
      if(value.isBlank()) missing.add(f.label());
      else if(!f.choices().isEmpty()&&!f.choices().contains(value)) throw new IllegalArgumentException("Invalid decision for "+f.label());
      else if(f.type().equals("date")) {
        try { if(!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) throw new IllegalArgumentException(); LocalDate.parse(value); }
        catch(Exception e) { throw new IllegalArgumentException("Invalid date for "+f.label()); }
      }
    }
    if(complete&&!missing.isEmpty()) throw new IllegalArgumentException("Complete practical work: "+String.join(", ",missing));
    var out=new LinkedHashMap<String,Object>();
    int answered=0,aligned=0; var review=new ArrayList<String>(); var counts=new LinkedHashMap<String,Long>();
    for(var r:p.rows) {
      String answer=v.getOrDefault("row_"+r.id,"");
      if(answer.isBlank()) continue;
      answered++; counts.merge(answer,1L,Long::sum);
      if(answer.equals(r.expected)) aligned++; else review.add(r.id);
    }
    out.put("sourceRows",p.rows.size()); out.put("decisionsRecorded",answered);
    out.put("referenceAligned",aligned); out.put("rowsForReviewerDiscussion",review);
    counts.forEach((k,n)->out.put("Recorded "+k,n));
    if(domain.equals("ROLE_REPORTING_SPECIALIST")) {
      int[] dayZero={1,1,5,8};
      var dateReview=new ArrayList<String>(); int datesChecked=0;
      for(int i=0;i<p.rows.size();i++) {
        var r=p.rows.get(i); String due=v.get("due_"+r.id);
        if(due==null||due.isBlank()) continue;
        datesChecked++;
        if(!LocalDate.of(2026,9,dayZero[i]).plusDays(10).equals(LocalDate.parse(due))) dateReview.add(r.id);
      }
      out.put("deadlineDatesChecked",datesChecked);out.put("deadlineDatesForReview",dateReview);
    }
    if(domain.equals("ROLE_QUALITY_REVIEWER")&&"Accept for review".equals(v.get("disposition"))&&
        (counts.getOrDefault("Discrepancy",0L)>0||counts.getOrDefault("Missing evidence",0L)>0)) {
      if(complete) throw new IllegalArgumentException("Return unresolved QC discrepancies for correction");
      missing.add("Return unresolved QC discrepancies for correction");
    }
    if(domain.equals("ROLE_CASE_PROCESSOR")&&answered==p.rows.size()) {
      long criteria=p.rows.stream().limit(4).filter(r->"Present".equals(v.get("row_"+r.id))).count();
      out.put("minimumCriteriaPresent",criteria);
      out.put("intakeStatus",criteria==4?"Minimum criteria present in student review":"Follow-up required");
    }
    if(domain.equals("ROLE_PV_ANALYST")&&answered==p.rows.size()) {
      long a=counts.getOrDefault("A",0L),b=counts.getOrDefault("B",0L),c=counts.getOrDefault("C",0L),d=counts.getOrDefault("D",0L);
      out.put("A",a);out.put("B",b);out.put("C",c);out.put("D",d);
      out.putAll(DisproportionalityCalculator.calculate(a,b,c,d));
      out.put("analysisCaution","Calculated from student classifications; confirm duplicate handling and source accuracy before interpretation.");
    }
    out.put("readiness",missing.isEmpty()?"Ready for review":"Incomplete evidence");out.put("missingFields",missing);
    var result=new LinkedHashMap<String,Object>();
    result.put("version",3);result.put("domain",domain);result.put("stage",stage);
    result.put("calculatedAtUtc",Instant.now().toString());result.put("inputs",new LinkedHashMap<>(v));
    result.put("sourcePacket",spec.packet);result.put("outputs",out);
    return result;
  }
}
