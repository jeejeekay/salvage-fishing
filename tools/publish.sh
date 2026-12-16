#!/usr/bin/env bash
# Generates one Minecraft version and commits the result to a branch of this repository, then pushes it.
#   tools/publish.sh <version> <branch> "<commit message>" [--probe <file>]
# Set COMMIT_TRAILER to add attribution lines to the commit message.
# The branch's files are replaced by the generated ones (one new commit on top of the branch; a new branch
# starts from "main"). Nothing is pushed when the generated files are the same as the branch's.
set -euo pipefail
version="$1"; branch="$2"; message="$3"; shift 3
root="$(cd "$(dirname "$0")/.." && pwd)"
out="$(mktemp -d)/tree"
python3 "$root/tools/gen.py" "$version" "$out" "$@"
cd "$root"
git fetch -q origin "+refs/heads/$branch:refs/remotes/origin/$branch" 2>/dev/null || true
if git rev-parse -q --verify "refs/remotes/origin/$branch" >/dev/null; then parent="$(git rev-parse "refs/remotes/origin/$branch")"; else parent="$(git rev-parse origin/main)"; fi
export GIT_INDEX_FILE="$(mktemp -u)"
git --work-tree="$out" add -A .
tree="$(git write-tree)"
rm -f "$GIT_INDEX_FILE"; unset GIT_INDEX_FILE
if [ "$tree" = "$(git rev-parse "$parent^{tree}")" ]; then echo "$branch: nothing changed"; exit 0; fi
commit="$(printf '%s\n\n%s\n' "$message" "${COMMIT_TRAILER:-}" | git -c user.name="IGoByJake" -c user.email="jeejeekay@users.noreply.github.com" commit-tree "$tree" -p "$parent")"
git -c push.negotiate=true push -q origin "$commit:refs/heads/$branch"
echo "$branch -> $commit"
