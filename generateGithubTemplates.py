#!/usr/bin/env python3
"""Generates .github/pull_request_template.md, .github/ISSUE_TEMPLATE/* and SECURITY.md for every
ElicitSurvey repo.

The six repositories share one shape (issue, change, AIUP block, checklist; bug and feature
forms that ask for the affected FR/UC/BR IDs) and differ in their own checks, so the files are
generated from this one table rather than edited six times. Run it from the umbrella, where
the module clones sit beside it, and commit the result in each repository:

    ./generateGithubTemplates.py            # writes <umbrella>/<Repo>/.github/... for all six
    ./generateGithubTemplates.py <root>     # the same layout under another root (worktrees)

The umbrella's own files are written to ./.github. Pedigree has no AIUP artifacts, so its
template and forms leave that block out. SECURITY.md, the security policy, is written to each
repository's root and is the same text in all six but for the repository it names.
"""
import os
import sys

ROOT = sys.argv[1] if len(sys.argv) > 1 else os.path.dirname(os.path.abspath(__file__))
ALL = ["ElicitSurvey", "Survey", "Admin", "FHHS", "Pedigree", "Author"]
NAMES = {"ElicitSurvey": "ElicitSurvey (umbrella)", "Survey": "Survey", "Admin": "Admin", "FHHS": "FHHS",
         "Pedigree": "Pedigree", "Author": "Author"}

REPOS = {
    "ElicitSurvey": dict(
        base="main", aiup=True, entity_model=False,
        aiup_extra=["`docs/manual/` updated when installation, configuration, branding or verification "
                    "changed, and `docs/manual/check-properties.sh` still passes"],
        checks=["`docker compose config` and `status.sh` still work when `docker-compose.yml` or a script changed",
                "`checkLanguages.sh` still passes when anything about languages changed",
                "`checkBrand.sh` still passes when anything about the brand changed",
                "A change to the census sample was made in its generator, appended at the end, with "
                "`samples/census-household-survey.template.esurvey` regenerated and the twin in "
                "`e2e_multisite_multilingual/` refreshed",
                "The end-to-end suites still compile, and pass when the change is in a journey they drive"],
    ),
    "Survey": dict(
        base="main", aiup=True, aiup_extra=[],
        checks=["Flyway migration added to **both** `db/migration` and `db/migration-v3`, and the brownfield "
                "track verified with `resetDatabase.sh V2` from the umbrella",
                "A reporting (star schema) change keeps `report_<slug>` building from the apply, and FHHS still reads it",
                I18N_MOUNT := "New user-facing text has its key in `translations.properties` and in the umbrella's "
                "`elicit-i18n/<app>/translations_es_419.properties` and `translations_ar.properties` (a branch "
                "of the same name there), a context note, and `i18n/TRANSLATION_REQUEST.md` regenerated",
                "Respondent credential is called the **access code**, never a token"],
    ),
    "Admin": dict(
        base="main", aiup=True,
        aiup_extra=["The administrator's manual under `docs/manual/` updated when a screen changed"],
        checks=["Flyway migration added under `db/migration` (Admin's tables only; the `survey` schema is Survey's)",
                I18N_MOUNT,
                "Respondent credential is called the **access code**, never a token"],
    ),
    "FHHS": dict(
        base="main", aiup=True, aiup_extra=[],
        checks=["Flyway migration added to **both** `db/migration` and `db/migration-v3`",
                "Brownfield verified with `resetDatabase.sh V2` from the umbrella (every FHHS change, not only "
                "migrations)",
                "A change to `family-history-survey.esurvey` verified greenfield (a V2 database cannot take an "
                "update of the definition)",
                "The SFTP XML template still uses `{AccessCode}`; the respondent credential is never called a token"],
    ),
    "Pedigree": dict(
        base="main", aiup=False, aiup_extra=[],
        checks=["`README.md` updated when the API, the input format or the build changed",
                "`ped1.txt` still renders (the CI smoke test posts it to `/svg`)",
                "A change to the `/svg` contract was checked against FHHS, its only caller",
                "A `Dockerfile` change still builds for `linux/amd64` and `linux/arm64` (the release workflow "
                "pushes both)"],
    ),
    "Author": dict(
        base="main", aiup=True,
        aiup_extra=["The author's manual under `docs/manual/` updated when a screen changed"],
        checks=["A change to the `.esurvey` format is mirrored in Survey's importer and in the umbrella's "
                "census sample (its generator and the template it is kept as, "
                "`samples/census-household-survey.template.esurvey`), and the sample test still passes",
                "`scripts/sync-survey-schema.sh` run when Survey's migrations changed, so the schema mirror "
                "is fresh",
                "A new rule, control or token form was added to the golden census survey",
                I18N_MOUNT,
                "A change to the stack, the realm, the `author` database script or an end-to-end suite made "
                "in the umbrella, on a branch of the same name"],
    ),
}


def pr_template(repo):
    r = REPOS[repo]
    base = r["base"]
    lines = [
        "<!--",
        "  One pull request per issue, from a branch named <type>/<issue>-<slug> off %s." % base,
        "  Title: what the change does, in the imperative, without the issue number.",
        "  Tick every line that applies; strike one through (~~like this~~) with a reason when it does not.",
        "  An unticked, unstruck line is a question the reviewer will ask.",
        "-->",
        "",
        "## Issue",
        "",
        "Closes #",
        "",
        "## What changed and why",
        "",
        "<!-- Two to five sentences. Behavior first, implementation second. -->",
        "",
    ]
    if r["aiup"]:
        lines += [
            "## AIUP",
            "",
            "<!-- docs/ is the source of truth; the docs commit comes before the code commit. -->",
            "",
            "- [ ] `docs/requirements.md` updated (IDs: ) or no requirement changed",
            "- [ ] `docs/use_cases.puml` and the use case spec(s) updated (IDs: ) or no behavior changed",
        ]
        if r.get("entity_model", True):
            lines += ["- [ ] `docs/entity_model.md` updated or no entity changed"]
        lines += [
            "- [ ] Tests cite the UC and BR IDs they cover",
        ]
        lines += ["- [ ] " + x for x in r["aiup_extra"]]
        lines += [""]
    lines += ["## Checks", ""]
    lines += ["- [ ] " + x for x in r["checks"]]
    lines += [
        "- [ ] Cross-module change: the tracking issue in `ElicitSoftware/ElicitSurvey` and the sibling PRs are linked above",
        "- [ ] No AI co-author trailer in any commit message",
        "",
    ]
    return "\n".join(lines)


def y(s):
    """Quote a YAML scalar."""
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"') + '"'


def others(repo):
    return [NAMES[x] for x in ALL if x != repo]


def bug_form(repo):
    r = REPOS[repo]
    body = []
    body.append(f"""  - type: textarea
    id: what-happened
    attributes:
      label: What happened
      description: What you did and what {NAMES[repo]} did. Paste exact messages.
    validations:
      required: true
  - type: textarea
    id: expected
    attributes:
      label: What should have happened
      description: {"Cite the use case or business rule that says so (UC-NNN, BR-NNN) when you know it." if r["aiup"] else "Describe the behavior you expected."}
    validations:
      required: true
  - type: textarea
    id: steps
    attributes:
      label: Steps to reproduce
      placeholder: |
        1.
        2.
        3.
    validations:
      required: true
  - type: input
    id: version
    attributes:
      label: Version or commit
      description: Image tag, release, or `git rev-parse --short HEAD`.
    validations:
      required: true""")
    if repo in ("Survey", "Admin", "FHHS", "ElicitSurvey"):
        body.append("""  - type: dropdown
    id: database
    attributes:
      label: Database state
      options:
        - Greenfield (resetDatabase.sh V3)
        - Brownfield (resetDatabase.sh V2, upgraded from a V2 database)
        - An existing development database
        - Not applicable
    validations:
      required: true""")
    if r["aiup"]:
        body.append("""  - type: input
    id: aiup
    attributes:
      label: Affected AIUP artifacts
      description: The FR, UC or BR IDs under docs/ that describe the behavior, or "unknown".
      placeholder: UC-004, BR-012
    validations:
      required: true""")
    body.append("""  - type: textarea
    id: logs
    attributes:
      label: Logs, screenshots, SQL
      description: Anything that helps; this field renders as code.
      render: shell""")
    return f"""name: Bug
description: Something {NAMES[repo]} does that it should not, or fails to do.
labels: ["bug"]
body:
{chr(10).join(body)}
"""


def feature_form(repo):
    r = REPOS[repo]
    body = []
    body.append(f"""  - type: textarea
    id: problem
    attributes:
      label: Problem
      description: Who is blocked or ill-served today, and how. Not the solution yet.
    validations:
      required: true
  - type: textarea
    id: proposal
    attributes:
      label: Proposed behavior
      description: What {NAMES[repo]} should do, from the user's point of view.
    validations:
      required: true""")
    if r["aiup"]:
        body.append("""  - type: input
    id: aiup
    attributes:
      label: Affected AIUP artifacts
      description: The FR and UC IDs under docs/ this changes, or "new" for a new requirement or use case. The docs change lands before the code.
      placeholder: FR-012, UC-004 or new
    validations:
      required: true""")
    opts = "\n".join(f"        - label: {o}" for o in others(repo))
    body.append(f"""  - type: checkboxes
    id: other-repos
    attributes:
      label: Other repositories affected
      description: Tick any other module this touches. More than one repository means a tracking issue in ElicitSoftware/ElicitSurvey with one PR per repository.
      options:
{opts}""")
    body.append("""  - type: textarea
    id: acceptance
    attributes:
      label: Acceptance criteria
      description: How a reviewer will know it is done. These become the use case's postconditions and the tests.
      placeholder: |
        -
        -
  - type: textarea
    id: notes
    attributes:
      label: Notes
      description: Constraints, alternatives considered, links.""")
    return f"""name: Feature or change
description: New behavior, or a change to existing behavior, in {NAMES[repo]}.
labels: ["enhancement"]
body:
{chr(10).join(body)}
"""


def config(repo):
    if repo == "ElicitSurvey":
        link = """  - name: A bug or change in one module
    url: https://github.com/orgs/ElicitSoftware/repositories
    about: Survey, Admin, FHHS, Pedigree and Author each take their own issues. Open the issue there; this repository is for the platform as a whole and for changes that span modules."""
    else:
        link = """  - name: A change that spans more than one module
    url: https://github.com/ElicitSoftware/ElicitSurvey/issues/new/choose
    about: Open the tracking issue in the umbrella repository, then one issue here for this module's part."""
    return f"""blank_issues_enabled: false
contact_links:
{link}
  - name: Report a security vulnerability
    url: https://github.com/ElicitSoftware/{repo}/security/advisories/new
    about: Privately, to the maintainers. Please do not open a public issue for a vulnerability; see SECURITY.md.
"""


def security_policy(repo):
    return f"""# Security Policy

ElicitSurvey sites hold what respondents say about themselves, often about their health. If you have
found a way to read, change or disrupt what a site holds, please tell us privately first.

## Reporting a vulnerability

Report it through GitHub's private vulnerability reporting:
<https://github.com/ElicitSoftware/{repo}/security/advisories/new> (the **Report a vulnerability**
button under this repository's **Security** tab). The report is visible only to you and the
maintainers.

**Please do not open a public issue, pull request or discussion for a vulnerability.**

If you are not sure which ElicitSurvey repository the problem belongs to, report it in
[ElicitSoftware/ElicitSurvey](https://github.com/ElicitSoftware/ElicitSurvey/security/advisories/new), the
platform's umbrella repository, and we will route it.

It helps to include:

- the module and the version, image tag or commit you tested;
- what you did, step by step, and what happened;
- what you think someone could do with it;
- whether the site was the bundled compose stack or an installation of your own.

Never include real respondent data in a report.

## What to expect

- We acknowledge a report within five working days.
- We tell you whether we can reproduce it and what we intend to do, and keep you informed until
  it is resolved. We do not promise a date for a fix.
- We credit you in the release note if you would like that.
- Please give us the chance to release a fix before you publish.

## Supported versions

Security fixes are made in the 3.x line and arrive in its releases. Earlier lines, 2.x included,
are not patched: the remedy for a vulnerability there is the upgrade to 3.x.

## The bundled stack

`docker-compose.yml`, the services bundled with it and the example Keycloak realm in the
umbrella repository exist for development and evaluation. They publish their ports and carry
documented passwords on purpose, and that is not a vulnerability. A real site is installed
against its own database, identity provider and network, as the installation manual's chapter
"Securing the site" describes. A weakness in how the applications themselves behave is always
in scope, whichever stack you found it on.
"""


for repo in ALL:
    top = os.path.join(ROOT, "" if repo == "ElicitSurvey" and len(sys.argv) == 1 else repo)
    gh = os.path.join(top, ".github")
    it = os.path.join(gh, "ISSUE_TEMPLATE")
    os.makedirs(it, exist_ok=True)
    with open(os.path.join(gh, "pull_request_template.md"), "w") as f:
        f.write(pr_template(repo))
    with open(os.path.join(it, "bug.yml"), "w") as f:
        f.write(bug_form(repo))
    with open(os.path.join(it, "feature.yml"), "w") as f:
        f.write(feature_form(repo))
    with open(os.path.join(it, "config.yml"), "w") as f:
        f.write(config(repo))
    with open(os.path.join(top, "SECURITY.md"), "w") as f:
        f.write(security_policy(repo))
    print("wrote", repo)
