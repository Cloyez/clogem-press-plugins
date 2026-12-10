/* Copyright (c) 2026 clogem-press contributors. EPL-2.0 (see LICENSE). */
(function () {
  "use strict";

  var STORAGE_KEY = "clogem-plugin-tabs";
  var uidSeq = 0;

  function readStoredMap() {
    var raw = null;
    try {
      raw = window.localStorage.getItem(STORAGE_KEY);
    } catch (e) {
      try {
        raw = window.sessionStorage.getItem(STORAGE_KEY);
      } catch (e2) {
        raw = null;
      }
    }
    if (!raw) return {};
    try {
      var parsed = JSON.parse(raw);
      return parsed && typeof parsed === "object" ? parsed : {};
    } catch (e3) {
      return {};
    }
  }

  function writeStoredChoice(group, tabKey) {
    if (!tabKey) return;
    var state = readStoredMap();
    var scope = group ? "group:" + group : "global";
    state[scope] = tabKey;
    state["key:" + tabKey] = tabKey;
    state.last = tabKey;
    var payload = JSON.stringify(state);
    try {
      window.localStorage.setItem(STORAGE_KEY, payload);
      return;
    } catch (e) {
      /* fall through to sessionStorage */
    }
    try {
      window.sessionStorage.setItem(STORAGE_KEY, payload);
    } catch (e2) {
      /* storage unavailable or blocked */
    }
  }

  function directPanels(container) {
    var out = [];
    var kids = container.children;
    for (var i = 0; i < kids.length; i++) {
      if (kids[i].classList && kids[i].classList.contains("clogem-tabs__panel")) {
        out.push(kids[i]);
      }
    }
    return out;
  }

  function directButtons(container) {
    var list = null;
    var kids = container.children;
    for (var i = 0; i < kids.length; i++) {
      if (kids[i].classList && kids[i].classList.contains("clogem-tabs__list")) {
        list = kids[i];
        break;
      }
    }
    if (!list) return [];
    var btns = [];
    for (var j = 0; j < list.children.length; j++) {
      if (list.children[j].getAttribute("role") === "tab") {
        btns.push(list.children[j]);
      }
    }
    return btns;
  }

  function applyActiveIndex(container, activeIdx, focusTab) {
    var btns = directButtons(container);
    var panels = directPanels(container);
    if (!btns.length || btns.length !== panels.length) return;
    var clamped = Math.max(0, Math.min(activeIdx, btns.length - 1));
    for (var i = 0; i < btns.length; i++) {
      var on = i === clamped;
      btns[i].setAttribute("aria-selected", on ? "true" : "false");
      btns[i].setAttribute("tabindex", on ? "0" : "-1");
      panels[i].hidden = !on;
      if (on && focusTab) {
        btns[i].focus();
      }
    }
  }

  function syncMatchingContainers(sourceContainer, tabKey, group) {
    if (!tabKey) return;
    var remember = sourceContainer.getAttribute("data-remember") === "true";
    if (!remember && !group) return;

    var all = document.querySelectorAll('.clogem-tabs[data-upgraded="true"]');
    for (var i = 0; i < all.length; i++) {
      var other = all[i];
      if (other === sourceContainer) continue;
      var otherGroup = other.getAttribute("data-tab-group") || "";
      var otherRemember = other.getAttribute("data-remember") === "true";
      var sameGroup = group && otherGroup === group;
      var syncByRemember = remember && otherRemember && (!group || !otherGroup || sameGroup);
      if (!sameGroup && !syncByRemember) continue;

      var btns = directButtons(other);
      for (var j = 0; j < btns.length; j++) {
        if (btns[j].getAttribute("data-tab-key") === tabKey) {
          applyActiveIndex(other, j, false);
          break;
        }
      }
    }
  }

  function activateTab(container, idx, focusTab, fromUser) {
    var btns = directButtons(container);
    if (!btns.length) return;
    var clamped = Math.max(0, Math.min(idx, btns.length - 1));
    applyActiveIndex(container, clamped, focusTab);

    if (fromUser) {
      var chosenKey = btns[clamped].getAttribute("data-tab-key") || "";
      var group = container.getAttribute("data-tab-group") || "";
      if (container.getAttribute("data-remember") === "true") {
        writeStoredChoice(group, chosenKey);
      }
      syncMatchingContainers(container, chosenKey, group);
    }
  }

  function resolveInitialIndex(container, panels) {
    var defaultIdx = 0;
    for (var i = 0; i < panels.length; i++) {
      if (panels[i].getAttribute("data-tab-active") === "true") {
        defaultIdx = i;
        break;
      }
    }
    if (container.getAttribute("data-remember") !== "true") {
      return defaultIdx;
    }
    var state = readStoredMap();
    var group = container.getAttribute("data-tab-group") || "";
    var preferred = (group && state["group:" + group]) || state.global || state.last;
    if (preferred) {
      for (var j = 0; j < panels.length; j++) {
        if (panels[j].getAttribute("data-tab-key") === preferred) {
          return j;
        }
      }
    }
    for (var k = 0; k < panels.length; k++) {
      var pk = panels[k].getAttribute("data-tab-key");
      if (pk && state["key:" + pk]) {
        return k;
      }
    }
    return defaultIdx;
  }

  function upgradeContainer(container) {
    if (container.getAttribute("data-upgraded") === "true") return;
    var panels = directPanels(container);
    if (!panels.length) return;

    var gid = ++uidSeq;
    var tablist = document.createElement("div");
    tablist.className = "clogem-tabs__list";
    tablist.setAttribute("role", "tablist");
    tablist.setAttribute("data-pagefind-ignore", "");

    var initialIdx = resolveInitialIndex(container, panels);

    for (var i = 0; i < panels.length; i++) {
      var panel = panels[i];
      var label = panel.getAttribute("data-tab-label") || ("Tab " + (i + 1));
      var tabKey = panel.getAttribute("data-tab-key") || label.toLowerCase();
      var tabId = "clogem-tab-" + gid + "-" + i;
      var panelId = "clogem-tabpanel-" + gid + "-" + i;
      var isActive = i === initialIdx;

      var btn = document.createElement("button");
      btn.type = "button";
      btn.className = "clogem-tabs__tab";
      btn.id = tabId;
      btn.setAttribute("role", "tab");
      btn.setAttribute("aria-selected", isActive ? "true" : "false");
      btn.setAttribute("aria-controls", panelId);
      btn.setAttribute("tabindex", isActive ? "0" : "-1");
      btn.setAttribute("data-tab-index", String(i));
      btn.setAttribute("data-tab-key", tabKey);
      btn.textContent = label;

      panel.id = panelId;
      panel.setAttribute("role", "tabpanel");
      panel.setAttribute("aria-labelledby", tabId);
      panel.setAttribute("tabindex", "0");
      panel.hidden = !isActive;

      tablist.appendChild(btn);
    }

    tablist.addEventListener("click", function (ev) {
      var target = ev.target && ev.target.closest ? ev.target.closest('[role="tab"]') : null;
      if (!target || target.parentNode !== tablist) return;
      var idx = parseInt(target.getAttribute("data-tab-index") || "0", 10);
      activateTab(container, idx, false, true);
    });

    tablist.addEventListener("keydown", function (ev) {
      var target = ev.target && ev.target.closest ? ev.target.closest('[role="tab"]') : null;
      if (!target || target.parentNode !== tablist) return;
      var count = panels.length;
      var cur = parseInt(target.getAttribute("data-tab-index") || "0", 10);
      var next = null;

      if (ev.key === "ArrowRight") {
        next = (cur + 1) % count;
      } else if (ev.key === "ArrowLeft") {
        next = (cur - 1 + count) % count;
      } else if (ev.key === "Home") {
        next = 0;
      } else if (ev.key === "End") {
        next = count - 1;
      }

      if (next !== null) {
        ev.preventDefault();
        activateTab(container, next, true, true);
      }
    });

    container.insertBefore(tablist, container.firstChild);
    container.setAttribute("data-upgraded", "true");
  }

  function initTabs() {
    var containers = document.querySelectorAll('.clogem-tabs:not([data-upgraded="true"])');
    for (var i = 0; i < containers.length; i++) {
      upgradeContainer(containers[i]);
    }
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", initTabs);
  } else {
    initTabs();
  }

  document.addEventListener("clogem:article-lang-change", initTabs);
  window.addEventListener("clogem:article-lang-change", initTabs);

  window.clogem = window.clogem || {};
  window.clogem.initTabs = initTabs;
})();
