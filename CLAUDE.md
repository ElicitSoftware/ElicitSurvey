# Elicit — Umbrella Repo Context

This repository is the **meta project** for the Elicit platform. It holds no
application source of its own: it is the place the individual module repos are
cloned into, plus the compose file, brand assets, and scripts that wire them
together into a runnable local system.

Elicit is a modular survey platform built by Michigan Medicine — authoring,
delivery, administration, and custom reporting. See `README.md` for the
public-facing description of each module.

## Repo Topology — The Modules Are Not Submodules

This repository is `ElicitSoftware/ElicitSurvey` (renamed from `ElicitSoftware/Elicit` on
2026-12-09, #237; GitHub redirects the old name only until a repository called `Elicit` is
created in the organization, so never write the old name). A fresh clone lands in
`ElicitSurvey/`; an older checkout may still sit in a folder named `Elicit/`, which works the same.

There is **no `.gitmodules`**. Each module is an independent clone of its own
GitHub repo, dropped into this directory and excluded from this repo via
`.gitignore`. `git status` here will never show module changes.

| Directory     | Repo                         | What it is                                     |
| ------------- | ---------------------------- | ---------------------------------------------- |
| `Survey/`     | `ElicitSoftware/Survey`      | Subject-facing survey app (Quarkus + Vaadin)    |
| `Author/`     | `ElicitSoftware/Author`      | Authoring tool; exports `.elicit` definitions   |
| `Admin/`      | `ElicitSoftware/Admin`       | Administrator app (Quarkus + Vaadin)            |
| `FHHS/`       | `ElicitSoftware/FHHS`        | Family Health History Survey; headless REST     |
| `Pedigree/`   | `ElicitSoftware/Pedigree`    | R/Pedixplorer pedigree-drawing service (plumber) |
| `elicit_db/`  | `ElicitSoftware/PostgreSQL`  | Source of the `elicitsoftware/elicit_db` image  |
| `Prometheus/` | *tracked here*               | Prometheus config; not a repo, not in compose   |
| `postgresql/` | *not tracked, not a repo*    | Leftover of the old bind-mounted `PGDATA`; unused |

`cloneAllProjects.sh` bootstraps all six clones. `ElicitSoftware/PostgreSQL` is cloned as
`elicit_db/`, because `PostgreSQL/` and `postgresql/` (where the stack kept `PGDATA` until it
moved to a named volume, still present in older checkouts) are the same directory on macOS's
case-insensitive filesystem.

Author's GitHub repository, `ElicitSoftware/Author`, is public (owner, 2026-11-18), so
the umbrella's CI clones it anonymously like the other four.

Everything Author shares with the platform lives here once: the stack
(`docker-compose.yml`), the Keycloak realm (with the `elicit-author` client), the
`author` database script (`db-init/`), the curated translations
(`elicit-i18n/author/`) and the three end-to-end suites. Author has no `V3`; its `main` pairs
with the umbrella's `main`.

### Working Across Modules

- Edits inside a module directory belong to **that module's repo** — commit,
  branch, and open PRs there, not here.
- Modules routinely sit on **different branches** at the same time. Check
  `git -C <module> rev-parse --abbrev-ref HEAD` before starting; never assume
  they are all on `main`.
- A cross-cutting change (a schema change touching Survey + Admin + FHHS, say)
  needs a branch and a commit per repo. Confirm the branch/PR strategy with
  the user before committing across repos.
- The four Java modules (Survey, Admin, FHHS, Author) each carry their own
  `CLAUDE.md` and `AGENTS.md` with the conventions that govern them. Those take precedence inside their
  subtree. `Pedigree/` and `Prometheus/` have no such file.

## Terminology: Access Code vs. Token

The credential a respondent enters to reach a survey is the **access code**
(`survey.respondents.access_code`, `accessCode` in Java, `<ACCESS_CODE>` in email
templates, `{AccessCode}` in the FHHS SFTP XML template). "Token" means only a
question-text placeholder (`{<KEY>|default}`, `survey.relationships.token`) or an
OIDC/Bearer token. Never call the respondent credential a token.

## Module Conventions (shared by Survey, Admin, FHHS)

- Java 25, Quarkus 3.40.2.1 LTS, Maven. Vaadin 25.4.0 Flow for the two UI apps;
  FHHS is headless REST.
- **Hibernate ORM with Panache — not jOOQ.** Flyway migrations live under
  `src/main/resources/db/migration`.
- All three follow the **AI Unified Process** (AIUP): `docs/` is the source of
  truth for behavior, `src/` is the implementation. The `aiup-core` plugin
  supplies the skills (`/requirements`, `/entity-model`, `/use-case-diagram`,
  `/use-case-spec`, `/reverse-engineer`).
- They share one PostgreSQL database and the `survey` schema, which the Survey
  app owns.
- Use the **Quarkus Agent MCP tools** rather than raw `mvn` — these are
  existing projects, so start with `quarkus_update` and `quarkus_skills`. Do
  not run `mvn clean` while dev mode is running.

## Local Stack (`docker-compose.yml`)

The compose stack and everything bundled with it (Keycloak and its realm included) are for
development, evaluation and the e2e suites, never a production installation (umbrella C-018):
its defaults favor ease of use and are not hardened.

`docker-compose.yml` is **one file for both evaluation and development** (umbrella #201; there
is no `docker-compose.standalone.yml` any more). It needs nothing beside it: an evaluator
downloads it into an empty folder and runs `docker compose up -d`. So it mounts no host
directory, keeps its data in named volumes (`pgdata`, `mailpit-data`, `sftp-data`), carries the
`author` database script inline as a config, and sets `name: elicit`, so containers are
`elicit-<service>-1` and the database volume is `elicit_pgdata` whatever the folder is called.
Keep it that way: a bind mount or a file it needs beside it breaks the one-file evaluation.

Applications: `survey`, `admin`, `fhhs`, `pedigree`, `author` and `author-survey` (a
second Survey on the `author` database, Author's respondent preview; it runs without
`accessCode.autoRegister`, because Author issues each preview's access code itself, Author
UC-028, so a code typed there is refused). Supporting services:
`db` (PostgreSQL), `keycloak` (OIDC), `mailpit` (SMTP), `sftpServer` (not published on the
host), and `jaeger` (OpenTelemetry). The compose file pulls every application image,
`elicitsoftware/elicit_db` and `elicitsoftware/elicit_keycloak` (Keycloak with
`keycloak/elicit-realm.json` built in) at one tag, `${ELICIT_TAG:-<release>}`: **the default is the published release the file comes with,
never `latest`.** The local builds are tagged `latest`, so a developer keeps `ELICIT_TAG=latest`
in a `.env` beside the file (ignored by git) and `fullTest.sh` sets it itself; without it
`docker compose up -d` runs the published images, not yours. `./buildDockerImages.sh Keycloak`
builds `elicit_keycloak:latest`, which is how a realm change reaches the local stack, and
`./buildDockerImages.sh elicit_db` builds `elicit_db:latest` from the `elicit_db/` clone.
**Build both before the first start at `latest`:** Docker pulls an image it does not have, the
`elicit_db:latest` on Docker Hub predates 1.0.0, and `elicit_keycloak` has no `latest` there. Keycloak
keeps nothing: accounts added in its console last until the container is recreated.

**Brand and translations are not mounted by default.** Each of `survey`, `admin`, `author` and
`author-survey` carries the two mounts (`./elicit-brand/` at `/opt/brand`, `./elicit-i18n/` at
`/opt/i18n`) and their settings commented out, so the default stack shows the embedded brand in
English only. Uncomment them locally to work on a brand or a language; do not commit that. The
multi-site suites' compose files mount both themselves.

The multi-site suites' compose files put the same images on `ELICIT_TAG` but default to
`latest`: a suite tests the local builds, and its stacks do not read the umbrella's `.env`.
3.0.0-rc.2 is the first whose schema owner (`elicit_owner`) and owner group (`dbowner`) are not
superusers (umbrella C-020). The image's source is the `ElicitSoftware/PostgreSQL` repository,
cloned here as `elicit_db/` and tagged at every platform release, so its `v*` tag publishes
`elicit_db` under the platform's version. A database
initialized by version 1.0.0 keeps its superuser roles until the three statements in
`DeploymentScript.md` are run; `resetDatabase.sh V2` runs them on the V2 copy, and `fullTest.sh`
fails a run whose schema owner is a superuser.

| Port    | Service                                    |
| ------- | ------------------------------------------ |
| `8080`  | Survey                                     |
| `8081`  | Admin                                      |
| `8082`  | FHHS                                       |
| `8083`  | Pedigree                                   |
| `8084`  | Author                                     |
| `8085`  | Author preview (`author-survey`)           |
| `8180`  | Keycloak (admin/admin)                     |
| `8025`  | Mailpit web UI                             |
| `16686` | Jaeger UI                                  |
| `5452`  | PostgreSQL (host) → `5432` in container    |

Healthchecks target the **container-internal** port `8080`, not the published
host port. Admin and Author reach Keycloak at `http://keycloak:8080`; Keycloak names
`http://localhost:8180` (`KC_HOSTNAME`) in every sign-in redirect and as issuer, so no host
needs a `host.docker.internal` entry in its hosts file. Every service exports OTLP traces/metrics/logs to `jaeger:4317`.

Author works in a database of its own, `author`, in the same cluster; `db` creates it
on first initialization only, from the `create-author-database` config at the foot of the
compose file. That config is a copy of `db-init/V0.0.4__CREATE_AUTHOR_DATABASE.sql`, which the
multi-site suites mount; CI fails when the two differ. An existing database needs the script
run once by hand (see its header). Inside that database Author migrates one schema of its own,
`author` (its users, locally assigned roles and survey grants; Author C-005, C-029), at every
start as `elicit_owner`, which is why the `author` service carries `ELICIT_OWNER_DB_PASSWORD`;
the `survey` schema beside it is still `author-survey`'s. `ELICIT_AUTHORIZATION=DATABASE` gives
Author the role fallback Admin has (Author UC-056). `docker-compose.yml` passes
`${ELICIT_AUTHORIZATION:-OIDC}` to both `admin` and `author`, so one line in `.env` switches the two
together; the multi-site suites leave both at `OIDC`.

`ELICIT_AUTH_HEADER` (Admin UC-033, Author UC-058) replaces Keycloak with a gatekeeper of the site's
own (an identity-aware proxy, htaccess, LDAP, an OIDC proxy) that signs people in and passes the
username on in a header, believed only from `ELICIT_TRUSTED_PROXIES`; roles then come from each
application's database. The compose file carries a **development-only** gatekeeper for it, the
`auth-proxy` nginx service behind the `header-auth` profile (Admin on 9081, Author on 9084), which
reads basic-auth passwords from a `users.htpasswd` beside the file (`admin:{PLAIN}admin`; git
ignores it). It is the one bind mount in the file, and only that profile uses it, so a plain
`docker compose up -d` still needs nothing beside the file. For Author in
dev mode on 8084, start what it calls: `docker compose up -d db keycloak author-survey`.
Authoring needs none of the site applications.

`PREMM5` is commented out in the compose file and is not cloned by
`cloneAllProjects.sh`.

### Service Token

The modules authenticate their calls to each other with one shared bearer token (umbrella
C-019, UC-023): `ELICIT_SERVICE_TOKEN`, which is `elicit.service.token` in the Java modules;
Pedigree reads the environment variable directly. Survey requires it on `/api` except
`/api/pdf/download`, FHHS on everything outside `/q`, Pedigree on everything but `/healthz`;
a missing or wrong token answers 401. **Health stays open**, so `status.sh`, the compose
healthchecks and the suites' readiness waits are unchanged. The compose file gives every
application the development default `elicit-dev-service-token-not-for-a-real-site` (the
multi-site e2e stacks use a literal of their own per site, so a cross-wired call fails), and a
module running with it logs a WARN. A module with no token starts, is **not ready** (health
check `service-token`, reason "ELICIT_SERVICE_TOKEN is not set") and answers 503 on its protected
paths; a token under 32 characters stops the start. A real site installs without compose and
supplies its own value (`openssl rand -hex 32`).

The token is sent only to an address the module is configured with (`elicit.survey.url`,
`pedigree.url`, `author.preview.survey.url`), to a **site service** it maps, or to an origin in
`ELICIT_SERVICE_TRUSTED_ORIGINS` (`elicit.service.trusted-origins`); a full address from a
`.elicit` file never gets it for being in the file. A report or post-survey action address may
begin `{service:<name>}` instead of a scheme and host (umbrella FR-045, UC-020 BR-010, #273):
each module that calls it maps the name with `elicit.services.<name>.url`
(`ELICIT_SERVICES_<NAME>_URL`), the call goes to the mapped address plus the rest, and it carries
the token. An unmapped name is never called: Admin's apply warns and names the setting, a report
shows an error card, and an action's delivery fails and is retried. The Family History definition
names its reports and action as `{service:fhhs}/...`, so the compose file maps
`ELICIT_SERVICES_FHHS_URL=http://fhhs:8080` on `survey`, `admin` and `fhhs` and lists no trusted
origin; the `8082` mapping is only for a developer on the host. `resetDatabase.sh V2` rewrites the
V2 copy's `http://host.docker.internal:8082/...` addresses to `{service:fhhs}/...`, as
`DeploymentScript.md` tells an upgrading site to. No image may carry a token:
`check-properties.sh` fails on an unprefixed, `%prod` or `%docker` value.

### Prometheus Is Not Wired Into This Compose File

`Prometheus/` (config, recording rules, alerting rules) and `docs/metrics/*`
describe a metrics pillar that **does not run here**. There is no `prometheus`
service in `docker-compose.yml`, so nothing scrapes the `/q/metrics` endpoints
and nothing serves `localhost:9090`, despite what `Prometheus/README.md` and
the observability guide say.

Prometheus and Jaeger are also **independent of each other** — the PromQL
queries are not consumed by Jaeger. Jaeger here is `all-in-one:1.76.0` with only
`COLLECTOR_OTLP_ENABLED`, i.e. traces only. Its Service Performance Monitoring
feature *can* read RED metrics from Prometheus, but that needs
`METRICS_STORAGE_TYPE=prometheus` and `PROMETHEUS_SERVER_URL`, and neither is
set. The Monitor tab in the Jaeger UI is therefore inert.

The scrape config also still targets `premm5:8080` and assumes
`postgres-exporter` and `cadvisor`, none of which exist in this compose file.

### First Run: Nothing Is Seeded, the Import Provides It

`docker compose up -d` creates the schema in one pass: Survey creates it, Admin adds its
tables, and FHHS runs its own migrations (grants, indexes on the star schema, sequence
hygiene). **No survey and no department are seeded.** The two accounts `admin` and
`user` are, so the console can be signed into.

The first sign-in as `admin` is blocked by a modal dialog until a department exists
(Admin UC-028): follow its link to Departments and create one, which is assigned to the
creator. A `user` with no department can only log out. Existing databases keep their
seeded "Testing Department"; the dialog is only seen on a database created after this
change.

The Family History Survey arrives by import: Admin > Apply Survey Definition with
`FHHS/family-history-survey.elicit`. The apply asks Survey to build that survey's reporting
star schema (`POST /api/etl/build?survey=<key>`), so **no Survey restart is needed**. Every
survey gets a schema of its own (Survey UC-008): `surveyreport` holds only the shared
`dim_date` and `dim_status`, and the survey's star — `dim_step`, `dim_section`,
`dim_question`, `dim_item`, one `dim_<tag>` per reporting tag, `fact_sections`, the
`fact_respondents` view and the two `*_view`s — is created by the apply in a schema named
`report_<slug of the survey name>` (`report_family_history_survey` for FHHS) and recorded on
`survey.surveys.report_schema`. Confirm with:

```sh
docker compose exec db psql -U survey -d survey \
  -c "select name, report_schema from survey.surveys;" \
  -c "select count(*) from report_family_history_survey.dim_step;"
```

`report_schema` must be set and the count non-zero (14 for the Family History Survey). The
schema name is site-local (not in the `.elicit`) and can be changed afterwards with
`POST /api/etl/schema/<key>/rename?name=<new>` on Survey; nothing in Elicit hard-codes it.

FHHS is specific to that survey (FHHS UC-005). Until it is imported **and built** (its
`report_schema` set by the apply), FHHS starts, logs one WARN naming the survey key and what
to do — the import, or the build if the survey is there but has no schema yet — reports
**not-ready** on `/q/health/ready`, and answers report requests with 503 carrying the same
message. It resolves the schema name from `survey.surveys.report_schema` on every request and
goes healthy by itself on the next probe after the apply; nothing needs restarting. FHHS
starts after Admin is healthy (not the other way round): on a fresh database the two
modules' first migrations grant on the same tables and collide with "tuple concurrently
updated" when they run together, and Admin needs nothing from FHHS to come up, so the
import is always reachable. `deploy.sh` (`up -d`, then restart Survey) is only
needed on a stack whose survey was seeded before this change.

**Every survey has a path** (`survey.surveys.url_path`, Survey V027; umbrella #246): its login
is `/<path>` and an invitation link is `/<path>/<access code>` (`family-history-survey` for
the Family History Survey). The path is authored in Author, travels as the thirteenth field of
the `.elicit` file's `surveys:` record and is written by Admin's import and update; a file
without it gets the slug of the survey name. Nothing lists the surveys: `/` and any unknown
first segment (the old `/login` included) show a login that names no survey, which signs in to
the only survey or, with several, looks the access code up across all of them and accepts it
only when one respondent has it. The reserved first segments are in three places that must
agree: Survey's `V027` and `V028` (a migration that has run cannot be edited, so a segment
reserved later gets a new one), Admin's `SurveyDefinitionFileFields` and Author's `UrlPaths`
(`checkReservedPaths.sh` fails the build when they differ). The e2e
suites build the address with `LoginPage.addressOf(surveyName, accessCode)`.

The fact tables stay empty until respondents exist; they fill through the
`fact_respondent_insert` and `fact_update` triggers on `survey.respondents`.

`resetDatabase.sh V3` stops the stack and deletes the database volume (`elicit_pgdata`) for a
greenfield run. `resetDatabase.sh V2` replaces its content with a copy of `PGDATA_v2`, the
pre-Kimball V2 database, for a brownfield (upgrade) run. `PGDATA_v2` is tracked in
git, which drops the empty directories PostgreSQL needs (`pg_notify`, `pg_tblspc`
and eleven more), so the V2 mode recreates them in the copy and hands it to the image's
`postgres` user; never copy it by hand.
`PGDATA_v2` also predates Author's `author` database, so the V2 mode runs
`db-init/V0.0.4__CREATE_AUTHOR_DATABASE.sql` while the database is up for the collation
repair; without it `author-survey` never becomes healthy and Author does not start.

`PGDATA_v2` holds test data only: every respondent, user and department in it is
synthetic, and it contains no real patient information (confirmed by the owner on
2026-11-16). Keep it that way; never refresh it from a database that has held real data.

The multi-site suites still bind-mount their data directories, so the Docker Desktop for Mac
VirtioFS glitch (docker/for-mac#7415, `data directory ... has wrong ownership` on a first
start) can still show there; their `up.sh` wipes and retries once. The umbrella stack's named
volume does not have it.

## Scripts

- `cloneAllProjects.sh` — clone the five module repos and `elicit_db/`.
- `checkLanguages.sh` — the Survey, Admin and Author images carry English only,
  `elicit-i18n/` gives all three the same languages, and Author's
  `author.content.languages` is exactly that set. Run by `buildDockerImages.sh` before it
  builds anything.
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
- `checkReservedPaths.sh` — the first segments no survey path may take (umbrella #261) are one
  list: Survey's `V027` and `V028` together, on both migration tracks, Admin's `SurveyDefinitionFileFields` and
  Author's `UrlPaths` name the same set, and every page Survey routes at a fixed segment
  (`/section`, `/report` and so on) is in it. The segments Survey serves without a Vaadin route
  (`/api`, `/brand`, `/q`, `/VAADIN`, the static folders) are not read from the source. Run by
  `buildDockerImages.sh` after `checkLicense.sh`.
- `buildDockerImages.sh [Target ...]` — build the module images in parallel
  (all five by default, or just the named ones), one log per target under
  `build-logs/`, with a summary and a non-zero exit if any build failed. The
  default targets `elicit_db` and `Keycloak` are not modules: `elicit_db/buildDockerImage.sh`
  builds `elicitsoftware/elicit_db:latest` from the role and schema scripts, which the stack
  runs with `ELICIT_TAG=latest`, and `keycloak/buildDockerImage.sh` builds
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
- `deploy.sh` — bring up an initialized stack.
- `resetDatabase.sh V2|V3` — fill the database volume from the V2 copy (brownfield)
  or delete it (greenfield); stops the stack first.
- `status.sh` — container status plus a probe of each service's health endpoint:
  `/q/health/ready` for Survey, Admin, FHHS, Author and its preview (printing why one is
  not ready), `/healthz` for Pedigree, the front page for Keycloak and Mailpit.
- `fullTest.sh` — the full platform test, stopping at the first failing stage: build the
  images, a greenfield run (`resetDatabase.sh V3`, then `e2e-tests`), a brownfield run
  (`resetDatabase.sh V2`, Survey restarted, then `e2e-tests`), and both multi-site suites.
  One log per stage under `test-logs/` (ignored by git), including the surveys, report
  schemas and `dim_step` count after each run. `SKIP_BUILD=1` reuses the images already
  built. It runs the local builds (`ELICIT_TAG=latest` unless the caller names another tag). The greenfield start waits for every service but FHHS, which is not ready until
  the suite imports the survey. About 35 minutes.
- `generateGithubTemplates.py` — regenerate the pull request template, the issue forms and
  `SECURITY.md` of all six repositories from one table; commit the result in each.

## End-to-End Suites

`e2e-tests/`, `e2e_multisite/` and `e2e_multisite_multilingual/` are standalone Maven
projects (no parent pom) holding the platform's Playwright tests. They drive Author, Admin
and Survey together, and the two multi-site suites compile the page objects out of
`e2e-tests/src/test/java` by relative path, so the three stay siblings.

- They run through `mvn`, not the Quarkus Dev MCP tools: `mvn -DskipTests=false test` against
  a stack that is already running (`skipTests` defaults to true). The two multi-site suites wrap
  that in a `run.sh`; `e2e-tests/` is run with the command itself.
- They need the images first (`./buildDockerImages.sh`, Author included).
- `e2e-tests/` runs against this directory's `docker-compose.yml`. The multi-site suites
  bring up stacks of their own (`up.sh`/`down.sh`) on the same host ports, so only one of
  the three stacks runs at a time.

## Branding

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

## Translations (i18n)

**The images carry English only.** The English bundle is authored at
`src/main/resources/vaadin-i18n/translations.properties`, Vaadin's standard location. Every other
language is a `translations_<tag>.properties` file the deployment mounts at
`<i18n.file.system.path>/<i18n.app.name>/` (`/opt/i18n/survey/` and `/opt/i18n/admin/` in the compose files). A
mounted file overlays English key by key, so it may be partial, and a missing key falls back to
English. Nothing mounted means English only and no language selector.

`elicit-i18n/` in this repo is the **curated set** ElicitSoftware maintains beside each release:
`survey/`, `admin/` and `author/`, each with Latin American Spanish (`es_419`) and Arabic (`ar`),
plus `i18n-config.json`. `docker-compose.yml` carries the read-only mount into Survey, Admin,
Author and the preview Survey commented out, so the default stack is English only; the
multi-site suites mount it. The module tests read it from
`../elicit-i18n` (`%dev` and `%test` profiles), and their CI fetches it from the umbrella branch
with the **same name** as the module branch. A change to translations or to English keys therefore
needs a branch of the same name here.

What a site controls:

- **What it mounts:** the curated set, a subset of it, or files of its own.
- **`i18n.offered.locales`:** offers fewer languages than are mounted. A language left out is
  unreachable: hidden from the switcher, refused by `?lang=`, and not served for survey content
  either. English is always offered, and a listed tag with no mounted file is not offered.
- **`i18n.bundled.locales` is retired.**

`checkLanguages.sh` runs before `buildDockerImages.sh` builds anything. It fails when:

- a translated bundle has crept back into an image;
- a module still sets `i18n.bundled.locales`;
- `elicit-i18n/survey`, `elicit-i18n/admin` and `elicit-i18n/author` hold different languages. A
  language one app has and another lacks cannot be served.

The authoring tool reads `elicit-i18n/author/` from the same mount (Author#79) and is the third party
to that invariant: it also declares which languages a survey's *content* may be published in
(`author.content.languages`). The check holds Author to the same rules as Survey and Admin, and a
content language set that differs from the mount fails the build too.

Direction (RTL/LTR) follows the language. It and the font scale are layered, each layer winning
over the one before:

1. `META-INF/i18n/i18n-config.json` on each app's classpath (`ar` is `rtl` at `fontScale` 1.15);
2. `i18n-config.json` at the mount root;
3. `i18n.direction.<tag>` or `i18n.font-scale.<tag>` for one tag.

 The scale multiplies the root font
size through `--elicit-font-scale` and one `html { font-size: … }` rule in each app's `styles.css`,
so it grows the whole page for that language. Brand names are translated in the brand's own
`localized` block, never in the app bundles. Survey content in the database is translated by a
separate mechanism (`survey.translations`, Survey V019): authored in Author, carried in the
`.elicit` file, and served only where the survey publishes the language *and* the site offers it.
See `docs/I18N_IMPLEMENTATION_GUIDE.md`.

## Umbrella Docs

The umbrella now carries its own AIUP artifacts — the first ones it has had —
scoped to the platform as one deployable whole: `docs/vision.md`,
`docs/requirements.md` (FR-001..044, NFR-001..015, C-001..020),
`docs/use_cases.puml` and `docs/use_cases/UC-001..023`. Module requirement and
use-case IDs are unrelated to these.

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
  **not** packaged into any image — an operator reads it before any Elicit
  service exists. `docs/manual/check-properties.sh` gates the configuration
  reference against Survey's, Admin's and FHHS's `@ConfigProperty` declarations and
  `application.properties`; `buildDockerImages.sh` runs it before typesetting, so
  a drifted reference fails the build rather than reaching a release. Author's
  installation manual is separate (in Author, not built here), but its build runs
  this same script with `--manual … --modules Author`, and Admin's manual and
  Author's two read `elicit-brand.sty` from here: keep all three building.
- `DeploymentScript.md` — non-Docker deployment, plus the procedure for
  upgrading an existing deployment to Kimball Type 2 SCD (V3.0.0). Upgrade
  procedures stay here and are deliberately **not** in the installation manual,
  which is stamped with one version and outlives it.
- `docs/BRAND_SYSTEM_IMPLEMENTATION_GUIDE.md`
- `docs/I18N_IMPLEMENTATION_GUIDE.md`
- `docs/metrics/OBSERVABILITY_IMPLEMENTATION_GUIDE.md`,
  `docs/metrics/PROMETHEUS_QUERIES.md`

## Git Workflow

- `main` is the integration branch of every repository (umbrella #188). `V3` was until the
  3.0.0 release; it is now frozen, kept only so old links and clones work, and is deleted after
  3.0.0 ships. `main` and the frozen `V3` change only through a pull request whose CI check
  passed. A ruleset on each repository enforces it on the server (umbrella C-016), and
  `.claude/hooks/branch-guard.py`, wired as a `PreToolUse` hook in each repo's
  `.claude/settings.json`, refuses `git commit`, `git cherry-pick`, `git revert` and any
  `git push` that would land on `main`, `master`, `V2` or `V3`. It resolves `git -C <dir>`
  and `cd <dir> &&` chains, so module repos are guarded from the umbrella too.
- Every change starts from an issue in the repo that owns the code; a cross-cutting change
  gets a tracking issue here with one PR per module repo that references it. Branch from `main`
  as `<type>/<issue>-<slug>`, with `<type>` one of `feature`, `fix`, `docs`, `chore`.
- Issues come from the forms under `.github/ISSUE_TEMPLATE/` (blank issues are off) and ask for
  the affected FR/UC/BR IDs up front; pull requests follow `.github/pull_request_template.md`,
  whose AIUP block and per-repo checklist are ticked or struck through with a reason, never
  left blank. All six repos' templates are generated by `generateGithubTemplates.py`; edit
  its table and rerun it rather than editing a template by hand.
- The hook's override, `ELICIT_ALLOW_PROTECTED=1`, is for a human at the keyboard. Never
  set it yourself; if the guard stops you, make a branch.
- CI per repository: Survey, Admin and Author run the Maven suite (`ci.yml`), FHHS runs it
  from `maven.yml`, Pedigree builds its image and smoke-tests `/healthz` and `/svg`, and the
  umbrella runs `checkLanguages.sh`, `checkBrand.sh`, `checkLicense.sh`, `checkReservedPaths.sh`, `check-properties.sh`, `docker compose config`, a check
  that the README's download links name the release the compose file defaults to, and the
  manual build against fresh clones of Survey, Admin, FHHS and Author at the branch or tag the
  run targets (or, on a manual FHHS run, the dispatched branch). The umbrella's `release.yml`
  publishes `elicitsoftware/elicit_keycloak` (the `keycloak/` Dockerfile, the realm built in, which
  `docker-compose.yml` runs) on a `v*` tag, or by hand for an existing tag, and attaches to the
  GitHub release the files an evaluation needs (UC-007 BR-007): `docker-compose.yml` (refused
  unless its `ELICIT_TAG` default is the release), FHHS's `family-history-survey.elicit` at the
  tag, the census template and the installation manual built at the tag. A release that does not
  exist yet is created from `docs/release-notes/<version>.md`. The README links to those assets
  (`releases/download/v<version>/` while the default is a pre-release, `releases/latest/download/`
  once it is final), so bumping the compose default means bumping those links in the same PR.
- CI runs on every pull request into `main` (or the frozen `V3`), every push to one and every
  release tag (`v*`).

## Git Commits

- Never append a `Co-Authored-By: Claude` (or similar AI co-author) trailer to
  commit messages, and no "Generated with Claude Code" footer on PR bodies.
