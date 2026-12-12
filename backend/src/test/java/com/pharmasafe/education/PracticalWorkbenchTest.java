package com.pharmasafe.education;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PracticalWorkbenchTest {
  @Test void allStagesProvideSourceDecisionsAndPreserveEvidence() {
    for(var domain:new EducationDomains().all) for(var stage:domain.stages()) {
      var spec=PracticalWorkbench.spec(domain.code(),stage);
      assertEquals(3,spec.version()); assertFalse(spec.packet().rows().isEmpty());
      assertTrue(spec.packet().rows().stream().allMatch(r->r.expected()==null));
      assertThrows(IllegalArgumentException.class,()->PracticalWorkbench.evaluate(domain.code(),stage,Map.of(),true));
      var inputs=new LinkedHashMap<String,String>();
      for(var f:spec.fields()) inputs.put(f.key(),f.type().equals("date")?"2026-09-11":f.choices().isEmpty()?"Evidence-based training rationale":f.choices().get(0));
      var result=PracticalWorkbench.evaluate(domain.code(),stage,inputs,true);
      assertEquals(3,result.get("version"));assertEquals(inputs,result.get("inputs"));assertEquals(spec.packet(),result.get("sourcePacket"));
      assertEquals("Ready for review",((Map<?,?>)result.get("outputs")).get("readiness"));
      inputs.put("unrelatedField","x");
      assertThrows(IllegalArgumentException.class,()->PracticalWorkbench.evaluate(domain.code(),stage,inputs,false));
    }
  }
  @Test void pvDerivesCountsFromClassifiedRowsAndExcludesDuplicates() {
    var v=new LinkedHashMap<String,String>();
    String[] answers={"A","A","A","B","C","D","D","D","Exclude duplicate"};
    for(int i=0;i<answers.length;i++) v.put("row_T0"+(i+1),answers[i]);
    v.put("cohortDefinition","Unique case rows; exclude duplicate T09");v.put("recommendation","Escalate for independent evaluation");v.put("deliverable","Compare unique reports");v.put("nextAction","Review limitations");
    var output=(Map<?,?>)PracticalWorkbench.evaluate("ROLE_PV_ANALYST","Trend analysis",v,true).get("outputs");
    assertEquals(3L,output.get("A"));assertEquals(1L,output.get("B"));assertEquals(1L,output.get("C"));assertEquals(3L,output.get("D"));
    assertEquals(8L,output.get("analyzedUnits")); assertEquals(9,output.get("referenceAligned"));
    assertEquals(9.0,output.get("reportingOddsRatio"));
    v.put("row_T09","forged");
    assertThrows(IllegalArgumentException.class,()->PracticalWorkbench.evaluate("ROLE_PV_ANALYST","Trend analysis",v,false));
  }
}
