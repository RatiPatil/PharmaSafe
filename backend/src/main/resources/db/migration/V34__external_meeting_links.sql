ALTER TABLE meetings ADD COLUMN external_url VARCHAR(1000);
ALTER TABLE meetings DROP CONSTRAINT IF EXISTS meetings_provider_check;
ALTER TABLE meetings ADD CONSTRAINT meetings_provider_check CHECK(provider IN ('JAAS','EXTERNAL'));
ALTER TABLE meetings ADD CONSTRAINT meetings_external_url_check CHECK(provider <> 'EXTERNAL' OR external_url IS NOT NULL);
CREATE TABLE meeting_target_colleges (
 meeting_id BIGINT NOT NULL REFERENCES meetings(id),
 college_id BIGINT NOT NULL REFERENCES edu_colleges(id),
 PRIMARY KEY(meeting_id,college_id)
);
