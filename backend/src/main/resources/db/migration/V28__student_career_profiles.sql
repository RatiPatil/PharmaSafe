-- Optional self-service career profile. One profile per existing student; no identity/access changes.
CREATE TABLE edu_student_career_profiles (
 student_id BIGINT PRIMARY KEY REFERENCES edu_students(id) ON DELETE CASCADE,
 revision BIGINT NOT NULL CHECK (revision >= 1),
 updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
 phone VARCHAR(20) NOT NULL DEFAULT '',
 city VARCHAR(120) NOT NULL DEFAULT '',
 qualification VARCHAR(40) NOT NULL DEFAULT '' CHECK (qualification IN ('','D_PHARM','B_PHARM','PHARM_D','M_PHARM','PHD','OTHER')),
 study_year VARCHAR(30) NOT NULL DEFAULT '' CHECK (study_year IN ('','YEAR_1','YEAR_2','YEAR_3','YEAR_4','YEAR_5','YEAR_6','GRADUATED')),
 graduation_year VARCHAR(4) NOT NULL DEFAULT '',
 specialization VARCHAR(120) NOT NULL DEFAULT '',
 grade VARCHAR(50) NOT NULL DEFAULT '',
 skills VARCHAR(1000) NOT NULL DEFAULT '',
 languages VARCHAR(300) NOT NULL DEFAULT '',
 target_domain VARCHAR(40) NOT NULL DEFAULT '',
 career_goal VARCHAR(1500) NOT NULL DEFAULT '',
 preferred_location VARCHAR(200) NOT NULL DEFAULT '',
 availability VARCHAR(40) NOT NULL DEFAULT '' CHECK (availability IN ('','EXPLORING','INTERNSHIP','FULL_TIME','HIGHER_STUDIES')),
 internship VARCHAR(2000) NOT NULL DEFAULT '',
 certifications VARCHAR(1500) NOT NULL DEFAULT '',
 project VARCHAR(2000) NOT NULL DEFAULT '',
 portfolio_url VARCHAR(500) NOT NULL DEFAULT '',
 linkedin_url VARCHAR(500) NOT NULL DEFAULT ''
);
