# `:tikz` (`clogem-plugin.tikz`)

Self-hosted LaTeX & **TikZ** diagram plugin (`tikzpicture`, `circuitikz`, `pgfplots`, `tikz-cd`, `chemfig`, `forest`, `siunitx`, `mathtools`, `tikz-3dplot`, `tikz-feynhand`, and 44 bundled TeX packages) for `clogem-press`, powered by the v2 WebAssembly TeX Worker engine with **native `\DeclareUnicodeCharacter` CJK (Chinese / Japanese / Korean) layout** and **one-click 3x HD font-inlined PNG export**.

---

## Guarantees & v2 Engine Highlights

- **Zero External CDN Requests & Per-Page Zero Overhead**: Pages without a `tikz` code fence emit **0 bytes** of TikZJax styles or scripts. When a page contains a claimed fence, `clogem.plugins/ensure-cached-archive!` verifies the SHA-256 of the prebuilt bundle archive (with 152 externalized WOFF2 TeX fonts + ~18 KB `fonts.css`), caches it under `<tools-cache>/plugins/tikz/<version>/`, and emits all assets under `<out>/clogem/plugins/tikz/` with `?v=<sha8>` fingerprints.
- **Fine-Grained Native CJK Layout**: Uses `\DeclareUnicodeCharacter` + `\ifincsname` inside the WebAssembly TeX engine — supporting **Chinese TikZ node IDs** (`\node (输入) {输入};`), **automatic Chinese line breaking** with kinsoku punctuation rules inside `text width=...` boxes, and native Computer Modern glyphs for 250 accented Latin/math characters.
- **44 Bundled LaTeX Packages & Fast Preamble Snapshots**: Out-of-the-box support for `forest`, `siunitx`, `mathtools`, `xparse`/`expl3`, `circuitikz`, `pgfplots`, `pgfplotstable`, `chemfig`, `tikz-cd`, `tikz-3dplot`, `tikz-feynhand`, and 84 TikZ libraries, plus IndexedDB preamble snapshots and exact line-number diagnostic cards.
- **4 Colour Modes (`light` / `read` / `dark` / `auto`)**: Theme-neutral `currentColor` ink and `.tz-paper-*` classes follow `--textColor` and `--mainBg` at WCAG-AA contrast across light, sepia reading, and dark modes with zero recompiles.
- **Decoupled Multilingual Switching & Mobile Containment**: Listens to `clogem:article-lang-change` to upgrade newly swapped language variants in place, scrolls wide diagrams horizontally inside `.clogem-tikz`, and degrades cleanly to `<pre><code>` source when JavaScript is disabled.

---

## Installation

### 1. Per-Plugin Git `:deps` (`:deps/root "tikz"`)

```clojure
;; bb.edn
{:deps
 {io.github.cloyez/clogem-press-plugins$tikz
  {:git/url   "https://github.com/Cloyez/clogem-press-plugins.git"
   :git/tag   "v0.2.0"
   :git/sha   "<40-char-commit-sha>"
   :deps/root "tikz"}}}
```

```clojure
;; site.edn
{:plugins
 [{:ns clogem-plugin.tikz}]}
```

### 2. Zero-Deps Local `:path`

```clojure
;; site.edn
{:plugins
 [{:path "plugins/tikz"}]}
```

---

## Configuration (`:opts`)

| Option | Type | Default | Description |
| --- | --- | --- | --- |
| `:fences` | vector of strings | `["tikz"]` | Code fence languages claimed by this plugin (e.g. `["tikz" "chemfig" "circuitikz" "forest"]`). |
| `:invert-dark` | boolean | `true` | Automatically adapt default black ink and white fills for dark & reading colour modes. |
| `:copy-button` | boolean | `true` | Show the floating top-left button on hover to copy a 3x high-DPI font-inlined PNG. |
| `:cjk-font` | string | `"serif"` | Default non-Western (CJK) font applied uniformly to rendered SVGs and exported PNGs: `"serif"` (宋体/明体, LaTeX academic default), `"sans"` (黑体/苹方/雅黑), `"kai"` (楷体/霞鹜文楷), `"inherit"` (follow page prose font), or any custom CSS `font-family` stack. |
| `:bundle-path` | string or `nil` | `nil` | Optional local path to an unpacked TikZJax web bundle directory for offline builds (can also be supplied via the `CLOGEM_TIKZJAX` environment variable). |
| `:url` | string | Official release `.zip` URL | Prebuilt TikZJax bundle archive URL (`.zip` or `.tar.gz`). |
| `:sha256` | 64-char hex string | `a408d38a...b365e` | Exact SHA-256 pin verified by `ensure-cached-archive!`. |
| `:version` | string | `"2.1.0"` | Cache directory version segment under `<tools-cache>/plugins/tikz/`. |
| `:archive` | `:zip`, `:tar.gz`, or `nil` | `nil` (auto) | Optional explicit archive format override. |

---

## Markdown Usage & Examples

### 1. CJK + Math Flowchart (Chinese Node IDs & Line Wrapping)

````markdown
```tikz
\begin{tikzpicture}[>=stealth, node distance=3cm]
  \node[draw, rounded corners, minimum height=0.8cm] (输入) {输入信号 $x(t)$};
  \node[draw, rounded corners, right of=输入, minimum height=0.8cm] (滤波) {低通滤波器};
  \node[draw, rounded corners, right of=滤波, minimum height=0.8cm] (输出) {输出响应 $y(t)$};
  \draw[->] (输入) -- (滤波);
  \draw[->] (滤波) -- (输出);
\end{tikzpicture}
```
````

### 2. Circuits, Syntax Trees & Physics Units (`circuitikz`, `forest`, `siunitx`)

````markdown
```tikz
\usepackage{circuitikz}
\usepackage{siunitx}
\begin{document}
\begin{circuitikz}[american, voltage shift=0.5]
  \draw (0,0) to[isource, l=$I_0$, v=$V_0$] (0,2.6)
              to[short, -*, i=$I_0$] (2.4,2.6)
              to[R=\SI{10}{\kilo\ohm}] (2.4,0) -- (0,0);
\end{circuitikz}
\end{document}
```
````

### 3. Per-Fence Overrides & `%!tikz` Directives

````markdown
```tikz invert=false copy=false
%!tikz scale=1.15
\begin{tikzpicture}
  \filldraw[fill=yellow!25, draw=black] (0,0) circle (0.8cm) node {固定配色};
\end{tikzpicture}
```
````

---

## Licensing

All Clojure and JS/CSS glue files in `plugins/tikz/` are original code licensed under **EPL-2.0** with an **EPL-2.0 Exhibit A Secondary License (`GPL-3.0-or-later`)** scoped strictly to this `tikz/` directory (see [`tikz/LICENSE`](./LICENSE)), keeping `clogem-press` and all sibling plugins purely under `EPL-2.0` while remaining fully compatible with the separately cached `GPL-3.0-or-later` WebAssembly TeX engine archive.
