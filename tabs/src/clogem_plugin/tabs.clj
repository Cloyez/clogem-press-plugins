;; Copyright (c) 2026 clogem-press contributors. EPL-2.0 (see LICENSE).
(ns clogem-plugin.tabs
  "Official `:tabs` plugin (`::: tabs [group-id]` with `@tab` / `@tab:active`).

  Renders accessible, no-JS-friendly semantic sections at build time and
  upgrades them on the client into full WAI-ARIA `tablist` / `tab` / `tabpanel`
  widgets with keyboard navigation and optional cross-group label sync."
  (:require [clojure.string :as str]
            [hiccup2.core :as h]
            [clogem.diag :as diag]
            [clogem.util :as u]))

(def default-opts
  {:remember-selection false
   :style              :underline})

(def ^:private known-opt-keys
  #{:remember-selection :style})

(def ^:private allowed-styles
  #{:underline :pills})

(defn validate-opts
  [opts]
  (let [unknown (remove known-opt-keys (keys opts))]
    (cond-> []
      (not (boolean? (:remember-selection opts)))
      (conj {:level   :error
             :message (str ":remember-selection is " (pr-str (:remember-selection opts))
                           ", but it must be true or false.")
             :hint    "Set :opts {:remember-selection true} to persist tab choices in browser storage."})

      (not (contains? allowed-styles (:style opts)))
      (conj {:level   :error
             :message (str ":style is " (pr-str (:style opts))
                           ", but it must be one of :underline or :pills.")
             :hint    "Use :style :underline (default) or :style :pills."})

      (seq unknown)
      (into (for [k unknown]
              {:level   :warning
               :message (str "unknown option " (pr-str k) " (ignored).")
               :hint    "Supported :tabs options are :remember-selection and :style."})))))

(def ^:private code-open-re  #"^(\s{0,3})(`{3,}|~{3,})(.*)$")
(def ^:private cont-open-re  #"^(\s{0,3})(:{3,})[ \t]*([A-Za-z][A-Za-z0-9_-]*)(?:[ \t]+.*)?$")
(def ^:private cont-close-re #"^(\s{0,3})(:{3,})[ \t]*$")
(def ^:private tab-marker-re #"(?i)^\s{0,3}@tab(?::(active))?(?:[ \t]+(.*))?$")

(defn- code-close?
  [line {:keys [char len]}]
  (when-let [[_ _ fence] (re-matches #"^(\s{0,3})(`{3,}|~{3,})\s*$" line)]
    (and (= char (first fence)) (>= (count fence) len))))

(defn- strip-indent
  [indent line]
  (let [n (count indent)]
    (cond
      (zero? n) line
      (str/blank? line) ""
      (str/starts-with? line indent) (subs line n)
      :else (let [lead (count (re-find #"^[ \t]*" line))]
              (subs line (min n lead))))))

(defn- normalize-tab-key
  [label]
  (-> (str label)
      str/trim
      u/lower
      (str/replace #"\s+" " ")))

(defn parse-tabs
  "Split container `body-lines` (dedented by `indent`) into a vector of
  `{:label \"...\" :key \"...\" :active? bool :body \"...\"}` maps, ignoring
  `@tab` lines inside fenced code blocks or nested `:::` containers."
  [body-lines indent ctx]
  (let [lines     (mapv #(strip-indent indent %) body-lines)
        from-path (:from-path ctx)]
    (loop [i 0
           code nil
           cstack []
           preamble []
           tabs []
           cur nil]
      (if (>= i (count lines))
        (let [tabs (cond-> tabs
                     cur (conj (-> cur
                                   (assoc :body (str/join "\n" (:lines cur)))
                                   (dissoc :lines))))]
          (when (some #(not (str/blank? %)) preamble)
            (diag/warn! from-path
                        "content before the first `@tab` in `::: tabs` is ignored; place every panel under a `@tab Label` marker."))
          (if (seq tabs)
            (mapv #(dissoc % :lines)
                  (let [has-active? (some :active? tabs)]
                    (if has-active?
                      (first
                       (reduce (fn [[acc seen?] t]
                                 (if (:active? t)
                                   [(conj acc (assoc t :active? (not seen?))) true]
                                   [(conj acc t) seen?]))
                               [[] false]
                               tabs))
                      (assoc-in tabs [0 :active?] true))))
            (do (diag/warn! from-path
                            "`::: tabs` container has no `@tab <Label>` markers; rendering as a single panel.")
                [{:label   "Tab 1"
                  :key     "tab 1"
                  :active? true
                  :body    (str/join "\n" lines)}])))
        (let [line (nth lines i)
              push-line (fn [c l]
                          (if c
                            (update c :lines conj l)
                            nil))]
          (cond
            ;; Inside a fenced code block: `@tab` and `:::` are literal code
            code
            (recur (inc i)
                   (if (code-close? line code) nil code)
                   cstack
                   (if cur preamble (conj preamble line))
                   tabs
                   (push-line cur line))

            ;; Code fence opens
            (re-matches code-open-re line)
            (let [[_ _ fence] (re-matches code-open-re line)]
              (recur (inc i)
                     {:char (first fence) :len (count fence)}
                     cstack
                     (if cur preamble (conj preamble line))
                     tabs
                     (push-line cur line)))

            ;; Nested `:::` container closes
            (and (seq cstack)
                 (when-let [[_ _ markers] (re-matches cont-close-re line)]
                   (>= (count markers) (peek cstack))))
            (recur (inc i)
                   nil
                   (pop cstack)
                   (if cur preamble (conj preamble line))
                   tabs
                   (push-line cur line))

            ;; Nested `:::` container opens
            (re-matches cont-open-re line)
            (let [[_ _ markers] (re-matches cont-open-re line)]
              (recur (inc i)
                     nil
                     (conj cstack (count markers))
                     (if cur preamble (conj preamble line))
                     tabs
                     (push-line cur line)))

            ;; Top-level `@tab` / `@tab:active` marker
            (and (empty? cstack) (re-matches tab-marker-re line))
            (let [[_ active-tok raw-label] (re-matches tab-marker-re line)
                  idx   (inc (count (cond-> tabs cur (conj cur))))
                  label (or (u/blank->nil (str/trim (str raw-label)))
                            (do (diag/warn! from-path
                                            (str "`@tab` #" idx " in `::: tabs` has no label; using \"Tab " idx "\"."))
                                (str "Tab " idx)))
                  tabs' (cond-> tabs
                          cur (conj (-> cur
                                        (assoc :body (str/join "\n" (:lines cur)))
                                        (dissoc :lines))))]
              (recur (inc i)
                     nil
                     cstack
                     preamble
                     tabs'
                     {:label   label
                      :key     (normalize-tab-key label)
                      :active? (some? active-tok)
                      :lines   []}))

            :else
            (recur (inc i)
                   nil
                   cstack
                   (if cur preamble (conj preamble line))
                   tabs
                   (if cur
                     (update cur :lines conj line)
                     nil))))))))

(defn render-tabs-container
  [{:keys [args body-lines indent ctx opts render-markdown]}]
  (let [group-id  (some-> args str str/trim u/blank->nil)
        style-nm  (name (or (:style opts) :underline))
        remember? (true? (:remember-selection opts))
        panels    (parse-tabs body-lines indent ctx)
        wrapper-attrs (cond-> {:class           (str "clogem-tabs clogem-tabs--" style-nm)
                               :data-tabs-style style-nm
                               :data-remember   (str remember?)}
                        group-id (assoc :data-tab-group group-id))
        html-str  (str
                   (h/html
                    (into [:div wrapper-attrs]
                          (map-indexed
                           (fn [idx {:keys [label key active? body]}]
                             [:section.clogem-tabs__panel
                              (cond-> {:data-tab-index (str idx)
                                       :data-tab-label label
                                       :data-tab-key   key}
                                active? (assoc :data-tab-active "true"))
                              [:div.clogem-tabs__fallback-label label]
                              [:div.clogem-tabs__body
                               (h/raw (str (render-markdown body)))]])
                           panels))))]
    {:html    html-str
     :assets  [{:path "tabs.css" :resource "clogem_plugin/tabs/tabs.css"}
               {:path "tabs.js"  :resource "clogem_plugin/tabs/tabs.js"}]
     :styles  ["tabs.css"]
     :scripts ["tabs.js"]}))

(def plugin
  {:id                 :tabs
   :api-version        1
   :min-clogem-version "0.3.0"
   :default-opts       default-opts
   :validate-opts      validate-opts
   :containers         {"tabs" render-tabs-container}})
