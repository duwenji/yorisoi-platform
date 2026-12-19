#!/usr/bin/env bash
# 非公開のアプリの CI を手元で流し、結果をコミットの印（commit status「local-ci」）として GitHub に付ける。
# GitHub Actions の ci.yml と同じこと（./gradlew test lint assembleRelease）を、PR の先頭のコミットで行う。
#
#   tools/local-ci/check.sh <アプリ> [<PR の番号> | main]
#     アプリ: sanpoguide | cycleguide | tabiguide
#
# 作業ツリーには触れない。一時の worktree（改行は LF のまま）に PR の先頭を出して流し、終わったら消す。
# ログは $TEMP/local-ci-<アプリ>-<コミット>.log に残す。
set -euo pipefail

app=${1:?使い方: tools/local-ci/check.sh <sanpoguide|cycleguide|tabiguide> [<PR の番号>|main]}
target=${2:-main}
case "$app" in sanpoguide|cycleguide|tabiguide) ;; *) echo "アプリは sanpoguide・cycleguide・tabiguide のどれか" >&2; exit 2 ;; esac

ROOT=${ROOT:-$(cd "$(dirname "$0")/../../.." && pwd)}
repo_dir="$ROOT/yorisoi-$app"
gh_repo="duwenji/yorisoi-$app"
[ -d "$repo_dir/.git" ] || { echo "$repo_dir がない" >&2; exit 2; }

cd "$repo_dir"
if [ "$target" = main ]; then
  git fetch -q origin main
  sha=$(git rev-parse origin/main)
else
  sha=$(gh pr view "$target" -R "$gh_repo" --json headRefOid -q .headRefOid)
  git fetch -q origin "pull/$target/head"
fi

tmp=$(mktemp -d)
work="$tmp/yorisoi-$app"
log="${TEMP:-/tmp}/local-ci-$app-${sha:0:7}.log"
cleanup() { git -C "$repo_dir" worktree remove --force "$work" >/dev/null 2>&1 || true; rm -rf "$tmp"; }
trap cleanup EXIT
git -c core.autocrlf=false worktree add -q --detach "$work" "$sha"
# Android SDK の場所だけを渡す（ほかの値は Actions と同じく渡さない）。
if [ -n "${ANDROID_HOME:-}" ]; then
  echo "sdk.dir=$ANDROID_HOME" | sed 's#\\#/#g' > "$work/local.properties"
else
  grep '^sdk.dir=' "$repo_dir/local.properties" > "$work/local.properties"
fi

status() {
  gh api -X POST "repos/$gh_repo/statuses/$sha" -f state="$1" -f context=local-ci -f description="$2" >/dev/null
}
status pending "手元で test lint assembleRelease を流しています"

export GITHUB_ACTOR=duwenji
GITHUB_TOKEN=$(grep '^gpr.key' "$HOME/.gradle/gradle.properties" | cut -d= -f2-)
export GITHUB_TOKEN
# 署名の鍵（keystore.properties）は渡さない。Actions と同じく、署名なしで assembleRelease が通るかを見る。

echo "yorisoi-$app ${sha:0:7}（$target）を流します。ログ: $log"
if (cd "$work" && ./gradlew test lint assembleRelease --console=plain) >"$log" 2>&1; then
  status success "手元で test lint assembleRelease が通った"
  echo "通りました（local-ci: success）"
else
  status failure "手元で test lint assembleRelease が落ちた（ログは手元）"
  tail -30 "$log"
  echo "落ちました（local-ci: failure）。ログ: $log" >&2
  exit 1
fi
