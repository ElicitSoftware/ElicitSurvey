---
name: elicit-service-token
description: Reference for the shared bearer token the ElicitSurvey modules use to call each other (SURVEY_SERVICE_TOKEN, elicit.service.token), which paths require it, readiness without it, trusted origins, and {service:<name>} report and post-survey-action addresses (SURVEY_SERVICES_<NAME>_URL). Use when a module-to-module call answers 401 or 503, or when changing how modules address each other.
---

# Service token and site services

The modules authenticate their calls to each other with one shared bearer token (umbrella
C-019, UC-023): `SURVEY_SERVICE_TOKEN`, which is `elicit.service.token` in the Java modules;
Pedigree reads the environment variable directly. Survey requires it on `/api` except
`/api/pdf/download`, FHHS on everything outside `/q`, Pedigree on everything but `/healthz`;
a missing or wrong token answers 401. **Health stays open**, so `status.sh`, the compose
healthchecks and the suites' readiness waits are unchanged. The compose file gives every
application the development default `elicit-dev-service-token-not-for-a-real-site` (the
multi-site e2e stacks use a literal of their own per site, so a cross-wired call fails), and a
module running with it logs a WARN. A module with no token starts, is **not ready** (health
check `service-token`, reason "SURVEY_SERVICE_TOKEN is not set") and answers 503 on its protected
paths; a token under 32 characters stops the start. A real site installs without compose and
supplies its own value (`openssl rand -hex 32`).

The token is sent only to an address the module is configured with (`elicit.survey.url`,
`pedigree.url`, `author.preview.survey.url`), to a **site service** it maps, or to an origin in
`SURVEY_SERVICE_TRUSTED_ORIGINS` (`elicit.service.trusted-origins`); a full address from a
`.elicit` file never gets it for being in the file. A report or post-survey action address may
begin `{service:<name>}` instead of a scheme and host (umbrella FR-045, UC-020 BR-010, #273):
each module that calls it maps the name with `survey.services.<name>.url`
(`SURVEY_SERVICES_<NAME>_URL`), the call goes to the mapped address plus the rest, and it carries
the token. An unmapped name is never called: Admin's apply warns and names the setting, a report
shows an error card, and an action's delivery fails and is retried. The Family History definition
names its reports and action as `{service:fhhs}/...`, so the compose file maps
`SURVEY_SERVICES_FHHS_URL=http://fhhs:8080` on `survey`, `admin` and `fhhs` and lists no trusted
origin; the `8082` mapping is only for a developer on the host. `resetDatabase.sh V2` rewrites the
V2 copy's `http://host.docker.internal:8082/...` addresses to `{service:fhhs}/...`, as
`DeploymentScript.md` tells an upgrading site to. No image may carry a token:
`check-properties.sh` fails on an unprefixed, `%prod` or `%docker` value.

