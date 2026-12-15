# リリースの手順

サーバー（AWS の本番）と 3 つのアプリ（Google Play の内部テスト・クローズドテスト）を、まとめて新しい版にするときの手順。どの版でも同じ流れで進め、版ごとの記録は GitHub の Issue（型は「リリース」）に残す。

各部分の細かい手順は、それぞれの正本にある。この文書は順番と、どこで止まって確かめるかを決める。

| 部分                        | 正本                                                                                                                                                                                                                                                                                                                                                                                 |
| --------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| ライブラリ（yorisoi）の公開 | [README](../../README.md)、[手元から公開する手順](#ライブラリプロンプトを手元から公開する)                                                                                                                                                                                                                                                                                             |
| AWS の配備                  | console [配備の手順](https://github.com/duwenji/yorisoi-console/blob/main/docs/operations/deploy.md)・[中継](https://github.com/duwenji/yorisoi-console/blob/main/docs/operations/ai-relay.md)・[タイル](https://github.com/duwenji/yorisoi-console/blob/main/docs/operations/spot-tiles.md)・[スタジオ](https://github.com/duwenji/yorisoi-console/blob/main/docs/operations/studio.md) |
| アプリの版と Play           | SanpoGuide [release.md](https://github.com/duwenji/yorisoi-sanpoguide/blob/main/docs/operations/release.md)・[play-api.md](https://github.com/duwenji/yorisoi-sanpoguide/blob/main/docs/operations/play-api.md)（CycleGuide・TabiGuide も同じ形）                                                                                                                                      |
| チャンネル・素材集の申請    | [tools/submit](../../tools/submit/README.md)                                                                                                                                                                                                                                                                                                                                          |

## 受け持ち

| だれ                    | すること                                                                                                                       |
| ----------------------- | ------------------------------------------------------------------------------------------------------------------------------ |
| 開発者                  | 課題の重さの決定、本番の配備と Play への送信の承認、`aws sso login`、Play Console の［公開］、提供者の鍵での署名、実機の確認 |
| 作業者（Claude を含む） | 点検、課題の PR、開発用への配備と確認、承認を受けた本番の配備・送信、記録の PR                                                 |

本番の配備、Play への `--commit`、本番への申請は、開発者がその版で承認してから行う。前の版の承認は使わない。

## 流れ

```text
段 0  Issue を作る
段 1  課題を整理する         tools/release/audit.sh --aws → Issue に貼り、重さを付ける
段 2  重要な課題を直す        PR → マージ → ライブラリ・プロンプトの公開
段 3  AWS に出す             開発用で diff・配備・確認 → 本番で diff →（承認）→ 配備・確認
段 4  Play に出す            版を上げる → エミュレータ → AAB → internal →（承認）→ alpha → 審査後に［公開］
段 5  片付ける               チャンネルの本番の申請、記録の PR、tutorial、Issue を閉じる
```

AWS を先に出す。新しいアプリは新しいサーバーの機能を使うことがあり、古いアプリは新しいサーバーでも動くように作っている（契約の後方互換）。逆の順番にすると、新しいアプリが本番で動かない時間ができる。

## 段 0: Issue を作る

yorisoi-platform で Issue の型「リリース」を選んで作る。題は「リリース YYYY-MM-DD」。チェックリストを進めながら、決めたこと・確かめた結果を Issue のコメントに書く。

## 段 1: 課題を整理する

```bash
aws sso login --profile sanpo-dev     # 開発者
tools/release/audit.sh --aws > "$TEMP/audit.md"
```

`audit.sh` は bash のスクリプトで、Windows では Git for Windows の Git Bash で流す（VS Code ならターミナルの［＋］の横の ▼ から「Git Bash」）。パスの形（`cygpath`）、`cdk diff` の `MSYS_NO_PATHCONV=1`、`AWS_PROFILE`（既定 `sanpo-dev`）と Play の鍵の場所はスクリプトが決めるので、ほかに設定は要らない。PowerShell から呼ぶときは、出力を bash の中でファイルに書く。PowerShell の `>` で受けると、日本語が化けることがある。

```powershell
& "C:\Program Files\Git\bin\bash.exe" -c 'cd /c/Dev/apps/yorisoi-platform && tools/release/audit.sh --aws > "$TEMP/audit.md"'
```

- 前提: `gh` にログインしている（開いている PR）、`node` がある（Play の状態・`npx cdk`）、`--aws` では SSO が切れていない（切れていると出力にそう書く）
- リポジトリは、このリポジトリと同じフォルダに `yorisoi-*` の名前で並んでいるものとする。違う場所なら `ROOT=<フォルダ>` を付ける
- `--aws` は本番 4 スタックの `cdk diff` を取るので数分かかる
- 出力はリポジトリの外（`$TEMP` など）に置き、コミットしない

`audit.sh` は何も変えない。次を集めて Markdown で出す。出力を Issue に貼る。

| 見るもの                                          | 課題になるとき                                                          |
| ------------------------------------------------- | ----------------------------------------------------------------------- |
| 各リポジトリのブランチ・手元の変更・開いている PR | main でない、push していない変更がある、マージ待ちの PR がある          |
| ライブラリの版とタグ                              | タグがない（公開した中身の印がない）、アプリの使う版が違う              |
| プロンプト・パックの版・タグ・validator の版      | タグがない、validator の版がアプリと違う（審査の見本が古い指示で動く）  |
| 前の版のあとの変更と Play のトラック              | 配っていない変更がある（新しい版が要る）、トラックの版が main と違う    |
| 本番 4 スタックの `cdk diff`                    | 差がある（main の変更が本番にない）。`replace` があれば中身を必ず読む |

あわせて各 TODO（platform・console・各アプリの「Google Play での公開」）を読み、今回の版に関わるものを拾う。

課題に重さを付ける。

| 重さ | 目安                                                                             | 扱い                                             |
| ---- | -------------------------------------------------------------------------------- | ------------------------------------------------ |
| 重要 | 利用者に誤りが出る、本番とアプリの組み合わせが壊れる、出した中身を後から追えない | この版で直す。直すまで段 3 に進まない            |
| 中   | 運用の質が落ちるが、利用者には出ない                                             | この版で直せるなら直す。直さないなら TODO に書く |
| 後で | 決めることが残っている、必要が見えてから                                         | TODO にあることを確かめて、この版では触らない    |

重さは作業者が案を出し、開発者が決める。

## 段 2: 重要な課題を直す

- 1 つの課題を 1 つの PR にする。マージは開発者
- ライブラリを変えたら版を上げて公開し、アプリの `libs.versions.toml` を上げる PR を作る
- プロンプトを変えたら `*PromptsVersion` を上げて公開し、console の validator の依存も同じ版にする
- 直したら `audit.sh` を流し直し、重要の課題が残っていないことを Issue に書く

### ライブラリ・プロンプトを手元から公開する

GitHub Actions が使えないときは手元から公開する。`gpr.key` は `~/.gradle/gradle.properties` にある。

```bash
git switch main && git pull
git status --short                 # 空であること
git tag v<版> && git push origin v<版>          # ライブラリ。プロンプトは prompts-v<版>
export GITHUB_ACTOR=duwenji
export GITHUB_TOKEN=$(grep '^gpr.key' ~/.gradle/gradle.properties | cut -d= -f2)
./gradlew test publish             # プロンプトは :prompts:test :prompts:publish
```

- Windows の worktree は改行が CRLF になることがある。公開する資源（プロンプト・テストのチャンネル）は `.gitattributes` で LF に固定してあるので、`git status` が空なら問題ない
- 同じ版は二度公開できない。直すときは版を上げる
- 公開したらタグを push する。タグがないと、どのコミットを公開したか追えない

## 段 3: AWS に出す

スタックの順番は中継 → タイル → スタジオ → 管理システム（console ARCH-001 A-17）。差のないスタックは飛ばす。各スタックで、開発用 → 本番の順に進める。

```bash
cd yorisoi-console
export AWS_PROFILE=sanpo-dev
export MSYS_NO_PATHCONV=1          # Git Bash のとき
npm run build -w web               # 管理システムを出すとき
(cd validator && ./gradlew lambdaZip)   # validator を変えたとき。忘れると古い zip のまま「差なし」になる
cd infra
```

| スタック                                 | diff・配備（`<env>` は `dev` か `prod`）                                                   |
| ---------------------------------------- | ------------------------------------------------------------------------------------------------ |
| 中継 `YorisoiAiRelay-<env>`            | `npx cdk -a "npx tsx bin/relay.ts" diff -c env=<env>`                                          |
| タイル `YorisoiSpotTiles-<env>`        | `npx cdk -a "npx tsx bin/tiles.ts" diff -c env=<env>`                                          |
| スタジオ `YorisoiLocalMaterials-<env>` | `npx cdk -a "npx tsx bin/local-materials.ts" diff -c env=<env>`                                |
| 管理システム `YorisoiConsole-<env>`    | `npx cdk diff -c env=<env> -c rootPublicKey=<ルート鍵の公開鍵>`（値は console deploy.md の表） |

配備は `diff` を `deploy` に変える。

1. 開発用で `diff` → `deploy`。開発用は使うときだけ動かす設定なので、確かめる機能を動かしてから見る
2. 本番で `diff` を取り、差を Issue に貼る。段 1 で見た差と同じで、ほかの差がないことを確かめる
3. 開発者の承認を受けて本番に `deploy`
4. 確かめる（下の表）。結果を Issue に書く

| スタック     | 本番で確かめること                                                                                                                                         |
| ------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 中継         | `curl -s -X POST https://relay.yorisoi-guide.com/v1/session/challenge` が 200 で `nonce` を返す。モデルや上限を変えたら Parameter Store の値           |
| タイル       | タスク定義を作り直したら、定期実行を待たずに 1 回動かす（spot-tiles.md の「いま作る」）。`https://tiles.yorisoi-guide.com/` の版と、変えた層が入ったこと |
| スタジオ     | 関数の環境変数（変えた値）。一言はアプリの内部テストで確かめる                                                                                             |
| 管理システム | 準拠テスト `npm run check -w conformance -- https://channels.yorisoi-guide.com --provider <リストID>`。validator を変えたら見本の審査を 1 回             |

### 戻すとき

前のコミットを手元に出して、同じコマンドで配備し直す。タイルは前のタイルが残っているので、タスク定義を戻すだけでよい。

## 段 4: Play に出す

3 つのアプリで同じことをする。版を上げるのは、前の版のあとに文書以外の変更があるアプリだけ。

1. 版を決める。`versionCode` を 1 つ上げる。`versionName` は、機能が増えたらマイナー、直しだけならパッチを上げる
2. 版を上げる PR を作る。同じ PR で、TODO の「Google Play での公開」の行を今回の版にする
3. エミュレータで、今回変えた振る舞いを動かして、開発者モードの記録で確かめる。単体テストが通っただけでは出さない。確かめたことを Issue に書く
4. AAB を作る: `./gradlew bundleRelease`（署名の鍵は `keystore.properties`。手元に新しいライブラリがなければ mavenLocal に公開してから）
5. 内部テストに確かめだけ送る: `node tools/play.mjs edit --aab <AAB> --notes "<リリースノート>"`（`--commit` なし）
6. 開発者の承認を受けて `--commit` を付けて送る
7. クローズドテストに同じ版を出す: `node tools/play.mjs edit --version-code <versionCode> --track alpha --commit`
8. 審査を通ったら、開発者が Play Console の［公開の概要］で［公開］を押す（公開の管理がオン）
9. `node tools/play.mjs status` で、internal と alpha が新しい版になったことを確かめる

リリースノートの決まり（利用者に向けた 1〜3 行、開発の言葉を使わない、どのトラックでも同じ文）は SanpoGuide release.md の「リリース名とリリースノート」に従う。

本番の中継は Play から入れた正規のアプリだけを受けるので、運営の AI と一言は、エミュレータのリリース版では確かめられない。内部テストの版を実機に Play から入れて確かめる（開発者）。

鍵は、どのアプリでも `PLAY_SERVICE_ACCOUNT=~/.yorisoi-sanpoguide/play-service-account.json` を使う。

## 段 5: 片付ける

- チャンネル・素材集で、新しいアプリの版を待っていた本番の申請があれば出す（署名は開発者、申請は `tools/submit`、承認は開発者）
- 記録の PR: 各 TODO の済んだ行を消す・直す
- tutorial を main に追従させる（tutorial の MAINTENANCE.md）
- `audit.sh --aws` を流し、本番の diff がなく、Play のトラックが main の版と同じことを確かめて、Issue を閉じる

## 不具合を出してしまったとき

| 事態                                       | すること                                                                                                             |
| ------------------------------------------ | -------------------------------------------------------------------------------------------------------------------- |
| 本番のスタックで不具合                     | [戻すとき](#戻すとき)のとおり前のコミットで配備し直す                                                                 |
| アプリの新しい版で不具合（審査中・公開前） | Play Console で公開しない。直した版を出し直す                                                                        |
| アプリの新しい版で不具合（公開後）         | `node tools/play.mjs edit --track <トラック> --halt` で止める。前の版のコードで `versionCode` を上げて出し直す   |
| サーバーとアプリの組み合わせで不具合       | サーバーを戻すか、アプリを止めるかを、影響の小さい方で選ぶ。古いアプリが新しいサーバーで動かないなら、サーバーを戻す |
