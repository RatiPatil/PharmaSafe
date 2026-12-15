CREATE OR REPLACE FUNCTION verify_placement_job() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF TG_OP='INSERT' THEN
  IF NEW.college_owner_id IS NOT NULL THEN
   IF NEW.all_colleges OR NOT placement_officer_owns_college(NEW.created_by,NEW.college_owner_id) OR NOT EXISTS(SELECT 1 FROM placement_companies c WHERE c.id=NEW.company_id AND c.status='VERIFIED' AND (c.college_owner_id IS NULL OR c.college_owner_id=NEW.college_owner_id)) THEN RAISE EXCEPTION 'College job requires own college scope and verified company' USING ERRCODE='23514'; END IF;
  ELSE
   IF NOT EXISTS(SELECT 1 FROM users u JOIN placement_companies c ON c.id=NEW.company_id WHERE u.id=NEW.created_by AND u.role='ROLE_ADMIN' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked AND c.status='VERIFIED' AND c.college_owner_id IS NULL) AND NOT EXISTS(SELECT 1 FROM placement_recruiters r JOIN users u ON u.id=r.user_id JOIN placement_companies c ON c.id=r.company_id WHERE r.user_id=NEW.created_by AND r.company_id=NEW.company_id AND r.active AND c.status='VERIFIED' AND c.college_owner_id IS NULL AND u.role='ROLE_RECRUITER' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked) THEN RAISE EXCEPTION 'Verified global recruiter required' USING ERRCODE='23514'; END IF;
  END IF;
 ELSIF NEW.college_owner_id IS DISTINCT FROM OLD.college_owner_id OR NEW.company_id<>OLD.company_id OR NEW.created_by<>OLD.created_by OR NEW.all_colleges<>OLD.all_colleges OR OLD.status='CLOSED' THEN RAISE EXCEPTION 'Job identity and audience are immutable' USING ERRCODE='23514'; END IF;RETURN NEW;
END $$;
CREATE OR REPLACE FUNCTION placement_guard_drive() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM placement_jobs j JOIN placement_companies c ON c.id=j.company_id WHERE j.id=NEW.job_id AND j.status='OPEN' AND c.status='VERIFIED' AND (EXISTS(SELECT 1 FROM users u WHERE u.id=NEW.created_by AND u.role='ROLE_ADMIN' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked) OR (j.college_owner_id IS NOT NULL AND placement_officer_owns_college(NEW.created_by,j.college_owner_id)) OR (j.college_owner_id IS NULL AND EXISTS(SELECT 1 FROM placement_recruiters r JOIN users u ON u.id=r.user_id WHERE r.company_id=j.company_id AND r.user_id=NEW.created_by AND r.active AND u.role='ROLE_RECRUITER' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked)))) THEN RAISE EXCEPTION 'Drive requires owning authority' USING ERRCODE='23514'; END IF;RETURN NEW;
END $$;

ALTER TABLE placement_company_details ENABLE ROW LEVEL SECURITY;
ALTER TABLE placement_company_colleges ENABLE ROW LEVEL SECURITY;
ALTER TABLE placement_company_domains ENABLE ROW LEVEL SECURITY;
ALTER TABLE meeting_target_colleges ENABLE ROW LEVEL SECURITY;
