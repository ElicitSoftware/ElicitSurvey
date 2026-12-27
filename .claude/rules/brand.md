---
paths:
  - "elicit-brand/**"
  - "test-brand/**"
  - "test-partial-brand/**"
  - "**/META-INF/brand/**"
  - "docs/manual/elicit-brand.sty"
  - "checkBrand.sh"
  - "docs/BRAND_SYSTEM_IMPLEMENTATION_GUIDE.md"
---

# Branding

`elicit-brand/` is the default brand (colors, typography, `theme.css`,
`brand-config.json`). The compose file can mount it read-only at `/opt/brand` in the Survey,
Admin, Author and preview containers via `brand.file.system.path` (commented out by default;
the images' embedded copy is what shows). It is the **source**: the Choice E mark
(`images/source/` holds the SVG masters; the applications read the fixed names
`HorizontalLogo.png`, `icon-white.png` and `favicon.ico`), primary `#0A3D62`, and IBM Plex
Sans, Sans Arabic and Mono as WOFF2 files under `typography/fonts/`. Each module embeds a copy
as its fallback and `checkBrand.sh` keeps the copies identical: change the brand here, then
`./checkBrand.sh --sync`, and commit in each module. A relative `url()` in a brand stylesheet
is resolved against the brand by each `AppConfig` (Survey serves brand files at `/brand/`,
Admin and Author at `/api/brand/`), which is how the fonts load without a third-party host
(UC-014 BR-007). `test-brand/` and
`test-partial-brand/` exercise fallback behavior when a brand omits assets.
See `docs/BRAND_SYSTEM_IMPLEMENTATION_GUIDE.md`.

- `checkBrand.sh [--sync]` — the default brand is one brand (umbrella NFR-015): the copy Survey,
  Admin and Author each embed at `src/main/resources/META-INF/brand/` is `elicit-brand/` file for
  file (a module's license header on a stylesheet and the SVG masters in `images/source/` aside), and every color
  `docs/manual/elicit-brand.sty` defines is a color of `colors/brand-colors.css` with the same
  value. `--sync` copies `elicit-brand/` into the modules first; the `.sty` is edited by hand. Run
  by `buildDockerImages.sh` after `checkLanguages.sh`.

