import { render, screen, fireEvent } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import { ProfileCompletion } from "./ProfileCompletion";

it("shows missing existing account fields without claiming professional profile completion", () => {
  render(
    <ProfileCompletion
      fullName=" "
      username="student.one"
      studentCode=""
      college={null}
    />,
  );
  expect(
    screen.getByRole("img", { name: "25% of basic account details present" }),
  ).toBeInTheDocument();
  expect(screen.getByText("Full name · Missing")).toBeInTheDocument();
  expect(screen.getByText("Linked college · Missing")).toBeInTheDocument();
  expect(
    screen.getByText(/Contact College Administration/),
  ).toBeInTheDocument();
  expect(screen.queryByRole("button")).not.toBeInTheDocument();
});

it("shows complete basic details and delegates only to the supplied existing profile action", () => {
  const view = vi.fn();
  render(
    <ProfileCompletion
      fullName="Student One"
      username="student.one"
      studentCode="COL-0001"
      college={4}
      onViewProfile={view}
    />,
  );
  expect(
    screen.getByRole("img", { name: "100% of basic account details present" }),
  ).toBeInTheDocument();
  expect(
    screen.getByText("Your basic account details are complete."),
  ).toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "View profile" }));
  expect(view).toHaveBeenCalledOnce();
});

it("updates the display when existing profile props change", () => {
  const { rerender } = render(
    <ProfileCompletion
      fullName="Student One"
      username="student.one"
      college={4}
    />,
  );
  expect(
    screen.getByRole("img", { name: "75% of basic account details present" }),
  ).toBeInTheDocument();
  rerender(
    <ProfileCompletion
      fullName="Student One"
      username="student.one"
      studentCode="COL-0001"
      college={4}
    />,
  );
  expect(
    screen.getByRole("img", { name: "100% of basic account details present" }),
  ).toBeInTheDocument();
});

it('separates personal and college details without inventing additional profile fields',()=>{
 render(<ProfileCompletion fullName="Student One" username="student.one" />);
 expect(screen.getByRole('heading',{name:'Personal information'})).toBeInTheDocument();
 expect(screen.getByRole('heading',{name:'College connection'})).toBeInTheDocument();
 expect(screen.getByText('Student ID · Missing')).toBeInTheDocument();
});
