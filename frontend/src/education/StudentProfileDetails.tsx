import {
  UserRound,
  GraduationCap,
  ShieldCheck,
  Mail,
  BadgeCheck,
} from "lucide-react";
import { ProfileCompletion, BasicProfileMeter } from "./ProfileCompletion";
import type { Student } from "./types";
import roles from "../config/publicRoleCatalog.json";
import "./StudentProfile.css";
export function StudentProfileSummary({ student }: { student: Student }) {
  return (
    <section
      className="enterprise-student-summary"
      aria-label="Selected student account details"
    >
      <div className="enterprise-profile-person">
        <i aria-hidden="true">
          {(student.fullName || student.username)
            .split(/\s+/)
            .slice(0, 2)
            .map((s) => s[0])
            .join("")
            .toUpperCase()}
        </i>
        <div>
          <strong>{student.fullName}</strong>
          <span>
            {student.studentCode} · {student.collegeName}
          </span>
        </div>
      </div>
      <BasicProfileMeter
        fullName={student.fullName}
        username={student.username}
        studentCode={student.studentCode}
        college={student.collegeName || student.collegeId}
      />
      <p>
        Review and update permitted student details in the existing form below.
      </p>
    </section>
  );
}
/** Read-only presentation of the response already loaded by ProfileSettings. */
export function StudentProfileDetails({
  profile,
}: {
  profile: Record<string, unknown>;
}) {
  const name = String(profile.fullName || profile.username || "Your profile");
  const roleNames: Record<string, string> = {
    ROLE_ADMIN: "Super Admin",
    ROLE_DOMAIN_ADMIN: "Domain Admin",
    ROLE_COLLEGE_ADMIN: "College Administration",
    ROLE_STUDENT: "Student",
  };
  const college = profile.collegeName || profile.college || profile.collegeId;
  const groups = [
    {
      title: "Personal details",
      icon: UserRound,
      fields: [
        ["fullName", "Full name"],
        ["username", "Username"],
        ["email", "Email address"],
      ],
    },
    {
      title: "College details",
      icon: GraduationCap,
      fields: [
        ...(profile.studentCode ? [["studentCode", "Student ID"]] : []),
        [
          profile.collegeName
            ? "collegeName"
            : profile.college
              ? "college"
              : "collegeId",
          "College",
        ],
        ...(profile.role ? [["role", "Workspace role"]] : []),
      ],
    },
  ];
  return (
    <div className="enterprise-profile-page">
      <header className="enterprise-profile-hero">
        <i aria-hidden="true">
          {name
            .split(/\s+/)
            .slice(0, 2)
            .map((s) => s[0])
            .join("")
            .toUpperCase()}
        </i>
        <div>
          <p className="ws-eyebrow">YOUR ACCOUNT, CONNECTED</p>
          <h3>{name}</h3>
          <p>
            <Mail size={14} aria-hidden="true" />
            {String(profile.email || "Email not recorded")}
          </p>
        </div>
        <span className="ws-badge">
          <ShieldCheck size={14} aria-hidden="true" />
          Account details
        </span>
      </header>
      {Boolean(profile.studentCode) && !profile.careerProfile && (
        <ProfileCompletion
          fullName={String(profile.fullName || "")}
          username={String(profile.username || "")}
          studentCode={String(profile.studentCode)}
          college={college == null ? null : String(college)}
        />
      )}
      <div className="enterprise-profile-sections">
        {groups.map((group) => (
          <section className="enterprise-profile-section" key={group.title}>
            <h3>
              <group.icon size={19} aria-hidden="true" />
              {group.title}
            </h3>
            <dl className="edu-profile">
              {group.fields.map(([key, title]) => (
                <div key={key}>
                  <dt>{title}</dt>
                  <dd>
                    {profile[key] ? (
                      key === "role" ? (
                        roleNames[String(profile[key])] || String(profile[key])
                      ) : (
                        String(profile[key])
                      )
                    ) : (
                      <span className="enterprise-missing-details">
                        Not recorded
                      </span>
                    )}
                  </dd>
                </div>
              ))}
            </dl>
          </section>
        ))}
      </div>
      {Array.isArray(profile.domains) && (
        <section className="enterprise-profile-section">
          <h3>
            <BadgeCheck size={19} aria-hidden="true" />
            Domain access
          </h3>
          <div className="enterprise-profile-domains">
            {profile.domains.map((m: Record<string, unknown>) => (
              <div key={String(m.domain)}>
                <strong>
                  {roles.find((r) => r.role === String(m.domain))?.name ||
                    String(m.domain)
                      .replace(/^ROLE_/, "")
                      .replaceAll("_", " ")}
                </strong>
                <span className="ws-badge" data-status={String(m.status)}>
                  {String(m.status).replaceAll("_", " ")}
                </span>
              </div>
            ))}
          </div>
        </section>
      )}
      <p className="enterprise-profile-guidance">
        Contact College Administration to correct your account and college details. Education and career details can be updated in your profile form. Completion describes saved information and does not assess career readiness.
      </p>
    </div>
  );
}
