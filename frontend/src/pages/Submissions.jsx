import { useEffect, useState } from "react";
import {
  ArrowUpDown,
  ChevronLeft,
  ChevronRight,
  ExternalLink,
  Files,
  LoaderCircle,
  Search,
} from "lucide-react";
import { Link, useSearchParams } from "react-router-dom";
import { api, errorMessage } from "../api/client";
import { useAuth } from "../context/AuthContext";
import { PlatformMark, platforms } from "../components/PlatformCard";
import TestSubmissionForm from "../components/TestSubmissionForm";

const statuses = {
  ACCEPTED: "Accepted",
  WRONG_ANSWER: "Wrong answer",
  TIME_LIMIT: "Time limit",
  RUNTIME_ERROR: "Runtime error",
  COMPILE_ERROR: "Compile error",
  OTHER: "Other",
};
const difficulty = { EASY: "Easy", MEDIUM: "Medium", HARD: "Hard" };
const platformNames = Object.fromEntries(
  Object.entries(platforms).map(([k, [name]]) => [k, name]),
);
const initial = {
  search: "",
  platform: "",
  status: "",
  difficulty: "",
  language: "",
  topic: "",
  from: "",
  to: "",
  sort: "date",
  direction: "desc",
  page: 0,
  size: 20,
};
function SelectFilter({ label, value, options, onChange }) {
  return (
    <label className="field">
      {label}
      <select
        aria-label={label}
        value={value}
        onChange={(e) => onChange(e.target.value)}
      >
        <option value="">All</option>
        {Object.entries(options).map(([k, v]) => (
          <option key={k} value={k}>
            {v}
          </option>
        ))}
      </select>
    </label>
  );
}
export default function Submissions() {
  const { user } = useAuth();
  const [urlParams] = useSearchParams();
  const [params, setParams] = useState(() => ({...initial,
    platform: Object.hasOwn(platforms, urlParams.get('platform')) ? urlParams.get('platform') : '',
    status: Object.hasOwn(statuses, urlParams.get('status')) ? urlParams.get('status') : ''}));
  const [data, setData] = useState(null);
  const [options, setOptions] = useState({ languages: [], topics: [] });
  const [error, setError] = useState("");
  const [optionsError, setOptionsError] = useState("");
  const [refresh, setRefresh] = useState(0);
  useEffect(() => {
    const ctrl = new AbortController();
    setOptionsError("");
    api
      .get("/submissions/filter-options", { signal: ctrl.signal })
      .then((r) => setOptions(r.data))
      .catch((e) => {
        if (!ctrl.signal.aborted) setOptionsError(errorMessage(e));
      });
    return () => ctrl.abort();
  }, [refresh]);
  useEffect(() => {
    const ctrl = new AbortController();
    setData(null);
    setError("");
    const values = Object.fromEntries(
      Object.entries(params).filter(([, v]) => v !== ""),
    );
    api
      .get("/submissions", { params: values, signal: ctrl.signal })
      .then((r) => setData(r.data))
      .catch((e) => {
        if (!ctrl.signal.aborted) setError(errorMessage(e));
      });
    return () => ctrl.abort();
  }, [params, refresh]);
  function change(key, value) {
    setParams((old) => ({ ...old, page: 0, [key]: value }));
  }
  function sort(key) {
    setParams((old) => ({
      ...old,
      page: 0,
      sort: key,
      direction: old.sort === key && old.direction === "asc" ? "desc" : "asc",
    }));
  }
  function sortHeader(label, key) {
    return (
      <th
        scope="col"
        aria-sort={
          params.sort === key
            ? params.direction === "asc"
              ? "ascending"
              : "descending"
            : "none"
        }
      >
        <button onClick={() => sort(key)}>
          {label}
          <ArrowUpDown size={13} />
        </button>
      </th>
    );
  }
  const filterTypes = Object.entries({
    platform: platformNames,
    status: statuses,
    difficulty,
    language: Object.fromEntries(options.languages.map((x) => [x, x])),
    topic: Object.fromEntries(options.topics.map((x) => [x, x])),
  });
  const filtered = [
    "search",
    "platform",
    "status",
    "difficulty",
    "language",
    "topic",
    "from",
    "to",
  ].some((k) => Boolean(params[k]));
  const retry = () => setRefresh((n) => n + 1);
  const formatDate = new Intl.DateTimeFormat(undefined, {
    dateStyle: "medium",
    timeStyle: "short",
    timeZone: user.timezone,
  });
  return (
    <>
      <header className="platform-heading">
        <div>
          <h1>📝 Submissions</h1>
          <p className="subtitle">
            Review your attempts across coding platforms.
          </p>
        </div>
      </header>
      {import.meta.env.DEV &&
        import.meta.env.VITE_ENABLE_TEST_SUBMISSIONS === "true" && (
          <TestSubmissionForm
            statuses={statuses}
            onSaved={() => {
              setParams(initial);
              retry();
            }}
          />
        )}
      <section
        className="panel submission-panel"
        aria-label="Submission history"
      >
        <div className="submission-controls">
          <label className="submission-search">
            <Search size={17} />
            <input
              aria-label="Search problems"
              placeholder="Search problems"
              value={params.search}
              onChange={(e) => change("search", e.target.value)}
            />
          </label>
          <div className="submission-filters">
            {filterTypes.map(([k, opts]) => (
              <SelectFilter
                key={k}
                label={k[0].toUpperCase() + k.slice(1)}
                value={params[k]}
                options={opts}
                onChange={(v) => change(k, v)}
              />
            ))}
            {["from", "to"].map((k) => (
              <label key={k} className="field">
                {k === "from" ? "From" : "To"}
                <input
                  type="date"
                  value={params[k]}
                  onChange={(e) => change(k, e.target.value)}
                />
              </label>
            ))}
          </div>
          {filtered && (
            <button
              className="clear-filters"
              onClick={() => setParams(initial)}
            >
              Clear filters
            </button>
          )}
        </div>
        {error || optionsError ? (
          <div className="history-empty" role="alert">
            {error || optionsError}
            <button className="secondary" onClick={retry}>
              Try again
            </button>
          </div>
        ) : !data ? (
          <div className="history-empty" role="status">
            <LoaderCircle className="animate-spin" />
            Loading submissions…
          </div>
        ) : (
          <>
            <div className="history-scroll">
              <table className="history-table">
                <thead>
                  <tr>
                    {sortHeader("Platform", "platform")}
                    {sortHeader("Problem", "problem")}
                    <th>Difficulty</th>
                    <th>Language</th>
                    <th>Status</th>
                    <th>Note</th>
                    {sortHeader("Date", "date")}
                    <th>GitHub status</th>
                    <th>Commit</th>
                  </tr>
                </thead>
                <tbody>
                  {data.items.map((s) => (
                    <tr key={s.id}>
                      <td>
                        <span className="history-platform">
                          <PlatformMark platform={s.platform} />
                          {platformNames[s.platform]}
                        </span>
                      </td>
                      <td>
                        <a href={s.problemUrl} target="_blank" rel="noreferrer">
                          {s.title} <ExternalLink size={12} />
                        </a>
                      </td>
                      <td>
                        <span
                          className={
                            "difficulty-label metric-" +
                            (s.difficulty || "").toLowerCase()
                          }
                        >
                          {difficulty[s.difficulty] || "—"}
                        </span>
                      </td>
                      <td>{s.language}</td>
                      <td>
                        <span
                          className={
                            "history-verdict " +
                            (s.status === "ACCEPTED" ? "accepted" : "")
                          }
                        >
                          {statuses[s.status]}
                        </span>
                      </td>
                      <td className="history-note">{s.approachNote || "—"}</td>
                      <td>
                        <time dateTime={s.submittedAt}>
                          {formatDate.format(new Date(s.submittedAt))}
                        </time>
                      </td>
                      <td>{s.syncStatus || "—"}</td>
                      <td>{s.commitUrl ? <a href={s.commitUrl} target="_blank" rel="noreferrer">View <ExternalLink size={12}/></a> : "—"}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {!data.items.length && (
              <div className="history-empty">
                <Files size={28} />
                <h2>
                  {filtered ? "No matching submissions" : "No submissions yet"}
                </h2>
                {filtered ? (
                  <button onClick={() => setParams(initial)}>
                    Clear search and filters
                  </button>
                ) : (
                  <Link to="/platforms">Manage connected platforms</Link>
                )}
              </div>
            )}
            <div className="history-pager">
              <span>
                {data.totalItems}{" "}
                {data.totalItems === 1 ? "submission" : "submissions"}
              </span>
              <label>
                Rows{" "}
                <select
                  value={params.size}
                  onChange={(e) => change("size", Number(e.target.value))}
                >
                  {[10, 20, 50].map((n) => (
                    <option key={n}>{n}</option>
                  ))}
                </select>
              </label>
              <button
                aria-label="Previous page"
                disabled={!params.page}
                onClick={() => change("page", params.page - 1)}
              >
                <ChevronLeft size={17} />
              </button>
              <span>
                Page {data.page + 1} of {Math.max(1, data.totalPages)}
              </span>
              <button
                aria-label="Next page"
                disabled={params.page + 1 >= data.totalPages}
                onClick={() => change("page", params.page + 1)}
              >
                <ChevronRight size={17} />
              </button>
            </div>
          </>
        )}
      </section>
    </>
  );
}
