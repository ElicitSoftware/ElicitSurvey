# How to Deploy the ElicitSurvey System with FHHS Data.

### Follow these steps for deploying without the bundled compose file.

ElicitSurvey is released as container images only (`elicitsoftware/survey`, `admin`, `fhhs`, `pedigree`
and `author`, all at one release tag); no runnable Java artifact is distributed. Author, the
authoring tool, is installed apart from a site's applications, with a Survey of its own for the
preview; its installation manual (in the Author repository) covers it. These steps run those images on
your own container platform (Podman, Kubernetes, a container service) instead of this repository's
`docker-compose.yml`, which means you, not `depends_on`, order their start.

### Create the database schemas
   1) Create the roles, the `survey` database and its two schemas with the scripts in the installation
      manual, chapter "The database" (`docs/manual/`), giving every role a password of your own.

### Adjust the properties for your deployment. 
The docker-compose.yml has many properties defined for a local development environment.
Examine these properties and adjust them for your unique installation requirements. 
Refer to the Quarkus.io documentation for explanations of properties (https://quarkus.io/guides/all-config).

Four settings have no usable default from 3.0.0 and must be set by every deployment:

- **Database passwords.** Survey and FHHS ship without them. Set `SURVEY_DB_PASSWORD` and
  `SURVEY_OWNER_DB_PASSWORD` (or `quarkus.datasource.password` and
  `quarkus.datasource.owner.password`). A module started without them logs
  `no password was provided`, retries for about eight minutes and exits.
- **Survey's address for Admin.** Admin calls Survey to build reporting schemas and print the
  built-in respondent summary. Set `survey.url` to an address Admin can reach; the default,
  `http://survey:8080`, resolves only inside docker compose. Those `/api` paths on Survey are for
  Admin only, so do not publish them: a public Survey host should refuse every `/api` path except
  `/api/pdf/download`.
- **The service token.** Survey, Admin, FHHS and Pedigree authenticate their calls to each other
  with one secret, the same value on every module of a deployment. Generate it once
  (`openssl rand -hex 32`) and set `SURVEY_SERVICE_TOKEN` on all four (`survey.service.token` in
  the Java modules; Pedigree reads the environment variable only). Author and its preview Survey
  need a token too, the same value on the two of them; an Author installed apart from a site has
  a token of its own, not the site's. It must be at least 32
  characters, and a module refuses to start with a shorter one. A module started without it
  starts, reports not ready on `/q/health/ready` (check `service-token`, reason
  "SURVEY_SERVICE_TOKEN is not set") and answers 503 on the paths it serves for other modules:
  Survey's `/api` paths other than `/api/pdf/download`, everything outside `/q` on FHHS, and
  everything but `/healthz` on Pedigree. A call without the token, or with a wrong one, is
  answered 401.
  A site that runs FHHS also maps the site service `fhhs` on Survey, Admin and FHHS:
  `SURVEY_SERVICES_FHHS_URL`, the address at which each reaches FHHS, for example
  `http://fhhs.internal:8080`. The 3.0.0 Family History definition names its reports and its
  post-survey action as `{service:fhhs}/...`, and a call to a mapped service carries the token
  (umbrella UC-020 BR-010). A full address in a definition is sent the token only when its origin
  is listed in `SURVEY_SERVICE_TRUSTED_ORIGINS`; steps 4 and 5 below replace the V2 survey's full
  addresses with the site service, so a site running only FHHS lists none. The value in `docker-compose.yml`,
  `survey-dev-service-token-not-for-a-real-site`, is published and is for development and
  evaluation only. The installation manual's chapter "The service token" has the detail,
  including rotation.
- **Trusted certificates.** Outbound HTTPS is verified (`quarkus.tls.trust-all` is no longer set).
  If a report service, post-survey action or identity provider uses a certificate from a private
  CA, add that CA with `quarkus.tls.trust-store.pem.certs`.

### Start the modules in this order to ensure the database is properly set up and configured. 
We use Flyway for database setup and migration (https://www.red-gate.com/products/flyway/community/).
To ensure the database populates, please start the modules in this order. 
Wait for each module to report ready on `/q/health/ready` before starting the next.
1) Start Survey
   This will install most of the tables needed for a survey but no survey
2) Start Admin
   This will install all the tables needed for the Admin app. No department is created: the first administrator to sign in is asked to create one (it is assigned to them), and a user with no department can only log out.
3) Start FHHS
   This installs FHHS's own tables, grants and indexes. It no longer installs the Family History Survey: FHHS starts, reports not-ready on `/q/health/ready` and refuses report requests until the survey has been imported (step 5). A failed start can simply be started again once the cause is fixed.
   Start it after Admin, not beside it: on a fresh database the two modules' first migrations grant on the same tables, and run together one of them fails with "tuple concurrently updated".
4) Start Pedigree
   This is the module for generating a visual pedigree.
5) Import the Family History Survey
   Sign in to Admin as an administrator, create a department if asked, then open Apply Survey Definition and upload `FHHS/family-history-survey.esurvey`. The apply rebuilds Survey's reporting schema, and FHHS becomes ready on its next health probe; nothing needs restarting. Do the same on every site that runs the Family History Survey.

### Choosing which languages a site offers

The Survey and Admin images carry their user-interface texts in **English only**. Every other
language is a translation file the site mounts. ElicitSoftware maintains a curated set beside each
release in this repository's `elicit-i18n/`: Latin American Spanish (`es-419`) and Arabic (`ar`)
for both applications, plus `i18n-config.json` for text direction and size. With nothing mounted, a
site offers English only and shows no language selector.

To offer the curated languages, mount `elicit-i18n/` read-only into both services and point them at
it:

```
volumes:
  - ./elicit-i18n/:/opt/i18n:ro
environment:
  i18n.file.system.path: /opt/i18n   # Survey reads /opt/i18n/survey/, Admin /opt/i18n/admin/
```

Without Docker, copy the directory to the server and set `i18n.file.system.path` to its location.
Use the set from the same release as the images: each application's tests check the files against
that version's English texts.

To offer fewer languages than are mounted, set one property per service:

```
i18n.offered.locales=en,es-419    # English and Latin American Spanish; a mounted Arabic is ignored
i18n.offered.locales=en,ar        # English and Arabic, laid out right to left
```

Set it through any Quarkus configuration source, such as an environment entry in the compose file,
a system property, or `application.properties`. A language left out is unreachable: it is absent
from the selector, refused in a `?lang=` link, and not served for survey content either, because a
survey's content is only served in a language the site also offers for the interface. English is
always offered. A tag listed with no mounted file is not offered, and the service logs a warning.
`i18n.bundled.locales`, which earlier 3.0.0 builds used, no longer exists.

A site may also supply its own translations:

- **Add a language:** put `translations_<tag>.properties` in both `survey/` and `admin/` (file names
  use underscores, as in `translations_pt_BR.properties`). Each module's `i18n/TRANSLATION_REQUEST.md`
  is the document to hand a translator or an AI agent to produce one.
- **Change some texts:** a file needs only the keys it changes; every missing key falls back to
  English.

Restart the services after changing the mount.

Adjusting typography for one language: declare it in the mount's `i18n-config.json`, which applies
to both applications, or override it for one service by property:

```
i18n.font-scale.ar=1.2            # Arabic ships at 1.15
i18n.direction.<tag>=rtl|ltr      # only for a language whose script the release does not know
```

The organization name shown in the header is translated in the brand directory instead
(`localized` block in `brand-config.json`, see `elicit-brand/README.md`).

### Upgrading an existing deployment to Kimball Type 2 SCD (V3.0.0)

Survey's V3.0.0 release (Survey UC-002 BR-009; the `scd` spec tests are its executable record) versions every structural
survey table (questions, sections, steps, relationships, etc.) with durable keys and
effective-dated rows. It creates several new Postgres sequences
(`survey.questions_durable_seq` and seven others) that two *other* apps' own future
migrations depend on:

- Admin's `V0.0.12__Add_Kimball_Durable_Seq_Grants.sql` grants `${surveyadmin_user}` access to
  those sequences.
- FHHS's `V0.0.8__REORDER_CANCER_QUESTIONS_DURABLE.sql`, a durable-key rewrite of
  `V0.0.5__UPDATE_CANCER_QUESTONS.sql`'s hardcoded surrogate ids, looks up a durable
  `section_id` this migration produces.

Both migrations ship in 3.0.0. FHHS's `V0.0.8` has been verified against a real
Survey-Kimball-migrated database and is idempotent; Admin's `V0.0.12` is a straightforward
grant. They must run *after* Survey's Kimball migration has completed on the shared database,
or they fail outright (the sequences and columns they reference do not exist yet) rather than
silently corrupt anything. FHHS's `V0.0.9` (durable-sequence sync) is applied on FHHS's second
start after an upgrade; the first start is already healthy, and nothing needs doing.

- **docker-compose deployments**: already safe as long as `survey`, `admin`, and `fhhs` are
  upgraded together in the same `docker compose pull && docker compose up -d` — `admin`
  declares `depends_on: survey: condition: service_healthy`, `fhhs` depends on both `survey`
  and `admin` being healthy, and Quarkus's `/q/health/ready` only reports healthy after
  Survey's own Flyway migration (`ManualSchemaMigrator`) has finished. **The one unsafe case**: upgrading Admin's or
  FHHS's image tag independently of Survey's (e.g. `docker compose up -d admin` alone)
  while Survey is still running an older, pre-Kimball image — `depends_on` only orders
  *startup*, it does not re-validate an already-running dependency. Always upgrade all
  three together for this release.
- **Deployments without the bundled compose file**: add "Survey's Kimball Type 2 SCD migration has
  completed" as an explicit precondition before starting/restarting Admin or FHHS on a
  V3.0.0-or-later Survey database — there is no automatic health-check gating here, so this
  is on the operator to sequence correctly, same as the existing Survey → FHHS ordering
  above.
- **Rollback**: none of the three apps ships a Flyway down-migration for their Kimball
  work (see each repo's own research doc) — recovery from a bad rollout is an operational
  pre-upgrade database backup/restore, not a code-level rollback.
- **Collation version after a host change**: if the database moves to a host or image with a
  different glibc during the upgrade (a new base image, a restore onto another server),
  PostgreSQL warns `database "survey" has a collation version mismatch` on every connection,
  and indexes on text columns may order differently until rebuilt. Before starting the
  applications, in each database the warning names (usually `survey`, `postgres` and
  `template1`), as a superuser:

  ```sql
  REINDEX DATABASE survey;
  ALTER DATABASE survey REFRESH COLLATION VERSION;
  ```

  `resetDatabase.sh V2` does the same to the `PGDATA_v2` test copy, which was made under
  glibc 2.41 while the `elicit_db` image provides 2.36.
- **Temporary upgrade-path scaffolding — remove once the V2→V3 rollout is complete.** Both
  Survey and FHHS implement the V2.x→V3 upgrade via a `com.elicitsoftware.flyway.
  ManualSchemaMigrator` class that routes each boot to either `db/migration` (the current,
  Kimball-native schema) or a frozen `db/migration-v3/` copy (the pre-Kimball history),
  based on Flyway checksum validation. **This entire mechanism — the `ManualSchemaMigrator`
  class in each repo, both `db/migration-v3/` directories, and their dedicated upgrade-path
  tests — exists only to support databases that haven't upgraded yet.** Once every real
  Survey and FHHS deployment has converged onto `db/migration` (each app logs this when it
  happens), delete all of it; see the `README.md` inside each `db/migration-v3/` directory for
  the exact file list. Track this as a real follow-up once the rollout is confirmed
  complete — don't let it get pulled into builds forever out of inertia.

### Upgrading to the survey_db_ account names (3.0.0-rc.6)

From 3.0.0-rc.6 the PostgreSQL login accounts are named `survey_db_…`, so that none shares its
name with an application role (see "Upgrading to the survey_ application roles"). The group roles `dbowner`
and `dbuser` keep their names.

| Was | Is | Who connects with it |
| --- | --- | --- |
| `elicit_owner` | `survey_db_owner` | every module's migrating connection (`quarkus.datasource.owner.username`) |
| `survey_user` | `survey_db_user` | Survey, FHHS and Author (`quarkus.datasource.username`) |
| `surveyadmin_user` | `survey_db_admin` | Admin (`quarkus.datasource.username`) |
| `surveyreport_user` | `survey_db_report` | report readers (BI tools, extracts) |

Roles are created once, when a cluster is prepared, so an existing cluster keeps the old names
until they are renamed. Do it once, with the modules stopped, as a superuser of the cluster, and
before the next section's statements, which use the new names:

1. Note which accounts have a password stored as MD5. PostgreSQL clears such a password when
   it renames the role (a SCRAM password survives):

   ```sql
   select rolname from pg_authid
    where rolname in ('elicit_owner', 'survey_user', 'surveyadmin_user', 'surveyreport_user')
      and rolpassword like 'md5%';
   ```

2. Rename them. Every grant, default privilege and object the account owns follows it:

   ```sql
   ALTER ROLE elicit_owner RENAME TO survey_db_owner;
   ALTER ROLE survey_user RENAME TO survey_db_user;
   ALTER ROLE surveyadmin_user RENAME TO survey_db_admin;
   ALTER ROLE surveyreport_user RENAME TO survey_db_report;
   ```

3. Set the password again (`ALTER ROLE survey_db_user PASSWORD '…'`) for each account step 1
   listed, and update `pg_hba.conf` where it names an account.

4. Change the user names the modules connect with: `quarkus.datasource.username` and
   `quarkus.datasource.owner.username` on Survey, Admin, FHHS and Author, and the connections of
   any report tool. A module that still names an old account fails at start with
   `password authentication failed`.

Flyway's placeholder keys keep their names (`${survey_user}`, `${surveyadmin_user}`,
`${surveyreport_user}`), so the applied migrations are unchanged; a site that sets
`quarkus.flyway.owner.placeholders.survey_user` and the others itself sets them to the new
account names. `resetDatabase.sh V2` applies steps 2 and 3 to the `PGDATA_v2` test copy.

### Upgrading to a schema owner that is not a superuser

From 3.0.0 no database role ElicitSurvey prescribes is a superuser. The role script in the installation
manual and `elicitsoftware/elicit_db:3.0.0-rc.6` create the schema owner
(`survey_db_owner`) and the owner group (`dbowner`) without the attribute, and make `survey_db_owner` a
member of `dbowner`, which holds `CREATE` on the database for the per-survey reporting schemas.

Roles are created once, when a cluster is prepared, so a cluster that an earlier script or version 1.0.0
of the image prepared still has both as superusers. A newer image does not change that: its role
script runs only against an empty data directory. Narrow them once, with the modules stopped, as a
superuser of the cluster:

1. See where the cluster stands. `survey_db_owner` and `dbowner` are listed if they are superusers:

   ```sql
   select rolname from pg_roles where rolsuper and rolname in ('survey_db_owner', 'dbowner');
   ```

2. Confirm that `survey_db_owner` owns everything in the ElicitSurvey schemas. Run this in the `survey`
   database (and in `author`, where Author is installed); every row should name `survey_db_owner`:

   ```sql
   select n.nspname, pg_get_userbyid(c.relowner) as owner, count(*)
     from pg_class c join pg_namespace n on n.oid = c.relnamespace
    where n.nspname in ('survey', 'surveyreport') or n.nspname like 'report\_%'
    group by 1, 2 order by 1, 2;
   ```

   A row with another owner is an object created by hand or by another account. Give it to the
   schema owner before going on (`ALTER TABLE ... OWNER TO survey_db_owner`, and the same for a
   sequence, view or function), or the next migration that alters it fails with `must be owner`.

3. Narrow the roles. The grant comes first: without it the schema owner loses the right to create
   a reporting schema together with the attribute.

   ```sql
   GRANT dbowner TO survey_db_owner;
   ALTER ROLE survey_db_owner NOSUPERUSER;
   ALTER ROLE dbowner NOSUPERUSER;
   ```

4. Start the modules, apply a survey definition and open a report. `permission denied` or
   `must be owner` in a module's log names what step 2 missed.

The statements can be run before the modules of 3.0.0 first start or at any time after. A
database upgraded from V2 was checked with the roles narrowed first: everything in its schemas is
owned by `survey_db_owner`, and its migrations to 3.0.0 run as the narrowed role. `resetDatabase.sh V2` renames the accounts
and then applies step 3 to the `PGDATA_v2` test copy.

### Upgrading to one reporting schema per survey (Survey V021)

Before V021 the reporting star lived in `surveyreport` and worked for exactly one survey, the
one whose `survey.surveys.id` was 1. Survey V021 gives every survey a star schema of its own
(Survey UC-008): `surveyreport` keeps only the shared `dim_date` and `dim_status`, and each
survey's `dim_step`, `dim_section`, `dim_question`, `dim_item`, `dim_<tag>` tables,
`fact_sections` and views live in a schema named `report_<slug of the survey name>`, recorded on
`survey.surveys.report_schema`.

On an existing deployment the upgrade is a **drop and regenerate**, not a migration:

1. Survey's `db/migration-v3/V021__Report_Schema_Per_Survey.sql` runs at Survey's first start on
   the new release. It drops the two `fact_respondents` triggers and their functions, drops
   every object in `surveyreport` except `dim_date`, `dim_status` and `dim_status_seq` (the
   fact tables, both views, `dim_step`, `dim_section`, every `dim_<tag>` and their sequences —
   FHHS's indexes on `fact_sections` go with the table), and adds `surveys.report_schema`.
2. The same startup then builds every installed survey: names its schema, creates it, and
   back-fills `fact_sections` from `survey.answers` for every finalized respondent.
   `fact_respondents` is a view from now on, so it needs no back-fill and no trigger.

What to expect and to tell the people who use the reporting schema:

- **Surrogate ids change.** `fact_sections.id` and every `dim_*.id` are reassigned by the
  regeneration. An extract or a BI model keyed on them must be pulled again; one keyed on
  `respondent_id` and the dimension values is unaffected.
- **The schema name changes.** Queries and BI connections that read
  `surveyreport.fact_sections_view` must read `<report_schema>.fact_sections_view` instead —
  for the Family Health History Survey, `report_family_history_survey`. Look the name up on
  `survey.surveys.report_schema`; it is site-local and can be renamed afterwards
  (`POST /api/etl/schema/<key>/rename?name=` on Survey), and nothing inside ElicitSurvey hard-codes
  it (FHHS resolves it at query time).
- **Two columns are now correct that were not.** `fact_sections.step_key` and `section_key`
  held display orders; they now hold the dimension ids as of the respondent's first access, so
  `section` in the view names the right section for every row, not only a step's first.
- **The drop and the regeneration are not one transaction.** A Survey start that fails after
  V021 ran (a build error, a crash) leaves the site with no reporting tables until a build
  succeeds. Nothing is lost — every row is rebuilt from `survey.answers`, and a restart or
  `POST /api/etl/build` completes it — but report consumers see empty results until then.
  Take the usual pre-upgrade backup and upgrade outside reporting hours.
- **Order.** As for the Kimball upgrade above, Survey must finish starting before FHHS and
  Admin on the shared database. FHHS's greenfield `V0.0.6` no longer creates indexes on
  `surveyreport.fact_sections`; the fact-table indexes are created per survey schema by Survey.
- **Preview instances.** An instance running with `survey.etl.enabled=false` (Author's
  preview) builds nothing and holds no schema; leave it so.
- **Rollback**: none. Recovery is the pre-upgrade backup.

### Upgrading to respondent progress stamps (Survey V022)

Survey V022 (Survey UC-012) adds two nullable columns, `survey.answers.presented_dt` (when the
page holding the row was first rendered) and `survey.respondents.last_activity_dt` (the
respondent's latest page render or save), and changes what `answers.saved_dt` means: from this
release it is set only when the respondent changes a value, never for a question's default.
The migration runs on both tracks at Survey's first start and back-fills what the database can
prove: every answer row of a **finished** respondent gets `presented_dt` from its `created_dt`,
because finishing passed every page, and everyone who has logged in gets `last_activity_dt`
from their finalization, latest save or first access. A respondent still in progress gets
`presented_dt` on each answer they saved, from its `saved_dt` (a default stamped when its row was
built is not a save), so Admin's Participation page can place them at the step of their last
saved answer; their other rows are left unstamped, and existing `saved_dt` values are left as they
are. Nothing else changes:
no reporting schema is touched, and the respondent export and import (Admin UC-011/UC-012)
carry the two columns as a trailing field, so a file exported before this release still imports.

### Upgrading to access codes

The credential a respondent enters to reach a survey used to be called a "token". It is now the
**access code** everywhere, with no backwards-compatible aliases. This is a breaking change that
spans Survey, Admin and FHHS, so upgrade all three from the same release.

- **Deploy order: Survey, then Admin, then FHHS.** Survey's `V014` renames
  `survey.respondents.token` to `access_code` (with its unique constraint and indexes). Admin's
  `V0.0.17` then renames the `survey.status` view's output column to `access_code`, and FHHS reads
  that view. An Admin or FHHS build from this release fails against a database Survey has not yet
  migrated, and an older Admin or FHHS build fails against one it has. With docker compose,
  upgrade all three together (`depends_on` orders their startup). Deployments without the bundled
  compose file must finish Survey's migration before starting Admin and FHHS.
- **Admin edits two applied migrations.** `V0.0.1` and `V0.0.7` now select `r.access_code`, so a
  fresh database can create the `survey.status` view. `quarkus.flyway.owner.repair-at-start=true`
  rewrites their recorded checksums on existing databases; no manual `flyway repair` is needed.
- **Every migration's copyright header changed in 3.0.0** (Elicit Software LLC), and a header is
  part of a migration's checksum. The first start rewrites the recorded checksums: Admin through
  `repair-at-start`, Survey and FHHS through `ManualSchemaMigrator`, which repairs against
  `db/migration-v3` before the upgrade and against `db/migration` after it. No manual
  `flyway repair` is needed.
- **Configuration key:** `token.autoRegister` is now `accessCode.autoRegister`. Rename it in any
  environment that sets it; the old key is ignored.
- **Email templates:** the placeholder `<TOKEN>` is now `<ACCESS_CODE>`. Admin's `V0.0.18`
  converts every stored template automatically. Templates added later must use `<ACCESS_CODE>`;
  `<TOKEN>` is left in the message as literal text.
- **SFTP XML template:** the placeholder `{Token}` in `family.history.sftp.xml.template` is now
  `{AccessCode}`. This value comes from deployment configuration, so update it by hand; `{Token}` is
  no longer substituted.
- **Integration API:** the JSON returned by `/api/secured/add/subject`, `/add/subjects` and
  `/add/csv` names the credential `status.accessCode` instead of `status.token`. Update API clients
  before upgrading. The smoke-test endpoint `/api/secured/test` now returns
  `access code service test`.
- **Admin links:** a subject is edited at `/register/<subject id>`. The V2 link that carried the
  credential in the address (`/register?token=`) is gone; update any bookmark or integration that
  built one.
- **Respondent sessions:** the session attribute was renamed, so a respondent who is mid-survey
  during the upgrade must log in again with their access code. Their answers are kept.
- **Respondent export files** keep the `ELICIT_EXPORT_V1` format and still import. New exports
  label the header line `# access_code:` instead of `# token:`; the importer ignores that line.
- **Branding:** the CSS class `.elicit-token` is now `.elicit-access-code`, and the variables
  `--brand-token-bg`/`--brand-token-text` are now `--brand-access-code-bg`/`--brand-access-code-text`.
  Rename them in any custom brand that overrides them.

### Upgrading to a path per survey (Survey V027)

Survey V027 gives every survey an address of its own, `https://<your survey host>/<survey path>`,
and the invitation link becomes `https://<your survey host>/<survey path>/<ACCESS_CODE>`. The
migration runs by itself at Survey's first start and gives each existing survey the slug of its
name (`Family History Survey` becomes `family-history-survey`). Start Survey before Admin, as
always: Admin's import and update write the new column.

Survey V028 follows it: `aura`, `lumo` and `assets` cannot be a survey's path, because Survey
answers "not found" for every address under them. A survey V027 gave one of the three (one named
"Aura", "Lumo" or "Assets") is moved to `aura-2` and so on; step 1 shows the result.

After the upgrade:

1) Read the paths the migration assigned:
   select name, url_path from survey.surveys;

2) With one survey installed, the message templates need no change: a link in the old form,
   `/login/<ACCESS_CODE>`, still opens that survey's login with the code filled in (see 3).
   Replacing it with `/<survey path>/<ACCESS_CODE>` (Admin | Message Templates) is optional
   there, and is needed before a second survey is installed. A department that sends for more
   than one survey needs a template per survey, since the path is part of the text.

3) Links already sent in the old form, `/login/<access code>`, still open a login with the code
   filled in, but `/login` is no longer an address of its own: it is handled like `/`, which
   names no survey. With one survey installed that makes no difference. With several, the code
   is accepted only if exactly one respondent across all surveys has it; a respondent whose
   code is also another survey's respondent's code is told it is invalid and needs the new link.
   To find such codes:
   select access_code, count(*) from survey.respondents group by access_code having count(*) > 1;

4) The page at `/` no longer lists the surveys. Anything that told respondents to open the site
   and choose their survey must give them the survey's own address instead.

5) If a proxy in front of Survey keeps `/login/` requests out of its access log, change that
   rule to the new link form: any address of exactly two segments that is not under `/api`,
   `/brand`, `/q` or `/VAADIN`.

To change a survey's path, change it in Author and apply the new definition. A definition file
exported before this version carries no path; applying it leaves an installed survey's path as
it is, and installs a new survey at the slug of its name.

### Upgrading the CSV subject upload

V2 read a CSV upload as `departmentId,firstName,lastName,middleName,dob,email,phone,xid` and
registered every row onto survey 1. V3 has no implied survey: every row names its own, in the
first column, and the columns are now

```
surveyId,departmentId,xid,firstName,lastName,middleName,dob,email,phone
```

This applies to the Register page's **Upload CSV** and to `POST /api/secured/add/csv` alike, with
no backwards-compatible reading of the V2 order. Rewrite every file and every import client that
produces one before upgrading Admin: put the survey's ID first (the ID shown beside the survey's
name in the department's **Surveys**; `1` is what V2 used), then the department ID, then the
external ID that V2 had last. A row with no phone may end at the email.

A V2 file uploaded to V3 registers no one. Its department ID is read as the survey and its first
name as the department, so the upload refuses every row with "Invalid department ID format".

### Upgrading to the SURVEY_ environment variables (3.0.0-rc.6)

From 3.0.0-rc.6 the modules read their settings from environment variables named `SURVEY_…`,
where earlier releases read `ELICIT_…`. Rename each one wherever it is set (the compose or
orchestration file, an env file, a secrets store) before starting the new images. A variable
left under its old name is not read, so the module starts with the built-in default, or, for a
password or the service token, without it.

| Earlier name | From 3.0.0-rc.6 | Read by |
| --- | --- | --- |
| `ELICIT_DB_PASSWORD` | `SURVEY_DB_PASSWORD` | Survey, Admin, FHHS, Author |
| `ELICIT_OWNER_DB_PASSWORD` | `SURVEY_OWNER_DB_PASSWORD` | Survey, Admin, FHHS, Author |
| `ELICIT_SERVICE_TOKEN` | `SURVEY_SERVICE_TOKEN` | Survey, Admin, FHHS, Author, Pedigree |
| `ELICIT_SERVICE_TRUSTED_ORIGINS` | `SURVEY_SERVICE_TRUSTED_ORIGINS` | Survey, Admin, FHHS |
| `ELICIT_SERVICES_<NAME>_URL` | `SURVEY_SERVICES_<NAME>_URL` | Survey, Admin, FHHS |
| `ELICIT_TRUSTED_PROXIES` | `SURVEY_TRUSTED_PROXIES` | Survey, Admin, Author |
| `ELICIT_AUTHORIZATION` | `SURVEY_AUTHORIZATION` | Admin, Author |
| `ELICIT_AUTH_HEADER` | `SURVEY_AUTH_HEADER` | Admin, Author |
| `ELICIT_AUTH_LOGOUT_URL` | `SURVEY_AUTH_LOGOUT_URL` | Admin, Author |
| `ELICIT_LOG_LEVEL` | `SURVEY_LOG_LEVEL` | Admin, Author, FHHS |
| `ELICIT_AUTHOR_BOOTSTRAP_ADMIN` | `SURVEY_AUTHOR_BOOTSTRAP_ADMIN` | Author |
| `ELICIT_SURVEY_URL` | `SURVEY_URL` | Admin |
| `ELICIT_SURVEY_ETL_BUILD_ENABLED` | `SURVEY_ETL_BUILD_ENABLED` | Admin |
| `ELICIT_PARTICIPATION_SMALL_CELL` | `SURVEY_PARTICIPATION_SMALL_CELL` | Admin |
| `ELICIT_PARTICIPATION_STALLED_DAYS` | `SURVEY_PARTICIPATION_STALLED_DAYS` | Admin |

Every ElicitSurvey configuration property is renamed as well, from `elicit.…` to `survey.…`
(`elicit.survey.…` to `survey.…`). A site that sets one as a property (in an
`application.properties` it mounts, or with `-D`) rather than through its variable renames it
too; one left under its old name is not read:

| Earlier property | From 3.0.0-rc.6 | Read by |
| --- | --- | --- |
| `elicit.service.token` | `survey.service.token` | Survey, Admin, FHHS, Author |
| `elicit.service.trusted-origins` | `survey.service.trusted-origins` | Survey, Admin, FHHS |
| `elicit.services.<name>.url` | `survey.services.<name>.url` | Survey, Admin, FHHS |
| `elicit.post-survey-action."<key>".bearer-token` | `survey.post-survey-action."<key>".bearer-token` | Survey |
| `elicit.post-survey-action.retry.enabled` | `survey.post-survey-action.retry.enabled` | Survey |
| `elicit.post-survey-action.retry.interval` | `survey.post-survey-action.retry.interval` | Survey |
| `elicit.post-survey-action.retry.max-attempts` | `survey.post-survey-action.retry.max-attempts` | Survey |
| `elicit.content.serve-stale-translations` | `survey.content.serve-stale-translations` | Survey |
| `elicit.content.translations-ttl` | `survey.content.translations-ttl` | Survey |
| `elicit.diagnostics.startup.enabled` | `survey.diagnostics.startup.enabled` | Survey |
| `elicit.diagnostics.startup.delay` | `survey.diagnostics.startup.delay` | Survey |
| `elicit.etl.enabled` | `survey.etl.enabled` | Survey, Admin |
| `elicit.etl.drop.enabled` | `survey.etl.drop.enabled` | Survey |
| `elicit.authorization.mode` | `survey.authorization.mode` | Admin, Author |
| `elicit.auth.header` | `survey.auth.header` | Admin, Author |
| `elicit.auth.logout-url` | `survey.auth.logout-url` | Admin, Author |
| `elicit.debug.reveal-tokens` | `survey.debug.reveal-tokens` | Admin, Author |
| `elicit.author.bootstrap-admin` | `survey.author.bootstrap-admin` | Author |
| `elicit.survey.url` | `survey.url` | Admin |
| `elicit.survey.etl-build.enabled` | `survey.etl-build.enabled` | Admin |
| `elicit.mailer.send-timeout-seconds` | `survey.mailer.send-timeout-seconds` | Admin |
| `elicit.participation.small-cell` | `survey.participation.small-cell` | Admin |
| `elicit.participation.stalled-days` | `survey.participation.stalled-days` | Admin |

The compose file's image tag variable is `RELEASE_TAG` (was
`ELICIT_TAG`).

### Upgrading to the survey_ application roles (3.0.0-rc.6)

From 3.0.0-rc.6 Admin and Author check roles named `survey_…`. A token that carries only an old
name is treated as carrying no role: the person is refused, and an import client's calls are
answered 403.

| Was | Is | Checked by |
| --- | --- | --- |
| `elicit_admin` | `survey_admin` | Admin |
| `elicit_user` | `survey_user` | Admin |
| `elicit_importer` | `survey_importer` | Admin (import clients only) |
| `elicit_author` | `survey_author` | Author |
| `elicit_author_admin` | `survey_author_admin` | Author |

1. In the identity provider, rename each role (in Keycloak: Realm roles, or the client's roles,
   then the role's name), keeping its assignments. Where the provider cannot rename, create the
   new role, assign it to everyone who holds the old one, import clients' service accounts
   included, and delete the old one after the upgrade.
2. Where a site maps roles from groups or claims (an LDAP group mapper, a claim rule), change the
   role name the mapping produces.
3. Start the new images. Admin's `V0.0.29` and Author's `V0.0.2` rename the roles stored for the
   database role fallback (`survey.user_roles`, `author.user_roles`); nothing is needed there.

Sign in to Admin and Author afterwards as an administrator and as a standard user; the OIDC page
under System lists the roles the provider sent.

### Upgrading to the survey- client names (3.0.0-rc.6)

From 3.0.0-rc.6 Admin's and Author's built-in `quarkus.oidc.client-id` are `survey-admin` and
`survey-author` (were `elicit-admin` and `elicit-author`). `import-service` keeps its name.

1. In the identity provider, rename each client (in Keycloak: Clients, the client, Settings,
   Client ID). Its secret, redirect and post-logout addresses, client roles and role mappings
   stay with it, and the roles arrive under the new name in the token's `resource_access`.
2. Or keep the old names and set `QUARKUS_OIDC_CLIENT_ID=elicit-admin` on Admin and
   `QUARKUS_OIDC_CLIENT_ID=elicit-author` on Author.

Dashboards and alerts that select a service by name change too: the modules report themselves as
`survey`, `survey-admin`, `survey-fhhs` and `survey-author` (`quarkus.application.name`, were
`elicit-…`), and the Prometheus rules record `survey:…` series (were `elicit:…`).

### Upgrading to the .esurvey file extension (3.0.0-rc.6)

From 3.0.0-rc.6 survey definitions and respondent exports are `.esurvey` files (were `.elicit`).
Admin and Author write the new extension and accept no other. The contents did not change: rename
any `.elicit` file a site keeps (a definition from Author, a respondent moved between sites)
to `.esurvey` before uploading it, for example `for f in *.elicit; do mv "$f" "${f%.elicit}.esurvey"; done`.

### Check the deployment from the Admin console
Once Admin is up, sign in as an administrator and open **System** in the navigation. Its
pages show what the service is running, whether both database connections and each module's
migrations are in place, which brand directory resolved and where each brand asset came from,
the effective mail settings with a "Send test email" button, and a bounded reachability check
of every outbound dependency (identity provider, report services, post-survey actions, mail
relay, telemetry collector), plus an OIDC page with the current sign-in's roles and masked tokens.
Secrets are shown as present or absent only. The **Overview** page
lists the setup work still outstanding, including the seeded accounts below.

### Modify template data
After starting a new ElicitSurvey system you will need to alter some of the template data. 
1) Update test users to real users. 
   The migrations seed two accounts, `admin` and `user`. Admin logs a warning at every start
   and shows a banner on every console screen until both are renamed; under
   `survey.authorization.mode=DATABASE` rename the matching identity-provider accounts to the
   same usernames. Rename them under Admin | Users or with this SQL:
   UPDATE survey.users set username = '< username >', first_name = '< first_name >', last_name = '< last_name >' where id = 1; 
   UPDATE survey.users set username = '< username >', first_name = '< first_name >', last_name = '< last_name >' where id = 2; 

2) Create a new Department and assign users. 
   This can be done in the UI under Admin | Departments and Admin | Users or you can use this SQL
   INSERT INTO survey.departments(id, name, code, default_message_id, from_email) 
   VALUES(NEXTVAL('survey.departments_seq'),'< name >','< code >', '1','< from_email >');

3) Update the email message template
   This can be done in the ui under Admin | Message Templates
   Use the placeholder <ACCESS_CODE> wherever the subject's access code belongs, e.g. in the
   survey's link: https://<your survey host>/<survey path>/<ACCESS_CODE>
   The path is the survey's own: select name, url_path from survey.surveys;

4) Post Survey Actions. 
   If you would like to automatically upload the family history report to your system you can use a post survey action. 
   The default system is configured to send via sftp two documents a meta data file named <Xid>-index.xml and the report <Xid>.pdf
   the contents of the xml file can be defined with this property family.history.sftp.xml.template it can include these values which will be populated at the time it is created: 
        {Xid}
        {RespondentId}
        {SurveyId}
        {FirstName}
        {LastName}
        {MiddleName}
        {Dob}
        {Email}
        {Phone}
        {DepartmentName}
        {DepartmentID}
        {AccessCode}
        {Status}
        {Created}
        {Finalized}
    Here is an example xml template:
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <pdf>
                <externalSourceId>{RespondentId}</externalSourceId>
                <mrn>{Xid}</mrn>
            </pdf>
            
    If you wish to disable this remove the line in the post_survey_actions table. 
    DELETE FROM survey.post_survey_actions WHERE id = 1;
    Or if you would like to use it then the action's address names the site service `fhhs`, which
    Survey maps to FHHS on your own network with `SURVEY_SERVICES_FHHS_URL` (see "The service token"
    above).
    - On a site installed with 3.0.0, the shipped definition already names `{service:fhhs}`: map it and
      change nothing else. The address carries no host, so the next apply leaves it as it is.
    - On a database upgraded from V2, which cannot take an update of the definition, name the site
      service in SQL:
      UPDATE survey.post_survey_actions set url = '{service:fhhs}/familyhistory/generate' where id = 1;
    
    You will also have to update the sftp properties. From 3.0.0 delivery is off unless
    enabled, and the server's host key is verified: FHHS refuses to connect until
    family.history.sftp.knownHosts holds the server's known_hosts lines (the output of
    `ssh-keyscan -p <port> <host>`) or the path of a known_hosts file. Setting
    family.history.sftp.strictHostKeyChecking=false skips the check; use it only for a local
    development server.
      - family.history.sftp.enabled=true
      - family.history.sftp.knownHosts=<known_hosts lines or file path>
      - family.history.sftp.host=<your SFTP server>
      - family.history.sftp.username=<the account FHHS files as>
      - family.history.sftp.privateKey=<a private key generated for the site, or its path>
        (or family.history.sftp.password=<that account's password>; prefer the key)
      - family.history.sftp.path=/upload/reports
      - family.history.sftp.port=22
      - family.history.upload.psa.id=1 

5) Update Report URLs
   The reporting system also uses URLs to communicate, and the three report addresses follow the
   same rule as the action's address in step 4: they name the site service `fhhs`, which Survey,
   Admin and FHHS map with `SURVEY_SERVICES_FHHS_URL`, never `host.docker.internal`.
   On a site installed with 3.0.0 the shipped definition already names it. On a database upgraded
   from V2, set them in the reports table:

   UPDATE survey.reports set url = '{service:fhhs}/proband/report' WHERE id = 1;

   UPDATE survey.reports set url = '{service:fhhs}/casummary/report' WHERE id = 2;

   UPDATE survey.reports set url = '{service:fhhs}/pedigree/report' WHERE id = 3;

