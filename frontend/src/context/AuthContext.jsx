import { createContext, useContext, useState, useEffect } from "react";
import { api, authApi, getSession, saveSession, restoreSession, announceLogout } from "../api/client";

const Context = createContext(null);
export const useAuth = () => useContext(Context);

export function AuthProvider({ children }) {
  const [session, setSession] = useState(getSession);
  const [loading, setLoading] = useState(true);
  useEffect(() => {
    let active = true;
    restoreSession().catch(() => {}).finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, []);
  useEffect(() => {
    const update = () => setSession(getSession());
    window.addEventListener("session-changed", update);
    window.addEventListener("storage", update);
    return () => {
      window.removeEventListener("session-changed", update);
      window.removeEventListener("storage", update);
    };
  }, []);
  useEffect(() => {
    const start = getSession();
    if (!start) return;
    let active = true;
    api
      .get("/users/me")
      .then(({ data }) => {
        const current = getSession();
        if (active && current?.user.id === data.id)
          saveSession({ ...current, user: data });
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [session?.user.id]);
  async function authenticate(action, fields) {
    const { data } = await authApi.post("/auth/web/" + action, fields);
    saveSession(data);
  }
  function updateUser(user) {
    const current = getSession();
    if (current?.user.id === user.id) saveSession({ ...current, user });
  }
  function logout() {
    saveSession(null);
    announceLogout();
    authApi.post("/auth/web/logout").catch(() => {});
  }
  return (
    <Context.Provider
      value={{ user: session?.user, loading, authenticate, updateUser, logout }}
    >
      {children}
    </Context.Provider>
  );
}
