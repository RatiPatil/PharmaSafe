CREATE TABLE placement_company_details (
 company_id BIGINT PRIMARY KEY REFERENCES placement_companies(id),
 address VARCHAR(1000) NOT NULL,
 hr_name VARCHAR(180) NOT NULL,
 hr_email VARCHAR(254) NOT NULL,
 hr_phone VARCHAR(40) NOT NULL,
 recruitment_details VARCHAR(4000) NOT NULL,
 eligibility VARCHAR(3000) NOT NULL,
 hiring_information VARCHAR(3000) NOT NULL
);
CREATE TABLE placement_company_colleges(
 company_id BIGINT NOT NULL REFERENCES placement_companies(id),
 college_id BIGINT NOT NULL REFERENCES edu_colleges(id),
 PRIMARY KEY(company_id,college_id)
);
CREATE TABLE placement_company_domains(
 company_id BIGINT NOT NULL REFERENCES placement_companies(id),
 domain VARCHAR(32) NOT NULL REFERENCES workspace_roles(code),
 PRIMARY KEY(company_id,domain)
);
