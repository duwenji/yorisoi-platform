# エコシステム TODO

エコシステム全体で残っている作業と、決めることを記録します。アプリだけの作業は各アプリの TODO（[SanpoGuide](https://github.com/duwenji/yorisoi-sanpoguide/blob/main/docs/TODO.md)・[CycleGuide](https://github.com/duwenji/yorisoi-cycleguide/blob/main/docs/TODO.md)）、管理システムの作業は [yorisoi-console の TODO](https://github.com/duwenji/yorisoi-console/blob/main/docs/TODO.md) を参照してください。技術チュートリアルは [MAINTENANCE.md](https://github.com/duwenji/yorisoi-tutorial/blob/main/MAINTENANCE.md) のとおり main に追従させるので、機能ごとの「チュートリアルの追従」はここに書きません。

## 本番の環境

本番は配備してある: 中継 `https://relay.yorisoi-guide.com/`・タイル `https://tiles.yorisoi-guide.com/`・スタジオ `https://local.yorisoi-guide.com/`・管理システム `https://console.yorisoi-guide.com`（リスト `https://channels.yorisoi-guide.com`、「Yorisoi 公式チャンネル」）。構成と決まりは [console ARCH-001](https://github.com/duwenji/yorisoi-console/blob/main/docs/design/architecture.md)（図 8・A-2・A-17・A-24〜A-28）。両アプリのリリース版は 1.25.0 から本番につながる。

- [ ] 本番の運用で決めること: 配備を GitHub Actions に移すか・本番に出すものの選び方、第三者のチャンネルの受け付けと内蔵のリスト、別のアカウントに移す条件、東京リージョンの停止への備え（console ARCH-001 未決事項 No.7〜10）

## 実機での確認

エミュレータでは確かめてあり、実機で歩き・走って確かめるもの。両アプリ。

- [ ] 準備役: 散歩・走行の始めに筋ができ、雑談で出どころを添えて話す（[AGENT](overview/agent.md) AC-15）
- [ ] 地名の読み: 大谷田＝おおやた などが正しく読まれ、ほかの読みがおかしくなっていない（[地名の読み](overview/place-readings.md)）。浅草のタイルには、別の意味で使うと読みが違う町名（高橋＝たかばし、大島＝おおじま、石原＝いしわら、立川＝たてかわ）があるので、記録で読み違いが出たら `tiles/places.py` の `SKIP` に足す
- [ ] スポットの Wikidata の情報: 解説シートの説明・創建・文化財・写真（[REQ-WIKIDATA](requirements/REQ-WIKIDATA.md) X-6）
- [ ] 地域の催し: 雑談・SanpoGuide の予告・記録（[REQ-LOCAL-EVENTS](requirements/REQ-LOCAL-EVENTS.md) AC-11）
- [ ] 乗り物での移動: 見分け・話・距離・記録（[RIDING](overview/riding.md) AC-7）
- [ ] 話の空白: 黙る時間（SanpoGuide にぎやか 15 秒・普通 30 秒・静か 4 分、CycleGuide ポタリング 15 秒・ロングライド 60 秒）と続き・取り置きの聞こえ方（記録の `said.silenceMs`・`kept`。[REQ-NEARBY-TALK](requirements/REQ-NEARBY-TALK.md)）
- [ ] 話の中身と流れ方: 先に作った解説が着いたときに使われるか（記録の `guide_ahead`）、黙っていた時間の割合が 50% 以内か、話が環境と食い違わず聞き疲れしないか（[TALK-QUALITY](overview/talk-quality.md) AC-4・AC-8・AC-13）
- [ ] 話の中身を豊かにする: 由来・歴史・昔話が入り、名前並べが減っているか（[REQ-RICH-TALK](requirements/REQ-RICH-TALK.md) X-10。SR AC-11・AC-11）
- [ ] 環境の情報: 夕方から夜にかけて（[REQ-ENVIRONMENT](requirements/REQ-ENVIRONMENT.md) X-7・AC-9）

## 共通基盤

- [ ] 新しいアプリの雛形と、要望からプロファイル・ルール・プロンプト・組み込みのチャンネルを生成するスキル（ECOSYSTEM E-20）

## 運営の AI（中継）

[API-AI-RELAY](contracts/API-AI-RELAY.md)。中継は開発用（yorisoi-console の `YorisoiAiRelay-dev`）と本番（`YorisoiAiRelay-prod`）。

- [ ] 中継のモデルを Claude Haiku 4.5 に切り替えることがあれば、その前にアカウントで Anthropic のユースケースを申告する

## 準備役（その場で調べて話す）

[AGENT](overview/agent.md)・[ウェブの除外リストの決まり](policies/web-exclusion.md)。

- [ ] チャンネルの説明に「その場で調べて話します」「自治体などのウェブのページも読みます」を出す（A-10。両アプリ）
- [ ] 「このアプリについて」に気象庁の出典と、編集の責任が運営にあることを書く（A-28。両アプリ）
- [ ] 準備を「Wi-Fi のときだけ」にする設定と、充電中で Wi-Fi の朝によく通る道の市区町村の筋を先に作ること（A-35。両アプリ）
- [ ] 利用者の知らせに、その発言に使った手がかりの出どころを添える（A-50。両アプリ）
- [ ] 審査の警告（使えない場面を書いたもの・準備しないチャンネルの `plan`）と、`sources` を除外リストに照らす確かめ（A-9。yorisoi-console の機械の確認）
- [ ] 運営の画面のエディタに `agent` の欄を足し、`vocabulary.json` に場面と出どころの種類を写す（A-9・A-52。yorisoi-console）
- [ ] 同じ市区町村の筋どうしで、最初の段の事実が重ならないようにする（審査の見本で、筋 2 本がどちらも同じ暦の事実から始まった）
- [ ] 準備役の話の筋の段を、段の間で続けて話す（TALK-QUALITY S-4・AGENT A-40）
- [ ] プロンプトのファイルの `{{! }}` の中の `ADR-AGENT`・`ADR-RIDING` の参照を、次にプロンプトの版を上げるときに `AGENT`・`RIDING` に直す（両アプリ。ファイルはハッシュで固めているため）

## 話の中身

- [ ] 送り直しで、環境との食い違いと事実の言い切りを、変える前（SanpoGuide 45 件中 1・5、CycleGuide 72 件中 1・4）と比べる（TALK-QUALITY AC-5・AC-6。`tools/prompt_replay.py`。もとにする記録は SanpoGuide `history-data/sanpoguide-walks-20261129-0727.json` の 1795861194634、CycleGuide `history-data/emu-cycleguide-rides-20261129-0241.json` の 1795917956376）
- [ ] 散策の見つけ方の値（300 m）を散歩の記録で確かめる（REQ-FREQUENT-WAYS U-1）
- [ ] 季節の歌の時間帯を、太陽の時刻（kit-mood `MoodSource`）に合わせる（REQ-ENVIRONMENT。アプリ）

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
