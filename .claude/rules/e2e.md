---
paths:
  - "e2e-tests/**"
  - "e2e_multisite/**"
  - "e2e_multisite_multilingual/**"
---

# End-to-end suites

`e2e-tests/`, `e2e_multisite/` and `e2e_multisite_multilingual/` are standalone Maven
projects (no parent pom) holding the platform's Playwright tests. They drive Author, Admin
and Survey together, and the two multi-site suites compile the page objects out of
`e2e-tests/src/test/java` by relative path, so the three stay siblings.

- They run through `mvn`, not the Quarkus Dev MCP tools: `mvn -DskipTests=false test` against
  a stack that is already running (`skipTests` defaults to true). The two multi-site suites wrap
  that in a `run.sh`; `e2e-tests/` is run with the command itself.
- They need the images first (`./buildDockerImages.sh`, Author included).
- `e2e-tests/` runs against this directory's `docker-compose.yml`. The multi-site suites
  bring up stacks of their own (`up.sh`/`down.sh`) on the same host ports, so only one of
  the three stacks runs at a time.

Build a survey's address with `LoginPage.addressOf(surveyName, accessCode)`: every survey has a
path (see the `elicit-survey-model` skill).

The multi-site suites still bind-mount their data directories, so the Docker Desktop for Mac
VirtioFS glitch (docker/for-mac#7415, `data directory ... has wrong ownership` on a first
start) can still show there; their `up.sh` wipes and retries once. The umbrella stack's named
volume does not have it.

