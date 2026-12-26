#!/usr/bin/env bash
# Brings Limusic's newest release into xrnzic.
#
#   scripts/xrnzic/upstream.sh           merge it on a branch of its own, push, open a pull request
#   scripts/xrnzic/upstream.sh --check   only say what is new and whether it would merge cleanly
#   scripts/xrnzic/upstream.sh --notice  the same, as an issue on GitHub (the daily workflow)
#
# The merge happens in a worktree beside the checkout, so nothing here changes. When both sides
# changed the same lines it stops there and says where: fix them, commit, and run it again.
set -euo pipefail
cd "$(dirname "$0")/../.."
. scripts/xrnzic/repo.conf   # REPO, UPSTREAM, TAGS, VERSION_FILE
MODE="${1:-merge}"

git remote get-url upstream >/dev/null 2>&1 || git remote add upstream "$UPSTREAM"
git fetch --quiet --tags upstream
git fetch --quiet origin xrnzic
BASE=origin/xrnzic

# The newest release: a stable one when there is any, else the newest beta. `~` sorts a beta before
# its own release.
newest() { sed -E "s/^(native-)?v//; s/-/~/" | sort -V | tail -n 1 | sed 's/~/-/'; }
tags="$(git tag -l | grep -E "$TAGS")"
version="$(printf '%s\n' "$tags" | grep -vE '[0-9]-' | newest || true)"
[ -n "$version" ] || version="$(printf '%s\n' "$tags" | newest)"
tag="$(printf '%s\n' "$tags" | grep -xE "(native-)?v${version//./\\.}" | head -n 1)"

if git merge-base --is-ancestor "$tag" "$BASE"; then
  echo "Up to date: xrnzic already has Limusic $version."
  exit 0
fi
count="$(git rev-list --count --no-merges "$BASE..$tag")"
if out="$(git merge-tree --write-tree --name-only --no-messages "$BASE" "$tag")"; then
  how="It merges cleanly."
else
  how="Both sides changed these files, so it needs a hand:"$'\n'"$(printf '%s\n' "$out" | tail -n +2 | sed 's/^/- /')"
fi
echo "Limusic $version is new ($count changes). $how"
[ "$MODE" != --check ] || exit 0

if [ "$MODE" = --notice ]; then
  title="Limusic $version is out"
  [ -z "$(gh issue list --repo "$REPO" --state all --search "\"$title\" in:title" --json number --jq '.[].number')" ] || exit 0
  gh issue create --repo "$REPO" --title "$title" \
    --body "$(printf '%s changes since the one in xrnzic. %s\n\nRun `scripts/xrnzic/upstream.sh` to merge it.' "$count" "$how")"
  exit 0
fi

branch="limusic-$version"
tree="$(cd .. && pwd)/.wt/$(basename "$PWD")-$branch"
if [ ! -d "$tree" ]; then
  git worktree add --quiet -b "$branch" "$tree" "$BASE"
  cd "$tree"
  git merge --quiet --no-ff -m "Merge Limusic $version" "$tag" || {
    echo; echo "Fix the files above in $tree, commit, then run this again."; exit 1; }
else
  cd "$tree"
fi
[ -z "$(git status --porcelain --untracked-files=no)" ] || { echo "Uncommitted changes in $tree: finish the merge there first."; exit 1; }
git merge-base --is-ancestor "$tag" HEAD || { echo "$tree does not hold Limusic $version."; exit 1; }

# xrnzic's own version grows, or no installed copy would be offered the update.
now="$(sed -nE "$VERSION_READ" "$VERSION_FILE" | head -n 1)"
if [ "$now" = "$(git show "$BASE:$VERSION_FILE" | sed -nE "$VERSION_READ" | head -n 1)" ]; then
  next="${now%.*}.$((${now##*.} + 1))"
  sed -i "s/$VERSION_KEY$now/$VERSION_KEY$next/" "$VERSION_FILE"
  git commit --quiet -m "Version $next" -- "$VERSION_FILE"
fi
git push --quiet -u origin "$branch"
gh pr view "$branch" --repo "$REPO" --json url --jq .url 2>/dev/null ||
  gh pr create --repo "$REPO" --base xrnzic --head "$branch" --title "Limusic $version" \
    --body "Brings in Limusic $version ($count changes)."
