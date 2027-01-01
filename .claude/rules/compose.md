---
paths:
  - "docker-compose.yml"
  - "e2e_multisite*/**/docker-compose*.yml"
  - "db-init/**"
  - ".env"
---

# The compose stack

The compose stack and everything bundled with it (Keycloak and its realm included) are for
development, evaluation and the e2e suites, never a production installation (umbrella C-018):
its defaults favor ease of use and are not hardened.

`docker-compose.yml` is **one file for both evaluation and development** (umbrella #201; there
is no `docker-compose.standalone.yml` any more). It needs nothing beside it: an evaluator
downloads it into an empty folder and runs `docker compose up -d`. So it mounts no host
directory, keeps its data in named volumes (`pgdata`, `mailpit-data`, `sftp-data`), carries the
`author` database script inline as a config, and sets `name: esurvey`, so containers are
`esurvey-<service>-1` and the database volume is `esurvey_pgdata` whatever the folder is called.
Keep it that way: a bind mount or a file it needs beside it breaks the one-file evaluation.

Applications: `survey`, `admin`, `fhhs`, `pedigree`, `author` and `author-survey` (a
second Survey on the `author` database, Author's respondent preview; it runs without
`accessCode.autoRegister`, because Author issues each preview's access code itself, Author
UC-028, so a code typed there is refused). Supporting services:
`db` (PostgreSQL), `keycloak` (OIDC), `mailpit` (SMTP), `sftpServer` (not published on the
host), and `jaeger` (OpenTelemetry). The compose file pulls every application image,
`elicitsoftware/elicit_db` and `elicitsoftware/elicit_keycloak` (Keycloak with
`keycloak/esurvey-realm.json` built in) at one tag, `${RELEASE_TAG:-<release>}`: **the default is the published release the file comes with,
never `latest`.** The local builds are tagged `latest`, so a developer keeps `RELEASE_TAG=latest`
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

The multi-site suites' compose files put the same images on `RELEASE_TAG` but default to
`latest`: a suite tests the local builds, and its stacks do not read the umbrella's `.env`.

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
start as `survey_db_owner`, which is why the `author` service carries `SURVEY_OWNER_DB_PASSWORD`;
the `survey` schema beside it is still `author-survey`'s. `SURVEY_AUTHORIZATION=DATABASE` gives
Author the role fallback Admin has (Author UC-056). `docker-compose.yml` passes
`${SURVEY_AUTHORIZATION:-OIDC}` to both `admin` and `author`, so one line in `.env` switches the two
together; the multi-site suites leave both at `OIDC`.

The `auth-proxy` service (profile `header-auth`) is the one bind mount in the file
(`users.htpasswd`), and only that profile uses it; see the `elicit-stack` skill for running it.

Every application gets the development service token
`survey-dev-service-token-not-for-a-real-site`, and `survey`, `admin` and `fhhs` map
`SURVEY_SERVICES_FHHS_URL=http://fhhs:8080`; see the `elicit-service-token` skill.

Bumping the `RELEASE_TAG` default means bumping the README's download links in the same pull
request (CI checks they name the same release).

`PREMM5` is commented out in the compose file and is not cloned by
`cloneAllProjects.sh`.

