import { CheckCircle2, CircleAlert, ArrowUpRight } from "lucide-react";

import "./StudentProfile.css";
export type BasicProfileValues = {
  fullName?: string | null;
  username?: string | null;
  studentCode?: string | null;
  college?: string | number | null;
};
export function basicProfileFields({
  fullName,
  username,
  studentCode,
  college,
}: BasicProfileValues) {
  return [
    { label: "Full name", complete: !!fullName?.trim() },
    { label: "Username", complete: !!username?.trim() },
    { label: "Student ID", complete: !!studentCode?.trim() },
    {
      label: "Linked college",
      complete: college != null && String(college).trim() !== "",
    },
  ];
}
export function BasicProfileMeter(values: BasicProfileValues) {
  const fields = basicProfileFields(values),
    complete = fields.filter((f) => f.complete).length;
  const percent = Math.round((complete / fields.length) * 100);
  return (
    <div
      className="enterprise-profile-meter"
      title="Name, username, Student ID and linked college only"
    >
      <div>
        <strong>{percent}%</strong>
        <span>
          {complete}/{fields.length} details present
        </span>
      </div>
      <progress
        max={100}
        value={percent}
        aria-label="Basic account details completeness"
      />
      {complete < fields.length && (
        <small className="enterprise-missing-details">
          Missing:{" "}
          {fields
            .filter((f) => !f.complete)
            .map((f) => f.label)
            .join(", ")}
        </small>
      )}
    </div>
  );
}

/** Presentation of existing account fields only; no API, persistence or eligibility rules. */
export function ProfileCompletion({
  fullName,
  username,
  studentCode,
  college,
  onViewProfile,
}: {
  fullName?: string | null;
  username?: string | null;
  studentCode?: string | null;
  college?: string | number | null;
  onViewProfile?: () => void;
}) {
  const fields = basicProfileFields({
    fullName,
    username,
    studentCode,
    college,
  });
  const complete = fields.filter((f) => f.complete).length;
  const percent = Math.round((complete / fields.length) * 100);
  const circumference = 2 * Math.PI * 39;
  return (
    <section
      className="ws-card profile-completion"
      aria-label="Basic profile completeness"
    >
      <div
        className="profile-completion-ring"
        role="img"
        aria-label={`${percent}% of basic account details present`}
      >
        <svg viewBox="0 0 96 96" aria-hidden="true">
          <circle
            className="profile-completion-track"
            cx="48"
            cy="48"
            r="39"
            fill="none"
            strokeWidth="6"
          />
          <circle
            className="profile-completion-fill"
            cx="48"
            cy="48"
            r="39"
            fill="none"
            strokeWidth="6"
            strokeLinecap="round"
            strokeDasharray={circumference}
            strokeDashoffset={circumference * (1 - percent / 100)}
          />
        </svg>
        <strong aria-hidden="true">{percent}%</strong>
      </div>
      <div>
        <h2>Basic profile completeness</h2>
        <p>
          {complete === fields.length
            ? "Your basic account details are complete."
            : `${fields.length - complete} basic account ${fields.length - complete === 1 ? "detail is" : "details are"} missing.`}
        </p>
        <div className="profile-completion-meter" aria-hidden="true">
          <span style={{ width: `${percent}%` }} />
        </div>
        <p>
          Based on your name, username, Student ID and linked college. Contact
          College Administration to correct your details.
        </p>
        {onViewProfile && (
          <button
            className="profile-completion-action"
            type="button"
            onClick={onViewProfile}
          >
            View profile <ArrowUpRight size={14} aria-hidden="true" />
          </button>
        )}
      </div>
      <div className="profile-completion-groups">
        {[
          { name: "Personal information", fields: fields.slice(0, 2) },
          { name: "College connection", fields: fields.slice(2) },
        ].map((group) => (
          <section key={group.name}>
            <h3>{group.name}</h3>
            <ul>
              {group.fields.map((field) => (
                <li
                  key={field.label}
                  className={field.complete ? "" : "is-missing"}
                >
                  {field.complete ? (
                    <CheckCircle2 size={16} aria-hidden="true" />
                  ) : (
                    <CircleAlert size={16} aria-hidden="true" />
                  )}
                  <span>
                    {field.label} · {field.complete ? "Present" : "Missing"}
                  </span>
                </li>
              ))}
            </ul>
          </section>
        ))}
      </div>
    </section>
  );
}
