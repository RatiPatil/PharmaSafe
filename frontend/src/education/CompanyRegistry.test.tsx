import {render,screen,fireEvent,waitFor} from "@testing-library/react";
import {beforeEach,it,expect,vi} from "vitest";
import {CompanyRegistry} from "./CompanyRegistry";
import {apiRequest,downloadPdf} from "../config/api";
vi.mock("../config/api",()=>({apiRequest:vi.fn(),downloadPdf:vi.fn()}));
const rows=[{id:1,name:"Alpha Pharma",status:"VERIFIED",colleges:["College A"],domains:["ROLE_PV_ANALYST"],hr_name:"HR A"},{id:2,name:"Beta Pharma",status:"PENDING",colleges:["College B"],domains:["ROLE_CASE_PROCESSOR"],hr_name:"HR B"}];
beforeEach(()=>{vi.clearAllMocks();vi.mocked(apiRequest).mockResolvedValue(rows)});
it("filters companies and exports the selected register",async()=>{
 render(<CompanyRegistry admin colleges={[]}/>);await screen.findByText("Alpha Pharma · VERIFIED");
 fireEvent.change(screen.getByLabelText("College",{exact:true}),{target:{value:"College A"}});
 expect(screen.queryByText("Beta Pharma · PENDING")).not.toBeInTheDocument();
 fireEvent.click(screen.getByRole("button",{name:"Select filtered"}));
 fireEvent.click(screen.getByRole("button",{name:"Export selected PDF (1)"}));
 await waitFor(()=>expect(downloadPdf).toHaveBeenCalledWith("/api/education/recruitment-companies/pdf","pharmasafe-company-register.pdf",{all:false,ids:[1]}));
});
it("gives academic administrators read-only company information",async()=>{
 render(<CompanyRegistry admin={false} colleges={[]}/>);await screen.findByText("Alpha Pharma · VERIFIED");
 expect(screen.queryByRole("button",{name:"Register company"})).not.toBeInTheDocument();
 expect(screen.queryByRole("button",{name:"Export all PDF"})).not.toBeInTheDocument();
});
