import {GraduationCap,UserRound} from "lucide-react";
import {StudentCareerProfile,type CareerProfile} from "../education/StudentCareerProfile";
export function PlacementStudentProfile({profile,onSaved}:{profile:Record<string,unknown>;onSaved:(p:Record<string,unknown>)=>void}){
 const cp=(profile.careerProfile||{}) as CareerProfile;
 return <div className="placement-profile"><section className="placement-hero profile-hero"><div className="placement-avatar"><UserRound size={32}/></div><div><span>YOUR PROFESSIONAL IDENTITY</span><h2>{String(profile.fullName||profile.full_name||"Your profile")}</h2><p><GraduationCap size={18}/> {String(profile.studentCode||"Student")} · {String(profile.collegeName||profile.college||"Your college")}</p><p>{cp.completionPercent===100?"Your career profile is complete. Keep your details current.":"Complete your onboarding at your pace. Your saved academic career details are shared with this profile, not duplicated."}</p></div></section><StudentCareerProfile profile={profile} onSaved={onSaved} endpoint="/api/placement/profile" wizard/></div>
}
