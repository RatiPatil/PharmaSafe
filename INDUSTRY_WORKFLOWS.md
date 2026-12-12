# Structured work across PharmaSafe's seven domains

This release adds operational work to the existing college/student assignments and extends the existing clinical PV Analyst workflow. It does not replace login, authority scopes, clinical case processing, medical team workflows or stored PDFs. Meetings are already deployed in release `619704b`; private video still requires the free JaaS account/environment setup documented in [MEETINGS_SETUP.md](MEETINGS_SETUP.md). No provider account, paid subscription or video credentials are fabricated by this release.

## What users actually do

College Administration / Super Admin: open a domain → Assign student work → choose the stage and student(s) → leave **Require structured industry workbench evidence** selected → assign. Domain Admin work orders can be dispatched through the same college assignment form. Existing API clients that omit `structuredWork` continue creating legacy assignments; the application form enables structured work by default. Existing assignments stay unchanged and cannot be retroactively switched to a different definition.

Student: open the assigned task → read source/instructions → complete the fields marked for that specific stage → **Calculate / validate draft** → save progress or submit with the existing domain narrative and required PDF. Calculations are done on the server. Missing conditional evidence is reported in preview and blocks final submission. **Continue from latest saved response** copies the latest response into an editable draft after refresh; original submissions remain immutable. A submitted task remains pending review until an authorized reviewer accepts it. Returned work can be corrected through a new response.

College/Domain/Super Admin reviewers: inspect raw structured inputs, calculated outputs, source narratives and supporting PDF → return with feedback or accept. Updated progress PDFs contain the latest preserved structured response. Previous generated PDFs and JSON snapshots are never rewritten.

| Domain | Operational inputs and work | Calculated/controlled result |
|---|---|---|
| Case Processor | Source reference; four minimum criteria; duplicate decision and related reference; coding source/version; missing-information follow-up | Explicit minimum-validity result, mandatory follow-up if incomplete, duplicate-reference checks. This does not merge real cases automatically. |
| Medical Reviewer | Source revision, causality method, seriousness criterion, reference safety information version, temporal relationship, alternatives, disposition | Checks consistency of seriousness and criterion, requires clarification action when returned. Medical judgement remains with a qualified reviewer; no automatic Naranjo score or diagnosis is claimed. |
| Quality Reviewer | Checklist count, discrepancies and critical discrepancies, disposition, CAPA, owner and target date | Rejects critical counts above findings; unresolved findings cannot pass; corrective action, owner and deadline required. Multiple findings can arise from one check. |
| Safety Manager | Period, opening backlog, received/completed work, outstanding overdue/high-priority counts, escalation | Remaining backlog, completion percentage and overdue percentage with bounded denominators and escalation requirements. A zero workload is handled explicitly. |
| Reporting Specialist | Authority, report type, day zero, documented calendar-day rule and version, submission date/status and acknowledgement | Computes deadline from the supplied rule; shows timeliness and rejects contradictory evidence. Prepared work cannot claim actual transmission. No universal 7-/15-day rule, business-day calendar or live E2B/regulatory gateway is assumed. |
| Auditor | Scope/evidence reference, population/sample, findings/critical findings, independence/conflict disclosure, follow-up owner/date | Sample coverage, valid sample bounds, critical findings within findings, mandatory finding ownership and conflict explanation. Clinical audit access remains read-only. |
| PV Analyst | Dataset/extraction reference, observation period, deduplicated analysis unit, excluded duplicates, A/B/C/D table, recommendation, source methodology and limitations | PRR, ROR, approximate log-normal 95% ROR confidence interval, raw Pearson chi-square, explicitly identified zero-cell correction, and advisory screening flag. Planning stages do not require invented analysis counts. |

Fields required at each stage are versioned on the server. This is stage work within an assignment/review workflow; accepting a learning task does not automatically advance a clinical safety case through medical, quality or regulatory gates.

## PV quantitative method

A = target medicine + target event; B = target medicine + other events; C = other medicines + target event; D = other medicines + other events. Observations must be mutually exclusive and use one explicitly defined, deduplicated unit.

- PRR = [A/(A+B)] / [C/(C+D)].
- ROR = (A×D)/(B×C).
- Approximate ROR interval = exp(log(ROR) ± 1.96×sqrt(1/A+1/B+1/C+1/D)).
- Pearson chi-square uses the uncorrected table: N(AD−BC)² / [(A+B)(C+D)(A+C)(B+D)].
- If an individual cell is zero and all row/column totals are positive, 0.5 is added to every cell for PRR/ROR and the ROR interval; this method is recorded explicitly. Pearson remains uncorrected and sparse-table limitations are shown.
- A zero row/column total is not estimable; no invented numeric ratios are displayed, and a completed quantitative evaluation is rejected.
- The illustrative review flag uses A≥3, PRR≥2 and chi-square≥4. It is a screening aid, not a validated signal, universal decision rule, incidence rate, significance guarantee or proof of causality. Absence of this flag does not exclude a safety issue. Independent clinical evaluation and source verification are required.

### Clinical PV Analyst

The separate clinical PV workspace now supports **Calculate from frozen cases** when a saved series is selected. Enter the exact target product and event names. The backend reads only the authorized immutable case-series snapshot and classifies each case once, using exact case-insensitive names from the snapshot's suspected-product list and reaction list. Cases missing a named product or event are excluded and their count is recorded, rather than treated as negative comparator evidence. It does not query unapproved/live cases outside the frozen series. A series already filtered exclusively to one medicine/event may not provide a comparator and can be non-estimable; create a suitably broad cohort.

When the analysis is saved, source series ID/PDF hash, exact target names, A/B/C/D counts, method details and derived results are recomputed and captured in the existing immutable analysis JSON/PDF. Later edits to a clinical case do not silently alter old results. Case-level co-occurrence is not attribution to a drug-event pair; series selection bias and confounding must be considered. The existing Safety Manager review and replacement-report workflow remains in force.

New clinical API: POST `/api/pv-analyses/series/{id}/disproportionality` with `targetProduct` / `targetReaction`. The existing POST `/api/pv-analyses` optionally accepts those targets with `seriesId`; omitted targets retain the original report behavior. Existing role and series-ownership checks apply.

## Database and API compatibility

Flyway **V27** adds `edu_tasks.workbench_version` (legacy=1, structured=2) and `edu_task_submissions.structured_json` (JSONB). Existing rows receive version 1 / `{}` without rewriting historical evidence. New structured snapshots contain definition version, domain, assigned stage, raw inputs, calculated outputs and calculation time. Database triggers bind snapshots to the task definition, require a ready result for final structured submission, prevent changing a task's definition/stage, and retain the existing append-only submission protection. No duplicate task/report/identity tables are introduced.

The existing assignment API accepts optional `structuredWork`. Existing multipart submissions accept optional `workbook` with validated string inputs. New POST `/api/education/tasks/{id}/workbench/preview` is limited to the assigned, approved student and editable task. Managers inspect saved results through existing task/report APIs. Cross-college/cross-student requests remain denied by the backend. Preview makes no database changes; saving recomputes outputs rather than trusting browser calculations. Older assignment requirements and old reports remain preserved.

Implementation: `IndustryWorkbench.java` (versioned stage definitions/business rules), shared `analytics/DisproportionalityCalculator.java`, existing EducationService/Controller and task/submission models, V27; `IndustryWorkbook.tsx`, EducationTask/Workspace/types/CSS; existing PvAnalysisService/Controller and PvAnalysisWorkspace for frozen-cohort analysis. Tests cover formulas, sparse/extreme tables, all seven domain submissions/reviews, scope denial, preserved PDFs, immutable definitions and snapshots, draft UI and browser workflow. Test fixtures remain confined to isolated databases; no dummy production cases or statistics are added.

## Basis and production limits

- [Oracle Argus workflow configuration](https://docs.oracle.com/en/industries/life-sciences/argus-safety/8.4.4/aadmn/configuring-workflow.html): responsibilities and checks across workflow stages.
- [Oracle Safety Suite overview](https://docs.oracle.com/health-sciences/argus-suite-813/AHSSS/index.html): case intake/coding/medical/quality/reporting and separate signal management.
- [EMA GVP overview and adopted Module IX documents](https://www.ema.europa.eu/en/human-regulatory-overview/post-authorisation/pharmacovigilance-post-authorisation/good-pharmacovigilance-practices-gvp): signal detection, validation, prioritization, assessment and action. Follow the applicable adopted document and jurisdiction-specific implementation requirements, not tracked-change drafts.

These are industry-inspired operational/training tools. This project is not an Oracle integration, licensed MedDRA/WHODrug service, validated signal detection platform, qualified electronic-signature system, or certified regulatory submission product. Production use with sensitive patient data needs organizational validation, SOPs, controlled dictionaries, security/privacy review, backup/restore verification, operational monitoring and verified reporting rules. No claim is made that a software test suite alone establishes regulatory compliance.

## V29 — hands-on source desk for all seven domains

New UI assignments default to **Include hands-on training source packet**. The college can choose an existing domain stage and use the practical starter to generate editable instructions; recipient selection, due date, approvals, submission, feedback and completion are unchanged. Unchecking the new option retains version 2. Existing tasks and API clients retain their original workbench versions. College work orders retain their original instructions.

Each V3 assignment includes an immutable, explicitly fictional source packet for its domain; the student performs row-by-row intake, clinical evidence review, QC reconciliation, queue allocation, reporting timeline/receipt tracking, audit control review or PV cohort classification. Stage-specific deliverables and domain narratives remain reviewer-assessed. The server validates decisions, computes reference-alignment counts and domain results from the selected rows, and calculates PV measures from student-classified cases rather than manually entered aggregate totals. Reporting date checks use the fictional SOP (not a real-world legal deadline). Students can correct and resubmit drafts; disagreements are highlighted for reviewer discussion, not automatically treated as clinical errors. The final submission preserves the source packet, decisions, derived outputs and existing narrative through the same append-only evidence and reports infrastructure.

V29 adds only a workbook version and expands existing integrity triggers; no clinical tables, college membership, identities or historic evidence are changed. The task detail response carries the source packet, so no extra source-fetch request is required. Source packets are small static training scenarios, not an external case library or a live regulatory system.
