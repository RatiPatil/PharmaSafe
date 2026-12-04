package com.pharmasafe.education;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "edu_student_career_profiles")
public class EduStudentCareerProfile {
  @Id
  @Column(name = "student_id")
  public Long studentId;

  @Column(name = "revision", nullable = false)
  public long revision;

  @Column(name = "updated_at", nullable = false)
  public Instant updatedAt;

  @Column(name = "phone", length = 20, nullable = false)
  public String phone = "";

  @Column(name = "city", length = 120, nullable = false)
  public String city = "";

  @Column(name = "qualification", length = 40, nullable = false)
  public String qualification = "";

  @Column(name = "study_year", length = 30, nullable = false)
  public String studyYear = "";

  @Column(name = "graduation_year", length = 4, nullable = false)
  public String graduationYear = "";

  @Column(name = "specialization", length = 120, nullable = false)
  public String specialization = "";

  @Column(name = "grade", length = 50, nullable = false)
  public String grade = "";

  @Column(name = "skills", length = 1000, nullable = false)
  public String skills = "";

  @Column(name = "languages", length = 300, nullable = false)
  public String languages = "";

  @Column(name = "target_domain", length = 40, nullable = false)
  public String targetDomain = "";

  @Column(name = "career_goal", length = 1500, nullable = false)
  public String careerGoal = "";

  @Column(name = "preferred_location", length = 200, nullable = false)
  public String preferredLocation = "";

  @Column(name = "availability", length = 40, nullable = false)
  public String availability = "";

  @Column(name = "internship", length = 2000, nullable = false)
  public String internship = "";

  @Column(name = "certifications", length = 1500, nullable = false)
  public String certifications = "";

  @Column(name = "project", length = 2000, nullable = false)
  public String project = "";

  @Column(name = "portfolio_url", length = 500, nullable = false)
  public String portfolioUrl = "";

  @Column(name = "linkedin_url", length = 500, nullable = false)
  public String linkedinUrl = "";
}
