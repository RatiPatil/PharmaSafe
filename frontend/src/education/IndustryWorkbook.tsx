import { useRef, useState } from "react";
import { Calculator, ClipboardCheck } from "lucide-react";
import { apiRequest } from "../config/api";
type SourcePacket = { title: string; context: string; actionLabel: string; rows: { id: string; source: string; choices: string[] }[] };
export type WorkSpec = {
  packet?: SourcePacket;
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
  sourcePacket?: SourcePacket;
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
  if (work.version !== 2 && work.version !== 3) return null;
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
      {work.sourcePacket && <details className="edu-practice-source"><summary>Preserved training source · {work.sourcePacket.title}</summary><p>{work.sourcePacket.context}</p>{work.sourcePacket.rows.map(r=><p key={r.id}><strong>{r.id}</strong> · {r.source}</p>)}</details>}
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
  const revision = useRef(0);
  const currentValues = useRef(values);
  currentValues.current = values;
  const change = (key: string, value: string) => {
    revision.current++;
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
      {spec.packet && <section className="edu-practical-desk" aria-label="Training source desk">
        <header><div><span className="edu-practice-tag">Fictional training evidence · V3</span><h3>{spec.packet.title}</h3><p>{spec.packet.context}</p></div><div className="edu-practice-progress"><strong>{spec.packet.rows.filter(r=>values["row_"+r.id]).length}/{spec.packet.rows.length}</strong><span>decisions recorded</span><progress value={spec.packet.rows.filter(r=>values["row_"+r.id]).length} max={spec.packet.rows.length}/></div></header>
        <div className="edu-practical-rows">
          {spec.packet.rows.map(r=><div className="edu-practical-row" key={r.id}>
            <div><span className="edu-practice-id">{r.id}</span><p>{r.source}</p></div>
            <label>{spec.packet!.actionLabel}<select aria-label={r.id+" — "+spec.packet!.actionLabel} required={finalWork} value={values["row_"+r.id]||""} onChange={e=>change("row_"+r.id,e.target.value)}><option value="">Choose decision</option>{r.choices.map(c=><option key={c}>{c}</option>)}</select></label>
          </div>)}
        </div>
      </section>}
      <div className="ws-form">
        {spec.fields.filter(f=>!spec.packet || !f.key.startsWith("row_")).map((f) => (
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
          const atRevision = revision.current;
          setBusy(true);
          setError("");
          setResult(null);
          try {
            const response = await apiRequest<StructuredWork>(
                `/api/education/tasks/${id}/workbench/preview`,
                "POST",
                { workbook: values },
              );
            if (revision.current === atRevision && currentValues.current === values) setResult(response);
          } catch (e) {
            if (revision.current === atRevision && currentValues.current === values) setError((e as Error).message);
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
