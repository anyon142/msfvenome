"use strict";

(function() {
  try {
    const win = window.wrappedJSObject || window;
    const cfg = win.__MSF_CFG || {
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
      cosmeticHide: false
    };

    const isCfFrame = function() {
      try {
        const h = (win.location && win.location.hostname ? win.location.hostname : "").toLowerCase();
        const p = (win.location && win.location.pathname ? win.location.pathname : "").toLowerCase();
        const s = (win.location && win.location.search ? win.location.search : "").toLowerCase();
        const ref = (win.document && win.document.referrer ? win.document.referrer : "").toLowerCase();
        return h === "challenges.cloudflare.com" ||
               h.endsWith(".challenges.cloudflare.com") ||
               p.startsWith("/cdn-cgi/") ||
               s.includes("__cf_chl_") ||
               ref.includes("challenges.cloudflare.com");
      } catch (e) {
        return false;
      }
    };

    // Bypass fingerprint & WebRTC/Canvas hooks in Raw Mode, CF Bypass Mode, or Cloudflare Challenge frames
    const curHost = (win.location && win.location.hostname ? win.location.hostname : "").toLowerCase();
    let perSiteMode = null;
    if (cfg.siteRules && curHost) {
      let h = curHost;
      while (h) {
        if (cfg.siteRules[h]) { perSiteMode = cfg.siteRules[h]; break; }
        const idx = h.indexOf(".");
        if (idx < 0) break;
        h = h.slice(idx + 1);
      }
    }
    if (cfg.rawMode === true || cfg.cfBypass === true || perSiteMode === "raw" || perSiteMode === "cf_fix" || isCfFrame()) {
      return;
    }

    const defineNativeProp = function(target, prop, valueObj) {
      try {
        const desc = typeof cloneInto === "function" ? cloneInto(valueObj, win, { cloneFunctions: true }) : valueObj;
        win.Object.defineProperty(target, prop, desc);
      } catch (e) {}
    };

    const makeNativeFn = function(fn, name) {
      if (typeof exportFunction === "function") {
        return exportFunction(fn, win, { defineAs: name || "" });
      }
      return fn;
    };

    const navProto = (win.Navigator && win.Navigator.prototype) ? win.Navigator.prototype : win.navigator;

    const mixSeed = function(a, b) {
      let x = ((a >>> 0) ^ Math.imul((b >>> 0) + 1, 0x9e3779b1)) >>> 0;
      x = Math.imul(x ^ (x >>> 16), 0x85ebca6b) >>> 0;
      x = Math.imul(x ^ (x >>> 13), 0xc2b2ae35) >>> 0;
      return (x ^ (x >>> 16)) >>> 0;
    };
    const sessionSeed = (Number(cfg.sessionSeed) || 48271) >>> 0;

    // 1. WebRTC Leak Protection (runs at document_start across all frames)
    if (cfg.blockWebRtc) {
      const blockedRtc = makeNativeFn(function() {
        throw new win.DOMException("WebRTC disabled by MSFVENOME Shield", "NotAllowedError");
      });
      defineNativeProp(win, "RTCPeerConnection", { value: blockedRtc, writable: false, configurable: false });
      defineNativeProp(win, "webkitRTCPeerConnection", { value: blockedRtc, writable: false, configurable: false });
      defineNativeProp(win, "mozRTCPeerConnection", { value: blockedRtc, writable: false, configurable: false });
      defineNativeProp(win, "RTCDataChannel", { value: blockedRtc, writable: false, configurable: false });
      const mdTarget = (win.MediaDevices && win.MediaDevices.prototype)
        ? win.MediaDevices.prototype
        : (win.navigator && win.navigator.mediaDevices ? win.navigator.mediaDevices : null);
      if (mdTarget) {
        defineNativeProp(mdTarget, "getUserMedia", {
          value: makeNativeFn(function() {
            return win.Promise.reject(new win.DOMException("Permission denied", "NotAllowedError"));
          }, "getUserMedia"),
          configurable: true
        });
        defineNativeProp(mdTarget, "enumerateDevices", {
          value: makeNativeFn(function() {
            return win.Promise.resolve(typeof cloneInto === "function" ? cloneInto([], win) : []);
          }, "enumerateDevices"),
          configurable: true
        });
      }
    }

    // 2. Smart Profile Sync on Navigator.prototype (zero own-key footprint on navigator instance)
    if (navProto) {
      defineNativeProp(navProto, "sendBeacon", {
        value: makeNativeFn(function() { return true; }, "sendBeacon"),
        configurable: true
      });

      const resolvedPlatform = cfg.platform || (
        cfg.uaProfile === "linux" ? "Linux x86_64" :
        (cfg.uaProfile === "win" || cfg.uaProfile === "rfp_win") ? "Win32" :
        (cfg.uaProfile === "iphone") ? "iPhone" : "Linux armv8l"
      );
      defineNativeProp(navProto, "platform", {
        get: makeNativeFn(function() { return resolvedPlatform; }),
        configurable: true
      });
      if (cfg.customUa && String(cfg.customUa).length > 10) {
        const fakeUa = String(cfg.customUa);
        const fakeAppVer = fakeUa.replace(/^Mozilla\//, "");
        defineNativeProp(navProto, "userAgent", {
          get: makeNativeFn(function() { return fakeUa; }),
          configurable: true
        });
        defineNativeProp(navProto, "appVersion", {
          get: makeNativeFn(function() { return fakeAppVer; }),
          configurable: true
        });
      }
    }

    // 3. Geolocation Spoof / Block (on Navigator.prototype)
    if (cfg.geoMode === "spoof" && navProto) {
      const fakeCoords = {
        latitude: Number(cfg.geoLat) || 47.3769,
        longitude: Number(cfg.geoLon) || 8.5417,
        accuracy: 25,
        altitude: null,
        altitudeAccuracy: null,
        heading: null,
        speed: null
      };
      const fakeGeo = {
        getCurrentPosition: makeNativeFn(function(ok) {
          if (typeof ok === "function") {
            const res = typeof cloneInto === "function"
              ? cloneInto({ coords: fakeCoords, timestamp: Date.now() }, win)
              : { coords: fakeCoords, timestamp: Date.now() };
            win.setTimeout(makeNativeFn(function() { ok(res); }), 12);
          }
        }, "getCurrentPosition"),
        watchPosition: makeNativeFn(function(ok) {
          if (typeof ok === "function") {
            const res = typeof cloneInto === "function"
              ? cloneInto({ coords: fakeCoords, timestamp: Date.now() }, win)
              : { coords: fakeCoords, timestamp: Date.now() };
            win.setTimeout(makeNativeFn(function() { ok(res); }), 12);
          }
          return 1;
        }, "watchPosition"),
        clearWatch: makeNativeFn(function() {}, "clearWatch")
      };
      const geoProxy = typeof cloneInto === "function" ? cloneInto(fakeGeo, win, { cloneFunctions: true }) : fakeGeo;
      defineNativeProp(navProto, "geolocation", {
        get: makeNativeFn(function() { return geoProxy; }),
        configurable: true
      });
    } else if (cfg.geoMode === "block" && navProto) {
      const denyGeo = {
        getCurrentPosition: makeNativeFn(function(ok, err) {
          if (typeof err === "function") {
            err(typeof cloneInto === "function" ? cloneInto({ code: 1, message: "Denied" }, win) : { code: 1, message: "Denied" });
          }
        }, "getCurrentPosition"),
        watchPosition: makeNativeFn(function(ok, err) {
          if (typeof err === "function") {
            err(typeof cloneInto === "function" ? cloneInto({ code: 1, message: "Denied" }, win) : { code: 1, message: "Denied" });
          }
          return 0;
        }, "watchPosition"),
        clearWatch: makeNativeFn(function() {}, "clearWatch")
      };
      const denyProxy = typeof cloneInto === "function" ? cloneInto(denyGeo, win, { cloneFunctions: true }) : denyGeo;
      defineNativeProp(navProto, "geolocation", {
        get: makeNativeFn(function() { return denyProxy; }),
        configurable: true
      });
    }

    // 4. Coherent Language & Timezone Normalization (Navigator.prototype + Intl/Date)
    if (cfg.uniformLang && navProto) {
      const targetLang = String(cfg.lang || "en-US");
      const baseLang = targetLang.split("-")[0];
      const langArrRaw = baseLang && baseLang !== targetLang && baseLang !== "en"
        ? [targetLang, baseLang, "en-US"]
        : (baseLang && baseLang !== targetLang ? [targetLang, baseLang] : [targetLang]);
      const langs = typeof cloneInto === "function" ? cloneInto(langArrRaw, win) : langArrRaw;
      defineNativeProp(navProto, "language", { get: makeNativeFn(function() { return targetLang; }), configurable: true });
      defineNativeProp(navProto, "languages", { get: makeNativeFn(function() { return langs; }), configurable: true });
    }
    if (cfg.tzId && cfg.tzId !== "real" && win.Intl && win.Intl.DateTimeFormat) {
      const origRO = win.Intl.DateTimeFormat.prototype.resolvedOptions;
      const safeTz = String(cfg.tzId);
      const offMin = Number(cfg.tzOffset) || 0;
      defineNativeProp(win.Intl.DateTimeFormat.prototype, "resolvedOptions", {
        value: makeNativeFn(function() {
          const obj = origRO.apply(this, arguments);
          try { obj.timeZone = safeTz; } catch (e) {}
          return obj;
        }, "resolvedOptions"),
        configurable: true
      });
      defineNativeProp(win.Date.prototype, "getTimezoneOffset", {
        value: makeNativeFn(function() { return offMin; }, "getTimezoneOffset"),
        configurable: true
      });
    }

    // 5. Hardware, Battery, Connection & Speech Synthesis Normalization on Navigator.prototype
    // Do NOT define navigator.deviceMemory on Gecko (absent natively; adding it triggers lie detectors).
    if (cfg.hwSpoof && navProto) {
      const fakeCores = Number(cfg.hwCores) > 0 ? Number(cfg.hwCores) : 4;
      defineNativeProp(navProto, "hardwareConcurrency", {
        get: makeNativeFn(function() { return fakeCores; }),
        configurable: true
      });
      defineNativeProp(navProto, "doNotTrack", {
        get: makeNativeFn(function() { return "1"; }),
        configurable: true
      });
      defineNativeProp(navProto, "globalPrivacyControl", {
        get: makeNativeFn(function() { return true; }),
        configurable: true
      });
      defineNativeProp(navProto, "getBattery", {
        value: makeNativeFn(function() {
          const b = { charging: true, chargingTime: 0, dischargingTime: Infinity, level: 1.0 };
          return win.Promise.resolve(typeof cloneInto === "function" ? cloneInto(b, win) : b);
        }, "getBattery"),
        configurable: true
      });
      const fakeNet = typeof cloneInto === "function"
        ? cloneInto({ effectiveType: "4g", rtt: 100, downlink: 10, saveData: false, onchange: null }, win)
        : { effectiveType: "4g", rtt: 100, downlink: 10, saveData: false, onchange: null };
      defineNativeProp(navProto, "connection", {
        get: makeNativeFn(function() { return fakeNet; }),
        configurable: true
      });
      // WebGPU Masking (prevents GPU adapter hardware fingerprinting)
      defineNativeProp(navProto, "gpu", {
        get: makeNativeFn(function() { return undefined; }),
        configurable: true
      });
      if (typeof navProto.getGamepads === "function") {
        defineNativeProp(navProto, "getGamepads", {
          value: makeNativeFn(function() {
            return typeof cloneInto === "function" ? cloneInto([], win) : [];
          }, "getGamepads"),
          configurable: true
        });
      }
      if (win.Permissions && win.Permissions.prototype && typeof win.Permissions.prototype.query === "function") {
        const origPermQuery = win.Permissions.prototype.query;
        defineNativeProp(win.Permissions.prototype, "query", {
          value: makeNativeFn(function(desc) {
            try {
              const nm = desc && desc.name ? String(desc.name).toLowerCase() : "";
              if (nm === "geolocation" || nm === "notifications" || nm === "camera" || nm === "microphone") {
                const st = typeof cloneInto === "function"
                  ? cloneInto({ state: "prompt", onchange: null }, win)
                  : { state: "prompt", onchange: null };
                return win.Promise.resolve(st);
              }
            } catch (e) {}
            return origPermQuery.apply(this, arguments);
          }, "query"),
          configurable: true
        });
      }
    }
    if (win.speechSynthesis && typeof win.speechSynthesis.getVoices === "function") {
      defineNativeProp(win.speechSynthesis, "getVoices", {
        value: makeNativeFn(function() {
          return typeof cloneInto === "function" ? cloneInto([], win) : [];
        }, "getVoices"),
        configurable: true
      });
    }

    // 6. WebGL Renderer/Vendor Masking + Max-Strict Per-Session readPixels Noise
    const maskWebGlProto = function(proto) {
      if (!proto) return;
      if (cfg.maskWebGl && typeof proto.getParameter === "function") {
        const origGetParam = proto.getParameter;
        const glVen = String(cfg.webglVendor || "Mozilla");
        const glRen = String(cfg.webglRenderer || "Mozilla");
        defineNativeProp(proto, "getParameter", {
          value: makeNativeFn(function(pname) {
            if (pname === 0x9245 || pname === 0x1F00) return glVen;
            if (pname === 0x9246 || pname === 0x1F01) return glRen;
            return origGetParam.apply(this, arguments);
          }, "getParameter"),
          configurable: true
        });
      }
      if (cfg.maskCanvasNoise && typeof proto.readPixels === "function") {
        const origReadPixels = proto.readPixels;
        defineNativeProp(proto, "readPixels", {
          value: makeNativeFn(function(x, y, width, height, format, type, pixels) {
            const ret = origReadPixels.apply(this, arguments);
            try {
              const buf = pixels && pixels.length >= 4 ? pixels : (arguments.length >= 7 ? arguments[6] : null);
              if (buf && buf.length >= 4) {
                const len = buf.length;
                for (let s = 0; s < 3; s++) {
                  const pIdx = mixSeed(sessionSeed, ((width | 1) * (s + 3)) + (height | 1)) % len;
                  if (buf instanceof Float32Array) {
                    const delta = (((mixSeed(sessionSeed, s + 11) % 7) + 1) * 1e-4);
                    buf[pIdx] = buf[pIdx] + delta;
                  } else {
                    const bit = 1 << (mixSeed(sessionSeed, s + 19) % 2);
                    buf[pIdx] = buf[pIdx] ^ bit;
                  }
                }
              }
            } catch (e) {}
            return ret;
          }, "readPixels"),
          configurable: true
        });
      }
    };
    if (win.WebGLRenderingContext) maskWebGlProto(win.WebGLRenderingContext.prototype);
    if (win.WebGL2RenderingContext) maskWebGlProto(win.WebGL2RenderingContext.prototype);

    // 7. Screen Bucket & Font Pack Coherent Spoofing
    if (cfg.screenNormalize && win.screen) {
      const isDesk = cfg.screenMode === "desktop";
      const sw = Number(cfg.screenW) > 0 ? Number(cfg.screenW) : (isDesk ? 1920 : 360);
      const sh = Number(cfg.screenH) > 0 ? Number(cfg.screenH) : (isDesk ? 1080 : 800);
      const dpr = Number(cfg.screenDpr) > 0 ? Number(cfg.screenDpr) : (isDesk ? 1 : 2);
      const scrTarget = (win.Screen && win.Screen.prototype) ? win.Screen.prototype : win.screen;
      defineNativeProp(scrTarget, "width", { get: makeNativeFn(function() { return sw; }), configurable: true });
      defineNativeProp(scrTarget, "height", { get: makeNativeFn(function() { return sh; }), configurable: true });
      defineNativeProp(scrTarget, "availWidth", { get: makeNativeFn(function() { return sw; }), configurable: true });
      defineNativeProp(scrTarget, "availHeight", { get: makeNativeFn(function() { return sh; }), configurable: true });
      defineNativeProp(scrTarget, "colorDepth", { get: makeNativeFn(function() { return 24; }), configurable: true });
      defineNativeProp(scrTarget, "pixelDepth", { get: makeNativeFn(function() { return 24; }), configurable: true });
      defineNativeProp(win, "devicePixelRatio", { get: makeNativeFn(function() { return dpr; }), configurable: true });
    }
    if (cfg.fontPack && win.document && win.document.fonts && win.FontFaceSet && win.FontFaceSet.prototype) {
      const packMap = {
        win: ["segoe ui", "consolas", "calibri", "cambria", "tahoma", "arial", "times new roman", "courier new", "verdana", "georgia"],
        mac: ["sf pro", "sf mono", "helvetica neue", "menlo", "san francisco", "avenir", "helvetica", "arial", "times", "courier"],
        linux: ["ubuntu", "liberation sans", "dejavu sans", "noto sans", "cantarell", "free sans", "monospace", "sans-serif"],
        android: ["roboto", "noto sans", "droid sans", "droid serif", "sans-serif", "monospace"],
        ios: ["sf pro text", "sf pro display", "avenir next", "menlo", "helvetica neue", "helvetica", "san francisco"]
      };
      const allow = new Set(packMap[String(cfg.fontPack)] || packMap.android);
      const origCheck = win.FontFaceSet.prototype.check;
      if (typeof origCheck === "function") {
        defineNativeProp(win.FontFaceSet.prototype, "check", {
          value: makeNativeFn(function(fontSpec, text) {
            try {
              const parts = String(fontSpec || "").toLowerCase().split(/["']/);
              for (const p of parts) {
                const fam = p.trim();
                if (fam.length > 2 && !fam.includes("px") && !fam.includes("pt") && !fam.includes("bold")) {
                  let ok = false;
                  for (const a of allow) { if (fam.includes(a)) { ok = true; break; } }
                  if (!ok) return false;
                }
              }
            } catch (e) {}
            return origCheck.apply(this, arguments);
          }, "check"),
          configurable: true
        });
      }
    }

    // 8. Max-Strict Per-Session Changing Canvas & Audio Micro-Noise
    if (cfg.maskCanvasNoise && win.HTMLCanvasElement && win.CanvasRenderingContext2D) {
      const origToDataURL = win.HTMLCanvasElement.prototype.toDataURL;
      const origGetImageData = win.CanvasRenderingContext2D.prototype.getImageData;
      const injectImageDataNoise = function(img) {
        if (!img || !img.data || img.data.length < 4) return;
        const len = img.data.length;
        const taps = Math.min(6, Math.max(2, len >> 6));
        for (let t = 0; t < taps; t++) {
          const pxIdx = (mixSeed(sessionSeed, (len + t * 13)) % (len >> 2)) << 2;
          const ch = mixSeed(sessionSeed, t + 5) % 3;
          const sign = (mixSeed(sessionSeed, t + 29) & 1) ? 1 : -1;
          const v = img.data[pxIdx + ch];
          img.data[pxIdx + ch] = v === 255 ? 254 : (v === 0 ? 1 : v + sign);
        }
      };

      defineNativeProp(win.CanvasRenderingContext2D.prototype, "getImageData", {
        value: makeNativeFn(function(sx, sy, sw, sh) {
          const img = origGetImageData.apply(this, arguments);
          try {
            injectImageDataNoise(img);
          } catch (e) {}
          return img;
        }, "getImageData"),
        configurable: true
      });

      // Hidden Font-Metric / measureText micro-jitter per session
      if (typeof win.CanvasRenderingContext2D.prototype.measureText === "function") {
        const origMeasureText = win.CanvasRenderingContext2D.prototype.measureText;
        const textDelta = ((mixSeed(sessionSeed, 71) % 7) - 3) * 0.0001;
        defineNativeProp(win.CanvasRenderingContext2D.prototype, "measureText", {
          value: makeNativeFn(function(text) {
            const m = origMeasureText.apply(this, arguments);
            try {
              const w = m.width;
              return new win.Proxy(m, typeof cloneInto === "function" ? cloneInto({
                get: function(target, prop) {
                  if (prop === "width") return w + textDelta;
                  const val = target[prop];
                  return typeof val === "function" ? val.bind(target) : val;
                }
              }, win, { cloneFunctions: true }) : {
                get: function(target, prop) {
                  if (prop === "width") return w + textDelta;
                  const val = target[prop];
                  return typeof val === "function" ? val.bind(target) : val;
                }
              });
            } catch (e) {
              return m;
            }
          }, "measureText"),
          configurable: true
        });
      }

      // DOMRect Font-Metric Entropy Jitter (Element.getBoundingClientRect)
      if (win.Element && win.Element.prototype && typeof win.Element.prototype.getBoundingClientRect === "function") {
        const origRect = win.Element.prototype.getBoundingClientRect;
        const rectEps = ((mixSeed(sessionSeed, 97) % 5) + 1) * 0.00001;
        defineNativeProp(win.Element.prototype, "getBoundingClientRect", {
          value: makeNativeFn(function() {
            const r = origRect.apply(this, arguments);
            try {
              const obj = {
                x: r.x + rectEps, y: r.y, top: r.top, right: r.right + rectEps,
                bottom: r.bottom, left: r.left + rectEps, width: r.width + rectEps, height: r.height
              };
              return typeof cloneInto === "function" ? cloneInto(obj, win) : obj;
            } catch (e) {
              return r;
            }
          }, "getBoundingClientRect"),
          configurable: true
        });
      }

      defineNativeProp(win.HTMLCanvasElement.prototype, "toDataURL", {
        value: makeNativeFn(function() {
          try {
            const w = this.width | 0;
            const h = this.height | 0;
            if (w > 0 && h > 0 && w <= 4096 && h <= 4096 && win.document && win.document.createElement) {
              const tmp = win.document.createElement("canvas");
              tmp.width = w;
              tmp.height = h;
              const tctx = tmp.getContext("2d");
              if (tctx) {
                tctx.drawImage(this, 0, 0);
                const x = mixSeed(sessionSeed, w * 7 + h) % w;
                const y = mixSeed(sessionSeed, h * 11 + w) % h;
                const px = origGetImageData.call(tctx, x, y, 1, 1);
                if (px && px.data && px.data.length >= 4) {
                  const ch = mixSeed(sessionSeed, w ^ h) % 3;
                  px.data[ch] = px.data[ch] === 255 ? 254 : (px.data[ch] ^ 1);
                  tctx.putImageData(px, x, y);
                  return origToDataURL.apply(tmp, arguments);
                }
              }
            }
          } catch (e) {}
          return origToDataURL.apply(this, arguments);
        }, "toDataURL"),
        configurable: true
      });
    }

    if (cfg.maskAudioNoise && win.AudioBuffer && win.AudioBuffer.prototype.getChannelData) {
      const origGetChannel = win.AudioBuffer.prototype.getChannelData;
      const noisyBuffers = new WeakSet();
      defineNativeProp(win.AudioBuffer.prototype, "getChannelData", {
        value: makeNativeFn(function(channel) {
          const arr = origGetChannel.apply(this, arguments);
          try {
            if (arr && arr.length > 0 && !noisyBuffers.has(arr)) {
              noisyBuffers.add(arr);
              const taps = Math.min(4, arr.length);
              for (let k = 0; k < taps; k++) {
                const idx = mixSeed(sessionSeed, ((channel || 0) * 31) + k) % arr.length;
                const sign = (mixSeed(sessionSeed, k + 9) & 1) ? 1 : -1;
                const mag = ((mixSeed(sessionSeed, k + 17) % 19) + 3) * 1e-7;
                arr[idx] = arr[idx] + sign * mag;
              }
            }
          } catch (e) {}
          return arr;
        }, "getChannelData"),
        configurable: true
      });
    }

    // 9. Document-start Location & Anchor Query Parameter Cleaner (fbclid, gclid, msclkid, utm_*, etc.)
    const stripExactDom = new Set([
      "fbclid", "fb_action_ids", "fb_action_types", "fb_source", "fb_ref",
      "gclid", "dclid", "gbraid", "wbraid", "msclkid",
      "igsh", "igshid", "mc_eid", "mc_cid", "mkt_tok",
      "_hsenc", "_hsmi", "yclid", "ysclid", "ttclid", "twclid",
      "ref_src", "si", "vero_id", "icid", "s_cid",
      "oly_enc_id", "oly_anon_id", "ck_subscriber_id", "spm", "scm", "_openstat"
    ]);
    const cleanUrlDom = function(raw) {
      try {
        const u = new URL(raw, win.location.href);
        if (!u.search) return null;
        let ch = false;
        for (const k of Array.from(u.searchParams.keys())) {
          const lk = k.toLowerCase();
          if (lk.startsWith("utm_") || stripExactDom.has(lk)) {
            u.searchParams.delete(k);
            ch = true;
          }
        }
        return ch ? u.toString() : null;
      } catch (e) { return null; }
    };
    if (win.location && win.location.search) {
      const cleanedHere = cleanUrlDom(win.location.href);
      if (cleanedHere && cleanedHere !== win.location.href && win.history && typeof win.history.replaceState === "function") {
        try { win.history.replaceState(win.history.state, "", cleanedHere); } catch (e) {}
      }
    }
    document.addEventListener("click", function(ev) {
      try {
        const a = ev.target && ev.target.closest ? ev.target.closest("a[href]") : null;
        if (!a) return;
        const cl = cleanUrlDom(a.href);
        if (cl) a.href = cl;
      } catch (e) {}
    }, true);

    // 10. Cosmetic Ad-Frame Hider (cleans empty sponsored ad boxes when Blocker active)
    if (cfg.cosmeticHide) {
      const injectCosmetic = function() {
        try {
          if (!document.head && !document.documentElement) return;
          if (document.getElementById("msf-cosmetic-hide")) return;
          const st = document.createElement("style");
          st.id = "msf-cosmetic-hide";
          st.textContent = ".adsbygoogle,ins.adsbygoogle,[id^='div-gpt-ad'],[data-ad-slot],[data-ad-client],iframe[src*='doubleclick.net'],iframe[src*='googlesyndication.com']{display:none!important;height:0!important;min-height:0!important;}";
          (document.head || document.documentElement).appendChild(st);
        } catch (e) {}
      };
      if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", injectCosmetic, { once: true });
      } else {
        injectCosmetic();
      }
    }
  } catch (err) {}
})();

// Encrypted Password Vault Auto-Capture (triggers on login/signup form submission)
(function() {
  try {
    if (!location || !location.hostname) return;
    const h = location.hostname.toLowerCase();
    if (h === "127.0.0.1" || h === "localhost") return;

    const findCredsInRoot = function(root) {
      if (!root || !root.querySelectorAll) return null;
      const pwInputs = Array.from(root.querySelectorAll("input[type='password']"));
      const pwEl = pwInputs.find(el => el.value && el.value.length > 0);
      if (!pwEl) return null;
      let user = "";
      const candidates = Array.from(root.querySelectorAll(
        "input[type='email'], input[name*='email' i], input[name*='user' i], input[name*='login' i], input[autocomplete='username'], input[type='text']"
      ));
      for (const c of candidates) {
        if (c !== pwEl && c.value && c.value.trim().length > 0 && c.type !== "hidden") {
          user = c.value.trim();
          break;
        }
      }
      return { username: user, password: pwEl.value };
    };

    let lastSent = "";
    const sendCapture = function(creds) {
      if (!creds || !creds.password) return;
      const sig = h + "|" + creds.username + "|" + creds.password;
      if (sig === lastSent) return;
      lastSent = sig;
      if (typeof browser !== "undefined" && browser.runtime && browser.runtime.sendMessage) {
        browser.runtime.sendMessage({
          msfLoginCapture: true,
          url: location.href,
          username: creds.username,
          password: creds.password
        }).catch(() => {});
      }
    };

    document.addEventListener("submit", function(ev) {
      try {
        const creds = findCredsInRoot(ev.target && ev.target.querySelectorAll ? ev.target : document);
        if (creds) sendCapture(creds);
      } catch (e) {}
    }, true);

    document.addEventListener("change", function(ev) {
      try {
        const t = ev.target;
        if (t && t.tagName === "INPUT" && t.type === "password" && t.value && t.value.length >= 4) {
          const scope = t.form || document;
          const creds = findCredsInRoot(scope);
          if (creds && creds.username) sendCapture(creds);
        }
      } catch (e) {}
    }, true);
  } catch (e) {}
})();
