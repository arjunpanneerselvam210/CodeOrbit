import { useEffect, useState } from "react";
import ReminderSettings from "../components/ReminderSettings";
import PrivacySettings from "../components/PrivacySettings";
import { Camera, LockKeyhole, Pencil } from "lucide-react";
import { useAuth } from "../context/AuthContext";
import { api, errorMessage } from "../api/client";
import { Avatar, Field, Submit, notify } from "../components/UI";

const fields = [
  ["fullName", "Full name", 100],
  ["username", "Username", 20],
  ["email", "Email address", 254],
  ["timezone", "Timezone", 100],
  ["githubUrl", "GitHub URL", 255],
  ["linkedinUrl", "LinkedIn URL", 255],
];
export default function Settings() {
  const { user, updateUser, logout } = useAuth();
  const [busy, setBusy] = useState("");
  const [editing, setEditing] = useState(false);
  const [errors, setErrors] = useState({});
  const [savedTimezone, setSavedTimezone] = useState(user.timezone || "UTC");
  const [form, setForm] = useState(() =>
    Object.fromEntries(
      [...fields.map((f) => f[0]), "bio"].map((k) => [k, user[k] || ""]),
    ),
  );
  const [zones] = useState(() => [
    "UTC",
    ...(Intl.supportedValuesOf?.("timeZone") || []),
  ]);
  useEffect(() => {
    document.title = "My profile · CodeOrbit";
  }, []);
  async function action(kind, fn) {
    setErrors({});
    setBusy(kind);
    try {
      await fn();
    } catch (error) {
      const text = errorMessage(error);
      const messages = Object.fromEntries(
        text
          .split("; ")
          .filter((x) => x.includes(": "))
          .map((x) => x.split(": ")),
      );
      setErrors(messages);
      notify(text, true);
    } finally {
      setBusy("");
    }
  }
  function save(e) {
    e.preventDefault();
    action("profile", async () => {
      const { data } = await api.put("/users/me", form);
      updateUser(data);
      setSavedTimezone(data.timezone);
      setForm(Object.fromEntries([...fields.map((f) => f[0]), "bio"].map((k) => [k, data[k] || ""])));
      setEditing(false);
      notify("Profile saved.");
    });
  }
  function upload(e) {
    const file = e.target.files[0];
    e.target.value = "";
    if (!file) return;
    if (file.size > 2 * 1024 * 1024) {
      notify("Choose an image up to 2 MB.", true);
      return;
    }
    const body = new FormData();
    body.append("file", file);
    action("avatar", async () => {
      const { data } = await api.post("/users/me/avatar", body);
      updateUser(data);
      notify("Avatar updated.");
    });
  }
  function password(e) {
    e.preventDefault();
    const data = Object.fromEntries(new FormData(e.currentTarget));
    if (data.newPassword !== data.confirmPassword) {
      setErrors({ confirmPassword: "Passwords must match." });
      return;
    }
    action("password", async () => {
      await api.put("/users/me/password", {
        currentPassword: data.currentPassword,
        newPassword: data.newPassword,
      });
      logout();
      notify("Password changed. Sign in again.");
    });
  }
  return (
    <>
      <h1>⚙️ My profile</h1>
      <p className="subtitle">Manage your profile and account details.</p>
      <section className="profile-banner">
        <div className="banner-rings" />
        <div className="profile-identity">
          <Avatar user={user} />
          <div>
            <h2>{user.fullName}</h2>
            <p>@{user.username}</p>
          </div>
        </div>
        <label className="upload">
          <Camera size={16} />
          {busy === "avatar" ? "Uploading…" : "Change avatar"}
          <input
            aria-label="Upload avatar"
            type="file"
            accept="image/jpeg,image/png,image/webp"
            disabled={!!busy}
            onChange={upload}
          />
        </label>
      </section>
      <div className="settings-grid">
        <section className="panel">
          <div className="section-heading profile-details-heading">
            <h2>Profile details</h2>
            {!editing && <button type="button" className="secondary profile-edit-button" onClick={() => { setErrors({}); setEditing(true); }}><Pencil size={15} /> Edit</button>}
          </div>
          {!editing ? <dl className="profile-details-display">
            {fields.map(([key, label]) => <div key={key}><dt>{label}</dt><dd>{user[key] || 'Not provided'}</dd></div>)}
            <div className="wide"><dt>Bio</dt><dd>{user.bio || 'Not provided'}</dd></div>
          </dl> :
          <form onSubmit={save}>
            <div className="form-grid">
              {fields.map(([key, label, max]) => (
                key === "timezone" ? <div className="field" key={key}>
                  <label htmlFor="timezone">Timezone</label>
                  <select id="timezone" required value={form.timezone} onChange={(e) => setForm({ ...form, timezone: e.target.value })}>
                    {[...new Set([form.timezone, ...zones])].filter(Boolean).map(zone => <option key={zone} value={zone}>{zone}</option>)}
                  </select>
                  {errors.timezone && <span role="alert">{errors.timezone}</span>}
                </div> : <Field
                  key={key}
                  label={label}
                  name={key}
                  type={
                    key === "email"
                      ? "email"
                      : key.endsWith("Url")
                        ? "url"
                        : "text"
                  }
                  value={form[key]}
                  maxLength={max}
                  error={errors[key]}
                  required={[
                    "username",
                    "fullName",
                    "email",
                    "timezone",
                  ].includes(key)}
                  list={key === "timezone" ? "timezones" : undefined}
                  onChange={(e) => setForm({ ...form, [key]: e.target.value })}
                />
              ))}
              <div className="field wide">
                <label htmlFor="bio">Bio</label>
                <textarea
                  id="bio"
                  maxLength={1000}
                  value={form.bio}
                  onChange={(e) => setForm({ ...form, bio: e.target.value })}
                />
              </div>
            </div>
            <div className="profile-edit-actions"><Submit busy={!!busy}>Save changes</Submit><button type="button" className="secondary" disabled={!!busy} onClick={() => { setForm(Object.fromEntries([...fields.map((f) => f[0]), "bio"].map((k) => [k, user[k] || ""]))); setErrors({}); setEditing(false); }}>Cancel</button></div>
          </form>}
        </section>
        <section className="panel">
          <h2>
            <LockKeyhole size={18} />
            Change password
          </h2>
          <form onSubmit={password}>
            {[
              ["currentPassword", "Current password"],
              ["newPassword", "New password"],
              ["confirmPassword", "Confirm new password"],
            ].map(([key, label]) => (
              <Field
                key={key}
                label={label}
                name={key}
                type="password"
                required
                minLength={key === "currentPassword" ? 1 : 10}
                maxLength={72}
                autoComplete={
                  key === "currentPassword"
                    ? "current-password"
                    : "new-password"
                }
                error={errors[key]}
              />
            ))}
            <Submit busy={!!busy}>Update password</Submit>
          </form>
        </section>
      </div>
      <div className="settings-sections">
      <PrivacySettings />
      <ReminderSettings savedTimezone={savedTimezone} onTimezoneSaved={(timezone) => {
        setSavedTimezone(timezone);
        setForm((current) => ({ ...current, timezone }));
        updateUser({ ...user, timezone });
      }} />
      </div>
    </>
  );
}
