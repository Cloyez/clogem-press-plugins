# `cloyez/clogem-press-plugins`

Official Plugin API v1 monorepo for [`clogem-press`](https://github.com/Cloyez/clogem-press) — self-hosted, zero-CDN, WCAG-AA accessible plugins with per-page zero-overhead asset loading.

## Official Plugins

| Plugin | Namespace | `:deps/root` | Purpose |
| --- | --- | --- | --- |
| [`:tabs`](./tabs/README.md) | `clogem-plugin.tabs` | `"tabs"` | Accessible WAI-ARIA `::: tabs` panels with `@tab` / `@tab:active`, nested Markdown/code/diagrams, `:underline` & `:pills` styles, optional cross-tab label sync, and full no-JS fallback. |
| [`:diagrams`](./diagrams/README.md) | `clogem-plugin.diagrams` | `"diagrams"` | Self-hosted Mermaid v11 (`11.4.1`, SHA-256 verified & cached at build time) for `mermaid`, `flowchart`, and `sequence` code fences with per-block theme overrides and live dark/light mode sync. |
| [`:zoom`](./zoom/README.md) | `clogem-plugin.zoom` | `"zoom"` | Click-to-zoom lightbox on article images powered by bundled `medium-zoom@1.1.0` (~3.7 KB gzipped), injecting **zero bytes** on pages without content images. |
| [`:tikz`](./tikz/README.md) | `clogem-plugin.tikz` | `"tikz"` | Self-hosted LaTeX & TikZ diagram rendering (`tikzpicture`, `circuitikz`, `pgfplots`, `tikz-cd`, `chemfig`, `forest`, `siunitx`, and 44 TeX packages) powered by the v2 WebAssembly TeX Worker (SHA-256 verified & cached at build time) with native `\DeclareUnicodeCharacter` CJK layout (Chinese node IDs & auto line wrapping), WOFF2 fonts, and 3x HD PNG export. |

---

## Installation

You can consume `cloyez/clogem-press-plugins` in three ways:

### 1. Selective Per-Plugin Git `:deps` (`:deps/root`)

Pull only the specific plugin(s) your site uses in your site's `bb.edn`:

```clojure
;; bb.edn
{:deps
 {io.github.cloyez/clogem-press-plugins$tabs
  {:git/url   "https://github.com/Cloyez/clogem-press-plugins.git"
   :git/tag   "v0.1.0"
   :git/sha   "<40-char-commit-sha>"
   :deps/root "tabs"}

  io.github.cloyez/clogem-press-plugins$diagrams
  {:git/url   "https://github.com/Cloyez/clogem-press-plugins.git"
   :git/tag   "v0.1.0"
   :git/sha   "<40-char-commit-sha>"
   :deps/root "diagrams"}}}
```

Then enable them in `site.edn`:

```clojure
;; site.edn
{:plugins
 [{:ns clogem-plugin.tabs
   :opts {:style :underline :remember-selection false}}
  {:ns clogem-plugin.diagrams
   :opts {:theme :auto}}]}
```

### 2. Aggregate Monorepo Git `:deps`

Depend on the repository root `deps.edn` to make all official plugin namespaces available on the classpath (unused plugins still have zero build/bundle impact unless listed in `site.edn` `:plugins`):

```clojure
;; bb.edn
{:deps
 {io.github.cloyez/clogem-press-plugins
  {:git/url "https://github.com/Cloyez/clogem-press-plugins.git"
   :git/tag "v0.1.0"
   :git/sha "<40-char-commit-sha>"}}}
```

```clojure
;; site.edn
{:plugins
 [{:ns clogem-plugin.tabs}
  {:ns clogem-plugin.diagrams}
  {:ns clogem-plugin.zoom}
  {:ns clogem-plugin.tikz}]}
```

### 3. Zero-Deps Local `:path`

Point `:path` in `site.edn` directly at a local checkout or submodule — no `bb.edn` required:

```clojure
;; site.edn
{:plugins
 [{:path "plugins/tabs"
   :opts {:style :pills :remember-selection true}}
  {:path "plugins/diagrams"
   :opts {:theme :auto}}
  {:path "plugins/zoom"}
  {:path "plugins/tikz"}]}
```

---

## Guarantees

- **Zero External CDN Requests**: Every script and stylesheet is self-hosted under `<out>/clogem/plugins/<id>/` with 8-char SHA-256 `?v=` cache-busting fingerprints.
- **Per-Page Conditional Injection**: Assets are emitted only on pages that actually render a tab container, diagram fence, or content image.
- **Theme & Preset Harmony**: Built on `clogem-press` CSS custom properties across all 4 colour modes (`light`, `read`, `dark`, `auto`) and all 7 visual presets.
- **Decoupled Multilingual Article Switching**: All client scripts automatically re-initialize on `clogem:article-lang-change`.

## License

Copyright (c) 2026 clogem-press contributors. Distributed under the [Eclipse Public License 2.0 (EPL-2.0)](./LICENSE).
`:zoom` bundles `medium-zoom@1.1.0` under its upstream MIT License; `:tikz` (`tikz/`) is additionally offered under the EPL-2.0 Exhibit A Secondary License (`GPL-3.0-or-later`, scoped strictly to `tikz/`; see [`tikz/LICENSE`](./tikz/LICENSE)) and fetches the standalone prebuilt WebAssembly/WOFF2 TeX engine archive under `GPL-3.0-or-later`.
