import {useCallback,useEffect,useRef,useState} from "react";
import {FileDown,KeyRound,Search,ChevronLeft,ChevronRight,ShieldCheck} from "lucide-react";
import {apiRequest,downloadPdf} from "../config/api";
import "./placement.css";
type Student={id:number;student_code:string;full_name:string;eligible:boolean;login_id?:string;active?:boolean;failed_attempts?:number};
const endpoint="/api/placement/college/credentials", limit=50;
export function PlacementCredentialIssuer(){
 const [rows,setRows]=useState<Student[]>([]),[query,setQuery]=useState(""),[search,setSearch]=useState(""),[page,setPage]=useState(0),[selected,setSelected]=useState<Set<number>>(new Set()),[reset,setReset]=useState(false),[loading,setLoading]=useState(true),[busy,setBusy]=useState(false),[error,setError]=useState(""),[notice,setNotice]=useState("");
 const pending=useRef(false);
 const load=useCallback(async(signal?:AbortSignal)=>{setLoading(true);try{const data=await apiRequest<Student[]>(endpoint+"?search="+encodeURIComponent(search)+"&page="+page,"GET",undefined,signal);if(!signal?.aborted)setRows(data)}catch(e){if(!signal?.aborted)setError((e as Error).message)}finally{if(!signal?.aborted)setLoading(false)}},[search,page]);
 useEffect(()=>{const c=new AbortController();void load(c.signal);return()=>c.abort()},[load]);
 const selectable=rows.filter(s=>s.eligible&&(reset||!s.login_id));
 const toggle=(id:number,checked:boolean)=>setSelected(v=>{const n=new Set(v);if(checked&&n.size<limit)n.add(id);else if(!checked)n.delete(id);return n});
 const issue=async(ids:number[],allowReset:boolean)=>{
  if(pending.current||!ids.length)return;
  if(!window.confirm((allowReset?"Issue or reset":"Issue")+" placement credentials for "+ids.length+" student(s)? "+(allowReset?"Existing placement passwords and sessions will be replaced. ":"")+"The PDF contains private passwords. Download and distribute only each student's own page."))return;
  pending.current=true;setBusy(true);setError("");setNotice("");
  try{await downloadPdf(endpoint+"/pdf","pharmasafe-placement-credentials.pdf",{studentIds:ids,resetExisting:allowReset});setSelected(new Set());setNotice("Credential PDF downloaded. Each student has a separate confidential page. Share individually, never distribute the entire batch to students.")}
  catch(e){setError((e as Error).message)}finally{await load();pending.current=false;setBusy(false)}
 };
 return <section className="placement-panel credential-issuer">
  <div className="placement-section-head"><div><h2><KeyRound size={20}/> Student placement credentials</h2><p>Issue secure placement IDs and initial passwords for your registered college students.</p></div><ShieldCheck size={28}/></div>
  <div className="credential-instructions"><strong>Confidential PDF distribution</strong><p>Choose one student or up to 50 students. Each receives an individually named A4 credential page with sign-in instructions. Existing academic credentials are not changed. Passwords cannot be retrieved later; use an explicit reset to replace them.</p></div>
  <form className="placement-search" onSubmit={e=>{e.preventDefault();setPage(0);setSearch(query);setSelected(new Set())}}><Search size={18}/><input aria-label="Search registered students" placeholder="Student name or ID" maxLength={100} value={query} onChange={e=>setQuery(e.target.value)} disabled={busy}/><button disabled={busy}>Search</button></form>
  <div className="credential-toolbar"><label className="placement-check"><input type="checkbox" checked={reset} disabled={busy} onChange={e=>{setReset(e.target.checked);setSelected(new Set())}}/> Include existing credentials (reset)</label><span>{selected.size} selected · maximum {limit}</span><button disabled={busy||loading||selected.size===0} onClick={()=>void issue([...selected],reset)}><FileDown size={17}/> {busy?"Generating PDF…":"Issue selected & download PDF"}</button><button className="placement-secondary" disabled={busy||!selected.size} onClick={()=>setSelected(new Set())}>Clear selection</button></div>
  {error&&<p className="placement-error" role="alert">{error}</p>}{notice&&<p className="placement-notice" role="status">{notice}</p>}
  {loading?<p role="status">Loading students…</p>:<div className="placement-table-scroll"><table><thead><tr><th><input aria-label="Select eligible students on this page" type="checkbox" disabled={busy||!selectable.length} checked={selectable.length>0&&selectable.every(s=>selected.has(s.id))} onChange={e=>{const checked=e.target.checked;setSelected(v=>{const n=new Set(v);for(const s of selectable){if(checked&&n.size<limit)n.add(s.id);else if(!checked)n.delete(s.id)}return n})}}/></th><th>Student name</th><th>Academic ID</th><th>Placement status</th><th>Placement ID</th><th>Individual PDF</th></tr></thead><tbody>{rows.map(s=><tr key={s.id}><td><input type="checkbox" aria-label={"Select "+s.student_code} disabled={busy||!s.eligible||(!reset&&!!s.login_id)||(!selected.has(s.id)&&selected.size>=limit)} checked={selected.has(s.id)} onChange={e=>toggle(s.id,e.target.checked)}/></td><td><strong>{s.full_name||s.student_code}</strong></td><td>{s.student_code}</td><td><span className="placement-chip">{!s.eligible?"ACCOUNT UNAVAILABLE":s.active?((s.failed_attempts??0)>=3?"LOCKED":"ACTIVE"):s.login_id?"REVOKED":"NOT ISSUED"}</span></td><td>{s.login_id||"—"}</td><td><button className="placement-secondary" disabled={busy||!s.eligible} onClick={()=>void issue([s.id],!!s.login_id)}><FileDown size={15}/> {s.login_id?"Reset & PDF":"Issue PDF"}</button></td></tr>)}</tbody></table>{!rows.length&&<p>No registered students match your search.</p>}</div>}
  <div className="placement-actions"><button className="placement-secondary" disabled={busy||loading||page===0} onClick={()=>setPage(p=>p-1)}><ChevronLeft size={16}/> Previous</button><span>Page {page+1}</span><button className="placement-secondary" disabled={busy||loading||rows.length<limit} onClick={()=>setPage(p=>p+1)}>Next <ChevronRight size={16}/></button></div>
 </section>
}
