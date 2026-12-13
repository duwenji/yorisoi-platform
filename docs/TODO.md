# エコシステム TODO

エコシステム全体で残っている作業と、決めることを記録します。アプリだけの作業は各アプリの TODO（[SanpoGuide](https://github.com/duwenji/yorisoi-sanpoguide/blob/main/docs/TODO.md)・[CycleGuide](https://github.com/duwenji/yorisoi-cycleguide/blob/main/docs/TODO.md)）、管理システムの作業は [yorisoi-console の TODO](https://github.com/duwenji/yorisoi-console/blob/main/docs/TODO.md) を参照してください。技術チュートリアルは [MAINTENANCE.md](https://github.com/duwenji/yorisoi-tutorial/blob/main/MAINTENANCE.md) のとおり main に追従させるので、機能ごとの「チュートリアルの追従」はここに書きません。

## 本番の環境

本番は配備してある: 中継 `https://relay.yorisoi-guide.com/`・タイル `https://tiles.yorisoi-guide.com/`・スタジオ `https://local.yorisoi-guide.com/`・管理システム `https://console.yorisoi-guide.com`（リスト `https://channels.yorisoi-guide.com`、「Yorisoi 公式チャンネル」）。構成と決まりは [console ARCH-001](https://github.com/duwenji/yorisoi-console/blob/main/docs/design/architecture.md)（図 8・A-2・A-17・A-24〜A-28）。両アプリのリリース版は 1.25.0 から本番につながる。

- [ ] 本番の運用で決めること: 配備を GitHub Actions に移すか・本番に出すものの選び方、第三者のチャンネルの受け付けと内蔵のリスト、別のアカウントに移す条件、東京リージョンの停止への備え（console ARCH-001 未決事項 No.7〜10）

## 共通基盤

- [ ] 新しいアプリの雛形と、要望からプロファイル・ルール・プロンプト・組み込みのチャンネルを生成するスキル（ECOSYSTEM E-20）

## TabiGuide（3 本目のアプリ、ECOSYSTEM E-29）

- [x] core-format に `Activity.TRAVEL`・`AppIds.TABIGUIDE`（マイナー版）
- [x] GitHub に `yorisoi-tabiguide` を作り、要件（REQ-TABIGUIDE）を書く。最初の版は SanpoGuide と同じ機能に、名所を先に話す・よく通る道はオフ・施設に観光案内所とコインロッカー・内蔵の「標準」（旅行者向け）を加える
- [ ] SanpoGuide のアプリ側のコードのうち TabiGuide に要るものを platform に移す（yorisoi-tabiguide docs/design/architecture.md）。段 1（3 つのアプリで共通）は済み。段 2a（`core-walk-prompts`・`kit-walk` の散策の部品・常駐サービス・アプリの組み立て `WalkApplication`・`WalkProfile`）と段 2b（画面・`WalkActivity`）は済み。段 3 の 1 つ目（`WalkProfile` の `facilities`・`frequentWays`・`landmarksFirst`、kit-geo の観光案内所・コインロッカー）は済み。次は TabiGuide の骨組み
- [ ] console: スポットのタイルに観光案内所（`TOURIST_INFO`）とコインロッカー（`LUGGAGE_LOCKER`）を入れる（API-SPOT-TILES。`build.sh` の `tags-filter` と `make_tiles.py` の `FACILITIES`）
- [ ] console: SanpoGuide のプロンプト・パックを `core-walk-prompts` を使う版に上げるとき、validator の `Prompts.Agent.SYSTEM` を `WalkPrompts.Agent.SYSTEM` に直す
- [ ] console: validator にプロンプト・パックと `travel` の見本、中継の `packages`、`appStageVersions`
- [ ] yorisoi-channels: 浅草界隈ガイドの `activities` に `travel` を足した版を申請する
- [ ] Google Play: アプリの作成、内部テスト→クローズドテスト、商品 `plus`、プライバシーポリシー（`site/`）
- [ ] 最初の版のあと、行く前の計画（回る場所を並べる）と地域のデータを先に落とす機能を要件にする。SanpoGuide でも役に立つなら両方に入れる

## 運営の AI（中継）

[API-AI-RELAY](contracts/API-AI-RELAY.md)。中継は開発用（yorisoi-console の `YorisoiAiRelay-dev`）と本番（`YorisoiAiRelay-prod`）。

- [ ] 中継のモデルを Claude Haiku 4.5 に切り替えることがあれば、その前にアカウントで Anthropic のユースケースを申告する

## 準備役（その場で調べて話す）

[AGENT](overview/agent.md)・[ウェブの除外リストの決まり](policies/web-exclusion.md)。

- [ ] プロンプトのファイルの `{{! }}` の中の `ADR-AGENT`・`ADR-RIDING` の参照を、次にプロンプトの版を上げるときに `AGENT`・`RIDING` に直す（両アプリ。ファイルはハッシュで固めているため）

必要が見えてから着手するもの:
- [ ] 準備役の話の筋の段を、段の間で続けて話す（TALK-QUALITY S-4・AGENT A-40）。今は雑談の番ごとに 1 段。実機の記録で、筋の段の間が空きすぎて話がつながらないと分かったら
- [ ] 利用者の知らせに、その発言に使った手がかりの出どころを添える（A-50。kit-channel の `Report` と両アプリ）。今も出どころは発言と一緒に画面に出る。運営に誤りの知らせが届きはじめたら
- [ ] 準備を「Wi-Fi のときだけ」にする設定と、充電中で Wi-Fi の朝によく通る道の市区町村の筋を先に作ること（A-35。両アプリ）。既定はモバイル通信でも準備する。通信量を気にする声が出たら

## 話の中身

- [ ] 散策の見つけ方の値（300 m）を散歩の記録で確かめる（REQ-FREQUENT-WAYS U-1）

決めること:
- 確かめる AI のモデルを Qwen3・Kimi K2.5 とも比べるか（TALK-QUALITY U-5）、準備役の指示も共通の枠にするか（U-3）、比べる道具を promptfoo に替えるか（U-9）
- 月・警報・新しい話題（REQ-ENVIRONMENT U-1〜U-4）

## その場の素材（スタジオ・一言）

[REQ-STUDIO](requirements/REQ-STUDIO.md)・[REQ-NOTES](requirements/REQ-NOTES.md)・[MATERIALS](overview/materials.md)・[API-LOCAL-MATERIALS](contracts/API-LOCAL-MATERIALS.md)。サーバーは開発用と本番（`https://local.yorisoi-guide.com/`）。アプリ側の部品は [kit-local-materials](../kit-local-materials/README.md)。Play のデータ セーフティの見直しは各アプリの TODO。

決めること（REQ-STUDIO の未決事項）:
- U-4 端末での文字起こしの精度（屋外・風・自転車）、U-5 聞く設定の既定、U-6 両アプリで一言・スタジオを分けるか、U-7 電池の目標、U-8 CycleGuide のメディアボタンでのいいね
- U-9 スタジオの有料化、U-10 画像・声・映像・即時の配信、U-12 費用の見積もり

## 第三者のチャンネル

- [ ] 関係者ごとの対応案（[関係者の課題と対応案](overview/stakeholder-needs.md)）を承認する
- [ ] 審査にかかる期間の目安と、運営が複数になる場合（承認を 2 人にするか、権限を分けるか）
- [ ] 大きな素材集（[MATERIALS](overview/materials.md) D-56〜D-61。v2.100.0、3 アプリを内部テストに、管理システムは開発用に配備済み）の残りの確かめ。エミュレータでは、浅草の素材集をファイルのまま取り込み AI の入力に使えることまで確かめた
  - 20MB の素材集を 10 個宣言したチャンネルで散歩し、きっかけの画像が出て、Java heap が素材集のない散歩より 10MB 以上増えない
  - モバイル通信だけで、チャンネルを選ぶと素材集を取り、新しい版をアプリを開いたときに取る。基準で選ぶ素材集は取らない
  - 空きの足りない端末では取らずに知らせが出る。取得の途中で回線を切ると次に取り直し、途中のファイルが残らない
  - 2MB を超える素材集を宣言したチャンネルと、素材集を 6 個宣言したチャンネルが、古い版のアプリで「アプリの更新が必要」と出る
  - 開発用の管理システムで、上限を書いていないアカウントが 51 個目で `limit_reached` になる。20MB の素材集を申請して機械審査を通る
- [ ] チャンネルの仕組みで、チャンネル提供者がプロンプトや設計の工夫で回り込んでいる点を直すか決める。根拠は yorisoi-channels の設計（浅草 A-*・東京 T-*）と[チャンネルの作り方 第 7 部](https://github.com/duwenji/yorisoi-channels/blob/main/docs/tutorial/07-pitfalls.md)
  - チャンネルを場所で絞れない。`regions` は一覧の並びと知らせだけで、地域の外の話し方は語り手の指示に頼る（東京 T-18、直したあとも 72 回中 3 回）。案: アプリが「チャンネルの地域の中か外か」を状況として AI に渡す
  - 特定のスポットを外せない。`spots.skip` は種類だけで、慰霊の場所（神社の種類になる）などは `guide/focus` の指示に頼る（東京 T-13）。案: `spots.skip` に OSM の ID を書けるようにする
  - きっかけの優先順位を決められない。広いスポットは境界から当たり、中の門・塔が案内の間隔で飛ばされる。CycleGuide は前方のいちばん近いスポットを選び、きっかけは同じ距離のときの順番にしか効かない（浅草 A-16・A-19）
  - 地点の題材（`about` が `point`）が、半径の中のすべてのスポットの根拠になる（浅草 A-18）。避けるには `about` を外すしかなく、`<別名>` だけの参照が使えなくなる。案: 地点の題材は地点のきっかけにだけ使う
  - 地点のきっかけで AI の解説（`builtin:ai-guide`）を使えず、きっかけの半径・素材を過ごし方（`walk`・`cycle`・`travel`）ごとに変えられない（浅草 A-7・A-17）
  - 審査の見本に `travel` の場面がない。[審査基準](policies/channel-review.md) 2.7 は `walk`・`cycle` の表だけで、API-CHANNEL-PACKAGE の「過ごし方」は TabiGuide を「作成中」と書いている。TabiGuide を主に考えたチャンネル（東京 T-4）がある。validator の `travel` の見本（上の TabiGuide の欄）とあわせて、審査基準と API-CHANNEL-PACKAGE を直す
  - yorisoi-channels: OSM の ID・タグ・名前を確かめる道具がない。`tools/checker` は形式だけで、「申請の前にもう一度確かめる」が手作業になり、OSM 側の変化（浅草 A-10）に気づけない。案: きっかけと素材の `about` の OSM の ID を引き、今もあるか・どの種類のスポットになるか・`spots.skip` で外れないか・名前が変わっていないかを出す

決めること:
- CHANNELS の未決事項（第三者のチャンネルのカスタマイズ）

## 位置に紐づく秘密メッセージ

契約は [API-SECRET-MESSAGES](contracts/API-SECRET-MESSAGES.md)（OpenAPI は [api/](contracts/api/README.md)）。接続先は URL で設定し、API に準拠していればサーバーの実装方法・置き場所は問わない。アプリでの実装は各アプリの TODO で進める。

- [ ] 準拠テスト: 任意のサーバーの URL に対して流せるテスト（API-SECRET-MESSAGES の確認観点 V-01〜V-18）。Kotlin（JVM）＋ Tink を想定
- [ ] 参照実装のサーバー（開発・テスト用。技術は自由）

決めること:
- 位置の偽装（位置情報の偽装アプリ）で開けられることへの対策をどこまでやるか
- 公開メッセージの不適切な投稿への対策（通報・削除）。一言の仕組み（通報・自動で隠す・締め出し・置けない区画）を使えるか、MATERIALS U-2 とあわせて決める
- 私有地・危険な場所に置かせない配慮

## 共通の検討事項

- **収益化**: 広告、有料プラン、提携。既存の広告 SDK は、位置情報を外部に送らない方針（API-CHANNEL-PACKAGE F-10）と合わないので使わない方向。だれに何を提供し、だれが費用を持つかは[提供価値と事業の検討](overview/value-proposition.md)で検討中
- **有料プラン（P-1）**: 料金の案（[P-1 の料金の案](overview/value-proposition.md#p-1-の料金の案)。たっぷりプラン月 980 円・1 日 200 回、無料 30 回、DeepSeek V3.2）と、上限・購入の確かめ方（[API-AI-RELAY](contracts/API-AI-RELAY.md) R-2・R-14・R-15〜R-23、`POST /v1/plan`）は決まった。試し購入は両アプリで確かめた。始める時期は H-1 を確かめてから。残り:
  - 1 人 1 日あたりの回数の分布（H-9）を、利用者が増えてから見直す。中継が日ごとの分布を 400 日残す（console docs/operations/ai-relay.md「回数の分布を見る」）
  - 売り始めると決めたら、本番の中継にたっぷりプランの上限と購入の確認の鍵を入れ、両アプリの商品 `plus` を本番で出す
- **公開サーバーの負荷**: スポットは運営のタイルを先に使い、Overpass は予備。Open-Meteo の公開サーバーは、アプリ利用者が増える前に利用ポリシーを確認し、自前のサーバーや商用のサービスを検討する
