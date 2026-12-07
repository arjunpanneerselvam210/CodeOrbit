import { useState } from "react";
import { Link, NavLink, Navigate, Outlet, useLocation } from "react-router-dom";
import {
  LayoutDashboard,
  Layers3,
  ChartNoAxesCombined,
  CalendarDays,
  Files,
  Github,
  Flame,
  Contact,
  Settings,
  Bell,
  Menu,
  Sun,
  Moon,
  X,
  LogOut,
  ChevronDown,
} from "lucide-react";
import Notifications from "./Notifications";
import UserSearch from "./UserSearch";
import { Users } from "lucide-react";
import { Avatar, Brand } from "./UI";
import { useAuth } from "../context/AuthContext";
import { useTheme } from "../context/ThemeContext";
import { api, errorMessage } from "../api/client";

export const navigation = [
  ["dashboard", "Dashboard", LayoutDashboard],
  ["platforms", "My Platforms", Layers3],
  ["analytics", "DSA Analytics", ChartNoAxesCombined],
  ["activity", "Activity Heatmap", CalendarDays],
  ["submissions", "Submissions", Files],
  ["github", "GitHub Sync", Github],
  ["goals", "Streaks & Goals", Flame],
  ["friends", "Friends", Users],
  ["profile", "Public Profile", Contact],
  ["settings", "Settings", Settings],
];
export function ProtectedRoute() {
  const {user, loading} = useAuth();
  return loading ? <p role="status">Loading…</p> : user ? <Outlet /> : <Navigate to="/login" replace />;
}
export function Layout() {
  const { user, logout } = useAuth();
  const { theme, setTheme } = useTheme();
  const [open, setOpen] = useState(false);
  const [menu, setMenu] = useState(false);
  const [verificationMessage, setVerificationMessage] = useState("");
  const { pathname } = useLocation();
  const title = navigation.find(([path]) => pathname === "/" + path)?.[1];
  return (
    <div
      className="shell"
      onKeyDown={(e) => {
        if (e.key === "Escape") {
          setOpen(false);
          setMenu(false);
        }
      }}
    >
      {open && (
        <button
          className="backdrop"
          aria-label="Close navigation"
          onClick={() => setOpen(false)}
        />
      )}
      <aside className={open ? "sidebar expanded" : "sidebar"}>
        <div className="side-head">
          <Brand />
          <button
            className="mobile icon-btn"
            aria-label="Close sidebar"
            onClick={() => setOpen(false)}
          >
            <X />
          </button>
        </div>
        <nav aria-label="Main navigation">
          {navigation.map(([path, label, Icon]) => (
            <NavLink
              key={path}
              to={"/" + path}
              onClick={() => {
                setOpen(false);
                setMenu(false);
              }}
            >
              <Icon size={18} />
              {label}
            </NavLink>
          ))}
        </nav>
        <div className="theme-switch">
          {[
            ["light", Sun],
            ["dark", Moon],
          ].map(([name, Icon]) => (
            <button
              key={name}
              aria-pressed={theme === name}
              onClick={() => setTheme(name)}
            >
              <Icon size={15} />
              {name}
            </button>
          ))}
        </div>
      </aside>
      <div className="workspace">
        <header className="topbar">
          <button
            className="mobile icon-btn"
            aria-label="Open navigation"
            aria-expanded={open}
            onClick={() => setOpen(true)}
          >
            <Menu />
          </button>
          <strong>{title}</strong>
          <UserSearch />
          <div className="account">
            <Notifications />
            <button
              className="account-button"
              aria-label="Account menu"
              aria-expanded={menu}
              onClick={() => setMenu(!menu)}
            >
              <Avatar user={user} />
              <span className="account-name">{user.fullName.split(" ")[0]}</span>
              <ChevronDown size={14} />
            </button>
            {menu && (
              <div className="account-menu">
                <Link to="/settings" onClick={() => setMenu(false)}>
                  <Contact size={16} />
                  My profile
                </Link>
                <button onClick={logout}>
                  <LogOut size={16} />
                  Log out
                </button>
              </div>
            )}
          </div>
        </header>
        <main className="page" key={user.id + pathname}>
          {user.emailVerified === false && <section className="panel verification-banner" role="status"><p>Verify your email to appear in search and follow other users.</p><button className="secondary" type="button" onClick={async()=>{try{await api.post('/auth/resend-verification');setVerificationMessage('Verification email sent.');}catch(e){setVerificationMessage(errorMessage(e));}}}>Resend verification email</button>{verificationMessage && <p>{verificationMessage}</p>}</section>}
          <Outlet />
        </main>
      </div>
    </div>
  );
}
