import {render,screen,fireEvent,waitFor} from "@testing-library/react";
import {beforeEach,it,expect,vi} from "vitest";
import {PlacementLifecycle} from "./PlacementLifecycle";
const m=vi.hoisted(()=>({api:vi.fn(),download:vi.fn()}));
vi.mock("../config/api",()=>({apiRequest:m.api,downloadPdf:m.download}));
const base={drives:[],stages:[],assessments:[],interviews:[],offers:[],outcomes:[],resumes:[],shares:[],savedJobs:[],reports:[],notifications:[]};
const app={id:9,title:"PV internship",status:"APPLIED",company_name:"Synthetic"};
beforeEach(()=>{m.api.mockReset();m.api.mockResolvedValue(base);m.download.mockReset()});
it("submits a student's assessment against only its assigned record",async()=>{
 m.api.mockResolvedValue({...base,assessments:[{id:7,application_id:9,title:"Case evidence",deadline:"2099-01-01",instructions:"Explain evidence"}]});
 render(<PlacementLifecycle page="assessments" role="ROLE_STUDENT" jobs={[]} applications={[app]} colleges={[]}/>);
 await screen.findByText("Case evidence");fireEvent.change(screen.getByLabelText("Assessment response"),{target:{value:"My response"}});
 fireEvent.click(screen.getByRole("button",{name:"Submit response"}));await waitFor(()=>expect(m.api).toHaveBeenCalledWith("/api/placement/workflow/assessments/7/response","POST",{response:"My response"}));
});
it("lets own college officer confirm an invitation",async()=>{
 m.api.mockResolvedValue({...base,drives:[{id:5,title:"Campus drive",status:"INVITED",college_name:"College A"}]});
 render(<PlacementLifecycle page="drives" role="ROLE_PLACEMENT_OFFICER" jobs={[]} applications={[]} colleges={[]}/>);
 fireEvent.click(await screen.findByRole("button",{name:"Confirm college"}));await waitFor(()=>expect(m.api).toHaveBeenCalledWith("/api/placement/workflow/drives/5/decision","POST",{decision:"CONFIRMED"}));
});
it("downloads the authorized offer rather than sending a real employment message",async()=>{
 m.api.mockResolvedValue({...base,offers:[{id:3,application_id:9,role_title:"Intern",decision:"ACCEPTED"}]});
 render(<PlacementLifecycle page="offers" role="ROLE_STUDENT" jobs={[]} applications={[app]} colleges={[]}/>);
 fireEvent.click(await screen.findByRole("button",{name:"Download offer PDF"}));expect(m.download).toHaveBeenCalledWith("/api/placement/workflow/offers/3/pdf","pharmasafe-offer-3.pdf");
});
it("mark read targets the notification id",async()=>{
 m.api.mockResolvedValue({...base,notifications:[{id:4,message:"New interview"}]});
 render(<PlacementLifecycle page="activity" role="ROLE_STUDENT" jobs={[]} applications={[]} colleges={[]}/>);
 fireEvent.click(await screen.findByRole("button",{name:"Mark read"}));await waitFor(()=>expect(m.api).toHaveBeenCalledWith("/api/placement/workflow/notifications/4/read","POST",{}));
});
