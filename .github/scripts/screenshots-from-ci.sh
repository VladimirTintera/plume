#!/usr/bin/env bash
# Vezme referenční snímky z artefaktu CI (workflow Build) — snímkové testy porovnávají jen
# s referencemi z Linuxu, viz docs/poznatky/sdilene-ui.md, „Snímkové testy".
#
#   .github/scripts/screenshots-from-ci.sh            # poslední neúspěšný běh aktuální větve
#   .github/scripts/screenshots-from-ci.sh <run-id>   # konkrétní běh
#
# Artefakt nese jen snímky, které se od reference lišily nebo ji neměly; ostatní reference
# zůstanou. Mapy rozdílů (*.diff.png) se nekopírují. Co se změnilo, ukáže `git status` —
# a PROHLÉDNOUT se to musí, než se to commitne: skript přijme cokoli, co CI nakreslilo.
set -euo pipefail

root=$(git rev-parse --show-toplevel)
goldens="$root/client/shared/src/jvmTest/screenshots"
branch=$(git rev-parse --abbrev-ref HEAD)

run=${1:-$(gh run list --workflow Build --branch "$branch" --status failure --limit 1 \
  --json databaseId --jq '.[0].databaseId // empty')}
if [ -z "$run" ]; then
  echo "Na větvi $branch není neúspěšný běh workflow Build." >&2
  exit 1
fi

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
gh run download "$run" --name screenshots --dir "$tmp"

mkdir -p "$goldens"
count=0
for png in "$tmp"/*.png; do
  case "$png" in *.diff.png) continue ;; esac
  cp "$png" "$goldens/"
  count=$((count + 1))
done
echo "Převzato $count snímků z běhu $run do ${goldens#"$root"/}."
