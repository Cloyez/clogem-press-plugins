// Copyright (c) 2026 clogem-press contributors. EPL-2.0 (see LICENSE).
// SPDX-License-Identifier: EPL-2.0 OR GPL-3.0-or-later
// Exhibit A Secondary License (scoped strictly to `plugins/tikz/`): This Source Code
// may also be made available under GNU General Public License, version 3.0, or any
// later version when the conditions set forth in EPL-2.0 are satisfied (see tikz/LICENSE).
(function () {
  "use strict";

  var CONFIG_ID = "clogem-plugin-tikz-config";
  var currentScriptEl = document.currentScript;

  function discoverAssetBase() {
    var src = currentScriptEl && currentScriptEl.getAttribute("src");
    if (!src) {
      var scripts = document.querySelectorAll('script[src*="/clogem/plugins/tikz/"]');
      if (scripts.length > 0) {
        src = scripts[scripts.length - 1].getAttribute("src");
      }
    }
    if (!src) return "";
    var clean = src.split("?")[0].split("#")[0];
    var slash = clean.lastIndexOf("/");
    return slash >= 0 ? clean.slice(0, slash + 1) : "";
  }

  var assetBase = discoverAssetBase();

  function getEngineApi() {
    return window.TikzJax || window.TikzJaxCJK || null;
  }

  function readConfig() {
    var defaults = { invertDark: true, copyButton: true, cjkFont: "serif" };
    var el = document.getElementById(CONFIG_ID);
    if (!el || !el.textContent) return defaults;
    try {
      var parsed = JSON.parse(el.textContent);
      return {
        invertDark:
          parsed && typeof parsed.invertDark === "boolean"
            ? parsed.invertDark
            : defaults.invertDark,
        copyButton:
          parsed && typeof parsed.copyButton === "boolean"
            ? parsed.copyButton
            : defaults.copyButton,
        cjkFont:
          parsed && typeof parsed.cjkFont === "string" && parsed.cjkFont.trim()
            ? parsed.cjkFont.trim()
            : defaults.cjkFont
      };
    } catch (_e) {
      return defaults;
    }
  }

  function resolveColorMode() {
    var root = document.documentElement;
    if (!root) return "light";
    var cls = root.classList;
    if (cls.contains("theme-mode-dark")) return "dark";
    if (cls.contains("theme-mode-read")) return "read";
    if (cls.contains("theme-mode-light")) return "light";
    if (window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches) {
      return "dark";
    }
    return "light";
  }

  function extractSource(el) {
    var attr = el.getAttribute("data-tikz-code");
    if (attr !== null && attr !== "") return attr;
    var codeEl = el.querySelector(".clogem-tikz__source code");
    var txt = codeEl ? codeEl.textContent : "";
    if (txt) el.setAttribute("data-tikz-code", txt);
    return txt;
  }

  function resolveBlockBool(el, attrName, fallback) {
    var v = el.getAttribute(attrName);
    if (v === "true") return true;
    if (v === "false") return false;
    return fallback;
  }

  function showInlineToast(containerEl, message) {
    var toast = containerEl.querySelector(".clogem-tikz__toast");
    if (!toast) {
      toast = document.createElement("span");
      toast.className = "clogem-tikz__toast";
      toast.setAttribute("role", "status");
      toast.setAttribute("aria-live", "polite");
      containerEl.appendChild(toast);
    }
    toast.textContent = message;
    toast.classList.add("is-visible");
    if (toast._hideTimer) clearTimeout(toast._hideTimer);
    toast._hideTimer = setTimeout(function () {
      toast.classList.remove("is-visible");
    }, 2200);
  }

  var renderQueue = Promise.resolve();

  function collectTargets(root) {
    var scope = root && root.querySelectorAll ? root : document;
    var list = [];
    if (
      scope.nodeType === 1 &&
      scope.classList &&
      scope.classList.contains("clogem-tikz")
    ) {
      list.push(scope);
    }
    var found = scope.querySelectorAll(".clogem-tikz");
    for (var i = 0; i < found.length; i++) {
      list.push(found[i]);
    }
    return list;
  }

  function renderOneBlock(el, cfg) {
    if (!el || el.getAttribute("data-upgraded") === "true") return Promise.resolve();
    if (el.getAttribute("data-upgrading") === "true") return Promise.resolve();

    var api = getEngineApi();
    if (!api || typeof api.renderTikzBlock !== "function") return Promise.resolve();

    var code = extractSource(el);
    if (!code || !code.trim()) return Promise.resolve();

    var invertDark = resolveBlockBool(el, "data-tikz-invert", cfg.invertDark);
    var copyButton = resolveBlockBool(el, "data-tikz-copy", cfg.copyButton);
    var blockFontAttr = el.getAttribute("data-tikz-cjk-font");
    var cjkFont =
      blockFontAttr && blockFontAttr.trim() ? blockFontAttr.trim() : cfg.cjkFont;

    el.setAttribute("data-upgrading", "true");
    el.setAttribute("data-invert-dark", invertDark ? "true" : "false");
    el.setAttribute("data-color-mode", resolveColorMode());

    var stage = document.createElement("div");
    stage.className = "clogem-tikz__stage";
    stage.style.display = "none";
    el.appendChild(stage);

    return Promise.resolve(
      api.renderTikzBlock(stage, code, {
        invertColorsInDarkMode: invertDark,
        darkModeBgCss: "var(--mainBg, #ffffff)",
        cjkFontFamily: cjkFont,
        enableCopyButton: false
      })
    )
      .then(function (svg) {
        el.removeAttribute("data-upgrading");
        if (!svg) {
          var errNode = stage.querySelector(".tikzjax-error, .tikzjax-cjk-error");
          if (errNode) {
            stage.style.display = "";
          } else if (stage.parentNode) {
            stage.parentNode.removeChild(stage);
          }
          el.setAttribute("data-tikz-error", "true");
          return;
        }

        var fallback = el.querySelector(".clogem-tikz__source");
        if (fallback && fallback.parentNode) {
          fallback.parentNode.removeChild(fallback);
        }
        stage.style.display = "";
        el.removeAttribute("data-tikz-error");
        el.setAttribute("data-upgraded", "true");
        el.setAttribute("data-color-mode", resolveColorMode());

        if (copyButton && typeof api.attachCopyPngButton === "function") {
          api.attachCopyPngButton(el, {
            tooltip: "Copy as PNG",
            onNotice: function (msg) {
              showInlineToast(el, msg);
            }
          });
        }
      })
      .catch(function () {
        el.removeAttribute("data-upgrading");
        if (stage.parentNode) stage.parentNode.removeChild(stage);
        el.setAttribute("data-tikz-error", "true");
      });
  }

  function initTikz(root) {
    var api = getEngineApi();
    if (!api || typeof api.renderTikzBlock !== "function") return;

    var cfg = readConfig();
    var nodes = collectTargets(root);
    if (!nodes.length) return;

    for (var i = 0; i < nodes.length; i++) {
      (function (el) {
        renderQueue = renderQueue.then(function () {
          return renderOneBlock(el, cfg);
        });
      })(nodes[i]);
    }
  }

  function syncModeAttribute() {
    var mode = resolveColorMode();
    var nodes = document.querySelectorAll('.clogem-tikz[data-upgraded="true"]');
    for (var i = 0; i < nodes.length; i++) {
      nodes[i].setAttribute("data-color-mode", mode);
    }
  }

  document.addEventListener("clogem:modechange", syncModeAttribute);

  if (typeof MutationObserver !== "undefined" && document.documentElement) {
    var modeObs = new MutationObserver(function (mutations) {
      for (var i = 0; i < mutations.length; i++) {
        if (mutations[i].attributeName === "class") {
          syncModeAttribute();
          break;
        }
      }
    });
    modeObs.observe(document.documentElement, {
      attributes: true,
      attributeFilter: ["class"]
    });
  }

  if (window.matchMedia) {
    var mq = window.matchMedia("(prefers-color-scheme: dark)");
    if (mq.addEventListener) {
      mq.addEventListener("change", syncModeAttribute);
    } else if (mq.addListener) {
      mq.addListener(syncModeAttribute);
    }
  }

  function onArticleLangChange(e) {
    var detail = e && e.detail;
    var scope = (detail && (detail.root || detail.article)) || document;
    initTikz(scope);
  }

  document.addEventListener("clogem:article-lang-change", onArticleLangChange);
  window.addEventListener("clogem:article-lang-change", onArticleLangChange);

  if (document.readyState === "complete") {
    initTikz(document);
  } else {
    window.addEventListener("load", function () {
      initTikz(document);
    });
  }

  window.clogem = window.clogem || {};
  window.clogem.tikzAssetBase = assetBase;
  window.clogem.initTikz = initTikz;
})();
