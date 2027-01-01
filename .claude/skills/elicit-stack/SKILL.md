---
name: elicit-stack
description: Run, initialize, reset or diagnose the local ElicitSurvey compose stack - first start, the department dialog, service readiness, deploy.sh, status.sh, resetDatabase.sh V2/V3 (greenfield and brownfield), Author in dev mode, DATABASE authorization and the header-auth gatekeeper. Use when starting or resetting the stack or when a service is not healthy.
---

# Running the local stack

Ports are in `CLAUDE.md`. Local builds need `RELEASE_TAG=latest` in `.env`; build `elicit_db` and
`Keycloak` (`./buildDockerImages.sh elicit_db Keycloak`) before the first start at `latest`.

## First run: nothing is seeded

`docker compose up -d` creates the schema in one pass: Survey creates it, Admin adds its
tables, and FHHS runs its own migrations (grants, indexes on the star schema, sequence
hygiene). **No survey and no department are seeded.** The two accounts `admin` and
`user` are, so the console can be signed into.

The first sign-in as `admin` is blocked by a modal dialog until a department exists
(Admin UC-028): follow its link to Departments and create one, which is assigned to the
creator. A `user` with no department can only log out. Existing databases keep their
seeded "Testing Department"; the dialog is only seen on a database created after this
change.

The Family History Survey arrives by import (Admin > Apply Survey Definition with
`FHHS/family-history-survey.esurvey`); until then FHHS is **not ready**. The import, the report
schema it builds and the verification query are in the `elicit-survey-model` skill.

## Scripts

- `deploy.sh` — bring up an initialized stack.
- `resetDatabase.sh V2|V3` — fill the database volume from the V2 copy (brownfield)
  or delete it (greenfield); stops the stack first.
- `status.sh` — container status plus a probe of each service's health endpoint:
  `/q/health/ready` for Survey, Admin, FHHS, Author and its preview (printing why one is
  not ready), `/healthz` for Pedigree, the front page for Keycloak and Mailpit.

## Resetting the database

`resetDatabase.sh V3` stops the stack and deletes the database volume (`esurvey_pgdata`) for a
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

## Author's database and authorization

Author works in a database of its own, `author`, in the same cluster; `db` creates it
on first initialization only, from the `create-author-database` config at the foot of the
compose file. That config is a copy of `db-init/V0.0.4__CREATE_AUTHOR_DATABASE.sql`, which the
multi-site suites mount; CI fails when the two differ. An existing database needs the script
run once by hand (see its header). Inside that database Author migrates one schema of its own,
`author` (its users, locally assigned roles and survey grants; Author C-005, C-029), at every
start as `survey_db_owner`, which is why the `author` service carries `SURVEY_OWNER_DB_PASSWORD`;
the `survey` schema beside it is still `author-survey`'s. `SURVEY_AUTHORIZATION=DATABASE` gives
Author the role fallback Admin has (Author UC-056). `docker-compose.yml` passes
`${SURVEY_AUTHORIZATION:-OIDC}` to both `admin` and `author`, so one line in `.env` switches the two
together; the multi-site suites leave both at `OIDC`.

## Signing in without Keycloak (header auth)

`SURVEY_AUTH_HEADER` (Admin UC-033, Author UC-058) replaces Keycloak with a gatekeeper of the site's
own (an identity-aware proxy, htaccess, LDAP, an OIDC proxy) that signs people in and passes the
username on in a header, believed only from `SURVEY_TRUSTED_PROXIES`; roles then come from each
application's database. The compose file carries a **development-only** gatekeeper for it, the
`auth-proxy` nginx service behind the `header-auth` profile (Admin on 9081, Author on 9084), which
reads basic-auth passwords from a `users.htpasswd` beside the file (`admin:{PLAIN}admin`; git
ignores it). It is the one bind mount in the file, and only that profile uses it, so a plain
`docker compose up -d` still needs nothing beside the file. For Author in
dev mode on 8084, start what it calls: `docker compose up -d db keycloak author-survey`.
Authoring needs none of the site applications.

## Multi-site suites

The multi-site suites still bind-mount their data directories, so the Docker Desktop for Mac
VirtioFS glitch (docker/for-mac#7415, `data directory ... has wrong ownership` on a first
start) can still show there; their `up.sh` wipes and retries once. The umbrella stack's named
volume does not have it.

