-- Placement is a separate bounded context. Existing education identities remain authoritative.
INSERT INTO workspace_roles(code,display_name,workspace,assignable) VALUES
 ('ROLE_PLACEMENT_OFFICER','College Placement Officer','placement',FALSE),
 ('ROLE_RECRUITER','Company Recruiter','placement',FALSE);

CREATE TABLE placement_companies (
 id BIGSERIAL PRIMARY KEY, name VARCHAR(180) NOT NULL CHECK(length(trim(name))>0),
 website VARCHAR(500) NOT NULL DEFAULT '', description VARCHAR(3000) NOT NULL DEFAULT '',
 status VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','VERIFIED','SUSPENDED')),
 created_by BIGINT NOT NULL REFERENCES users(id), created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 verified_by BIGINT REFERENCES users(id), verified_at TIMESTAMPTZ,
 CHECK(status<>'VERIFIED' OR (verified_by IS NOT NULL AND verified_at IS NOT NULL))
);
CREATE UNIQUE INDEX ux_placement_company_name ON placement_companies(lower(name));
CREATE TABLE placement_officers (
 user_id BIGINT PRIMARY KEY REFERENCES users(id), college_id BIGINT NOT NULL REFERENCES edu_colleges(id),
 active BOOLEAN NOT NULL DEFAULT TRUE, appointed_by BIGINT NOT NULL REFERENCES users(id),
 created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_placement_officer_college ON placement_officers(college_id);
CREATE TABLE placement_recruiters (
 user_id BIGINT PRIMARY KEY REFERENCES users(id), company_id BIGINT NOT NULL REFERENCES placement_companies(id),
 active BOOLEAN NOT NULL DEFAULT TRUE, appointed_by BIGINT NOT NULL REFERENCES users(id),
 created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_placement_recruiter_company ON placement_recruiters(company_id);
CREATE FUNCTION verify_placement_grant() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM users WHERE id=NEW.user_id AND role=CASE WHEN TG_TABLE_NAME='placement_officers' THEN 'ROLE_PLACEMENT_OFFICER' ELSE 'ROLE_RECRUITER' END)
 OR NOT EXISTS(SELECT 1 FROM users WHERE id=NEW.appointed_by AND role='ROLE_ADMIN' AND enabled AND account_status='APPROVED' AND NOT locked)
 THEN RAISE EXCEPTION 'Placement grant requires matching account and administrator' USING ERRCODE='23514'; END IF;
 IF TG_OP='UPDATE' AND (NEW.user_id<>OLD.user_id OR NEW.appointed_by<>OLD.appointed_by OR (to_jsonb(NEW)->>'college_id') IS DISTINCT FROM (to_jsonb(OLD)->>'college_id') OR (to_jsonb(NEW)->>'company_id') IS DISTINCT FROM (to_jsonb(OLD)->>'company_id')) THEN RAISE EXCEPTION 'Placement identity is immutable' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_officers BEFORE INSERT OR UPDATE ON placement_officers FOR EACH ROW EXECUTE FUNCTION verify_placement_grant();
CREATE TRIGGER trg_placement_recruiters BEFORE INSERT OR UPDATE ON placement_recruiters FOR EACH ROW EXECUTE FUNCTION verify_placement_grant();

CREATE TABLE placement_jobs (
 id BIGSERIAL PRIMARY KEY, company_id BIGINT NOT NULL REFERENCES placement_companies(id),
 created_by BIGINT NOT NULL REFERENCES users(id), title VARCHAR(160) NOT NULL CHECK(length(trim(title))>0),
 domain VARCHAR(32) NOT NULL REFERENCES workspace_roles(code) CHECK(domain IN ('ROLE_CASE_PROCESSOR','ROLE_MEDICAL_REVIEWER','ROLE_QUALITY_REVIEWER','ROLE_SAFETY_MANAGER','ROLE_REPORTING_SPECIALIST','ROLE_AUDITOR','ROLE_PV_ANALYST')),
 employment_type VARCHAR(16) NOT NULL CHECK(employment_type IN ('FULL_TIME','INTERNSHIP')),
 location VARCHAR(160) NOT NULL, compensation VARCHAR(160) NOT NULL DEFAULT '',
 description VARCHAR(5000) NOT NULL, requirements VARCHAR(3000) NOT NULL,
 vacancies INT NOT NULL CHECK(vacancies BETWEEN 1 AND 10000), deadline TIMESTAMPTZ NOT NULL,
 all_colleges BOOLEAN NOT NULL, status VARCHAR(16) NOT NULL DEFAULT 'OPEN' CHECK(status IN ('OPEN','CLOSED')),
 created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_placement_jobs_catalog ON placement_jobs(status,deadline,id);
CREATE INDEX idx_placement_jobs_company ON placement_jobs(company_id,id);
CREATE TABLE placement_job_colleges (
 job_id BIGINT NOT NULL REFERENCES placement_jobs(id), college_id BIGINT NOT NULL REFERENCES edu_colleges(id),
 PRIMARY KEY(job_id,college_id)
);
CREATE INDEX idx_placement_college_jobs ON placement_job_colleges(college_id,job_id);
CREATE TABLE placement_applications (
 id BIGSERIAL PRIMARY KEY, job_id BIGINT NOT NULL REFERENCES placement_jobs(id),
 student_id BIGINT NOT NULL, college_id BIGINT NOT NULL, FOREIGN KEY(student_id,college_id) REFERENCES edu_students(id,college_id),
 status VARCHAR(16) NOT NULL DEFAULT 'APPLIED' CHECK(status IN ('APPLIED','WITHDRAWN')),
 share_training BOOLEAN NOT NULL, consent_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 statement VARCHAR(2000) NOT NULL DEFAULT '', created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 withdrawn_at TIMESTAMPTZ, UNIQUE(job_id,student_id),
 CHECK((status='WITHDRAWN')=(withdrawn_at IS NOT NULL))
);
CREATE INDEX idx_placement_apps_college ON placement_applications(college_id,id DESC);
CREATE INDEX idx_placement_apps_student ON placement_applications(student_id,id DESC);
CREATE TABLE placement_events (
 id BIGSERIAL PRIMARY KEY, actor_id BIGINT NOT NULL REFERENCES users(id), action VARCHAR(64) NOT NULL,
 subject_id BIGINT NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_placement_event_subject ON placement_events(action,subject_id);
CREATE FUNCTION protect_placement_event() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 RAISE EXCEPTION 'Placement audit events are append-only' USING ERRCODE='23514';
END $$;
CREATE TRIGGER trg_placement_events BEFORE UPDATE OR DELETE ON placement_events FOR EACH ROW EXECUTE FUNCTION protect_placement_event();
CREATE FUNCTION verify_placement_application() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF TG_OP='INSERT' THEN
 IF NEW.status<>'APPLIED' THEN RAISE EXCEPTION 'New application must be submitted' USING ERRCODE='23514'; END IF;
 IF NOT EXISTS(SELECT 1 FROM placement_jobs j JOIN placement_companies c ON c.id=j.company_id
 JOIN edu_colleges ec ON ec.id=NEW.college_id JOIN edu_students s ON s.id=NEW.student_id AND s.college_id=ec.id
 JOIN users u ON u.id=s.user_id WHERE j.id=NEW.job_id AND j.status='OPEN' AND j.deadline>CURRENT_TIMESTAMP
 AND c.status='VERIFIED' AND ec.active AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked
 AND (j.all_colleges OR EXISTS(SELECT 1 FROM placement_job_colleges jc WHERE jc.job_id=j.id AND jc.college_id=ec.id)))
 THEN RAISE EXCEPTION 'Job is not open for this student college' USING ERRCODE='23514'; END IF;
 ELSIF NEW.job_id<>OLD.job_id OR NEW.student_id<>OLD.student_id OR NEW.college_id<>OLD.college_id
 OR NEW.share_training<>OLD.share_training OR NEW.consent_at<>OLD.consent_at OR NEW.statement<>OLD.statement
 OR OLD.status<>'APPLIED' OR NEW.status<>'WITHDRAWN' THEN
 RAISE EXCEPTION 'Application evidence is immutable; only withdrawal is allowed' USING ERRCODE='23514';
 END IF; RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_application BEFORE INSERT OR UPDATE ON placement_applications FOR EACH ROW EXECUTE FUNCTION verify_placement_application();

-- Database-level guardrails, independent of UI and HTTP role checks.
CREATE FUNCTION verify_placement_job() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF TG_OP='INSERT' AND NOT EXISTS(SELECT 1 FROM placement_recruiters r JOIN users u ON u.id=r.user_id JOIN placement_companies c ON c.id=r.company_id
 WHERE r.user_id=NEW.created_by AND r.company_id=NEW.company_id AND r.active AND c.status='VERIFIED' AND u.role='ROLE_RECRUITER' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked)
 THEN RAISE EXCEPTION 'Verified company recruiter must own job' USING ERRCODE='23514'; END IF;
 IF TG_OP='UPDATE' AND (NEW.company_id<>OLD.company_id OR NEW.created_by<>OLD.created_by OR NEW.all_colleges<>OLD.all_colleges OR OLD.status='CLOSED')
 THEN RAISE EXCEPTION 'Job identity and audience are immutable; closed records are retained' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_job BEFORE INSERT OR UPDATE ON placement_jobs FOR EACH ROW EXECUTE FUNCTION verify_placement_job();
CREATE FUNCTION verify_placement_company() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM users WHERE id=NEW.created_by AND role='ROLE_ADMIN') OR
 (NEW.status='VERIFIED' AND NOT EXISTS(SELECT 1 FROM users WHERE id=NEW.verified_by AND role='ROLE_ADMIN' AND enabled AND account_status='APPROVED' AND NOT locked))
 THEN RAISE EXCEPTION 'Company requires authorized administrator verification' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_company BEFORE INSERT OR UPDATE ON placement_companies FOR EACH ROW EXECUTE FUNCTION verify_placement_company();
CREATE FUNCTION verify_placement_audience() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM placement_jobs j JOIN edu_colleges c ON c.id=NEW.college_id WHERE j.id=NEW.job_id AND NOT j.all_colleges AND c.active)
 THEN RAISE EXCEPTION 'Explicit college audience requires an active college and restricted job' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_audience BEFORE INSERT OR UPDATE ON placement_job_colleges FOR EACH ROW EXECUTE FUNCTION verify_placement_audience();
CREATE FUNCTION preserve_placement_record() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 RAISE EXCEPTION 'Placement records are retained for audit' USING ERRCODE='23514';
END $$;
CREATE TRIGGER trg_placement_application_delete BEFORE DELETE ON placement_applications FOR EACH ROW EXECUTE FUNCTION preserve_placement_record();
CREATE TRIGGER trg_placement_job_delete BEFORE DELETE ON placement_jobs FOR EACH ROW EXECUTE FUNCTION preserve_placement_record();
CREATE TRIGGER trg_placement_audience_delete BEFORE UPDATE OR DELETE ON placement_job_colleges FOR EACH ROW EXECUTE FUNCTION preserve_placement_record();

-- Supabase browser clients should never directly read recruitment or consent evidence.
-- Spring Boot connects as the schema owner; no anonymous/authenticated Data API policies are granted.
ALTER TABLE placement_companies ENABLE ROW LEVEL SECURITY;
ALTER TABLE placement_officers ENABLE ROW LEVEL SECURITY;
ALTER TABLE placement_recruiters ENABLE ROW LEVEL SECURITY;
ALTER TABLE placement_jobs ENABLE ROW LEVEL SECURITY;
ALTER TABLE placement_job_colleges ENABLE ROW LEVEL SECURITY;
ALTER TABLE placement_applications ENABLE ROW LEVEL SECURITY;
ALTER TABLE placement_events ENABLE ROW LEVEL SECURITY;
-- A restricted listing must have at least one explicit participating college when committed.
CREATE FUNCTION require_placement_audience() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT NEW.all_colleges AND NOT EXISTS(SELECT 1 FROM placement_job_colleges WHERE job_id=NEW.id)
 THEN RAISE EXCEPTION 'Restricted job requires a participating college' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE CONSTRAINT TRIGGER trg_placement_required_audience AFTER INSERT ON placement_jobs
 DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION require_placement_audience();
