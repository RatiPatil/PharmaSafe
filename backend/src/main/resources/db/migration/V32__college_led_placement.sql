-- Separate placement credential for the existing student identity. No academic password is copied.
CREATE TABLE placement_student_credentials (
 student_id BIGINT PRIMARY KEY, college_id BIGINT NOT NULL, FOREIGN KEY(student_id,college_id) REFERENCES edu_students(id,college_id),
 login_id VARCHAR(64) NOT NULL UNIQUE CHECK(login_id ~ '^CAREER-[A-Z0-9-]+$'), password_hash VARCHAR(128) NOT NULL,
 active BOOLEAN NOT NULL DEFAULT TRUE, revision BIGINT NOT NULL DEFAULT 1 CHECK(revision>0),
 failed_attempts INTEGER NOT NULL DEFAULT 0 CHECK(failed_attempts BETWEEN 0 AND 3),
 issued_by BIGINT NOT NULL REFERENCES users(id), issued_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_placement_credential_college ON placement_student_credentials(college_id,student_id);
ALTER TABLE placement_student_credentials ENABLE ROW LEVEL SECURITY;
CREATE FUNCTION placement_guard_credential() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM placement_officers p JOIN users u ON u.id=p.user_id JOIN edu_colleges c ON c.id=p.college_id WHERE p.user_id=NEW.issued_by AND p.college_id=NEW.college_id AND p.active AND c.active AND u.role='ROLE_PLACEMENT_OFFICER' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked)
 AND (TG_OP='INSERT' OR NEW.revision<>OLD.revision) THEN RAISE EXCEPTION 'Only owning active college officer issues credentials' USING ERRCODE='23514'; END IF;
 IF TG_OP='UPDATE' AND (NEW.student_id<>OLD.student_id OR NEW.college_id<>OLD.college_id OR NEW.login_id<>OLD.login_id OR NEW.revision<OLD.revision OR (NEW.password_hash<>OLD.password_hash OR NEW.active<>OLD.active) AND NEW.revision<=OLD.revision) THEN RAISE EXCEPTION 'Credential identity is fixed and changes require new revision' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_student_credential BEFORE INSERT OR UPDATE ON placement_student_credentials FOR EACH ROW EXECUTE FUNCTION placement_guard_credential();
CREATE TRIGGER trg_placement_student_credential_delete BEFORE DELETE ON placement_student_credentials FOR EACH ROW EXECUTE FUNCTION preserve_placement_record();

ALTER TABLE placement_companies ADD COLUMN college_owner_id BIGINT REFERENCES edu_colleges(id);
ALTER TABLE placement_jobs ADD COLUMN college_owner_id BIGINT REFERENCES edu_colleges(id);
DROP INDEX ux_placement_company_name;
CREATE UNIQUE INDEX ux_placement_global_company_name ON placement_companies(lower(name)) WHERE college_owner_id IS NULL;
CREATE UNIQUE INDEX ux_placement_college_company_name ON placement_companies(college_owner_id,lower(name)) WHERE college_owner_id IS NOT NULL;
CREATE INDEX idx_placement_college_company ON placement_companies(college_owner_id);
CREATE INDEX idx_placement_college_job ON placement_jobs(college_owner_id,id);
CREATE FUNCTION placement_officer_owns_college(actor BIGINT,college BIGINT) RETURNS BOOLEAN LANGUAGE sql STABLE AS $$
 SELECT EXISTS(SELECT 1 FROM placement_officers p JOIN users u ON u.id=p.user_id JOIN edu_colleges c ON c.id=p.college_id WHERE p.user_id=actor AND p.college_id=college AND p.active AND c.active AND u.role='ROLE_PLACEMENT_OFFICER' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked)
$$;
CREATE OR REPLACE FUNCTION verify_placement_company() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF TG_OP='UPDATE' AND (NEW.college_owner_id IS DISTINCT FROM OLD.college_owner_id OR NEW.created_by<>OLD.created_by) THEN RAISE EXCEPTION 'Company scope is permanent' USING ERRCODE='23514'; END IF;
 IF NEW.college_owner_id IS NULL THEN
  IF NOT EXISTS(SELECT 1 FROM users WHERE id=NEW.created_by AND role='ROLE_ADMIN') OR (NEW.status='VERIFIED' AND NOT EXISTS(SELECT 1 FROM users WHERE id=NEW.verified_by AND role='ROLE_ADMIN' AND enabled AND account_status='APPROVED' AND NOT locked)) THEN RAISE EXCEPTION 'Global company requires administrator verification' USING ERRCODE='23514'; END IF;
 ELSE
  IF (TG_OP='INSERT' AND NOT placement_officer_owns_college(NEW.created_by,NEW.college_owner_id)) OR (NEW.status='VERIFIED' AND NOT placement_officer_owns_college(NEW.verified_by,NEW.college_owner_id)) THEN RAISE EXCEPTION 'College company requires owning college verification' USING ERRCODE='23514'; END IF;
 END IF;RETURN NEW;
END $$;
CREATE OR REPLACE FUNCTION verify_placement_job() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF TG_OP='INSERT' THEN
  IF NEW.college_owner_id IS NOT NULL THEN
   IF NEW.all_colleges OR NOT placement_officer_owns_college(NEW.created_by,NEW.college_owner_id) OR NOT EXISTS(SELECT 1 FROM placement_companies c WHERE c.id=NEW.company_id AND c.status='VERIFIED' AND (c.college_owner_id IS NULL OR c.college_owner_id=NEW.college_owner_id)) THEN RAISE EXCEPTION 'College job requires own college scope and verified company' USING ERRCODE='23514'; END IF;
  ELSE
   IF NOT EXISTS(SELECT 1 FROM placement_recruiters r JOIN users u ON u.id=r.user_id JOIN placement_companies c ON c.id=r.company_id WHERE r.user_id=NEW.created_by AND r.company_id=NEW.company_id AND r.active AND c.status='VERIFIED' AND c.college_owner_id IS NULL AND u.role='ROLE_RECRUITER' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked) THEN RAISE EXCEPTION 'Verified global recruiter required' USING ERRCODE='23514'; END IF;
  END IF;
 ELSIF NEW.college_owner_id IS DISTINCT FROM OLD.college_owner_id OR NEW.company_id<>OLD.company_id OR NEW.created_by<>OLD.created_by OR NEW.all_colleges<>OLD.all_colleges OR OLD.status='CLOSED' THEN RAISE EXCEPTION 'Job identity and audience are immutable' USING ERRCODE='23514'; END IF;RETURN NEW;
END $$;
CREATE OR REPLACE FUNCTION verify_placement_audience() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM placement_jobs j JOIN edu_colleges c ON c.id=NEW.college_id WHERE j.id=NEW.job_id AND NOT j.all_colleges AND c.active AND (j.college_owner_id IS NULL OR j.college_owner_id=c.id)) THEN RAISE EXCEPTION 'Invalid college audience' USING ERRCODE='23514'; END IF;RETURN NEW;
END $$;
-- Existing lifecycle guards call this function; college officers can coordinate only their own college-published jobs.
CREATE OR REPLACE FUNCTION placement_recruiter_owns_application(app BIGINT, actor BIGINT) RETURNS BOOLEAN LANGUAGE sql STABLE AS $$
 SELECT EXISTS(SELECT 1 FROM placement_applications a JOIN placement_jobs j ON j.id=a.job_id JOIN placement_companies c ON c.id=j.company_id WHERE a.id=app AND a.status='APPLIED' AND c.status='VERIFIED'
 AND ((j.college_owner_id IS NOT NULL AND a.college_id=j.college_owner_id AND placement_officer_owns_college(actor,j.college_owner_id))
 OR (j.college_owner_id IS NULL AND EXISTS(SELECT 1 FROM placement_recruiters r JOIN users u ON u.id=r.user_id WHERE r.company_id=j.company_id AND r.user_id=actor AND r.active AND u.role='ROLE_RECRUITER' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked))))
$$;
CREATE OR REPLACE FUNCTION placement_guard_drive() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM placement_jobs j JOIN placement_companies c ON c.id=j.company_id WHERE j.id=NEW.job_id AND j.status='OPEN' AND c.status='VERIFIED' AND ((j.college_owner_id IS NOT NULL AND placement_officer_owns_college(NEW.created_by,j.college_owner_id)) OR (j.college_owner_id IS NULL AND EXISTS(SELECT 1 FROM placement_recruiters r JOIN users u ON u.id=r.user_id WHERE r.company_id=j.company_id AND r.user_id=NEW.created_by AND r.active AND u.role='ROLE_RECRUITER' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked)))) THEN RAISE EXCEPTION 'Drive requires owning authority' USING ERRCODE='23514'; END IF;RETURN NEW;
END $$;
CREATE OR REPLACE FUNCTION placement_guard_drive_cancel() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM placement_drives d JOIN placement_jobs j ON j.id=d.job_id JOIN placement_companies c ON c.id=j.company_id WHERE d.id=NEW.drive_id AND d.starts_at>CURRENT_TIMESTAMP AND c.status='VERIFIED' AND ((j.college_owner_id IS NOT NULL AND placement_officer_owns_college(NEW.cancelled_by,j.college_owner_id)) OR (j.college_owner_id IS NULL AND EXISTS(SELECT 1 FROM placement_recruiters r JOIN users u ON u.id=r.user_id WHERE r.company_id=j.company_id AND r.user_id=NEW.cancelled_by AND r.active AND u.role='ROLE_RECRUITER' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked)))) THEN RAISE EXCEPTION 'Drive cancellation requires owning authority' USING ERRCODE='23514'; END IF;RETURN NEW;
END $$;
CREATE FUNCTION placement_guard_global_recruiter() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF EXISTS(SELECT 1 FROM placement_companies WHERE id=NEW.company_id AND college_owner_id IS NOT NULL) THEN RAISE EXCEPTION 'College-owned companies are managed by their placement officers' USING ERRCODE='23514'; END IF; RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_global_recruiter BEFORE INSERT OR UPDATE ON placement_recruiters FOR EACH ROW EXECUTE FUNCTION placement_guard_global_recruiter();
