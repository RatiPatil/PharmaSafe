import { render, screen, fireEvent, waitFor } from "@testing-library/react";
import { it, expect, vi, beforeEach } from "vitest";
import { StudentCareerProfile, CareerCompletion } from "./StudentCareerProfile";
import { apiRequest } from "../config/api";
vi.mock("../config/api", () => ({ apiRequest: vi.fn() }));
beforeEach(() => vi.resetAllMocks());
it("shows real education completion separately from basic account identity", () => {
  render(
    <CareerCompletion
      profile={{
        qualification: "B_PHARM",
        studyYear: "YEAR_3",
        city: "Pune",
        completionPercent: 25,
      }}
    />,
  );
  expect(
    screen.getByRole("progressbar", { name: "Career profile completion" }),
  ).toHaveAttribute("value", "25");
  expect(screen.getByText("Education · 2/4")).toBeInTheDocument();
  expect(screen.getByText("25%")).toBeInTheDocument();
});
it("saves a partial profile with revision and reports success without submitting account identifiers", async () => {
  const onSaved = vi.fn(),
    onDirty = vi.fn();
  vi.mocked(apiRequest).mockResolvedValue({
    studentCode: "COL-0001",
    careerProfile: { revision: 1, city: "Pune" },
  });
  render(
    <StudentCareerProfile
      profile={{ studentCode: "COL-0001", careerProfile: { revision: 0 } }}
      onSaved={onSaved}
      onDirty={onDirty}
    />,
  );
  expect(screen.getByRole("button", { name: "Save profile" })).toBeDisabled();
  fireEvent.change(screen.getByLabelText(/City \/ region/), {
    target: { value: "Pune" },
  });
  fireEvent.change(screen.getByLabelText(/Qualification/), {
    target: { value: "B_PHARM" },
  });
  fireEvent.click(screen.getByRole("button", { name: "Save profile" }));
  await waitFor(() => expect(onSaved).toHaveBeenCalledOnce());
  const payload = vi.mocked(apiRequest).mock.calls[0][2] as Record<
    string,
    unknown
  >;
  expect(payload).toMatchObject({
    expectedVersion: 0,
    city: "Pune",
    qualification: "B_PHARM",
  });
  expect(payload).not.toHaveProperty("studentCode");
  expect(payload).not.toHaveProperty("collegeId");
  expect(onDirty).toHaveBeenLastCalledWith(false);
  expect(screen.getByText(/Profile saved\./)).toBeInTheDocument();
});
it("preserves unsaved fields on a server error and uses the last saved revision", async () => {
  vi.mocked(apiRequest).mockRejectedValue(
    new Error("Profile changed in another session"),
  );
  render(
    <StudentCareerProfile
      profile={{ careerProfile: { revision: 4, city: "Pune" } }}
      onSaved={vi.fn()}
    />,
  );
  fireEvent.change(screen.getByLabelText(/City \/ region/), {
    target: { value: "Mumbai" },
  });
  fireEvent.click(screen.getByRole("button", { name: "Save profile" }));
  await screen.findByRole("alert");
  expect(screen.getByLabelText(/City \/ region/)).toHaveValue("Mumbai");
  expect(vi.mocked(apiRequest).mock.calls[0][2]).toMatchObject({
    expectedVersion: 4,
  });
  expect(screen.getByRole("button", { name: "Save profile" })).toBeEnabled();
});
it("validates phone format locally and constrains education year and secure links", () => {
  render(
    <StudentCareerProfile profile={{ careerProfile: {} }} onSaved={vi.fn()} />,
  );
  const phone = screen.getByLabelText(/Contact phone/) as HTMLInputElement;
  fireEvent.change(phone, { target: { value: "abc" } });
  expect(phone.checkValidity()).toBe(false);
  fireEvent.change(phone, { target: { value: "+91 9876543210" } });
  expect(phone.checkValidity()).toBe(true);
  expect(screen.getByLabelText(/Graduation year/)).toHaveAttribute(
    "min",
    "1950",
  );
  expect(screen.getByLabelText(/Portfolio \/ project URL/)).toHaveAttribute(
    "pattern",
    "https://.*",
  );
});
