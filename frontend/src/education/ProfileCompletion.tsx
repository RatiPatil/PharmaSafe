import { CheckCircle2, CircleAlert, ArrowUpRight } from "lucide-react";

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
  const fields = [
    { label: "Full name", complete: !!fullName?.trim() },
    { label: "Username", complete: !!username?.trim() },
    { label: "Student ID", complete: !!studentCode?.trim() },
    {
      label: "Linked college",
      complete: college != null && String(college).trim() !== "",
    },
  ];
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
      <ul>
        {fields.map((field) => (
          <li key={field.label} className={field.complete ? "" : "is-missing"}>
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
  );
}
