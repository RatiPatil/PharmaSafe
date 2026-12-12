# College placement credential issuance (V33)

College Administration Login → Placement credentials; or Careers & placement → College Placement Officer → Placement credentials.

Search registered students by name or academic student ID. Issue one PDF using the row action or select up to 50 students (including across directory pages) and download a single A4 packet with one confidential page per student. The individual page lists college, name, academic ID, placement ID, initial password, issue date and login instructions. Share only the corresponding page privately. Existing credentials are excluded from bulk selection by default; explicitly enable reset when replacing them. A reset revokes previous placement sessions without changing the academic password.

V33 expands the database authorization trigger to active college administrators with the same college ownership protection as placement officers. The POST endpoint generates all credentials and the PDF in one database transaction, with deterministic locking and rollback on invalid input or document-generation failure. Passwords are securely random and stored only as BCrypt hashes. The document is returned with no-store and is not archived or emailed automatically. If a download fails after the transaction commits, refresh the list and explicitly reset rather than attempting to retrieve the password.

The PDF font is embedded; unsupported glyphs are represented by Unicode code points. The source student name remains unchanged in the database.

Tests cover page-per-student output, selection, no accidental resets, tenant isolation, hash-based login, and session invalidation.

## Updated register and placement profile

See [Careers experience and credentials register](PLACEMENT_EXPERIENCE_UPDATE.md) for the revised multi-student table, whole-college issuance and onboarding. The original one-page-per-student bulk layout is superseded.
