# 運営の AI 中継 API 契約書

## 文書情報

| 項目 | 内容 |
|---|---|
| 文書ID | API-AI-RELAY |
| ドキュメント種別 | API契約書 |
| 対象システム/機能 | yorisoi エコシステムのアプリと、運営の AI の中継（[API-AI-RELAY](API-AI-RELAY.md)） |
| 承認者 | 開発者 |
| ステータス | 承認済 |

本書は、アプリが運営の AI を使うときの中継との契約を定めます。自分のキーの経路（アプリが AI サービスを直接呼ぶ）は本書の対象外です。

## 目的・背景

API-AI-RELAY で、アプリ利用者がキーを用意しなくても、1 台の端末につき、運営が決めた 1 日の上限（無料は既定 30 回、5〜300 回）まで運営の負担で AI を使えるようにすることにした。運営のキーをアプリに入れず、運営の中継が Amazon Bedrock を呼ぶ。本書は、そのための次のことを定める。

1. Play から入れた本物のアプリだけが使えること（Play Integrity）
2. 1 日の回数をサーバーで数えて守ること
3. 散策の語り以外に使っても得にならない長さに抑えること
4. 中継が止まったり上限に達したりしたとき、アプリが定型文に切り替えられるよう、理由をエラーで返すこと

## スコープ・非スコープ

スコープ:
- セッション（端末の確認とトークンの発行）、残りの回数の取得、生成
- 1 日の回数の数え方、入力と出力の長さ
- エラーと、アプリの動き
- 中継が残すもの・残さないもの

非スコープ:
- 中継の AWS の構成と配備（yorisoi-console の文書）
- プロンプトの組み立てと出力の確認（今と同じくアプリで行う。AI-ROLES H-6）
- アプリの画面（各アプリの文書）

## 対応元ID（トレーサビリティ）

| 対応元ID | 内容 | 対応状況 |
|---|---|---|
| API-AI-RELAY R-2・R-14 | 1 台の端末につき 1 日の上限まで、サーバーで数える。上限は運営が変える | [回数の数え方](#回数の数え方) |
| API-AI-RELAY R-5 | Bedrock のモデル（運営が設定の一覧から用途ごとに選ぶ） | [AI の呼び方](#ai-の呼び方中継の内部) |
| API-AI-RELAY R-7 | Play Integrity とインストール ID、24 時間のトークン | [セッション](#post-v1session) |
| API-AI-RELAY R-9 | 入力と出力の長さの上限 | [長さの上限](#長さの上限) |
| API-AI-RELAY R-10 | 予算を超えたら止める | エラー `relay_paused` |
| API-AI-RELAY R-11 | 残りの回数の表示 | `quota` |
| API-AI-RELAY R-13 | 中継が残すもの | [中継が残すもの](#中継が残すもの) |
| API-AI-RELAY R-15〜R-23 | たっぷりプランの購入の確かめ方と回数 | [POST /v1/plan](#post-v1plan) |

## 運営の AI の方針

### 経路と費用

| No. | 論点 | 決定 |
|---|---|---|
| R-1 | AI を呼ぶ経路 | 2 つの経路を持つ。**運営の AI**: アプリが運営の中継サーバーに送り、中継が運営の負担で AI を呼ぶ。**自分のキー**: 今と同じく、アプリ利用者のキーで端末から AI サービスを直接呼ぶ。運営を通らない |
| R-2 | 運営の AI の上限 | 1 台の端末につき 1 日の上限まで（日本時間の 0 時に戻す）。上限はプランごとに持つ。**無料**は既定 30 回、**たっぷりプラン**（R-15）は既定 200 回で、運営が中継の設定でどちらも **5〜300 回**の範囲で変えられる（R-14）。無料の 30 回は、開発用の中継の実績（1 日の 90% の値が 29 回。[提供価値と事業の検討](../overview/value-proposition.md#p-1-の料金の案)）で、ふつうの散歩・走行が収まる回数。キャッシュ済みの解説は数えない（AI-ROLES H-9 と同じ数え方）。解説・話しかけを確かめる呼び出しと作り直しの呼び出しは、もとの生成の `reviewId` を付けたものを 1 つにつき 2n + 1 回（n は `review-max-rounds`）まで数えない。超えた分は数える（[TALK-QUALITY](../overview/talk-quality.md) C-10）。回数は中継のサーバーで数えて守る。アプリ利用者が決める上限（AI-ROLES H-9）は使わない（費用がアプリ利用者にかからないため）。上限に達したら、AI-ROLES H-9 と同じく、固定の素材と定型文だけで続ける |
| R-3 | 自分のキーの上限 | AI-ROLES H-9 のまま（アプリ利用者が決める。既定 100 回） |
| R-4 | 既定の経路 | 新しく入れたアプリは運営の AI を使う。すでに自分のキーを入れているアプリ利用者は、更新しても自分のキーのまま（勝手に切り替えない） |

### 中継のサーバー

| No. | 論点 | 決定 |
|---|---|---|
| R-5 | 呼び先とモデル | **Amazon Bedrock** のモデルを、ap-northeast-1 から、日本の中で処理する形（東京リージョンで動くモデルか jp 推論プロファイル）で、Converse API で呼ぶ。中継の設定に、呼んでよいモデルの一覧（**DeepSeek V3.2**（`deepseek.v3.2`、東京）、**Claude Haiku 4.5**（`jp.anthropic.claude-haiku-4-5-20251001-v1:0`）、**Qwen3 235B A22B 2507**（`qwen.qwen3-235b-a22b-2507-v1:0`、東京）、**Kimi K2.5**（`moonshotai.kimi-k2.5`、東京））とその単価を持ち、**用途ごとに**どれを使うかを運営が Parameter Store で選ぶ（R-14 と同じく、配備し直さずに 5 分で効く。一覧にない値では既定のモデルで動かして運営に知らせる）。既定は、話し手（`guide`・`chat`）が Qwen3 235B A22B 2507（数秒で答え、費用は DeepSeek V3.2 の約 4 割。DeepSeek V3.2 は Bedrock での答えが数秒〜1 分とばらつき、中継の時間切れを超えることがある）、確かめる AI（`review`。[TALK-QUALITY](../overview/talk-quality.md) C-9）も Qwen3 235B A22B 2507（1 回だけ確かめる形で Haiku 4.5 と同じだけ作り話を減らし、費用は約 4 分の 1）、準備役（`agent`）が Qwen3 235B A22B 2507、手がかり作り（`hints`）が Kimi K2.5（[AGENT](../overview/agent.md) A-16）。要望を型に直す呼び出し（`request`）は、手がかり作りと同じモデルで呼ぶ（[REQ-REQUESTS](../requirements/REQ-REQUESTS.md) N-3）。Haiku 4.5 は事実の扱いがやや良く、切り替え先として残す。日本の外で処理するモデルは一覧に入れない。AI サービスのキーを持たず、Lambda の IAM ロールで呼び、ロールは一覧のモデルしか呼べない。請求は運営の AWS にまとまる。モデルは中継のサーバーで決め、アプリからは選ばせない |
| R-6 | 置き場所 | 運営の AWS アカウント（管理システムと同じ。開発用と本番用、ap-northeast-1。console ARCH-001 A-2）に、管理システムとは別のスタックとして置く。管理システムが止まっても運営の AI は動き、運営の AI が止まっても管理システムは動くようにする。構成は API Gateway の REST API（AWS WAF を付けられる。HTTP API には付けられない）・Lambda・DynamoDB（回数）・Parameter Store（上限と予算）。コードと配備は yorisoi-console の `infra/` に置き、CDK と GitHub Actions の配備の仕組みを共用する |
| R-7 | 端末の確認 | **Play Integrity API** で、Play から入れた本物のアプリかを確かめる。アプリはインストールごとにランダムな ID を作り、Integrity の判定と一緒に送る。中継は判定を確かめてから、その ID に有効期限 24 時間のトークンを出す。以後の呼び出しはトークンで受け、回数は ID ごとに数える。開発用のスタックでは、開発者モードのアプリから判定なしで使えるようにする |
| R-8 | 出力の確認 | 今のままアプリで行う（AI-ROLES H-6 ③）。2 つの経路で同じ確認を通すため、サーバーには移さない |

### 悪用と費用への備え

| No. | 論点 | 決定 |
|---|---|---|
| R-9 | 汎用の AI として使わせない | ① 1 回の入力の長さと出力の上限（`max_tokens`）を、用途ごとに中継で決める（[長さの上限](#長さの上限)）。`agent` の道具の定義は中継が持ち（`agent-tools.v{版}.json` の写し）、アプリから受けるのは版と道具の名前だけで、知らない版・版にない道具の名前は拒む。出力の上限は、いちばん長い出力（取り置きの雑談。[TALK-QUALITY](../overview/talk-quality.md) S-2）に収まる値にする ② 送られたプロンプトはそのまま AI に渡すが、R-2 の回数と ① の長さで、散策の語り以外に使っても得にならない量に抑える ③ AWS WAF で送信元ごとの要求の回数を制限する |
| R-10 | 全体の費用の上限 | 運営の AI 全体で 1 か月の予算を決め、Parameter Store に置く（本番は 30 USD から始め、回数の分布（value-proposition H-9）を見て上げる）。中継が、呼び出しごとのトークン数と単価から月の費用を足し上げ、予算の 80% で運営に知らせ、100% でその場で止める（`relay_paused`。日本時間で月が変われば戻る）。AWS Budgets は請求の反映が数時間〜1 日遅れ、その間に使われすぎるので、止める判断には使わない。止まっている間、アプリは AI を使えないときと同じく定型文で続け、設定で自分のキーに切り替えられることを知らせる |
| R-14 | 上限の変え方 | 運営は、中継の設定（AWS Systems Manager の Parameter Store）で、無料の上限（`daily-limit`）とたっぷりプランの上限（`daily-limit-plus`）を別々に変える（モデルも用途ごとに同じ場所で変える。R-5。用途の値を書かなければ既定のモデル）。作り直しの最大の回数（`review-max-rounds`。0〜5 の整数、既定 3、0 は確かめない。[TALK-QUALITY](../overview/talk-quality.md) C-12）も同じ場所で変え、範囲の外の値では既定で動かして運営に知らせる。配備し直さずに、遅くとも 5 分で中継に効く。5〜300 の整数でない値は使わず、無料は 30 回・たっぷりプランは 200 回で動かして運営に知らせる。その日の途中で変えたときは、その日に使った回数はそのままで、新しい上限との差が残りになる（下げて使った回数を下回れば、その日はもう使えない） |

### たっぷりプラン

[提供価値と事業の検討](../overview/value-proposition.md#p-1-の料金の案)の P-1 の料金の案（月 980 円・1 日 200 回、無料 30 回、どちらも話し手の既定のモデル）を、運営の AI で受ける決まり。値段は Play Console で、上限は R-14 で後から変える。料金を取り始めるのは、H-1（続けて使われるか）を確かめてから。

| No. | 論点 | 決定 |
|---|---|---|
| R-15 | 購入の確かめ方 | アプリは Google Play の課金ライブラリで購入し、購入トークンを `POST /v1/plan` に送る。中継は Google Play Developer API（`purchases.subscriptionsv2.get`）で確かめる。確かめるのは、パッケージ名がセッションのアプリと同じこと、商品 ID が中継の設定の一覧にあること、状態が有効（`ACTIVE`）か猶予期間（`IN_GRACE_PERIOD`）であること、期限（`expiryTime`）。まだ承認されていない購入は、中継が承認（acknowledge）する。アプリの言うことだけで上限を広げない。3 日以内に承認しないと Play が返金するので、中継が確かめた購入だけが残る |
| R-16 | 回数の単位 | たっぷりプランの回数は**定期購入ごと**（購入トークンのハッシュ）に数える。同じ Google アカウントの 2 台の端末で使えば、上限を 2 台で分ける。無料の回数は、今と同じくインストール ID ごと。1 つの購入を何台にも入れて、上限を台数倍にさせない。入れ直しても、購入を戻せば同じ残りになる |
| R-17 | 途中でたっぷりプランになったとき | その日のたっぷりプランの残りは、上限から始める。その日に無料で使った回数は足さない |
| R-18 | 確かめ直し | 中継は、確かめた購入を期限までたっぷりプランとして扱う。期限を過ぎたとき、または新しいセッション（24 時間ごと）を作るときに確かめ直す。取り消し・返金は、遅くとも 24 時間で反映される。リアルタイム デベロッパー通知（Pub/Sub）は受けない（未決事項 5） |
| R-19 | 開発用の中継 | Play Console のライセンス テスターの購入（テスト用の購入）も受ける。本番の中継は受けない |
| R-20 | 中継の鍵 | Google Play Developer API を呼ぶサービス アカウントは、配信に使うもの（SanpoGuide `tools/play.mjs`）と分ける。本番の Play Integrity と購入の確認の鍵は、Google Cloud のプロジェクト `yorisoi-guide-prod`（番号 196680124487）の本番用のサービス アカウントのもので、両アプリの Play Console の「Google Play による保護」からこのプロジェクトにつなぐ。権限は、購入の確認と承認に要るもの（「財務データの表示」と「注文と定期購入の管理」）だけにし、鍵は Secrets Manager に入れる |
| R-21 | 商品 | 定期購入はアプリごとに別にする。各アプリに商品 `plus` を置き、基本プランは月払い `monthly` と年払い `yearly`。Play の定期購入はアプリ（パッケージ）ごとで、別のアプリの購入を確かめるには利用者のアカウントが要るが、yorisoi はアカウントを作らない |
| R-22 | 売るアプリ | SanpoGuide と CycleGuide の両方で、それぞれ別に売る（R-21）。片方で買った購入をもう片方で使う形（つなぐ番号など）は作らない（未決事項 6）。両方使う人は 2 つ買うことになるが、まず作るものを少なくする |
| R-23 | 長さと費用 | 長さの上限（R-9）と準備役の枠（上限の 2 割。AGENT A-33）は、プランで変えない。たっぷりプランでは準備役は 40 回。たっぷりプランで上限まで使うと 1 日約 0.26 ドルで、長さの上限いっぱいでも約 2.5 ドル。全体は R-10 で止まる |

### 情報の扱い

| No. | 論点 | 決定 |
|---|---|---|
| R-11 | アプリでの表示 | 運営の AI を使っているときは、今日の残りの回数と、上限に達したら定型文で続くことを出す。自分のキーへ切り替える入口を設定に置く |
| R-12 | 中継を通るもの | アプリは、今 AI サービスに送っているものと同じプロンプトを中継に送る。緯度経度と歩いた経路は、今と同じく、アプリ利用者が「AI に緯度経度と歩いた経路を送る」をオンにしたときだけ入る（既定はオフ）。準備役（`agent`）と手がかり作り（`hints`）では、準備の入力（市区町村の名前・状況の要約・話したことの話題・チャンネルの性格）、道具の結果（手がかりと今ある事実）、ページから取り出した本文が届く。座標・住所・歩いた経路は入らない（AGENT A-14）。要望を型に直す呼び出し（`request`）では、アプリ利用者が言った・書いた要望の文だけが届き、位置は入らない（REQ-REQUESTS D-8） |
| R-13 | 中継が残すもの | プロンプトと AI の出力は保存せず、ログにも書かない。Bedrock のモデル呼び出しのログは有効にしない。残すのは、インストール ID のハッシュ・日付・回数・トークン数・応答時間・エラーの種類と、たっぷりプランの購入トークンのハッシュ・パッケージ名・商品 ID・期限・最後に確かめた時刻だけ。Google アカウントと注文 ID は残さない。回数の記録は 7 日で消す（DynamoDB の TTL）。日ごとの回数の分布（使った端末の数・回数の合計・中央値・90% の値・最大・その日の上限と上限に達した端末の数）は、インストール ID を含めず、無料とたっぷりプランに分けて 400 日残す（[提供価値と事業の検討](../overview/value-proposition.md) H-9） |

```mermaid
flowchart LR
  subgraph APP["アプリ（端末）"]
    P["プロンプトの組み立て<br/>出力の確認（H-6 ③）"]
  end
  subgraph AWS["運営の AWS（ap-northeast-1）"]
    WAF["WAF"] --> GW["API Gateway"] --> L["Lambda（中継）<br/>トークン・回数・長さの確認"]
    L --> DB[("DynamoDB<br/>ID ごとの回数")]
    L -- "IAM ロール" --> BR["Bedrock<br/>設定の一覧のモデル"]
    PS["Parameter Store<br/>上限・予算"] -.-> L
  end
  PI["Play Integrity"]
  AIS["AI サービス<br/>（アプリ利用者のキー）"]
  P -- "運営の AI（既定）" --> WAF
  P -. "Integrity の判定" .-> PI
  P -- "自分のキー" --> AIS
```

## 方針・決定事項

| No. | 論点 | 決定 |
|---|---|---|
| AR-1 | 接続先 | 接続先の URL はアプリに組み込む（`buildTypes` ごと）。デバッグ版は開発用、リリース版（内部テスト・クローズドテストを含む）は本番用の中継を使う。本番の URL は独自ドメイン（`https://relay.yorisoi-guide.com/`、console ARCH-001 A-24）で、スタックを作り直しても変わらない。Play Integrity をつないだ Google Cloud のプロジェクト番号も一緒に組み込む（デバッグ版は 0 で、判定を送らない）。本番に切り替えた版からは、回数・購入・一言が本番で数えられる。アプリ利用者には設定させない |
| AR-2 | インストール ID | アプリが初めて運営の AI を使うときに UUID（v4）を作り、端末に保存する。バックアップと端末間の移行には含めない。中継はインストール ID をそのまま保存せず、中継だけが持つ秘密の鍵での HMAC-SHA256 にして使う |
| AR-3 | 端末の確認 | Play Integrity の Standard リクエスト。`requestHash` に、インストール ID と中継が出した一度きりの値（nonce）を結び付けたハッシュを入れる。中継が確かめる判定は、パッケージ名、`appRecognitionVerdict` が `PLAY_RECOGNIZED`、`deviceRecognitionVerdict` に `MEETS_DEVICE_INTEGRITY` を含むこと、判定の時刻が 5 分以内であること |
| AR-4 | 開発用の中継 | Integrity の判定を確かめない（判定を送らなくてよい）。開発用の Bedrock のクォータと予算で量を抑える |
| AR-5 | トークン | 中身に意味のないランダムな文字列（32 バイトを base64url）。有効期限 24 時間。中継はハッシュだけを保存する |
| AR-6 | プロンプトの扱い | アプリが組み立てた `system` と `user` をそのまま AI に渡す。中継は書き換えない |
| AR-7 | 出力の確認 | 中継はしない。アプリが今と同じ確認をする（API-AI-RELAY R-8） |

```mermaid
sequenceDiagram
    participant A as アプリ
    participant P as Play Integrity
    participant R as 中継
    participant B as Bedrock
    A->>R: POST /v1/session/challenge
    R-->>A: nonce（5 分）
    A->>P: Standard リクエスト（requestHash = H(installId.nonce)）
    P-->>A: Integrity トークン
    A->>R: POST /v1/session（installId・nonce・Integrity トークン）
    R->>P: 判定を復号して確かめる
    R-->>A: トークン（24 時間）・残りの回数
    loop 散策中
        A->>R: POST /v1/generate（system・user）
        R->>R: 回数・長さを確かめる
        R->>B: 運営が選んだモデル
        B-->>R: 出力
        R-->>A: text・残りの回数
        A->>A: 出力の確認（H-6 ③）
    end
```

### 回数の数え方

- 1 台の端末（インストール ID）につき、日本時間の 1 日に上限の回数まで。日本時間の 0 時に戻す
- 上限はプランごと（無料は既定 30 回、たっぷりプランは既定 200 回）で、運営が中継の設定で 5〜300 回の範囲で変える（API-AI-RELAY R-2・R-14）。たっぷりプランは定期購入ごとに数える（R-16）。その日の途中で変えたときは、使った回数はそのままで、`remaining` は新しい上限との差（0 未満にはしない）になる
- 数えるのは、AI を呼んで応答を受け取った呼び出し（`200`、`model_refused`、`incomplete_output`）。長さの誤りなど中継が受け付けなかった呼び出しと、AI 側の失敗（`upstream_error`）は数えない
- キャッシュ済みの解説はアプリが中継を呼ばないので、数えない
- 上限の値とプランは中継が `quota.limit`・`quota.plan`（`free` か `plus`）で返す。アプリは上限の値もプランも組み込まず、この値に従う。アプリ利用者が設定で決める上限（AI-ROLES H-9）は、運営の AI では使わない（API-AI-RELAY R-2）

### 長さの上限

| 項目 | 上限 | 理由 |
|---|---|---|
| `system` | 8,000 字 | 固定の指示・チャンネルの語り手と話題・共通の指示を合わせても収まる |
| `user` | 6,000 字 | スポットの情報・状況のまとめ・根拠（素材 3 つ・合計 1,500 字。AI-ROLES H-3）が収まる |
| `user`（`hints`） | 12,000 字 | 5 ページ分の本文と見出しが収まる（AGENT A-18） |
| `user`（`review` と作り直し） | 12,000 字 | 作ったものを頼みと一緒に渡せる（[TALK-QUALITY](../overview/talk-quality.md) C-1・C-3） |
| `user`（`request`） | 500 字 | 要望の文 1 つが収まる（REQ-REQUESTS N-3） |
| 出力（`max_tokens`） | 2,048 トークン | 取り置きの雑談（話題 3 つを 2〜3 段ずつ、合わせて 6〜9 段。[TALK-QUALITY](../overview/talk-quality.md) S-2）が収まる。いちばん長い解説（`guide.length` の `long`）も収まる |
| `request` の出力（`max_tokens`） | 300 トークン | 要望の型の JSON 1 つが収まる |
| `agent` の会話（`system` と `messages` の文字と道具の引数の合計） | 16,000 字 | 準備役の 3 回の呼び出しが収まる（AGENT A-36） |
| `agent` の出力（`max_tokens`） | 2,048 トークン | 話の筋 3 本の提出が収まる |

### AI の呼び方（中継の内部）

- 運営が選んだ Bedrock のモデルを、ap-northeast-1 から Converse API で呼ぶ。モデルは R-5 の一覧のもの（東京で処理するか、jp 推論プロファイルで東京・大阪で処理する）。モデルを変えても、この契約（入出力・エラー・数え方）は変わらない
- `max_tokens` は 2,048（`request` は 300）。考える過程（thinking）は使わない
- `agent` は Converse の `toolConfig` に、中継が持つ道具の定義のうち頼まれた名前のものを付けて呼ぶ。`mustUse` が真なら道具を使うよう指定する（Claude で道具が 1 つのときはその名前、ほかは `any`）。モデルの返事の文は返さない
- 出力のテキストのブロックをつないで、前後の空白を取って返す

### 中継が残すもの

| 残す | 残さない |
|---|---|
| インストール ID の HMAC、日付、回数、入力・出力のトークン数、応答時間、エラーの `code` | `system`・`user`・出力の中身、インストール ID そのもの、Integrity の判定の中身、トークンそのもの |

- 回数の記録は 7 日、セッションはトークンの期限、nonce は 5 分、たっぷりプランの購入は期限から 30 日で消す（DynamoDB の TTL）
- Bedrock のモデル呼び出しのログは有効にしない
- アクセスログに送信元の IP アドレスが残るのは、WAF と API Gateway の既定の範囲（30 日で消す）に限る

## エンドポイント一覧

| メソッド | パス | 認証 | 用途 |
|---|---|---|---|
| POST | `/v1/session/challenge` | なし | nonce を受け取る |
| POST | `/v1/session` | なし（Integrity の判定） | トークンを受け取る |
| GET | `/v1/quota` | トークン | 今日の残りの回数を知る |
| POST | `/v1/generate` | トークン | AI の出力を受け取る（話し手・手がかり作り） |
| POST | `/v1/agent` | トークン | 準備役の 1 回の呼び出し（道具の呼び出しを受け取る） |
| POST | `/v1/plan` | トークン | たっぷりプランの購入を確かめ、上限をプランに合わせる（R-15） |
| POST | `/v1/refs` | トークン | 参考の文章のないスポットの Wikipedia の記事を位置で探し、文を受け取る（REQ-SPOT-REFERENCES F-26・F-29〜F-37） |

トークンは `Authorization: Bearer {token}` で送る。本文はすべて `application/json`（UTF-8）。

## リクエスト・レスポンス仕様

### POST /v1/session/challenge

リクエストの本文はない。

```json
{ "nonce": "q3Jx…（32 バイトを base64url）", "expiresAt": "2026-10-19T12:05:00Z" }
```

nonce は 5 分有効で、一度だけ使える。

### POST /v1/session

```json
{
  "installId": "0b6f3c1e-8a2d-4f0b-9a57-3c2e1d4b5a69",
  "nonce": "q3Jx…",
  "integrityToken": "eyJ…",
  "app": { "package": "io.github.duwenji.yorisoi.sanpoguide", "versionCode": 4 }
}
```

- `integrityToken` は、Standard リクエストに `requestHash` = base64url(SHA-256(UTF-8 の `{installId}.{nonce}`)) を渡して得たもの。開発用の中継では省いてよい（AR-4）
- `app.package` は、中継が許したパッケージ名でなければならない

```json
{
  "token": "Zk9…",
  "expiresAt": "2026-10-20T12:00:00Z",
  "quota": { "limit": 30, "remaining": 30, "resetsAt": "2026-10-19T15:00:00Z" },
  "review": { "maxRounds": 3 }
}
```

同じインストール ID で 1 日に作れるセッションは 5 つまで。`review.maxRounds` は今の `review-max-rounds`（R-14）。セッションは 24 時間続くので、アプリは散歩・走行を始めるたびに `GET /v1/quota` で取り直す。

### GET /v1/quota

```json
{ "limit": 30, "remaining": 12, "resetsAt": "2026-10-19T15:00:00Z", "plan": "free", "review": { "maxRounds": 3 } }
```

`plan` は `free` か `plus`。ほかの応答の `quota` も同じ形（`review` は除く）。

アプリは、設定画面の「接続テスト」の代わりにも使う（回数を使わない）。

### POST /v1/generate

```json
{ "kind": "guide", "system": "…", "user": "…", "reviewOf": "…" }
```

- `kind` は `guide`（スポットの解説）、`chat`（話しかけ）、`hints`（手がかり作り。AGENT A-18）、`review`（話を確かめる。[TALK-QUALITY](../overview/talk-quality.md) C-1・C-2）、`request`（要望の文を要望の型の JSON に直す。固定の指示は core-prompt の `common/request/system`。[REQ-REQUESTS](../requirements/REQ-REQUESTS.md) F-13）。`hints` と `review` は用途のモデルで呼び、`user` を 12,000 字まで受ける。`request` は `hints` と同じモデルで呼び、`user` を 500 字まで受ける（[長さの上限](#長さの上限)）。ほかは記録と集計にだけ使い、AI への渡し方は変えない
- `reviewOf` は、確かめる呼び出し（`review`）と作り直しの呼び出し（`guide`・`chat`）に、もとの生成の応答の `reviewId` を付ける。数えない呼び出しの残り（R-2）があればそれを使い、なければ 1 回に数える。`hints`・`request` には付けない。作り直しの `user` も 12,000 字まで受ける

```json
{
  "text": "…",
  "quota": { "limit": 30, "remaining": 11, "resetsAt": "2026-10-19T15:00:00Z" },
  "usage": { "inputTokens": 1830, "outputTokens": 262 },
  "reviewId": "…"
}
```

`reviewId` は、`review-max-rounds` が 1 以上のとき、`reviewOf` のない `guide`・`chat` の応答に付く。6 時間使える。

### POST /v1/agent

準備役の 1 回の呼び出し（AGENT A-11・A-15・A-45）。往復の会話は端末が持ち、呼ぶたびに全部送る。中継は会話を残さない。

```json
{
  "toolsVersion": 1,
  "tools": ["read_page", "nearby_spots", "materials", "submit_threads"],
  "mustUse": false,
  "system": "…",
  "messages": [
    { "role": "user", "text": "…" },
    { "role": "assistant", "toolUses": [{ "id": "t1", "name": "read_page", "input": { "ids": ["P1"] } }] },
    { "role": "tool", "results": [{ "id": "t1", "text": "…" }] }
  ]
}
```

- `toolsVersion` は道具の定義の版（`agent-tools.v{版}.json`）。`tools` はその版の道具の名前（重ならない 1 つ以上）
- `mustUse` が真なら、モデルに道具を使わせる（提出の呼び出し。AGENT A-15）
- `messages` は `user` で始まり、`user`（文）・`assistant`（道具の呼び出し）・`tool`（道具の結果）の往復

```json
{
  "toolUses": [{ "id": "t2", "name": "submit_threads", "input": { "threads": [] } }],
  "quota": { "limit": 30, "remaining": 10, "resetsAt": "2026-10-19T15:00:00Z" },
  "usage": { "inputTokens": 2410, "outputTokens": 380 }
}
```

- `toolUses` は、渡した `tools` にある道具の呼び出しだけ。モデルの返事の文は返さない
- 1 回を R-2 の 1 回と数える

### POST /v1/plan

```json
{ "purchaseToken": "…", "productId": "plus" }
```

```json
{
  "plan": { "name": "plus", "expiresAt": "2026-12-24T03:00:00Z" },
  "quota": { "limit": 200, "remaining": 200, "resetsAt": "2026-11-24T15:00:00Z", "plan": "plus" }
}
```

- アプリは、購入したとき、セッションを作り直したとき、課金ライブラリで有効な購入が見つかったときに送る
- 確かめられなかったときは `403 plan_not_active`、知らない商品 ID・別のアプリのトークンは `400 invalid_request` を返す。アプリは無料のまま続ける
- Google Play Developer API が失敗したときは `502 upstream_error`。前に確かめた購入が期限内なら、たっぷりプランのまま続ける
- 回数は使わない

### POST /v1/refs

参考の文章の層に Wikipedia の文がないスポットについて、中継が位置で記事を探す（[REQ-SPOT-REFERENCES](../requirements/REQ-SPOT-REFERENCES.md) F-26・F-29〜F-37）。

```json
{ "tile": "xn77h", "spot": "way/123456" }
```

- `tile` はスポットのタイルの geohash 5 桁、`spot` はそのタイルの `spots` の `id`。名前・位置は送らない（中継が配信中の基本のタイルから読む。F-30）

```json
{
  "refs": [
    { "source": "wikipedia", "part": "summary", "text": "…", "title": "上野恩賜公園", "publisher": "Wikipedia",
      "url": "https://ja.wikipedia.org/wiki/…", "license": "CC-BY-SA-4.0", "retrieved": "2026-12-22" }
  ],
  "status": "found"
}
```

- `refs` は参考の文章の層の 1 件と同じ形（API-SPOT-TILES「参考の文章の層」）。見つけた文は層にも足してある（F-32）
- `status` は `found`（見つけた。前に見つけたものを含む）・`none`（結び付く記事がない。90 日は同じ答え）・`off`（運営が止めている。F-36）。`none` と `off` の `refs` は空
- 前に調べたスポットは、Wikipedia に聞かずに残した結果を返す（F-33）
- 解説の回数（R-2）には数えない。中継の 1 日の上限（全体）か 1 人の 1 日の上限（F-35）に達したときは `429 refs_limit_reached`。アプリはその日そのスポットを呼ばない
- タイルにないスポット・名前のないスポットは `400 invalid_request`
- Wikipedia・Wikidata が答えないときは `502 upstream_error`。アプリは文なしで続け、翌日以降にまた呼ぶ

## エラー表

エラーは RFC 9457（`application/problem+json`）で返し、`code` で種類を区別する。上限に達したときは `quota` も付ける。

```json
{ "type": "about:blank", "title": "Daily limit reached", "status": 429, "code": "daily_limit_reached",
  "quota": { "limit": 30, "remaining": 0, "resetsAt": "2026-10-19T15:00:00Z" } }
```

| HTTP | code | 発生条件 | 数える | アプリの動き |
|---|---|---|---|---|
| 400 | `invalid_request` | JSON の形式・必須項目・`kind` の誤り。`agent` の知らない版・版にない道具・会話の形の誤り | いいえ | 不具合として記録し、定型文 |
| 400 | `nonce_invalid` | nonce の期限切れ・使用済み・不明 | — | チャレンジからやり直す（1 回だけ） |
| 401 | `token_invalid` | トークンの期限切れ・不明 | いいえ | セッションを作り直して 1 回だけ再送 |
| 403 | `integrity_failed` | Integrity の判定が条件を満たさない、パッケージ名が違う | — | 運営の AI を使えないことと、自分のキーを使えることを示す。その日はセッションを作り直さない |
| 403 | `plan_not_active` | たっぷりプランの購入が期限切れ・保留・取り消し（R-15） | — | 無料のまま続ける。設定にたっぷりプランが有効でないことを出す |
| 413 | `input_too_long` | `system` か `user`、`agent` の会話が上限を超えた | いいえ | 不具合として記録し、定型文 |
| 422 | `model_refused` | AI が応答を断った | はい | 定型文 |
| 422 | `incomplete_output` | 出力が `max_tokens` で切れた | はい | 定型文 |
| 429 | `daily_limit_reached` | 今日の回数を使い切った | いいえ | `resetsAt` まで AI を呼ばず、定型文で続ける |
| 429 | `refs_limit_reached` | `refs` の 1 日の上限（全体・1 人。REQ-SPOT-REFERENCES F-35） | いいえ | その日そのスポットの `refs` を呼ばない。解説はそのまま続ける |
| 429 | `too_many_requests` | 送信元ごとの回数の制限、セッションの作りすぎ | いいえ | しばらく呼ばず、定型文 |
| 502 | `upstream_error` | Bedrock が失敗した | いいえ | 定型文 |
| 503 | `relay_paused` | 予算を超えて中継を止めている | いいえ | 定型文。自分のキーを使えることを示す |

- WAF が返す 429 は `application/problem+json` でないことがある。アプリは `code` のない 429 を `too_many_requests` として扱う
- どのエラーでも、止められない出来事（天気の急変・日の入りなど）の案内は定型文で続ける（AI-ROLES H-9）

## 確認観点

| No. | 観点 |
|---|---|
| V-01 | 本番の中継で、Integrity の判定がない・条件を満たさないと `integrity_failed` になる |
| V-02 | 使用済みの nonce・5 分を過ぎた nonce は `nonce_invalid` になる |
| V-03 | 上限を超える生成は `daily_limit_reached` になり、`resetsAt` は次の日本時間 0 時 |
| V-04 | 日本時間 0 時を過ぎると回数が戻る |
| V-05 | `input_too_long`・`upstream_error` は回数に数えない。`model_refused`・`incomplete_output` は数える |
| V-06 | 24 時間を過ぎたトークンは `token_invalid` になり、セッションを作り直して続けられる |
| V-07 | 中継を止めると `relay_paused` になる |
| V-08 | 中継のログと DynamoDB に、プロンプト・出力・インストール ID そのもの・トークンそのものが残らない |
| V-09 | アプリが、どのエラーでも定型文に切り替わり、止められない出来事の案内が続く |
| V-10 | 自分のキーの経路では、中継に何も送らない |
| V-11 | アプリ利用者の上限が `quota.limit` より少ないとき、アプリがその回数で止める |
| V-12 | 中継の設定で上限を変えると、5 分以内に `quota.limit` が変わる。5〜300 の整数でない値では、無料は 30 回・たっぷりプランは 200 回で動き、運営に知らせが届く |

## 互換性方針・移行メモ

- パスは `/v1`。応答に項目を足すことは互換の変更とし、アプリは知らない項目を無視する
- エラーの `code` を足すことは互換の変更とする。アプリは知らない `code` を、HTTP の状態に合わせて上の表の近いものとして扱い、定型文に切り替える
- 項目の削除・意味の変更・数え方の変更は `/v2` で行う

## 制約

- 中継は Bedrock の、設定の一覧にあるモデルだけを呼ぶ（API-AI-RELAY R-5）
- 中継はプロンプトと出力を保存しない（API-AI-RELAY R-13）
- アプリは中継の URL・上限の値・モデル名を、アプリ利用者に変えさせない。上限の値は運営だけが中継の設定で変える
- 運営は AI サービスのキーを持たず、運営の AWS アカウントの Bedrock だけを呼ぶ
- 安全に関わる決まり（固定の指示・出力の確認・止められない出来事）は、運営の AI と自分のキーの 2 つの経路で同じ（AI-ROLES H-6）
- 運営の担当者は 1 人（CHANNELS C-10）。運用は警報の知らせと自動の停止で回す

## 見直しの条件

- 全体の予算を超えて中継が止まることが続いたとき（上限の回数・予算・収益化を見直す）
- 散策の語り以外に使われていることが、回数やトークン数の偏りから見つかったとき（R-9 を厚くする。プロンプトを中継で組み立てる形を考える）
- Bedrock で一覧のモデルが使えなくなった、または価格が大きく変わったとき（一覧を見直す）
- たっぷりプランを売り始めて、払う割合・回数の分布（value-proposition H-9）が見えたとき（上限・値段を見直す）

## 未決事項・リスク

| No. | 内容 | 決める時期 |
|---|---|---|
| 1 | Play Integrity の判定の確認（decode）の Google の割り当ては、本番のプロジェクトで 1 日 1 万回・1 分 27 回。中継が判定を確かめるのはセッションを作るときだけ（24 時間ごと）なので、1 日に使う端末がおよそ 1 万台までは足りる。同じ時刻に始める人が多いと、先に 1 分 27 回に当たる | 1 日に使う端末が数千台になったとき（Play Console から引き上げを申請する） |
| 4 | 値上げのしかた。日本では、同意を求めずに知らせるだけの値上げ（opt-out）が使える。条件は、30 日前にアプリの中で知らせる、基本プランごとに 1 年に 1 回まで、上げ幅は今の値段の 50% か 1 日 17 セントの大きいほうまで | 値上げするとき。アプリに知らせる画面が要る |
| 5 | リアルタイム デベロッパー通知を受けるか（R-18） | 返金の悪用が見えたとき |
| 6 | 片方のアプリで買ったたっぷりプランを、もう片方でも使えるようにするか。アカウントなしでも、買ったアプリが出す使い切りの番号をもう片方に入れれば、同じ定期購入の回数で数えられる（R-16 なので費用は増えない） | 両方を使う人から求められたとき |

リスク:
- 長さの上限は、チャンネルの語り手の文章や根拠が長くなると足りなくなることがある（`input_too_long` の数で見る）
- インストールし直すと、その日の回数が戻る。Integrity の判定に回数の上限があるので大量にはできないが、ゼロにはならない
- Play Integrity は、改造された端末やエミュレータでは通らないことがある。通らないアプリ利用者は自分のキーを使うしかない
- Integrity をすり抜けられた場合、全体の予算まで使われうる（R-10 で止まる）
- 運営の AI が止まると、自分のキーを入れていないアプリ利用者全員が定型文だけになる
- 既定の Qwen3 235B A22B 2507 は、根拠がないときにも年代や由来を言い切ることがある（DeepSeek V3.2 よりやや多い）（AI-ROLES H-6 ① を守り切れない）。出力の機械の確認（H-6 ③）では見つけられないので、通報（AI-ROLES H-11）とモデルの切り替えで対応する

## 関連ドキュメント・参照リンク

- [API-AI-RELAY](API-AI-RELAY.md)
- [AI-ROLES](../overview/ai-roles.md)（H-3・H-6・H-9）
- [API-CHANNEL-PACKAGE](API-CHANNEL-PACKAGE.md)（`guide.length`）
- [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457)
