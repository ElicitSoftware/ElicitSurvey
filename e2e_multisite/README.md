# Multi-site end-to-end test

Tests the theory of one survey running at several ElicitSurvey sites that pick up survey revisions at
different times, with every site's respondents pulled back into the master site for the study
reports. Two complete stacks run side by side on this machine:

| | Site 1 (master) | Site 2 |
|---|---|---|
| Survey | http://localhost:8080 | http://localhost:8030 |
| Admin | http://localhost:8081 | http://localhost:8031 |
| Pedigree | http://localhost:8083 | http://localhost:8033 |
| Author | http://localhost:8084 (preview 8085) | — (site 2 only imports) |
| Keycloak | http://localhost:8180 (admin/admin) | uses site 1's |
| Mailpit | http://localhost:8025 | uses site 1's |
| Jaeger | http://localhost:16686 | http://localhost:16636 |
| PostgreSQL | localhost:5452 | localhost:5402 |

Site 2's host ports are site 1's minus 50. Neither site publishes SMTP or the Jaeger collector
ports: the apps reach those services by compose service name. Neither site runs FHHS: it serves
only the Family History Survey and this journey runs the Household Survey, so it would never
become ready (FHHS UC-005). The SFTP server went with it, since nothing else used it. Site 2 shares site 1's
Keycloak (the realm lists `http://localhost:8031/*` as an Admin redirect) and Mailpit (site 2's
Admin also joins site 1's compose network, so `mailpit` resolves there; its own database and
Jaeger are addressed by the aliases `site2-db` / `site2-jaeger` because on two networks the plain
names would be ambiguous). Both Admins sign in as `admin/admin`; each site keeps its own
`survey.users` row and department assignments.

## The story the test runs

`HouseholdSurveyMultisiteE2ETest` is one ordered story, one JUnit method per phase; a failed
phase marks the rest skipped so the report shows where the theory broke. Every persona visit
(author, each site's administrator, every respondent login) runs in a fresh browser context.

0. Each site starts with no department (Admin UC-028). The first admin visit to each site
   follows the blocking dialog's remedy and creates the site's department, which Admin assigns
   to its creator.
1. Site 1's author creates the **Household Survey** in Author and exports `household-v1.esurvey`.
   Step 1 "The house" asks how many people live in the house and repeats "Name of person {Q#}"
   once per person (REPEAT rule); each name SHOWs Step 2 "Household member" once, carrying the
   name as token `NAME` into the section title "About {NAME|this person}" and the questions
   (age, sex, relationship, children). This is the FHHS sibling pattern: the runtime cannot repeat
   a whole step, it repeats the name question and shows the step once per name.
2. Site 1 creates department "Site 1 Clinic" (code `SITE1`) and applies v1 ("New Survey Installed").
3. Site 2 creates department "Site 2 Clinic" (code `SITE2`), which is assigned to `admin` on creation, and applies v1.
4. Site 1 registers R1a, R1b, R1c. R1a finishes (two household members); R1b completes Step 1,
   sees "About Alice", leaves; R1c never logs in.
5. Site 2 does the same with R2a, R2b, R2c under Site 2 Clinic.
6. Site 1's author edits the sex question to gender (options Woman/Man), exports v2; site 1
   applies it ("Survey Updated").
7. Site 2, still on v1, registers R2d who finishes the survey and still reads "sex".
8. On site 1, R1b resumes and finishes, still on v1 (snapshot anchored to first access);
   R1c starts and reads "gender".
9. Site 2 applies v2.
10. On site 2, R2b resumes on v1 and finishes; R2c starts on v2.
11. Site 2 exports R2a–R2d one by one (Search › Export, `ELICIT_EXPORT_V2`).
12. Site 1 creates a local department with site 2's code and imports the four files.
13. Site 1's search shows all seven respondents; the imported four are Finished, in Site 2
    Clinic, and re-exporting one from site 1 reproduces site 2's answer and dependent lines.

Access codes are read from the Admin search grid, as in `../e2e-tests`.

## Prerequisites

- Docker Desktop; the Survey/Admin/Pedigree/Author and `elicit_db` images built from the
  umbrella root (`../buildDockerImages.sh`). The stacks run every ElicitSurvey image at
  `RELEASE_TAG`, which defaults to `latest`, the local builds.
  FHHS and Pedigree are not needed by this journey (FHHS is not in these stacks at all).
  Admin needs the portable respondent export/import (`ELICIT_EXPORT_V2`) and Author the rule
  dialog that stores a token on any action and same-section question rules question-only.
- Playwright's Chromium, installed once:
  `mvn exec:java -e -Dexec.mainClass=com.microsoft.playwright.CLI -Dexec.args="install chromium"`
  (from `../e2e-tests` or here after a first `mvn test-compile`).
- Any other ElicitSurvey stack stopped -- the umbrella's (`docker compose down` in `..`): site 1 uses
  the same ports.

## Running

```bash
./run.sh             # reset both databases, start both sites, run the journey
```

or step by step:

```bash
./reset.sh all       # wipe data/ (PGDATA, Mailpit, SFTP, Keycloak copy) of both sites
./up.sh              # site 1, then site 2; a first start initializes both databases (1–2 min each)
./status.sh          # HTTP probe of every URL above
mvn -DskipTests=false test               # the journey (add -De2e.headless=false to watch)
./down.sh            # stop both
```

The journey installs the one **Household Survey**: one survey key across both revisions and
both sites, so the star schema keeps the same dimensions through the update. That is why the
databases are cleared between runs; phase 1 refuses to start if the survey already exists in
Author. Exported `.esurvey` files land in `target/exports/<timestamp>/`; a failing phase writes
`target/failure-<time>.png`.

Base URLs can be overridden with `-Dsite1.survey.baseUrl=…`, `-Dsite1.admin.baseUrl`,
`-Dsite1.author.baseUrl`, `-Dsite2.survey.baseUrl`, `-Dsite2.admin.baseUrl`; credentials with
`-Dadmin.username/-Dadmin.password/-Dauthor.username/-Dauthor.password`.

## Layout

- `site1/docker-compose.yml`, `site2/docker-compose.yml` — self-contained copies of Author's
  compose file (see the comments at the top of each). Data lives under `data/<site>/` (ignored).
- `pom.xml` — borrows the page objects of `../e2e-tests` by source (build-helper) and runs only
  `**/multisite/*E2ETest.java`.
- `src/test/java/com/elicitsoftware/e2e/multisite/` — `Site`, `MultisiteTestBase`,
  `HouseholdSurvey` (the survey and deterministic answers) and the journey.

## Known limits

- Author runs on site 1 only; site 2 imports definitions and exports respondents.
- Every survey reports in a schema of its own (`report_<slug>`, Survey UC-008); the imported
  respondents are complete in `survey.*` and the site's build loads the ones that finished.
- The Survey runtime hides, at login, every question of the first step's sections that a rule
  names as its downstream section or step; Author therefore stores same-section question rules
  question-only. A rule in the first step that targets a question in another section of that
  step is not covered.
- `dim_step.value` and `dim_section.value` are unique within one survey's reporting schema, so
  two surveys may share a step or section dimension name. Revisions of one survey are fine,
  since dimension rows are keyed by the durable step/section id.
- Both sites must share the same `.esurvey` lineage: element keys and versions are what the
  respondent import resolves; a survey authored separately on each site cannot be merged.
- The respondent import still parses `answers.step` / `answers.section` as integers; a survey
  with decimal display orders (midpoint insertion) is not covered by this test.
- Greenfield databases only; the V2 brownfield path of `../resetDatabase.sh` is not exercised.
