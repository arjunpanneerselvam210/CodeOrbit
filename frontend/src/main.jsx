import React from "react";
import { createRoot } from "react-dom/client";
import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import { Orbit } from "lucide-react";
import AuthPage from "./pages/AuthPage";
import MyPlatforms from "./pages/MyPlatforms";
import Submissions from "./pages/Submissions";
import GithubSync from "./pages/GithubSync";
import Settings from "./pages/Settings";
import { Layout, ProtectedRoute, navigation } from "./components/Layout";
import { AuthProvider, useAuth } from "./context/AuthContext";
import { ThemeProvider } from "./context/ThemeContext";
import { Toast } from "./components/UI";
import "@fontsource-variable/inter/wght.css";
import "./style.css";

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
          <Routes>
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
            <Route element={<ProtectedRoute />}>
              <Route element={<Layout />}>
                {navigation.map(([path, label]) => (
                  <Route
                    key={path}
                    path={path}
                    element={
                      path === "settings" ? (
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
          </Routes>
          <Toast />
        </AuthProvider>
      </ThemeProvider>
    </BrowserRouter>
  );
}
createRoot(document.getElementById("root")).render(<App />);
