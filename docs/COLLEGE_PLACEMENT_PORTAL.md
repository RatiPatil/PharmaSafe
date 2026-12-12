# PharmaSafe Careers — college-led placement portal (V32)

## Entry and authorization

- Homepage → **Careers & placement** → separate sign-in with Student, College Placement Officer and Company Recruiter options.
- Super Admin: existing Careers & placement → Accounts → create a placement officer for one active college. The officer signs in through Careers using that assigned account.
- Officer: **Students** → search an existing approved student → Issue access. Deliver the one-time placement ID/password privately. Reset creates a new password and invalidates existing placement sessions; revoke disables placement access. Academic login and passwords are unchanged.
- Student: use the issued ID and password in Careers. No separate academic identity or student registration is needed.
- College officers can create and verify their own company records, publish opportunities solely for their college, and coordinate the entire recruitment lifecycle for those opportunities. Global recruiter-managed opportunities remain separately scoped and may target several colleges.
- Student directory → View profile displays reviewed training by domain, individual applications, assessment/interview/offer counts and verified joining status.

## Database

Flyway migration `V32__college_led_placement.sql` adds the credential table, unique login identifier, BCrypt password hash, revision and lockout counters, college-bound composite foreign key, row-level security, immutable identity and officer ownership trigger. Companies and jobs now have nullable college ownership; existing global companies and jobs remain unchanged. Database triggers enforce ownership, verified companies, and restricted campus audience. Existing V31 lifecycle guards accept the owning college officer for college-published jobs. No manual Supabase SQL is intended; the usual Flyway rollout applies the migration.

## API and security

`/api/placement/college/students` (paginated directory), individual student profile, issue/revoke, company and opportunity creation. Student placement credentials grant a placement-only session; academic endpoints are not authorized. Separate credential resets invalidate placement sessions without changing academic credentials. Passwords are never returned after issuance and the issuance response is marked no-store. Existing sharing consent and cross-college restrictions remain in effect. A college officer can oversee own-college applications but may access private recruiter materials only for opportunities published by that college.

## Verification

Disposable PostgreSQL-compatible migration checks include credential ownership, revision, college-company verification, college-specific audience and stage publisher scope. Frontend test/build and real PostgreSQL backend integration gates run in GitHub Actions before Render deployment. No production student accounts or company records are created by the migration.
