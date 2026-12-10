# `:tabs` (`clogem-plugin.tabs`)

Accessible tabbed content containers (`::: tabs`) for `clogem-press` with full WAI-ARIA keyboard navigation, nested Markdown/code/diagram support, cross-group label synchronization, and graceful no-JS degradation.

## Configuration

```clojure
;; site.edn
{:plugins
 [{:ns   clogem-plugin.tabs     ; or :path "plugins/tabs"
   :opts {:style              :underline ; :underline (default) | :pills
          :remember-selection false}}]}  ; true | false (default)
```

### Options

| Option | Default | Allowed Values | Description |
| --- | --- | --- | --- |
| `:style` | `:underline` | `:underline`, `:pills` | Visual style of the tab bar across all 4 colour modes and 7 visual presets. |
| `:remember-selection` | `false` | `true`, `false` | Synchronize tabs sharing the same normalized label across the page and persist selection in `localStorage` / `sessionStorage` (`clogem-plugin-tabs`). When `false`, browser storage is never read or written. |

## Markdown Syntax

````markdown
::: tabs
@tab macOS / Linux
Run the Babashka build task:

```bash
bb build
```

@tab:active Windows
Run in PowerShell:

```powershell
bb build
```
:::
````

### Group Synchronization (`::: tabs <group-id>`)

Pass an optional group identifier after `tabs` to synchronize multiple tab blocks sharing that group ID on the same page:

```markdown
::: tabs pkg
@tab clojure
`deps.edn` configuration...
@tab babashka
`bb.edn` configuration...
:::
```

### Nested Markdown, Code Fences & Containers

- `@tab` markers inside fenced code blocks (`` ``` `` or `~~~`) or inner `:::` containers are never mistaken for outer tab delimiters.
- Use `:::: tabs` on the outer block and `:::` on inner blocks (`::: tip`, `::: details`, or even nested `::: tabs`) to nest containers cleanly.
- Nested code blocks and plugins (such as `:diagrams` Mermaid blocks) inside tabs automatically register their per-page styles and scripts.

## Accessibility & No-JS Fallback

- **Without JavaScript**: Every panel renders as a visible `<section class="clogem-tabs__panel">` with a styled `<div class="clogem-tabs__fallback-label">` heading, keeping 100% of content readable and searchable by Pagefind.
- **With JavaScript**: Upgrades to WAI-ARIA `role="tablist"`, `button[role="tab"]`, and `section[role="tabpanel"]` with `ArrowLeft` / `ArrowRight` (wrapping), `Home`, and `End` keyboard navigation.
