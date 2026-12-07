import { useEffect, useRef, useState } from "react";
import { Plus, Copy, X, LoaderCircle } from "lucide-react";
import { api, errorMessage } from "../api/client";
import { Field, Submit, notify } from "../components/UI";
import PlatformCard, {
  platforms,
  PlatformMark,
} from "../components/PlatformCard";

function Modal({ title, children, onClose, busy }) {
  const ref = useRef(null);
  useEffect(() => {
    const dialog = ref.current;
    dialog.showModal();
    return () => dialog.close();
  }, []);
  return (
    <dialog
      ref={ref}
      className="platform-modal"
      aria-labelledby="platform-dialog-title"
      onCancel={(e) => {
        e.preventDefault();
        if (!busy) onClose();
      }}
    >
      <div className="modal-head">
        <h2 id="platform-dialog-title">{title}</h2>
        <button
          className="icon-btn"
          disabled={busy}
          onClick={onClose}
          aria-label="Close dialog"
        >
          <X size={18} />
        </button>
      </div>
      {children}
    </dialog>
  );
}
export default function MyPlatforms() {
  const [accounts, setAccounts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState("");
  const [reload, setReload] = useState(0);
  const [dialog, setDialog] = useState(null);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState("");
  const [copied, setCopied] = useState(false);
  const [selected, setSelected] = useState("");
  const [badgeProgress, setBadgeProgress] = useState(null);
  const [challengeHistory, setChallengeHistory] = useState(null);
  const available = Object.keys(platforms).filter(
    (p) => !accounts.some((a) => a.platform === p),
  );
  useEffect(() => {
    let current = true;
    setLoading(true);
    setLoadError("");
    api
      .get("/platforms")
      .then(({ data }) => {
        if (current) setAccounts(data.map(a => a.platform === "HACKERRANK" ? {...a, hackerLoading: true} : a));
        const hacker = data.find(a => a.platform === "HACKERRANK");
        if (hacker) Promise.allSettled([
          api.get("/analytics/dashboard", {params:{platform:"HACKERRANK"}}),
          hacker.verificationStatus === "VERIFIED" ? api.get("/platforms/" + hacker.id + "/hackerrank-challenges") : Promise.reject(new Error("Not verified")),
          hacker.verificationStatus === "VERIFIED" ? api.get("/platforms/" + hacker.id + "/hackerrank-badges") : Promise.reject(new Error("Not verified")),
        ]).then(([tracked, history, badges]) => {
          if (!current) return;
          setAccounts(list => list.map(a => a.id !== hacker.id ? a : {...a,
            trackedTotal: tracked.status === "fulfilled" ? tracked.value.data.totalProblems : null,
            publicHistoryTotal: history.status === "fulfilled" ? history.value.data.distinctChallenges : null,
            hackerBadges: badges.status === "fulfilled" ? badges.value.data : null,
            hackerLoading: false,
          }));
        });
      })
      .catch((e) => {
        if (current) setLoadError(errorMessage(e));
      })
      .finally(() => {
        if (current) setLoading(false);
      });
    return () => {
      current = false;
    };
  }, [reload]);
  function edit(type, account) {
    setCopied(false);
    setMessage("");
    if (type === "connect") setSelected(available[0]);
    setDialog({ type, account });
  }
  async function run(fn) {
    setBusy(true);
    setMessage("");
    try {
      await fn();
    } catch (e) {
      const text = errorMessage(e);
      setMessage(text);
      notify(text, true);
    } finally {
      setBusy(false);
    }
  }
  function update(data) {
    setAccounts((list) => list.map((a) => (a.id === data.id ? data : a)));
  }
  function connect(e) {
    e.preventDefault();
    const username = new FormData(e.currentTarget).get("username").trim();
    run(async () => {
      const { data } = await api.post("/platforms/connect", {
        platform: selected,
        username,
      });
      setAccounts((list) => [...list, data]);
      edit("verify", data);
    });
  }
  function action(type, account) {
    if (type === "badges") {
      setBadgeProgress(null);
      setChallengeHistory(null);
      edit("badges", account);
      run(async () => {
        const [badges, history] = await Promise.allSettled([
          api.get("/platforms/" + account.id + "/hackerrank-badges"),
          api.get("/platforms/" + account.id + "/hackerrank-challenges"),
        ]);
        setChallengeHistory(history.status === "fulfilled" ? history.value.data : false);
        if (badges.status === "rejected") throw badges.reason;
        setBadgeProgress(badges.value.data);
      });
      return;
    }
    if (type === "import") {
      run(async () => {
        const { data } = await api.post(
          "/platforms/" + account.id + "/import-submissions",
        );
        notify(
          `Imported ${data.imported} · Already saved ${data.duplicates} · Skipped ${data.skipped}${data.truncated ? ' · Import limited to the newest 10,000 submissions' : ''}`,
        );
      });
      return;
    }
    if (type !== "sync") {
      edit(type, account);
      return;
    }
    run(async () => {
      const { data } = await api.post("/platforms/" + account.id + "/sync");
      update(data);
      notify(
        data.lastError || "Platform statistics updated.",
        !!data.lastError,
      );
    });
  }
  function verify() {
    run(async () => {
      const { data } = await api.post(
        "/platforms/" + dialog.account.id + "/verify",
      );
      update(data);
      if (data.verificationStatus === "VERIFIED") {
        setDialog(null);
        setReload(n => n + 1);
        notify("Platform ownership verified.");
      } else
        setMessage(
          "Code not found. Save it on your public profile and try again.",
        );
    });
  }
  function disconnect() {
    run(async () => {
      const id = dialog.account.id;
      await api.delete("/platforms/" + id);
      setAccounts((list) => list.filter((a) => a.id !== id));
      setDialog(null);
      notify("Platform disconnected.");
    });
  }
  const account = dialog?.account;
  const supported =
    account && ["CODEFORCES", "LEETCODE", "CODECHEF", "GFG", "HACKERRANK"].includes(account.platform);
  const close = () => {
    setDialog(null);
    setMessage("");
  };
  return (
    <>
      <header className="platform-heading">
        <div>
          <h1>🔗 Connected platforms</h1>
          <p className="subtitle">
            Manage your coding accounts and import their public statistics.
          </p>
        </div>
        <button
          className="primary"
          disabled={loading || !!loadError || !available.length || busy}
          onClick={() => edit("connect")}
        >
          <Plus size={17} />
          Connect platform
        </button>
      </header>
      {loading ? (
        <div className="empty" role="status">
          <LoaderCircle className="animate-spin" />
          Loading platforms…
        </div>
      ) : loadError ? (
        <div className="empty" role="alert">
          <p>{loadError}</p>
          <button className="secondary" onClick={() => setReload((n) => n + 1)}>
            Try again
          </button>
        </div>
      ) : !accounts.length ? (
        <section className="empty platform-empty">
          <div className="mark-stack">
            {Object.keys(platforms).map((p) => (
              <PlatformMark key={p} platform={p} />
            ))}
          </div>
          <h2>No platforms connected</h2>
          <p>Connect your first coding account to see it here.</p>
        </section>
      ) : (
        <div className="platform-list">
          {accounts.map((a) => (
            <PlatformCard
              key={a.id}
              account={a}
              busy={busy}
              onAction={action}
            />
          ))}
          <small className="metric-legend">— Not available</small>
        </div>
      )}
      {dialog?.type === "connect" && (
        <Modal title="Connect platform" onClose={close} busy={busy}>
          <form onSubmit={connect}>
            <div className="field">
              <label htmlFor="platform-choice">Platform</label>
              <select
                id="platform-choice"
                value={selected}
                onChange={(e) => setSelected(e.target.value)}
              >
                {available.map((p) => (
                  <option key={p} value={p}>
                    {platforms[p][0]}
                  </option>
                ))}
              </select>
            </div>
            <Field
              name="username"
              label="Platform username"
              autoComplete="off"
              maxLength={100}
              required
            />
            {message && (
              <p role="alert" className="error">
                {message}
              </p>
            )}
            <Submit busy={busy}>Connect account</Submit>
          </form>
        </Modal>
      )}
      {dialog?.type === "badges" && (
        <Modal title="HackerRank badge progress" onClose={close} busy={busy}>
          {!busy && challengeHistory && <p>Public challenge history: <strong>{challengeHistory.distinctChallenges}</strong> distinct challenges. HackerRank may omit activity from its public history, so this is not a guaranteed overall solved total.</p>}
          {!busy && challengeHistory === false && <p>Public challenge history is unavailable right now.</p>}
          <p>HackerRank reports solved challenges for each badge. Badge counts may overlap and do not represent an overall solved total.</p>
          {busy ? <p role="status">Loading badge progress…</p> : message ? <p role="alert">{message}</p> : badgeProgress?.length ? (
            <ul>{badgeProgress.map((item, index) => <li key={item.badge + index}>{item.badge}: {item.solved} solved</li>)}</ul>
          ) : <p>No badge progress is available.</p>}
          <div className="modal-footer"><button className="secondary" disabled={busy} onClick={close}>Close</button></div>
        </Modal>
      )}
      {dialog?.type === "verify" && (
        <Modal
          title={supported ? "Verify ownership" : "Platform connected"}
          onClose={close}
          busy={busy}
        >
          <div className="dialog-account">
            <PlatformMark platform={account.platform} />
            <div>
              <b>{platforms[account.platform][0]}</b>
              <p>{account.platformUsername}</p>
            </div>
          </div>
          <p>{account.instructions}</p>
          {supported && (
            <>
              <div className="verification-code">
                <code>{account.verificationCode}</code>
                <button
                  className="icon-btn"
                  aria-label="Copy verification code"
                  onClick={async () => {
                    try {
                      await navigator.clipboard.writeText(
                        account.verificationCode,
                      );
                      setCopied(true);
                    } catch {
                      setMessage("Select and copy the verification code.");
                    }
                  }}
                >
                  {copied ? (
                    <span role="status">Copied</span>
                  ) : (
                    <Copy size={16} />
                  )}
                </button>
              </div>
              <a href={account.profileUrl} target="_blank" rel="noreferrer">
                Open platform profile ↗
              </a>
            </>
          )}
          {message && (
            <p role="status" className="error">
              {message}
            </p>
          )}
          <div className="modal-footer">
            <button className="secondary" disabled={busy} onClick={close}>
              {supported ? "Close" : "Done"}
            </button>
            {supported && (
              <button className="primary" disabled={busy} onClick={verify}>
                {busy ? "Checking…" : "Verify now"}
              </button>
            )}
          </div>
        </Modal>
      )}
      {dialog?.type === "disconnect" && (
        <Modal
          title={"Disconnect " + platforms[account.platform][0] + "?"}
          onClose={close}
          busy={busy}
        >
          <p>
            This removes {account.platformUsername} and its imported statistics
            from CodeOrbit.
          </p>
          {message && (
            <p role="alert" className="error">
              {message}
            </p>
          )}
          <div className="modal-footer">
            <button className="secondary" disabled={busy} onClick={close}>
              Cancel
            </button>
            <button className="primary" disabled={busy} onClick={disconnect}>
              Disconnect
            </button>
          </div>
        </Modal>
      )}
    </>
  );
}
