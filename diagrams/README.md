# `:diagrams` (`clogem-plugin.diagrams`)

Self-hosted Mermaid v11 diagram plugin for `clogem-press`. Renders `mermaid`, `flowchart`, and `sequence` fenced code blocks into crisp inline SVGs with zero external CDN requests, per-block theme overrides, live dark/light mode re-rendering, and readable `<pre><code>` no-JS fallback.

## Build-Time Verified Asset Caching

`:diagrams` pins the official single-file **`mermaid@11.4.1`** bundle (`https://cdn.jsdelivr.net/npm/mermaid@11.4.1/dist/mermaid.min.js`) with hardcoded SHA-256 verification:

- **Version**: `11.4.1`
- **SHA-256**: `a43bc1afd446f9c4cc66ac5dd45d02e8d65e26fc5344ec0ef787f88d6ddb6f9e`

On the first build of a site that actually contains a diagram fence, `clogem.plugins/ensure-cached-file!` downloads and verifies `mermaid.min.js` into the shared plugin cache (`<tools-cache>/plugins/diagrams/11.4.1/mermaid.min.js`), re-verifying the SHA-256 hash on every subsequent build and copying it to `<out>/clogem/plugins/diagrams/mermaid.min.js`. Sites or pages without diagram fences download and ship **zero bytes** of Mermaid.

### Offline / Air-Gapped Override

Point either the `CLOGEM_MERMAID_JS` environment variable or `:opts {:mermaid-path "path/to/mermaid.min.js"}` at a local copy of `mermaid.min.js` to build completely offline.

## Configuration

```clojure
;; site.edn
{:plugins
 [{:ns   clogem-plugin.diagrams ; or :path "plugins/diagrams"
   :opts {:fences         ["mermaid" "flowchart" "sequence"]
          :theme          :auto      ; :auto | :default | :neutral | :dark | :forest | :base
          :security-level "strict"}}]} ; "strict" | "antiscript" | "sandbox" | "loose"
```

## Markdown Syntax & Per-Block Local Theme Overrides

### 1. Automatic Dark / Light Mode (`:theme :auto`)

````markdown
```mermaid
flowchart LR
  A[Markdown] --> B[clogem.plugins]
  B --> C[Self-Hosted SVG]
```
````

Under `:theme :auto` (default), diagrams render with `"default"` in light/sepia-read modes and `"dark"` in dark mode, automatically re-rendering live from the original diagram source whenever the reader toggles colour modes!

Shorthand `flowchart` and `sequence` fences are also registered by default:

````markdown
```sequence
Alice->>Bob: Hello from clogem-press!
Bob-->>Alice: Self-hosted SVG ready
```
````

### 2. Per-Fence Theme Attribute Override

Override the theme for a single diagram block directly on the code fence line (`theme=<name>` or `{theme: "<name>"}`):

````markdown
```mermaid theme=forest
flowchart TD
  Start --> ForestTheme
```

```sequence {theme: "neutral"}
Client->>Server: Request
Server-->>Client: Response
```
````

### 3. Inline Mermaid Directives & YAML Frontmatter

Native Mermaid `%%{init: ...}%%` directives and YAML `config.theme` frontmatter inside the diagram source take highest precedence and are preserved verbatim:

````markdown
```mermaid
%%{init: {'theme': 'base', 'themeVariables': { 'primaryColor': '#e0f2fe' }}}%%
graph LR
  A --> B
```
````

### Theme Precedence Summary

1. **Inline diagram directive** (`%%{init: {'theme': '...'}}%%` or YAML `---\nconfig:\n  theme: ...\n---`)
2. **Per-fence attribute** (`theme=forest` or `{theme: "dark"}` on the fence info string)
3. **Global plugin `:opts :theme`** (`:auto` dynamically tracks `theme-mode-dark` vs `theme-mode-light` / `theme-mode-read`)
