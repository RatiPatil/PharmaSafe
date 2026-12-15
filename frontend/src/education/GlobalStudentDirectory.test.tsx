import {render,screen,fireEvent,waitFor} from "@testing-library/react";
import {it,expect,vi} from "vitest";
import {GlobalStudentDirectory} from "./GlobalStudentDirectory";
import {apiRequest} from "../config/api";
vi.mock("../config/api",()=>({apiRequest:vi.fn()}));
it("filters college students and updates a student using their saved row version",async()=>{
 vi.mocked(apiRequest).mockResolvedValue({content:[{id:8,studentCode:"A-001",collegeName:"College A",fullName:"Student",username:"student",email:"student@example.test",active:true,rowVersion:4}],totalElements:1,totalPages:1,page:0});
 render(<GlobalStudentDirectory colleges={[{id:1,code:"A",name:"College A",active:true,rowVersion:0}]}/>);
 await screen.findByText("A-001");
 fireEvent.change(screen.getByLabelText("College"),{target:{value:"1"}});
 await waitFor(()=>expect(apiRequest).toHaveBeenCalledWith(expect.stringContaining("collegeId=1"),"GET",undefined,expect.any(AbortSignal)));
 fireEvent.click(await screen.findByRole("button",{name:"Edit student"}));
 fireEvent.change(screen.getByLabelText("Full name"),{target:{value:"Updated Student"}});
 fireEvent.change(screen.getByLabelText("Reason for edit"),{target:{value:"Correct spelling"}});
 fireEvent.click(screen.getByRole("button",{name:"Save changes"}));
 await waitFor(()=>expect(apiRequest).toHaveBeenCalledWith("/api/education/students/8","PUT",expect.objectContaining({expectedVersion:4,fullName:"Updated Student",domain:null})));
});
