#!/bin/bash
#
# Checks that the reserved survey path segments are the same list everywhere it is written
# (umbrella #261, following #246).
#
# Every survey is reached at /<path> on Survey (Survey UC-001 BR-022). A path may not be a first
# segment Survey serves itself (BR-023): /section, /report, /api, /q and the rest. That list is
# written in three modules, and nothing at runtime compares them:
#
#   Survey  V027__Survey_Url_Path.sql   the paths existing surveys get at the upgrade, on both
#                                       migration tracks (db/migration and db/migration-v3)
#   Admin   SurveyDefinitionFileFields  what the import and the update refuse or slug around
#   Author  UrlPaths                    what an author may type and what a survey name slugs to
#
# Each module tests its own list. A segment added to one and not the others passes every suite:
# Author would publish a path Admin refuses, or Admin would accept a path that Survey serves as
# one of its own pages, so the survey could never be reached. Checked here:
#
#   1. The four lists (Survey's two tracks, Admin, Author) are the same set.
#   2. Every page Survey routes at a fixed first segment (@Route("section") and so on) is in the
#      list. This is the half of "Survey serves it" that can be read from the source.
#
# Not checked: the first segments Survey serves without a Vaadin route (/api, /brand, /q,
# /VAADIN and the static resource folders). They come from REST resources, Quarkus and Vaadin
# itself, and no one place in the source lists them.
#
# Run from the umbrella root; buildDockerImages.sh runs it before any image is built. It reads
# files and starts no JVM.
set -uo pipefail
cd "$(dirname "$0")"

SURVEY_SQL=(Survey/src/main/resources/db/migration/V027__Survey_Url_Path.sql
            Survey/src/main/resources/db/migration-v3/V027__Survey_Url_Path.sql)
ADMIN_JAVA=Admin/src/main/java/com/elicitsoftware/service/SurveyDefinitionFileFields.java
AUTHOR_JAVA=Author/src/main/java/com/elicitsoftware/author/survey/UrlPaths.java
SURVEY_ROUTES=Survey/src/main/java
status=0

fail() {
    echo "ERROR: $1" >&2
    shift
    local line
    for line in "$@"; do
        echo "       $line" >&2
    done
    status=1
}

# file, the text that opens the list, the quote character -> the quoted words from there to the
# first closing parenthesis, one per line, sorted. Empty when the opening text is not found.
list_in() {
    local file=$1 opening=$2 quote=$3
    awk -v opening="$opening" '
        !found { at = index($0, opening); if (!at) next; found = 1; $0 = substr($0, at + length(opening)) }
        { close_at = index($0, ")"); if (close_at) { print substr($0, 1, close_at - 1); exit } print }
    ' "$file" | grep -oE "$quote[^$quote]*$quote" | tr -d "$quote" | sort -u
}

# name, file, list: records the list under the name, or fails when the file or the list is gone.
names=()
lists=()
record() {
    local name=$1 file=$2 list=$3
    if [ ! -f "$file" ]; then
        fail "$file is missing, so $name's reserved segments cannot be read." \
             "Clone the module (cloneAllProjects.sh), or update this script if the file moved."
        return
    fi
    if [ -z "$list" ]; then
        fail "No reserved segments found in $file." \
             "The list was moved or rewritten: update this script to read it where it is now."
        return
    fi
    names+=("$name")
    lists+=("$list")
}

record "Survey (db/migration)" "${SURVEY_SQL[0]}" \
       "$([ -f "${SURVEY_SQL[0]}" ] && list_in "${SURVEY_SQL[0]}" "candidate IN (" "'")"
record "Survey (db/migration-v3)" "${SURVEY_SQL[1]}" \
       "$([ -f "${SURVEY_SQL[1]}" ] && list_in "${SURVEY_SQL[1]}" "candidate IN (" "'")"
record "Admin" "$ADMIN_JAVA" \
       "$([ -f "$ADMIN_JAVA" ] && list_in "$ADMIN_JAVA" "RESERVED_URL_PATHS = java.util.Set.of(" '"')"
record "Author" "$AUTHOR_JAVA" \
       "$([ -f "$AUTHOR_JAVA" ] && list_in "$AUTHOR_JAVA" "RESERVED = Set.of(" '"')"

# 1. One list. Each is compared with the first that could be read.
if [ "${#lists[@]}" -gt 0 ]; then
    for i in "${!lists[@]}"; do
        [ "$i" -eq 0 ] && continue
        only_first=$(comm -23 <(printf '%s\n' "${lists[0]}") <(printf '%s\n' "${lists[$i]}") | paste -sd' ' -)
        only_this=$(comm -13 <(printf '%s\n' "${lists[0]}") <(printf '%s\n' "${lists[$i]}") | paste -sd' ' -)
        if [ -n "$only_first$only_this" ]; then
            fail "The reserved survey path segments differ between ${names[0]} and ${names[$i]}." \
                 "only in ${names[0]}: ${only_first:-(none)}" \
                 "only in ${names[$i]}: ${only_this:-(none)}" \
                 "Make the list the same in Survey's V027 (both tracks), Admin's" \
                 "SurveyDefinitionFileFields and Author's UrlPaths."
        fi
    done
fi

# 2. Survey's own pages. A route whose whole value is one fixed segment is a page at /<segment>.
if [ -d "$SURVEY_ROUTES" ] && [ "${#lists[@]}" -gt 0 ]; then
    routes=$(grep -rhoE '@Route\((value = )?"[A-Za-z0-9_-]+"' "$SURVEY_ROUTES" \
             | grep -oE '"[^"]+"' | tr -d '"' | tr '[:upper:]' '[:lower:]' | sort -u)
    if [ -z "$routes" ]; then
        fail "No @Route with a fixed path found under $SURVEY_ROUTES." \
             "Survey's pages moved or are declared another way: update this script."
    else
        unreserved=$(comm -23 <(printf '%s\n' "$routes") <(printf '%s\n' "${lists[0]}") | paste -sd' ' -)
        [ -z "$unreserved" ] || fail "Survey routes pages at segments that are not reserved: $unreserved" \
            "A survey given one of these as its path could not be reached." \
            "Add them to the list in all three modules (a new Survey migration for existing sites)."
    fi
fi

if [ "$status" -eq 0 ]; then
    count=$(printf '%s\n' "${lists[0]}" | wc -l | tr -d ' ')
    echo "Survey (both tracks), Admin and Author reserve the same $count path segments, Survey's own pages among them"
fi
exit "$status"
