# ElicitSurvey Platform — Vision (Umbrella)

This is the vision document for the **umbrella repository**: ElicitSurvey considered as
one deployable platform rather than as four independent modules. Each module
(`Survey/`, `Admin/`, `FHHS/`, `Pedigree/`) carries its own `docs/vision.md`
for its own behavior. This document covers only what is true of the platform
*as a whole*, and only the concerns no single module owns.

## The problem

ElicitSurvey ships as separate module images that share one PostgreSQL database, one
identity provider and one brand directory. Nothing
in any module's repository describes that whole. An operator standing up a site
today has to reconstruct it from `docker-compose.yml`, from
`DeploymentScript.md`, from two implementation guides written for developers,
and from two `application.properties` files totaling some 590 lines in which
the ElicitSurvey-specific settings are interleaved with Quarkus defaults.

The consequences are concrete and have all been observed:

- The start order matters (Survey creates the shared `survey` schema; Admin and
  FHHS migrate on top of it) and is recorded only in a compose comment and a
  prose paragraph.
- Database roles and schemas are created by the `elicitsoftware/elicit_db`
  image's init scripts. `DeploymentScript.md` points a non-Docker installer at a
  `postgresql/init_scripts` directory that no longer exists.
- Which settings an operator is *expected* to change, and which are internal
  defaults that happen to be in the same file, is nowhere stated.
- Branding and translations are both externally mounted directories with a
  defined layout and a defined fallback order, documented in guides whose
  audience is the developer implementing them, not the operator mounting them.

## The product

**The ElicitSurvey Installation Manual** — a printable, versioned PDF that takes an
operator from an empty machine to a running, verified ElicitSurvey site, and is the
single reference for every setting that site is configured with.

It is typeset from LaTeX in the ElicitSurvey default brand, matching the author's
manual, and built by a script in this repository so that it can be stamped
with a platform version and a build date and reproduced exactly.

## Scope

**In scope** — provisioning a deployment:

- The platform topology: which modules exist, what each one needs, what they
  share, and in what order they may be started.
- The PostgreSQL cluster: roles, schemas, the `survey` database, and the
  grants the migrations assume.
- The identity provider: the OIDC clients and the roles the applications check.
- Both installation paths: Docker Compose, and module-by-module under the site's own
  container platform. ElicitSurvey is released as container images only.
- The configuration reference for Survey and Admin: every ElicitSurvey-specific
  setting with its default, and the Quarkus settings the images actually set,
  with a pointer to `quarkus.io` for the rest.
- External branding: the directory layout, the fallback rules, and how to mount
  one.
- Translations: the directory layout, the resolution order, and how a deployment
  adds, replaces or removes a language.
- Verifying the result, and where to go when it is wrong.

**Out of scope** — operating a deployment once it runs:

- Running the console day to day (Admin's administrator's manual, Admin UC-029).
- Building a survey (the author's manual, which ships with the authoring
  tool).
- Installing the authoring tool. Not every site authors surveys, so Author has
  an installation manual of its own in its repository; this one names it.
- FHHS and Pedigree configuration beyond what Survey and Admin need in order
  to reach them. FHHS is specific to one survey and carries its own deployment
  documentation.
- Kubernetes, cloud load balancers, TLS termination and backup policy: site
  infrastructure, not ElicitSurvey configuration.
- Upgrade procedures, which stay in `DeploymentScript.md`; the manual points at
  them rather than duplicating them, because they are release-specific and this
  manual is not.

## Audience

The **deployment operator**: someone comfortable with PostgreSQL, a container
runtime, and an OIDC provider, who has not seen ElicitSurvey
before. Not a developer of it, and not a survey administrator.

## What success looks like

An operator who has the PDF, the module images and a database server can bring
up a working site without reading any module's source, and can answer "what is
this setting and what happens if I change it?" for every setting their site sets.
