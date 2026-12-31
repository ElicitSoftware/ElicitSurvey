---
paths:
  - "docs/manual/**"
  - "buildManuals.sh"
---

# The installation manual

- `docs/manual/` — the **installation manual** (UC-001), a LaTeX/PDF that covers
  Survey and Admin, and FHHS and Pedigree as the worked example of a custom report
  service (UC-020, UC-021): topology, prerequisites, the database roles and
  schemas, the OIDC clients and roles, evaluating with the compose stack and installing
  a real site without it, the first
  sign-in, the service token, branding, translations, custom reports, securing a site (a chapter of
  descriptions closing with a checklist, UC-022), verification and the configuration
  reference.
  Built by `docs/manual/build-manual.sh` through a TeX Live container, stamped
  with the version the two modules agree on, and built alongside the images by
  `buildDockerImages.sh` (target `Manual`). Unlike the in-application manuals it is
  **not** packaged into any image — an operator reads it before any ElicitSurvey
  service exists. `docs/manual/check-properties.sh` gates the configuration
  reference against Survey's, Admin's and FHHS's `@ConfigProperty` declarations and
  `application.properties`; `buildDockerImages.sh` runs it before typesetting, so
  a drifted reference fails the build rather than reaching a release. Author's
  installation manual is separate (in Author, not built here), but its build runs
  this same script with `--manual … --modules Author`, and Admin's manual and
  Author's two read `elicit-brand.sty` from here: keep all three building.

- `buildManuals.sh [Target ...]` — typeset every manual fresh, one after another: `Platform`
  (the installation manual here, gated by `check-properties.sh`), `Admin`, `Author` (the
  in-application manuals) and `AuthorInstallation` (gated by the same script). Each runs its own
  `build-manual.sh` after removing that manual's latexmk `build/` directory. A module that is not
  cloned is skipped; a failure does not stop the rest, and the run exits non-zero. The module image
  scripts reuse the PDFs it writes, so `./buildManuals.sh && ./buildDockerImages.sh` gives images
  carrying manuals stamped by this run.

Upgrade procedures stay in `DeploymentScript.md` and are deliberately **not** in the
installation manual, which is stamped with one version and outlives it.
