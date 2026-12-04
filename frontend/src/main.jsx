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

const Dashboard = React.lazy(() => import("./pages/Analytics").then(module => ({ default: module.Dashboard })));
const Analytics = React.lazy(() => import("./pages/Analytics").then(module => ({ default: module.Analytics })));
const Activity = React.lazy(() => import("./pages/Analytics").then(module => ({ default: module.Activity })));
const AuthPage = React.lazy(() => import("./pages/AuthPage"));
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
            <Route path="*" element={<Navigate to="/dashboard" replace />} />
          </Routes></React.Suspense>
          <Toast />
        </AuthProvider>
      </ThemeProvider>
    </BrowserRouter>
  );
}
if ("serviceWorker" in navigator) navigator.serviceWorker.register("/sw.js").catch(() => {});
createRoot(document.getElementById("root")).render(<App />);
