;; Copyright (c) 2026 clogem-press contributors. EPL-2.0 (see LICENSE).
(ns clogem-plugin.zoom
  "Official `:zoom` plugin — smooth click-to-zoom lightbox on content images
  powered by vendored `medium-zoom@1.1.0` (~3.7 KB gzipped, MIT).

  Inspects each page's rendered hiccup via `:page-transform` and emits zero
  CSS/JS bytes on pages without content images."
  (:require [clojure.string :as str]
            [hiccup2.core :as h]
            [clogem.plugins :as plugins]))

(def medium-zoom-version "1.1.0")
(def medium-zoom-sha256  "6603320c02180d81b16dca4971f52763035ebc6ff18bd38729a47ff062be8d67")

(def default-opts
  {:selector   ".clogem-content img"
   :exclude    ".no-zoom, .avatar, a img, .clogem-icon, .clogem-title-badge"
   :margin     24
   :background "var(--blurBg)"})

(def ^:private known-opt-keys
  #{:selector :exclude :margin :background})

(defn validate-opts
  [opts]
  (let [{:keys [selector exclude margin background]} opts
        unknown (remove known-opt-keys (keys opts))]
    (cond-> []
      (not (and (string? selector) (not (str/blank? selector))))
      (conj {:level   :error
             :message (str ":selector is " (pr-str selector)
                           ", but it must be a non-blank CSS selector string.")
             :hint    "Default: \".clogem-content img\"."})

      (not (or (nil? exclude) (string? exclude)))
      (conj {:level   :error
             :message (str ":exclude is " (pr-str exclude)
                           ", but it must be a CSS selector string or nil.")
             :hint    "Default: \".no-zoom, .avatar, a img, .clogem-icon, .clogem-title-badge\"."})

      (not (and (number? margin) (<= 0 margin 200)))
      (conj {:level   :error
             :message (str ":margin is " (pr-str margin)
                           ", but it must be a number between 0 and 200.")
             :hint    "Default: 24 (pixels around zoomed image)."})

      (not (and (string? background) (not (str/blank? background))))
      (conj {:level   :error
             :message (str ":background is " (pr-str background)
                           ", but it must be a non-blank CSS colour or variable string.")
             :hint    "Default: \"var(--blurBg)\"."})

      (seq unknown)
      (into (for [k unknown]
              {:level   :warning
               :message (str "unknown option " (pr-str k) " (ignored).")
               :hint    "Supported :zoom options: :selector, :exclude, :margin, :background."})))))

(defn- split-tag-classes
  [tag-kw]
  (let [parts (str/split (name tag-kw) #"\.")]
    [(first parts) (set (rest parts))]))

(defn- elem-classes
  [tag-kw attrs]
  (let [[_ tag-cls] (split-tag-classes tag-kw)
        attr-cls    (when (and (map? attrs) (some? (:class attrs)))
                      (->> (str/split (str (:class attrs)) #"\s+")
                           (remove str/blank?)
                           set))]
    (into tag-cls attr-cls)))

(defn- content-container?
  [tag-kw attrs]
  (contains? (elem-classes tag-kw attrs) "clogem-content"))

(defn- img-element?
  [tag-kw]
  (let [[base] (split-tag-classes tag-kw)]
    (= "img" (str/lower-case base))))

(defn- find-content-nodes
  "Collect all `.clogem-content` hiccup subtrees inside `node`."
  [node]
  (cond
    (vector? node)
    (let [tag (first node)]
      (if (keyword? tag)
        (let [attrs (when (map? (second node)) (second node))
              kids  (if attrs (subvec node 2) (subvec node 1))]
          (if (content-container? tag attrs)
            [node]
            (vec (mapcat find-content-nodes kids))))
        (vec (mapcat find-content-nodes node))))

    (sequential? node)
    (vec (mapcat find-content-nodes node))

    :else []))

(defn- subtree-has-img?
  "True when `node` contains at least one `:img` hiccup element or raw HTML
  `<img ...>` tag (such as an image inside a rendered `::: tabs` block)."
  [node]
  (cond
    (vector? node)
    (let [tag (first node)]
      (if (keyword? tag)
        (or (img-element? tag)
            (let [kids (if (map? (second node)) (subvec node 2) (subvec node 1))]
              (boolean (some subtree-has-img? kids))))
        (boolean (some subtree-has-img? node))))

    (sequential? node)
    (boolean (some subtree-has-img? node))

    (string? node)
    (boolean (re-find #"(?i)<img\b" node))

    (record? node)
    (boolean (re-find #"(?i)<img\b" (str node)))

    :else false))

(defn has-content-images?
  "Inspect `hiccup` for content images:
    - When `hiccup` contains `.clogem-content` subtrees, checks only inside
      `.clogem-content` (ignoring navbar logos, sidebar avatars, and chrome);
    - When `hiccup` is a full `:html` document without `.clogem-content`
      (e.g. homepage, index, archive, or redirect stub), returns false;
    - When `hiccup` is a bare content fragment (e.g. unit tests), checks the
      fragment directly."
  [hiccup]
  (let [content-roots (find-content-nodes hiccup)]
    (cond
      (seq content-roots)
      (boolean (some subtree-has-img? content-roots))

      (and (vector? hiccup) (= :html (first hiccup)))
      false

      :else
      (subtree-has-img? hiccup))))

(defn transform-page
  [{:keys [hiccup opts]}]
  (if-not (has-content-images? hiccup)
    {:hiccup hiccup}
    (let [cfg-json (plugins/json-script-content
                    {:selector   (:selector opts)
                     :exclude    (:exclude opts)
                     :margin     (:margin opts)
                     :background (:background opts)})]
      {:hiccup  hiccup
       :assets  [{:path "medium-zoom.min.js" :resource "clogem_plugin/zoom/medium-zoom.min.js"}
                 {:path "zoom.css"           :resource "clogem_plugin/zoom/zoom.css"}
                 {:path "zoom-init.js"       :resource "clogem_plugin/zoom/zoom-init.js"}]
       :styles  ["zoom.css"]
       :scripts ["medium-zoom.min.js" "zoom-init.js"]
       :head    [[:script {:type "application/json"
                           :id   "clogem-plugin-zoom-config"}
                  (h/raw cfg-json)]]})))

(def plugin
  {:id                 :zoom
   :api-version        1
   :min-clogem-version "0.3.0"
   :default-opts       default-opts
   :validate-opts      validate-opts
   :page-transform     transform-page})
