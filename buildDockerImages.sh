#!/bin/bash
#
# Build every ElicitSurvey module image -- and the installation manual -- in parallel.
#
#   ./buildDockerImages.sh            build all modules, the database and Keycloak images and the manual
#   ./buildDockerImages.sh Admin FHHS build only the named targets
#   ./buildDockerImages.sh Manual     check and build only the installation manual
#
# Each module's buildDockerImage.sh runs in the background with its output in
# build-logs/<Module>.log. The script waits for all of them, prints a summary, and
# exits non-zero if any build failed. Ctrl-C (or SIGTERM) stops every module build
# that is still running before the script exits; without that, Bash leaves the
# background builds -- and their Maven, surefire and docker children -- running as
# orphans, still holding target/ and the test ports, while the lock is released.
#
# Nothing forces an order: no image is built FROM another, no pom depends on
# another module's artifact, each module has its own target/ and node_modules/,
# and the Quarkus test ports are distinct (Survey 8089, Admin 8090, FHHS 8091,
# Author 8092). The only shared resource is ~/.m2, which Maven 3.9 handles
# concurrently; on a cold cache a rare download collision is fixed by rerunning.
#
# A module running in dev mode is not compatible with building it: dev mode holds
# target/ and the compiled classes, and Survey's test data points its post-survey
# action and report URLs at localhost:8080, so a dev-mode Survey on that port stalls
# Survey's test suite: dev mode parks incoming requests while it restarts, and each
# such call waits out the Survey clients' 60-second answer timeout before it fails.
# The port check below warns about both cases before anything starts.
#
# Manual is not a module and produces no image: it is the installation manual
# (umbrella UC-002), typeset from docs/manual/ by a TeX Live container into
# docs/manual/elicit-installation-manual.pdf. Unlike the administrator's manual --
# which Admin's own buildDockerImage.sh packages into the image it is about to
# build, typeset once and reused until BUILD_MANUAL=1 asks for a fresh one, with
# Admin's release workflow typesetting it anew for every published image -- this
# PDF is a release artifact of the umbrella repo, read before there is an ElicitSurvey
# site to serve it from. It belongs in this run anyway:
# it stamps the version Survey and Admin agree on, so it is only truthful
# when built from the same tree as the images. It contends with nothing the module
# builds use (no Maven, no target/, no test port), and finishes in well under a
# minute. It is gated: docs/manual/check-properties.sh checks the manual's configuration
# reference against the modules' @ConfigProperty declarations and application.properties
# first, and a drifted reference fails the target without typesetting anything.
# SKIP_MANUAL=1 skips the manual; so does naming targets without it. SKIP_PROPERTY_CHECK=1
# typesets without the gate.
#
# checkLanguages.sh runs first, before any target: it checks that the Survey, Admin and Author
# images will carry English only, that the curated translations in elicit-i18n/ give all three the
# same set of languages, and that Author publishes content in exactly that set. A failure stops
# the run without building anything. Author's own buildDockerImage.sh runs this same script, so
# the run below sets SKIP_LANGUAGE_CHECK=1 for it rather than checking twice.
#
# checkBrand.sh runs next: the default brand each of Survey, Admin and Author embeds is the same
# files as elicit-brand/, and docs/manual/elicit-brand.sty carries the same palette.
#
# checkLicense.sh runs third: every repository names Elicit Software LLC as copyright holder, in
# its LICENSE file, its header plugin and every file header.
#
# checkReservedPaths.sh runs fourth: the first path segments no survey may take are the same list
# in Survey's V027, Admin's import and Author's validation.
#
# Keycloak is not a module either: it is elicitsoftware/elicit_keycloak, the development and
# evaluation identity provider with keycloak/esurvey-realm.json built in, which
# docker-compose.yml runs. keycloak/buildDockerImage.sh builds it as `latest` and smoke-tests
# it, so a change to the realm reaches the local stack the way a module change does.
#
# elicit_db is the database image: elicit_db/ is the clone of ElicitSoftware/PostgreSQL, and its
# buildDockerImage.sh builds elicitsoftware/elicit_db:latest from the role and schema scripts.
# docker-compose.yml runs it with RELEASE_TAG=latest, like the module builds. The `latest` on
# Docker Hub predates 1.0.0, so this build must exist before the stack first starts at that tag.
#
# PREMM5 is not cloned by cloneAllProjects.sh and is commented out of
# docker-compose.yml; add it to MODULES if you restore that module.

set -u
cd "$(dirname "$0")"

ALL_MODULES=(Survey FHHS Pedigree Admin Author elicit_db Keycloak Manual)
if [ $# -gt 0 ]; then MODULES=("$@"); else MODULES=("${ALL_MODULES[@]}"); fi
LOG_DIR=build-logs

# Where each target builds, and the scripts it runs there in order -- the first one that
# fails fails the target. Manual runs check-properties.sh before build-manual.sh: a manual
# whose configuration reference has drifted from the code is worse than no manual, and the
# check is the gate for that (NFR-004, NFR-005). SKIP_PROPERTY_CHECK=1 typesets anyway.
build_dir() { case "$1" in Manual) echo docs/manual ;; Keycloak) echo keycloak ;; *) echo "$1" ;; esac; }
build_scripts() {
    case "$1" in
        Manual)
            [ "${SKIP_PROPERTY_CHECK:-0}" = 1 ] || echo check-properties.sh
            echo build-manual.sh ;;
        *)  echo buildDockerImage.sh ;;
    esac
}

for m in "${MODULES[@]}"; do
    for script in $(build_scripts "$m"); do
        if [ ! -x "$(build_dir "$m")/$script" ]; then
            echo "No executable $(build_dir "$m")/$script" >&2
            exit 2
        fi
    done
done

# Anything listening on a module's dev-mode port (8080-8084) or Quarkus test port
# (8089-8092) is almost always a dev-mode instance, and the tests will either hang
# on it or fail to bind. Warn, naming the process, but leave the decision to the user.
# A run that builds only the manual runs no tests and binds nothing, so it says nothing.
building_a_module=
for m in "${MODULES[@]}"; do case "$m" in Manual|Keycloak|elicit_db) ;; *) building_a_module=1 ;; esac; done
if [ -n "$building_a_module" ] && command -v lsof >/dev/null 2>&1; then
    for port in 8080 8081 8082 8083 8084 8089 8090 8091 8092; do
        pids=$(lsof -nP -iTCP:"$port" -sTCP:LISTEN -t 2>/dev/null | sort -u | tr '\n' ' ')
        [ -n "$pids" ] || continue
        case $port in
            8080) why="Survey's tests call localhost:8080 and will stall on a dev-mode Survey" ;;
            808[1-4]) why="looks like a dev-mode instance; stop it before building that module" ;;
            *) why="a Quarkus test port; that module's tests cannot bind it" ;;
        esac
        echo "WARNING: port $port is in use by pid ${pids% }; $why" >&2
    done
fi

# The images must carry English only, and the curated translations must give Survey, Admin and
# Author the same languages; both failures are silent at runtime. Checked before anything is built,
# unconditionally, because it reads files and starts no JVM. A run that builds only the manual
# still gets it: the manual documents these settings.
if ! ./checkLanguages.sh; then
    echo "Refusing to build: the language check failed (see above)." >&2
    exit 1
fi

# The default brand is one brand (NFR-015): the copy each of Survey, Admin and Author embeds is
# elicit-brand/, and the manuals' style package carries its palette. A copy that drifted would show
# one logo with a brand mounted and another without; nothing at runtime notices. Checked like the
# languages, before anything is built.
if ! ./checkBrand.sh; then
    echo "Refusing to build: the brand check failed (see above)." >&2
    exit 1
fi

# Every repository names the same copyright holder and license (C-014), and the University is
# credited in the LICENSE files only. Seven repositories state it in five kinds of place; a
# pasted header or an edited LICENSE would ship unnoticed.
if ! ./checkLicense.sh; then
    echo "Refusing to build: the license check failed (see above)." >&2
    exit 1
fi

# The path segments reserved for Survey's own pages are written in Survey, Admin and Author
# (#261). A list that drifted lets Author publish a path Admin refuses, or Admin accept one
# Survey serves itself; each module's suite would still pass.
if ! ./checkReservedPaths.sh; then
    echo "Refusing to build: the reserved path check failed (see above)." >&2
    exit 1
fi

mkdir -p "$LOG_DIR"

# Two runs at once would run `mvn clean` under each other, collide on the test
# ports and overwrite each other's logs, so refuse to start while another run holds
# the lock. A stale lock (its PID no longer alive) is taken over.
LOCK_DIR="$LOG_DIR/.lock"
if ! mkdir "$LOCK_DIR" 2>/dev/null; then
    other=$(cat "$LOCK_DIR/pid" 2>/dev/null)
    if [ -n "$other" ] && kill -0 "$other" 2>/dev/null; then
        echo "Another buildDockerImages.sh (pid $other) is still running; wait for it to finish." >&2
        exit 3
    fi
    rm -rf "$LOCK_DIR" && mkdir "$LOCK_DIR"
fi
echo $$ > "$LOCK_DIR/pid"
trap 'rm -rf "$LOCK_DIR"' EXIT

for m in "${MODULES[@]}"; do rm -f "$LOG_DIR/$m.log" "$LOG_DIR/$m.status"; done

# Every process below $1, deepest last. Used to stop a module build together with
# its Maven wrapper, the surefire JVM and any docker build it has started.
descendants() {
    local child
    for child in $(pgrep -P "$1" 2>/dev/null); do
        echo "$child"
        descendants "$child"
    done
}

pids=()
on_interrupt() {
    trap '' INT TERM
    echo
    echo "Interrupted; stopping the module builds still running..." >&2
    for p in "${pids[@]}"; do
        # shellcheck disable=SC2046
        kill -TERM "$p" $(descendants "$p") 2>/dev/null
    done
    wait
    for m in "${MODULES[@]}"; do
        [ -f "$LOG_DIR/$m.status" ] || echo "  $m stopped (see $LOG_DIR/$m.log)" >&2
    done
    exit 130
}
trap on_interrupt INT TERM

echo "Building ${MODULES[*]} in parallel; logs in $LOG_DIR/"
START=$(date +%s)
for m in "${MODULES[@]}"; do
    (
        t0=$(date +%s)
        (cd "$(build_dir "$m")" && export SKIP_LANGUAGE_CHECK=1 && for script in $(build_scripts "$m"); do "./$script" || exit $?; done)
        rc=$?
        echo "$rc $(( $(date +%s) - t0 ))" > "$LOG_DIR/$m.status"
    ) > "$LOG_DIR/$m.log" 2>&1 &
    pids+=($!)
done

# Report each build as it finishes, in the order they actually finish. A build whose
# subshell died without writing its status (killed from outside) is reported as
# failed rather than waited on forever.
reported=()
remaining=${#MODULES[@]}
while [ "$remaining" -gt 0 ]; do
    sleep 5
    for i in "${!MODULES[@]}"; do
        [ -z "${reported[$i]:-}" ] || continue
        m=${MODULES[$i]}
        if [ ! -f "$LOG_DIR/$m.status" ]; then
            kill -0 "${pids[$i]}" 2>/dev/null && continue
            sleep 1  # let a subshell that has just exited finish writing its status
            [ -f "$LOG_DIR/$m.status" ] || echo "137 $(( $(date +%s) - START ))" > "$LOG_DIR/$m.status"
        fi
        read -r rc secs < "$LOG_DIR/$m.status"
        if [ "$rc" -eq 0 ]; then
            printf '  %-9s ok      %2dm%02ds\n' "$m" $((secs / 60)) $((secs % 60))
        else
            printf '  %-9s FAILED  %2dm%02ds  (exit %s, see %s/%s.log)\n' "$m" $((secs / 60)) $((secs % 60)) "$rc" "$LOG_DIR" "$m"
        fi
        reported[$i]=1
        remaining=$((remaining - 1))
    done
done
wait

TOTAL=$(( $(date +%s) - START ))
failed=()
for m in "${MODULES[@]}"; do
    read -r rc _ < "$LOG_DIR/$m.status"
    [ "$rc" -eq 0 ] || failed+=("$m")
done

echo
if [ ${#failed[@]} -eq 0 ]; then
    printf 'All %d builds finished in %dm%02ds\n' "${#MODULES[@]}" $((TOTAL / 60)) $((TOTAL % 60))
    exit 0
fi

printf 'FAILED: %s (%dm%02ds)\n' "${failed[*]}" $((TOTAL / 60)) $((TOTAL % 60))
for m in "${failed[@]}"; do
    echo
    echo "--- $LOG_DIR/$m.log (errors and last lines) ---"
    grep -n 'ERROR\|FAILURE\|<<< FAIL\|Tests run:.*Failures: [1-9]\|Tests run:.*Errors: [1-9]\|LaTeX Error\|^[0-9]*:! ' "$LOG_DIR/$m.log" | head -20
    tail -n 15 "$LOG_DIR/$m.log"
done
exit 1
