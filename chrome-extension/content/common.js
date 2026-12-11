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
      :host{all:initial;font:14px system-ui,-apple-system,sans-serif;color:#f7f4ff}
      *,*::before,*::after{box-sizing:border-box}
      .shade{position:fixed;inset:0;z-index:2147483646;background:#080513c9;backdrop-filter:blur(5px);display:grid;place-items:center;padding:16px}
      .box,.toast{color:#f7f4ff;background:radial-gradient(ellipse at 95% 0,#321446 0,transparent 52%),#151122;border:1px solid #433451;border-radius:18px;box-shadow:0 24px 70px #000a;width:min(430px,calc(100vw - 32px));font:14px/1.5 system-ui,-apple-system,sans-serif}
      .box{padding:24px}.brand{display:flex;align-items:center;gap:9px;margin:0 0 20px;color:#e9def7;font-size:12px;font-weight:750;letter-spacing:.01em}.brand-mark{display:grid;place-items:center;width:27px;height:27px;border-radius:9px;background:linear-gradient(135deg,#bd3eff,#7400b8);font-size:15px;color:white;box-shadow:0 4px 14px #9b19ed55}
      h2{font-size:21px;line-height:1.25;letter-spacing:-.025em;margin:0 0 8px;color:#fff}p{margin:0;color:#beb4ca;overflow-wrap:anywhere}.box>p{line-height:1.55}
      textarea{display:block;width:100%;min-height:100px;margin-top:7px;padding:11px 12px;border-radius:10px;border:1px solid #493b5b;background:#0d0a18;color:#fff;font:inherit;resize:vertical}
      button{cursor:pointer;border:1px solid #493a5b;color:#eee7f7;background:#241a32;border-radius:10px;padding:10px 14px;font:600 13px system-ui,sans-serif}
      button.primary{background:linear-gradient(110deg,#a300ef,#7100bc);border-color:transparent;color:#fff;box-shadow:0 5px 18px #8b00ca44}button:hover:not(:disabled){filter:brightness(1.16)}button:disabled{opacity:.55;cursor:wait}button:focus-visible,textarea:focus-visible,a:focus-visible{outline:2px solid #c48aff;outline-offset:3px}
      .buttons{display:flex;gap:8px;justify-content:flex-end;flex-wrap:wrap;margin-top:20px}.buttons button{min-width:95px}
      .toast{position:fixed;z-index:2147483647;right:16px;bottom:16px;padding:17px 18px;width:min(360px,calc(100vw - 32px));border-left:3px solid #ae63f0}.toast.error{border-left-color:#ff7898}.toast .brand{margin-bottom:10px}.toast .brand-mark{width:24px;height:24px;font-size:13px}.toast p{color:#eee7f5;font-size:13px}.toast a{display:inline-block;color:#d49dff;margin-top:10px;font-size:13px;font-weight:600;text-decoration:none}.toast a:hover{text-decoration:underline}
      label{display:block;margin-top:17px;color:#ded3e9;font-weight:600;font-size:12px} .toast button{margin:12px 8px 0 0}
      @media(max-width:480px){.box{padding:20px}.buttons button{flex:1}}
    `;
    root.append(style);(document.body || document.documentElement).append(host);
    return root;
  }
  async function message(type,fields={}) {
    let result;
    try {
      if (typeof chrome?.runtime?.sendMessage !== 'function') throw new Error('Extension context invalidated');
      result=await chrome.runtime.sendMessage({type,...fields});
    } catch (error) {
      if (!chrome?.runtime?.id || /extension context invalidated|receiving end does not exist/i.test(error?.message || '')) {
        throw new Error('CodeOrbit was reloaded or disconnected. Refresh this problem page, then submit your solution again.');
      }
      throw error;
    }
    if (!result?.ok) throw new Error(result?.error || "CodeOrbit could not respond.");
    return result;
  }
  function brand() {
    const header=document.createElement("div");header.className="brand";
    const mark=document.createElement("span");mark.className="brand-mark";mark.setAttribute("aria-hidden","true");mark.textContent="✦";
    const name=document.createElement("span");name.textContent="CodeOrbit";header.append(mark,name);return header;
  }
  function toast(text,{url,retry,expected,error=false}={}) {
    const r=container();r.querySelector(".toast")?.remove();
    const box=document.createElement("div");box.className=retry||error?"toast error":"toast";box.setAttribute("role",retry||error?"alert":"status");box.append(brand());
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
      box.append(brand());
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
        const choice=await dialog("Ready to sync?",submission.title+" · "+submission.language+" — save this accepted solution to GitHub?",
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
      toast(e.message,{error:true,retry:!!claim?.submission,expected:claim?.submission});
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
