import {
  ChevronDown,
  PanelLeftClose,
  UserRound,
  ArrowUpRight,
} from "lucide-react";
import type { FocusEvent, KeyboardEvent, MouseEvent } from "react";
import "./WorkspaceChrome.css";

/** Native disclosure state only; this component does not fetch or update account data. */
export function AccountMenu({
  name,
  username,
  role,
  college,
  compact = false,
  onViewProfile,
}: {
  name?: string | null;
  username?: string | null;
  role?: string | null;
  college?: string | null;
  compact?: boolean;
  onViewProfile?: () => void;
}) {
  const displayName = name || username || "Account";
  const initials = displayName
    .split(/\s+/)
    .slice(0, 2)
    .map((s) => s[0])
    .join("")
    .toUpperCase();
  function closeOnEscape(e: KeyboardEvent<HTMLDetailsElement>) {
    if (e.key === "Escape") {
      e.currentTarget.removeAttribute("open");
      e.currentTarget.querySelector("summary")?.focus();
    }
  }
  function closeOnBlur(e: FocusEvent<HTMLDetailsElement>) {
    if (!e.currentTarget.contains(e.relatedTarget as Node | null))
      e.currentTarget.removeAttribute("open");
  }
  function closeOnAction(e: MouseEvent<HTMLDetailsElement>) {
    if ((e.target as HTMLElement).closest("button,a"))
      e.currentTarget.removeAttribute("open");
  }
  return (
    <details
      className={`enterprise-account-menu ${compact ? "is-compact" : ""}`}
      onKeyDown={closeOnEscape}
      onBlurCapture={closeOnBlur}
      onClickCapture={closeOnAction}
    >
      <summary
        aria-label="Account menu"
        title="Account information and profile"
      >
        <i className="enterprise-avatar" aria-hidden="true">
          {initials}
        </i>
        {!compact && (
          <span className="enterprise-account-label">
            <strong>{displayName}</strong>
            <small>@{username}</small>
          </span>
        )}
        <ChevronDown size={15} aria-hidden="true" />
      </summary>
      <div className="enterprise-account-panel">
        <div className="enterprise-account-panel-title">
          <UserRound size={19} aria-hidden="true" />
          <strong>Your account</strong>
        </div>
        <dl>
          <div>
            <dt>Name</dt>
            <dd>{displayName}</dd>
          </div>
          <div>
            <dt>Username</dt>
            <dd>@{username}</dd>
          </div>
          {role && (
            <div>
              <dt>Workspace</dt>
              <dd>{role.replace(/^ROLE_/, "").replaceAll("_", " ")}</dd>
            </div>
          )}
          {college && (
            <div>
              <dt>College</dt>
              <dd>{college}</dd>
            </div>
          )}
        </dl>
        {onViewProfile && (
          <button type="button" onClick={onViewProfile}>
            View profile <ArrowUpRight size={15} aria-hidden="true" />
          </button>
        )}
      </div>
    </details>
  );
}

/** Browser-owned presentation preference, without changing React or persisted state. */
export function SidebarMode() {
  return (
    <label className="enterprise-sidebar-mode" title="Use compact navigation">
      <input type="checkbox" aria-label="Compact navigation" />
      <PanelLeftClose size={18} aria-hidden="true" />
      <span>Compact navigation</span>
    </label>
  );
}
