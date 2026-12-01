import { useState } from "react";
import { Calculator, ClipboardCheck } from "lucide-react";
import { apiRequest } from "../config/api";
export type WorkSpec = {
  version: number;
  domain: string;
  stage: string;
  purpose: string;
  steps: string[];
  limitation: string;
  fields: {
    key: string;
    label: string;
    type: string;
    required: boolean;
    choices: string[];
    max: number;
  }[];
};
export type StructuredWork = {
  version?: number;
  domain?: string;
  stage?: string;
  inputs?: Record<string, string>;
  outputs?: Record<string, unknown>;
};
const label = (s: string) =>
  s
    .replace(/([a-z0-9])([A-Z])/g, "$1 $2")
    .replace(/^./, (c) => c.toUpperCase());
export function WorkResults({ work }: { work: StructuredWork }) {
  if (work.version !== 2) return null;
  return (
    <section
      className="edu-work-results"
      aria-label="Structured calculation results"
    >
      <h3>
        <ClipboardCheck size={18} />
        Calculated work outputs · version {work.version}
      </h3>
      <p>{work.stage}</p>
      <dl>
        {Object.entries(work.outputs || {}).map(([key, value]) => (
          <div key={key}>
            <dt>{label(key)}</dt>
            <dd>
              {Array.isArray(value)
                ? value.length
                  ? value.join("; ")
                  : "None"
                : String(value ?? "Not recorded")}
            </dd>
          </div>
        ))}
      </dl>
    </section>
  );
}
export function IndustryWorkbook({
  id,
  spec,
  values,
  onChange,
  finalWork,
}: {
  id: number;
  spec: WorkSpec;
  values: Record<string, string>;
  onChange: (v: Record<string, string>) => void;
  finalWork: boolean;
}) {
  const [result, setResult] = useState<StructuredWork | null>(null),
    [error, setError] = useState(""),
    [busy, setBusy] = useState(false);
  const change = (key: string, value: string) => {
    onChange({ ...values, [key]: value });
    setResult(null);
    setError("");
  };
  return (
    <fieldset className="edu-wide edu-industry-workbench">
      <legend>
        <Calculator size={18} />
        Structured {spec.stage} workbench
      </legend>
      <p>{spec.purpose}</p>
      <ol>
        {spec.steps.map((step) => (
          <li key={step}>{step}</li>
        ))}
      </ol>
      {spec.domain === "ROLE_PV_ANALYST" && (
        <div className="edu-work-matrix" aria-label="Two by two analysis table">
          <strong>
            Use one mutually exclusive, deduplicated analysis unit per
            observation.
          </strong>
          <table>
            <thead>
              <tr>
                <th>Exposure</th>
                <th>Target event</th>
                <th>Other events</th>
              </tr>
            </thead>
            <tbody>
              <tr>
                <th>Target medicine</th>
                <td>A</td>
                <td>B</td>
              </tr>
              <tr>
                <th>Other medicines</th>
                <td>C</td>
                <td>D</td>
              </tr>
            </tbody>
          </table>
          <p>
            Comparison counts must use the same observation period and selection
            rules. Preserve the dataset definition in your methodology.
          </p>
        </div>
      )}
      <div className="ws-form">
        {spec.fields.map((f) => (
          <label key={f.key} className={f.type === "text" ? "edu-wide" : ""}>
            {f.label}
            {f.required ? " *" : ""}
            {f.type === "select" ? (
              <select
                aria-label={f.label}
                required={finalWork && f.required}
                value={values[f.key] || ""}
                onChange={(e) => change(f.key, e.target.value)}
              >
                <option value="">Select a value</option>
                {f.choices.map((c) => (
                  <option key={c}>{c}</option>
                ))}
              </select>
            ) : f.type === "text" ? (
              <textarea
                aria-label={f.label}
                maxLength={f.max}
                required={finalWork && f.required}
                value={values[f.key] || ""}
                onChange={(e) => change(f.key, e.target.value)}
              />
            ) : (
              <input
                aria-label={f.label}
                type={f.type === "date" ? "date" : "number"}
                min={f.type === "number" ? 0 : undefined}
                max={f.type === "number" ? f.max : undefined}
                step={f.type === "number" ? 1 : undefined}
                required={finalWork && f.required}
                value={values[f.key] ?? ""}
                onChange={(e) => change(f.key, e.target.value)}
              />
            )}
          </label>
        ))}
      </div>
      <p className="edu-work-note">{spec.limitation}</p>
      <button
        type="button"
        disabled={busy}
        onClick={async () => {
          setBusy(true);
          setError("");
          setResult(null);
          try {
            setResult(
              await apiRequest<StructuredWork>(
                `/api/education/tasks/${id}/workbench/preview`,
                "POST",
                { workbook: values },
              ),
            );
          } catch (e) {
            setError((e as Error).message);
          } finally {
            setBusy(false);
          }
        }}
      >
        <Calculator size={16} />
        {busy ? "Calculating…" : "Calculate / validate draft"}
      </button>
      {error && (
        <p role="alert" className="ws-error">
          {error}
        </p>
      )}
      {result && <WorkResults work={result} />}
      <p>
        Results are recalculated by the server when you save. Preview does not
        change your task or submit work for review.
      </p>
    </fieldset>
  );
}
