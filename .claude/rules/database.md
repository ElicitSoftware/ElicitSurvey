---
paths:
  - "PGDATA_v2/**"
  - "resetDatabase.sh"
  - "db-init/**"
  - "elicit_db/**"
  - "DeploymentScript.md"
---

# Database, resets and upgrades

3.0.0-rc.2 is the first release whose schema owner (`survey_db_owner`) and owner group (`dbowner`)
are not superusers (umbrella C-020). The image's source is the `ElicitSoftware/PostgreSQL`
repository, cloned here as `elicit_db/` and tagged at every platform release, so its `v*` tag
publishes `elicit_db` under the platform's version. A database initialized by version 1.0.0
keeps its superuser roles until the three statements in `DeploymentScript.md` are run;
`resetDatabase.sh V2` runs them on the V2 copy, and `fullTest.sh` fails a run whose schema
owner is a superuser.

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

The `author` database script (`db-init/V0.0.4__CREATE_AUTHOR_DATABASE.sql`) is copied inline
into `docker-compose.yml` as the `create-author-database` config; CI fails when the two differ.

- `DeploymentScript.md` — non-Docker deployment, plus the procedure for
  upgrading an existing deployment to Kimball Type 2 SCD (V3.0.0). Upgrade
  procedures stay here and are deliberately **not** in the installation manual,
  which is stamped with one version and outlives it.

