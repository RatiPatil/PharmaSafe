# Student education and career profile

Students open **Update profile** from their dashboard, or **View profile** in the account menu. The profile is available before domain approval; it does not grant access to domain work. Existing domain profile links still work. Students can save incomplete profiles and return later.

The form stores 18 optional fields in V28's `edu_student_career_profiles`, keyed by the existing student ID. It leaves account identity, college membership and domain approvals unchanged. Core completion counts 12 fields across contact/location, education, skills/languages and career interests. The six achievement/link fields are optional and excluded from the percentage. Completion describes recorded information, not verified skills or job readiness.

`PUT /api/education/profile/career` derives the owner from the authenticated student; there is no writable student/college ID. It accepts the last `expectedVersion` and the form's fields. The service locks the existing student record, rejects stale revisions, validates lengths, selections, phone/year and HTTPS URLs, and increments the career revision. Existing `GET /api/education/profile` and overview responses include `careerProfile`; the scoped student directory includes its completion percentage. Existing authorized profile viewers can see the saved career data, but only its student owner can edit it through this endpoint.

Partial saves are supported; null values and malformed populated values are rejected. Links are stored as text and never fetched by the server. Audit events record the owner/revision, without copying private profile content. V28 is additive and does not populate dummy student data. Existing records start at 0% career completion until students save their additional details.
