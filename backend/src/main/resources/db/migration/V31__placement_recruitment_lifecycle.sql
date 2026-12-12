-- Additive recruitment lifecycle; V30 application consent and identity are unchanged.
CREATE TABLE placement_drives (
 id BIGSERIAL PRIMARY KEY, job_id BIGINT NOT NULL REFERENCES placement_jobs(id),
 title VARCHAR(160) NOT NULL CHECK(length(trim(title))>0), mode VARCHAR(16) NOT NULL CHECK(mode IN ('CAMPUS','POOLED','VIRTUAL','WALK_IN')),
 starts_at TIMESTAMPTZ NOT NULL, ends_at TIMESTAMPTZ NOT NULL CHECK(ends_at>starts_at),
 venue VARCHAR(500) NOT NULL, instructions VARCHAR(3000) NOT NULL,
 created_by BIGINT NOT NULL REFERENCES users(id), created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_placement_drive_job ON placement_drives(job_id,starts_at);
CREATE TABLE placement_drive_colleges (
 drive_id BIGINT NOT NULL REFERENCES placement_drives(id), college_id BIGINT NOT NULL REFERENCES edu_colleges(id),
 status VARCHAR(16) NOT NULL DEFAULT 'INVITED' CHECK(status IN ('INVITED','CONFIRMED','DECLINED')),
 decided_by BIGINT REFERENCES users(id), decided_at TIMESTAMPTZ, PRIMARY KEY(drive_id,college_id),
 CHECK((status='INVITED')=(decided_by IS NULL AND decided_at IS NULL))
);
CREATE INDEX idx_placement_drive_college ON placement_drive_colleges(college_id,drive_id);
CREATE TABLE placement_stage_events (
 id BIGSERIAL PRIMARY KEY, application_id BIGINT NOT NULL REFERENCES placement_applications(id),
 stage VARCHAR(24) NOT NULL CHECK(stage IN ('SCREENING','ASSESSMENT','INTERVIEW','SHORTLISTED','REJECTED')),
 note VARCHAR(2000) NOT NULL CHECK(length(trim(note))>0), recorded_by BIGINT NOT NULL REFERENCES users(id),
 created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_placement_stage_app ON placement_stage_events(application_id,id DESC);
CREATE TABLE placement_assessments (
 id BIGSERIAL PRIMARY KEY, application_id BIGINT NOT NULL REFERENCES placement_applications(id),
 title VARCHAR(160) NOT NULL, instructions VARCHAR(5000) NOT NULL, deadline TIMESTAMPTZ NOT NULL,
 created_by BIGINT NOT NULL REFERENCES users(id), created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_placement_assessment_app ON placement_assessments(application_id,id);
CREATE TABLE placement_assessment_responses (
 assessment_id BIGINT PRIMARY KEY REFERENCES placement_assessments(id), student_id BIGINT NOT NULL REFERENCES edu_students(id),
 response VARCHAR(10000) NOT NULL CHECK(length(trim(response))>0), submitted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE placement_interviews (
 id BIGSERIAL PRIMARY KEY, application_id BIGINT NOT NULL REFERENCES placement_applications(id),
 round_name VARCHAR(100) NOT NULL, starts_at TIMESTAMPTZ NOT NULL, duration_minutes INT NOT NULL CHECK(duration_minutes BETWEEN 10 AND 240),
 mode VARCHAR(16) NOT NULL CHECK(mode IN ('ONLINE','ONSITE')), venue VARCHAR(500) NOT NULL,
 instructions VARCHAR(2000) NOT NULL, created_by BIGINT NOT NULL REFERENCES users(id), created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_placement_interview_app ON placement_interviews(application_id,starts_at);
CREATE TABLE placement_interview_responses (
 id BIGSERIAL PRIMARY KEY, interview_id BIGINT NOT NULL REFERENCES placement_interviews(id),
 action VARCHAR(16) NOT NULL CHECK(action IN ('CONFIRMED','DECLINED','CANCELLED','COMPLETED')),
 actor_id BIGINT NOT NULL REFERENCES users(id), note VARCHAR(1000) NOT NULL DEFAULT '', created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_placement_interview_response ON placement_interview_responses(interview_id,id DESC);
CREATE TABLE placement_offers (
 id BIGSERIAL PRIMARY KEY, application_id BIGINT NOT NULL UNIQUE REFERENCES placement_applications(id),
 role_title VARCHAR(160) NOT NULL, compensation VARCHAR(160) NOT NULL, location VARCHAR(160) NOT NULL,
 terms VARCHAR(5000) NOT NULL, response_deadline TIMESTAMPTZ NOT NULL, expected_joining DATE NOT NULL,
 issued_by BIGINT NOT NULL REFERENCES users(id), created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE placement_offer_responses (
 offer_id BIGINT PRIMARY KEY REFERENCES placement_offers(id), student_id BIGINT NOT NULL REFERENCES edu_students(id),
 decision VARCHAR(16) NOT NULL CHECK(decision IN ('ACCEPTED','DECLINED')), created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE placement_outcomes (
 id BIGSERIAL PRIMARY KEY, offer_id BIGINT NOT NULL REFERENCES placement_offers(id),
 event_type VARCHAR(24) NOT NULL CHECK(event_type IN ('JOINED','INTERNSHIP_COMPLETED','EMPLOYMENT_ENDED')),
 event_date DATE NOT NULL, note VARCHAR(2000) NOT NULL, reported_by BIGINT NOT NULL REFERENCES users(id),
 created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP, UNIQUE(offer_id,event_type)
);
CREATE TABLE placement_outcome_verifications (
 outcome_id BIGINT PRIMARY KEY REFERENCES placement_outcomes(id), verified_by BIGINT NOT NULL REFERENCES users(id),
 note VARCHAR(2000) NOT NULL CHECK(length(trim(note))>0), created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE placement_resumes (
 id BIGSERIAL PRIMARY KEY, student_id BIGINT NOT NULL REFERENCES edu_students(id),
 headline VARCHAR(160) NOT NULL, summary VARCHAR(2000) NOT NULL, education VARCHAR(3000) NOT NULL,
 skills VARCHAR(3000) NOT NULL, experience VARCHAR(4000) NOT NULL, contact VARCHAR(500) NOT NULL,
 created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_placement_resume_student ON placement_resumes(student_id,id DESC);
CREATE TABLE placement_resume_shares (
 id BIGSERIAL PRIMARY KEY, application_id BIGINT NOT NULL REFERENCES placement_applications(id),
 resume_id BIGINT NOT NULL REFERENCES placement_resumes(id), shared_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 revoked_at TIMESTAMPTZ, CHECK(revoked_at IS NULL OR revoked_at>=shared_at)
);
CREATE UNIQUE INDEX ux_placement_active_resume_share ON placement_resume_shares(application_id) WHERE revoked_at IS NULL;
CREATE TABLE placement_saved_jobs (
 student_id BIGINT NOT NULL REFERENCES edu_students(id), job_id BIGINT NOT NULL REFERENCES placement_jobs(id),
 created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP, PRIMARY KEY(student_id,job_id)
);

-- Guard recruiter-authored records using the application/company relationship, not client IDs.
CREATE FUNCTION placement_recruiter_owns_application(app BIGINT, actor BIGINT) RETURNS BOOLEAN LANGUAGE sql STABLE AS $$
 SELECT EXISTS(SELECT 1 FROM placement_applications a JOIN placement_jobs j ON j.id=a.job_id
 JOIN placement_recruiters r ON r.company_id=j.company_id JOIN placement_companies c ON c.id=r.company_id
 JOIN users u ON u.id=r.user_id WHERE a.id=app AND a.status='APPLIED' AND r.user_id=actor AND r.active
 AND c.status='VERIFIED' AND u.role='ROLE_RECRUITER' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked)
$$;
CREATE FUNCTION placement_student_owns_application(app BIGINT, student BIGINT) RETURNS BOOLEAN LANGUAGE sql STABLE AS $$
 SELECT EXISTS(SELECT 1 FROM placement_applications a JOIN edu_students s ON s.id=a.student_id JOIN users u ON u.id=s.user_id
 JOIN edu_colleges c ON c.id=s.college_id WHERE a.id=app AND a.student_id=student AND a.status='APPLIED' AND c.active
 AND u.role='ROLE_STUDENT' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked)
$$;
CREATE FUNCTION placement_guard_recruiter_record() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE author BIGINT; BEGIN
 author=COALESCE((to_jsonb(NEW)->>'created_by')::bigint,(to_jsonb(NEW)->>'recorded_by')::bigint,(to_jsonb(NEW)->>'issued_by')::bigint);
 IF NOT placement_recruiter_owns_application(NEW.application_id,author) THEN RAISE EXCEPTION 'Recruiter does not own active application' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_stage_author BEFORE INSERT ON placement_stage_events FOR EACH ROW EXECUTE FUNCTION placement_guard_recruiter_record();
CREATE TRIGGER trg_placement_assessment_author BEFORE INSERT ON placement_assessments FOR EACH ROW EXECUTE FUNCTION placement_guard_recruiter_record();
CREATE TRIGGER trg_placement_interview_author BEFORE INSERT ON placement_interviews FOR EACH ROW EXECUTE FUNCTION placement_guard_recruiter_record();
CREATE TRIGGER trg_placement_offer_author BEFORE INSERT ON placement_offers FOR EACH ROW EXECUTE FUNCTION placement_guard_recruiter_record();
CREATE FUNCTION placement_guard_drive() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM placement_jobs j JOIN placement_recruiters r ON r.company_id=j.company_id JOIN placement_companies c ON c.id=r.company_id
 JOIN users u ON u.id=r.user_id WHERE j.id=NEW.job_id AND j.status='OPEN' AND r.user_id=NEW.created_by AND r.active AND c.status='VERIFIED'
 AND u.role='ROLE_RECRUITER' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked) THEN RAISE EXCEPTION 'Drive requires owning recruiter' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_drive_author BEFORE INSERT ON placement_drives FOR EACH ROW EXECUTE FUNCTION placement_guard_drive();
CREATE FUNCTION placement_guard_drive_college() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF TG_OP='INSERT' THEN
 IF NOT EXISTS(SELECT 1 FROM placement_drives d JOIN placement_jobs j ON j.id=d.job_id JOIN edu_colleges c ON c.id=NEW.college_id WHERE d.id=NEW.drive_id AND c.active AND (j.all_colleges OR EXISTS(SELECT 1 FROM placement_job_colleges x WHERE x.job_id=j.id AND x.college_id=c.id))) OR NEW.status<>'INVITED' THEN RAISE EXCEPTION 'Invalid college invitation' USING ERRCODE='23514'; END IF;
 ELSE
 IF NEW.drive_id<>OLD.drive_id OR NEW.college_id<>OLD.college_id OR OLD.status<>'INVITED' OR NEW.status='INVITED' OR NOT EXISTS(SELECT 1 FROM placement_officers p JOIN users u ON u.id=p.user_id WHERE p.user_id=NEW.decided_by AND p.college_id=NEW.college_id AND p.active AND u.role='ROLE_PLACEMENT_OFFICER' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked) THEN RAISE EXCEPTION 'College participation decision is scoped and final' USING ERRCODE='23514'; END IF;
 END IF; RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_drive_college BEFORE INSERT OR UPDATE ON placement_drive_colleges FOR EACH ROW EXECUTE FUNCTION placement_guard_drive_college();
CREATE FUNCTION placement_guard_student_response() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE app BIGINT; due TIMESTAMPTZ; BEGIN
 IF TG_TABLE_NAME='placement_assessment_responses' THEN SELECT application_id,deadline INTO app,due FROM placement_assessments WHERE id=NEW.assessment_id;
 ELSE SELECT application_id,response_deadline INTO app,due FROM placement_offers WHERE id=NEW.offer_id; END IF;
 IF app IS NULL OR due<=CURRENT_TIMESTAMP OR NOT placement_student_owns_application(app,NEW.student_id) THEN RAISE EXCEPTION 'Response is outside student scope or deadline' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_assessment_response BEFORE INSERT ON placement_assessment_responses FOR EACH ROW EXECUTE FUNCTION placement_guard_student_response();
CREATE TRIGGER trg_placement_offer_response BEFORE INSERT ON placement_offer_responses FOR EACH ROW EXECUTE FUNCTION placement_guard_student_response();
CREATE FUNCTION placement_guard_resume_share() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE s BIGINT; BEGIN
 IF TG_OP='INSERT' THEN
 SELECT student_id INTO s FROM placement_resumes WHERE id=NEW.resume_id;
 IF s IS NULL OR NOT placement_student_owns_application(NEW.application_id,s) OR NEW.revoked_at IS NOT NULL THEN RAISE EXCEPTION 'Resume does not belong to applicant' USING ERRCODE='23514'; END IF;
 ELSE
 IF NEW.application_id<>OLD.application_id OR NEW.resume_id<>OLD.resume_id OR NEW.shared_at<>OLD.shared_at OR OLD.revoked_at IS NOT NULL OR NEW.revoked_at IS NULL THEN RAISE EXCEPTION 'Only revocation is allowed' USING ERRCODE='23514'; END IF;
 END IF; RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_resume_share BEFORE INSERT OR UPDATE ON placement_resume_shares FOR EACH ROW EXECUTE FUNCTION placement_guard_resume_share();
CREATE FUNCTION placement_guard_outcome() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM placement_offers o JOIN placement_offer_responses r ON r.offer_id=o.id JOIN placement_applications a ON a.id=o.application_id JOIN edu_students s ON s.id=a.student_id JOIN placement_jobs j ON j.id=a.job_id WHERE o.id=NEW.offer_id AND r.decision='ACCEPTED' AND s.user_id=NEW.reported_by AND placement_student_owns_application(a.id,s.id) AND (NEW.event_type<>'INTERNSHIP_COMPLETED' OR j.employment_type='INTERNSHIP')) OR NEW.event_date>CURRENT_DATE
 OR (NEW.event_type<>'JOINED' AND NOT EXISTS(SELECT 1 FROM placement_outcomes x WHERE x.offer_id=NEW.offer_id AND x.event_type='JOINED' AND x.event_date<=NEW.event_date))
 THEN RAISE EXCEPTION 'Outcome needs accepted offer and valid joining history' USING ERRCODE='23514'; END IF; RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_outcome BEFORE INSERT ON placement_outcomes FOR EACH ROW EXECUTE FUNCTION placement_guard_outcome();
CREATE FUNCTION placement_guard_outcome_verification() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM placement_outcomes x JOIN placement_offers o ON o.id=x.offer_id JOIN placement_applications a ON a.id=o.application_id JOIN placement_officers p ON p.college_id=a.college_id JOIN users u ON u.id=p.user_id WHERE x.id=NEW.outcome_id AND p.user_id=NEW.verified_by AND p.active AND u.role='ROLE_PLACEMENT_OFFICER' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked) THEN RAISE EXCEPTION 'Only owning college officer can verify outcome' USING ERRCODE='23514'; END IF; RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_outcome_verification BEFORE INSERT ON placement_outcome_verifications FOR EACH ROW EXECUTE FUNCTION placement_guard_outcome_verification();
-- Interview records and responses are retained; authorisation is also checked by the transactional service.
DO $$ DECLARE t TEXT; BEGIN
 FOREACH t IN ARRAY ARRAY['placement_drives','placement_stage_events','placement_assessments','placement_assessment_responses','placement_interviews','placement_interview_responses','placement_offers','placement_offer_responses','placement_outcomes','placement_outcome_verifications','placement_resumes'] LOOP
 EXECUTE format('CREATE TRIGGER %I BEFORE UPDATE OR DELETE ON %I FOR EACH ROW EXECUTE FUNCTION preserve_placement_record()', 'trg_immutable_'||t,t);
 END LOOP;
 FOREACH t IN ARRAY ARRAY['placement_drives','placement_drive_colleges','placement_stage_events','placement_assessments','placement_assessment_responses','placement_interviews','placement_interview_responses','placement_offers','placement_offer_responses','placement_outcomes','placement_outcome_verifications','placement_resumes','placement_resume_shares','placement_saved_jobs'] LOOP
 EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY',t);
 END LOOP;
END $$;
CREATE TRIGGER trg_placement_drive_college_delete BEFORE DELETE ON placement_drive_colleges FOR EACH ROW EXECUTE FUNCTION preserve_placement_record();
CREATE TRIGGER trg_placement_resume_share_delete BEFORE DELETE ON placement_resume_shares FOR EACH ROW EXECUTE FUNCTION preserve_placement_record();

CREATE FUNCTION placement_guard_interview_action() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE app BIGINT; sid BIGINT; start_time TIMESTAMPTZ; previous TEXT; BEGIN
 SELECT i.application_id,i.starts_at INTO app,start_time FROM placement_interviews i WHERE i.id=NEW.interview_id;
 SELECT s.id INTO sid FROM edu_students s WHERE s.user_id=NEW.actor_id;
 SELECT action INTO previous FROM placement_interview_responses WHERE interview_id=NEW.interview_id ORDER BY id DESC LIMIT 1;
 IF previous IN ('COMPLETED','CANCELLED','DECLINED') OR
 (NEW.action IN ('CONFIRMED','DECLINED') AND (sid IS NULL OR NOT placement_student_owns_application(app,sid) OR start_time<=CURRENT_TIMESTAMP OR previous IS NOT NULL)) OR
 (NEW.action IN ('CANCELLED','COMPLETED') AND (NOT placement_recruiter_owns_application(app,NEW.actor_id) OR (NEW.action='COMPLETED' AND start_time>CURRENT_TIMESTAMP)))
 THEN RAISE EXCEPTION 'Invalid scoped interview transition' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_interview_action BEFORE INSERT ON placement_interview_responses FOR EACH ROW EXECUTE FUNCTION placement_guard_interview_action();
CREATE FUNCTION placement_guard_withdrawal() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NEW.status='WITHDRAWN' AND EXISTS(SELECT 1 FROM placement_offers o JOIN placement_offer_responses r ON r.offer_id=o.id WHERE o.application_id=NEW.id AND r.decision='ACCEPTED')
 THEN RAISE EXCEPTION 'Accepted offer cannot be withdrawn as application; record employment outcome instead' USING ERRCODE='23514'; END IF; RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_accepted_withdrawal BEFORE UPDATE ON placement_applications FOR EACH ROW EXECUTE FUNCTION placement_guard_withdrawal();
CREATE OR REPLACE FUNCTION placement_guard_recruiter_record() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE author BIGINT; BEGIN
 author=COALESCE((to_jsonb(NEW)->>'created_by')::bigint,(to_jsonb(NEW)->>'recorded_by')::bigint,(to_jsonb(NEW)->>'issued_by')::bigint);
 IF NOT placement_recruiter_owns_application(NEW.application_id,author)
 OR EXISTS(SELECT 1 FROM placement_stage_events WHERE application_id=NEW.application_id AND stage='REJECTED')
 OR (TG_TABLE_NAME='placement_stage_events' AND EXISTS(SELECT 1 FROM placement_offers WHERE application_id=NEW.application_id))
 THEN RAISE EXCEPTION 'Recruiter record requires active, non-rejected application' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE FUNCTION placement_require_drive_colleges() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE n BIGINT; BEGIN
 SELECT count(*) INTO n FROM placement_drive_colleges WHERE drive_id=NEW.id;
 IF n=0 OR (NEW.mode='CAMPUS' AND n<>1) OR (NEW.mode='POOLED' AND n<2) THEN RAISE EXCEPTION 'Drive mode requires participating college invitations' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE CONSTRAINT TRIGGER trg_placement_drive_required_colleges AFTER INSERT ON placement_drives DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION placement_require_drive_colleges();

CREATE TABLE placement_assessment_reviews (
 assessment_id BIGINT PRIMARY KEY REFERENCES placement_assessments(id), reviewer_id BIGINT NOT NULL REFERENCES users(id),
 feedback VARCHAR(3000) NOT NULL CHECK(length(trim(feedback))>0), created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE FUNCTION placement_guard_assessment_review() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM placement_assessments a JOIN placement_assessment_responses r ON r.assessment_id=a.id WHERE a.id=NEW.assessment_id AND placement_recruiter_owns_application(a.application_id,NEW.reviewer_id))
 THEN RAISE EXCEPTION 'Review requires submitted response and owning recruiter' USING ERRCODE='23514'; END IF; RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_assessment_review BEFORE INSERT ON placement_assessment_reviews FOR EACH ROW EXECUTE FUNCTION placement_guard_assessment_review();
CREATE TRIGGER trg_placement_assessment_review_immutable BEFORE UPDATE OR DELETE ON placement_assessment_reviews FOR EACH ROW EXECUTE FUNCTION preserve_placement_record();
ALTER TABLE placement_assessment_reviews ENABLE ROW LEVEL SECURITY;

CREATE TABLE placement_notifications (
 id BIGSERIAL PRIMARY KEY, recipient_id BIGINT NOT NULL REFERENCES users(id), category VARCHAR(32) NOT NULL,
 message VARCHAR(250) NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP, read_at TIMESTAMPTZ
);
CREATE INDEX idx_placement_notifications_recipient ON placement_notifications(recipient_id,id DESC);
ALTER TABLE placement_notifications ENABLE ROW LEVEL SECURITY;
CREATE FUNCTION placement_guard_notification() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NEW.recipient_id<>OLD.recipient_id OR NEW.category<>OLD.category OR NEW.message<>OLD.message OR NEW.created_at<>OLD.created_at OR OLD.read_at IS NOT NULL OR NEW.read_at IS NULL THEN RAISE EXCEPTION 'Only read acknowledgement is allowed' USING ERRCODE='23514'; END IF; RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_notification_read BEFORE UPDATE ON placement_notifications FOR EACH ROW EXECUTE FUNCTION placement_guard_notification();
CREATE TRIGGER trg_placement_notification_delete BEFORE DELETE ON placement_notifications FOR EACH ROW EXECUTE FUNCTION preserve_placement_record();

CREATE TABLE placement_drive_cancellations (
 drive_id BIGINT PRIMARY KEY REFERENCES placement_drives(id), cancelled_by BIGINT NOT NULL REFERENCES users(id),
 reason VARCHAR(2000) NOT NULL CHECK(length(trim(reason))>0), created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE FUNCTION placement_guard_drive_cancel() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM placement_drives d JOIN placement_jobs j ON j.id=d.job_id JOIN placement_recruiters r ON r.company_id=j.company_id JOIN users u ON u.id=r.user_id JOIN placement_companies c ON c.id=r.company_id WHERE d.id=NEW.drive_id AND r.user_id=NEW.cancelled_by AND r.active AND d.starts_at>CURRENT_TIMESTAMP AND c.status='VERIFIED' AND u.role='ROLE_RECRUITER' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked)
 THEN RAISE EXCEPTION 'Drive cancellation requires owning recruiter and future drive' USING ERRCODE='23514'; END IF; RETURN NEW;
END $$;
CREATE TRIGGER trg_placement_drive_cancel BEFORE INSERT ON placement_drive_cancellations FOR EACH ROW EXECUTE FUNCTION placement_guard_drive_cancel();
CREATE TRIGGER trg_placement_drive_cancel_immutable BEFORE UPDATE OR DELETE ON placement_drive_cancellations FOR EACH ROW EXECUTE FUNCTION preserve_placement_record();
ALTER TABLE placement_drive_cancellations ENABLE ROW LEVEL SECURITY;
CREATE OR REPLACE FUNCTION placement_guard_drive_college() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF TG_OP='INSERT' THEN
 IF NOT EXISTS(SELECT 1 FROM placement_drives d JOIN placement_jobs j ON j.id=d.job_id JOIN edu_colleges c ON c.id=NEW.college_id WHERE d.id=NEW.drive_id AND c.active AND (j.all_colleges OR EXISTS(SELECT 1 FROM placement_job_colleges x WHERE x.job_id=j.id AND x.college_id=c.id))) OR NEW.status<>'INVITED' THEN RAISE EXCEPTION 'Invalid college invitation' USING ERRCODE='23514'; END IF;
 ELSE
 IF NEW.drive_id<>OLD.drive_id OR NEW.college_id<>OLD.college_id OR OLD.status<>'INVITED' OR NEW.status='INVITED' OR EXISTS(SELECT 1 FROM placement_drive_cancellations WHERE drive_id=NEW.drive_id) OR NOT EXISTS(SELECT 1 FROM placement_officers p JOIN users u ON u.id=p.user_id WHERE p.user_id=NEW.decided_by AND p.college_id=NEW.college_id AND p.active AND u.role='ROLE_PLACEMENT_OFFICER' AND u.enabled AND u.account_status='APPROVED' AND NOT u.locked) THEN RAISE EXCEPTION 'College participation decision is scoped and final' USING ERRCODE='23514'; END IF;
 END IF; RETURN NEW;
END $$;
