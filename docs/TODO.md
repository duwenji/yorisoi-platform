# エコシステム TODO

エコシステム全体で残っている作業と、決めることを記録します。アプリだけの作業は各アプリの TODO（[SanpoGuide](https://github.com/duwenji/yorisoi-sanpoguide/blob/main/docs/TODO.md)・[CycleGuide](https://github.com/duwenji/yorisoi-cycleguide/blob/main/docs/TODO.md)）、管理システムの作業は [yorisoi-console の TODO](https://github.com/duwenji/yorisoi-console/blob/main/docs/TODO.md) を参照してください。

## 本番の環境

本番は配備してある: 中継 `https://relay.yorisoi-guide.com/`・タイル `https://tiles.yorisoi-guide.com/`・スタジオ `https://local.yorisoi-guide.com/`・管理システム `https://console.yorisoi-guide.com`（リスト `https://channels.yorisoi-guide.com`、「Yorisoi 公式チャンネル」）。構成と決まりは [console ARCH-001](https://github.com/duwenji/yorisoi-console/blob/main/docs/design/architecture.md)（図 8・A-2・A-17・A-24〜A-28）。両アプリのリリース版は 1.25.0 から本番につながる（実機に Play から入れて、運営の AI の話・今日の残り回数・一言を確かめた、2026-12-05）。

- [ ] 本番の運用で決めること: 配備を GitHub Actions に移すか・本番に出すものの選び方、第三者のチャンネルの受け付けと内蔵のリスト、別のアカウントに移す条件、東京リージョンの停止への備え（console ARCH-001 未決事項 No.7〜10）

## 共通基盤

- [ ] CycleGuide（ECOSYSTEM E-23。要件は [yorisoi-cycleguide の要件定義](https://github.com/duwenji/yorisoi-cycleguide/blob/main/docs/requirements/cycleguide.md)）。段階 1・2 は内部テストに出ている。残りは各アプリの TODO
- [ ] 新しいアプリの雛形と、要望からプロファイル・ルール・プロンプト・組み込みのチャンネルを生成するスキル（CycleGuide の後。ECOSYSTEM E-20）

## 運営の AI（中継）

[API-AI-RELAY](contracts/API-AI-RELAY.md)。中継は開発用（yorisoi-console の `YorisoiAiRelay-dev`）と本番（`YorisoiAiRelay-prod`）を配備しています。両アプリのリリース版は 1.25.0 から本番を使います。

- [ ] 中継のモデルを Claude Haiku 4.5 に切り替えることがあれば、その前にアカウントで Anthropic のユースケースを申告する

## 準備役（その場で調べて話す）

[AGENT](overview/agent.md)・[ウェブの除外リストの決まり](policies/web-exclusion.md)。台帳・除外リスト・季節の観測の配信と中継の用途 `agent`・`hints` は開発用で動いていて、両アプリと審査の見本（validator）に入っています。エミュレータでは、両アプリとも JVM の部品（2.55.0）で散歩・走行の始めに福井市の筋（暦 → 季節）ができ、CycleGuide では雑談の「調べた話」の番に筋の 1 段を出どころを添えて話すのを確かめた。

- [ ] 実機での確認（AC-15）
- [ ] チャンネルの説明に「その場で調べて話します」「自治体などのウェブのページも読みます」を出す（A-10。両アプリ）
- [ ] 「このアプリについて」に気象庁の出典と、編集の責任が運営にあることを書く（A-28。両アプリ）
- [ ] 準備を「Wi-Fi のときだけ」にする設定と、充電中で Wi-Fi の朝によく通る道の市区町村の筋を先に作ること（A-35。両アプリ）
- [ ] 利用者の知らせに、その発言に使った手がかりの出どころを添える（A-50。両アプリ）
- [ ] 審査の警告（使えない場面を書いたもの・準備しないチャンネルの `plan`）と、`sources` を除外リストに照らす確かめ（A-9。yorisoi-console の機械の確認）
- [ ] 運営の画面のエディタに `agent` の欄を足し、`vocabulary.json` に場面と出どころの種類を写す（A-9・A-52。yorisoi-console）
- [ ] 同じ市区町村の筋どうしで、最初の段の事実が重ならないようにする（審査の見本で、筋 2 本がどちらも同じ暦の事実から始まった）
- [ ] プロンプトのファイルの `{{! }}` の中の `ADR-AGENT`・`ADR-RIDING` の参照を、次にプロンプトの版を上げるときに `AGENT`・`RIDING` に直す（両アプリ。ファイルはハッシュで固めているため）
- [ ] 技術チュートリアルの追従

## スポットのタイル

[API-SPOT-TILES](contracts/API-SPOT-TILES.md)。配信は開発用（yorisoi-console の `YorisoiSpotTiles-dev`）と本番（`YorisoiSpotTiles-prod`、`https://tiles.yorisoi-guide.com/`）があり、両アプリのリリース版は 1.25.0 から本番を使います。

- [ ] 技術チュートリアルの追従
- [ ] スポットの Wikidata の情報（[REQ-WIKIDATA](requirements/REQ-WIKIDATA.md)）: バッチ（X-1）、kit-geo（X-2）、両アプリ（X-3・X-4）、技術チュートリアル（X-5）、実機の確認（X-6）
- [ ] 地名の読み（[地名の読み](overview/place-readings.md)。契約は API-SPOT-TILES の「町名の読み」）: 両アプリに入った（platform v2.73.0）。タイルは開発用で `places` を配っている。エミュレータで、北綾瀬・大谷田（両アプリ）と浅草（SanpoGuide）を歩き・走り、記録の置き換えがすべて正しいのを確かめた（大谷田＝おおやた、花川戸＝はなかわど など）。残りは実機で、大谷田などが正しく読まれ、ほかの読みがおかしくなっていないかを聞いて確かめること。浅草のタイルには、別の意味で使うと読みが違う町名（高橋＝たかばし、大島＝おおじま、石原＝いしわら、立川＝たてかわ）があるので、記録で読み違いが出たら `tiles/places.py` の `SKIP` に足す
- [ ] 地域の催し（[REQ-LOCAL-EVENTS](requirements/REQ-LOCAL-EVENTS.md)）: 実機の確認（AC-11）。エミュレータでは、催しの日付を今日に移した仮の配信で、両アプリの雑談・SanpoGuide の予告・記録を確かめた。両アプリ 1.14.0 を内部テストに出している（話し方の決まりの最後の直しはプロンプト SanpoGuide 4.9.2・CycleGuide 0.7.2 で、次の版から）。バッチは開発用で毎週動いている

## 乗り物での移動

[RIDING](overview/riding.md)。見分けの部品（`kit-companion` の `RidingDetector`）と両アプリの話・距離・記録は入っていて、エミュレータで確かめた。

- [ ] 実機の確認（AC-7。両アプリの TODO）

## その場の素材（スタジオ・一言）

[REQ-STUDIO](requirements/REQ-STUDIO.md)・[REQ-NOTES](requirements/REQ-NOTES.md)・[MATERIALS](overview/materials.md)・[API-LOCAL-MATERIALS](contracts/API-LOCAL-MATERIALS.md)。サーバーは開発用（yorisoi-console の `YorisoiLocalMaterials-dev`）だけです。アプリ側の部品は [kit-local-materials](../kit-local-materials/README.md)。

- [ ] 本番の配備（中継の本番の後）。Play のデータ セーフティとコンテンツのレーティングを、各アプリの `docs/operations/play-console.md` のとおりに入れ直す（REQ-STUDIO・REQ-NOTES N-3）
- [ ] 技術チュートリアルの追従

決めること（REQ-STUDIO の未決事項）:
- U-4 端末での文字起こしの精度（屋外・風・自転車）、U-5 聞く設定の既定、U-6 両アプリで一言・スタジオを分けるか、U-7 電池の目標、U-8 CycleGuide のメディアボタンでのいいね
- U-9 スタジオの有料化、U-10 画像・声・映像・即時の配信、U-12 費用の見積もり

## 第三者のチャンネル

- [ ] 関係者ごとの対応案（[関係者の課題と対応案](overview/stakeholder-needs.md)）を承認する
- [ ] 審査にかかる期間の目安と、運営が複数になる場合（承認を 2 人にするか、権限を分けるか）

決めること:
- CHANNELS の未決事項（第三者のチャンネルのカスタマイズ）

## よく通る道

要件は [REQ-FREQUENT-WAYS](requirements/REQ-FREQUENT-WAYS.md)。両アプリに入っている。

- [ ] CycleGuide のプロンプト・パック 0.1.2 の公開（`prompts-v0.1.2`。前に話した見どころの見本 `ride-guide-again` が増える）と、yorisoi-console の validator の追従（今は 0.1.0）
- [ ] 散策の見つけ方の値（300 m）を散歩の記録で確かめる（U-1）

## 位置に紐づく秘密メッセージ

契約は [API-SECRET-MESSAGES](contracts/API-SECRET-MESSAGES.md)（OpenAPI は [api/](contracts/api/README.md)）。接続先は URL で設定し、API に準拠していればサーバーの実装方法・置き場所は問わない。アプリでの実装は各アプリの TODO で進める。

- [ ] 準拠テスト: 任意のサーバーの URL に対して流せるテスト（API-SECRET-MESSAGES の確認観点 V-01〜V-18）。Kotlin（JVM）＋ Tink を想定
- [ ] 参照実装のサーバー（開発・テスト用。技術は自由）

決めること:
- 位置の偽装（位置情報の偽装アプリ）で開けられることへの対策をどこまでやるか
- 公開メッセージの不適切な投稿への対策（通報・削除）。一言の仕組み（通報・自動で隠す・締め出し・置けない区画）を使えるか、MATERIALS U-2 とあわせて決める
- 私有地・危険な場所に置かせない配慮

## 3 秒ごとの Tick

判定を 3 秒ごとにし、オンエアが空いたらチャンネルの `tick` のきっかけ（`idle` を一本化）の素材、なければ雑談・季節の歌を出す（REQ-NEARBY-TALK D-19・D-20・F-14・F-35、REQ-KOYOMI F-42、API-CHANNEL-PACKAGE「語りの合間のきっかけ」）。両アプリ。

- X-1: core-format の `tick`・`idle` の読み替え・`gapMin`・`tick` で使える素材の検査、kit-channel のきっかけの照合（platform）
- X-2: validator とチャンネルの編集画面（yorisoi-console）
- X-3: 3 秒の Tick、オンエア、空いたときの順番、雑談と歌の条件、記録（yorisoi-sanpoguide）
- X-4: X-3 と同じ。信号の近く・速いときに黙る条件は残す（yorisoi-cycleguide）
- X-5: 各アプリの設計・手引き、console の手順書、yorisoi-tutorial の追従

## 話の空白

話の間隔を話し終わりからの「黙る時間」で決め、雑談を取り置き、解説の続きも話す（[REQ-NEARBY-TALK](requirements/REQ-NEARBY-TALK.md) D-7・D-21〜D-24・F-36〜F-41）。両アプリ。

- 実機で、黙る時間（SanpoGuide にぎやか 15 秒・普通 30 秒・静か 4 分、CycleGuide ポタリング 15 秒・ロングライド 60 秒）と続き・取り置きの聞こえ方を確かめる（記録の `said.silenceMs`・`kept`）

## 話の中身と流れ方

共通の枠・話す前に確かめて作り直す仕組み・ひと続きの話（[TALK-QUALITY](overview/talk-quality.md)）。両アプリに入った（platform v2.71.0、SanpoGuide prompts 5.0.0、CycleGuide prompts 0.18.0、中継と validator は開発用に配備済み）。エミュレータで、黙っていた時間の割合は SanpoGuide 70% → 50〜54%（北綾瀬、18 分）、CycleGuide 83% → 63%（大谷田、はじめの 24 分。そのあとポタリングの黙る時間を 25 秒から 15 秒にした）。

- 両アプリの版を内部テストに出す
- 実機で、先に作った解説が着いたときに使われるか（記録の `guide_ahead`。エミュレータの位置には向きがなく、SanpoGuide では確かめられない）、黙っていた時間の割合が 50% 以内か、話が環境と食い違わず聞き疲れしないかを確かめる（AC-4・AC-8・AC-13）
- 送り直しで、環境との食い違いと事実の言い切りを、変える前（SanpoGuide 45 件中 1・5、CycleGuide 72 件中 1・4）と比べる（AC-5・AC-6。`tools/prompt_replay.py`。もとにする記録は SanpoGuide `history-data/sanpoguide-walks-20261129-0727.json` の 1795861194634、CycleGuide `history-data/emu-cycleguide-rides-20261129-0241.json` の 1795917956376）
- 準備役の話の筋の段を、段の間で続けて話す（S-4・AGENT A-40）。まだ入っていない
- 確かめる AI のモデルを Qwen3・Kimi K2.5 とも比べる（U-5）、準備役の指示も共通の枠にするか（U-3）、比べる道具を promptfoo に替えるか（U-9）

## 話の中身を豊かにする

由来・コンセプト・歴史・昔話を話に入れ、名前並べと天気の話を中身のある話に入れ替える（[REQ-RICH-TALK](requirements/REQ-RICH-TALK.md)、承認済）。承認済みの [REQ-SPOT-REFERENCES](requirements/REQ-SPOT-REFERENCES.md)・[REQ-NARRATOR-STYLE](requirements/REQ-NARRATOR-STYLE.md) と合わせて、作る順番 X-1〜X-10 で進める。両アプリ。

- X-5 共通の枠（本文のはじめ・続き 0〜3・参考の文章・言い伝え・確かめ。core-prompt 2.84.0）は済んだ。両アプリ（`SpotRepository.references()` で取り、準備の入力に一言・`site`・`areas`・参考の文章の素材を入れる。参考の文章を AI に渡す・言い伝えの区切り・出典の表示・周りの見どころに一言を付ける・地名と土地の話）、X-6 話しぶりの型（`narrator.styles`・共通の枠の `## 話しぶり` は core-format・core-prompt 2.85.0 で済んだ。両アプリの設定・画面・記録が残り）、X-7 validator、X-8 エミュレータと版、X-9 文書、X-10 実機
- X-8 のエミュレータで、地名と土地の話が同じタイル（5 km 四方ほど）の遠い町（神楽坂・隼町など）を選んでいた。`areas` に位置（`points`）を足し、近いものだけを話すようにした（kit-geo 2.86.0、F-7・F-15・AP-16）。バッチ（console）が `points` を書き、両アプリが `SpotReferences.near()` を使い、開発用のタイルを作り直してから、エミュレータで確かめ直す

## 環境の情報

日の出・日の入り・薄明、太陽で決める時間帯、予報の要約、最高・最低気温と体感温度、風を取り、両アプリの AI に同じ見出しで渡す（[REQ-ENVIRONMENT](requirements/REQ-ENVIRONMENT.md)、承認済）。X-1〜X-5 は済んだ（kit 2.68.0、SanpoGuide prompts 4.20.0、CycleGuide prompts 0.16.0、validator は開発用に配備済み）。残り:
- X-6: 両アプリのエミュレータで確かめ（AC-8）、版を内部テストに出す
- X-7: 実機で夕方から夜にかけて確かめる（AC-9）
- 画面の配色・絵・背景音の時間帯（kit-mood `MoodSource`）も太陽の時刻で決める（2.69.0）。季節の歌の時間帯はアプリで合わせる
- 月・警報・新しい話題は U-1〜U-4

## 共通の検討事項

- **収益化**: 広告、有料プラン、提携。既存の広告 SDK は、位置情報を外部に送らない方針（API-CHANNEL-PACKAGE F-10）と合わないので使わない方向。だれに何を提供し、だれが費用を持つかは[提供価値と事業の検討](overview/value-proposition.md)で検討中
- **有料プラン（P-1）**: 料金の案（[P-1 の料金の案](overview/value-proposition.md#p-1-の料金の案)。たっぷりプラン月 980 円・1 日 200 回、無料 30 回、DeepSeek V3.2）と、上限・購入の確かめ方（[API-AI-RELAY](contracts/API-AI-RELAY.md) R-2・R-14・R-15〜R-23、`POST /v1/plan`）は決まった。始める時期は H-1 を確かめてから。残り:
  - 1 人 1 日あたりの回数の分布（H-9）を、利用者が増えてから見直す。中継が日ごとの分布を 400 日残す（console docs/operations/ai-relay.md「回数の分布を見る」）
  - 売り始めると決めたら作る: 中継（console。`daily-limit-plus`・`POST /v1/plan`・購入の確認の鍵・分布をプランで分ける）、kit-llm（`quota.plan`・`/v1/plan`）、SanpoGuide・CycleGuide（それぞれの商品 `plus`、kit-billing、設定の画面）
- **公開サーバーの負荷**: スポットは運営のタイルを先に使い、Overpass は予備（[スポットのタイル](#スポットのタイル)）。Open-Meteo の公開サーバーは、アプリ利用者が増える前に利用ポリシーを確認し、自前のサーバーや商用のサービスを検討する
