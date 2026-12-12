-- Preserve all existing assignments and evidence; new practical packets use version 3.
ALTER TABLE edu_tasks DROP CONSTRAINT edu_tasks_workbench_version_check;
ALTER TABLE edu_tasks ADD CONSTRAINT edu_tasks_workbench_version_check CHECK(workbench_version IN (1,2,3));
CREATE OR REPLACE FUNCTION protect_edu_workbench_definition() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF NEW.workbench_version<>OLD.workbench_version OR OLD.workbench_version>=2 AND NEW.stage<>OLD.stage THEN RAISE EXCEPTION 'Assigned workbook definition is immutable' USING ERRCODE='23514'; END IF;RETURN NEW;END $$;
CREATE OR REPLACE FUNCTION verify_edu_workbook_snapshot() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE t edu_tasks%ROWTYPE; BEGIN
 SELECT * INTO t FROM edu_tasks WHERE id=NEW.task_id;
 IF t.workbench_version=1 AND NEW.structured_json<>'{}'::jsonb THEN RAISE EXCEPTION 'Legacy task cannot acquire a new workbook retroactively' USING ERRCODE='23514'; END IF;
 IF t.workbench_version>=2 AND (NEW.structured_json->>'version' IS DISTINCT FROM t.workbench_version::text OR NEW.structured_json->>'domain' IS DISTINCT FROM t.domain OR NEW.structured_json->>'stage' IS DISTINCT FROM t.stage OR jsonb_typeof(NEW.structured_json->'inputs') IS DISTINCT FROM 'object' OR jsonb_typeof(NEW.structured_json->'outputs') IS DISTINCT FROM 'object') THEN RAISE EXCEPTION 'Structured evidence must match its assigned workbook definition' USING ERRCODE='23514';END IF;
 IF t.workbench_version=3 AND jsonb_typeof(NEW.structured_json->'sourcePacket') IS DISTINCT FROM 'object' THEN RAISE EXCEPTION 'Practical evidence requires its source packet' USING ERRCODE='23514';END IF;
 IF t.workbench_version>=2 AND NEW.status='SUBMITTED' AND (NEW.structured_json#>>'{outputs,readiness}' IS DISTINCT FROM 'Ready for review' OR NEW.structured_json#>'{outputs,missingFields}' IS DISTINCT FROM '[]'::jsonb) THEN RAISE EXCEPTION 'Completed structured work must pass its required evidence checks' USING ERRCODE='23514';END IF;
 RETURN NEW;END $$;
