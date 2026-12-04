import {
  render,
  screen,
  act,
  cleanup,
  fireEvent,
} from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { EducationWorkspace } from "./EducationWorkspace";
import { apiRequest, ApiError } from "../config/api";
import roles from "../config/publicRoleCatalog.json";
vi.mock("../context/AuthContext", () => ({
  useAuth: () => ({
    user: {
      role: "ROLE_STUDENT",
      username: "student.fast",
      fullName: "Student Fast",
    },
    logout: vi.fn(),
  }),
}));
vi.mock("../config/api", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../config/api")>()),
  apiRequest: vi.fn(),
}));
const overview = {
  role: "ROLE_STUDENT",
  fullName: "Student Fast",
  username: "student.fast",
  collegeId: 1,
  studentCode: "SYN-0001",
  domains: roles.map((r) => ({
    code: r.role,
    name: r.name,
    description: r.description,
    authorized: true,
    status: "APPROVED",
    stats: { total: 0, averageProgress: 0, overdue: 0, statusCounts: {} },
  })),
  updatedAt: new Date().toISOString(),
};
function fixture(overviewRead: () => Promise<unknown>) {
  vi.mocked(apiRequest).mockImplementation((path) => {
    if (path.startsWith("/api/education/overview"))
      return overviewRead() as ReturnType<typeof apiRequest>;
    if (path === "/api/education/preferences")
      return Promise.resolve({
        compactView: false,
        reduceMotion: false,
      }) as ReturnType<typeof apiRequest>;
    if (path === "/api/education/catalog")
      return Promise.resolve({
        domains: roles.map((r) => ({
          code: r.role,
          name: r.name,
          description: r.description,
          stages: [],
          evidenceFields: [],
        })),
        colleges: [],
      }) as ReturnType<typeof apiRequest>;
    if (path.startsWith("/api/education/colleges"))
      return Promise.resolve([
        { id: 1, name: "College One", active: true },
      ]) as ReturnType<typeof apiRequest>;
    if (path.startsWith("/api/education/tasks"))
      return Promise.resolve({
        content: [],
        totalPages: 0,
        totalElements: 0,
      }) as ReturnType<typeof apiRequest>;
    throw new Error("Unexpected request " + path);
  });
}
beforeEach(() => {
  vi.resetAllMocks();
  vi.useFakeTimers();
  window.location.hash = "#/education";
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
});
it("lets a response slower than the polling interval complete without cancellation or duplicate requests", async () => {
  let resolve!: (value: unknown) => void;
  fixture(
    () =>
      new Promise((r) => {
        resolve = r;
      }),
  );
  render(<EducationWorkspace />);
  await act(async () => {
    await vi.advanceTimersByTimeAsync(16000);
  });
  const calls = vi
    .mocked(apiRequest)
    .mock.calls.filter((c) => c[0].startsWith("/api/education/overview"));
  expect(calls).toHaveLength(1);
  expect(calls[0][3]?.aborted).toBe(false);
  await act(async () => {
    resolve(overview);
  });
  expect(
    screen.getByRole("button", { name: "Update profile" }),
  ).toBeInTheDocument();
  expect(
    screen.getByRole("button", { name: "Open Case Processor", exact: true }),
  ).toBeInTheDocument();
});
it("retains displayed cards on transient refresh failures and does not poll reference data again", async () => {
  let attempts = 0;
  fixture(() =>
    ++attempts === 1
      ? Promise.resolve(overview)
      : Promise.reject(new ApiError("Temporary server failure", 503)),
  );
  await act(async () => {
    render(<EducationWorkspace />);
  });
  await act(async () => {
    await vi.advanceTimersByTimeAsync(16000);
  });
  expect(
    screen.getByRole("button", { name: "Open Case Processor", exact: true }),
  ).toBeInTheDocument();
  expect(screen.getByText("Temporary server failure")).toBeInTheDocument();
  expect(
    vi
      .mocked(apiRequest)
      .mock.calls.filter((c) => c[0] === "/api/education/catalog"),
  ).toHaveLength(1);
  expect(
    vi
      .mocked(apiRequest)
      .mock.calls.filter((c) => c[0] === "/api/education/colleges"),
  ).toHaveLength(1);
});
it("clears protected cards if a refresh is denied rather than serving stale unauthorized data", async () => {
  let attempts = 0;
  fixture(() =>
    ++attempts === 1
      ? Promise.resolve(overview)
      : Promise.reject(new ApiError("Access revoked", 403)),
  );
  await act(async () => {
    render(<EducationWorkspace />);
  });
  await act(async () => {
    await vi.advanceTimersByTimeAsync(16000);
  });
  expect(
    screen.queryByRole("button", { name: "Open Case Processor", exact: true }),
  ).not.toBeInTheDocument();
  expect(
    screen.getByRole("button", { name: "Retry loading workspace" }),
  ).toBeInTheDocument();
});

it("does not present old statistics beneath a newly applied filter when the new read fails", async () => {
  window.location.hash = "#/education/ROLE_CASE_PROCESSOR/dashboard";
  let attempts = 0;
  fixture(() =>
    ++attempts === 1
      ? Promise.resolve(overview)
      : Promise.reject(new ApiError("Filtered read failed", 503)),
  );
  await act(async () => {
    render(<EducationWorkspace />);
  });
  const filter = screen.getByLabelText("Work status filter", { exact: true });
  await act(async () => {
    fireEvent.change(filter, { target: { value: "IN_PROGRESS" } });
  });
  expect(
    screen.getByRole("button", { name: "Retry loading workspace" }),
  ).toBeInTheDocument();
  expect(
    screen.queryByRole("heading", {
      name: "Work status distribution",
      exact: true,
    }),
  ).not.toBeInTheDocument();
});
