# Careers experience and credentials register

## Credential issuance
College Administration or Placement Officer → Placement credentials. Generate one individual A4 receipt, a selected-student register, or all eligible unissued students across the college in one landscape PDF. The register includes serial number, name, college, placement login ID and initial password, with repeated table headings and page numbers. Existing credentials are excluded; only explicit individual password recovery resets a password. The normal issuance operation rejects duplicates and never silently overwrites a credential. The all-college operation independently resolves the active college and eligible students on the server, locks identities in stable order, and skips credentials issued concurrently. No plaintext is archived. Keep the register private; share only the matching student's credentials. Large cohorts take longer due to BCrypt and PDF generation; selected batches remain available if a hosting request times out. Unsupported glyphs use Unicode fallback.

## Student career profile
A dedicated My profile section and first-time guided onboarding with contact/location, education, skills/languages, career interests and optional experience/achievements. Uses the existing V28 student-owned PostgreSQL career record and revision validation, so academic and placement profile data stay in sync and no duplicate record is created. Placement-only sessions access only the placement profile endpoint, not academic workspaces. Each step can be saved; fields and progress are persisted server-side. No automatic sharing of private profile fields with recruiters.

## UI
Distinct indigo/lavender Careers theme, responsive mobile navigation, accessible focus and reduced-motion support, improved public navigation and landing-page pathways. The existing seven-domain workflow, account roles and recruitment lifecycle remain intact.
