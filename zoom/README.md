# `:zoom` (`clogem-plugin.zoom`)

Zero-bloat click-to-zoom lightbox plugin for `clogem-press` article images, powered by bundled **`medium-zoom@1.1.0`** (~3.7 KB gzipped, MIT License).

## Zero-Byte Conditional Injection

`:zoom` uses the `:page-transform` hook to inspect each page's rendered hiccup for content images inside `.clogem-content`:
- Pages **with** content images automatically load `zoom.css`, `medium-zoom.min.js`, and `zoom-init.js`.
- Pages **without** content images (including homepages, archive/tag/category indexes, and text-only articles — even when the navbar or blogger sidebar has a logo or avatar!) inject **zero zoom CSS or JS bytes**.

## Configuration

```clojure
;; site.edn
{:plugins
 [{:ns   clogem-plugin.zoom ; or :path "plugins/zoom"
   :opts {:selector   ".clogem-content img"
          :exclude    ".no-zoom, .avatar, a img, .clogem-icon, .clogem-title-badge"
          :margin     24
          :background "var(--blurBg)"}}]}
```

### Options

| Option | Default | Allowed Values | Description |
| --- | --- | --- | --- |
| `:selector` | `".clogem-content img"` | Non-blank CSS selector | Elements eligible for click-to-zoom. |
| `:exclude` | `".no-zoom, .avatar, a img, .clogem-icon, .clogem-title-badge"` | CSS selector string or `nil` | Elements excluded via `Element.matches(...)` (linked images `a img`, avatars, icons, and `.no-zoom` images are skipped automatically). |
| `:margin` | `24` | Number `0..200` | Viewport margin in pixels around the zoomed image. |
| `:background` | `"var(--blurBg)"` | Non-blank CSS colour/var | Backdrop colour (defaults to `var(--blurBg)` with subtle backdrop blur across all 4 colour modes and 7 visual presets). |

## Opting Out Specific Images

Add the `no-zoom` class to any HTML `<img>` (or wrap an image in a Markdown link `[![alt](img.png)](https://...)`) to exclude it from zoom:

```html
<img src="/assets/badge.svg" alt="Build passing" class="no-zoom">
```

## Bundled Upstream Library

- **Package**: [`medium-zoom@1.1.0`](https://github.com/francoischalifour/medium-zoom) (MIT License)
- **SHA-256**: `6603320c02180d81b16dca4971f52763035ebc6ff18bd38729a47ff062be8d67`
