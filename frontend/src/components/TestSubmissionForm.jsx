import { useState } from "react";
import { api, errorMessage } from "../api/client";
import { Field, Submit, notify } from "./UI";
import { platforms } from "./PlatformCard";

export default function TestSubmissionForm({ statuses, onSaved }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function submit(e) {
    e.preventDefault();
    const form = e.currentTarget;
    const data = Object.fromEntries(new FormData(form));
    data.topics = data.topics
      .split(",")
      .map((t) => t.trim())
      .filter(Boolean);
    data.difficulty = data.difficulty || null;
    setBusy(true);
    setError("");
    try {
      const result = await api.post("/submissions", data);
      notify(
        result.data.duplicate
          ? "Submission already recorded."
          : "Test submission saved.",
      );
      onSaved();
      form.reset();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <details className="test-submission panel">
      <summary>Add test submission · DEV ONLY</summary>
      <form onSubmit={submit}>
        <div className="form-grid">
          <label className="field">
            Platform
            <select name="platform">
              {Object.entries(platforms).map(([p, [label]]) => (
                <option key={p} value={p}>
                  {label}
                </option>
              ))}
            </select>
          </label>
          <Field
            name="platformProblemId"
            label="Platform problem ID"
            required
          />
          <Field name="title" label="Problem title" required />
          <Field name="problemUrl" label="Problem URL" type="url" required />
          <Field
            name="externalSubmissionId"
            label="External submission ID"
            required
          />
          <Field name="language" label="Language" required />
          <label className="field">
            Difficulty
            <select name="difficulty">
              <option value="">Unavailable</option>
              {["EASY", "MEDIUM", "HARD"].map((d) => (
                <option key={d}>{d}</option>
              ))}
            </select>
          </label>
          <label className="field">
            Verdict
            <select name="status">
              {Object.entries(statuses).map(([k, v]) => (
                <option key={k} value={k}>
                  {v}
                </option>
              ))}
            </select>
          </label>
          <Field name="topics" label="Topics (comma-separated)" />
          <Field name="approachNote" label="Approach note" />
          <label className="field wide">
            Source code
            <textarea required name="sourceCode" />
          </label>
        </div>
        {error && (
          <p role="alert" className="error">
            {error}
          </p>
        )}
        <Submit busy={busy}>Save test submission</Submit>
      </form>
    </details>
  );
}
