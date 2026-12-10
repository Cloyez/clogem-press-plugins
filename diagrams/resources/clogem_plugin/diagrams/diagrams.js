/* Copyright (c) 2026 clogem-press contributors. EPL-2.0 (see LICENSE). */
(function () {
  "use strict";

  var CONFIG_ID = "clogem-plugin-diagrams-config";
  var renderSeq = 0;
  var idCounter = 0;
  var inlineInitRe = /%%\{\s*init\s*:[\s\S]*?['"]?theme['"]?\s*:\s*['"]([^'"]+)['"][\s\S]*?\}%%/;
  var yamlFrontmatterRe = /^\s*---[ \t]*\r?\n([\s\S]*?)\r?\n---[ \t]*(?:\r?\n|$)/;
  var yamlThemeRe = /^\s*theme\s*:\s*['"]?([A-Za-z0-9_-]+)['"]?\s*$/m;

  function readConfig() {
    var el = document.getElementById(CONFIG_ID);
    var defaults = { theme: "auto", securityLevel: "strict" };
    if (!el || !el.textContent) return defaults;
    try {
      var parsed = JSON.parse(el.textContent);
      return {
        theme: (parsed && parsed.theme) || "auto",
        securityLevel: (parsed && parsed.securityLevel) || "strict"
      };
    } catch (e) {
      return defaults;
    }
  }

  function currentColorModeTheme() {
    var root = document.documentElement;
    if (!root) return "default";
    var cls = root.classList;
    if (cls.contains("theme-mode-dark")) return "dark";
    if (cls.contains("theme-mode-light") || cls.contains("theme-mode-read")) return "default";
    if (window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches) {
      return "dark";
    }
    return "default";
  }

  function hasInlineTheme(el, code) {
    if (el.hasAttribute("data-inline-theme")) return true;
    if (inlineInitRe.test(code)) return true;
    var fm = yamlFrontmatterRe.exec(code);
    return !!(fm && yamlThemeRe.test(fm[1]));
  }

  function resolveDiagramMode(el, code, cfg) {
    // 1. Inline %%{init:...}%% or YAML config.theme inside diagram source wins
    if (hasInlineTheme(el, code)) {
      return {
        auto: false,
        initTheme: cfg.theme === "auto" ? currentColorModeTheme() : cfg.theme
      };
    }
    // 2. Per-fence attribute override (e.g. ```mermaid theme=forest)
    var fenceTheme = el.getAttribute("data-diagram-theme");
    if (fenceTheme) {
      if (fenceTheme === "auto") {
        return { auto: true, initTheme: currentColorModeTheme() };
      }
      return { auto: false, initTheme: fenceTheme };
    }
    // 3. Global plugin :opts :theme
    if (cfg.theme === "auto") {
      return { auto: true, initTheme: currentColorModeTheme() };
    }
    return { auto: false, initTheme: cfg.theme };
  }

  function cleanupMermaidTempNode(svgId) {
    var stray = document.getElementById("d" + svgId) || document.getElementById(svgId);
    if (stray && !stray.closest(".clogem-diagram") && stray.parentNode) {
      stray.parentNode.removeChild(stray);
    }
  }

  function extractSource(el) {
    var attr = el.getAttribute("data-diagram-code");
    if (attr !== null && attr !== "") return attr;
    var codeEl = el.querySelector(".clogem-diagram__source code");
    var txt = codeEl ? codeEl.textContent : "";
    if (txt) el.setAttribute("data-diagram-code", txt);
    return txt;
  }

  function renderAll(onlyAutoModeChange) {
    var mermaidApi = window.mermaid;
    if (!mermaidApi || typeof mermaidApi.render !== "function") return;

    var cfg = readConfig();
    var nodes = document.querySelectorAll(".clogem-diagram");
    if (!nodes.length) return;

    var token = ++renderSeq;
    var queue = Promise.resolve();

    for (var i = 0; i < nodes.length; i++) {
      (function (el) {
        queue = queue.then(function () {
          if (token !== renderSeq) return null;
          var code = extractSource(el);
          if (!code || !code.trim()) return null;

          var mode = resolveDiagramMode(el, code, cfg);
          var alreadyUpgraded = el.getAttribute("data-upgraded") === "true";
          var prevTheme = el.getAttribute("data-rendered-theme");

          if (onlyAutoModeChange) {
            if (!mode.auto) return null;
            if (alreadyUpgraded && prevTheme === mode.initTheme) return null;
          } else if (alreadyUpgraded && (!mode.auto || prevTheme === mode.initTheme)) {
            return null;
          }

          var svgId = "clogem-mermaid-svg-" + (++idCounter);
          mermaidApi.initialize({
            startOnLoad: false,
            securityLevel: cfg.securityLevel,
            theme: mode.initTheme
          });

          return Promise.resolve(mermaidApi.render(svgId, code))
            .then(function (result) {
              if (token !== renderSeq || !result || !result.svg) return;
              var wrap = document.createElement("div");
              wrap.className = "clogem-diagram__svg";
              wrap.innerHTML = result.svg;
              el.innerHTML = "";
              el.appendChild(wrap);
              el.removeAttribute("data-diagram-error");
              el.setAttribute("data-upgraded", "true");
              el.setAttribute("data-rendered-theme", mode.initTheme);
              el.setAttribute("data-auto-theme", mode.auto ? "true" : "false");
              if (typeof result.bindFunctions === "function") {
                result.bindFunctions(wrap);
              }
            })
            .catch(function () {
              cleanupMermaidTempNode(svgId);
              el.setAttribute("data-diagram-error", "true");
            });
        });
      })(nodes[i]);
    }
  }

  function initDiagrams() {
    renderAll(false);
  }

  var lastAutoTheme = currentColorModeTheme();

  function onThemeModeCheck() {
    var next = currentColorModeTheme();
    if (next !== lastAutoTheme) {
      lastAutoTheme = next;
      renderAll(true);
    }
  }

  if (typeof MutationObserver !== "undefined" && document.documentElement) {
    var obs = new MutationObserver(function (mutations) {
      for (var i = 0; i < mutations.length; i++) {
        if (mutations[i].attributeName === "class") {
          onThemeModeCheck();
          break;
        }
      }
    });
    obs.observe(document.documentElement, { attributes: true, attributeFilter: ["class"] });
  }

  if (window.matchMedia) {
    var mq = window.matchMedia("(prefers-color-scheme: dark)");
    if (mq.addEventListener) {
      mq.addEventListener("change", onThemeModeCheck);
    }
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", initDiagrams);
  } else {
    initDiagrams();
  }

  document.addEventListener("clogem:article-lang-change", initDiagrams);
  window.addEventListener("clogem:article-lang-change", initDiagrams);

  window.clogem = window.clogem || {};
  window.clogem.initDiagrams = initDiagrams;
})();
