# ADR-BRANCHES 開発用と本番を dev と main のブランチで分ける

## 文書情報

| 項目 | 内容 |
|---|---|
| 文書ID | ADR-BRANCHES |
| ドキュメント種別 | ADR |
| 対象システム/機能 | 6 つのリポジトリ（yorisoi-platform・yorisoi-console・yorisoi-sanpoguide・yorisoi-cycleguide・yorisoi-tutorial・yorisoi-channels）のブランチ、配備、Google Play のトラックへの出し方 |
| 関連Skill | architecture-decision-record |
| 作成日 | 2026-12-05 |
| 作成者 | Claude（開発者との検討） |
| 承認者 | 開発者 |
| ステータス | 検討中 |

## 目的・背景

本番の環境（`-prod` のスタック、`*.yorisoi-guide.com`）ができ、両アプリのリリース版が本番につながった。開発用と本番に何をいつ出すかの決まりがない。console ARCH-001 の未決事項 No.7 は「本番に出すものの選び方（main と本番のタグ、または dev と main のブランチ）」を残している。

開発者の方針（2026-12-05）:

- 本番は各リポジトリの `main`、開発用は `dev` を使う
- 機能ブランチの PR は `dev` にマージする
- `dev` から `main` へは手でマージし、本番に配備する
- 散策アプリ（SanpoGuide）・サイクルアプリ（CycleGuide）は、開発版を内部テスト、本番版をクローズドテスト（alpha）に出す

いまのアプリは「デバッグ版は開発用、リリース版（内部テスト・クローズドテストを含む）は本番」につなぐ（platform API-AI-RELAY AR-1）。このままでは内部テストが本番につながる。

## スコープ・非スコープ

スコープ:
- 6 つのリポジトリのブランチの使い方とマージの方法
- console の開発用・本番への配備の元になるブランチ
- アプリのビルドの種類と、Play のトラックへの出し方（versionCode・版名）
- ライブラリ（`v*`）とプロンプト（`prompts-v*`）のタグを打つブランチと、急ぎの直しの版
- 本番に出す順番
- CI・文書のリンク・tutorial の追従

非スコープ:
- 配備を GitHub Actions に移すこと（ARCH-001 No.7 の前半。手元からの配備が負担になったときに考える）
- 本番を別の AWS アカウントに移すこと（ARCH-001 No.9）
- Play の製品版（本番トラック）に出す時期

## 対応元ID（トレーサビリティ）

| 種別 | ID | 内容 |
|---|---|---|
| 未決事項 | console ARCH-001 No.7 | 配備を GitHub Actions に移すか。本番に出すものの選び方 |
| 未決事項 | console ARCH-001 No.8 | 本番で第三者のチャンネルを受け付け始める時期 |
| 決まり | platform API-AI-RELAY AR-1 | アプリのビルドとつなぐ先 |
| 決まり | console ARCH-001 A-2・A-17 | 同じアカウントに `-dev`・`-prod` を並べる。手元から `cdk diff` を見て配備する |

## 決定（案）

| ID | 決定 | 理由 |
|---|---|---|
| B-1 | 6 つのリポジトリすべてに `dev` を作り、GitHub の既定のブランチを `dev` にする。機能ブランチは `dev` から切り、PR は `dev` に出す | 既定のブランチにすると、PR の行き先が自動で `dev` になる。platform・tutorial・channels も同じ形にし、決まりを 1 つにする |
| B-2 | `main` は本番に出したものだけを持つ。`dev` から `main` へは開発者が手で PR を作り、**マージコミット**で取り込む（squash・rebase は使わない） | squash すると `dev` と `main` の履歴がずれ、次のマージで毎回衝突する。タグを打ったコミットも `main` の履歴に残る |
| B-3 | 本番の急ぎの直しは `main` から `hotfix/*` を切って `main` に PR を出し、マージ後に `main` を `dev` へマージして戻す | `dev` の未公開の変更を混ぜずに本番だけを直す |
| B-4 | console は、`dev` を開発用（`-dev` のスタック）に、`main` を本番（`-prod`）に配備する。CDK の入口で、`env=prod` のときは「`main` にいる・未コミットの変更がない・`origin/main` と同じ」を確かめ、違えば止める | 手元から配備するので、取り違えを仕組みで防ぐ（ARCH-001 A-2 ② に足す） |
| B-5 | アプリにビルドの種類 `internal` を足す（`initWith(release)`、リリースの鍵で署名し、つなぐ先は開発用）。`dev` から `internal` を作って内部テストへ、`main` から `release` を作って alpha へ出す。`debug` は今のまま開発用 | 内部テストを Play から入れても開発用で動く。開発用の中継は Play Integrity を確かめず、テスト購入も受け付ける。開発用のビルドは判定のトークンも求めない（プロジェクト番号が 0） |
| B-6 | `internal` の版名には自動で `-dev` を付ける（例 `1.26.0-dev`） | Play Console・端末の設定画面で、開発用だと見て分かる |
| B-7 | 内部テストに出すものを alpha に昇格させない。`tools/play.mjs` で、内部テストには `internal` のビルドだけ、alpha には `release` のビルドだけを受け付ける | 昇格すると、開発用につながるアプリが alpha に出る |
| B-8 | platform のライブラリ（`v*`）とアプリのプロンプト（`prompts-v*`）のタグは `dev` で打ってよい。本番の急ぎの直しでライブラリを直すときは、`main` から修正の版（例 2.78.1）を出す | 出した版は変えないので、どのブランチで打っても同じ。アプリは使う版を自分で選ぶ |
| B-9 | 本番に出すときは、platform → console（本番に配備）→ アプリ（alpha）→ tutorial の順に `dev` を `main` へ取り込む | 本番のアプリが、platform の `main` にないライブラリ・契約で作られないようにする |
| B-10 | 6 つのリポジトリの CI を `dev` への push でも動かす。console の CI が読む platform のスキーマは、CI が動いているブランチと同じ名前のブランチから読む | 今は `main` だけで動き、console は platform の `main` のスキーマを読む。platform の `dev` で契約を変えると console の `dev` の CI が落ちる |
| B-11 | 文書の中の `blob/main`・`tree/main` のリンク（約 900）は `main` のまま残す | `dev` で足した文書へのリンクは本番に出すまで開けないが、出せば正しくなる。ブランチごとに書き換えるとマージで衝突する |
| B-12 | tutorial は、`dev` が各リポジトリの `dev` を、`main` が各リポジトリの `main` を追う（MAINTENANCE.md を書き直す） | 本番の読者が読むのは `main` |
| B-13 | platform の GitHub Pages（プライバシーポリシーなど）は今のまま `main` から公開する | 本番に出したときだけページが変わる |

## 検討した案

| 案 | 内容 | 判断 |
|---|---|---|
| A | `main` に全部マージし、本番に出すコミットにタグを付ける | 手間は少ないが、開発者は「`dev` と `main` のブランチ」を選んだ |
| B | `dev` と `main` のブランチ（本書） | 採用（案） |
| C | 開発用のアプリを別のパッケージ名（`.dev`）にして、Play に別のアプリとして出す | 端末で両方を入れられ、データも混ざらないが、Play のアプリの登録・Integrity のつなぎ・定期購入の商品・ストアの掲載を 2 つずつ作る必要がある。A-3 の混ざりが問題になったら考える |

## 未決事項・リスク

| ID | 内容 | 対応 |
|---|---|---|
| U-1 | 非公開のリポジトリ（console・sanpoguide・cycleguide・channels）は、今の GitHub の無料プランではブランチの保護もルールセットも使えない（API が 403）。`main` への直接 push を止められない。GitHub Actions の environment の承認（ARCH-001 No.7）も非公開では有料プランが要る | ① GitHub Pro（月 4 USD）にする、② 手元の決まりで守る（`main` への push を止める git のフックと B-4 の確認）。おすすめは ① |
| U-2 | versionCode の付け方。内部テストと alpha は同じアプリなので、同じ番号は使えない | おすすめ: `internal` だけビルドのときに自動で +100000 する。番号を上げるだけのコミットが要らず、`dev` と `main` でぶつからない。B-7 の確認も「100000 以上は内部テストだけ」で書ける。内部テストの端末には番号の小さい本番版が届かない |
| U-3 | 同じパッケージ名なので、端末のデータ（インストール ID・取り置き・チャンネルのリスト・設定）は入れ替えても残る。番号の低い版へは戻せず、本番版から開発用に移るにはアンインストールが要る | 内部テストと alpha のテスター（Google アカウント）を分け、開発用の確認に使う端末を決める。問題が大きければ案 C |
| U-4 | channels の `main` は本番の管理システムへの申請の元になるが、本番で第三者のチャンネルを受け付け始める時期は ARCH-001 No.8 で未決 | No.8 が決まるまで channels の `main` は本番に申請しないか、No.8 を先に決める |
| R-a | 本番に出すのは、内部テストで試したものとは別のビルド（`release`）になる | `internal` と `release` の違いをつなぐ先・版名・versionCode だけにする。alpha で［公開］したあと実機で 1 回確かめる |
| R-b | 内部テストと alpha の両方に入っている Google アカウントには、番号の大きい方が届く | U-2 の +100000 なら常に内部テストの版になる。U-3 でテスターを分ける |
| R-c | `dev` が長く `main` から離れると、本番に出すときの差が大きくなる | 両アプリを alpha に出すたびに `dev` を `main` へ取り込む |

## 作る順番

| ID | 内容 | リポジトリ |
|---|---|---|
| X-1 | マージ待ちの PR を `main` に取り込み、`main` から `dev` を作り、既定のブランチを `dev` にする。U-1 の対応 | 6 つすべて |
| X-2 | CI を `dev` でも動かす。console の CI が読むスキーマのブランチ（B-10） | 6 つすべて |
| X-3 | CDK の入口の確認（B-4）。deploy.md の手順 | console |
| X-4 | ビルドの種類 `internal`・版名の `-dev`・versionCode（B-5・B-6・U-2）。`play.mjs` の確認（B-7）。release.md の手順 | sanpoguide・cycleguide |
| X-5 | MAINTENANCE.md（B-12） | tutorial |
| X-6 | 正本へ移す: ARCH-001 No.7 を決定に書き換え、API-AI-RELAY AR-1 のビルドとつなぐ先を直し、本書を消す | console・platform |

## 関連ドキュメント・参照リンク

- [console ARCH-001](https://github.com/duwenji/yorisoi-console/blob/main/docs/design/architecture.md)（未決事項 No.7・No.8、A-2・A-17）
- [console 配備の手順](https://github.com/duwenji/yorisoi-console/blob/main/docs/operations/deploy.md)
- [API-AI-RELAY](../contracts/API-AI-RELAY.md)（AR-1）
- [SanpoGuide の公開と更新](https://github.com/duwenji/yorisoi-sanpoguide/blob/main/docs/release.md)
- [tutorial MAINTENANCE.md](https://github.com/duwenji/yorisoi-tutorial/blob/main/MAINTENANCE.md)
