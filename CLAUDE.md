# ElicitSurvey — Umbrella Repo Context

This repository (`ElicitSoftware/ElicitSurvey`; never write the old name `ElicitSoftware/Elicit`)
is the **meta project** for the ElicitSurvey platform. It holds no application source of its own: it is
the place the individual module repos are cloned into, plus the compose file, brand assets,
translations, e2e suites and scripts that wire them together into a runnable local system.

ElicitSurvey is a modular survey platform built by Michigan Medicine — authoring, delivery,
administration, and custom reporting. See `README.md` for each module.

## Repo Topology — The Modules Are Not Submodules

There is **no `.gitmodules`**. Each module is an independent clone of its own GitHub repo,
dropped into this directory (`cloneAllProjects.sh`) and excluded via `.gitignore`. `git status`
here will never show module changes.

| Directory     | Repo                         | What it is                                      |
| ------------- | ---------------------------- | ----------------------------------------------- |
| `Survey/`     | `ElicitSoftware/Survey`      | Subject-facing survey app (Quarkus + Vaadin)     |
| `Author/`     | `ElicitSoftware/Author`      | Authoring tool; exports `.esurvey` definitions    |
| `Admin/`      | `ElicitSoftware/Admin`       | Administrator app (Quarkus + Vaadin)             |
| `FHHS/`       | `ElicitSoftware/FHHS`        | Family Health History Survey; headless REST      |
| `Pedigree/`   | `ElicitSoftware/Pedigree`    | R/Pedixplorer pedigree-drawing service (plumber) |
| `elicit_db/`  | `ElicitSoftware/PostgreSQL`  | Source of the `elicitsoftware/elicit_db` image   |
| `Prometheus/` | *tracked here*               | Prometheus config; not a repo, not in compose    |
| `postgresql/` | *not tracked, not a repo*    | Leftover of the old bind-mounted `PGDATA`; unused |

Everything Author shares with the platform lives here once: the stack, the Keycloak realm (with
the `survey-author` client), the `author` database script (`db-init/`), the curated translations
(`elicit-i18n/author/`) and the three end-to-end suites (`e2e-tests/`, `e2e_multisite/`,
`e2e_multisite_multilingual/`). `PREMM5` is not cloned and is commented out of the compose file.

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

- **One file for evaluation and development**, needing nothing beside it: no bind mount, data in
  named volumes, `name: esurvey`. Keep it that way. It is for development, evaluation and the e2e
  suites, never a production installation (umbrella C-018).
- Every image runs at `${RELEASE_TAG:-<release>}`: **the default is the published release, never
  `latest`.** Local builds are tagged `latest`, so a developer keeps `RELEASE_TAG=latest` in `.env`;
  without it `docker compose up -d` runs the published images, not yours.
- Nothing is seeded but the accounts `admin` and `user`; the Family History Survey arrives by
  import through Admin, and FHHS is not ready until then.
- Healthchecks target the **container-internal** port `8080`, not the published host port.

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

## Always

- `PGDATA_v2` holds synthetic test data only. Never refresh it from a database that has held real
  data, and never copy it by hand (`resetDatabase.sh V2` repairs what git drops).
- Never paste or edit a copyright header; each module's build writes it (`checkLicense.sh`).
- A change to translations or to English keys needs a branch of the same name here: module CI
  fetches `elicit-i18n/` from the umbrella branch named like the module branch.
- Upgrade procedures live in `DeploymentScript.md`, not in the installation manual.

## Git Workflow

- `main` is the integration branch of every repository and changes only through a pull request
  whose CI check passed (`V3` is frozen). A server ruleset and the `branch-guard.py` hook refuse
  commits and pushes to `main`, `master`, `V2` or `V3`, in module repos too. Never set the hook's
  override `SURVEY_ALLOW_PROTECTED` yourself; if the guard stops you, make a branch.
- Every change starts from an issue in the repo that owns the code; a cross-cutting change
  gets a tracking issue here with one PR per module repo that references it. Branch from `main`
  as `<type>/<issue>-<slug>`, with `<type>` one of `feature`, `fix`, `docs`, `chore`.
- Pull requests follow `.github/pull_request_template.md`; its AIUP block and checklist are ticked
  or struck through with a reason, never left blank.
- Never append a `Co-Authored-By: Claude` (or similar AI co-author) trailer to commit messages,
  and no "Generated with Claude Code" footer on PR bodies.

## Where the Rest Lives

Umbrella AIUP artifacts: `docs/vision.md`, `docs/requirements.md`, `docs/use_cases.puml`,
`docs/use_cases/` (IDs unrelated to the modules' own).

Loaded when the matching files are touched (`.claude/rules/`):

| Rule | Covers |
| --- | --- |
| `compose.md` | `docker-compose.yml`, the suites' compose files, `db-init/` |
| `database.md` | `PGDATA_v2/`, `resetDatabase.sh`, `elicit_db/`, `DeploymentScript.md` |
| `brand.md` | `elicit-brand/`, the modules' embedded brand copies, `elicit-brand.sty` |
| `i18n.md` | `elicit-i18n/`, the English bundles, `i18n-config.json` |
| `e2e.md` | the three Playwright suites |
| `manual.md` | `docs/manual/`, `buildManuals.sh` |
| `reserved-paths.md` | the three lists of reserved survey-path segments |
| `github.md` | `.github/`, the generated templates, CI and `release.yml`, README links |
| `observability.md` | `Prometheus/`, `docs/metrics/` (Prometheus does not run here) |

Skills (`.claude/skills/`): `elicit-stack` (start, first run, reset, status, header auth),
`elicit-build-and-test` (image and manual builds, check scripts, `fullTest.sh`),
`elicit-service-token` (module-to-module calls, `{service:<name>}` addresses),
`elicit-survey-model` (import, report schemas, survey paths).

Agents (`.claude/agents/`): `platform-test-runner` (runs `fullTest.sh`, reports the first failing
stage), `consistency-checker` (runs the check scripts and names the broken invariant).
