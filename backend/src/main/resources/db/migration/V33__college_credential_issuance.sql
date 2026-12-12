-- College administrators may issue placement credentials only for their own college.
CREATE OR REPLACE FUNCTION placement_guard_credential() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT (
 placement_officer_owns_college(NEW.issued_by,NEW.college_id)
 OR EXISTS(SELECT 1 FROM edu_college_admins a JOIN users u ON u.id=a.user_id JOIN edu_colleges c ON c.id=a.college_id WHERE a.user_id=NEW.issued_by AND a.college_id=NEW.college_id AND a.active AND c.active AND u.role='ROLE_COLLEGE_ADMIN' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked)
 ) AND (TG_OP='INSERT' OR NEW.revision<>OLD.revision) THEN RAISE EXCEPTION 'Only owning active college authority issues credentials' USING ERRCODE='23514'; END IF;
 IF TG_OP='UPDATE' AND (NEW.student_id<>OLD.student_id OR NEW.college_id<>OLD.college_id OR NEW.login_id<>OLD.login_id OR NEW.revision<OLD.revision OR (NEW.password_hash<>OLD.password_hash OR NEW.active<>OLD.active OR NEW.issued_by<>OLD.issued_by) AND NEW.revision<=OLD.revision) THEN RAISE EXCEPTION 'Credential identity is fixed and changes require new revision' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
