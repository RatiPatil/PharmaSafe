# PharmaSafe Careers — Placement Management System
## End-to-end module report | V30 foundation + V31 recruitment lifecycle

### Purpose and boundaries
PharmaSafe connects reviewed pharmaceutical training to an actual college-wise recruitment workflow. Placement is a dedicated, responsive workspace inside the existing React/TypeScript application, backed by Spring Boot REST APIs and the **same Supabase PostgreSQL database**. No separate student identities, copied clinical cases, or seeded real employers are introduced. Human recruiters and college officers own recruitment decisions and verification; no automatic employment eligibility, candidate ranking, scoring or hiring decisions are made.

### User roles
| Role | Authorized workflow |
|---|---|
| Main Super Admin | Register/verify/suspend employers, appoint/disable scoped accounts, global operational records and aggregate reports |
| College Placement Officer | Own-college drive invitations, own-college application records, recruitment status/schedules, verified joining and internship history, college reports |
| Company Recruiter | Own verified company’s vacancies, college invitations, active applicants, recorded recruitment stages, assessment assignments/feedback, interviews, offers, consented resume/training evidence |
| Student | Own career profile, training passport, opportunity browsing/filtering/saving, voluntary applications, resume versions/PDF/sharing/revocation, assessments, interview attendance, offer response, employment history |

### User journey (production uses actual data)
1. Super Admin creates an employer record, independently verifies it, creates a scoped recruiter account and appoints a college placement officer.
2. Recruiter publishes an internship or job with domain, description, qualifications, vacancies, compensation, deadline and open or college-restricted audience.
3. Recruiter schedules campus, pooled, virtual or walk-in drive; named colleges receive in-app invitations. College officers confirm/decline. Confirmed drives are visible to their students; cancelled drives retain their history.
4. Student browses or saves opportunities, explicitly consents to apply, optionally shares counts of college-reviewed training tasks, and can save a professional resume version from their existing career profile or manual entry. Sharing a chosen version is separate and revocable.
5. Recruiter records a human screening/stage decision and candidate-facing note, creates a written assessment, receives the student's response and records human feedback.
6. Recruiter schedules interview, supplies private HTTPS meeting link or physical venue. Student confirms or declines; recruiter can cancel or mark completed after start.
7. Recruiter issues a written offer with terms, compensation, deadline, location and expected joining. Student views/downloads PDF and accepts or declines before deadline.
8. Student reports actual joining, internship completion or employment end; own college officer records verification evidence. Accepted offers cannot be withdrawn as ordinary applications.
9. Activity center displays private persisted notifications/read acknowledgements and current reminders. Reports aggregate actual applications, withdrawn applications, offers, acceptances and distinct verified joiners per college/company/domain; filters and CSV export supported. Career history remains available to its owner and authorized placement roles.

### Database design
V30 previously deployed: `placement_companies`, `placement_officers`, `placement_recruiters`, `placement_jobs`, `placement_job_colleges`, `placement_applications`, `placement_events`.
V31 additive tables:
| Table | Purpose and integrity |
|---|---|
| placement_drives | Job-bound event with start/end, mode, venue, recruiter author |
| placement_drive_colleges | Unique drive/college, final scoped invitation response |
| placement_drive_cancellations | Immutable recruiter cancellation reason |
| placement_stage_events | Append-only human recruitment stage decisions |
| placement_assessments | Application-bound written task and deadline |
| placement_assessment_responses | One immutable response per assessment, applicant and deadline checks |
| placement_assessment_reviews | One immutable human feedback record |
| placement_interviews | Application-bound interview schedule, mode, duration |
| placement_interview_responses | Append-only scoped confirmation/decline/cancel/completion events |
| placement_offers | One immutable written offer per application |
| placement_offer_responses | One immutable on-time student acceptance/decline |
| placement_outcomes | Accepted-offer-bound career events, unique event type |
| placement_outcome_verifications | Own-college officer evidence, immutable |
| placement_resumes | Student-owned immutable CV versions |
| placement_resume_shares | Explicit application-specific version grants, revocable |
| placement_saved_jobs | Unique owner/job bookmark |
| placement_notifications | User-private inbox, read acknowledgement only |

All 24 placement tables have RLS enabled with no public Data API policies. The existing trusted backend schema-owner connection remains the data path; no Supabase keys are added to frontend. FK constraints, indexed relationships, controlled status values, deferred college audience constraints, immutable history, explicit consent and actor predicates complement API-level checks. Migrations V30/V31 use Flyway and do not rewrite existing student, training or clinical records. Audit actions remain in placement_events. Application locks serialize competing lifecycle writes in the service.

### API and frontend
- Existing foundation: `/api/placement/overview`, companies, accounts, jobs, applications.
- Lifecycle: `GET /api/placement/workflow` and scoped POST operations under drives, applications/{id}/stage, assessments, interviews, offers, outcomes, resumes, jobs save/unsave, notification read.
- Download: `GET /api/placement/workflow/resumes/{id}/pdf` and `offers/{id}/pdf`. PDF generated from authorized saved record, no remote resources.
- Lazy-loaded placement workspace, role-aware navigation, responsive forms, explicit empty/error/loading state, database-backed status, opportunity search/domain/type filters, report filters/CSV.
- Source: `frontend/src/placement`; Spring code: `backend/src/main/java/com/pharmasafe/placement`; SQL migration: `backend/src/main/resources/db/migration/V31__placement_recruitment_lifecycle.sql`.

### Verification and release
- Existing frontend test suite plus placement lifecycle UI tests for submission, invitation, PDF download and notification wiring.
- Disposable PGlite migration test exercises V30/V31 with cross-scope denial, duplicate/immutable records, assessment, interview, resume consent, offer, joining, RLS and audit checks.
- Dedicated real PostgreSQL CI service integration tests exercise the Java service with synthetic company/college/student identities, end-to-end operations and cross-tenant denial. No test fixture is run on the real Supabase database.
- Existing GitHub Actions quality gate remains responsible for Render backend deployment, Flyway migration and frontend deployment. No manual SQL execution or bypass of quality gates is needed.

### Operational boundaries
Company onboarding is administrator-managed, not public self-registration. The system records human decisions and written assessment responses (not a timed proctoring/exam engine). Interviews use a recruiter-supplied link or venue; there is no automatic external meeting provisioning. Notifications are in-app, not email/SMS/push, and require refreshing/opening the activity view. Reports are bounded to 500 groups, operational lists to 100 recent records; filters apply to the returned scope. Verified training counts are not professional certification. Offers are printable recruitment records, not electronic signatures; verification is based on a human officer's evidence note. External job sourcing, paid recruiter subscriptions, automated ranking, background verification, and placement guarantees are outside scope. Historical consent revocation stops new downloads; it cannot retrieve a copy previously downloaded by an authorized recruiter. No real employer, application, offer, or placement record is created by the development team.

### Administration checklist
- Confirm the new main commit passes CI and deployment before opening placement in production.
- Do not enable Render native Auto-Deploy separately.
- Use actual verified participating employers and designated college officers.
- Never use real patient records as assessment material; provide fictional training content only.
- Review role assignment, student consent, data retention and institution-specific placement procedures before onboarding real companies.

## College-led portal (V32)

See [College Placement Portal](COLLEGE_PLACEMENT_PORTAL.md) for the dedicated login, college-issued credentials, college-owned recruitment and student tracking changes. This supersedes the prior student academic-login placement entry.
