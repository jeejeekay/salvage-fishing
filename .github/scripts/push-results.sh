#!/usr/bin/env bash
# Pushes $OUT (logs, self-test report, pictures) to the branch ci-out/<branch>, replacing what was there.
set -e
cd "$OUT"
echo "commit $GITHUB_SHA  branch $GITHUB_REF_NAME  run $GITHUB_RUN_ID  $(date -u +%FT%TZ)" > run.txt
git init -q
git checkout -q -b out
git add -A
git -c user.name="github-actions" -c user.email="github-actions@users.noreply.github.com" commit -qm "Build results for $GITHUB_REF_NAME ($GITHUB_SHA)"
git push -q -f "https://x-access-token:${GITHUB_TOKEN}@github.com/${GITHUB_REPOSITORY}.git" "out:refs/heads/ci-out/${GITHUB_REF_NAME//\//-}"
echo "pushed to ci-out/${GITHUB_REF_NAME//\//-}"
