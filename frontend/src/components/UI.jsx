import { useEffect, useState } from "react";
import {
  Eye,
  EyeOff,
  LoaderCircle,
  CheckCircle2,
  CircleAlert,
  X,
} from "lucide-react";
import { api } from "../api/client";

export function Brand() {
  return (
    <span className="brand">
      <i className="planet" aria-hidden="true" />
      <span>CodeOrbit</span>
    </span>
  );
}
export function Field({
  label,
  name,
  type = "text",
  icon: Icon,
  error,
  ...props
}) {
  const [show, setShow] = useState(false);
  const [nativeError, setNativeError] = useState("");
  const issue = error || nativeError;
  return (
    <div className="field">
      <label htmlFor={name}>{label}</label>
      <div className="input-wrap">
        {Icon && <Icon size={17} />}
        <input
          {...props}
          name={name}
          id={name}
          type={show ? "text" : type}
          onInvalid={(e) => setNativeError(e.target.validationMessage)}
          onInput={() => setNativeError("")}
          aria-invalid={Boolean(issue)}
          aria-describedby={issue ? name + "-error" : undefined}
        />
        {type === "password" && (
          <button
            type="button"
            className="icon-btn"
            aria-label={(show ? "Hide " : "Show ") + label}
            onClick={() => setShow(!show)}
          >
            {show ? <EyeOff size={16} /> : <Eye size={16} />}
          </button>
        )}
      </div>
      {issue && (
        <small className="error" id={name + "-error"}>
          {issue}
        </small>
      )}
    </div>
  );
}
export function Submit({ busy, children }) {
  return (
    <button className="primary" disabled={busy} type="submit">
      {busy && <LoaderCircle size={17} className="animate-spin" />}
      {children}
    </button>
  );
}
export function notify(text, error = false) {
  window.dispatchEvent(
    new CustomEvent("codeorbit-toast", { detail: { text, error } }),
  );
}
export function Toast() {
  const [message, setMessage] = useState(null);
  useEffect(() => {
    let timer;
    const show = (e) => {
      clearTimeout(timer);
      setMessage(e.detail);
      timer = setTimeout(() => setMessage(null), 5000);
    };
    window.addEventListener("codeorbit-toast", show);
    return () => {
      clearTimeout(timer);
      window.removeEventListener("codeorbit-toast", show);
    };
  }, []);
  if (!message) return null;
  const Icon = message.error ? CircleAlert : CheckCircle2;
  return (
    <div className="toast" role={message.error ? "alert" : "status"}>
      <Icon size={18} />
      {message.text}
      <button aria-label="Dismiss" onClick={() => setMessage(null)}>
        <X size={16} />
      </button>
    </div>
  );
}
export function Avatar({ user }) {
  const [src, setSrc] = useState(null);
  useEffect(() => {
    let active = true,
      url;
    setSrc(null);
    if (user.avatarUrl)
      api
        .get(user.avatarUrl.replace(/^\/api/, ""), { responseType: "blob" })
        .then(({ data }) => {
          if (active) {
            url = URL.createObjectURL(data);
            setSrc(url);
          }
        })
        .catch(() => {});
    return () => {
      active = false;
      if (url) URL.revokeObjectURL(url);
    };
  }, [user.id, user.avatarUrl]);
  return (
    <span className="avatar">
      {src ? (
        <img src={src} alt="Profile avatar" />
      ) : (
        user.fullName.trim().slice(0, 1).toUpperCase()
      )}
    </span>
  );
}
