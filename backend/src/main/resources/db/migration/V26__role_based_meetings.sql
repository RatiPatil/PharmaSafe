-- One durable meeting, many invitations; cancelled/ended records are retained.
CREATE TABLE meetings(
 id BIGSERIAL PRIMARY KEY,public_id VARCHAR(36) NOT NULL UNIQUE,title VARCHAR(160) NOT NULL CHECK(length(trim(title))>0),description VARCHAR(4000) NOT NULL,agenda VARCHAR(4000) NOT NULL,instructions VARCHAR(2000) NOT NULL,
 organizer_id BIGINT NOT NULL REFERENCES users(id),organizer_name VARCHAR(180) NOT NULL,organizer_role VARCHAR(32) NOT NULL CHECK(organizer_role IN ('ROLE_ADMIN','ROLE_DOMAIN_ADMIN','ROLE_COLLEGE_ADMIN')),
 college_id BIGINT REFERENCES edu_colleges(id),domain VARCHAR(32) REFERENCES workspace_roles(code),starts_at TIMESTAMPTZ NOT NULL,ends_at TIMESTAMPTZ NOT NULL CHECK(ends_at>starts_at),time_zone VARCHAR(64) NOT NULL,
 meeting_type VARCHAR(16) NOT NULL CHECK(meeting_type IN ('INSTANT','SCHEDULED')),provider VARCHAR(16) NOT NULL CHECK(provider='JAAS'),room_id VARCHAR(64) NOT NULL UNIQUE,status VARCHAR(16) NOT NULL CHECK(status IN ('SCHEDULED','ONGOING','COMPLETED','CANCELLED')),host_approval BOOLEAN NOT NULL DEFAULT FALSE,
 created_at TIMESTAMPTZ NOT NULL,updated_at TIMESTAMPTZ NOT NULL,row_version BIGINT NOT NULL DEFAULT 0,
 CHECK(domain IS NULL OR domain IN ('ROLE_CASE_PROCESSOR','ROLE_MEDICAL_REVIEWER','ROLE_QUALITY_REVIEWER','ROLE_SAFETY_MANAGER','ROLE_REPORTING_SPECIALIST','ROLE_AUDITOR','ROLE_PV_ANALYST')),
 CHECK(organizer_role<>'ROLE_COLLEGE_ADMIN' OR college_id IS NOT NULL));
CREATE TABLE meeting_participants(id BIGSERIAL PRIMARY KEY,meeting_id BIGINT NOT NULL REFERENCES meetings(id),user_id BIGINT NOT NULL REFERENCES users(id),name_snapshot VARCHAR(180) NOT NULL,role_snapshot VARCHAR(32) NOT NULL CHECK(role_snapshot IN ('ROLE_DOMAIN_ADMIN','ROLE_COLLEGE_ADMIN','ROLE_STUDENT')),admission VARCHAR(16) NOT NULL CHECK(admission IN ('INVITED','WAITING','APPROVED')),invited_at TIMESTAMPTZ NOT NULL,UNIQUE(meeting_id,user_id));
CREATE TABLE meeting_attendance(id BIGSERIAL PRIMARY KEY,meeting_id BIGINT NOT NULL REFERENCES meetings(id),user_id BIGINT NOT NULL REFERENCES users(id),session_id VARCHAR(36) NOT NULL UNIQUE,joined_at TIMESTAMPTZ NOT NULL,last_seen_at TIMESTAMPTZ NOT NULL,left_at TIMESTAMPTZ,source VARCHAR(32) NOT NULL CHECK(source='AUTHENTICATED_CLIENT'),CHECK(last_seen_at>=joined_at),CHECK(left_at IS NULL OR left_at>=joined_at));
CREATE UNIQUE INDEX uq_meeting_attendance_open ON meeting_attendance(meeting_id,user_id) WHERE left_at IS NULL;
CREATE TABLE meeting_notifications(id BIGSERIAL PRIMARY KEY,meeting_id BIGINT NOT NULL REFERENCES meetings(id),user_id BIGINT NOT NULL REFERENCES users(id),kind VARCHAR(32) NOT NULL CHECK(kind IN ('INVITED','RESCHEDULED','CANCELLED','STARTING','ENDED','STARTS_SOON')),revision BIGINT NOT NULL,created_at TIMESTAMPTZ NOT NULL,read_at TIMESTAMPTZ,UNIQUE(meeting_id,user_id,kind,revision));
CREATE TABLE meeting_events(id BIGSERIAL PRIMARY KEY,meeting_id BIGINT NOT NULL REFERENCES meetings(id),actor_id BIGINT NOT NULL REFERENCES users(id),action VARCHAR(32) NOT NULL,detail VARCHAR(4000) NOT NULL,created_at TIMESTAMPTZ NOT NULL);
CREATE INDEX idx_meetings_owner_time ON meetings(organizer_id,starts_at DESC);
CREATE INDEX idx_meetings_state_time ON meetings(status,starts_at);
CREATE INDEX idx_meetings_college_domain ON meetings(college_id,domain);
CREATE INDEX idx_meeting_invites_user ON meeting_participants(user_id,meeting_id);
CREATE INDEX idx_meeting_notification_user ON meeting_notifications(user_id,created_at DESC);
CREATE INDEX idx_meeting_attendance_user ON meeting_attendance(meeting_id,user_id,joined_at);
CREATE TRIGGER trg_meeting_events_immutable BEFORE UPDATE OR DELETE ON meeting_events FOR EACH ROW EXECUTE FUNCTION protect_security_audit();
CREATE FUNCTION protect_meeting_history() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'Meeting history cannot be deleted' USING ERRCODE='23514'; END $$;
CREATE TRIGGER trg_meetings_keep_history BEFORE DELETE ON meetings FOR EACH ROW EXECUTE FUNCTION protect_meeting_history();
CREATE TRIGGER trg_meeting_participants_keep_history BEFORE DELETE ON meeting_participants FOR EACH ROW EXECUTE FUNCTION protect_meeting_history();
CREATE TRIGGER trg_meeting_attendance_keep_history BEFORE DELETE ON meeting_attendance FOR EACH ROW EXECUTE FUNCTION protect_meeting_history();
-- Immutable ownership and private room identity; rescheduling updates the same row.
CREATE FUNCTION verify_meeting_identity() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF TG_OP='UPDATE' AND (NEW.organizer_id<>OLD.organizer_id OR NEW.organizer_role<>OLD.organizer_role OR NEW.room_id<>OLD.room_id OR NEW.public_id<>OLD.public_id OR NEW.college_id IS DISTINCT FROM OLD.college_id OR NEW.domain IS DISTINCT FROM OLD.domain) THEN RAISE EXCEPTION 'Meeting ownership and scope cannot change' USING ERRCODE='23514'; END IF;
 IF TG_OP='INSERT' AND NOT EXISTS(SELECT 1 FROM users u WHERE u.id=NEW.organizer_id AND u.role=NEW.organizer_role AND u.enabled AND NOT u.locked AND u.account_status='APPROVED' AND (u.role='ROLE_ADMIN' OR u.role='ROLE_DOMAIN_ADMIN' AND EXISTS(SELECT 1 FROM edu_domain_admins a WHERE a.user_id=u.id AND a.active AND (a.domain IS NULL OR a.domain=NEW.domain)) OR u.role='ROLE_COLLEGE_ADMIN' AND EXISTS(SELECT 1 FROM edu_college_admins a JOIN edu_colleges c ON c.id=a.college_id WHERE a.user_id=u.id AND a.active AND c.active AND c.id=NEW.college_id))) THEN RAISE EXCEPTION 'Authorized meeting organizer required' USING ERRCODE='23514'; END IF;
 RETURN NEW;END $$;
CREATE TRIGGER trg_meeting_identity BEFORE INSERT OR UPDATE ON meetings FOR EACH ROW EXECUTE FUNCTION verify_meeting_identity();
CREATE FUNCTION verify_meeting_participant() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM meetings m JOIN users u ON u.id=NEW.user_id WHERE m.id=NEW.meeting_id AND u.role=NEW.role_snapshot AND u.id<>m.organizer_id AND (m.organizer_role='ROLE_ADMIN' AND u.role IN ('ROLE_DOMAIN_ADMIN','ROLE_COLLEGE_ADMIN') OR m.organizer_role='ROLE_DOMAIN_ADMIN' AND u.role='ROLE_COLLEGE_ADMIN' AND EXISTS(SELECT 1 FROM edu_college_admins a WHERE a.user_id=u.id AND a.active AND (m.college_id IS NULL OR a.college_id=m.college_id)) OR m.organizer_role='ROLE_COLLEGE_ADMIN' AND u.role='ROLE_STUDENT' AND EXISTS(SELECT 1 FROM edu_students s WHERE s.user_id=u.id AND s.college_id=m.college_id AND EXISTS(SELECT 1 FROM edu_student_domains d WHERE d.student_id=s.id AND d.status='APPROVED' AND (m.domain IS NULL OR d.domain=m.domain))))) THEN RAISE EXCEPTION 'Participant is outside meeting scope' USING ERRCODE='23514'; END IF;RETURN NEW;END $$;
CREATE TRIGGER trg_meeting_participant_scope BEFORE INSERT ON meeting_participants FOR EACH ROW EXECUTE FUNCTION verify_meeting_participant();
CREATE FUNCTION protect_meeting_child_identity() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NEW.meeting_id<>OLD.meeting_id OR NEW.user_id<>OLD.user_id THEN RAISE EXCEPTION 'Meeting relationship is immutable' USING ERRCODE='23514'; END IF;RETURN NEW;END $$;
CREATE TRIGGER trg_meeting_participant_identity BEFORE UPDATE ON meeting_participants FOR EACH ROW EXECUTE FUNCTION protect_meeting_child_identity();
CREATE TRIGGER trg_meeting_attendance_identity BEFORE UPDATE ON meeting_attendance FOR EACH ROW EXECUTE FUNCTION protect_meeting_child_identity();
CREATE TRIGGER trg_meeting_notification_identity BEFORE UPDATE ON meeting_notifications FOR EACH ROW EXECUTE FUNCTION protect_meeting_child_identity();
CREATE FUNCTION verify_meeting_attendance() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM meetings m JOIN users u ON u.id=NEW.user_id WHERE m.id=NEW.meeting_id AND (u.id=m.organizer_id OR u.role='ROLE_ADMIN' OR EXISTS(SELECT 1 FROM meeting_participants p WHERE p.meeting_id=m.id AND p.user_id=u.id))) THEN RAISE EXCEPTION 'Attendance requires meeting authority or invitation' USING ERRCODE='23514'; END IF;RETURN NEW;END $$;
CREATE TRIGGER trg_meeting_attendance_scope BEFORE INSERT ON meeting_attendance FOR EACH ROW EXECUTE FUNCTION verify_meeting_attendance();
