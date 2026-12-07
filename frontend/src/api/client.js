import axios from "axios";

const baseURL = import.meta.env.VITE_API_URL || "/api";
export const authApi = axios.create({ baseURL });
export const api = axios.create({ baseURL });
let session = null;
let sessionVersion = 0;
try { localStorage.removeItem("codeorbit.session"); } catch { /* Storage may be disabled. */ }
const sessionChannel = typeof BroadcastChannel === "undefined" ? null : new BroadcastChannel("codeorbit-session");
if (sessionChannel) sessionChannel.onmessage = event => { if (event.data === "logout") saveSession(null); };
export function announceLogout() { sessionChannel?.postMessage("logout"); }

export function getSession() {
  return session;
}
export function saveSession(value) {
  // Access tokens stay in memory; the refresh token is held in an HttpOnly cookie.
  session = value;
  sessionVersion++;
  window.dispatchEvent(new Event("session-changed"));
}
api.interceptors.request.use((config) => {
  const session = getSession();
  if (session) {
    if (config.accountId && config.accountId !== session.user.id)
      throw new Error("Account changed");
    config.accountId = session.user.id;
    config.headers.Authorization = "Bearer " + session.accessToken;
  }
  return config;
});

let refreshing;
async function rotateSession(session) {
  const run = async () => {
    const current = getSession();
    if (current?.user.id !== session.user.id) throw new Error("Account changed");
    if (current.accessToken !== session.accessToken) return;
    try {
      const { data } = await authApi.post("/auth/web/refresh");
      if (getSession()?.accessToken === current.accessToken && data.user.id === current.user.id) saveSession(data);
    } catch (err) {
      if (err.response?.status === 401 && getSession()?.accessToken === current.accessToken) saveSession(null);
      throw err;
    }
  };
  if (navigator.locks) return navigator.locks.request("codeorbit-session-refresh", run);
  return run();
}
export async function restoreSession() {
  const version = sessionVersion;
  const run = async () => {
    const { data } = await authApi.post("/auth/web/refresh");
    if (sessionVersion === version && !getSession()) saveSession(data);
  };
  if (navigator.locks) return navigator.locks.request("codeorbit-session-refresh", run);
  return run();
}
api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const request = error.config;
    const session = getSession();
    if (
      error.response?.status !== 401 ||
      !session ||
      request.accountId !== session.user.id
    )
      throw error;
    if (request.retried) {
      if (request.headers.Authorization === "Bearer " + session.accessToken)
        saveSession(null);
      throw error;
    }
    request.retried = true;
    if (request.headers.Authorization === "Bearer " + session.accessToken) {
      if (!refreshing) {
        refreshing = rotateSession(session)
          .finally(() => {
            refreshing = null;
          });
      }
      await refreshing;
    }
    if (getSession()?.user.id !== session.user.id) throw error;
    return api(request);
  },
);

export function errorMessage(error) {
  return (
    error.response?.data?.message ||
    "Could not reach CodeOrbit. Please try again."
  );
}
