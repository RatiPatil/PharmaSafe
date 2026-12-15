import {useEffect,useState} from "react";
import {apiRequest} from "../config/api";
import type {College,Page,Student} from "./types";

export function GlobalStudentDirectory({colleges}:{colleges:College[]}){
 const [college,setCollege]=useState(""),[query,setQuery]=useState(""),[search,setSearch]=useState(""),[page,setPage]=useState(0),[data,setData]=useState<Page<Student>|null>(null),[error,setError]=useState(""),[loading,setLoading]=useState(true),[selected,setSelected]=useState<Student|null>(null),[busy,setBusy]=useState(false),[revision,setRevision]=useState(0);
 useEffect(()=>{
  const controller=new AbortController();setLoading(true);setError("");
  const params=new URLSearchParams({page:String(page),search});if(college)params.set("collegeId",college);
  apiRequest<Page<Student>>("/api/education/students?"+params,"GET",undefined,controller.signal).then(result=>{if(!controller.signal.aborted)setData(result)}).catch(e=>{if(!controller.signal.aborted)setError(e.message)}).finally(()=>{if(!controller.signal.aborted)setLoading(false)});
  return ()=>controller.abort();
 },[college,search,page,revision]);
 return <section className="ws-card"><h2>All college students</h2><form className="edu-search" onSubmit={e=>{e.preventDefault();setPage(0);setSearch(query.trim())}}>
  <label>College<select value={college} onChange={e=>{setCollege(e.target.value);setPage(0);setSelected(null)}}><option value="">All colleges</option>{colleges.map(c=><option key={c.id} value={c.id}>{c.name} · {c.code}</option>)}</select></label>
  <label>Search students<input value={query} onChange={e=>setQuery(e.target.value)} maxLength={100}/></label><button>Search</button>
 </form>{error&&<p role="alert">{error}</p>}
 {selected&&<form className="ws-form" key={selected.id} onSubmit={async e=>{e.preventDefault();const form=new FormData(e.currentTarget);setBusy(true);setError("");try{await apiRequest("/api/education/students/"+selected.id,"PUT",{expectedVersion:selected.rowVersion,domain:null,fullName:form.get("name"),email:form.get("email"),active:form.get("active")==="on",reason:form.get("reason")});setSelected(null);setRevision(v=>v+1)}catch(e){setError((e as Error).message)}finally{setBusy(false)}}}>
  <h3>Edit {selected.studentCode}</h3><label>Full name<input name="name" required maxLength={128} defaultValue={selected.fullName}/></label><label>Email<input name="email" type="email" required maxLength={128} defaultValue={selected.email}/></label><label><input type="checkbox" name="active" defaultChecked={selected.active}/> Account active</label><label>Reason for edit<textarea name="reason" required maxLength={2000}/></label><button disabled={busy}>Save changes</button><button type="button" disabled={busy} onClick={()=>setSelected(null)}>Cancel</button>
 </form>}
 {loading?<p role="status">Loading student records…</p>:<><div className="ws-table-wrap"><table><thead><tr>{["Student ID","Full name","College","Username","Email","Status","Domains","Actions"].map(h=><th key={h}>{h}</th>)}</tr></thead><tbody>{data?.content.map(s=><tr key={s.id}><td>{s.studentCode}</td><td>{s.fullName}</td><td>{s.collegeName}</td><td>{s.username}</td><td>{s.email}</td><td>{s.active?"Active":"Suspended"}</td><td>{s.domains?.map(d=>d.domain.replace("ROLE_","").replaceAll("_"," ")+" · "+d.status).join(", ")}</td><td><button onClick={()=>setSelected(s)}>Edit student</button></td></tr>)}</tbody></table></div>{!data?.content.length&&<p>No students match the filter.</p>}</>}
 <div className="ws-actions"><button disabled={page===0||loading} onClick={()=>setPage(p=>p-1)}>Previous</button><span>Page {page+1} · {data?.totalElements??0} students</span><button disabled={loading||page+1>=(data?.totalPages??0)} onClick={()=>setPage(p=>p+1)}>Next</button></div></section>
}
