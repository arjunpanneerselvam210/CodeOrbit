import axios from "axios";

const baseURL = import.meta.env.VITE_API_URL || "http://localhost:8080/api";
export const authApi = axios.create({ baseURL });
export const api = axios.create({ baseURL });
const key = "codeorbit.session";

export function getSession() {
  try {
    return JSON.parse(localStorage.getItem(key));
  } catch {
    return null;
  }
}
export function saveSession(session) {
  if (session) localStorage.setItem(key, JSON.stringify(session));
  else localStorage.removeItem(key);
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
        refreshing = authApi
          .post("/auth/refresh", { refreshToken: session.refreshToken })
          .then(({ data }) => {
            if (getSession()?.refreshToken === session.refreshToken)
              saveSession(data);
          })
          .catch((err) => {
            if (
              err.response?.status === 401 &&
              getSession()?.refreshToken === session.refreshToken
            )
              saveSession(null);
            throw err;
          })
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
