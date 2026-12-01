-- Existing work keeps its original evidence requirements. Structured work is explicit on new assignments.
ALTER TABLE edu_tasks ADD COLUMN workbench_version INT NOT NULL DEFAULT 1 CHECK(workbench_version IN (1,2));
ALTER TABLE edu_task_submissions ADD COLUMN structured_json JSONB NOT NULL DEFAULT '{}'::jsonb CHECK(jsonb_typeof(structured_json)='object');
CREATE FUNCTION protect_edu_workbench_definition() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NEW.workbench_version<>OLD.workbench_version OR OLD.workbench_version=2 AND NEW.stage<>OLD.stage THEN RAISE EXCEPTION 'Assigned workbook definition is immutable' USING ERRCODE='23514'; END IF;RETURN NEW;END $$;
CREATE TRIGGER trg_edu_workbench_definition BEFORE UPDATE ON edu_tasks FOR EACH ROW EXECUTE FUNCTION protect_edu_workbench_definition();
CREATE FUNCTION verify_edu_workbook_snapshot() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE t edu_tasks%ROWTYPE; BEGIN
 SELECT * INTO t FROM edu_tasks WHERE id=NEW.task_id;
 IF t.workbench_version=1 AND NEW.structured_json<>'{}'::jsonb THEN RAISE EXCEPTION 'Legacy task cannot acquire a new workbook retroactively' USING ERRCODE='23514'; END IF;
 IF t.workbench_version=2 AND (NEW.structured_json->>'version' IS DISTINCT FROM '2' OR NEW.structured_json->>'domain' IS DISTINCT FROM t.domain OR NEW.structured_json->>'stage' IS DISTINCT FROM t.stage OR jsonb_typeof(NEW.structured_json->'inputs') IS DISTINCT FROM 'object' OR jsonb_typeof(NEW.structured_json->'outputs') IS DISTINCT FROM 'object') THEN RAISE EXCEPTION 'Structured evidence must match its assigned workbook definition' USING ERRCODE='23514';END IF;
 IF t.workbench_version=2 AND NEW.status='SUBMITTED' AND (NEW.structured_json#>>'{outputs,readiness}' IS DISTINCT FROM 'Ready for review' OR NEW.structured_json#>'{outputs,missingFields}' IS DISTINCT FROM '[]'::jsonb) THEN RAISE EXCEPTION 'Completed structured work must pass its required evidence checks' USING ERRCODE='23514';END IF;
 RETURN NEW;END $$;
CREATE TRIGGER trg_edu_workbook_snapshot BEFORE INSERT ON edu_task_submissions FOR EACH ROW EXECUTE FUNCTION verify_edu_workbook_snapshot();
