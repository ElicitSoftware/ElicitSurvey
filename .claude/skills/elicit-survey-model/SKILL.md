---
name: elicit-survey-model
description: Reference for how a survey lands and is addressed at a site - importing a .esurvey definition through Admin, the per-survey reporting star schema (report_<slug>, survey.surveys.report_schema, the ETL build and rename endpoints), FHHS readiness, survey URL paths (url_path, reserved segments) and when fact tables fill. Use when importing a survey, checking a report schema, or working on survey paths and login addresses.
---

# Surveys at a site: import, report schema, path

## Import and the report schema

The Family History Survey arrives by import: Admin > Apply Survey Definition with
`FHHS/family-history-survey.esurvey`. The apply asks Survey to build that survey's reporting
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
schema name is site-local (not in the `.esurvey`) and can be changed afterwards with
`POST /api/etl/schema/<key>/rename?name=<new>` on Survey; nothing in ElicitSurvey hard-codes it.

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

## Paths

**Every survey has a path** (`survey.surveys.url_path`, Survey V027; umbrella #246): its login
is `/<path>` and an invitation link is `/<path>/<access code>` (`family-history-survey` for
the Family History Survey). The path is authored in Author, travels as the thirteenth field of
the `.esurvey` file's `surveys:` record and is written by Admin's import and update; a file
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

