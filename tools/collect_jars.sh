#!/usr/bin/env bash
# Fetches every jar of the release that GitHub built and tested, into a folder:
#     tools/collect_jars.sh <folder>
# For each jar in release/manifest.json it looks at the results branch of the jar's mc/<version> branch
# (ci-out/mc-<version>, or ci-out/mc-<version>-fabric) and takes the jar only if those results are for the
# branch's newest commit, the self-test passed and the scripted client run finished. Prints what is missing.
# Needs git and python3; nothing is uploaded anywhere.
set -uo pipefail
out="${1:?usage: collect_jars.sh <folder>}"
root="$(cd "$(dirname "$0")/.." && pwd)"
mkdir -p "$out"
cd "$root"
python3 - "$root/release/manifest.json" <<'P' > "$out/.jars.txt"
import json, sys
for j in json.load(open(sys.argv[1]))['jars']:
    print(j['file'], j['branch'], j['loader'])
P
missing=0
while read -r file branch loader; do
  res="ci-out/${branch//\//-}"; [ "$loader" = "fabric" ] && res="$res-fabric"
  git fetch -q origin "+refs/heads/$branch:refs/remotes/origin/$branch" "+refs/heads/$res:refs/remotes/origin/$res" 2>/dev/null || { echo "MISSING $file: no results branch $res"; missing=$((missing+1)); continue; }
  head="$(git rev-parse "origin/$branch")"
  run="$(git show "origin/$res:run.txt" 2>/dev/null)"
  case "$run" in *"$head"*) ;; *) echo "MISSING $file: the results on $res are not for the newest commit of $branch"; missing=$((missing+1)); continue;; esac
  if ! git show "origin/$res:selftest.txt" 2>/dev/null | grep -q "^RESULT PASS"; then echo "MISSING $file: self-test did not pass"; missing=$((missing+1)); continue; fi
  if ! git cat-file -e "origin/$res:demo-done.txt" 2>/dev/null; then echo "MISSING $file: the scripted client run did not finish"; missing=$((missing+1)); continue; fi
  if ! git cat-file -e "origin/$res:jar/$file" 2>/dev/null; then echo "MISSING $file: not on $res"; missing=$((missing+1)); continue; fi
  git show "origin/$res:jar/$file" > "$out/$file"
  echo "ok      $file  ($(git show "origin/$res:selftest.txt" | grep -c '^PASS') checks passed)"
done < "$out/.jars.txt"
rm -f "$out/.jars.txt"
cp "$root/release/UPLOAD-LIST.md" "$root/release/manifest.json" "$root/CHANGELOG.md" "$out/"
echo "$(ls "$out"/*.jar 2>/dev/null | wc -l) jars in $out; missing: $missing"
[ "$missing" -eq 0 ]
