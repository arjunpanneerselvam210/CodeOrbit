export const BACKEND_URL = "https://codeorbit-app.onrender.com/api";
export const DASHBOARD_URL = "https://codeorbit-app.onrender.com";

export async function request(path, {method="GET", body, token}={}) {
  let response;
  try {
    response = await fetch(BACKEND_URL + path, {
      method,
      headers: {...(body ? {"Content-Type":"application/json"} : {}), ...(token ? {Authorization:"Bearer "+token} : {})},
      ...(body ? {body: JSON.stringify(body)} : {})
    });
  } catch {
    throw new Error("Cannot reach CodeOrbit. Check that the backend is running.");
  }
  const data = response.status === 204 ? null : await response.json().catch(()=>null);
  if (!response.ok) {
    const error = new Error(data?.message || "CodeOrbit request failed ("+response.status+").");
    error.status = response.status;
    throw error;
  }
  return data;
}

export function login(email,password) {
  return request("/auth/login",{method:"POST",body:{email,password}});
}
export function postSubmission(token,submission) {
  return request("/submissions",{method:"POST",token,body:submission});
}
export function getStatus(token) {
  return request("/github/status",{token});
}
