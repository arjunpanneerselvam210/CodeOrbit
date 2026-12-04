import { useState, useRef, useEffect } from "react";
import {
  Code2,
  Braces,
  ChefHat,
  ChartNoAxesColumnIncreasing,
  Hexagon,
  Ellipsis,
  ExternalLink,
  ShieldCheck,
  RefreshCw,
  Download,
  Unlink,
} from "lucide-react";

export const platforms = {
  LEETCODE: ["LeetCode", Code2],
  GFG: ["GeeksforGeeks", Braces],
  CODECHEF: ["CodeChef", ChefHat],
  CODEFORCES: ["Codeforces", ChartNoAxesColumnIncreasing],
  HACKERRANK: ["HackerRank", Hexagon],
};
export function PlatformMark({ platform }) {
  const Icon = platforms[platform][1];
  return (
    <span aria-hidden="true" className={"platform-mark " + platform}>
      <Icon size={23} />
    </span>
  );
}
function relativeTime(date) {
  if (!date) return "Never";
  const minutes = Math.max(
    0,
    Math.floor((Date.now() - Date.parse(date)) / 60000),
  );
  if (!minutes) return "Just now";
  const formatter = new Intl.RelativeTimeFormat("en");
  if (minutes < 60) return formatter.format(-minutes, "minute");
  if (minutes < 1440)
    return formatter.format(-Math.floor(minutes / 60), "hour");
  return formatter.format(-Math.floor(minutes / 1440), "day");
}
export default function PlatformCard({ account: a, onAction, busy }) {
  const [open, setOpen] = useState(false);
  const menu = useRef(null);
  useEffect(() => {
    if (!open) return;
    const close = (e) => {
      if (!menu.current?.contains(e.target)) setOpen(false);
    };
    document.addEventListener("pointerdown", close);
    return () => document.removeEventListener("pointerdown", close);
  }, [open]);
  const metrics = [
    ["Total", a.importedTotal],
    ["Easy", a.importedEasy],
    ["Medium", a.importedMedium],
    ["Hard", a.importedHard],
    ["Attempted", a.importedAttempted],
  ];
  const canSync = ["LEETCODE", "CODEFORCES", "GFG"].includes(a.platform);
  const canVerify = ["LEETCODE", "CODEFORCES", "GFG", "HACKERRANK"].includes(a.platform);
  const status =
    a.connectionStatus === "ERROR"
      ? "Error"
      : a.verificationStatus === "VERIFIED"
        ? "Connected"
        : "Not verified";
  function action(type) {
    setOpen(false);
    onAction(type, a);
  }
  return (
    <article className="platform-row">
      <div className="platform-id">
        <PlatformMark platform={a.platform} />
        <div>
          <h2>{platforms[a.platform][0]}</h2>
          <a href={a.profileUrl} target="_blank" rel="noreferrer">
            {a.platformUsername}
            <ExternalLink size={12} />
          </a>
        </div>
      </div>
      <dl className="platform-metrics" aria-label="Imported problem counts">
        {metrics.map(([label, value]) => (
          <div key={label}>
            <dt>{label}</dt>
            <dd className={"metric-" + label.toLowerCase()}>
              {value ?? (
                <abbr
                  title="This platform does not provide this data."
                  aria-label="Not available"
                >
                  —
                </abbr>
              )}
            </dd>
          </div>
        ))}
      </dl>
      <div className="last-sync">
        <small>Last synced</small>
        <span title={a.lastSyncedAt || undefined}>
          {relativeTime(a.lastSyncedAt)}
        </span>
      </div>
      <span className={"platform-status " + status.split(" ")[0].toLowerCase()}>
        {status}
      </span>
      <div
        className="platform-actions"
        ref={menu}
        onKeyDown={(e) => {
          if (e.key === "Escape") {
            setOpen(false);
            menu.current.querySelector("button").focus();
          }
        }}
      >
        <button
          className="icon-btn"
          aria-label={"Actions for " + platforms[a.platform][0]}
          disabled={busy}
          aria-expanded={open}
          onClick={() => setOpen(!open)}
        >
          <Ellipsis size={19} />
        </button>
        {open && (
          <div className="account-menu">
            {canSync && (
              <button onClick={() => action("sync")}>
                <RefreshCw size={15} />
                Sync now
              </button>
            )}
            {a.platform === "CODEFORCES" && (
              <button onClick={() => action("import")}>
                <Download size={15} />
                Import submissions
              </button>
            )}
            {a.platform === "HACKERRANK" && (
              <button onClick={() => action("badges")}>View badge progress</button>
            )}
            {canVerify && (
              <button onClick={() => action("verify")}>
                <ShieldCheck size={15} />
                Verify
              </button>
            )}
            <button onClick={() => action("disconnect")}>
              <Unlink size={15} />
              Disconnect
            </button>
          </div>
        )}
      </div>
      {a.lastError && (
        <p className="platform-row-error" role="status">
          {a.lastError}
        </p>
      )}
      {a.platform === "CODECHEF" && <p className="subtitle">CodeChef integration is retired. Existing history is preserved.</p>}
      {a.profileSolvedTotal != null && <p className="subtitle">Profile total: {a.profileSolvedTotal} solved (includes activity shown on Codeforces; public API total is listed above).</p>}
    </article>
  );
}
