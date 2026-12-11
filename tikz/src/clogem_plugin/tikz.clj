;; Copyright (c) 2026 clogem-press contributors. EPL-2.0 (see LICENSE).
;; SPDX-License-Identifier: EPL-2.0 OR GPL-3.0-or-later
;; Exhibit A Secondary License (scoped strictly to `plugins/tikz/`): This Source Code
;; may also be made available under GNU General Public License, version 3.0, or any
;; later version when the conditions set forth in EPL-2.0 are satisfied (see tikz/LICENSE).
(ns clogem-plugin.tikz
  "Official `:tikz` plugin — self-hosted LaTeX & TikZ diagram rendering
  (`tikzpicture`, `circuitikz`, `pgfplots`, `tikz-cd`, `chemfig`, `forest`,
  `siunitx`, `mathtools`, `tikz-3dplot`, `tikz-feynhand`, and 44 bundled TeX
  packages) powered by the v2 WebAssembly TeX Worker engine with native
  `\\DeclareUnicodeCharacter` CJK layout compatibility (including Chinese node IDs
  and automatic line breaking) and one-click 3x HD font-inlined PNG export.

  Fetches and SHA-256-verifies the prebuilt multi-file browser bundle archive
  (with 152 externalized WOFF2 TeX fonts) into the shared plugin cache at build
  time via `clogem.plugins/ensure-cached-archive!` (zero external CDN requests in
  the reader's browser and zero bytes on pages without TikZ fences), supports
  offline directory overrides (`CLOGEM_TIKZJAX` and `:opts {:bundle-path ...}`),
  live 4-mode colour adaptation (`light`, `read`, `dark`, `auto`), decoupled
  multilingual article switching (`clogem:article-lang-change`), and readable
  `<pre><code>` no-JS fallback."
  (:require [babashka.fs :as fs]
            [clojure.string :as str]
            [hiccup2.core :as h]
            [clogem.diag :as diag]
            [clogem.plugins :as plugins]))

(def tikzjax-version
  "Pinned `core-tikzjax-pro` web bundle version."
  "2.1.0")

(def tikzjax-url
  "Default prebuilt browser bundle archive (`.zip`, unpacked with built-in JVM ZipInputStream)."
  "https://github.com/Cloyez/clogem-press-plugins/releases/download/tikzjax-cjk-v2.1.0/tikzjax-cjk-bundle-2.1.0.zip")

(def tikzjax-sha256
  "Exact SHA-256 of `tikzjax-cjk-bundle-2.1.0.zip`."
  "a408d38a8daeb671780f594c83de1f2a05bd965fd4ea543faff6e666ff9b365e")

(def tikzjax-env
  "Environment variable pointing to a local unpacked `core-tikzjax-pro` bundle directory."
  "CLOGEM_TIKZJAX")

(def default-opts
  {:fences      ["tikz"]
   :invert-dark true
   :copy-button true
   :cjk-font    "serif"
   :bundle-path nil
   :url         tikzjax-url
   :sha256      tikzjax-sha256
   :version     tikzjax-version})

(def ^:private known-opt-keys
  #{:fences :invert-dark :copy-button :cjk-font :bundle-path :url :sha256 :version :archive})

(def ^:private sha256-re
  #"(?i)^[0-9a-f]{64}$")

(def ^:private http-url-re
  #"(?i)^https?://\S+$")

(defn- safe-version-segment?
  [v]
  (and (string? v)
       (not (str/blank? v))
       (not (str/includes? v "/"))
       (not (str/includes? v "\\"))
       (not (#{"." ".."} (str/trim v)))))

(defn validate-opts
  "Validate merged `:tikz` plugin `:opts` during `bb doctor` and `bb build`."
  [opts]
  (let [fences      (:fences opts)
        invert-dark (:invert-dark opts)
        copy-btn    (:copy-button opts)
        cjk-font    (:cjk-font opts)
        bpath       (:bundle-path opts)
        url         (:url opts)
        sha         (:sha256 opts)
        ver         (:version opts)
        arc         (:archive opts)
        unknown     (remove known-opt-keys (keys opts))]
    (cond-> []
      (not (and (vector? fences)
                (seq fences)
                (every? #(and (string? %) (not (str/blank? %))) fences)))
      (conj {:level   :error
             :message (str ":fences is " (pr-str fences)
                           ", but it must be a non-empty vector of non-blank fence name strings.")
             :hint    "Default: [\"tikz\"] (or e.g. [\"tikz\" \"chemfig\" \"circuitikz\" \"forest\"])."})

      (not (boolean? invert-dark))
      (conj {:level   :error
             :message (str ":invert-dark is " (pr-str invert-dark)
                           ", but it must be true or false.")
             :hint    "Keep :invert-dark true (default) so diagram strokes adapt in dark mode."})

      (not (boolean? copy-btn))
      (conj {:level   :error
             :message (str ":copy-button is " (pr-str copy-btn)
                           ", but it must be true or false.")
             :hint    "Set :copy-button false to hide the floating Copy-as-PNG button."})

      (and (some? cjk-font) (not (and (string? cjk-font) (not (str/blank? cjk-font)))))
      (conj {:level   :error
             :message (str ":cjk-font is " (pr-str cjk-font)
                           ", expected a non-blank preset (\"serif\", \"sans\", \"kai\", \"inherit\") or CSS font-family string.")
             :hint    "Default: \"serif\" (LaTeX academic Songti/Mincho)."})

      (and (some? bpath) (not (and (string? bpath) (not (str/blank? bpath)))))
      (conj {:level   :error
             :message (str ":bundle-path is " (pr-str bpath)
                           ", expected a non-blank local directory path string or nil.")
             :hint    "Point :bundle-path (or CLOGEM_TIKZJAX) at an unpacked TikZJax bundle directory."})

      (not (and (string? url) (re-matches http-url-re (str/trim url))))
      (conj {:level   :error
             :message (str ":url is " (pr-str url)
                           ", expected a valid http(s):// archive URL string.")
             :hint    "Provide a .tar.gz or .zip archive URL paired with a 64-hex :sha256."})

      (not (and (string? sha) (re-matches sha256-re (str/trim sha))))
      (conj {:level   :error
             :message (str ":sha256 is " (pr-str sha)
                           ", expected a 64-character lowercase hex SHA-256 string.")
             :hint    "Pin the exact SHA-256 of the :url bundle archive."})

      (not (safe-version-segment? ver))
      (conj {:level   :error
             :message (str ":version is " (pr-str ver)
                           ", expected a non-blank version string without path separators.")
             :hint    "Example: \"2.0.0\"."})

      (and (some? arc) (not (contains? #{:zip :tar.gz} arc)))
      (conj {:level   :error
             :message (str ":archive is " (pr-str arc)
                           ", expected :zip, :tar.gz, or nil.")
             :hint    "Omit :archive to auto-detect from :url (.zip or .tar.gz)."})

      (seq unknown)
      (into (for [k unknown]
              {:level   :warning
               :message (str "unknown option " (pr-str k) " (ignored).")
               :hint    "Supported :tikz options: :fences, :invert-dark, :copy-button, :cjk-font, :bundle-path, :url, :sha256, :version, :archive."})))))

(defn- parse-fence-bool
  "Parse an optional boolean override key (`invert=false`, `{copy: false}`) from
  a code fence `:info` string. Warns and returns nil on unrecognized values."
  [info key-name from-path]
  (let [trimmed (str/trim (str info))
        rest-s  (second (re-matches #"(?s)\S+(.*)" trimmed))
        pat     (re-pattern (str "(?i)(?:^|[\\s,{])" key-name
                                 "\\s*[:=]\\s*(?:\"([^\"]+)\"|'([^']+)'|([A-Za-z0-9_-]+))"))]
    (when-let [[_ dq sq bare] (and rest-s (re-find pat rest-s))]
      (let [raw (str/lower-case (str/trim (or dq sq bare)))]
        (case raw
          ("true" "1" "yes")  true
          ("false" "0" "no")  false
          (do (diag/warn! from-path
                          (str "tikz fence specifies invalid boolean `" key-name "=" raw
                               "`; expected true or false (ignoring override)."))
              nil))))))

(defn- parse-fence-str
  "Parse an optional string override key (`cjk-font=kai`, `cjk-font=\"LXGW WenKai\"`)
  from a code fence `:info` string."
  [info key-name]
  (let [trimmed (str/trim (str info))
        rest-s  (second (re-matches #"(?s)\S+(.*)" trimmed))
        pat     (re-pattern (str "(?i)(?:^|[\\s,{])" key-name
                                 "\\s*[:=]\\s*(?:\"([^\"]+)\"|'([^']+)'|([A-Za-z0-9_-]+))"))]
    (when-let [[_ dq sq bare] (and rest-s (re-find pat rest-s))]
      (let [v (str/trim (or dq sq bare ""))]
        (when-not (str/blank? v) v)))))

(def ^:private preamble-line-re
  #"^\s*\\(?:usepackage|usetikzlibrary|usepgfplotslibrary|pgfplotsset|tikzset|definecolor|colorlet|newcommand|renewcommand|DeclareMathOperator)\b")

(defn normalize-tikz-source
  "Ensure authors can write either full standalone documents
  (`\\usepackage{...}\\begin{document}...\\end{document}`) or concise shorthand
  blocks (`\\begin{tikzpicture}...\\end{tikzpicture}`, ` ```chemfig `, ` ```forest `, etc.).
  Leaves inputs that already contain `\\begin{document}` untouched."
  [lang code]
  (let [s       (str/replace (str code) "\r\n" "\n")
        trimmed (str/trim s)]
    (cond
      (str/blank? trimmed)
      s

      (str/includes? s "\\begin{document}")
      s

      :else
      (let [lines (str/split-lines s)
            [pre-lines body-lines]
            (split-with (fn [line]
                          (let [t (str/trim line)]
                            (or (str/blank? t)
                                (str/starts-with? t "%")
                                (boolean (re-find preamble-line-re t)))))
                        lines)
            auto-pkg (cond
                       (and (= "chemfig" lang) (not (str/includes? s "{chemfig}")))
                       "\\usepackage{chemfig}"

                       (and (= "circuitikz" lang) (not (str/includes? s "{circuitikz}")))
                       "\\usepackage{circuitikz}"

                       (and (#{"tikz-cd" "tikzcd"} lang) (not (str/includes? s "{tikz-cd}")))
                       "\\usepackage{tikz-cd}"

                       (and (= "forest" lang) (not (str/includes? s "{forest}")))
                       "\\usepackage{forest}"

                       :else nil)
            preamble (->> (concat (when auto-pkg [auto-pkg]) pre-lines)
                          (remove str/blank?)
                          (str/join "\n"))
            body-raw (str/trim (str/join "\n" body-lines))
            body     (if (and (= "tikz" lang)
                              (not (str/blank? body-raw))
                              (not (str/includes? body-raw "\\begin{"))
                              (not (str/includes? body-raw "\\chemfig"))
                              (not (str/includes? body-raw "\\Forest")))
                       (str "\\begin{tikzpicture}\n" body-raw "\n\\end{tikzpicture}")
                       body-raw)]
        (str (when-not (str/blank? preamble) (str preamble "\n"))
             "\\begin{document}\n"
             body "\n"
             "\\end{document}")))))

(defn- locate-bundle-entry!
  [bundle-dir candidates what]
  (or (first (for [rel candidates
                   :when (fs/regular-file? (fs/path bundle-dir rel) {:nofollow-links true})]
               rel))
      (throw (ex-info (str "clogem-press: plugin tikz: bundle directory " bundle-dir
                           " is missing required " what " (checked "
                           (str/join ", " candidates) ").")
                      {:babashka/exit 1
                       :clogem/plugin-error "tikz"}))))

(defn render-tikz-fence
  "Create a `:code-fences` handler bound to `plugin-opts`."
  [plugin-opts]
  (fn [{:keys [cfg lang code info page-ctx opts]}]
    (let [merged      (merge plugin-opts opts)
          eff-cfg     (or cfg (:cfg page-ctx))
          from-path   (:from-path page-ctx)
          raw-code    (str/replace (str code) "\r\n" "\n")
          norm-code   (normalize-tikz-source lang raw-code)
          fence-inv   (parse-fence-bool info "invert" from-path)
          fence-copy  (parse-fence-bool info "copy" from-path)
          fence-font  (parse-fence-str info "cjk-font")
          bundle-dir  (plugins/ensure-cached-archive!
                       eff-cfg
                       :tikz
                       (cond-> {:url        (:url merged)
                                :sha256     (:sha256 merged)
                                :version    (:version merged)
                                :env        tikzjax-env
                                :local-path (:bundle-path merged)}
                         (:archive merged) (assoc :archive (:archive merged))))
          engine-js   (locate-bundle-entry!
                       bundle-dir
                       ["tikzjax-cjk.js" "dist/tikzjax-cjk.js" "tikzjax.js"]
                       "TikZJax engine script")
          fonts-css   (first (for [rel ["fonts.css" "dist/fonts.css" "styles.css"]
                                   :when (fs/regular-file? (fs/path bundle-dir rel) {:nofollow-links true})]
                               rel))
          cfg-json    (plugins/json-script-content
                       {:invertDark (boolean (:invert-dark merged true))
                        :copyButton (boolean (:copy-button merged true))
                        :cjkFont    (or (:cjk-font merged) "serif")})
          attrs       (cond-> {:class           "clogem-tikz"
                               :data-tikz-fence lang
                               :data-tikz-code  norm-code}
                        (some? fence-inv)  (assoc :data-tikz-invert (str fence-inv))
                        (some? fence-copy) (assoc :data-tikz-copy (str fence-copy))
                        (some? fence-font) (assoc :data-tikz-cjk-font fence-font))]
      {:hiccup  [:div attrs
                 [:pre.clogem-tikz__source
                  [:code raw-code]]]
       :assets  [{:dir-source (str bundle-dir) :prefix ""}
                 {:path "tikz.css"     :resource "clogem_plugin/tikz/tikz.css"}
                 {:path "tikz-init.js" :resource "clogem_plugin/tikz/tikz-init.js"}]
       :styles  (cond-> []
                  fonts-css (conj fonts-css)
                  true      (conj "tikz.css"))
       :scripts [{:src engine-js :defer true}
                 {:src "tikz-init.js" :defer true}]
       :head    [[:script {:type "application/json"
                           :id   "clogem-plugin-tikz-config"}
                  (h/raw cfg-json)]]})))

(defn build-code-fences
  [opts]
  (let [fences (:fences opts ["tikz"])
        hfn    (render-tikz-fence opts)]
    (into {}
          (map (fn [f]
                 [(str/lower-case (str/trim (str f))) hfn]))
          fences)))

(defn plugin
  []
  {:id                 :tikz
   :api-version        1
   :min-clogem-version "0.3.0"
   :default-opts       default-opts
   :validate-opts      validate-opts
   :code-fences        build-code-fences})
