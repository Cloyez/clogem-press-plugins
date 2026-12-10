;; Copyright (c) 2026 clogem-press contributors. EPL-2.0 (see LICENSE).
(ns clogem-plugin.diagrams
  "Official `:diagrams` plugin — self-hosted Mermaid v11 diagram rendering for
  `mermaid`, `flowchart`, and `sequence` code fences.

  Fetches and SHA-256-verifies the official single-file `mermaid.min.js` bundle
  into the shared plugin cache at build time (zero external CDN requests in the
  reader's browser), supports offline overrides (`CLOGEM_MERMAID_JS` and
  `:opts {:mermaid-path ...}`), per-fence theme overrides (`theme=forest`,
  `{theme: \"dark\"}`), inline `%%{init:...}%%` / YAML `config.theme`
  detection, live dark/light mode re-rendering, and readable `<pre><code>`
  no-JS degradation."
  (:require [clojure.string :as str]
            [hiccup2.core :as h]
            [clogem.diag :as diag]
            [clogem.plugins :as plugins]
            [clogem.util :as u]))

(def mermaid-version
  "Pinned upstream Mermaid release."
  "11.4.1")

(def mermaid-url
  "Official single-file IIFE distribution (zero dynamic chunk imports)."
  "https://cdn.jsdelivr.net/npm/mermaid@11.4.1/dist/mermaid.min.js")

(def mermaid-sha256
  "Verified SHA-256 of `mermaid@11.4.1/dist/mermaid.min.js` (2,571,900 bytes)."
  "a43bc1afd446f9c4cc66ac5dd45d02e8d65e26fc5344ec0ef787f88d6ddb6f9e")

(def mermaid-env
  "Environment variable pointing to a local `mermaid.min.js` for offline builds."
  "CLOGEM_MERMAID_JS")

(def default-opts
  {:fences         ["mermaid" "flowchart" "sequence"]
   :theme          :auto
   :security-level "strict"})

(def ^:private known-opt-keys
  #{:fences :theme :security-level :mermaid-path})

(def allowed-themes
  #{:auto :default :neutral :dark :forest :base})

(def ^:private allowed-theme-names
  #{"auto" "default" "neutral" "dark" "forest" "base"})

(def allowed-security-levels
  #{"strict" "antiscript" "sandbox" "loose"})

(defn validate-opts
  [opts]
  (let [fences  (:fences opts)
        theme   (:theme opts)
        sec     (:security-level opts)
        mpath   (:mermaid-path opts)
        unknown (remove known-opt-keys (keys opts))]
    (cond-> []
      (not (and (vector? fences)
                (seq fences)
                (every? #(and (string? %) (not (str/blank? %))) fences)))
      (conj {:level   :error
             :message (str ":fences is " (pr-str fences)
                           ", but it must be a non-empty vector of non-blank fence name strings.")
             :hint    "Default: [\"mermaid\" \"flowchart\" \"sequence\"]."})

      (not (contains? allowed-themes theme))
      (conj {:level   :error
             :message (str ":theme is " (pr-str theme)
                           ", but it must be one of :auto, :default, :neutral, :dark, :forest, or :base.")
             :hint    "Use :theme :auto (default) to follow light/dark colour mode automatically."})

      (not (contains? allowed-security-levels sec))
      (conj {:level   :error
             :message (str ":security-level is " (pr-str sec)
                           ", but it must be one of \"strict\", \"antiscript\", \"sandbox\", or \"loose\".")
             :hint    "Keep \"strict\" unless trusted diagrams require clickable HTML callbacks."})

      (and (some? mpath) (not (and (string? mpath) (not (str/blank? mpath)))))
      (conj {:level   :error
             :message (str ":mermaid-path is " (pr-str mpath)
                           ", expected a non-blank file path string or nil.")
             :hint    "Point :mermaid-path (or CLOGEM_MERMAID_JS) at a local mermaid.min.js file."})

      (seq unknown)
      (into (for [k unknown]
              {:level   :warning
               :message (str "unknown option " (pr-str k) " (ignored).")
               :hint    "Supported :diagrams options: :fences, :theme, :security-level, :mermaid-path."})))))

(def ^:private fence-kv-theme-re
  #"(?i)(?:^|[\s,{])theme\s*[:=]\s*(?:\"([^\"]+)\"|'([^']+)'|([A-Za-z0-9_-]+))")

(defn parse-fence-theme
  "Extract an optional per-block theme override from a code fence `:info`
  string, supporting `theme=forest`, `theme=\"dark\"`, `theme='neutral'`, and
  `{theme: \"forest\"}`. Emits a diagnostic warning and returns nil when an
  unrecognized theme name is written."
  [info from-path]
  (let [trimmed (str/trim (str info))
        rest-s  (second (re-matches #"(?s)\S+(.*)" trimmed))]
    (when-let [[_ dq sq bare] (and rest-s (re-find fence-kv-theme-re rest-s))]
      (let [raw (u/lower (str/trim (or dq sq bare)))]
        (if (contains? allowed-theme-names raw)
          raw
          (do (diag/warn! from-path
                          (str "diagram fence specifies unknown theme " (pr-str raw)
                               "; ignoring override (supported: auto, default, neutral, dark, forest, base)."))
              nil))))))

(def ^:private init-directive-theme-re
  #"(?s)%%\{\s*init\s*:.*?['\"]?theme['\"]?\s*:\s*['\"]([^'\"]+)['\"].*?\}%%")

(def ^:private yaml-frontmatter-re
  #"(?s)\A\s*---[ \t]*\r?\n(.*?)\r?\n---[ \t]*(?:\r?\n|\z)")

(def ^:private yaml-theme-re
  #"(?m)^\s*theme\s*:\s*['\"]?([A-Za-z0-9_-]+)['\"]?\s*$")

(defn detect-inline-theme
  "Detect an inline Mermaid theme directive inside `code` — either
  `%%{init: { ... 'theme': '...' }}%%` or YAML frontmatter
  `---\\nconfig:\\n  theme: ...\\n---`. Returns the trimmed theme string when
  present, else nil."
  [code]
  (let [s (str code)]
    (or (some-> (re-find init-directive-theme-re s) second str/trim u/blank->nil)
        (when-let [[_ fm] (re-find yaml-frontmatter-re s)]
          (some-> (re-find yaml-theme-re fm) second str/trim u/blank->nil)))))

(defn- normalize-diagram-source
  "Ensure `sequence` and `flowchart` shorthand fences carry a Mermaid diagram
  header if the author wrote bare statements without one, while preserving
  any leading YAML frontmatter or `%%{init:...}%%` directives verbatim."
  [lang code]
  (let [s (str/replace (str code) "\r\n" "\n")
        trimmed (str/triml s)]
    (if (= "mermaid" lang)
      s
      (let [after-fm (if-let [[whole] (re-find yaml-frontmatter-re s)]
                       (subs s (count whole))
                       s)
            body-trim (->> (str/split-lines after-fm)
                           (drop-while #(let [t (str/trim %)]
                                          (or (str/blank? t) (str/starts-with? t "%%"))))
                           first
                           str
                           str/trim)]
        (cond
          (str/blank? trimmed) s

          (and (= "sequence" lang)
               (not (re-find #"^(?i)sequenceDiagram\b" body-trim)))
          (if-let [[whole] (re-find yaml-frontmatter-re s)]
            (str whole "sequenceDiagram\n" (subs s (count whole)))
            (str "sequenceDiagram\n" s))

          (and (= "flowchart" lang)
               (not (re-find #"^(?i)(?:flowchart|graph)\b" body-trim)))
          (if-let [[whole] (re-find yaml-frontmatter-re s)]
            (str whole "flowchart TD\n" (subs s (count whole)))
            (str "flowchart TD\n" s))

          :else s)))))

(defn render-diagram-fence
  [{:keys [cfg lang code info page-ctx opts]}]
  (let [eff-cfg      (or cfg (:cfg page-ctx))
        from-path    (:from-path page-ctx)
        fence-theme  (parse-fence-theme info from-path)
        inline-theme (detect-inline-theme code)
        source       (normalize-diagram-source lang code)
        mermaid-file (plugins/ensure-cached-file!
                      eff-cfg
                      :diagrams
                      {:url        mermaid-url
                       :sha256     mermaid-sha256
                       :filename   "mermaid.min.js"
                       :version    mermaid-version
                       :env        mermaid-env
                       :local-path (:mermaid-path opts)})
        cfg-json     (plugins/json-script-content
                      {:theme         (name (or (:theme opts) :auto))
                       :securityLevel (or (:security-level opts) "strict")})
        attrs        (cond-> {:class              "clogem-diagram"
                              :data-diagram-fence lang
                              :data-diagram-code  source}
                       fence-theme  (assoc :data-diagram-theme fence-theme)
                       inline-theme (assoc :data-inline-theme inline-theme))]
    {:hiccup  [:div attrs
               [:pre.clogem-diagram__source
                [:code source]]]
     :assets  [{:path "mermaid.min.js" :source mermaid-file}
               {:path "diagrams.css"   :resource "clogem_plugin/diagrams/diagrams.css"}
               {:path "diagrams.js"    :resource "clogem_plugin/diagrams/diagrams.js"}]
     :styles  ["diagrams.css"]
     :scripts ["mermaid.min.js" "diagrams.js"]
     :head    [[:script {:type "application/json"
                         :id   "clogem-plugin-diagrams-config"}
                (h/raw cfg-json)]]}))

(defn build-code-fences
  [opts]
  (into {}
        (map (fn [fence-name]
               [(u/lower (str/trim fence-name)) render-diagram-fence]))
        (:fences opts)))

(def plugin
  {:id                 :diagrams
   :api-version        1
   :min-clogem-version "0.3.0"
   :default-opts       default-opts
   :validate-opts      validate-opts
   :code-fences        build-code-fences})
