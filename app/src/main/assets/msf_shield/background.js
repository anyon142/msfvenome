"use strict";

let rawMode = false;
let cfBypass = true;
let blockerEnabled = true;
let stripParams = true;
let blockBeacons = false;
let uniformHeaders = false;
let trimReferer = false;
let stripClientHints = true;
let blockedDomains = new Set([
  "fingerprintjs.com", "fpjs.io", "fpnpmcdn.net", "fpcdn.io",
  "doubleclick.net", "googlesyndication.com", "google-analytics.com",
  "googletagmanager.com", "googleadservices.com", "connect.facebook.net",
  "pixel.facebook.com", "hotjar.com", "fullstory.com", "clarity.ms",
  "mixpanel.com", "segment.io", "segment.com", "amplitude.com",
  "sentry.io", "criteo.com", "taboola.com", "outbrain.com",
  "appsflyer.com", "adjust.com", "branch.io", "datadome.co"
]);
let whitelistDomains = new Set();
let siteRules = {}; // host -> "normal" | "cf_fix" | "strict" | "raw"
let proxyCfg = { enabled: false, type: "socks", host: "127.0.0.1", port: 9050, proxyDNS: true };
let netHeaderLogs = [];

let shieldCfg = {
  rawMode: false,
  cfBypass: true,
  blockWebRtc: false,
  geoMode: "real",
  geoLat: 47.3769,
  geoLon: 8.5417,
  tzId: "real",
  tzOffset: 0,
  hwSpoof: false,
  maskWebGl: false,
  maskAudioNoise: false,
  maskCanvasNoise: false,
  screenNormalize: false,
  screenMode: "mobile",
  uaProfile: "mobile",
  platform: "Linux armv8l",
  sessionSeed: 48271,
  uniformLang: false,
  cosmeticHide: false,
  siteRules: {}
};

let dynScriptHandle = null;
let nativePort = null;

function isHostMatched(host, domainSet) {
  if (!host) return false;
  let h = host.toLowerCase();
  if (domainSet.has(h)) return true;
  let idx = h.indexOf(".");
  while (idx > 0) {
    h = h.slice(idx + 1);
    if (domainSet.has(h)) return true;
    idx = h.indexOf(".");
  }
  return false;
}

function getSiteRuleForHost(host) {
  if (!host) return null;
  let h = host.toLowerCase();
  if (siteRules[h]) return siteRules[h];
  let idx = h.indexOf(".");
  while (idx > 0) {
    h = h.slice(idx + 1);
    if (siteRules[h]) return siteRules[h];
    idx = h.indexOf(".");
  }
  return null;
}

function isLocalUrl(urlStr) {
  return urlStr.startsWith("http://127.0.0.1:") ||
         urlStr.startsWith("http://localhost:") ||
         urlStr.startsWith("about:") ||
         urlStr.startsWith("moz-extension:");
}

function isCloudflareChallengeUrl(urlStr) {
  if (!urlStr) return false;
  const low = urlStr.toLowerCase();
  if (low.includes("/cdn-cgi/challenge-platform") ||
      low.includes("/cdn-cgi/l/chk_") ||
      low.includes("__cf_chl_") ||
      low.includes("/cdn-cgi/turnstile/")) {
    return true;
  }
  try {
    const h = new URL(urlStr).hostname.toLowerCase();
    return h === "challenges.cloudflare.com" ||
           h.endsWith(".challenges.cloudflare.com") ||
           h === "static.cloudflareinsights.com" ||
           h === "cloudflare.com" ||
           h.endsWith(".cloudflare.com");
  } catch (e) {
    return false;
  }
}

function cleanTrackingUrl(rawUrl) {
  if (!stripParams || rawMode) return null;
  try {
    const u = new URL(rawUrl);
    if (!u.search) return null;
    const stripPrefixes = ["utm_"];
    const stripExact = new Set([
      "fbclid", "fb_action_ids", "fb_action_types", "fb_source", "fb_ref",
      "gclid", "dclid", "gbraid", "wbraid", "msclkid",
      "igsh", "igshid", "mc_eid", "mc_cid", "mkt_tok",
      "_hsenc", "_hsmi", "yclid", "ysclid", "ttclid", "twclid",
      "ref_src", "si", "vero_id", "icid", "s_cid",
      "oly_enc_id", "oly_anon_id", "ck_subscriber_id", "spm", "scm", "_openstat"
    ]);
    let changed = false;
    for (const key of Array.from(u.searchParams.keys())) {
      const lk = key.toLowerCase();
      if (stripExact.has(lk) || stripPrefixes.some(p => lk.startsWith(p))) {
        u.searchParams.delete(key);
        changed = true;
      }
    }
    return changed ? u.toString() : null;
  } catch (e) {
    return null;
  }
}

function notifyBlocked(host, kind) {
  if (nativePort) {
    try {
      nativePort.postMessage({ type: "blocked", host: host || "", kind: kind || "TRACKER" });
    } catch (e) {}
  }
}

async function registerDynamicConfigScript() {
  try {
    if (dynScriptHandle) {
      await dynScriptHandle.unregister();
      dynScriptHandle = null;
    }
    if (browser.contentScripts && browser.contentScripts.register) {
      const jsonCfg = JSON.stringify(shieldCfg);
      dynScriptHandle = await browser.contentScripts.register({
        matches: ["<all_urls>"],
        js: [{ code: "try{window.wrappedJSObject.__MSF_CFG=" + jsonCfg + ";}catch(e){}" }],
        runAt: "document_start",
        allFrames: true,
        matchAboutBlank: true
      });
    }
  } catch (e) {}
}

// Per-Browser SOCKS5 / HTTP Proxy Routing (never bypasses localhost portal)
try {
  if (browser.proxy && browser.proxy.onRequest) {
    browser.proxy.onRequest.addListener(
      function(details) {
        if (!proxyCfg || !proxyCfg.enabled || !proxyCfg.host || !proxyCfg.port) {
          return { type: "direct" };
        }
        const u = details && details.url ? details.url : "";
        if (isLocalUrl(u)) return { type: "direct" };
        return {
          type: proxyCfg.type === "http" ? "http" : "socks",
          host: proxyCfg.host,
          port: Number(proxyCfg.port),
          proxyDNS: proxyCfg.proxyDNS !== false
        };
      },
      { urls: ["<all_urls>"] }
    );
  }
} catch (e) {}

browser.webRequest.onBeforeRequest.addListener(
  function(details) {
    if (rawMode) return {};
    const urlStr = details.url || "";
    if (!urlStr || isLocalUrl(urlStr)) return {};
    if (isCloudflareChallengeUrl(urlStr) ||
        isCloudflareChallengeUrl(details.originUrl || "") ||
        isCloudflareChallengeUrl(details.documentUrl || "")) {
      return {};
    }

    let parsed;
    try { parsed = new URL(urlStr); } catch (e) { return {}; }
    const host = parsed.hostname.toLowerCase();
    const docHost = (() => {
      try { return new URL(details.documentUrl || details.originUrl || urlStr).hostname.toLowerCase(); } catch (e) { return host; }
    })();
    const rule = getSiteRuleForHost(docHost);
    if (rule === "raw") return {};

    if (isHostMatched(host, whitelistDomains)) return {};

    if (blockerEnabled) {
      if (!cfBypass && rule !== "cf_fix" && blockBeacons && (details.type === "beacon" || details.type === "ping")) {
        notifyBlocked(host, "BEACON");
        return { cancel: true };
      }

      if (isHostMatched(host, blockedDomains)) {
        notifyBlocked(host, details.type === "main_frame" ? "VPN_BLOCKLIST" : "FILTER_LIST");
        return { cancel: true };
      }
      if (details.type !== "main_frame") {
        const pathLower = (parsed.pathname || "").toLowerCase();
        if (pathLower.includes("/fpjs") || pathLower.includes("fingerprint2") ||
            pathLower.includes("/fbevents.js") || pathLower.includes("/gtag/js")) {
          notifyBlocked(host, "FP_SCRIPT");
          return { cancel: true };
        }
      }
    }

    if (details.method === "GET" && (
          details.type === "main_frame" || details.type === "sub_frame" ||
          details.type === "xmlhttprequest" || details.type === "image" ||
          details.type === "script" || details.type === "other")) {
      const cleaned = cleanTrackingUrl(urlStr);
      if (cleaned && cleaned !== urlStr) {
        notifyBlocked(host, "QUERY_STRIP");
        return { redirectUrl: cleaned };
      }
    }
    return {};
  },
  { urls: ["<all_urls>"] },
  ["blocking"]
);

browser.webRequest.onBeforeSendHeaders.addListener(
  function(details) {
    if (rawMode || cfBypass) return {};
    const urlStr = details.url || "";
    if (!urlStr || isLocalUrl(urlStr)) return {};
    if (isCloudflareChallengeUrl(urlStr) ||
        isCloudflareChallengeUrl(details.originUrl || "") ||
        isCloudflareChallengeUrl(details.documentUrl || "")) {
      return {};
    }
    const headers = details.requestHeaders || [];
    let reqHost = "";
    try { reqHost = new URL(urlStr).hostname.toLowerCase(); } catch (e) {}
    const rule = getSiteRuleForHost(reqHost);
    if (rule === "raw" || rule === "cf_fix") return {};

    const out = [];
    let hasGpc = false;
    let hasDnt = false;
    const chStripSet = new Set([
      "sec-ch-ua-model", "sec-ch-ua-platform-version", "sec-ch-ua-full-version",
      "sec-ch-ua-full-version-list", "sec-ch-ua-arch", "sec-ch-ua-bitness",
      "sec-ch-ua-wow64", "sec-ch-viewport-width", "device-memory", "viewport-width"
    ]);
    for (const h of headers) {
      const nameL = h.name.toLowerCase();
      if (nameL === "x-client-data") continue;
      if (stripClientHints && chStripSet.has(nameL)) continue;
      if (nameL === "sec-gpc") { h.value = "1"; hasGpc = true; }
      if (nameL === "dnt") { h.value = "1"; hasDnt = true; }
      if (nameL === "user-agent" && shieldCfg.customUa) {
        h.value = String(shieldCfg.customUa);
      }
      if (uniformHeaders && shieldCfg.uniformLang && nameL === "accept-language") {
        const lng = shieldCfg.lang || "en-US";
        const base = lng.split("-")[0];
        h.value = base && base !== lng ? (lng + "," + base + ";q=0.9,en;q=0.7") : (lng + ";q=0.9,en;q=0.7");
      }
      if (trimReferer && nameL === "referer" && h.value) {
        try {
          const refU = new URL(h.value);
          if (refU.hostname.toLowerCase() !== reqHost) {
            h.value = refU.origin + "/";
          }
        } catch (e) {}
      }
      out.push(h);
    }
    if (!hasGpc) out.push({ name: "Sec-GPC", value: "1" });
    if (!hasDnt) out.push({ name: "DNT", value: "1" });
    return { requestHeaders: out };
  },
  { urls: ["<all_urls>"] },
  ["blocking", "requestHeaders"]
);

// Mini DevTools live HTTP header recorder
try {
  browser.webRequest.onHeadersReceived.addListener(
    function(details) {
      const u = details.url || "";
      if (!u || isLocalUrl(u)) return;
      if (details.type === "main_frame" || details.type === "sub_frame" || details.type === "xmlhttprequest") {
        const hdrMap = {};
        if (Array.isArray(details.responseHeaders)) {
          for (const h of details.responseHeaders) {
            hdrMap[h.name] = h.value;
          }
        }
        netHeaderLogs.unshift({
          url: u.slice(0, 140),
          status: details.statusCode || 0,
          type: details.type,
          headers: hdrMap
        });
        if (netHeaderLogs.length > 35) netHeaderLogs.pop();
      }
    },
    { urls: ["<all_urls>"] },
    ["responseHeaders"]
  );
} catch (e) {}

async function handleCaptureCookies(msg) {
  const reqId = msg.requestId || "";
  const domain = (msg.domain || "").toLowerCase().trim();
  const wipeAfter = msg.wipeSiteAfter !== false;
  try {
    let all = [];
    const seen = new Set();
    let stores = [];
    try {
      if (browser.cookies.getAllCookieStores) {
        stores = await browser.cookies.getAllCookieStores();
      }
    } catch (e) {}
    const storeIds = stores.length > 0 ? stores.map(s => s.id) : [undefined];
    for (const sid of storeIds) {
      const query = sid ? { storeId: sid } : {};
      if (domain) query.domain = domain;
      try {
        const list = await browser.cookies.getAll(query);
        for (const c of list) {
          const k = (c.storeId || "") + "|" + c.domain + "|" + c.path + "|" + c.name;
          if (!seen.has(k)) {
            seen.add(k);
            all.push(c);
          }
        }
      } catch (e) {}
    }

    if (wipeAfter) {
      for (const c of all) {
        try {
          const host = c.domain.startsWith(".") ? c.domain.slice(1) : c.domain;
          const url = (c.secure ? "https://" : "http://") + host + (c.path || "/");
          await browser.cookies.remove({ url: url, name: c.name, storeId: c.storeId });
        } catch (e) {}
      }
    }

    if (nativePort) {
      nativePort.postMessage({
        type: "cookies_captured",
        requestId: reqId,
        domain: domain,
        cookies: all
      });
    }
  } catch (err) {
    if (nativePort) {
      nativePort.postMessage({
        type: "cookies_captured",
        requestId: reqId,
        domain: domain,
        error: String(err),
        cookies: []
      });
    }
  }
}

async function handleRestoreCookies(msg) {
  const reqId = msg.requestId || "";
  const list = Array.isArray(msg.cookies) ? msg.cookies : [];
  const targetUrl = msg.targetUrl || "";
  let okCount = 0;
  for (const c of list) {
    try {
      const host = (c.domain || "").startsWith(".") ? c.domain.slice(1) : (c.domain || "");
      const url = (c.secure ? "https://" : "http://") + host + (c.path || "/");
      const setObj = {
        url: url,
        name: c.name,
        value: c.value || "",
        path: c.path || "/",
        secure: !!c.secure,
        httpOnly: !!c.httpOnly
      };
      if (!c.hostOnly && c.domain) setObj.domain = c.domain;
      if (c.sameSite) setObj.sameSite = c.sameSite;
      if (typeof c.expirationDate === "number" && c.expirationDate > Date.now() / 1000) {
        setObj.expirationDate = c.expirationDate;
      }
      if (msg.storeId) setObj.storeId = msg.storeId;
      await browser.cookies.set(setObj);
      okCount++;
    } catch (e) {}
  }
  if (nativePort) {
    nativePort.postMessage({
      type: "cookies_restored",
      requestId: reqId,
      count: okCount,
      targetUrl: targetUrl
    });
  }
}

async function handleDumpNetLog(msg) {
  const reqId = msg.requestId || "";
  let domSnap = null;
  try {
    if (browser.tabs && browser.tabs.executeScript) {
      const res = await browser.tabs.executeScript({
        code: "JSON.stringify({url:location.href,title:document.title,cookie:document.cookie,localKeys:Object.keys(localStorage||{}),sessionKeys:Object.keys(sessionStorage||{}),scripts:Array.from(document.scripts).slice(0,25).map(s=>s.src||'inline').filter(Boolean)})"
      });
      if (res && res[0]) domSnap = JSON.parse(res[0]);
    }
  } catch (e) {}
  if (nativePort) {
    nativePort.postMessage({
      type: "devtools_dump",
      requestId: reqId,
      netLogs: netHeaderLogs.slice(0, 20),
      dom: domSnap
    });
  }
}

function connectNativeBridge() {
  try {
    nativePort = browser.runtime.connectNative("msf_shield");
    nativePort.onMessage.addListener(function(msg) {
      if (!msg || typeof msg !== "object") return;
      if (msg.type === "config") {
        rawMode = msg.rawMode === true;
        cfBypass = !rawMode && msg.cfBypass === true;
        blockerEnabled = !rawMode && msg.blockerEnabled !== false;
        stripParams = !rawMode && msg.stripParams !== false;
        blockBeacons = !rawMode && !cfBypass && msg.blockBeacons !== false;
        uniformHeaders = !rawMode && !cfBypass && msg.uniformHeaders !== false;
        trimReferer = !rawMode && !cfBypass && msg.trimReferer !== false;
        stripClientHints = !rawMode && !cfBypass && msg.stripClientHints !== false;
        if (msg.proxy) {
          proxyCfg = Object.assign({ enabled: false, type: "socks", host: "127.0.0.1", port: 9050, proxyDNS: true }, msg.proxy);
        }
        if (msg.siteRules && typeof msg.siteRules === "object") {
          siteRules = msg.siteRules;
        }
        if (msg.shield) {
          shieldCfg = Object.assign({}, shieldCfg, msg.shield);
        }
        shieldCfg.rawMode = rawMode;
        shieldCfg.cfBypass = cfBypass;
        shieldCfg.cosmeticHide = blockerEnabled && !cfBypass;
        shieldCfg.siteRules = siteRules;
        if (Array.isArray(msg.whitelist)) {
          whitelistDomains = new Set(msg.whitelist.map(x => String(x).toLowerCase()));
        }
        browser.storage.local.set({ msf_cfg: shieldCfg }).catch(() => {});
        registerDynamicConfigScript();
      } else if (msg.type === "rules_chunk") {
        if (msg.reset) blockedDomains.clear();
        if (Array.isArray(msg.domains)) {
          for (const d of msg.domains) blockedDomains.add(String(d).toLowerCase());
        }
      } else if (msg.type === "capture_cookies") {
        handleCaptureCookies(msg);
      } else if (msg.type === "restore_cookies") {
        handleRestoreCookies(msg);
      } else if (msg.type === "get_devtools_dump") {
        handleDumpNetLog(msg);
      } else if (msg.type === "autofill_login") {
        handleAutofillLogin(msg);
      }
    });
    nativePort.onDisconnect.addListener(function() {
      nativePort = null;
      setTimeout(connectNativeBridge, 2000);
    });
    nativePort.postMessage({ type: "ready" });
  } catch (e) {}
}

async function handleAutofillLogin(msg) {
  try {
    if (!browser.tabs || !browser.tabs.executeScript) return;
    const uJson = JSON.stringify(msg.username || "");
    const pJson = JSON.stringify(msg.password || "");
    const code = "(function(){try{"
      + "const u=" + uJson + ",p=" + pJson + ";"
      + "const setVal=(el,v)=>{if(!el)return;el.focus();const d=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value');"
      + "if(d&&d.set)d.set.call(el,v);else el.value=v;el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));};"
      + "const pw=document.querySelector(\"input[type='password']\");"
      + "const scope=(pw&&pw.form)||document;"
      + "const usr=scope.querySelector(\"input[type='email'],input[autocomplete='username'],input[name*='user' i],input[name*='email' i],input[name*='login' i],input[type='text']\");"
      + "if(usr&&u)setVal(usr,u);"
      + "if(pw&&p)setVal(pw,p);"
      + "}catch(e){}})();";
    await browser.tabs.executeScript({ code: code });
  } catch (e) {}
}

try {
  browser.runtime.onMessage.addListener(function(msg) {
    if (msg && msg.msfLoginCapture && nativePort) {
      nativePort.postMessage({
        type: "login_captured",
        url: msg.url || "",
        username: msg.username || "",
        password: msg.password || ""
      });
    }
  });
} catch (e) {}

registerDynamicConfigScript();
connectNativeBridge();
