# PharmaSafe Careers — V30 foundation
This phase adds a standalone, lazy-loaded placement workspace within PharmaSafe. It reuses the same PostgreSQL/Supabase database, Spring Boot authentication, student and college identities, and domain-reviewed assignments. There are no seeded employers or dummy vacancies. No automatic candidate ranking, selection, eligibility, or hiring decision is implemented.

## Database model
- `placement_companies`: company record and administrator verification.
- `placement_officers`: one college scope per separately appointed user.
- `placement_recruiters`: one verified company scope per separately appointed user.
- `placement_jobs`: job/internship listing with domain, stated requirements, compensation, deadline and company owner.
- `placement_job_colleges`: college audience for restricted or pooled opportunities.
- `placement_applications`: unique student/job application, explicit opt-in to sharing reviewed counts, withdrawal and composite student/college FK.
- `placement_events`: append-only administrative and student action audit.

V30 inserts two non-public, non-clinical role codes, enables RLS on every new table with no public Data API policy, and applies FK/uniqueness/check/trigger protections. The backend connects with the existing schema-owner database credentials; clients use the authenticated API and never connect directly to these tables. Existing education records are not altered. Check from a restricted Supabase role before enabling any future Data API access.

## Workflow
1. Super Admin → Careers & placement → Companies: register and independently verify an employer.
2. Placement accounts: appoint a college-scoped officer or company-scoped recruiter. Do not send credentials in plaintext; use existing password recovery practices.
3. Recruiter uses normal User Login, publishes an open or selected-college opportunity.
4. Student opens Careers & placement from education, reviews explicit requirements and applies voluntarily. Optional sharing includes only counts of completed reviewed training tasks by domain. Withdrawal hides candidate details from recruiter views.
5. Officer sees application records only for their assigned college, without private application statements. Super Admin views global operational records. Recruiter sees only their company's active applicants and consented training counts.
6. Super Admin may suspend a company or disable a placement account; disabling revokes issued sessions. No external data or application messages are sent.

The initial bounded lists are limited to 100 rows and the dashboard explicitly labels them as visible records. Subsequent phases will add paginated analytics, formal drive scheduling, resume generation, interviews, offers, joining confirmation and placement reporting. The initial passport does not represent a licensure credential or promise of employment.

## Release
Flyway runs V30 on the existing schema through the normal CI-gated Render deployment. `scripts/verify-education-schema.mjs` exercises the new migration in disposable PostgreSQL-compatible PGlite. Do not run synthetic fixtures against production.
