import { render, screen } from "@testing-library/react";
import { it, expect } from "vitest";
import { StudentProfileDetails } from "./StudentProfileDetails";
import { BasicProfileMeter } from "./ProfileCompletion";
it("presents the existing account and authorized enrollment data as readonly sections", () => {
  render(
    <StudentProfileDetails
      profile={{
        fullName: "Student One",
        username: "student.one",
        email: "one@example.test",
        studentCode: "COL-1",
        collegeName: "College Alpha",
        domains: [{ domain: "ROLE_CASE_PROCESSOR", status: "PENDING" }],
      }}
    />,
  );
  expect(
    screen.getByRole("heading", { name: "Personal details", level: 3 }),
  ).toBeInTheDocument();
  expect(
    screen.getByRole("heading", { name: "Domain access" }),
  ).toBeInTheDocument();
  expect(screen.getByText("PENDING")).toBeInTheDocument();
  expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
});
it("shows missing basic fields in directory presentation using the same four-field definition", () => {
  render(
    <BasicProfileMeter
      fullName="Student One"
      username="student.one"
      studentCode="COL-1"
    />,
  );
  expect(screen.getByText("75%")).toBeInTheDocument();
  expect(
    screen.getByRole("progressbar", {
      name: "Basic account details completeness",
    }),
  ).toHaveAttribute("value", "75");
  expect(screen.getByText("Missing: Linked college")).toBeInTheDocument();
});
