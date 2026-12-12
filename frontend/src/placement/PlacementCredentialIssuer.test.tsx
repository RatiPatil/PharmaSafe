import {render,screen,fireEvent,waitFor} from "@testing-library/react";
import {it,expect,vi,beforeEach} from "vitest";
import {PlacementCredentialIssuer} from "./PlacementCredentialIssuer";
const {api,download}=vi.hoisted(()=>({api:vi.fn(),download:vi.fn()}));
vi.mock("../config/api",()=>({apiRequest:api,downloadPdf:download}));
beforeEach(()=>{api.mockReset();download.mockReset();api.mockResolvedValue([{id:1,student_code:"COL-1",full_name:"Student One",eligible:true},{id:2,student_code:"COL-2",full_name:"Student Two",eligible:true},{id:3,student_code:"COL-3",full_name:"Student Three",eligible:true,login_id:"CAREER-COL-3",active:true}]);download.mockResolvedValue(undefined);vi.spyOn(window,"confirm").mockReturnValue(true)});
it("issues selected registered students in one PDF and skips existing credentials by default",async()=>{
 render(<PlacementCredentialIssuer/>);await screen.findByText("Student One");
 expect(screen.getByLabelText("Select COL-3")).toBeDisabled();
 fireEvent.click(screen.getByLabelText("Select eligible students on this page"));
 fireEvent.click(screen.getByRole("button",{name:"Issue selected & download PDF"}));
 await waitFor(()=>expect(download).toHaveBeenCalledWith("/api/placement/college/credentials/pdf","pharmasafe-placement-credentials.pdf",{studentIds:[1,2],resetExisting:false}));
 expect(await screen.findByText(/Credential PDF downloaded/)).toBeInTheDocument();
});
it("requires explicit confirmation to reset a single issued credential",async()=>{
 render(<PlacementCredentialIssuer/>);await screen.findByText("Student Three");
 vi.mocked(window.confirm).mockReturnValueOnce(false);
 fireEvent.click(screen.getByRole("button",{name:"Reset & PDF"}));expect(download).not.toHaveBeenCalled();
 fireEvent.click(screen.getByRole("button",{name:"Reset & PDF"}));
 await waitFor(()=>expect(download).toHaveBeenCalledWith("/api/placement/college/credentials/pdf","pharmasafe-placement-credentials.pdf",{studentIds:[3],resetExisting:true}));
});
it("issues all unissued eligible students across the entire college without resetting",async()=>{
 render(<PlacementCredentialIssuer/>);await screen.findByText("Student One");
 fireEvent.click(screen.getByRole("button",{name:"Issue all unissued students"}));
 await waitFor(()=>expect(download).toHaveBeenCalledWith("/api/placement/college/credentials/pdf","pharmasafe-placement-credentials.pdf",{studentIds:[],resetExisting:false,allEligible:true}));
});
