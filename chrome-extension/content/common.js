(() => {
  if (globalThis.codeOrbitUI) return;
  let host, root;
  function container() {
    if (host?.isConnected) return root;
    host=document.createElement("div");
    host.id="codeorbit-extension";
    root=host.attachShadow({mode:"closed"});
    const style=document.createElement("style");
    style.textContent=`
      :host{all:initial;font:14px system-ui,sans-serif;color:#f5f4ff}
      .shade{position:fixed;inset:0;z-index:2147483646;background:#08091bb8;display:grid;place-items:center}
      .box,.toast{box-sizing:border-box;color:#f5f4ff;background:#171a30;border:1px solid #49436d;border-radius:14px;box-shadow:0 14px 50px #0008;padding:22px;width:min(420px,calc(100vw - 32px));font:14px/1.5 system-ui,sans-serif}
      h2{font-size:19px;margin:0 0 8px}p{margin:8px 0;color:#c8c9df;overflow-wrap:anywhere}
      textarea{box-sizing:border-box;width:100%;min-height:90px;padding:10px;border-radius:8px;border:1px solid #474866;background:#101326;color:white;font:inherit;resize:vertical}
      button{cursor:pointer;border:1px solid #6258af;color:white;background:#423a7c;border-radius:8px;padding:9px 13px;font:inherit}
      button.primary{background:#654be6;border-color:#654be6}button:hover{filter:brightness(1.15)}
      .buttons{display:flex;gap:8px;justify-content:flex-end;flex-wrap:wrap;margin-top:15px}
      .toast{position:fixed;z-index:2147483647;right:16px;bottom:16px}.toast a{color:#c4b8ff}
      label{display:block;margin-top:12px} .toast button{margin:8px 8px 0 0}
    `;
    root.append(style);(document.body || document.documentElement).append(host);
    return root;
  }
  function message(type,fields={}) {
    return chrome.runtime.sendMessage({type,...fields}).then(result=>{
      if (!result?.ok) throw new Error(result?.error || "CodeOrbit could not respond.");
      return result;
    });
  }
  function toast(text,{url,retry,expected}={}) {
    const r=container();r.querySelector(".toast")?.remove();
    const box=document.createElement("div");box.className="toast";box.setAttribute("role","status");
    const p=document.createElement("p");p.textContent=text;box.append(p);
    if (url && /^https:\/\/github\.com\//.test(url)) {
      const a=document.createElement("a");a.href=url;a.target="_blank";a.rel="noopener noreferrer";a.textContent="View commit";box.append(a);
    }
    if (/connect github/i.test(text)) {
      const link=document.createElement("a");link.href="https://codeorbit-app.onrender.com/github";link.target="_blank";link.rel="noopener noreferrer";link.textContent="Open GitHub Sync";box.append(link);
    }
    if (retry) {
      const b=document.createElement("button");b.textContent="Retry";
      b.addEventListener("click",async()=>{b.disabled=true;try{const result=await message("RETRY",{expected});toast(result.text,{url:result.url,retry:result.kind==="error",expected});}catch(e){toast(e.message,{retry:true,expected});}});
      box.append(b);
      const dismiss=document.createElement("button");dismiss.textContent="Dismiss";
      dismiss.addEventListener("click",()=>box.remove());box.append(dismiss);
    }
    r.append(box);if (!retry) setTimeout(()=>box.remove(),6000);
  }
  function dialog(title,description,choices,notes=false) {
    return new Promise(resolve=>{
      const shade=document.createElement("div");shade.className="shade";
      const box=document.createElement("section");box.className="box";box.setAttribute("role","dialog");box.setAttribute("aria-modal","true");
      const h=document.createElement("h2");h.textContent=title;
      const p=document.createElement("p");p.textContent=description;box.append(h,p);
      let textarea;
      if (notes) {
        const label=document.createElement("label");label.textContent=typeof notes === "string" ? notes : "Notes / approach (optional)";
        textarea=document.createElement("textarea");label.append(textarea);box.append(label);
      }
      const buttons=document.createElement("div");buttons.className="buttons";
      for (const choice of choices) {
        const button=document.createElement("button");button.type="button";button.textContent=choice.label;
        if (choice.primary) button.className="primary";
        button.addEventListener("click",()=>{shade.remove();resolve({value:choice.value,note:textarea?.value || ""});});
        buttons.append(button);
      }
      box.append(buttons);shade.append(box);container().append(shade);buttons.querySelector(".primary")?.focus();
    });
  }
  async function capture(submission) {
    let claim;
    try {
      claim=await message("CLAIM",{submission});
      if (claim.duplicate) return;
      submission=claim.submission;
      let push=true;
      if (claim.ask) {
        const choice=await dialog("Accepted! Push to CodeOrbit?",submission.title+" · "+submission.language,
          [{label:"Skip GitHub",value:"skip"},{label:"Push",value:"push",primary:true}],true);
        submission={...submission,approachNote:choice.note || null};
        push=choice.value==="push";
      }
      const answer=await message("SUBMIT",{submission:{...submission,skipAutoSync:!push},key:claim.key});
      let result=answer.result;
      if (result.kind==="conflict") {
        const choice=await dialog("A solution already exists",submission.title+" · "+submission.language,
          [{label:"Skip",value:"SKIP"},{label:"Replace old",value:"REPLACE"},{label:"Keep both",value:"KEEP_BOTH",primary:true}]);
        const retry=await message("SUBMIT",{submission:{...submission,conflictAction:choice.value},key:claim.key});
        result=retry.result;
      }
      toast(push?result.text:"Submission saved. GitHub push skipped.",{url:result.url,retry:result.kind==="error",expected:submission});
    } catch(e) {
      if (claim?.key) await message("RELEASE",{key:claim.key}).catch(()=>{});
      toast(e.message,{retry:!!claim?.submission,expected:claim?.submission});
    }
  }
  async function captureWithPastedSource(submission) {
    const choice=await dialog("Paste your accepted solution", "HackerRank did not allow CodeOrbit to read the editor. Copy your accepted code and paste it below.",
      [{label:"Cancel",value:"cancel"},{label:"Continue",value:"continue",primary:true}], "Solution code");
    if (choice.value!=="continue") return;
    if (!choice.note.trim()) { toast("No code was entered. The submission was not pushed."); return; }
    await capture({...submission,sourceCode:choice.note});
  }
  function language(raw) {
    const value=raw.trim();
    if (/^(?:(?:gnu )?c\+\+|cpp\b)/i.test(value)) return "C++";
    if (/^java\b/i.test(value)) return "Java";
    if (/^(pypy|python)/i.test(value)) return "Python";
    if (/^(gnu )?c(\d|\s|$)/i.test(value)) return "C";
    if (/^(node\.js|javascript)/i.test(value)) return "JavaScript";
    if (/^c#/i.test(value)) return "C#";
    if (/^kotlin/i.test(value)) return "Kotlin";
    if (/^rust/i.test(value)) return "Rust";
    if (/^(go\b|golang)/i.test(value)) return "Go";
    return value;
  }
  globalThis.codeOrbitUI={capture,captureWithPastedSource,toast,language};
})();
