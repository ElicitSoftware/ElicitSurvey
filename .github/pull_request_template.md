<!--
  One pull request per issue, from a branch named <type>/<issue>-<slug> off main.
  Title: what the change does, in the imperative, without the issue number.
  Tick every line that applies; strike one through (~~like this~~) with a reason when it does not.
  An unticked, unstruck line is a question the reviewer will ask.
-->

## Issue

Closes #

## What changed and why

<!-- Two to five sentences. Behavior first, implementation second. -->

## AIUP

<!-- docs/ is the source of truth; the docs commit comes before the code commit. -->

- [ ] `docs/requirements.md` updated (IDs: ) or no requirement changed
- [ ] `docs/use_cases.puml` and the use case spec(s) updated (IDs: ) or no behavior changed
- [ ] Tests cite the UC and BR IDs they cover
- [ ] `docs/manual/` updated when installation, configuration, branding or verification changed, and `docs/manual/check-properties.sh` still passes

## Checks

- [ ] `docker compose config` and `status.sh` still work when `docker-compose.yml` or a script changed
- [ ] `checkLanguages.sh` still passes when anything about languages changed
- [ ] `checkBrand.sh` still passes when anything about the brand changed
- [ ] A change to the census sample was made in its generator, appended at the end, with `samples/census-household-survey.template.esurvey` regenerated and the twin in `e2e_multisite_multilingual/` refreshed
- [ ] The end-to-end suites still compile, and pass when the change is in a journey they drive
- [ ] Cross-module change: the tracking issue in `ElicitSoftware/ElicitSurvey` and the sibling PRs are linked above
- [ ] No AI co-author trailer in any commit message
