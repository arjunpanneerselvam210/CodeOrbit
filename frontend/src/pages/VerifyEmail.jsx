import { useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { CheckCircle2, CircleAlert, MailCheck } from "lucide-react";
import { api, authApi, errorMessage } from "../api/client";
import { useAuth } from "../context/AuthContext";
import { Brand } from "../components/UI";

export default function VerifyEmail() {
  const [params] = useSearchParams();
  const token = params.get("token")?.trim();
  const { user, updateUser } = useAuth();
  const [result, setResult] = useState(null);
  const [busy, setBusy] = useState(false);
  const failed = !token || result?.type === "error";
  const success = result?.type === "success";
  const Icon = success ? CheckCircle2 : failed ? CircleAlert : MailCheck;

  async function verify() {
    setBusy(true);
    setResult(null);
    try {
      await authApi.post("/auth/verify-email", { token });
      if (user) {
        try { const { data } = await api.get("/users/me"); updateUser(data); } catch { /* Verification succeeded even if profile refresh fails. */ }
      }
      setResult({ type: "success", text: "Your email address has been verified." });
    } catch (error) {
      setResult({ type: "error", text: errorMessage(error) });
    } finally { setBusy(false); }
  }

  return <main className="auth-scene">
    <div className="auth-orbit orbit-one" /><div className="auth-orbit orbit-two" />
    <div className="auth-content">
      <header className="auth-brand"><Brand /><p>One profile. Every coding platform.</p></header>
      <section className="auth-card auth-result-card">
        <div className={`auth-result-icon${failed ? " is-error" : success ? " is-success" : ""}`}><Icon size={27} aria-hidden="true" /></div>
        <h1>{success ? "Email verified" : failed ? "Unable to verify email" : "Verify your email"}</h1>
        <p className="subtitle auth-result-message" role={failed ? "alert" : "status"}>
          {result?.text || (!token ? "This link is missing its token. Request a new verification email from your dashboard." : "Confirm your email address to finish setting up your account.")}
        </p>
        {token && !success && <button className="primary auth-result-action" type="button" disabled={busy} onClick={verify}>{busy ? "Verifying…" : failed ? "Try again" : "Verify email"}</button>}
        {failed && token && <p className="auth-result-hint">If the link has expired or was already used, request a new email from your dashboard.</p>}
        <footer><Link to={user ? "/dashboard" : "/login"}>{user ? "Return to dashboard" : "Back to sign in"}</Link></footer>
      </section>
    </div>
  </main>;
}
