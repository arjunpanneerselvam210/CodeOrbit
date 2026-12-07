import React from "react";
import { createRoot } from "react-dom/client";
import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import { Orbit } from "lucide-react";
import { Layout, ProtectedRoute, navigation } from "./components/Layout";
import { AuthProvider, useAuth } from "./context/AuthContext";
import { ThemeProvider } from "./context/ThemeContext";
import { Toast } from "./components/UI";
import "@fontsource-variable/inter/wght.css";
import "./style.css";

// An open tab can reference an old page bundle after a new deployment.
// Reload once so it can pick up the new manifest, but avoid a reload loop.
window.addEventListener("vite:preloadError", (event) => {
  try {
    const lastRetry = Number(sessionStorage.getItem("codeorbit:preload-retry") || 0);
    if (Date.now() - lastRetry < 60000) return;
    sessionStorage.setItem("codeorbit:preload-retry", String(Date.now()));
    event.preventDefault();
    window.location.reload();
  } catch {
    // The error boundary below remains available if storage is disabled.
  }
});

class PageErrorBoundary extends React.Component {
  constructor(props) {
    super(props);
    this.state = { failed: false };
  }
  static getDerivedStateFromError() {
    return { failed: true };
  }
  componentDidCatch(error, info) {
    console.error("CodeOrbit could not display this page:", error, info);
  }
  render() {
    if (this.state.failed) {
      return <main className="page-error" role="alert"><section className="panel page-error-card">
        <h1>Something went wrong</h1>
        <p>CodeOrbit couldn’t display this page. Try loading it again.</p>
        <button className="primary" onClick={() => window.location.reload()}>Reload page</button>
      </section></main>;
    }
    return this.props.children;
  }
}

const Dashboard = React.lazy(() => import("./pages/Analytics").then(module => ({ default: module.Dashboard })));
const Analytics = React.lazy(() => import("./pages/Analytics").then(module => ({ default: module.Analytics })));
const Activity = React.lazy(() => import("./pages/Analytics").then(module => ({ default: module.Activity })));
const AuthPage = React.lazy(() => import("./pages/AuthPage"));
const VerifyEmail = React.lazy(() => import("./pages/VerifyEmail"));
const NotFound = React.lazy(() => import("./pages/NotFound"));
const MyPlatforms = React.lazy(() => import("./pages/MyPlatforms"));
const Submissions = React.lazy(() => import("./pages/Submissions"));
const GithubSync = React.lazy(() => import("./pages/GithubSync"));
const Settings = React.lazy(() => import("./pages/Settings"));
const Goals = React.lazy(() => import("./pages/Goals"));
const Friends = React.lazy(() => import("./pages/Friends"));
const FollowList = React.lazy(() => import("./pages/FollowList"));
const PublicPortfolio = React.lazy(() => import("./pages/Portfolio").then(module => ({default:module.PublicPortfolio})));
const PortfolioSettings = React.lazy(() => import("./pages/Portfolio").then(module => ({default:module.PortfolioSettings})));

function Placeholder({ title }) {
  const { user } = useAuth();
  return (
    <>
      <h1>
        {title === "Dashboard"
          ? "Welcome back, " + user.fullName.split(" ")[0] + "!"
          : title}
      </h1>
      <section className="empty">
        <Orbit size={34} />
        <p>
          {title === "Dashboard"
            ? "Your coding dashboard will appear here."
            : "Coming in a later phase."}
        </p>
      </section>
    </>
  );
}
function App() {
  return (
    <BrowserRouter>
      <ThemeProvider>
        <AuthProvider>
          <React.Suspense fallback={<p role="status">Loading…</p>}><Routes>
            {[
              ["login", "login"],
              ["register", "register"],
              ["forgot-password", "forgot"],
              ["reset-password", "reset"],
            ].map(([path, mode]) => (
              <Route
                key={path}
                path={path}
                element={<AuthPage key={mode} mode={mode} />}
              />
            ))}
            <Route path="/u/:username" element={<PublicPortfolio />} />
            <Route path="/verify-email" element={<VerifyEmail />} />
            <Route path="/u/:username/:direction" element={<FollowList />} />
            <Route element={<ProtectedRoute />}>
              <Route element={<Layout />}>
                {navigation.map(([path, label]) => (
                  <Route
                    key={path}
                    path={path}
                    element={
                      path === "friends" ? (<Friends />) : path === "profile" ? (<PortfolioSettings />) : path === "goals" ? (<Goals />) : path === "dashboard" ? (<Dashboard />) : path === "analytics" ? (<Analytics />) : path === "activity" ? (<Activity />) : path === "settings" ? (
                        <Settings />
                      ) : path === "platforms" ? (
                        <MyPlatforms />
                      ) : path === "submissions" ? (
                        <Submissions />
                      ) : path === "github" ? (
                        <GithubSync />
                      ) : (
                        <Placeholder title={label} />
                      )
                    }
                  />
                ))}
              </Route>
            </Route>
            <Route path="/" element={<Navigate to="/dashboard" replace />} />
            <Route path="*" element={<NotFound />} />
          </Routes></React.Suspense>
          <Toast />
        </AuthProvider>
      </ThemeProvider>
    </BrowserRouter>
  );
}
if ("serviceWorker" in navigator) navigator.serviceWorker.register("/sw.js").catch(() => {});
createRoot(document.getElementById("root")).render(<PageErrorBoundary><App /></PageErrorBoundary>);
