#!/usr/bin/env bash
# アプリのプロンプト・パックを手元から GitHub Packages に公開する（GitHub Actions の publish.yml の代わり）。
# main の最新で、作業ツリーに変更がないことを確かめ、タグ prompts-v<版> を打って push し、テストして公開する。
#
#   tools/local-ci/publish-prompts.sh <sanpoguide|cycleguide|tabiguide>
set -euo pipefail

app=${1:?使い方: tools/local-ci/publish-prompts.sh <sanpoguide|cycleguide|tabiguide>}
case "$app" in sanpoguide|cycleguide|tabiguide) ;; *) echo "アプリは sanpoguide・cycleguide・tabiguide のどれか" >&2; exit 2 ;; esac
ROOT=${ROOT:-$(cd "$(dirname "$0")/../../.." && pwd)}
cd "$ROOT/yorisoi-$app"

[ "$(git branch --show-current)" = main ] || { echo "main にいない" >&2; exit 1; }
git pull -q
[ -z "$(git status --short --untracked-files=no)" ] || { echo "作業ツリーに変更がある" >&2; exit 1; }
version=$(grep "^${app}PromptsVersion=" gradle.properties | cut -d= -f2)
tag="prompts-v$version"
if git rev-parse -q --verify "refs/tags/$tag" >/dev/null; then
  [ "$(git rev-parse "$tag^{commit}")" = "$(git rev-parse HEAD)" ] || { echo "$tag はほかのコミットにある。版を上げる" >&2; exit 1; }
else
  git tag "$tag"
fi
git push -q origin "$tag"

export GITHUB_ACTOR=duwenji
GITHUB_TOKEN=$(grep '^gpr.key' "$HOME/.gradle/gradle.properties" | cut -d= -f2-)
export GITHUB_TOKEN
./gradlew :prompts:test :prompts:publish --console=plain -q

url="https://maven.pkg.github.com/duwenji/yorisoi-$app/io/github/duwenji/yorisoi/$app/prompts/$version/prompts-$version.pom"
code=$(curl -s -o /dev/null -w "%{http_code}" -u "duwenji:$GITHUB_TOKEN" "$url")
case "$code" in 200|302) echo "$app のプロンプト $version を公開した（$tag）" ;; *) echo "公開を確かめられない（HTTP $code）" >&2; exit 1 ;; esac
