/* Copyright (c) 2026 clogem-press contributors. EPL-2.0 (see LICENSE). */
(function () {
  "use strict";

  var CONFIG_ID = "clogem-plugin-zoom-config";
  var zoomInstance = null;

  function readConfig() {
    var el = document.getElementById(CONFIG_ID);
    var defaults = {
      selector: ".clogem-content img",
      exclude: ".no-zoom, .avatar, a img, .clogem-icon, .clogem-title-badge",
      margin: 24,
      background: "var(--blurBg)"
    };
    if (!el || !el.textContent) return defaults;
    try {
      var parsed = JSON.parse(el.textContent);
      return {
        selector: (parsed && parsed.selector) || defaults.selector,
        exclude: parsed && Object.prototype.hasOwnProperty.call(parsed, "exclude")
          ? parsed.exclude
          : defaults.exclude,
        margin: parsed && typeof parsed.margin === "number" ? parsed.margin : defaults.margin,
        background: (parsed && parsed.background) || defaults.background
      };
    } catch (e) {
      return defaults;
    }
  }

  function collectTargets(cfg) {
    var nodes = document.querySelectorAll(cfg.selector);
    var targets = [];
    var exclude = cfg.exclude && String(cfg.exclude).trim();
    for (var i = 0; i < nodes.length; i++) {
      var img = nodes[i];
      if (exclude && img.matches && img.matches(exclude)) {
        continue;
      }
      targets.push(img);
    }
    return targets;
  }

  function initZoom() {
    if (typeof window.mediumZoom !== "function") return;
    var cfg = readConfig();
    if (zoomInstance) {
      zoomInstance.detach();
    }
    var targets = collectTargets(cfg);
    if (!targets.length) return;

    if (!zoomInstance) {
      zoomInstance = window.mediumZoom(targets, {
        margin: cfg.margin,
        background: cfg.background
      });
    } else {
      zoomInstance.update({
        margin: cfg.margin,
        background: cfg.background
      });
      zoomInstance.attach(targets);
    }
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", initZoom);
  } else {
    initZoom();
  }

  document.addEventListener("clogem:article-lang-change", initZoom);
  window.addEventListener("clogem:article-lang-change", initZoom);

  window.clogem = window.clogem || {};
  window.clogem.initZoom = initZoom;
})();
