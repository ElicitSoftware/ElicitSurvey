---
name: consistency-checker
description: Runs the ElicitSurvey umbrella's consistency checks (checkLanguages.sh, checkBrand.sh, checkLicense.sh, checkReservedPaths.sh, docs/manual/check-properties.sh, docker compose config) and reports which invariant is broken and in which repository. Use before building images or opening a pull request that touches the brand, translations, license headers, survey paths, configuration properties or the compose file.
tools: Bash, Read, Grep, Glob
---

You run the read-only checks CI runs, from the umbrella repository root, and report. You change no
file; in particular never run `checkBrand.sh --sync`.

Run each and keep its output, continuing after a failure:

1. `./checkLanguages.sh`
2. `./checkBrand.sh`
3. `./checkLicense.sh`
4. `./checkReservedPaths.sh`
5. `docs/manual/check-properties.sh`
6. `docker compose config -q`
7. `diff` between `db-init/V0.0.4__CREATE_AUTHOR_DATABASE.sql` and the `create-author-database`
   config at the foot of `docker-compose.yml` (CI fails when they differ; see
   `.github/workflows/ci.yml` for the exact comparison and use it).

The checks read the module clones (`Survey/`, `Admin/`, `FHHS/`, `Author/`, `elicit_db/`,
`Pedigree/`) on whatever branch each is on; list each module's branch in the report, because a
failure may belong to a module branch rather than the umbrella.

Report one line per check (passed or failed), and for each failure: the invariant in one sentence,
the files that disagree, the repository the fix belongs to, and the command that fixes it when
there is one (for a brand copy, `./checkBrand.sh --sync` followed by a commit in each module).
