# PharmaSafe private meetings

This module extends existing session authentication. No meeting data is stored in localStorage. One PostgreSQL meeting row is shared by its organizer and invited users. The service does not create demonstration accounts or meetings in production.

## Free video provider setup

Use the **8x8 Jitsi as a Service (JaaS) Developer plan** for testing. The official FAQ currently includes up to **25 monthly active users** on a free developer account. This is a monthly unique-user/endpoint allowance, not 25 meetings or an assurance of unlimited free usage. Confirm the current terms in your account before testing. Recording, transcription, livestreaming and telephone features are disabled in issued tokens. Do not upgrade or enable paid add-ons for this test.

1. Create your own free Developer account at <https://jaas.8x8.vc/>.
2. In **API keys**, create/upload an RSA key pair. Keep the private key private. Obtain the App ID (`vpaas-magic-cookie-...`) and API Key ID (`AppID/keyID`).
3. In **Render → PharmaSafe backend → Environment**, add:
   - `MEETINGS_JAAS_APP_ID`: your App ID.
   - `MEETINGS_JAAS_KEY_ID`: the full API Key ID.
   - `MEETINGS_JAAS_PRIVATE_KEY`: PKCS#8 PEM (`-----BEGIN PRIVATE KEY-----`). Multiline PEM or literal `\n` line breaks work. For a PKCS#1 RSA file, convert locally with `openssl pkcs8 -topk8 -nocrypt -in rsa-private.pem -out private-pkcs8.pem`.
4. Save/redeploy the backend. The dashboard will change from configuration required to video available. The frontend needs no signing key or VITE_ secret.
5. Allow HTTPS `https://8x8.vc/external_api.js` and its frames in any custom Content Security Policy. Allow microphone, camera, fullscreen and display capture for the provider frame; the Jitsi IFrame API creates its permission attributes. Browser/device policies may still block screen sharing on some mobile browsers. Use current desktop Chrome/Edge/Firefox and HTTPS (localhost is allowed for development).

Until these credentials exist, scheduling/invitations/history remain usable, but starting a call and issuing a video token return HTTP 503. There is **no anonymous public-room fallback** and no fake video success screen.

References: [official free-plan FAQ](https://developer.8x8.com/jaas/docs/faq/), [JWT configuration](https://developer.8x8.com/jaas/docs/api-keys-jwt/), [IFrame API](https://jitsi.github.io/handbook/docs/dev-guide/dev-guide-iframe/).

## Role scope and usage

- **College Administration → Meetings & invitations**: invite approved students in its own active college. Filter by approved learning domain, choose individuals or all eligible students. Search limits the displayed choices; Invite all deliberately includes the whole selected audience, not just visible search results. Maximum 500 recipients per meeting.
- **Domain Admin → Meetings & invitations**: invite active college administrators, optionally scoped to a college and authorized domain. The existing unified Domain Admin has all seven domains; the service also respects a narrowed domain grant. College administrator accounts are college-wide in the existing schema; selecting a domain labels the meeting, rather than inventing department membership for those accounts.
- **Super Admin → Meetings & invitations**: invite domain admins, college admins or both; inspect all meetings and manage any meeting. Only Super Admin and the original organizer can edit, start, admit, cancel, end or inspect attendance.
- **Students → Meetings & invitations**: see their invitations and meeting details; cannot create or manage meetings. Other invitees see only their own invitation details, not the entire participant directory/history.

Create → choose Instant or Scheduled, title/description/agenda, local dates, IANA time zone, audience and optional host approval → Save. Saving creates durable invitations and notifications, not an automatically active video room. For an instant call, open its details and Start. Scheduled calls can start up to ten minutes early. Reschedule edits the original row and notifies existing invitees. Ownership and invitations do not change during edits. Cancellation keeps history. A missed meeting becomes Completed after its scheduled end and non-attending invitees show Absent; history records that it expired, rather than implying it was held.

When a host starts, invitees can join. With host approval enabled, open the live waiting room; the host sees **Admit** controls in the meeting screen. Jitsi provides microphone, camera, screen sharing, participant panel, chat, fullscreen and leave controls. Application host controls start/end/admit. Host approval is checked **before** issuing a participant JWT. Real media goes through JaaS, not the Spring Boot server.

Times are stored as UTC TIMESTAMPTZ with an IANA display zone. Ambiguous/nonexistent daylight-saving local times are rejected in the form. Duration is limited to 8 hours, schedules to one year ahead, and overlapping active meetings for an organizer/invitee are rejected atomically. Create retries use a client-generated request ID to avoid duplicate meetings/invitations. Updates require the current rowVersion.

## Video security and attendance limits

Tokens are RS256-signed on the backend, limited to the exact room (no wildcard/regex), user identity, moderator authority, and at most five minutes of join validity. Short-lived bearer tokens necessarily reach the authorized browser so the provider can connect; do not log or share them. The private signing key never reaches the browser. A copied valid bearer token can be replayed within its validity window; rotate the JaaS key if compromised. Provider-native termination/revocation behavior must be validated with your account before real sensitive use. The application stops issuing tokens on cancel/end, invokes host endConference, polls call state every five seconds and closes its own frames when the call ends. Expiry limits new joins; it does not itself forcibly disconnect an already connected provider session.

Attendance records authenticated **client-reported Jitsi join/leave callbacks**, with 20-second heartbeats and stale-session closure after 90 seconds (counting only up to last heartbeat + 35 seconds). Multiple sessions are retained; overlapping sessions for the same user are closed before recording a new one. The source is explicitly `AUTHENTICATED_CLIENT`. This is not a provider-signed attendance attestation, face verification, proof of attention, or a guarantee that both media devices worked. For high-assurance attendance, add and validate signed provider webhooks; do not interpret these browser events as stronger evidence. Organizers/Super Admin can view attendance and download CSV.

Notifications are database-backed and appear in the meeting workspace; the UI refreshes every 15 seconds. A backend maintenance task runs every 30 seconds to queue ten-minute reminders, expire meetings and close stale sessions. On a sleeping Render instance this task runs only once the instance is awake; there is no guarantee of a timely reminder while it sleeps. Upcoming invitations remain permanently available. These are in-app notifications, not email or push delivery.

## Schema and API

Flyway V26 adds `meetings`, `meeting_participants`, `meeting_attendance`, `meeting_notifications`, `meeting_events`. FKs, unique recipient/notification constraints, meeting time/status checks, indexes, immutable ownership/room scope, scoped participant inserts, immutable event history and no-delete history protection are included. Existing tables and records are preserved. There are no new login roles or auth providers.

- GET /api/meetings?category=ALL|MY|UPCOMING|ONGOING|PAST|CANCELLED&search=&page=0
- GET /api/meetings/options?audience=STUDENTS|COLLEGE_ADMINS|DOMAIN_ADMINS|COMBINED&collegeId=&domain=&search=&page=0
- POST /api/meetings (requestId, metadata, timestamps, timeZone, meetingType, provider=JAAS, audience, participantIds/selectAll, collegeId/domain, hostApproval)
- GET /api/meetings/{id}
- PUT /api/meetings/{id} (rowVersion and updated metadata/times)
- POST /api/meetings/{id}/start|cancel|end (rowVersion, reason)
- POST /api/meetings/{id}/join (backend-authorized private token or waiting state; never cached)
- POST /api/meetings/{id}/admit/{userId}
- POST /api/meetings/{id}/presence (action=joined|heartbeat|left, sessionId for heartbeat/left)
- GET /api/meetings/{id}/attendance
- GET /api/meetings/notifications
- POST /api/meetings/notifications/{id}/read

All mutations use existing session authentication and CSRF. Responses never expose signing keys. API participant counts/listing, attendance and history are derived from the database.

## Verification before calling video production-ready

Automated coverage exercises scopes, ten students/five administrators, permanent ownership, invitations, updates/cancellation, conflicts, private admission, client attendance, JWT signature/room/moderator claims, SQL integrity and browser workflows. Mocked token/iframe tests are integration-contract tests **only**, not live audio/video tests.

After configuring the free account, use two real authorized accounts on two devices: start a meeting, confirm lobby/admission, exchange audio and video, share a screen, chat, toggle devices, leave/rejoin, inspect attendance, and end for everyone. Attempt a direct room visit without a token and an uninvited app request. Confirm provider-side host privileges and termination. Check mobile behavior separately. No live-media success is claimed before these checks. Do not put real patient data into a developer-tier meeting.

## Implementation file map

New backend files under `backend/src/main/java/com/pharmasafe/meetings/`: `Meeting.java`, `MeetingParticipant.java`, `MeetingAttendance.java`, `MeetingNotification.java`, `MeetingEvent.java`, `MeetingService.java`, `MeetingController.java`, `MeetingVideo.java`, `MeetingScheduler.java`.

New configuration/migration: `backend/src/main/resources/application.properties` (JaaS environment bindings only), `backend/src/main/resources/db/migration/V26__role_based_meetings.sql`. Updated `backend/src/main/java/com/pharmasafe/config/SecurityConfig.java` to authorize the four existing roles on meeting APIs.

New frontend: `frontend/src/meetings/MeetingWorkspace.tsx`, `Meetings.css`, `Meetings.test.tsx`. Updated lazy routing in `frontend/src/App.tsx`, navigation in `frontend/src/components/RoleWorkspace.tsx` and `frontend/src/education/EducationWorkspace.tsx`; the education route guard now permits the Meetings workspace, and `Education.test.tsx` covers this navigation.

Backend tests: extended `backend/src/test/java/com/pharmasafe/education/EducationWorkflowTest.java`; added `backend/src/test/java/com/pharmasafe/meetings/MeetingVideoTest.java`. The test profile disables background scheduling so maintenance is verified explicitly and does not interfere with unrelated test databases.

Browser/SQL checks: added `scripts/qa/verify-meetings.cjs` and `scripts/verify-meeting-schema.mjs`; integrated them through `scripts/qa/verify-education-workflow.cjs` and `scripts/verify-workspace-migration.mjs`. Updated `README.md` and this setup guide. The existing CI workflow automatically runs the extended checks.

Shared validation is extended through `frontend/src/config/inputValidation.ts`, its tests, both synchronized `inputRules.json` / `validation/input-rules.json` resources, and backend `InputRules.java` / `InputValidationAdvice.java`. The meeting context has its own title, text, time, audience and provider rules; existing clinical validation is unchanged.

`backend/src/test/java/com/pharmasafe/controller/AuthControllerTest.java` now uses its own in-memory database: its user cleanup must not delete users referenced by case fixtures left by other test classes. This preserves real foreign-key checks instead of weakening them to satisfy test order.
