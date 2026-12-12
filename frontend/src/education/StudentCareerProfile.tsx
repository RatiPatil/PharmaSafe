import { useState } from "react";
import {
  Save,
  GraduationCap,
  BriefcaseBusiness,
  UserRound,
  Sparkles,
  CheckCircle2,
} from "lucide-react";
import { apiRequest } from "../config/api";
import roles from "../config/publicRoleCatalog.json";
import "./StudentProfile.css";

type Field = {
  key: string;
  label: string;
  max: number;
  type?: string;
  options?: [string, string][];
  core?: boolean;
  wide?: boolean;
};
const careerSections: {
  title: string;
  icon: typeof Save;
  fields: Field[];
}[] = [
  {
    title: "Contact & location",
    icon: UserRound,
    fields: [
      {
        key: "phone",
        label: "Contact phone",
        max: 20,
        type: "tel",
        core: true,
      },
      { key: "city", label: "City / region", max: 120, core: true },
    ],
  },
  {
    title: "Education",
    icon: GraduationCap,
    fields: [
      {
        key: "qualification",
        label: "Qualification",
        max: 40,
        core: true,
        options: [
          ["D_PHARM", "D.Pharm"],
          ["B_PHARM", "B.Pharm"],
          ["PHARM_D", "Pharm.D"],
          ["M_PHARM", "M.Pharm"],
          ["PHD", "PhD"],
          ["OTHER", "Other"],
        ],
      },
      {
        key: "studyYear",
        label: "Current year / status",
        max: 30,
        core: true,
        options: [
          ...Array.from(
            { length: 6 },
            (_, i) => [`YEAR_${i + 1}`, `Year ${i + 1}`] as [string, string],
          ),
          ["GRADUATED", "Graduated"],
        ],
      },
      {
        key: "graduationYear",
        label: "Graduation year (actual or expected)",
        max: 4,
        type: "year",
        core: true,
      },
      {
        key: "specialization",
        label: "Specialization / area of study",
        max: 120,
        core: true,
      },
      { key: "grade", label: "Grade / CGPA (include scale)", max: 50 },
    ],
  },
  {
    title: "Skills & languages",
    icon: Sparkles,
    fields: [
      {
        key: "skills",
        label: "Skills",
        max: 1000,
        type: "textarea",
        core: true,
      },
      { key: "languages", label: "Languages", max: 300, core: true },
    ],
  },
  {
    title: "Career interests",
    icon: BriefcaseBusiness,
    fields: [
      {
        key: "targetDomain",
        label: "Preferred career domain",
        max: 40,
        core: true,
        options: roles.map((r) => [r.role, r.name]),
      },
      {
        key: "preferredLocation",
        label: "Preferred work location",
        max: 200,
        core: true,
      },
      {
        key: "availability",
        label: "Current career interest",
        max: 40,
        core: true,
        options: [
          ["EXPLORING", "Exploring careers"],
          ["INTERNSHIP", "Seeking internship"],
          ["FULL_TIME", "Seeking full-time work"],
          ["HIGHER_STUDIES", "Planning higher studies"],
        ],
      },
      {
        key: "careerGoal",
        label: "Career goal",
        max: 1500,
        type: "textarea",
        wide: true,
        core: true,
      },
    ],
  },
  {
    title: "Experience & achievements",
    icon: CheckCircle2,
    fields: [
      {
        key: "internship",
        label: "Internship / training experience",
        max: 2000,
        type: "textarea",
      },
      {
        key: "certifications",
        label: "Certifications / courses",
        max: 1500,
        type: "textarea",
      },
      {
        key: "project",
        label: "Academic project / research",
        max: 2000,
        type: "textarea",
        wide: true,
      },
      {
        key: "portfolioUrl",
        label: "Portfolio / project URL (HTTPS)",
        max: 500,
        type: "url",
      },
      {
        key: "linkedinUrl",
        label: "LinkedIn profile URL (HTTPS)",
        max: 500,
        type: "url",
      },
    ],
  },
];
export type CareerProfile = Record<string, unknown> & {
  revision?: number;
  completionPercent?: number;
  updatedAt?: string;
};
export function CareerCompletion({
  profile,
  onEdit,
}: {
  profile?: CareerProfile;
  onEdit?: () => void;
}) {
  const core = careerSections.flatMap((s) => s.fields).filter((f) => f.core);
  const present = core.filter((f) => String(profile?.[f.key] || "").trim());
  const percent =
    profile?.completionPercent ??
    Math.round((present.length / core.length) * 100);
  return (
    <section
      className="career-completion"
      aria-label="Education and career profile completion"
    >
      <div>
        <span className="ws-eyebrow">YOUR NEXT STEP</span>
        <h2>Education & career profile</h2>
        <p>
          {present.length} of {core.length} core details saved. Optional
          achievements do not affect completion.
        </p>
      </div>
      <strong className="career-percent">{percent}%</strong>
      <progress
        value={percent}
        max={100}
        aria-label="Career profile completion"
      />
      <div className="career-section-status">
        {careerSections.slice(0, 4).map((s) => {
          const fs = s.fields.filter((f) => f.core);
          const n = fs.filter((f) =>
            String(profile?.[f.key] || "").trim(),
          ).length;
          return (
            <span key={s.title}>
              {s.title} · {n}/{fs.length}
            </span>
          );
        })}
      </div>
      {onEdit && (
        <button type="button" onClick={onEdit}>
          Update profile
        </button>
      )}
    </section>
  );
}
export function StudentCareerProfile({
  profile,
  onSaved,
  onDirty,
  endpoint="/api/education/profile/career",
  wizard=false,
}: {
  profile: Record<string, unknown>;
  onSaved: (p: Record<string, unknown>) => void;
  onDirty?: (dirty: boolean) => void;
  endpoint?: string;
  wizard?: boolean;
}) {
  const [step,setStep]=useState(0);
  const saved = (profile.careerProfile || {}) as CareerProfile;
  const [draft, setDraft] = useState<Record<string, string>>(() =>
    Object.fromEntries(
      careerSections
        .flatMap((s) => s.fields)
        .map((f) => [f.key, String(saved[f.key] || "")]),
    ),
  );
  const [busy, setBusy] = useState(false),
    [error, setError] = useState(""),
    [message, setMessage] = useState(""),
    [dirty, setDirty] = useState(false);
  const change = (key: string, value: string) => {
    setDraft((d) => ({ ...d, [key]: value }));
    setDirty(true);
    onDirty?.(true);
    setMessage("");
  };
  async function submit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError("");
    setMessage("");
    setBusy(true);
    try {
      const result = await apiRequest<Record<string, unknown>>(
        endpoint,
        "PUT",
        { expectedVersion: saved.revision || 0, ...draft },
      );
      onSaved(result);
      setDirty(false);
      onDirty?.(false);
      setMessage(
        "Profile saved. Your education and career details are available after your next login.",
      );
    } catch (e) {
      setError(
        e instanceof Error
          ? e.message
          : "Unable to save your profile. Please try again.",
      );
    } finally {
      setBusy(false);
    }
  }
  return (
    <div className="career-editor">
      <CareerCompletion profile={saved} />
      <div className="career-editor-intro">
        <h2>Update education & career details</h2>
        <p>
          Save your progress at any time. Core details contribute to completion;
          achievements and links are optional. Your Student ID, college, name
          and login are managed by College Administration.
        </p>
        <p>
          Do not include identity documents, passwords, patient information or
          other sensitive records.
        </p>
      </div>
      {wizard&&<div className="career-wizard-step"><strong>Step {step+1} of {careerSections.length} · {careerSections[step].title}</strong><progress max={careerSections.length} value={step+1}/></div>}
      <nav className="career-section-links" aria-label="Profile form sections">
        {careerSections.map((s, i) => (
          <a
            key={s.title}
            href={`#career-section-${i}`}
            onClick={(e) => {
              e.preventDefault();
              if(wizard){setStep(i);return;}
              document.getElementById(`career-section-${i}`)?.scrollIntoView({
                block: "start",
                behavior: window.matchMedia("(prefers-reduced-motion: reduce)")
                  .matches
                  ? "auto"
                  : "smooth",
              });
            }}
          >
            {s.title}
          </a>
        ))}
      </nav>
      <form onSubmit={submit} className="career-profile-form">
        <fieldset disabled={busy} className="career-form-body">
          {careerSections.map((section, i) => (!wizard||step===i)&&(
            <section
              className="career-form-section"
              id={`career-section-${i}`}
              key={section.title}
            >
              <h3>
                <section.icon size={19} />
                {section.title}
              </h3>
              <div className="career-fields">
                {section.fields.map((f) => (
                  <label key={f.key} className={f.wide ? "career-wide" : ""}>
                    {f.label}
                    <small>{f.core ? "Core profile detail" : "Optional"}</small>
                    {f.options ? (
                      <select
                        name={f.key}
                        value={draft[f.key]}
                        onChange={(e) => change(f.key, e.target.value)}
                      >
                        <option value="">Select {f.label.toLowerCase()}</option>
                        {f.options.map(([v, l]) => (
                          <option key={v} value={v}>
                            {l}
                          </option>
                        ))}
                      </select>
                    ) : f.type === "textarea" ? (
                      <textarea
                        name={f.key}
                        rows={3}
                        maxLength={f.max}
                        value={draft[f.key]}
                        onChange={(e) => change(f.key, e.target.value)}
                      />
                    ) : (
                      <input
                        name={f.key}
                        type={f.type === "year" ? "number" : f.type || "text"}
                        inputMode={f.type === "year" ? "numeric" : undefined}
                        min={f.type === "year" ? 1950 : undefined}
                        max={
                          f.type === "year"
                            ? new Date().getFullYear() + 10
                            : undefined
                        }
                        step={f.type === "year" ? 1 : undefined}
                        maxLength={f.max}
                        pattern={f.type === "url" ? "https://.*" : undefined}
                        value={draft[f.key]}
                        onChange={(e) => {
                          const v = e.target.value;
                          e.target.setCustomValidity(
                            f.type === "tel" &&
                              v.trim() &&
                              (!/^[+0-9() .-]+$/.test(v) ||
                                v.replace(/\D/g, "").length < 7 ||
                                v.replace(/\D/g, "").length > 15)
                              ? "Enter a phone number containing 7 to 15 digits."
                              : "",
                          );
                          change(f.key, v);
                        }}
                      />
                    )}
                  </label>
                ))}
              </div>
            </section>
          ))}
        </fieldset>
        {wizard&&<div className="placement-actions"><button type="button" className="placement-secondary" disabled={step===0||busy} onClick={()=>setStep(i=>i-1)}>Previous step</button><button type="button" disabled={step===careerSections.length-1||busy} onClick={()=>setStep(i=>i+1)}>Next step</button></div>}
        <div className="career-save-bar">
          <span role="status">
            {busy
              ? "Saving profile…"
              : dirty
                ? "Unsaved changes"
                : message || "Your saved profile is shown above."}
          </span>
          <button type="submit" disabled={busy || !dirty}>
            <Save size={16} />
            {busy ? "Saving…" : "Save profile"}
          </button>
        </div>
        {error && (
          <p className="ws-error" role="alert">
            {error} Your changes are still in the form. If another session
            updated your profile, reload after copying your changes.
          </p>
        )}
      </form>
    </div>
  );
}
