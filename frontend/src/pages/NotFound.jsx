import { Link } from "react-router-dom";
import { Compass } from "lucide-react";
import { Brand } from "../components/UI";
import { useAuth } from "../context/AuthContext";

export default function NotFound() {
  const { user } = useAuth();
  return <main className="auth-scene">
    <div className="auth-orbit orbit-one" /><div className="auth-orbit orbit-two" />
    <div className="auth-content">
      <header className="auth-brand"><Brand /><p>One profile. Every coding platform.</p></header>
      <section className="auth-card auth-result-card">
        <div className="auth-result-icon"><Compass size={27} aria-hidden="true" /></div>
        <p className="auth-result-code">404</p>
        <h1>Page not found</h1>
        <p className="subtitle auth-result-message">This page may have moved or the link may be incorrect.</p>
        <Link className="primary auth-result-action" to={user ? "/dashboard" : "/login"}>{user ? "Go to dashboard" : "Back to sign in"}</Link>
      </section>
    </div>
  </main>;
}
