#!/usr/bin/env bash
# リリースの前に、残っている課題を集めて Markdown で出す（docs/operations/release.md の段 1）。
# 何も変えない（git fetch・cdk diff・Play の status は読むだけ）。
#
#   tools/release/audit.sh            # git・版・プロンプト・Play
#   tools/release/audit.sh --aws      # 本番の 4 スタックの cdk diff も（数分かかる。aws sso login が要る）
#
# リポジトリは、このリポジトリと同じフォルダに並んでいるものとする（ROOT で変えられる）。
set -u

# Git Bash では Windows の形（C:/...）にしておく。git・node・cdk のどれにもそのまま渡せる
winpath() { if command -v cygpath >/dev/null; then cygpath -m "$1"; else echo "$1"; fi; }
here=$(cd "$(dirname "$0")/../.." && pwd)
ROOT=$(winpath "${ROOT:-$(dirname "$here")}")
AWS_CHECK=false
[ "${1:-}" = "--aws" ] && AWS_CHECK=true
REPOS="platform console sanpoguide cycleguide tabiguide channels tutorial"
APPS="sanpoguide cycleguide tabiguide"
PROD_ROOT_PUBLIC_KEY=r1ZnI6eYWnfshJVHCjMaqKC5b36tDlEz88IK-BG0lnk   # console deploy.md の本番の表
export PLAY_SERVICE_ACCOUNT=${PLAY_SERVICE_ACCOUNT:-$(winpath "$HOME")/.yorisoi-sanpoguide/play-service-account.json}
export AWS_PROFILE=${AWS_PROFILE:-sanpo-dev}

repo() { echo "$ROOT/yorisoi-$1"; }
remote_tags() { git -C "$(repo "$1")" ls-remote --tags origin 2>/dev/null | sed 's#.*refs/tags/##; s#\^{}##' | sort -u; }

echo "# リリース前の点検（$(date '+%Y-%m-%d %H:%M')）"
echo

echo "## 1. リポジトリ"
echo
echo "| リポジトリ | ブランチ | 手元の変更 | origin/main との差 | 開いている PR |"
echo "|---|---|---|---|---|"
for r in $REPOS; do
  d=$(repo "$r"); [ -d "$d/.git" ] || { echo "| $r | （ない） | | | |"; continue; }
  git -C "$d" fetch -q origin 2>/dev/null
  br=$(git -C "$d" branch --show-current)
  dirty=$(git -C "$d" status --porcelain | wc -l | tr -d ' ')
  ab=$(git -C "$d" rev-list --left-right --count HEAD...origin/main 2>/dev/null | awk '{print "先 "$1" / 遅れ "$2}')
  prs=$(gh pr list -R "duwenji/yorisoi-$r" --state open --json number -q '[.[].number|"#"+tostring]|join(" ")' 2>/dev/null)
  echo "| $r | $br | $dirty | $ab | ${prs:-なし} |"
done
echo

echo "## 2. ライブラリ（yorisoi）の版"
echo
pv=$(grep '^yorisoiVersion=' "$(repo platform)/gradle.properties" | cut -d= -f2)
if remote_tags platform | grep -qx "v$pv"; then t="あり"; else t="**なし**（公開した中身の印がない。公開したコミットにタグを打つ）"; fi
echo "- platform の版 $pv、タグ v$pv: $t"
for a in $APPS; do
  av=$(grep -E '^yorisoi *=' "$(repo "$a")/gradle/libs.versions.toml" | sed 's/.*"\(.*\)".*/\1/')
  [ "$av" = "$pv" ] && m="同じ" || m="**違う**"
  echo "- $a が使う版 $av（$m）"
done
echo

echo "## 3. プロンプト・パック"
echo
echo "| アプリ | アプリの版 | タグ | validator が使う版 |"
echo "|---|---|---|---|"
vg="$(repo console)/validator/build.gradle.kts"
for a in $APPS; do
  v=$(grep -h 'PromptsVersion=' "$(repo "$a")/gradle.properties" | cut -d= -f2)
  remote_tags "$a" | grep -qx "prompts-v$v" && t="あり" || t="**なし**"
  vv=$(grep -o "yorisoi\.$a:prompts:[0-9.]*" "$vg" | cut -d: -f3)
  [ "$vv" = "$v" ] && vm="$vv" || vm="**$vv**（アプリと違う。審査の見本が古い指示で動く）"
  echo "| $a | $v | $t | $vm |"
done
echo

echo "## 4. アプリと Play"
echo
for a in $APPS; do
  d=$(repo "$a")
  vc=$(grep -o 'versionCode = [0-9]*' "$d/app/build.gradle.kts" | grep -o '[0-9]*')
  vn=$(grep -o 'versionName = "[^"]*"' "$d/app/build.gradle.kts" | cut -d'"' -f2)
  bump=$(git -C "$d" log -1 --format=%H -G'versionCode = ' origin/main -- app/build.gradle.kts)
  changed=$(git -C "$d" log --no-merges --format='%h %s' "$bump..origin/main" -- . ':!docs' ':!*.md' ':!store' | head -20)
  echo "### $a（main は $vn ($vc)）"
  echo
  echo '```'
  (cd "$d" && node tools/play.mjs status 2>&1 | head -10)
  echo '```'
  echo
  if [ -n "$changed" ]; then
    echo "版を上げたあとの、配っていない変更（文書を除く）:"
    echo
    echo "$changed" | sed 's/^/- /'
  else
    echo "版を上げたあとの変更はない（文書だけ）。"
  fi
  echo
done
echo "審査の状態と［公開］の要否は API では読めない。Play Console の［公開の概要］で見る。"
echo

echo "## 5. AWS 本番（cdk diff）"
echo
if ! $AWS_CHECK; then
  echo "（--aws を付けると流す）"
else
  infra="$(repo console)/infra"
  if ! aws sts get-caller-identity >/dev/null 2>&1; then
    echo "**SSO が切れている。** \`aws sso login --profile $AWS_PROFILE\` のあとに流し直す。"
  else
    val="$(repo console)/validator"
    zipt=$(stat -c %Y "$val/build/lambda/validator.zip" 2>/dev/null || echo 0)
    srct=$(git -C "$(repo console)" log -1 --format=%ct -- validator)
    [ "$zipt" -lt "$srct" ] && echo "- **validator.zip が validator のコードより古い。** \`./gradlew lambdaZip\` のあとに diff を見る" && echo
    (cd "$(repo console)" && npm run build -w web >/dev/null 2>&1)
    for s in "relay:bin/relay.ts:" "tiles:bin/tiles.ts:" "local-materials:bin/local-materials.ts:" "console:bin/app.ts:-c rootPublicKey=$PROD_ROOT_PUBLIC_KEY"; do
      name=${s%%:*}; rest=${s#*:}; app=${rest%%:*}; extra=${rest#*:}
      out=$(cd "$infra" && MSYS_NO_PATHCONV=1 npx cdk -a "npx tsx $app" diff -c env=prod $extra 2>&1)
      n=$(echo "$out" | grep -o 'stacks with differences: [0-9]*' | grep -o '[0-9]*$')
      echo "### $name（差のあるスタック ${n:-?}）"
      echo
      if [ "${n:-1}" != "0" ]; then
        echo '```'
        echo "$out" | grep -E '^\[[-+~]\]|^ +(└─|├─) \[[-+~]\]|^ +[├└]─ \[[-+]\] |requires replacement' | head -30
        echo '```'
        echo
      fi
    done
  fi
fi
echo
echo "## 6. TODO の確かめ（手で読む）"
echo
echo "- platform docs/TODO.md、console docs/TODO.md、各アプリ docs/TODO.md の「Google Play での公開」"
echo "- 決めることが残っているもの（値段・未決事項）は、今回の版を止めるかだけ決める"
