import { render, screen, fireEvent } from "@testing-library/react";
import { it, expect, vi } from "vitest";
import { AccountMenu, SidebarMode } from "./WorkspaceChrome";
it("opens account information and delegates to the existing profile action", () => {
  const view = vi.fn();
  render(
    <AccountMenu
      name="Student One"
      username="student.one"
      college="College Alpha"
      onViewProfile={view}
    />,
  );
  const summary = document.querySelector("summary")!;
  const details = summary.closest("details")!;
  details.setAttribute("open", "");
  expect(screen.getByText("College Alpha")).toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "View profile" }));
  expect(view).toHaveBeenCalledOnce();
  expect(details).not.toHaveAttribute("open");
});
it("closes the native disclosure with Escape without account actions", () => {
  render(<AccountMenu compact name="Admin" username="admin" />);
  const details = document.querySelector("details")!;
  details.setAttribute("open", "");
  fireEvent.keyDown(details, { key: "Escape" });
  expect(details).not.toHaveAttribute("open");
  expect(document.querySelector("summary")).toHaveFocus();
  expect(
    screen.queryByRole("button", { name: "View profile" }),
  ).not.toBeInTheDocument();
});
it("keeps compact navigation as a native UI-only checkbox", () => {
  render(<SidebarMode />);
  const toggle = screen.getByRole("checkbox", { name: "Compact navigation" });
  expect(toggle).not.toBeChecked();
  fireEvent.click(toggle);
  expect(toggle).toBeChecked();
  fireEvent.click(toggle);
  expect(toggle).not.toBeChecked();
});
