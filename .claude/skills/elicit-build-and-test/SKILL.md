---
name: elicit-build-and-test
description: Build the ElicitSurvey module images and manuals and run the platform's checks and full test - buildDockerImages.sh targets and switches, buildManuals.sh, checkBrand.sh, checkLicense.sh, checkLanguages.sh, checkReservedPaths.sh, check-properties.sh and fullTest.sh stages and logs. Use before building images, when a build or check fails, or when asked to run the full test.
---

# Building, checking and testing the platform

All scripts are at the umbrella root. `buildDockerImages.sh` runs the checks in this order before
it builds anything: `checkLanguages.sh`, `checkBrand.sh`, `checkLicense.sh`, `checkReservedPaths.sh`.

- `checkLanguages.sh` — the images carry English only and `elicit-i18n/` gives Survey, Admin and
  Author the same languages (details in `.claude/rules/i18n.md`).
- `checkReservedPaths.sh` — the reserved first segments of a survey path are one list (details in
  `.claude/rules/reserved-paths.md`).
- `checkBrand.sh [--sync]` — the default brand is one brand (umbrella NFR-015): the copy Survey,
  Admin and Author each embed at `src/main/resources/META-INF/brand/` is `elicit-brand/` file for
  file (a module's license header on a stylesheet and the SVG masters in `images/source/` aside), and every color
  `docs/manual/elicit-brand.sty` defines is a color of `colors/brand-colors.css` with the same
  value. `--sync` copies `elicit-brand/` into the modules first; the `.sty` is edited by hand. Run
  by `buildDockerImages.sh` after `checkLanguages.sh`.
- `checkLicense.sh` — one copyright holder and license everywhere (umbrella C-014): `LICENSE.MD`
  in Survey, Admin, FHHS, Author and `elicit_db` is the umbrella's file (PolyForm Noncommercial
  1.0.0, Elicit Software LLC, and the note that portions were contributed by the University of
  Michigan); Pedigree's `LICENSE.md` is MIT with the same holder and note; each Java module's
  header plugin writes `Copyright (C) 2025 - <year> Elicit Software LLC` and every existing header
  reads so, the Flyway migrations included. The University is named in the LICENSE files and
  nowhere else. Never paste or edit a header; the build writes it. Run by `buildDockerImages.sh`
  after `checkBrand.sh`.

- `buildDockerImages.sh [Target ...]` — build the module images in parallel
  (all five by default, or just the named ones), one log per target under
  `build-logs/`, with a summary and a non-zero exit if any build failed. The
  default targets `elicit_db` and `Keycloak` are not modules: `elicit_db/buildDockerImage.sh`
  builds `elicitsoftware/elicit_db:latest` from the role and schema scripts, which the stack
  runs with `RELEASE_TAG=latest`, and `keycloak/buildDockerImage.sh` builds
  `elicitsoftware/elicit_keycloak:latest` from the realm and smoke-tests it. The
  last default target, `Manual`, is not a module and builds no image: it runs
  `docs/manual/check-properties.sh` and then `docs/manual/build-manual.sh`, so
  the installation manual is gated against the code and stamped from the same
  tree as the images (`SKIP_MANUAL=1`, or naming targets without it, skips the
  target; `SKIP_PROPERTY_CHECK=1` typesets without the gate; a `Manual`-only run
  prints no port warnings). There
  is no build-time dependency between the images; each module's tests use a
  distinct Quarkus test port (Survey 8089, Admin 8090, FHHS 8091, Author 8092).
  PREMM5 is not built (that module is not cloned and is commented out of
  compose). Ctrl-C stops the module builds too (Bash would otherwise leave them
  running as orphans that hold `target/` and the test ports while the lock is released),
  and the script warns about listeners on ports 8080-8084 and 8089-8092 before it starts:
  a dev-mode Survey on 8080 stalls the Survey test suite, because the test data points
  post-survey-action and report URLs at `localhost:8080` and dev mode parks requests while
  it restarts, so each such call waits out the Survey clients' 60-second answer timeout
  before it fails.
- `buildManuals.sh [Target ...]` — typeset every manual fresh, one after another: `Platform`
  (the installation manual here, gated by `check-properties.sh`), `Admin`, `Author` (the
  in-application manuals) and `AuthorInstallation` (gated by the same script). Each runs its own
  `build-manual.sh` after removing that manual's latexmk `build/` directory. A module that is not
  cloned is skipped; a failure does not stop the rest, and the run exits non-zero. The module image
  scripts reuse the PDFs it writes, so `./buildManuals.sh && ./buildDockerImages.sh` gives images
  carrying manuals stamped by this run.

- `fullTest.sh` — the full platform test, stopping at the first failing stage: build the
  images, a greenfield run (`resetDatabase.sh V3`, then `e2e-tests`), a brownfield run
  (`resetDatabase.sh V2`, Survey restarted, then `e2e-tests`), and both multi-site suites.
  One log per stage under `test-logs/` (ignored by git), including the surveys, report
  schemas and `dim_step` count after each run. `SKIP_BUILD=1` reuses the images already
  built. It runs the local builds (`RELEASE_TAG=latest` unless the caller names another tag). The greenfield start waits for every service but FHHS, which is not ready until
  the suite imports the survey. About 35 minutes.

The e2e suites themselves are described in `.claude/rules/e2e.md`; the `platform-test-runner`
and `consistency-checker` agents run the full test and the checks as background jobs.
