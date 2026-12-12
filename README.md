# PharmaSafe — Educational Pharmacovigilance Case Management System

PharmaSafe is an educational pharmacovigilance case-management application inspired by the workflow, architecture, and visual aesthetics of **Oracle Argus Safety 7.0.3**.

The current user-access workflow, V12 schema, SMTP configuration and automatic
Render deployment instructions are documented in [User access management](docs/user-access-management.md).
The V16 Case Processing hierarchy adds department Admin → Team Lead → employee
workspaces, team registration links, staff-ID task allocation and preserved PDF
responses. Setup, usage, permissions and schema are in
[Case Processing teams](docs/CASE-PROCESSING-TEAMS.md).
V17 adds the seventh employee role, **PV Analyst**, with reviewed-case analytics,
role-scoped administration and preserved analysis PDFs. See [PV Analyst](docs/PV-ANALYST.md).
Older stage descriptions below are retained as project history.

---

## 1. Architecture & Technology Stack

### Frontend
- **Framework**: React 19 + TypeScript
- **Bundler / Dev Server**: Vite 8
- **Styling**: Tailwind CSS v4 with custom Oracle Argus design tokens (Argus Navy `#0E3D6B`, Slate `#B8CCE4`, high-density tabular layout)
- **Routing**: React Router 7
- **Forms & Validation**: React Hook Form + Zod
- **Testing**: Vitest + React Testing Library + Jest DOM matchers

### Backend
- **Language / Runtime**: Java 17 (LTS)
- **Framework**: Spring Boot 3.3.4
- **Build Tool**: Maven 3.9+
- **Security**: Spring Security 6 (Stateless REST, BCrypt password hashing, failed attempt lock mechanism)
- **Persistence**: Spring Data JPA + Hibernate ORM
- **Database Driver**: PostgreSQL JDBC Driver
- **Schema Management**: Flyway database migrations
- **Health & Metrics**: Spring Boot Actuator (`/actuator/health`, `/api/health`)
- **Testing**: JUnit 5 + Spring Boot Test + MockMvc

### Database & Inspection
- **Database Engine**: PostgreSQL 18 x64 (Port 5432)
- **Target Project Database**: `pharmasafe_db` (dedicated, isolated)
- **Application Role**: `pharmasafe_user` (least privilege, non-superuser)
- **Inspection UI**: pgAdmin 4 (located in `C:\Program Files\PostgreSQL\18\pgAdmin 4`)

---

## 2. Directory Structure

```text
D:\PharmaSafeFresh\
├── backend/
│   ├── pom.xml                               # Maven project definition & dependencies
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/pharmasafe/
│   │   │   │   ├── PharmaSafeApplication.java# Application entry point
│   │   │   │   ├── config/
│   │   │   │   │   └── SecurityConfig.java   # Spring Security, CORS, BCrypt bean
│   │   │   │   ├── controller/
│   │   │   │   │   └── HealthController.java # /api/health REST endpoint
│   │   │   │   ├── dto/
│   │   │   │   │   └── HealthResponseDto.java# Health status DTO
│   │   │   │   └── service/
│   │   │   │       └── HealthService.java    # System and database probe logic
│   │   │   └── resources/
│   │   │       ├── application.yml           # Environment-driven application config
│   │   │       ├── application.properties.example # Sample configuration template
│   │   │       └── db/migration/
│   │   │           └── V1__init_schema.sql   # Stage 1 baseline Flyway migration
│   │   └── test/
│   │       ├── java/com/pharmasafe/          # JUnit 5 integration test suites
│   │       └── resources/
│   │           └── application-test.yml      # Isolated test configuration
├── frontend/
│   ├── index.html
│   ├── package.json                          # Vite, React, Tailwind, Vitest deps
│   ├── vite.config.ts                        # Tailwind v4 plugin, API proxy & Vitest
│   ├── tsconfig.json & tsconfig.app.json
│   └── src/
│       ├── App.tsx                           # Stage 1 status & Argus design preview
│       ├── App.test.tsx                      # Vitest UI tests
│       ├── index.css                         # Tailwind v4 + Argus design tokens
│       └── main.tsx
├── scripts/
│   └── init-db.sql                           # Dedicated DB and role creation script
├── .env.example                              # Root environment template
├── .gitignore                                # Excludes node_modules, target, secrets
└── README.md                                 # Master documentation
```

---

## 3. Database Setup & pgAdmin 4 Inspection

In accordance with project safety guidelines, existing databases are preserved. To initialize the dedicated database:

### Option A: Automated Provisioning Script (Recommended)
Run the interactive PowerShell provisioning script:
```powershell
& "D:\PharmaSafeFresh\scripts\provision-db.ps1"
```
This script:
1. Prompts securely for the PostgreSQL administrator (`postgres`) password.
2. Prompts for the `pharmasafe_user` application password (or defaults to secure preset).
3. Safely verifies whether `pharmasafe_user` or `pharmasafe_db` already exist.
4. Executes `scripts/init-db.sql` in the correct sequence.
5. Generates the local `.env` configuration file (which is git-ignored).
6. Connects using `pharmasafe_user`, runs `SELECT current_database(), current_user;`, tests creating a temporary test table in `public`, and cleans it up.

### Option B: Manual Provisioning via `psql` (PowerShell)
Execute the corrected script using the PostgreSQL superuser account:
```powershell
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U postgres -h localhost -f D:\PharmaSafeFresh\scripts\init-db.sql
```

### Option C: Using pgAdmin 4
1. Launch **pgAdmin 4** (from Start Menu or `C:\Program Files\PostgreSQL\18\pgAdmin 4\runtime\pgAdmin4.exe`).
2. Connect to your local PostgreSQL 18 server.
3. Open the **Query Tool** on `postgres` database and execute Step 1 from `D:\PharmaSafeFresh\scripts\init-db.sql`.
4. In Object Explorer, right-click **Databases** &rarr; **Create** &rarr; **Database...**:
   - **Database**: `pharmasafe_db`
   - **Owner**: `pharmasafe_user`
   - **Encoding**: `UTF-8`
5. Click **Save**.
6. In Object Explorer, right-click `pharmasafe_db` &rarr; **Query Tool**, and run Step 4 from `D:\PharmaSafeFresh\scripts\init-db.sql` to apply schema and sequence grants.

---

## 4. Running the Applications

### Backend
To run unit and integration tests:
```powershell
cd D:\PharmaSafeFresh\backend
mvn test
```

To run the Spring Boot server with `.env` settings:
```powershell
cd D:\PharmaSafeFresh\backend
.\run-backend.ps1
```
Or directly via Maven:
```powershell
cd D:\PharmaSafeFresh\backend
mvn spring-boot:run
```
The backend starts on `http://localhost:8080`.
- Health Endpoint: `http://localhost:8080/api/health`
- Actuator Health: `http://localhost:8080/actuator/health`

### Frontend
To run frontend tests:
```powershell
cd D:\PharmaSafeFresh\frontend
npm test
```

To run the development server:
```powershell
cd D:\PharmaSafeFresh\frontend
npm run dev
```
Open `http://localhost:5173` in your browser. The Vite development server automatically proxies `/api` and `/actuator` requests to the Spring Boot backend on port 8080.

---

## 5. Stage 2: Secure Authentication & Audit System

PharmaSafe Stage 2 replaces temporary development authentication with a robust, enterprise-grade, PostgreSQL-backed authentication and auditing architecture:

### Security Features
- **PostgreSQL 18 Credential Store**: Normalized username, BCrypt-hashed password (cost factor 10), roles (`ROLE_ADMIN`, `ROLE_USER`), active/inactive status.
- **3-Attempt Lockout Defense**: Accounts are automatically locked upon reaching 3 consecutive failed login attempts. An audit event is recorded (`ACCOUNT_LOCKED`) with the lock timestamp.
- **Race Condition Prevention**: Employs JPA row-level pessimistic locking (`PESSIMISTIC_WRITE`) via `SELECT ... FOR UPDATE` during authentication evaluation to ensure concurrent login attempts cannot bypass the 3-attempt lockout threshold.
- **Safe Error Reporting**: Returns generic, uniform error messages ("Invalid username or password") to prevent username enumeration, while explicitly informing users when their account is locked ("Account has been locked due to 3 consecutive failed login attempts").
- **Session-Based Authentication with HttpOnly Cookies**: Uses standard Spring Security sessions with `JSESSIONID` cookies marked `HttpOnly` and `SameSite=Lax`. No passwords, session IDs, or security tokens are ever stored in browser `localStorage` or `sessionStorage`.
- **CSRF Protection**: Configured with `CookieCsrfTokenRepository.withHttpOnlyFalse()` providing `XSRF-TOKEN` cookie paired with the `X-XSRF-TOKEN` header for state-changing operations.
- **Immutable Audit Trail**: Tracks `LOGIN_SUCCESS`, `LOGIN_FAILED`, `ACCOUNT_LOCKED`, `LOGOUT`, and `ADMIN_INITIALIZED` with client IP address, user agent, and timestamp in the `audit_events` table via `REQUIRES_NEW` transactions. Never logs passwords, hashes, or session tokens.

### Authentication & Audit REST API
| Method | Endpoint | Access | Description |
|---|---|---|---|
| `POST` | `/api/auth/login` | Anonymous | Authenticates credentials, creates session, resets failed count |
| `POST` | `/api/auth/logout` | Authenticated | Invalidates server session and clears `JSESSIONID` |
| `GET` | `/api/auth/me` | Authenticated | Returns current authenticated user profile (no secrets) |
| `GET` | `/api/auth/csrf` | Anonymous | Fetches active CSRF token details |
| `GET` | `/api/admin/audit-logs` | `ROLE_ADMIN` | Retrieves enterprise security audit log history |
| `GET` | `/api/health` | Anonymous | System and database readiness probe (preserved from Stage 1) |

---

## 6. Secure Administrator Initialization

PharmaSafe strictly forbids hardcoded default passwords and public self-registration endpoints. The initial system administrator must be initialized explicitly using the automated script:

```powershell
& "D:\PharmaSafeFresh\scripts\init-admin.ps1"
```

### Script Execution Workflow:
1. Prompts interactively for the administrator username (defaults to `sysadmin`).
2. Prompts securely for the password using `Read-Host -AsSecureString` (characters are masked; password is never written to disk, console output, or PowerShell command history).
3. Invokes the backend via Spring Boot CLI runner or database utility with BCrypt hashing.
4. **Takeover Protection**: Verifies whether an administrator already exists. If an existing `ROLE_ADMIN` user is detected, initialization is immediately aborted with an error message to prevent administrator account takeover.
5. Records an `ADMIN_INITIALIZED` audit event with the creation timestamp and actor.

---

## 7. Running the Applications

### Backend (PowerShell Terminal 1)
```powershell
cd D:\PharmaSafeFresh\backend
.\run-backend.ps1
```
The Spring Boot backend will start on `http://localhost:8080`.
- Health Endpoint: `http://localhost:8080/api/health`
- Login Endpoint: `http://localhost:8080/api/auth/login`

### Frontend (PowerShell Terminal 2)
```powershell
cd D:\PharmaSafeFresh\frontend
npm run dev
```
The Vite development server will start on `http://localhost:5173`.
Navigate to `http://localhost:5173` to access the PharmaSafe Oracle Argus Safety-inspired login interface.

---

## 8. Stage 3: Compact Argus Safety Dashboard & Quick Launch

Inspired by Oracle Argus Safety 7.0.3, Stage 3 provides an enterprise dashboard with high-density workspace controls:
- **Argus-Inspired Navigation Header**: Blue header bar with user profile, role badge, session status, and quick logout.
- **Quick Launch Toolbar**: Icon toolbar supporting `New Case`, `Open Case`, `Save Case`, `Close Case`, `Print`, and search shortcuts.
- **Three-Tier Workspace Layout**:
  - **Section A**: Case Quick Launch & search by Case Number, Product, or Criteria with live query filtering.
  - **Section B**: Cases Assigned work queue table displaying Country/Case Number, Report Type, Primary Product, Workflow State, and Primary Event.
  - **Section C & D**: Action Item Entries and Contact Log Entries queues.
- **High-Density Typography & Design**: Argus navy `#0E3D6B`, slate borders `#B8CCE4`, monospace reference columns, and responsive flex layout without horizontal clipping.

---

## 9. Stage 4: Safety Case Management (ICH E2B(R3))

Stage 4 introduces end-to-end safety case processing with a normalized relational schema, atomic number sequence, and a 9-tab Case Entry interface:

### 1. Normalized Relational Database Schema (`V3__case_management.sql`)
- **`case_number_seq`**: Atomic PostgreSQL sequence generating standardized identifiers in `PS-YYYY-CCC-NNNNN` format.
- **`cases`**: Primary safety case table with check constraints on receipt dates, priorities (`Routine`, `Priority`, `Expedited`), and workflow states (`Draft`, `Data Entry`, `Quality Review`, `Medical Review`, `Closed`).
- **`case_patients`**: Patient demographics (ICH E2B Section B.1) with PII minimization and age unit validation.
- **`case_reporters`**: Primary and secondary healthcare professional / consumer reporters (ICH E2B Section A.2).
- **`case_products`**: Suspect and concomitant medicinal products with dosage, formulation, lot, and dechallenge/rechallenge outcomes (ICH E2B Section B.4).
- **`case_events`**: Adverse reaction descriptions, MedDRA terms (LLT, PT, SOC), onset/stop dates, outcomes, and seriousness criteria flags (ICH E2B Section B.2).
- **`case_assessments`**: Causality ratings (Reporter/Company) and expectedness determinations.
- **`case_medical_history`**: Relevant medical conditions, dates, and ongoing status.
- **`case_references`**: Literature citations and source reference records.
- **`case_attachments`**: Secure file attachment metadata with SHA-256 verification and file classifications.

### 2. Argus-Inspired Case Entry UI (`CaseEntryForm.tsx`)
- **9 Sub-Tabs**:
  1. *General Info*: Incident country, report type, receipt dates, priority, workflow state.
  2. *Patient*: Identifier, age, gender, weight, height, pregnancy status.
  3. *Reporters*: Multi-row dynamic table for primary and secondary reporters.
  4. *Products*: Multi-row suspect / concomitant drugs with formulation and lot numbers.
  5. *Adverse Events*: Multi-row reactions with MedDRA PT/LLT/SOC and seriousness criteria.
  6. *Medical History*: Concurrent conditions and disease history.
  7. *Assessments*: Causality and expectedness evaluation.
  8. *Narrative & References*: Case narrative, company comments, and citations.
  9. *Attachments*: Document metadata and classifications.
- **Dynamic Seriousness Badge**: Automatically computes case seriousness from event criteria.
- **Draft vs. Final Submission**: Supports partial draft saves (`Save Draft`) and regulatory validation enforcement (`Save Case`).

### 3. Case REST API
| Method | Endpoint | Access | Description |
|---|---|---|---|
| `POST` | `/api/cases` | Authenticated | Creates a new safety case with atomic case number generation |
| `PUT` | `/api/cases/{id}` | Authenticated | Updates case, replaces child collections, increments `version_number` |
| `GET` | `/api/cases/{id}` | Authenticated | Retrieves full case details with all 8 child collections |
| `GET` | `/api/cases/by-number/{caseNumber}` | Authenticated | Retrieves full case details by case number |
| `GET` | `/api/cases` | Authenticated | Searches cases by keyword, country, state, or report type |
| `GET` | `/api/cases/assigned` | Authenticated | Returns cases assigned to the authenticated user |

---

## 10. Automated Testing & Verification

### Backend Tests (46 tests, 100% pass)
```powershell
cd D:\PharmaSafeFresh\backend
mvn test
```
Test suites executed:
- `CaseControllerTest` (9 tests): Creation, validation, authorization, search, retrieval, updates.
- `CaseServiceTest` (5 tests): Transactional case creation, version increments, search filters.
- `AuthenticationControllerTest` & `AuthenticationServiceTest` (13 tests): Auth lifecycle and security.
- `SecurityConfigTest` (6 tests): CSRF, CORS, session policies.
- `AdminInitializationServiceTest` (9 tests): Admin initialization and recovery.
- `HealthControllerTest` (2 tests) & `PharmaSafeApplicationTests` (1 test): Context readiness.
- `TemporaryAccountLockoutDisabledTest` (1 test): Lockout configuration verification.

### Frontend Tests (18 tests, 100% pass)
```powershell
cd D:\PharmaSafeFresh\frontend
npm test -- --run
```
Test suites executed:
- `App.test.tsx` (7 tests): Authentication views, error states, session restoration.
- `Stage3Dashboard.test.tsx` (8 tests): Dashboard layout, Quick Launch toolbar, search query execution, Cases Assigned table, row selection, Case Entry form modal.
- `api.test.ts` (3 tests): Centralized API path normalization and in-memory CSRF caching.

### Production Build
```powershell
cd D:\PharmaSafeFresh\frontend
npm run build
```

---

## 11. Stage Progress

- [x] **Stage 1: Environment, Scaffold & Database Readiness** (COMPLETED)
- [x] **Stage 2: Secure Authentication & Audit System** (COMPLETED)
- [x] **Stage 3: Dashboard & Quick Launch Worklist** (COMPLETED)
- [x] **Stage 4: Case Intake, Duplicate Screening & Initial Entry** (COMPLETED)
- [ ] **Stage 5: Complete Case Form & Regulatory Reporting**

---

## 12. Cloud Deployment Preparation (Render & Supabase)

PharmaSafe is fully configured for zero-cost cloud deployment:

- **Hosting Platform:** Render (Free Tier)
  - `pharmasafe-backend`: Web Service (Spring Boot 3.3.4, Java 17, Port 8080)
  - `pharmasafe-frontend`: Static Site (React 19, Vite SPA, client-side routing)
  - Declarative Blueprint: [`render.yaml`](render.yaml)
- **Database:** Supabase Free PostgreSQL (Version 15+)
  - Connected via IPv4 Supabase Connection Pooler (`aws-0-<region>.pooler.supabase.com:5432`) in Session Mode
  - Schema managed by Flyway migrations (`V1`, `V2`, `V3`)
- **CI/CD Pipeline:** GitHub Actions (`.github/workflows/ci.yml`)
  - Automated testing and packaging on all pushes and pull requests
  - Automatic deployment disabled until manual authorization via `workflow_dispatch`
- **Documentation:** See [Cloud Deployment Guide](docs/cloud-deployment-guide.md) for full setup instructions, environment variables, and rollback procedures.



### Employee clinical processing workstation

Case Processing employees can open an assignment and create or link its clinical case, enter source case data, record duplicate/coding reviews, manage follow-up/laboratory evidence and generate case PDFs within one workstation. Clinical assignments require saved stage evidence before completion. Team Leads and the department Admin inspect the clinical work read-only, receive preserved response PDFs, and retain their existing team scopes. A completed Medical review handoff task exposes a guarded action to route the prepared case into the Medical Reviewer queue.

See [employee workflow, schema and Oracle references](docs/CASE-PROCESSING-TEAMS.md#employee-clinical-workstation-v18). V18 is additive; existing accounts and task/document history are preserved.

### PV Analyst case-series workstation

PV Analysts can query reviewed cases, freeze a defined population with its source revisions and line-listing PDF, and publish analysis against that exact evidence. Safety Managers record acknowledgement, corrections or dated follow-up requests with preserved response PDFs; analysts publish linked replacement reports without changing the originals. Role administration retains department/employee oversight, with current review-status counts on the dashboard.

See [PV Analyst workflow and V19 database safeguards](docs/PV-ANALYST.md#v19--practical-analytical-workflow).

### Medical Review team module

Separate Medical Role Admin, Team Lead and employee workflows, clinical assessment/conclusion entry, PDF exchange and QC/correction routing are documented in [Medical Review teams and clinical work](docs/MEDICAL-REVIEW-TEAMS.md). Migration V20 preserves existing case/account data and creates the isolated Medical team schema.

### College and domain learning

Main Super Admin → **Colleges & domain learning → Colleges & administrators** creates active colleges and scoped College/Domain Admin accounts. Existing clinical administration remains available through **Main Super Admin workspace**.

Students open **Student registration**, select an active college, complete their details and select all seven domains. The home page offers only **Login** and **Student registration**. Students use their Student ID and password in the common login (username and email also work); their verified account opens their own college workspace automatically. Common sign-in opens each account's own dashboard. Students can monitor pending selections; their College Administration uses **Grant Student Access** on the seven-domain selection page to confirm approval or rejection of pending domain requests before work becomes accessible.

College administration accounts assign individual or whole-cohort work, inspect evidence, return submissions with feedback or accept completion. Students save progress, submit domain-specific evidence and supporting PDFs, and retain submission history. A single active Domain Admin manages colleges, students and work across all seven domains. Domain Admin and College Administration first see a sidebar-free seven-card selection screen; navigation appears after selecting a domain. College Administration management stays limited to its own college. Super Admin appoints this account once, without choosing a domain. V22 upgrades the earliest active legacy Domain Admin to this authority and keeps other legacy grants inactive with their history preserved. Domain Admin creates college work orders; College Administration dispatches original instructions to one student, selected Student IDs or the approved cohort. Work can be corrected before student activity; later removal archives the assignment with evidence retained. Student IDs are enrollment identifiers. V23 keeps all seven memberships mandatory at transaction commit, stores immutable management history, links orders to assignments with college/domain foreign keys, and saves user display preferences. Reports use current college, Student ID, domain and status filters and preserve the generated PDF.


### College registration and approvals (V24)

Student IDs are generated inside the successful backend registration transaction, using the college code and a locked per-college sequence (for example `SVERI-0001`). The success dialog displays the confirmed name, college and Student ID with a copy button; no identifier is previewed or generated by the browser. Existing `ST-` identifiers and login aliases remain valid. Failed registrations roll back sequence updates.

College Administration → **Grant Student Access** lists only that college’s pending students. Choose Approve or Reject, enter a reason and confirm. Version checks keep all pending-domain decisions atomic. Domain Admin retains oversight and management but cannot grant college enrollment. Main Super Admin’s existing per-domain authority remains unchanged. Completed and Pending Work use dedicated domain URLs so direct access and refresh retain the selected view.


### Advanced college reporting and login options (V25)

The home page offers **User Login** and **College Administration Login**, alongside student registration. Students, safety teams, Domain Admin and Main Super Admin use User Login. College administration accounts use the dedicated college login tab; the backend rejects a valid account submitted through the wrong flow without granting a session. Internal role identifiers and legacy API sign-in remain compatible.

College Administration and Domain Admin can choose **Reports across domains** from the education dashboard. Select all students or an individual student, select all authorized domains or one/multiple domains, then use **Apply Filters**. Domain Admin can also choose all colleges or one college; the student selector refreshes for that college. **Reset Filters** restores the complete authorized scope. Summary cards and paginated assignment records reflect the applied selection. **View student report** narrows the records to one student, while PDF history preserves individual and combined exports.

PDF exports retain the existing 200-assignment limit and never silently truncate a selection; narrow the filters if the limit is exceeded. College reports are enforced within the account's own college, including viewing student-generated progress PDFs from that college. Students retain their own single-domain report workflow. Domain access is checked for every selected domain both when generating and downloading a PDF. V25 adds only an immutable report/domain association, backfills existing exports, and preserves their snapshot, PDF bytes and hash.

Main Super Admin → Colleges & domain learning → **Reports across domains** provides global education reports across all colleges, students and seven domains. College/student/domain/status filters, preserved PDFs and report history reuse the shared reporting screen. Super Admin retains college/account management and access to authorized reports generated by other education users; College Administration remains college-scoped and Domain Admin remains grant-scoped.

## Role-based meetings

Super Admin, Domain Admin, College Administration and students have a **Meetings & invitations** workspace with permanent PostgreSQL scheduling, scoped invitations, history, notifications, attendance and private Jitsi integration. See [MEETINGS_SETUP.md](MEETINGS_SETUP.md) for the free JaaS Developer plan, backend environment variables, APIs, security/attendance limits and live-media verification checklist. Provider configuration is required to start video; the app does not silently use public rooms.

## Structured domain work and quantitative PV review

[INDUSTRY_WORKFLOWS.md](INDUSTRY_WORKFLOWS.md) explains the versioned seven-domain workbenches, final-submission checks, saved inputs/calculated outputs, PV PRR/ROR calculations and frozen clinical cohort analysis. New assignment forms enable structured work by default; existing assignments and report files retain their original requirements and evidence. V27 adds versioned JSONB snapshots without replacing identity, task or report tables.

## PharmaSafe Careers — placement management
See [Placement module end-to-end report](docs/PLACEMENT_MODULE_REPORT.md) and [Placement foundation (V30)](docs/PLACEMENT_FOUNDATION.md) for the database model, role scopes, recruitment lifecycle, operating steps, verification and release boundaries.
