import { useState } from "react";
import { Link, Navigate, useNavigate, useSearchParams } from "react-router-dom";
import {
  Mail,
  LockKeyhole,
  UserRound,
  AtSign,
  ArrowRight,
  Puzzle,
  Download,
} from "lucide-react";
import { Brand, Field, Submit, notify } from "../components/UI";
import { useAuth } from "../context/AuthContext";
import { authApi, errorMessage } from "../api/client";

const screens = {
  login: ["Welcome back", "Sign in to your CodeOrbit dashboard", "Sign in"],
  register: [
    "Create account",
    "Start tracking your coding journey",
    "Create account",
  ],
  forgot: [
    "Forgot your password?",
    "Enter the email associated with your account",
    "Request reset link",
  ],
  reset: [
    "Reset your password",
    "Choose a new password for your account",
    "Save new password",
  ],
};

export default function AuthPage({ mode }) {
  const { user, authenticate, logout } = useAuth();
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState("");
  const [title, subtitle, button] = screens[mode];
  const register = mode === "register";
  const missingResetToken = mode === "reset" && !params.get("token")?.trim();
  if (user && ["login", "register"].includes(mode))
    return <Navigate to="/dashboard" replace />;
  async function submit(e) {
    e.preventDefault();
    const data = Object.fromEntries(new FormData(e.currentTarget));
    setErrors({});
    setMessage("");
    if (
      (register || mode === "reset") &&
      data.confirmPassword !== (data.password ?? data.newPassword)
    ) {
      setErrors({ confirmPassword: "Passwords must match." });
      return;
    }
    setBusy(true);
    try {
      if (register || mode === "login") {
        await authenticate(mode, data);
        navigate("/dashboard", { replace: true });
      } else if (mode === "forgot") {
        const result = await authApi.post("/auth/forgot-password", data);
        setMessage(result.data.message);
      } else {
        await authApi.post("/auth/reset-password", {
          token: params.get("token"),
          newPassword: data.newPassword,
        });
        if (user) logout();
        notify("Password reset. Sign in with your new password.");
        navigate("/login");
      }
    } catch (error) {
      const text = errorMessage(error);
      const fields = {};
      for (const item of text.split("; ")) {
        const i = item.indexOf(": ");
        if (i > 0 && item.slice(0, i) in data)
          fields[item.slice(0, i)] = item.slice(i + 2);
      }
      setErrors(Object.keys(fields).length ? fields : { form: text });
    } finally {
      setBusy(false);
    }
  }
  const field = (name, label, Icon, type = "text", extra = {}) => (
    <Field
      name={name}
      label={label}
      icon={Icon}
      type={type}
      error={errors[name]}
      required
      {...extra}
    />
  );
  return (
    <main className="auth-scene">
      <div className="auth-orbit orbit-one" />
      <div className="auth-orbit orbit-two" />
      <div className={`auth-content${mode === "login" ? " auth-content-login" : ""}`}>
        <header className="auth-brand">
          <Brand />
          <p>One profile. Every coding platform.</p>
        </header>
        <div className={mode === "login" ? "auth-login-layout" : undefined}>
        <section className="auth-card">
          <h1>{title}</h1>
          <p className="subtitle">{subtitle}</p>
          {missingResetToken ? (
            <div role="alert">
              <p>This reset link is missing its token. Request a new link to reset your password.</p>
              <Link to="/forgot-password">Request a new reset link</Link>
            </div>
          ) : (
          <form onSubmit={submit}>
            {register &&
              field("fullName", "Full name", UserRound, "text", {
                autoComplete: "name",
                maxLength: 100,
              })}
            {register &&
              field("username", "Username", AtSign, "text", {
                autoComplete: "username",
                pattern: "[a-zA-Z0-9_]{3,20}",
                title: "3–20 letters, digits or underscores",
              })}
            {mode !== "reset" &&
              field("email", "Email address", Mail, "email", {
                autoComplete: "email",
                placeholder: "you@example.com",
                maxLength: 254,
              })}
            {mode !== "forgot" &&
              field(
                mode === "reset" ? "newPassword" : "password",
                mode === "reset" ? "New password" : "Password",
                LockKeyhole,
                "password",
                {
                  minLength: mode === "login" ? 1 : 10,
                  maxLength: 72,
                  autoComplete:
                    mode === "login" ? "current-password" : "new-password",
                },
              )}
            {(register || mode === "reset") &&
              field(
                "confirmPassword",
                "Confirm password",
                LockKeyhole,
                "password",
                { autoComplete: "new-password" },
              )}
            {mode === "login" && (
              <Link className="forgot-link" to="/forgot-password">
                Forgot password?
              </Link>
            )}
            {errors.form && (
              <p role="alert" className="error">
                {errors.form}
              </p>
            )}
            {message && <p role="status">{message}</p>}
            <Submit busy={busy}>
              {button}
              <ArrowRight size={16} />
            </Submit>
          </form>
          )}
          <footer>
            {mode === "login" ? (
              <>
                New to CodeOrbit? <Link to="/register">Create an account</Link>
              </>
            ) : (
              <>
                {register ? "Already have an account? " : ""}
                <Link to="/login">Back to sign in</Link>
              </>
            )}
          </footer>
        </section>
        {mode === "login" && <aside className="auth-extension" aria-labelledby="extension-title">
          <span className="auth-extension-icon"><Puzzle size={22} aria-hidden="true" /></span>
          <p className="auth-extension-kicker">CODEORBIT EXTENSION</p>
          <h2 id="extension-title">Take CodeOrbit with you</h2>
          <p className="subtitle">Save accepted solutions and keep your coding progress connected as you practice.</p>
          <a className="primary auth-extension-download" href="https://github.com/arjunpanneerselvam210/CodeOrbit/raw/refs/heads/main/frontend/public/codeorbit-extension.zip"><Download size={17} aria-hidden="true" /> Download extension</a>
          <p className="auth-extension-instructions">Unzip the download, open <strong>chrome://extensions</strong>, enable Developer mode, and select <strong>Load unpacked</strong>.</p>
        </aside>}
        </div>
      </div>
    </main>
  );
}
