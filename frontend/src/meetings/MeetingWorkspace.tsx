import {MeetingMessages} from "./MeetingMessages";
import { AccountMenu } from "../components/WorkspaceChrome";
import { useEffect, useRef, useState } from "react";
import {
  Video,
  CalendarDays,
  Users,
  Clock,
  Plus,
  ArrowLeft,
  Bell,
  Search,
  RefreshCw,
  CheckCircle2,
  XCircle,
  LoaderCircle,
} from "lucide-react";
import { useAuth } from "../context/AuthContext";
import { apiRequest } from "../config/api";
import "./Meetings.css";
type Meeting = {
  id: number;
  meetingId: string;
  title: string;
  description: string;
  agenda: string;
  instructions: string;
  organizerId: number;
  organizerName: string;
  organizerRole: string;
  collegeId: number | null;
  collegeName: string | null;
  domain: string | null;
  startsAt: string;
  endsAt: string;
  timeZone: string;
  meetingType: string;
  provider: string;
  externalUrl?: string | null;
  collegeIds?: number[];
  status: string;
  rowVersion: number;
  canManage: boolean;
  myMeeting: boolean;
  participantCount: number;
  videoConfigured: boolean;
  hostApproval: boolean;
  participants?: {
    id: number;
    name: string;
    role: string;
    admission: string;
  }[];
  history?: { action: string; detail: string; at: string; actor: string }[];
};
type Choice = { id: number; name: string; username: string; role: string };
type Options = {
  assignedDomain?: string;
  participants: Choice[];
  total: number;
  eligibleTotal: number;
  page: number;
  colleges: { id: number; name: string }[];
  domains: { code: string; name: string }[];
};
type Listing = {
  content: Meeting[];
  totalElements: number;
  totalPages: number;
  page: number;
  statistics: Record<string, number>;
  total: number;
  videoConfigured: boolean;
};
type Notice = {
  externalUrl?: string | null;
  id: number;
  meetingId: number;
  title: string;
  kind: string;
  startsAt: string;
  read: boolean;
};
type Attendance = {
  userId: number;
  name: string;
  role: string;
  status: string;
  totalSeconds: number;
  sessions: {
    joinedAt: string;
    leftAt: string | null;
    lastSeenAt: string;
    source: string;
  }[];
};
const label = (s: string) =>
  s
    .replace(/^ROLE_/, "")
    .replaceAll("_", " ")
    .toLowerCase()
    .replace(/\b\w/g, (c) => c.toUpperCase());
const time = (s: string, zone?: string) =>
  new Intl.DateTimeFormat(undefined, {
    dateStyle: "medium",
    timeStyle: "short",
    timeZone: zone,
  }).format(new Date(s));
const go = (path = "") => {
  window.location.hash = "/meetings" + path;
};
const empty: Listing = {
  content: [],
  totalElements: 0,
  totalPages: 0,
  page: 0,
  statistics: {},
  total: 0,
  videoConfigured: false,
};
export function localToInstant(value: string, zone: string) {
  const parts = value.split(/[-T:]/).map(Number);
  if (parts.length !== 5 || parts.some((v) => !Number.isFinite(v)))
    throw Error("Choose a valid date and time");
  const target = Date.UTC(parts[0], parts[1] - 1, parts[2], parts[3], parts[4]);
  const fmt = new Intl.DateTimeFormat("en-CA", {
    timeZone: zone,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
  });
  const offset = (ms: number) => {
    const p = Object.fromEntries(
      fmt.formatToParts(new Date(ms)).map((p) => [p.type, p.value]),
    );
    return Date.UTC(+p.year, +p.month - 1, +p.day, +p.hour, +p.minute) - ms;
  };
  let utc = target;
  for (let i = 0; i < 4; i++) utc = target - offset(utc);
  if (utc + offset(utc) !== target)
    throw Error(
      "This local time does not exist because of daylight saving. Choose another time.",
    );
  if ([utc - 3600000, utc + 3600000].some((v) => v + offset(v) === target))
    throw Error(
      "This local time is ambiguous because of daylight saving. Choose another time.",
    );
  return new Date(utc).toISOString();
}
function localValue(s: string, zone: string) {
  const p = Object.fromEntries(
    new Intl.DateTimeFormat("en-CA", {
      timeZone: zone,
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
      hour: "2-digit",
      minute: "2-digit",
      hourCycle: "h23",
    })
      .formatToParts(new Date(s))
      .map((p) => [p.type, p.value]),
  );
  return `${p.year}-${p.month}-${p.day}T${p.hour}:${p.minute}`;
}
export function MeetingWorkspace() {
  const { user, logout } = useAuth();
  const [route, setRoute] = useState(location.hash),
    [refresh, setRefresh] = useState(0),
    [list, setList] = useState<Listing>(empty),
    [category, setCategory] = useState("ALL"),
    [search, setSearch] = useState(""),
    [query, setQuery] = useState(""),
    [page, setPage] = useState(0),
    [busy, setBusy] = useState(true),
    [error, setError] = useState(""),
    [detail, setDetail] = useState<Meeting | null>(null),
    [notices, setNotices] = useState<Notice[]>([]),
    [showNotices, setShowNotices] = useState(false),
    [attendance, setAttendance] = useState<Attendance[] | null>(null),
    [edit, setEdit] = useState(false),
    [action, setAction] = useState(""),
    [reason, setReason] = useState(""),
    [saving, setSaving] = useState(false);
  const loadingData = useRef(false);
  const manager = user?.role !== "ROLE_STUDENT";
  const match = route.match(/^#\/meetings\/(\d+)(\/live)?$/),
    id = match ? Number(match[1]) : null,
    live = !!match?.[2],
    creating = route === "#/meetings/new";
  useEffect(() => {
    const f = () => {
      setRoute(location.hash);
      setError("");
      setEdit(false);
      setAttendance(null);
      setDetail(null);
    };
    window.addEventListener("hashchange", f);
    return () => window.removeEventListener("hashchange", f);
  }, []);
  useEffect(() => {
    const t = setTimeout(() => {
      setQuery(search);
      setPage(0);
    }, 250);
    return () => clearTimeout(t);
  }, [search]);
  useEffect(() => {
    const c = new AbortController();
    setBusy(true);
    loadingData.current = true;
    setError("");
    const load = id
      ? apiRequest<Meeting>(
          "/api/meetings/" + id,
          "GET",
          undefined,
          c.signal,
        ).then(setDetail)
      : apiRequest<Listing>(
          `/api/meetings?category=${category}&search=${encodeURIComponent(query)}&page=${page}`,
          "GET",
          undefined,
          c.signal,
        ).then(setList);
    load
      .catch((e) => {
        if (!c.signal.aborted) setError(e.message);
      })
      .finally(() => {
        if (!c.signal.aborted) {
          loadingData.current = false;
          setBusy(false);
        }
      });
    return () => c.abort();
  }, [route, id, category, query, page, refresh]);
  useEffect(() => {
    const c = new AbortController();
    const load = () =>
      apiRequest<Notice[]>(
        "/api/meetings/notifications",
        "GET",
        undefined,
        c.signal,
      )
        .then(setNotices)
        .catch(() => {});
    void load();
    const t = setInterval(() => {
      void load();
      if (!loadingData.current && !live && !edit && !creating && !action)
        setRefresh((v) => v + 1);
    }, 15000);
    return () => {
      c.abort();
      clearInterval(t);
    };
  }, [live, edit, creating, action]);
  useEffect(() => {
    if (!action) return;
    const previous = document.activeElement as HTMLElement | null;
    const modal = document.querySelector<HTMLElement>(".mt-dialog");
    modal?.querySelector<HTMLElement>("textarea,button")?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape" && !saving) {
        setAction("");
        setReason("");
      }
      if (e.key === "Tab" && modal) {
        const items = Array.from(
          modal.querySelectorAll<HTMLElement>(
            "button:not(:disabled),textarea:not(:disabled)",
          ),
        );
        const first = items[0],
          last = items[items.length - 1];
        if (e.shiftKey && document.activeElement === first) {
          e.preventDefault();
          last?.focus();
        } else if (!e.shiftKey && document.activeElement === last) {
          e.preventDefault();
          first?.focus();
        }
      }
    };
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("keydown", onKey);
      previous?.focus();
    };
  }, [action, saving]);
  const mutate = async (path: string, body: unknown) => {
    setSaving(true);
    setError("");
    try {
      await apiRequest(path, "POST", body);
      setAction("");
      setReason("");
      setRefresh((v) => v + 1);
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setSaving(false);
    }
  };
  return (
    <div className="mt-app">
      <header className="mt-header">
        <a
          href={
            user?.role === "ROLE_ADMIN"
              ? "#/workspace/admin/overview"
              : "#/education"
          }
          className="mt-brand"
        >
          <span>
            <Video size={23} />
          </span>
          <b>
            PharmaSafe<small>MEETING WORKSPACE</small>
          </b>
        </a>
        <nav aria-label="Meeting navigation">
          <button onClick={() => go()}>
            <CalendarDays size={17} />
            Meetings
          </button>
          <button
            onClick={() => setShowNotices((v) => !v)}
            aria-expanded={showNotices}
          >
            <Bell size={17} />
            Invitations{" "}
            {notices.filter((n) => !n.read).length > 0 && (
              <b className="mt-count">
                {notices.filter((n) => !n.read).length}
              </b>
            )}
          </button>
          <a
            href={
              user?.role === "ROLE_ADMIN"
                ? "#/workspace/admin/overview"
                : "#/education"
            }
          >
            My workspace
          </a>
        </nav>
        <div className="mt-person">
          <AccountMenu name={user?.fullName} username={user?.username} role={label(user?.role || "")} />
        </div>
        <button onClick={() => void logout()}>Sign out</button>
      </header>
      <main className={live ? "mt-main mt-live-main" : "mt-main"}>
        {showNotices && (
          <section className="mt-card mt-notifications">
            <h2>Meeting notifications</h2>
            <p>
              Invitations, schedule changes and reminders are saved to your
              account.
            </p>
            {notices.length === 0 ? (
              <p>No notifications yet.</p>
            ) : (
              notices.map((n) => (
                <article key={n.id}>
                  <div>
                    <strong>{n.title}</strong>
                    <p>
                      {label(n.kind)} · {time(n.startsAt)}
                      {n.externalUrl&&<a href={n.externalUrl} target="_blank" rel="noopener noreferrer"> · Meeting link</a>}
                    </p>
                  </div>
                  <button
                    onClick={() => {
                      void apiRequest(
                        `/api/meetings/notifications/${n.id}/read`,
                        "POST",
                        {},
                      )
                        .then(() =>
                          setNotices((ns) =>
                            ns.map((v) =>
                              v.id === n.id ? { ...v, read: true } : v,
                            ),
                          ),
                        )
                        .catch((e) => setError(e.message));
                      go("/" + n.meetingId);
                      setShowNotices(false);
                    }}
                  >
                    View invitation{!n.read ? " • New" : ""}
                  </button>
                </article>
              ))
            )}
          </section>
        )}
        {error && (
          <div className="mt-alert" role="alert">
            {error}
            <button onClick={() => setRefresh((v) => v + 1)}>Retry</button>
          </div>
        )}
        {creating || (edit && detail) ? (
          <>
            <button
              className="mt-back"
              onClick={() => {
                if (confirm("Leave this form? Unsaved changes will be lost.")) {
                  setEdit(false);
                  if (creating) go();
                }
              }}
            >
              <ArrowLeft size={16} />
              Back to meetings
            </button>
            <MeetingForm
              key={detail?.id || "new"}
              meeting={edit ? detail || undefined : undefined}
              onSaved={(m) => {
                setEdit(false);
                setDetail(m);
                go("/" + m.id);
                setRefresh((v) => v + 1);
              }}
            />
          </>
        ) : live && id && detail?.externalUrl ? (<section className="mt-card"><h2>{detail.title}</h2>{["SCHEDULED","ONGOING"].includes(detail.status)&&<a className="mt-primary" href={detail.externalUrl} target="_blank" rel="noopener noreferrer">Open meeting link</a>}<button onClick={()=>go("/"+id)}>Back to meeting details</button></section>) : live && id ? (
          <VideoRoom
            id={id}
            meeting={detail}
            onExit={() => {
              go("/" + id);
              setRefresh((v) => v + 1);
            }}
          />
        ) : id ? (
          <>
            <button className="mt-back" onClick={() => go()}>
              <ArrowLeft size={16} />
              All meetings
            </button>
            {busy && !detail ? (
              <p role="status">Loading meeting details…</p>
            ) : (
              detail && (
                <>
                  <section className="mt-card mt-detail">
                    <div className="mt-section-head">
                      <div>
                        <span className="mt-eyebrow">MEETING DETAILS</span>
                        <h1>{detail.title}</h1>
                        <p>
                          Organized by {detail.organizerName} ·{" "}
                          {label(detail.organizerRole)}
                        </p>
                      </div>
                      <span
                        className={
                          "mt-status mt-" + detail.status.toLowerCase()
                        }
                      >
                        {label(detail.status)}
                      </span>
                    </div>
                    <div className="mt-detail-grid">
                      <div>
                        <small>Meeting time</small>
                        <strong>
                          {time(detail.startsAt, detail.timeZone)} —{" "}
                          {time(detail.endsAt, detail.timeZone)}
                        </strong>
                        <span>{detail.timeZone}</span>
                      </div>
                      <div>
                        <small>Audience</small>
                        <strong>
                          {detail.participantCount} invited participants
                        </strong>
                        <span>
                          {detail.collegeName || "Authorized colleges"} ·{" "}
                          {detail.domain
                            ? label(detail.domain)
                            : "All authorized domains"}
                        </span>
                      </div>
                      <div>
                        <small>Meeting ID</small>
                        <strong className="mt-id">{detail.meetingId}</strong>
                        <span>
                          {detail.provider} · {label(detail.meetingType)}
                        </span>
                      </div>
                    </div>
                    <h2>Description</h2>
                    <p className="mt-preserve">{detail.description}</p>
                    <h2>Agenda</h2>
                    <p className="mt-preserve">{detail.agenda}</p>
                    {detail.instructions && (
                      <>
                        <h2>Joining instructions</h2>
                        <p className="mt-preserve">{detail.instructions}</p>
                      </>
                    )}
                    <div className="mt-actions">
                      {detail.externalUrl&&["SCHEDULED","ONGOING"].includes(detail.status)&&<a className="mt-primary" href={detail.externalUrl} target="_blank" rel="noopener noreferrer">Open meeting link</a>}
                      {!detail.externalUrl&&["SCHEDULED", "ONGOING"].includes(detail.status) && (
                        <button
                          className="mt-primary"
                          disabled={!detail.videoConfigured}
                          onClick={() => go("/" + id + "/live")}
                        >
                          <Video size={17} />
                          {detail.status === "SCHEDULED"
                            ? "Open waiting room"
                            : "Join meeting"}
                        </button>
                      )}
                      {detail.canManage && (
                        <>
                          {detail.status === "SCHEDULED" && (
                            <>
                              <button onClick={() => setEdit(true)}>
                                Edit / Reschedule
                              </button>
                              <button
                                disabled={!detail.videoConfigured}
                                onClick={() => setAction("start")}
                              >
                                Start meeting
                              </button>
                              <button
                                className="mt-danger"
                                onClick={() => setAction("cancel")}
                              >
                                Cancel meeting
                              </button>
                            </>
                          )}
                          {detail.status === "ONGOING" && (
                            <button
                              className="mt-danger"
                              onClick={() => setAction("end")}
                            >
                              End meeting for everyone
                            </button>
                          )}
                          <button
                            onClick={() =>
                              void apiRequest<Attendance[]>(
                                "/api/meetings/" + id + "/attendance",
                              )
                                .then(setAttendance)
                                .catch((e) => setError(e.message))
                            }
                          >
                            View attendance
                          </button>
                        </>
                      )}
                    </div>
                    {!detail.videoConfigured && (
                      <p className="mt-provider-note">
                        Private video is not configured. Your meeting and
                        invitations are saved; Super Admin must configure JaaS
                        before calls can start.
                      </p>
                    )}
                  </section>
                  {detail.canManage&&["SCHEDULED","ONGOING"].includes(detail.status)&&<MeetingMessages key={detail.id} meetingId={detail.id} title={detail.title} externalUrl={detail.externalUrl} participants={detail.participants??[]}/>}
                  <section className="mt-card">
                    <h2>
                      {detail.canManage
                        ? "Invited participants & host approval"
                        : "Your invitation"}
                    </h2>
                    {detail.hostApproval && (
                      <p>
                        Invited participants wait for approval before receiving
                        a video token.
                      </p>
                    )}
                    <div className="mt-table-scroll">
                      <table>
                        <thead>
                          <tr>
                            <th>Name</th>
                            <th>Role</th>
                            <th>Admission</th>
                            {detail.canManage && <th>Action</th>}
                          </tr>
                        </thead>
                        <tbody>
                          {detail.participants?.map((p) => (
                            <tr key={p.id}>
                              <td>{p.name}</td>
                              <td>{label(p.role)}</td>
                              <td>{label(p.admission)}</td>
                              {detail.canManage && (
                                <td>
                                  {p.admission === "WAITING" && (
                                    <button
                                      disabled={saving}
                                      onClick={() =>
                                        void mutate(
                                          `/api/meetings/${id}/admit/${p.id}`,
                                          {},
                                        )
                                      }
                                    >
                                      Admit
                                    </button>
                                  )}
                                </td>
                              )}
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  </section>
                  {attendance && (
                    <section className="mt-card">
                      <div className="mt-section-head">
                        <div>
                          <h2>Attendance report</h2>
                          <p>
                            Authenticated client join/leave events, with
                            heartbeat timeout for disconnected browsers. This is
                            participation tracking, not identity or engagement
                            verification.
                          </p>
                        </div>
                        <button
                          onClick={() => downloadAttendance(detail, attendance)}
                        >
                          Download CSV
                        </button>
                      </div>
                      <div className="mt-table-scroll">
                        <table>
                          <thead>
                            <tr>
                              <th>Participant</th>
                              <th>Status</th>
                              <th>Duration</th>
                              <th>Join / Leave sessions</th>
                            </tr>
                          </thead>
                          <tbody>
                            {attendance.map((a) => (
                              <tr key={a.userId}>
                                <td>
                                  {a.name}
                                  <small>{label(a.role)}</small>
                                </td>
                                <td>{label(a.status)}</td>
                                <td>
                                  {Math.floor(a.totalSeconds / 60)}m{" "}
                                  {a.totalSeconds % 60}s
                                </td>
                                <td>
                                  {a.sessions.length
                                    ? a.sessions.map((s, i) => (
                                        <div key={i}>
                                          {time(s.joinedAt)} →{" "}
                                          {s.leftAt
                                            ? time(s.leftAt)
                                            : "Active / last heartbeat " +
                                              time(s.lastSeenAt)}
                                        </div>
                                      ))
                                    : "Not joined"}
                                </td>
                              </tr>
                            ))}
                          </tbody>
                        </table>
                      </div>
                    </section>
                  )}
                  {detail.canManage && (
                    <section className="mt-card">
                      <h2>Meeting history</h2>
                      {detail.history?.map((e, i) => (
                        <article className="mt-history" key={i}>
                          <strong>{label(e.action)}</strong>
                          <span>
                            {time(e.at)} · {e.actor}
                          </span>
                          <p>{e.detail}</p>
                        </article>
                      ))}
                    </section>
                  )}
                </>
              )
            )}
          </>
        ) : (
          <>
            <section className="mt-hero">
              <div>
                <span className="mt-eyebrow">
                  CONNECTED TEAMS. SHARED PURPOSE.
                </span>
                <h1>
                  {user?.role === "ROLE_ADMIN"
                    ? "Central meeting management"
                    : user?.role === "ROLE_STUDENT"
                      ? "Your learning, connected."
                      : "Bring your community together."}
                </h1>
                <p>
                  {user?.role === "ROLE_ADMIN"
                    ? "Oversee every meeting, connect domain and college administrators, and review attendance."
                    : manager
                      ? "Schedule secure meetings, invite your authorized audience, and follow participation in one place."
                      : "Your invitations, upcoming sessions and meeting history, together in one workspace."}
                </p>
              </div>
              {manager && (
                <button className="mt-primary" onClick={() => go("/new")}>
                  <Plus size={18} />
                  Schedule / Instant meeting
                </button>
              )}
            </section>
            <div className="mt-stats">
              {[
                ["Total meetings", list.total, CalendarDays],
                ["Upcoming", list.statistics.SCHEDULED || 0, Clock],
                ["Ongoing", list.statistics.ONGOING || 0, Video],
                ["Completed", list.statistics.COMPLETED || 0, CheckCircle2],
                ["Cancelled", list.statistics.CANCELLED || 0, XCircle],
              ].map(([name, n, Icon]) => {
                const I = Icon as typeof Video;
                return (
                  <article key={String(name)}>
                    <span>
                      <I size={19} />
                    </span>
                    <strong>{Number(n)}</strong>
                    <small>{String(name)}</small>
                  </article>
                );
              })}
            </div>
            {!list.videoConfigured && (
              <div className="mt-provider-note">
                Scheduling is available. Private video calls require JaaS
                configuration on the backend; no public video room is used.
              </div>
            )}
            <section className="mt-card">
              <div className="mt-toolbar">
                <div role="tablist" aria-label="Meeting categories">
                  {[
                    ["ALL", "All meetings"],
                    ...(manager ? [["MY", "My meetings"]] : []),
                    ["UPCOMING", "Upcoming"],
                    ["ONGOING", "Ongoing"],
                    ["PAST", "Past"],
                    ["CANCELLED", "Cancelled"],
                  ].map(([v, l]) => (
                    <button
                      key={v}
                      role="tab"
                      aria-selected={category === v}
                      onClick={() => {
                        setCategory(v);
                        setPage(0);
                      }}
                    >
                      {l}
                    </button>
                  ))}
                </div>
                <label className="mt-search">
                  <Search size={16} />
                  <input
                    aria-label="Search meetings"
                    maxLength={100}
                    value={search}
                    placeholder="Search meetings or organizers"
                    onChange={(e) => setSearch(e.target.value)}
                  />
                </label>
                <button
                  aria-label="Refresh meetings"
                  onClick={() => setRefresh((v) => v + 1)}
                >
                  <RefreshCw size={16} />
                </button>
              </div>
              {busy ? (
                <p role="status">Loading meetings…</p>
              ) : list.content.length ? (
                <div className="mt-table-scroll">
                  <table>
                    <thead>
                      <tr>
                        <th>Meeting</th>
                        <th>Organizer</th>
                        <th>Scheduled time</th>
                        <th>Participants</th>
                        <th>Status</th>
                        <th>Action</th>
                      </tr>
                    </thead>
                    <tbody>
                      {list.content.map((m) => (
                        <tr key={m.id}>
                          <td>
                            <strong>{m.title}</strong>
                            <small>
                              {label(m.meetingType)} · {m.provider}
                            </small>
                          </td>
                          <td>
                            {m.organizerName}
                            <small>{label(m.organizerRole)}</small>
                          </td>
                          <td>
                            {time(m.startsAt, m.timeZone)}
                            <small>
                              Until {time(m.endsAt, m.timeZone)} · {m.timeZone}
                            </small>
                          </td>
                          <td>
                            <Users size={14} /> {m.participantCount}
                          </td>
                          <td>
                            <span
                              className={
                                "mt-status mt-" + m.status.toLowerCase()
                              }
                            >
                              {label(m.status)}
                            </span>
                          </td>
                          <td>
                            <button onClick={() => go("/" + m.id)}>
                              View details
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              ) : (
                <div className="mt-empty">
                  <CalendarDays size={38} />
                  <h2>No meetings here yet</h2>
                  <p>
                    {query
                      ? "Try another search or category."
                      : manager
                        ? "Create a meeting to invite your authorized participants."
                        : "New invitations will appear here when an administrator invites you."}
                  </p>
                </div>
              )}
              <div className="mt-pagination">
                <span>{list.totalElements} matching meetings</span>
                <button
                  disabled={page === 0 || busy}
                  onClick={() => setPage((v) => v - 1)}
                >
                  Previous
                </button>
                <span>
                  Page {page + 1} of {Math.max(1, list.totalPages)}
                </span>
                <button
                  disabled={page + 1 >= list.totalPages || busy}
                  onClick={() => setPage((v) => v + 1)}
                >
                  Next
                </button>
              </div>
            </section>
          </>
        )}
      </main>
      {action && detail && (
        <div className="mt-overlay">
          <section
            className="mt-dialog"
            role="dialog"
            aria-modal="true"
            aria-labelledby="meeting-action-title"
          >
            <h2 id="meeting-action-title">{label(action)} meeting?</h2>
            <p>
              {detail.title}.{" "}
              {action === "end"
                ? "This ends application access for every participant."
                : action === "cancel"
                  ? "Invitations will be updated and history retained."
                  : "Invited users will be able to join."}
            </p>
            <label>
              Reason
              <textarea
                autoFocus
                required
                maxLength={2000}
                value={reason}
                onChange={(e) => setReason(e.target.value)}
              />
            </label>
            <div className="mt-actions">
              <button
                disabled={saving}
                onClick={() => {
                  setAction("");
                  setReason("");
                }}
              >
                Go back
              </button>
              <button
                className="mt-primary"
                disabled={!reason.trim() || saving}
                onClick={() =>
                  void mutate(`/api/meetings/${detail.id}/${action}`, {
                    rowVersion: detail.rowVersion,
                    reason: reason.trim(),
                  })
                }
              >
                {saving ? "Saving…" : "Confirm " + action}
              </button>
            </div>
          </section>
        </div>
      )}
    </div>
  );
}
function downloadAttendance(m: Meeting, rows: Attendance[]) {
  const quote = (v: unknown) =>
    '"' +
    String(v ?? "")
      .replace(/^[=+\-@\t\r]/, "'$&")
      .replaceAll('"', '""') +
    '"';
  const csv = [
    [
      "Meeting ID",
      "Participant",
      "Role",
      "Status",
      "Seconds",
      "Join time",
      "Leave time",
    ],
    ...rows.flatMap((r) =>
      (r.sessions.length ? r.sessions : [null]).map((s) => [
        m.meetingId,
        r.name,
        r.role,
        r.status,
        r.totalSeconds,
        s?.joinedAt || "",
        s?.leftAt || "",
      ]),
    ),
  ]
    .map((r) => r.map(quote).join(","))
    .join("\r\n");
  const url = URL.createObjectURL(
    new Blob(["\ufeff" + csv], { type: "text/csv;charset=utf-8" }),
  );
  const a = document.createElement("a");
  a.href = url;
  a.download = "meeting-" + m.meetingId + "-attendance.csv";
  a.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
function MeetingForm({
  meeting,
  onSaved,
}: {
  meeting?: Meeting;
  onSaved: (m: Meeting) => void;
}) {
  const { user } = useAuth();
  const collegeOnly = user?.role === "ROLE_COLLEGE_ADMIN",
    domainOnly = user?.role === "ROLE_DOMAIN_ADMIN";
  const [type, setType] = useState(meeting?.meetingType || "SCHEDULED"),
    [zone, setZone] = useState(
      meeting?.timeZone || Intl.DateTimeFormat().resolvedOptions().timeZone,
    ),
    [title, setTitle] = useState(meeting?.title || ""),
    [description, setDescription] = useState(meeting?.description || ""),
    [agenda, setAgenda] = useState(meeting?.agenda || ""),
    [instructions, setInstructions] = useState(meeting?.instructions || ""),
    [start, setStart] = useState(
      meeting ? localValue(meeting.startsAt, meeting.timeZone) : "",
    ),
    [end, setEnd] = useState(
      meeting ? localValue(meeting.endsAt, meeting.timeZone) : "",
    ),
    [college, setCollege] = useState(""),
    [multipleColleges, setMultipleColleges] = useState<number[]>([]),
    [externalUrl, setExternalUrl] = useState(meeting?.externalUrl || ""),
    [domain, setDomain] = useState(""),
    [audience, setAudience] = useState(
      collegeOnly ? "STUDENTS" : domainOnly ? "COLLEGE_ADMINS" : "COMBINED",
    ),
    [options, setOptions] = useState<Options | null>(null),
    [choices, setChoices] = useState<Choice[]>([]),
    [search, setSearch] = useState(""),
    [optionPage, setOptionPage] = useState(0),
    [selected, setSelected] = useState<Set<number>>(new Set()),
    [all, setAll] = useState(false),
    [error, setError] = useState(""),
    [saving, setSaving] = useState(false),
    [loading, setLoading] = useState(false),
    [attempt, setAttempt] = useState(0);
  const request = useRef(crypto.randomUUID());
  useEffect(() => {
    if (meeting) return;
    const c = new AbortController();
    setLoading(true);
    const t = setTimeout(() => {
      const q = new URLSearchParams({
        audience,
        search,
        page: String(optionPage),
      });
      if (college === "multiple") multipleColleges.forEach(id=>q.append("collegeIds",String(id)));
      else if (college) q.set("collegeId", college);
      if (domain) q.set("domain", domain);
      apiRequest<Options>(
        "/api/meetings/options?" + q,
        "GET",
        undefined,
        c.signal,
      )
        .then((v) => {
          setOptions(v);
          if (v.assignedDomain && !domain) setDomain(v.assignedDomain);
          setChoices((old) =>
            optionPage ? [...old, ...v.participants] : v.participants,
          );
        })
        .catch((e) => {
          if (!c.signal.aborted) {
            setError(e.message);
            setOptions(null);
            setChoices([]);
          }
        })
        .finally(() => {
          if (!c.signal.aborted) setLoading(false);
        });
    }, 200);
    return () => {
      clearTimeout(t);
      c.abort();
    };
  }, [college, multipleColleges, domain, audience, search, optionPage, meeting, attempt]);
  const reset = () => {
    setSelected(new Set());
    setAll(false);
    setChoices([]);
    setOptionPage(0);
    setSearch("");
    setError("");
  };
  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError("");
    try {
      const startsAt =
          type === "INSTANT" && !meeting
            ? new Date().toISOString()
            : localToInstant(start, zone),
        endsAt = localToInstant(end, zone);
      if (new Date(endsAt) <= new Date(startsAt))
        throw Error("End time must be after start time");
      if (!meeting && !all && !selected.size)
        throw Error("Select at least one participant");
      if (!meeting || meeting.provider==="EXTERNAL") {
        const link=new URL(externalUrl.trim());
        if(link.protocol!=="https:"||link.username||link.password)throw Error("Enter a valid HTTPS meeting link");
      }
      if(college==="multiple"&&!multipleColleges.length)throw Error("Select at least one college");
      setSaving(true);
      const shared = {
        title: title.trim(),
        description: description.trim(),
        agenda: agenda.trim(),
        instructions: instructions.trim(),
        externalUrl: externalUrl.trim() || null,
        startsAt,
        endsAt,
        timeZone: zone,
      };
      const body = meeting
        ? { ...shared, rowVersion: meeting.rowVersion }
        : {
            ...shared,
            meetingType: type,
            provider: "EXTERNAL",
            collegeId: college && college!=="multiple" ? Number(college) : null,
            collegeIds: college==="multiple"?multipleColleges:[],
            domain: domain || null,
            participantIds: [...selected],
            selectAll: all,
            audience,
            hostApproval: false,
            requestId: request.current,
          };
      const m = await apiRequest<Meeting>(
        "/api/meetings" + (meeting ? "/" + meeting.id : ""),
        meeting ? "PUT" : "POST",
        body,
      );
      onSaved(m);
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setSaving(false);
    }
  };
  return (
    <section className="mt-card mt-form-card">
      <span className="mt-eyebrow">
        {meeting ? "UPDATE AN EXISTING MEETING" : "MAKE TIME FOR CONNECTION"}
      </span>
      <h1>{meeting ? "Edit / Reschedule meeting" : "Create a meeting"}</h1>
      <p>
        {meeting
          ? "Ownership, participants and meeting history are preserved."
          : "Invitations are saved once and shared with every selected participant."}
      </p>
      {error && (
        <div role="alert" className="mt-alert">
          {error}
          {!options && !meeting && (
            <button type="button" onClick={() => setAttempt((v) => v + 1)}>
              Retry participants
            </button>
          )}
        </div>
      )}
      <form
        data-validation-context="meeting"
        aria-label={meeting ? "Edit meeting" : "Schedule meeting"}
        onSubmit={(e) => void submit(e)}
      >
        <div className="mt-form-grid">
          <label className="mt-wide">
            Meeting title
            <input
              required
              maxLength={160}
              value={title}
              onChange={(e) => setTitle(e.target.value)}
            />
          </label>
          <label>
            Meeting description
            <textarea
              required
              maxLength={4000}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
            />
          </label>
          <label>
            Agenda
            <textarea
              required
              maxLength={4000}
              value={agenda}
              onChange={(e) => setAgenda(e.target.value)}
            />
          </label>
          {!meeting && (
            <label>
              Meeting type
              <select value={type} onChange={(e) => setType(e.target.value)}>
                <option value="SCHEDULED">Schedule for later</option>
                <option value="INSTANT">Instant meeting</option>
              </select>
            </label>
          )}
          <label>
            Time zone
            <input
              required
              maxLength={64}
              aria-label="Time zone"
              value={zone}
              onChange={(e) => setZone(e.target.value)}
              placeholder="Asia/Kolkata"
            />
            <small>Use an IANA zone. Dates below use this zone.</small>
          </label>
          {(type === "SCHEDULED" || meeting) && (
            <label>
              Start date and time
              <input
                required
                type="datetime-local"
                value={start}
                onChange={(e) => setStart(e.target.value)}
              />
            </label>
          )}
          <label>
            End date and time
            <input
              required
              type="datetime-local"
              value={end}
              onChange={(e) => setEnd(e.target.value)}
            />
          </label>
          {(!meeting||meeting.provider==="EXTERNAL")&&<label className="mt-wide">
            External meeting URL
            <input aria-label="External meeting URL" required type="url" maxLength={1000} value={externalUrl} onChange={e=>setExternalUrl(e.target.value)} placeholder="https://meet.google.com/…"/>
            <small>Use an HTTPS link from Google Meet, Zoom, Teams or another provider.</small>
          </label>}
          <label className="mt-wide">
            Optional joining instructions
            <textarea
              maxLength={2000}
              value={instructions}
              onChange={(e) => setInstructions(e.target.value)}
            />
          </label>
        </div>
        {!meeting && (
          <fieldset>
            <legend>Choose participants</legend>
            <div className="mt-form-grid">
              {!collegeOnly && (
                <>
                  <label>
                    Audience
                    <select
                      aria-label="Audience"
                      value={audience}
                      onChange={(e) => {
                        reset();
                        setAudience(e.target.value);
                      }}
                    >
                      {!domainOnly && (
                        <option value="COMBINED">
                          Domain & college administrators
                        </option>
                      )}
                      {!domainOnly && (
                        <option value="DOMAIN_ADMINS">
                          Domain administrators
                        </option>
                      )}
                      {!domainOnly&&<option value="STUDENTS">Students</option>}
                      <option value="COLLEGE_ADMINS">
                        College administrators
                      </option>
                    </select>
                  </label>
                  <label>
                    College
                    <select
                      value={college}
                      onChange={(e) => {
                        reset();
                        setCollege(e.target.value);
                      }}
                    >
                      <option value="">All authorized colleges</option>
                      <option value="multiple">Multiple selected colleges</option>
                      {options?.colleges.map((c) => (
                        <option key={c.id} value={c.id}>
                          {c.name}
                        </option>
                      ))}
                    </select>
                  </label>
                  {college==="multiple"&&<fieldset className="mt-wide"><legend>Select colleges</legend>{options?.colleges.map(c=><label key={c.id}><input type="checkbox" checked={multipleColleges.includes(c.id)} onChange={e=>{reset();setMultipleColleges(old=>e.target.checked?[...old,c.id]:old.filter(id=>id!==c.id))}}/>{c.name}</label>)}</fieldset>}
                </>
              )}
              <label>
                Domain filter
                <select
                  value={domain}
                  onChange={(e) => {
                    reset();
                    setDomain(e.target.value);
                  }}
                >
                  <option value="">All authorized domains</option>
                  {options?.domains.map((d) => (
                    <option key={d.code} value={d.code}>
                      {d.name}
                    </option>
                  ))}
                </select>
              </label>
              <label>
                Search people
                <input
                  maxLength={100}
                  value={search}
                  onChange={(e) => {
                    setSearch(e.target.value);
                    setOptionPage(0);
                  }}
                  placeholder="Name or username"
                />
              </label>
            </div>
            <label className="mt-check">
              <input
                type="checkbox"
                checked={all}
                disabled={!options || loading || options.eligibleTotal > 500}
                onChange={(e) => {
                  setAll(e.target.checked);
                  setSelected(new Set());
                }}
              />
              Invite all {options?.eligibleTotal || 0} eligible people in this
              audience (not just search results)
            </label>
            {!all && (
              <div className="mt-people">
                {loading && <p role="status">Loading participants…</p>}
                {!loading && !choices.length && (
                  <p>No eligible people match these filters.</p>
                )}
                {choices.map((c) => (
                  <label className="mt-check" key={c.id}>
                    <input
                      type="checkbox"
                      checked={selected.has(c.id)}
                      onChange={(e) =>
                        setSelected((old) => {
                          const v = new Set(old);
                          if (e.target.checked) v.add(c.id);
                          else v.delete(c.id);
                          return v;
                        })
                      }
                    />
                    <span>
                      <strong>{c.name}</strong>
                      <small>
                        @{c.username} · {label(c.role)}
                      </small>
                    </span>
                  </label>
                ))}
                {choices.length < (options?.total || 0) && (
                  <button
                    type="button"
                    disabled={loading}
                    onClick={() => setOptionPage((v) => v + 1)}
                  >
                    Load more people
                  </button>
                )}
              </div>
            )}
            <p>
              {all ? options?.eligibleTotal || 0 : selected.size} participants
              selected. Maximum 500. Scheduling conflicts are checked before
              saving.
            </p>
            <p>Admission to external calls is controlled by the meeting provider.</p>
          </fieldset>
        )}
        <p className="mt-provider-note">
          Provider: Jitsi as a Service (JaaS). Microphone, camera and screen
          permissions are requested only when joining a configured call.
        </p>
        <div className="mt-actions">
          <button
            className="mt-primary"
            disabled={saving || (!meeting && (!options || loading))}
            type="submit"
          >
            {saving
              ? "Saving…"
              : meeting
                ? "Save changes"
                : type === "INSTANT"
                  ? "Create instant meeting"
                  : "Schedule meeting"}
          </button>
        </div>
      </form>
    </section>
  );
}
type Ticket = {
  waiting: boolean;
  message?: string;
  domain: string;
  scriptUrl: string;
  roomName: string;
  jwt: string;
  host: boolean;
};
type JitsiAPI = {
  addListener: (name: string, handler: () => void) => void;
  executeCommand: (name: string, ...args: unknown[]) => void;
  dispose: () => void;
};
declare global {
  interface Window {
    JitsiMeetExternalAPI?: new (
      domain: string,
      options: Record<string, unknown>,
    ) => JitsiAPI;
  }
}
let videoScript: Promise<void> | null = null;
function loadVideoScript() {
  if (window.JitsiMeetExternalAPI) return Promise.resolve();
  if (!videoScript)
    videoScript = new Promise<void>((resolve, reject) => {
      const s = document.createElement("script");
      const timer = setTimeout(() => {
        s.remove();
        videoScript = null;
        reject(
          Error("Video provider timed out. Check your connection and retry."),
        );
      }, 20000);
      s.src = "https://8x8.vc/external_api.js";
      s.async = true;
      s.onload = () => {
        clearTimeout(timer);
        resolve();
      };
      s.onerror = () => {
        clearTimeout(timer);
        s.remove();
        videoScript = null;
        reject(
          Error(
            "Video provider could not load. Check your connection and retry.",
          ),
        );
      };
      document.head.appendChild(s);
    });
  return videoScript;
}
function VideoRoom({
  id,
  meeting,
  onExit,
}: {
  id: number;
  meeting: Meeting | null;
  onExit: () => void;
}) {
  const { user } = useAuth();
  const container = useRef<HTMLDivElement>(null),
    api = useRef<JitsiAPI | null>(null),
    session = useRef("");
  const [message, setMessage] = useState("Checking your meeting invitation…"),
    [error, setError] = useState(""),
    [attempt, setAttempt] = useState(0),
    [connected, setConnected] = useState(false),
    [providerOpen, setProviderOpen] = useState(false),
    [current, setCurrent] = useState<Meeting | null>(meeting),
    [elapsed, setElapsed] = useState(0),
    [endBusy, setEndBusy] = useState(false);
  const exit = useRef(onExit);
  exit.current = onExit;
  useEffect(() => {
    let stopped = false,
      joining = false;
    setError("");
    setMessage("Checking your meeting invitation…");
    setProviderOpen(false);
    setElapsed(0);
    const leave = () => {
      if (session.current) {
        void apiRequest(`/api/meetings/${id}/presence`, "POST", {
          action: "left",
          sessionId: session.current,
        }).catch(() => {});
        session.current = "";
      }
    };
    const join = async () => {
      if (stopped || joining || api.current) return;
      joining = true;
      try {
        const ticket = await apiRequest<Ticket>(
          `/api/meetings/${id}/join`,
          "POST",
          {},
        );
        if (stopped) return;
        if (ticket.waiting) {
          setMessage(ticket.message || "Waiting for host");
          return;
        }
        if (
          ticket.domain !== "8x8.vc" ||
          ticket.scriptUrl !== "https://8x8.vc/external_api.js"
        )
          throw Error("Unsupported video configuration");
        await loadVideoScript();
        if (stopped || !container.current) return;
        const Provider = window.JitsiMeetExternalAPI;
        if (!Provider) throw Error("Video API did not initialize");
        const instance = new Provider(ticket.domain, {
          roomName: ticket.roomName,
          jwt: ticket.jwt,
          parentNode: container.current,
          width: "100%",
          height: "100%",
          userInfo: { displayName: user?.fullName || user?.username },
          configOverwrite: {
            prejoinConfig: { enabled: true },
            disableDeepLinking: true,
            toolbarButtons: [
              "microphone",
              "camera",
              "desktop",
              "chat",
              "participants-pane",
              "tileview",
              "fullscreen",
              "hangup",
              "settings",
              "raisehand",
            ],
          },
        });
        api.current = instance;
        setProviderOpen(true);
        instance.addListener("videoConferenceJoined", () => {
          if (stopped) return;
          setConnected(true);
          setMessage("Connected");
          void apiRequest<{ sessionId: string }>(
            `/api/meetings/${id}/presence`,
            "POST",
            { action: "joined" },
          )
            .then((s) => {
              if (stopped) {
                void apiRequest(`/api/meetings/${id}/presence`, "POST", {
                  action: "left",
                  sessionId: s.sessionId,
                }).catch(() => {});
              } else session.current = s.sessionId;
            })
            .catch((e) => {
              setError(e.message);
              instance.executeCommand("hangup");
            });
        });
        instance.addListener("videoConferenceLeft", () => {
          leave();
          if (!stopped) exit.current();
        });
        instance.addListener("readyToClose", () => {
          leave();
          if (!stopped) exit.current();
        });
      } catch (e) {
        if (!stopped) setError((e as Error).message);
      } finally {
        joining = false;
      }
    };
    void join();
    const wait = setInterval(() => void join(), 5000);
    const pulse = setInterval(() => {
      if (session.current)
        void apiRequest<{ closed: boolean }>(
          `/api/meetings/${id}/presence`,
          "POST",
          { action: "heartbeat", sessionId: session.current },
        )
          .then((r) => {
            if (r.closed) {
              api.current?.executeCommand("hangup");
              exit.current();
            }
          })
          .catch(() => {
            api.current?.executeCommand("hangup");
            exit.current();
          });
    }, 20000);
    const status = setInterval(() => {
      void apiRequest<Meeting>("/api/meetings/" + id)
        .then((m) => {
          setCurrent(m);
          if (["COMPLETED", "CANCELLED"].includes(m.status)) {
            api.current?.executeCommand("hangup");
            leave();
            exit.current();
          }
        })
        .catch(() => {
          api.current?.executeCommand("hangup");
          leave();
          exit.current();
        });
    }, 5000);
    const unload = () => leave();
    window.addEventListener("pagehide", unload);
    return () => {
      stopped = true;
      clearInterval(wait);
      clearInterval(pulse);
      clearInterval(status);
      window.removeEventListener("pagehide", unload);
      leave();
      api.current?.dispose();
      api.current = null;
      setConnected(false);
    };
  }, [id, attempt, user?.fullName, user?.username]);
  useEffect(() => {
    if (!connected) return;
    const t = setInterval(() => setElapsed((v) => v + 1), 1000);
    return () => clearInterval(t);
  }, [connected]);
  return (
    <section className="mt-video-shell">
      <div className="mt-video-top">
        <div>
          <h1>{meeting?.title || "Private meeting"}</h1>
          <span>
            {connected
              ? `Connected · ${Math.floor(elapsed / 60)}:${String(elapsed % 60).padStart(2, "0")}`
              : message}
          </span>
        </div>
        <div className="mt-actions">
          {current?.canManage && current.status === "ONGOING" && (
            <button
              className="mt-danger"
              disabled={endBusy}
              onClick={async () => {
                if (!confirm("End this meeting for everyone?")) return;
                setEndBusy(true);
                try {
                  await apiRequest(`/api/meetings/${id}/end`, "POST", {
                    rowVersion: current.rowVersion,
                    reason: "Host ended the video meeting",
                  });
                  api.current?.executeCommand("endConference");
                  api.current?.executeCommand("hangup");
                  exit.current();
                } catch (e) {
                  setError((e as Error).message);
                } finally {
                  setEndBusy(false);
                }
              }}
            >
              End for everyone
            </button>
          )}
          <button
            onClick={() => {
              api.current?.executeCommand("hangup");
              exit.current();
            }}
          >
            Leave meeting
          </button>
        </div>
      </div>
      {current?.canManage && (
        <div className="mt-host-panel">
          {current.status === "SCHEDULED" && (
            <button
              disabled={!current.videoConfigured || endBusy}
              onClick={async () => {
                setEndBusy(true);
                try {
                  const m = await apiRequest<Meeting>(
                    `/api/meetings/${id}/start`,
                    "POST",
                    {
                      rowVersion: current.rowVersion,
                      reason: "Host started the private meeting",
                    },
                  );
                  setCurrent(m);
                  setAttempt((v) => v + 1);
                } catch (e) {
                  setError((e as Error).message);
                } finally {
                  setEndBusy(false);
                }
              }}
            >
              Start meeting
            </button>
          )}
          {current.participants
            ?.filter((p) => p.admission === "WAITING")
            .map((p) => (
              <button
                key={p.id}
                onClick={async () => {
                  try {
                    setCurrent(
                      await apiRequest<Meeting>(
                        `/api/meetings/${id}/admit/${p.id}`,
                        "POST",
                        {},
                      ),
                    );
                  } catch (e) {
                    setError((e as Error).message);
                  }
                }}
              >
                Admit {p.name}
              </button>
            ))}
        </div>
      )}
      {error ? (
        <div className="mt-video-message" role="alert">
          <h2>Unable to connect</h2>
          <p>{error}</p>
          <button onClick={() => setAttempt((v) => v + 1)}>
            Retry connection
          </button>
        </div>
      ) : (
        !connected &&
        !providerOpen && (
          <div className="mt-video-message" role="status">
            <Video size={40} />
            <h2>{message}</h2>
            <p>
              Only invited, authorized users can enter. Keep this page open;
              access is checked automatically.
            </p>
            <LoaderCircle className="mt-spin" size={22} />
          </div>
        )
      )}
      <div className="mt-video-frame" ref={container} />
    </section>
  );
}
