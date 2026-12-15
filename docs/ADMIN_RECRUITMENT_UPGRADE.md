# Administration and recruitment workflows

## Navigation
- Super Admin → Colleges & domain learning → All college students: paginated directory, college filter and audited student edits.
- Super Admin → Colleges & domain learning → Colleges & administrators: registration with contact, address, website and affiliation fields. Existing college records remain valid.
- Super Admin → Careers & placement → Companies: company register, HR and recruitment details, college/domain assignments, search, verification, individual/selected/all PDF exports.
- College Administration and Domain Admin → Recruitment companies: read-only records selected by server-side assignments.
- Super Admin → Careers & placement → Opportunities and Recruitment drives: select a verified company, publish a scoped job and schedule a drive for its eligible colleges.
- Meetings → Schedule / Instant meeting: choose permitted audience and single/all/multiple colleges, select people and enter an HTTPS meeting link. Existing JaaS meetings retain their historical behavior.

## Communication
Meeting details provide a selected-recipient sender for email, SMS and WhatsApp. The server rechecks meeting authority, participant membership and current account access. Results distinguish provider acceptance and failure. External meeting attendance and admission are managed by the external provider.

Configure the following backend environment variables before sending:
- SMTP configuration using Spring Boot mail settings, including `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, and `ACCESS_MAIL_FROM`.
- `MEETINGS_TWILIO_ACCOUNT_SID`, `MEETINGS_TWILIO_AUTH_TOKEN`, `MEETINGS_TWILIO_SMS_FROM`, `MEETINGS_TWILIO_WHATSAPP_FROM`.
- International telephone numbers including country code. The WhatsApp sender must be enabled and applicable consent and provider messaging requirements must be satisfied. Provider acceptance is not proof of delivery. Credentials belong only in the backend hosting environment.

## Data
Flyway V34–V37 add external links and target college associations, company contact and audience tables, college contact fields and Super Admin recruitment authorization. Existing records are preserved. Company register data is available only to authorized administrative roles. No provider credentials are stored in the browser or repository.

## Verification
The frontend suite covers company exports, directory edits and existing flows. Backend tests cover selected student meeting access, external URL validation, company registration scope, PDF text and Super Admin drives. Actual provider delivery requires separately configured accounts and a controlled test recipient.
