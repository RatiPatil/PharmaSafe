import {render,screen,fireEvent,waitFor} from "@testing-library/react";
import {beforeEach,it,expect,vi} from "vitest";
import {PlacementWorkspace} from "./PlacementWorkspace";
const m=vi.hoisted(()=>({api:vi.fn(),role:"ROLE_STUDENT",logout:vi.fn()}));
vi.mock("../config/api",()=>({apiRequest:m.api}));
vi.mock("../context/AuthContext",()=>({useAuth:()=>({user:{role:m.role,username:"student"},logout:m.logout})}));
const job={id:4,title:"PV internship",company_name:"Training employer",domain:"ROLE_PV_ANALYST",employment_type:"INTERNSHIP",location:"Pune",compensation:"",description:"Training vacancy",requirements:"Pharmacy qualification",vacancies:1,deadline:"2030-01-01",status:"OPEN"};
const base={role:"ROLE_STUDENT",collegeId:1,companyId:null,colleges:[],companies:[],jobs:[job],applications:[],passport:[{domain:"ROLE_PV_ANALYST",completed:3}]};
beforeEach(()=>{window.history.replaceState(null,"","/");m.role="ROLE_STUDENT";m.api.mockReset();m.api.mockResolvedValue(base)});
it("shows database job records and requires explicit application consent",async()=>{
 render(<PlacementWorkspace/>);await screen.findByText("Recent opportunities");fireEvent.click(screen.getByRole("button",{name:"Opportunities",exact:true}));fireEvent.click(screen.getByRole("button",{name:"View details"}));
 const consent=screen.getByRole("checkbox",{name:/I agree to share/});expect(consent).toBeRequired();
 fireEvent.click(consent);fireEvent.click(screen.getByRole("checkbox",{name:/Also share/}));fireEvent.change(screen.getByLabelText("Application statement"),{target:{value:"My application"}});
 fireEvent.click(screen.getByRole("button",{name:"Submit application"}));await waitFor(()=>expect(m.api).toHaveBeenCalledWith("/api/placement/jobs/4/apply","POST",{consent:true,shareTraining:true,statement:"My application"}));
});
it("displays existing reviewed task counts without an automated eligibility score",async()=>{
 render(<PlacementWorkspace/>);await screen.findByText("Recent opportunities");fireEvent.click(screen.getByRole("button",{name:"Skill passport"}));expect(screen.getByText("PV Analysis")).toBeInTheDocument();expect(screen.getByText("3")).toBeInTheDocument();
});
it("does not offer company or grant administration to a college officer",async()=>{
 m.role="ROLE_PLACEMENT_OFFICER";render(<PlacementWorkspace/>);await screen.findByText("Recent opportunities");expect(screen.queryByRole("button",{name:"Companies"})).not.toBeInTheDocument();expect(screen.queryByRole("button",{name:"Placement accounts"})).not.toBeInTheDocument();
});
it("opens a new placement student's onboarding and saves through the placement-only profile API",async()=>{
 m.role="ROLE_PLACEMENT_STUDENT";window.history.replaceState(null,"","/#/placement/overview");
 const profile={fullName:"Student One",studentCode:"COL-1",collegeName:"College One",careerProfile:{revision:0,completionPercent:0}};
 m.api.mockImplementation(async(path,method)=>path==="/api/placement/profile"?method==="PUT"?{...profile,careerProfile:{revision:1,phone:"9876543210",completionPercent:8}}:profile:base);
 render(<PlacementWorkspace/>);await screen.findByText("Step 1 of 5 · Contact & location");
 fireEvent.change(screen.getByLabelText(/Contact phone/),{target:{value:"9876543210"}});
 fireEvent.click(screen.getByRole("button",{name:"Save profile"}));
 await waitFor(()=>expect(m.api).toHaveBeenCalledWith("/api/placement/profile","PUT",expect.objectContaining({expectedVersion:0,phone:"9876543210"})));
 fireEvent.click(screen.getByRole("button",{name:"Next step"}));expect(screen.getByText("Step 2 of 5 · Education")).toBeInTheDocument();
});
it("redirects a student report bookmark to overview without requesting aggregate records",async()=>{
 window.history.replaceState(null,"","/#/placement/reports");
 render(<PlacementWorkspace/>);
 await screen.findByText("Recent opportunities");
 expect(window.location.hash).toBe("#/placement/overview");
 expect(screen.queryByRole("button",{name:"Placement reports"})).toBeNull();
 expect(m.api.mock.calls.some(([path])=>path.includes("/workflow"))).toBe(false);
});
