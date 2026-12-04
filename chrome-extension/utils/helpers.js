export async function buildSubmissionId(platform, problem, code, timestamp) {
  const normalized = code.replace(/\r\n?/g,"\n").split("\n").map(line=>line.replace(/\s+$/u,"")).join("\n").trimEnd();
  const digest = await crypto.subtle.digest("SHA-256",new TextEncoder().encode(normalized));
  const hash = Array.from(new Uint8Array(digest),byte=>byte.toString(16).padStart(2,"0")).join("");
  // The minute is a fallback when the platform supplies no submission ID.
  return [platform,problem,hash,Math.floor(timestamp/60000)].join(":");
}

export function resultMessage(sync) {
  if (!sync) return {kind:"saved",text:"Submission saved."};
  if (sync.status==="SYNCED") return {kind:"success",text:"Pushed to "+(sync.filePath || "GitHub"),url:sync.commitUrl};
  if (sync.status==="CONFLICT") return {kind:"conflict",text:sync.message || "A solution already exists."};
  if (sync.status==="FAILED") return {kind:"error",text:sync.message || "GitHub sync failed."};
  return {kind:"saved",text:sync.message || "Submission saved."};
}

export function createHandled() {
  const handled = new Set();
  return {
    claim(key) { if (handled.has(key)) return false; handled.add(key); return true; },
    release(key) { handled.delete(key); },
    clear() { handled.clear(); }
  };
}
