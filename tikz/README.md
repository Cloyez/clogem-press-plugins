# `:tikz` (`clogem-plugin.tikz`)

Self-hosted LaTeX & **TikZ** diagram plugin (`tikzpicture`, `circuitikz`, `pgfplots`, `tikz-cd`, `chemfig`, `tikz-3dplot`) for `clogem-press`, powered by `core-tikzjax-pro` with **out-of-the-box CJK (Chinese / Japanese / Korean) compatibility** and **one-click HD font-inlined PNG export**.

Built upon the original [TikZJax](https://github.com/kisonecat/tikzjax) WebAssembly engine (by `@kisonecat` & `@drgrice1`) and `obsidian-tikzjax` (by `@artisticat1`). While native TikZJax builds omit CJK font packages—causing Chinese labels inside `tikzpicture` nodes to fail compilation or disappear—`:tikz` automatically measures mixed Chinese/ASCII character widths via `\makebox` placeholders during TeX layout and restores crisp native Unicode CJK glyphs into the rendered SVG.

---

## Guarantees

- **Zero External CDN Requests & Per-Page Zero Overhead**: Pages without a `tikz` code fence emit **0 bytes** of TikZJax styles or scripts. When a page contains a claimed fence, `clogem.plugins/ensure-cached-archive!` verifies the SHA-256 of the prebuilt bundle archive, caches it under `<tools-cache>/plugins/tikz/<version>/`, and emits all assets under `<out>/clogem/plugins/tikz/` with `?v=<sha8>` fingerprints.
- **4 Colour Modes (`light` / `read` / `dark` / `auto`)**: Black/white diagram strokes automatically follow `--textColor` and `--mainBg` at WCAG-AA contrast across light, sepia reading, and dark modes without black-on-black text.
- **Decoupled Multilingual Switching**: Listens to `clogem:article-lang-change` to upgrade newly swapped language variants in place without full page reloads.
- **Mobile Viewport Containment & No-JS Fallback**: Wide diagrams scroll horizontally inside `.clogem-tikz` without overflowing narrow viewports, and degrade cleanly to readable `<pre><code>` source when JavaScript is disabled.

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
| `:fences` | vector of strings | `["tikz"]` | Code fence languages claimed by this plugin (e.g. `["tikz" "chemfig" "circuitikz" "tikz-cd"]`). |
| `:invert-dark` | boolean | `true` | Automatically adapt black/white diagram strokes and fills for dark & reading colour modes. |
| `:copy-button` | boolean | `true` | Show the floating top-left button on hover to copy a 3x high-DPI font-inlined PNG. |
| `:bundle-path` | string or `nil` | `nil` | Optional local path to an unpacked `core-tikzjax-pro` web bundle directory for offline builds (can also be supplied via the `CLOGEM_TIKZJAX` environment variable). |
| `:url` | string | Official release `.zip` URL | Prebuilt TikZJax CJK bundle archive URL (`.zip` or `.tar.gz`). |
| `:sha256` | 64-char hex string | `2b4b8a64...e2a7f` | Exact SHA-256 pin verified by `ensure-cached-archive!`. |
| `:version` | string | `"1.0.0"` | Cache directory version segment under `<tools-cache>/plugins/tikz/`. |
| `:archive` | `:zip`, `:tar.gz`, or `nil` | `nil` (auto) | Optional explicit archive format override. |

---

## Markdown Usage & Examples

### 1. CJK + Math Flowchart (Concise or Full Standalone Form)

Both concise `\begin{tikzpicture}...\end{tikzpicture}` blocks and full `\usepackage{...}\begin{document}...\end{document}` blocks are supported:

````markdown
```tikz
\begin{tikzpicture}[>=stealth, node distance=2.8cm]
  \node[draw, rounded corners, minimum height=0.8cm] (in) {输入信号 $x(t)$};
  \node[draw, rounded corners, right of=in, minimum height=0.8cm] (flt) {低通滤波器};
  \node[draw, rounded corners, right of=flt, minimum height=0.8cm] (out) {输出响应 $y(t)$};
  \draw[->] (in) -- (flt);
  \draw[->] (flt) -- (out);
\end{tikzpicture}
```
````

### 2. Circuits, Plots & Chemistry (`\usepackage`)

````markdown
```tikz
\usepackage{circuitikz}
\begin{document}
\begin{circuitikz}[american, voltage shift=0.5]
  \draw (0,0) to[isource, l=$I_0$, v=$V_0$] (0,2.6)
              to[short, -*, i=$I_0$] (2.4,2.6)
              to[R=$R_1$] (2.4,0) -- (0,0);
\end{circuitikz}
\end{document}
```
````

### 3. Per-Fence Overrides

Disable dark-mode stroke inversion or the copy button on an individual block via fence attributes:

````markdown
```tikz invert=false copy=false
\begin{tikzpicture}
  \filldraw[fill=yellow!25, draw=black] (0,0) circle (0.8cm) node {固定配色};
\end{tikzpicture}
```
````
