# ADR-PRODUCTION 製品版（本番）の環境を作る

## 文書情報

| 項目 | 内容 |
|---|---|
| 文書ID | ADR-PRODUCTION |
| ドキュメント種別 | ADR |
| 対象システム/機能 | 本番の AWS アカウントと、そこに置く 4 つのスタック（管理システム・運営の AI の中継・スポットのタイル・スタジオ）、独自ドメイン、アプリのリリース版の接続先。yorisoi-console、yorisoi-sanpoguide、yorisoi-cycleguide、platform |
| 関連Skill | architecture-decision-record、release-readiness |
| 作成日 | 2026-11-30 |
| 作成者 | Claude（開発者との検討） |
| 承認者 | 開発者 |
| ステータス | 承認済み |

## 目的・背景

開発者の要望（2026-11-30）: 製品版の環境構築を検討したい。

いまはサーバーがすべて開発用のアカウント（140023390410、SSO プロファイル `sanpo-dev`）にあり、Google Play の内部テスト・クローズドテストに出している両アプリのリリース版も、開発用の中継・タイル・スタジオを使っている（各アプリの `app/build.gradle.kts` の `AI_RELAY_URL`・`SPOT_TILES_URL`・`LOCAL_MATERIALS_URL`）。本番の設定は CDK の中に用意してあるが、一度も配備していない。

| スタック | 開発用 | 本番の設定（`infra/lib/*-config.ts`） | 本番の前に要るもの |
|---|---|---|---|
| 管理システム `YorisoiConsole-<env>` | 配備済み | WAF・PITR・データを残す・カーソルの鍵は Secrets Manager | 本番のルート鍵（オフライン）、KMS の署名鍵、最初の鍵セット、独自ドメイン（console ARCH-001 未決事項 No.1）、SES（同 No.6） |
| 運営の AI の中継 `YorisoiAiRelay-<env>` | 配備済み | WAF・Play Integrity・試し購入を受けない・月の予算 20 USD | 月の予算（API-AI-RELAY 未決事項 No.2）、Play Integrity の鍵、購入の確認の鍵 |
| スポットのタイル `YorisoiSpotTiles-<env>` | 配備済み（季節の歌・準備役の台帳も同じ配信） | タイルを残す | 1 回目の作成（約 30 分）、歌の配信 |
| スタジオ `YorisoiLocalMaterials-<env>` | 配備済み | WAF・データを残す | 中継の本番（中継の表を読む） |

確かめたこと（2026-11-30）:
- 開発用のアカウントは AWS Organizations の**管理アカウント**で、組織にはほかのアカウントがない。サービスコントロールポリシー（SCP）は使える状態
- 開発用の 11 月の費用は約 8.5 USD（Bedrock 約 5.2、ECS 約 1.2、KMS 約 1.0、税 0.8 など）
- CDK には独自ドメイン（CloudFront の代替ドメイン名・API Gateway のカスタムドメイン）の仕組みがまだない（`console-stack.ts` にコメントだけある）
- 配備は手元から `cdk deploy` で行っている。GitHub Actions は CI（型・テスト）だけで、ARCH-001 A-17 の「Actions から OIDC で配備・本番は手動で承認」はまだ作っていない
- アプリには内蔵のリスト（API-CHANNEL-LIST L-4）がまだない（TODO「第三者のチャンネル」W-1）

## スコープ・非スコープ

スコープ:
- 本番を置く AWS アカウントと、本番の守り
- 独自ドメインと、アプリに組み込む URL
- 4 つのスタックを配備する順番と、それぞれの前に要る準備
- アプリのリリース版・デバッグ版の接続先
- 本番の配備のしかた（手元か GitHub Actions か）
- 本番の費用の見込みと予算

非スコープ:
- アプリを Google Play で一般に公開する時期と、ストアの掲載（各アプリの TODO「Google Play での公開」）
- たっぷりプランを売り始めること（[P-1](../overview/value-proposition.md#p-1-の料金の案)。本番の中継は購入の確認まで動くが、売るかは別に決める）
- 第三者のチャンネルの公開と内蔵のリスト（W-1）。本番の管理システムは作るが、第三者のチャンネルの受け付けは別に決める（U-6）
- 位置に紐づく秘密メッセージのサーバー（API-SECRET-MESSAGES。参照実装もまだない）
- 東京リージョンが止まったときの別リージョンでの待機（U-7）

## 対応元ID（トレーサビリティ）

- console ARCH-001 D-5・A-2・A-17・A-18・A-19・A-21〜A-23、未決事項 No.1・No.5・No.6
- console 鍵の手順書（docs/operations/keys.md）2〜4 章
- API-AI-RELAY AR-4・R-10・R-19・R-20、未決事項 No.1・No.2
- API-CHANNEL-LIST L-4・L-5
- API-SPOT-TILES 未決事項 No.2
- REQ-STUDIO・REQ-NOTES N-3（Play のデータ セーフティ）
- エコシステム TODO「運営の AI（中継）」「スポットのタイル」「その場の素材」「公開サーバーの負荷」

## 決定

| No. | 論点 | 決定（案） |
|---|---|---|
| P-1 | 本番のアカウント | **まず開発用と同じアカウント**（140023390410、SSO プロファイル `sanpo-dev`）に、`-prod` のスタックを並べる。新しいアカウント・権限・bootstrap・Bedrock の申告が要らず、早く始められるため。スタック・Parameter Store・Secrets Manager・KMS の別名は、名前に環境（`dev`・`prod`）が入っていて重ならない。本番を別のアカウントに移すのは U-8 の条件のどれかに当たったとき。独自ドメイン（P-3）なので、移してもアプリの URL は変わらない |
| P-2 | 同じアカウントでの本番の守り | 管理アカウントには SCP が効かないので、次で守る。① 本番の 4 つのスタックに削除の保護（`terminationProtection`）を付け、データの表・バケットは消さない設定（今の本番の設定のとおり）にする ② 本番の配備は `-c env=prod` を付けたときだけ、`cdk diff` で置き換え（replace）と削除が出ていないことを見てから行う ③ CloudTrail の証跡（管理イベント、最初の 1 つは無料）を作り、本番の資源の削除・変更を残す ④ ルートユーザーに MFA を付け、普段は SSO だけを使う ⑤ 開発で AI をたくさん呼ぶとき（送り直し・エミュレータでの長い確認）は、本番の利用者と Bedrock の上限を取り合うことを意識し、P-10 の上限の引き上げを済ませておく |
| P-3 | 独自ドメイン | **`yorisoi-guide.com`** を、本番を置くアカウント（P-1）の Route 53 で取り（年 16 USD）、ホストゾーンも同じアカウントに置く。`yorisoi.com`・`.app`・`.jp`・`.net` はほかの人が使っていて取れないため、両アプリの名前（SanpoGuide・CycleGuide）とつながり、チャンネル提供者にもなじみのある `.com` にした。サブドメインを用途ごとに分ける（下の表）。**アプリに組み込む URL はすべて独自ドメインにする**。CloudFront や API Gateway の名前を組み込むと、スタックを作り直したときにアプリの更新が要り、古い版のアプリが動かなくなるため。開発用は独自ドメインを付けない |
| P-4 | メール | SES の送信元は独自ドメイン（`noreply@` など）にし、DKIM・SPF・DMARC を付ける。サンドボックスの解除はドメインを取ったらすぐ申請する（返事まで 1 日ほど）。解除までは `notify: log` のままでよい（第三者のチャンネル提供者がまだいないため）。受けるアドレスは 2 つにする（P-14）: `contact@yorisoi-guide.com`（discovery の `contact`。通報・権利の申し立てで、返信が要る）と `alerts@yorisoi-guide.com`（警報・AWS Budgets の通知）。どちらも個人の Gmail は表に出さない。DMARC は `p=none` から始め、集計の報告（`rua`）は受けない |
| P-14 | メールの受け方 | **SES で受けて Gmail に転送する**。MX を東京リージョンの SES の受信（`inbound-smtp.ap-northeast-1.amazonaws.com`）に向け、受信のルールは `contact@`・`alerts@` の 2 つだけを受けてほかは断る。迷惑メール・ウイルスの判定に落ちたものは捨てる。通ったものは S3 に置き（30 日で消す）、Lambda で転送先の Gmail に送り直す。送り直すときは差出人を受けたアドレス（表示名に元の差出人）に、`Reply-To` を元の差出人にする（SPF・DMARC に通すため）。転送先は本番の CDK の設定に書き、`contact@` は今の `contact` の Gmail、`alerts@` は開発用の警報と同じ Gmail にする。`contact@` の名前での返信は、Gmail の「別のアドレスから送信」に SES の SMTP を登録して行う。SMTP の認証のための IAM ユーザーを 1 つだけ作り、権限は `ses:SendRawEmail` を `ses:FromAddress` が `contact@yorisoi-guide.com` のときだけに絞り、鍵は Gmail の設定にだけ置く。コード（console）: 本番だけの新しいスタック `YorisoiMail-prod`（受信のルール、S3、転送の Lambda、MX・DMARC のレコード）。運営が 2 人になったら、メールボックスの契約（Google Workspace など）に移す。MX を変えるだけでアドレスは変わらない |
| P-15 | アカウントの守り | P-2 に加えて、次の 5 つを入れる。① S3 の公開をアカウント全体で防ぐ（Block Public Access。配信は CloudFront の OAC で読むので影響しない）② IAM Access Analyzer（外からのアクセス、東京） ③ ルートユーザーのログインと IAM の変更を知らせる ④ コストの異常の検出（既定の見張り）の通知先を `alerts@` にする ⑤ GuardDuty（基本の検出と S3 の保護、東京）。GuardDuty と Access Analyzer の検出も知らせる。知らせはすべて `alerts@yorisoi-guide.com`（段 1 でできるまでは開発用の警報と同じ Gmail）。GuardDuty は開発用の資源も一緒に見る。Security Hub・AWS Config・Inspector・Macie・Detective は入れない（1 人で回すには知らせが多く、費用が月 5〜15 USD 増えるため）。運営が 2 人になったとき、または本番を移すとき（U-8）に考え直す。アカウントに IAM ユーザーは置かず、人の操作は SSO だけにする（例外は P-14 の SMTP の 1 つ）。コード（console）: アカウントに 1 つのスタック `YorisoiAccountGuard` を東京と us-east-1 に置き、知らせの EventBridge のルールと SNS の宛先を作る（ルートのログイン・IAM の変更は us-east-1 に届くため）。①②④⑤の有効化は CLI で行い、console の配備の手順に書く |
| P-5 | 配備の順番 | 段 0 本番の守りと準備 → 段 1 ドメイン・証明書・SES → 段 2 中継 → 段 3 タイル → 段 4 スタジオ → 段 5 管理システム → 段 6 アプリの接続先の切り替え。中継 → スタジオ → 管理システム は Parameter Store で名前を読む順（console DES-013 K-2）。管理システムはタイルのバケットに準備役の台帳と除外リストを置くので（console DES-015 W-12）、タイルの後 |
| P-6 | 配備のしかた | **最初の配備は手元から**、本番のプロファイルで `cdk diff` を見てから `cdk deploy` する（ルート鍵の公開鍵を渡す、タイルの Docker のイメージを作る、1 回目のタイルを動かす、など手で確かめる操作が多いため）。2 回目からの配備を GitHub Actions（OIDC・本番は environment の承認つき、ARCH-001 A-17）に移すのは、段 6 の後に決める（U-4） |
| P-7 | アプリの接続先 | リリース版は本番の独自ドメイン、デバッグ版は開発用を使う（`buildTypes` ごとの `buildConfigField`）。内部テスト・クローズドテストもリリース版なので本番を使う。本番に切り替えた版からは、テスターの回数・購入・スタジオの一言が本番に数えられる。`PLAY_CLOUD_PROJECT_NUMBER` は本番の中継に合わせて、Play Integrity をつないだ Google Cloud のプロジェクト番号にする |
| P-8 | 開発用のデータの持ち越し | 持ち越さない。本番は別のルート鍵の別のリストなので、浅草・北綾瀬のチャンネルと素材集は、第三者のチャンネルを本番で受け付けると決めたときに本番の管理システムへ出し直す。タイル・歌・台帳は本番で作り直す。スタジオの一言は開発用に残る（テスターに知らせる） |
| P-9 | 本番の予算 | AI 以外の固定費は月 20 USD 前後（下の「費用の見込み」）。運営の AI の月の予算（中継の Parameter Store、`relay-config.ts` の本番の `monthlyBudgetUsd`）は **30 USD** にして、日ごとの回数の分布（H-9）を見て上げる。AWS Budgets を、タグ `environment=prod` の費用に月 60 USD、アカウント全体（開発用を含む）に月 80 USD で付け、どちらも実績 80%・予測 100% でメールする。コスト配分タグ `environment` を有効にする（`project` は有効にしてある） |
| P-10 | Bedrock | モデルの許可と Anthropic のユースケースの申告は、開発用で済んでいるものをそのまま使う。1 分あたりのトークンの上限（東京のオンデマンド）は開発と本番で分け合うので、使う 4 つのモデルの今の上限を調べ、本番の予算を使い切る量と開発の送り直しの量を足しても足りるかを比べ、足りなければ引き上げを申請する |
| P-11 | 本番の Google 側の鍵 | Play Integrity の鍵と購入の確認の鍵は、本番用のサービス アカウントを新しく作る（開発用・配信用の鍵とは分ける、API-AI-RELAY R-20）。Google Cloud のプロジェクトは 1 つ（`yorisoi-prod` など）にまとめ、両アプリの Play Console からつなぐ |
| P-13 | WAF | 本番の WAF のウェブ ACL は 1 つ（東京のリージョン）にし、ユーザープール・中継・スタジオの 3 つにつなぐ。送信元ごとの回数の制限は、要求の宛先（Host）で絞った回数のルールを用途ごとに置いて分ける（中継は 5 分 300 回、console ARCH-001 A-18・A-21・A-23）。コード（console）: 3 つのスタックがそれぞれ作っている WAF をやめ、先に配備するスタックが作った ACL を Parameter Store から読んでつなぐ |
| P-12 | 監視 | 各スタックの警報（中継 4・タイル・スタジオ 4・管理システム 2）と AWS Budgets の通知（P-9）は、本番ではすべて `alerts@yorisoi-guide.com`（P-4）に送る。配備のあと SNS の確認メールのリンクを開いたことを、段ごとの確かめに入れる |

サブドメイン（P-3）:

| サブドメイン | 向け先 | アプリに組み込むか |
|---|---|---|
| `relay.yorisoi-guide.com` | 中継の API Gateway（REST、リージョンのカスタムドメイン。ステージを直下に置くので、URL に開発用の `api/` は付かない） | 組み込む（`AI_RELAY_URL`） |
| `tiles.yorisoi-guide.com` | タイル・歌・台帳の CloudFront | 組み込む（`SPOT_TILES_URL`） |
| `local.yorisoi-guide.com` | スタジオの API Gateway（REST。同上） | 組み込む（`LOCAL_MATERIALS_URL`） |
| `audio.yorisoi-guide.com` | スタジオの音声の CloudFront | 組み込まない（スタジオの応答に URL が入る） |
| `channels.yorisoi-guide.com` | 管理システムの公開用の CloudFront（承認済みチャンネル・リスト） | 内蔵のリスト（W-1）を作ったら組み込む |
| `console.yorisoi-guide.com` | 管理システムの画面の CloudFront | 組み込まない |

## 作る順番

各段の終わりに、その段の「確かめる」を済ませてから次へ進む。

**段 0 本番の守りと準備**
1. コード（console）: 本番の 4 つのスタックに削除の保護を付ける（P-2 ①）
2. CloudTrail の証跡とルートユーザーの MFA（P-2 ③④）、コスト配分タグ `environment` と AWS Budgets（P-9）
3. アカウントの守り（P-15）: S3 の公開の防止、Access Analyzer、GuardDuty を有効にし、コストの異常の通知先を直し、`YorisoiAccountGuard` を配備する。確かめる: Access Analyzer の検出が 0 件（あれば直すか、意図したものとして閉じる）で、開発用の配信が今までどおり取れること。GuardDuty の見本の検出（`create-sample-findings`）とルートのログインの知らせがメールで届くこと
4. `cdk bootstrap` が ap-northeast-1 と us-east-1（CloudFront の証明書）の両方で済んでいるかを確かめ、なければ us-east-1 を足す
5. Bedrock の上限を調べ、要れば引き上げを申請する（P-10）

**段 1 ドメイン・証明書・メール**
1. Route 53 で `yorisoi-guide.com` を取る（ホストゾーンは登録で自動で作られる）。登録者の連絡先は WHOIS で隠す設定（既定で有効）のままにし、自動更新を有効にする（期限が切れると取り戻すのに 78 USD かかる）。登録者のメールに届く確認のリンクを 15 日以内に開く
2. ACM の証明書: `*.yorisoi-guide.com` を CloudFront 用は us-east-1、API Gateway 用は ap-northeast-1 に 1 枚ずつ。どちらも DNS で検証する。コード（console）: スタック `YorisoiCerts-prod`（`bin/certs.ts`）で作り、ARN を各スタックが使う
3. SES のドメインの ID・DKIM・SPF・DMARC、サンドボックスの解除の申請。解除までは、転送先の 2 つの Gmail を SES の ID として確認しておく（サンドボックスでは確認したアドレスにしか送れないため）
4. コード（console）: `YorisoiMail-prod` を配備し、受信のルールセットを有効にする（P-14）。SMTP の IAM ユーザーと鍵を作り、Gmail の「別のアドレスから送信」に `contact@yorisoi-guide.com` を登録する
5. 確かめる: 外のアドレスから `contact@`・`alerts@` に送って Gmail に届き、返信が元の差出人に向くこと。Gmail から `contact@` の名前で送り、受け手で SPF・DKIM・DMARC が通ること。ほかのアドレス宛ては断られること
6. コード（console）: 各スタックの設定に `domainName` を足し、本番だけ CloudFront の代替ドメイン名・API Gateway のカスタムドメインと Route 53 のレコードを作る。CloudFront は `minimumProtocolVersion` を TLS 1.2（2021）にする

**段 2 中継**
1. Google Cloud のプロジェクトを両アプリの Play Console につなぎ、Play Integrity の鍵と購入の確認の鍵を作り、Secrets Manager の `yorisoi-ai-relay/prod/…` に入れる（P-11、console 運営の AI の手順）
2. `monthlyBudgetUsd` を 30 にし（P-9）、WAF を 1 つにする変更（P-13）を入れて、`-c env=prod -c alarmEmail=alerts@yorisoi-guide.com` で配備する
3. 確かめる: 本番の中継に Play Integrity の判定なしで `POST /v1/session` が断られること、内部テストのビルドで解説が返ること

**段 3 タイル**
1. 配備し、「いま作る」で 1 回目を動かす（約 30 分）。季節の歌を上げる（console 季節の歌の手順）
2. 確かめる: `LICENSE.txt`・浅草と北綾瀬のタイル・`places`・歌の一覧が `tiles.yorisoi-guide.com` で取れること

**段 4 スタジオ**
1. 配備する（中継の表を読む）
2. 確かめる: 一言の利用規約が取れること、一言を置いて確認の AI が通ること

**段 5 管理システム**
1. オフラインの端末で本番のルート鍵を作り、複数の場所に保管する（鍵の手順書 2・3 章）
2. `config.ts` の本番の `localMaterials`・`spotTiles` を `true` にし、ルート鍵の公開鍵を渡して配備する。運営の担当者を作る
3. 最初の鍵セットを画面とオフラインの端末で登録し、1 回公開する（鍵の手順書 4 章）。準拠テストを本番のリストに流す
4. 準備役の台帳と除外リストがタイルのバケットに置かれたことを確かめる

**段 6 アプリ**
1. 両アプリの `buildConfigField` を `buildTypes` ごとに分け（P-7）、`PLAY_CLOUD_PROJECT_NUMBER` を入れる
2. エミュレータでリリース版を動かし、散歩・走行の始めから終わりまで、解説・準備役・タイル・歌・一言が本番から返ることを確かめる
3. 内部テストに出す。Play のデータ セーフティとコンテンツのレーティングを、各アプリの `docs/operations/play-console.md` のとおりに入れ直す（REQ-NOTES N-3）
4. 正本への移し: ARCH-001 の D-5・A-2・図 8（本番も同じアカウント、移す条件は U-8）と未決事項、各手順書の「本番」の行（URL）、エコシステム TODO を本番の状態に直し、本書を消す

## 費用の見込み（月額、本番）

| 項目 | 目安 |
|---|---|
| WAF（ウェブ ACL 1 つを 3 か所につなぐ、P-13） | 約 9 USD |
| KMS の署名鍵 | 1 USD |
| Secrets Manager（カーソル・Play Integrity・購入の確認・端末の鍵など 4〜5 個） | 約 2 USD |
| CloudWatch の警報（約 11）、Route 53 のホストゾーン | 約 1.5 USD |
| タイルの Fargate（週 1 回・約 40 分）、S3、CloudFront、Lambda、DynamoDB | 約 2〜3 USD（利用者が増えると CloudFront が増える） |
| GuardDuty（基本と S3、開発用も含む、P-15）。ほかの P-15 の守りは無料 | 約 1〜4 USD（最初の 30 日は無料で、そのあいだに見積もりが出る） |
| メールの受信と転送（SES の受信、S3、Lambda、P-14） | ほぼ 0（受信 1,000 通 0.1 USD） |
| ドメイン（`yorisoi-guide.com`） | 年 16 USD |
| **固定費の合計** | **約 20 USD** |
| 運営の AI（Bedrock） | 予算の上限まで。解説 1 回 約 0.0012 USD（DeepSeek V3.2）。確かめる AI の作り直しで 1 回あたりは増える |

1 回目のタイルの書き出し（約 49 万ファイル）は、S3 の PUT で一度だけ約 2.5 USD かかる。

## 検討した案

| 案 | 内容 | 採否 |
|---|---|---|
| A | 組織に本番のメンバーアカウントを足す | 今はしない（U-8 の条件で移す）。SCP で守れ、Bedrock の上限も分かれるが、アカウント・権限・bootstrap・Bedrock の申告の準備が要る |
| B | 組織とは別に、本番のアカウントを単独で作る | 採らない。Identity Center と請求が 2 つになり、SCP も使えない |
| C | 開発用と同じアカウントに `-prod` のスタックを並べる（P-1） | 採る。早く始められる。開発の作業が本番を壊しうること、Bedrock の上限を分け合うことは、P-2・P-10 で小さくする |
| D | 開発用の管理アカウントから、開発用もメンバーアカウントに移す | 採らない。開発用の URL・データ・鍵がすべて変わり、得るものが少ない |
| E | アプリに CloudFront・API Gateway の既定の名前を組み込む | 採らない（P-3）。作り直しのたびに古い版のアプリが動かなくなる |

## 受入条件

| No. | 条件 |
|---|---|
| AC-1 | 本番の 4 つのスタックに削除の保護が付き、CloudTrail の証跡が本番の資源の変更を残している。アカウントに IAM ユーザー・アクセスキーがなく（SES の SMTP の 1 つを除く、P-14）、ルートユーザーに MFA が付いている。P-15 の 5 つの守りが有効で、Access Analyzer の未対応の検出がない |
| AC-2 | 4 つのスタックが本番に配備され、アプリに組み込む 3 つの URL がすべて独自ドメインで、TLS 1.2 以上で応える |
| AC-3 | 本番の中継が、Play Integrity の判定のない要求と、ライセンス テスターの試し購入を断る |
| AC-4 | 本番の承認済みチャンネル・リストが、本番のルート鍵につながる鍵セットで署名され、準拠テストを通る。ルート鍵の秘密鍵はオフラインにしかない |
| AC-5 | 両アプリのリリース版が本番だけを、デバッグ版が開発用だけを使う（記録の通信先で確かめる） |
| AC-6 | 本番のすべての警報の宛先が確認済みで、AWS Budgets・コストの異常・GuardDuty・ルートのログインの知らせが `alerts@` に届く |
| AC-7 | 開発用のスタックを消しても、本番のアプリが動き続ける |
| AC-8 | `contact@`・`alerts@` 宛てのメールが転送先の Gmail に届き、`contact@` の名前で送った返信が SPF・DKIM・DMARC を通る |

## 未決事項・リスク

| No. | 内容 | 決める時期 |
|---|---|---|
| U-4 | 2 回目からの配備を GitHub Actions に移すか | 段 6 の後 |
| U-6 | 本番の管理システムで第三者のチャンネルを受け付け始める時期と、内蔵のリスト（W-1） | 第三者のチャンネルの公開の前 |
| U-8 | 本番を組織のメンバーアカウントに移す条件。次のどれかに当たったら移す: 本番で Bedrock の上限による失敗（`ThrottlingException`）が出た、運営や開発に 2 人目が加わる、第三者のチャンネルを本番で受け付け始める、たっぷりプランを売り始める。移すときは DynamoDB のデータ（購入・一言など）を写し、KMS の署名鍵は新しいアカウントで作って鍵セットに足し、ドメインはアカウントの間で移す | 条件に当たったとき |
| U-7 | 東京リージョンが止まったときの備え（今はしない。中継・タイルが止まってもアプリは組み込みのチャンネルと Overpass で動く） | 利用者が増えたとき |
| 既存 | 運営の AI の月の予算（API-AI-RELAY 未決事項 No.2）は P-9 の 30 USD に決めた（正本へ移すときに API-AI-RELAY の未決事項から消す）。Play Integrity の 1 日の上限（同 No.1）は、既定の 1 日 1 万回で足りるかを段 2 で確かめる | 段 2 |

リスク:
- Open-Meteo の公開サーバーは非商用の利用に限られる。たっぷりプランを売り始めると商用になるので、その前に Open-Meteo の有料の API か、ほかの手段に移す（エコシステム TODO「公開サーバーの負荷」）。Overpass の公開サーバーも予備として使うだけにとどめる
- 開発と本番が同じアカウントにあるので、普段の作業の権限で本番に触れられる。`-c env=` の付け間違いや、開発用の後片づけで本番の資源を消す・変えるおそれは、P-2 の守りで小さくするだけで、なくならない
- Bedrock の上限・Lambda の同時実行数などのアカウントの上限を、開発と本番で分け合う
- 本番に切り替えた版を出すと、それより前の版（開発用を使う）は開発用のスタックに頼り続ける。開発用を作り直す・消すときは、テスターが古い版を使っていないかを Play Console で確かめる
- 本番のルート鍵をなくすと、内蔵のリストを使うアプリの更新が要る（API-CHANNEL-LIST）。内蔵のリスト（W-1）を作る前に、保管の場所を 2 つ以上にしておく
- 開発用の中継は配備のたびに端末の鍵が変わるが、本番は Secrets Manager（`installKey: 'secret'`）なので変わらない。本番で端末の鍵を入れ替えると、全員のセッションと一言の持ち主の判定が切れる

## 関連ドキュメント・参照リンク

- [console ARCH-001](https://github.com/duwenji/yorisoi-console/blob/main/docs/design/architecture.md)（図 8 環境と費用、決まり、未決事項）
- [console 配備の手順](https://github.com/duwenji/yorisoi-console/blob/main/docs/operations/deploy.md)・[鍵の手順書](https://github.com/duwenji/yorisoi-console/blob/main/docs/operations/keys.md)・[費用](https://github.com/duwenji/yorisoi-console/blob/main/docs/operations/cost.md)
- [console 運営の AI の手順](https://github.com/duwenji/yorisoi-console/blob/main/docs/operations/ai-relay.md)・[スポットのタイルの手順](https://github.com/duwenji/yorisoi-console/blob/main/docs/operations/spot-tiles.md)・[スタジオの手順](https://github.com/duwenji/yorisoi-console/blob/main/docs/operations/studio.md)・[季節の歌の手順](https://github.com/duwenji/yorisoi-console/blob/main/docs/operations/songs.md)
- [API-AI-RELAY](../contracts/API-AI-RELAY.md)・[API-CHANNEL-LIST](../contracts/API-CHANNEL-LIST.md)・[API-SPOT-TILES](../contracts/API-SPOT-TILES.md)・[API-LOCAL-MATERIALS](../contracts/API-LOCAL-MATERIALS.md)
- [エコシステム TODO](../TODO.md)
