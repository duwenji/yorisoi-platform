# エコシステム TODO

エコシステム全体で残っている作業と、決めることを記録します。アプリだけの作業は各アプリの TODO（[SanpoGuide](https://github.com/duwenji/yorisoi-sanpoguide/blob/main/docs/TODO.md)・[CycleGuide](https://github.com/duwenji/yorisoi-cycleguide/blob/main/docs/TODO.md)）、管理システムの作業は [yorisoi-console の TODO](https://github.com/duwenji/yorisoi-console/blob/main/docs/TODO.md) を参照してください。技術チュートリアルは [MAINTENANCE.md](https://github.com/duwenji/yorisoi-tutorial/blob/main/MAINTENANCE.md) のとおり main に追従させるので、機能ごとの「チュートリアルの追従」はここに書きません。

## 本番の環境

本番は配備してある: 中継 `https://relay.yorisoi-guide.com/`・タイル `https://tiles.yorisoi-guide.com/`・スタジオ `https://local.yorisoi-guide.com/`・管理システム `https://console.yorisoi-guide.com`（リスト `https://channels.yorisoi-guide.com`、「Yorisoi 公式チャンネル」）。構成と決まりは [console ARCH-001](https://github.com/duwenji/yorisoi-console/blob/main/docs/design/architecture.md)（図 8・A-2・A-17・A-24〜A-28）。両アプリのリリース版は 1.25.0 から本番につながる。

- [ ] 本番の運用で決めること: 配備を GitHub Actions に移すか・本番に出すものの選び方、第三者のチャンネルの受け付けと内蔵のリスト、別のアカウントに移す条件、東京リージョンの停止への備え（console ARCH-001 未決事項 No.7〜10）

## 共通基盤

- [ ] 新しいアプリの雛形と、要望からプロファイル・ルール・プロンプト・組み込みのチャンネルを生成するスキル（ECOSYSTEM E-20）

## 3 つのアプリの画面と操作をそろえる

TabiGuide の並びと操作を基準にする（開発者の承認）。画面の部品は kit-ui に置き、CycleGuide の写しをなくす。CycleGuide の走行中の決まり（S-1・S-2・F-36、ボタン 56dp、走る前は位置を使わない）は変えない。

- [x] 土台: 押すものの色は時間帯・天気によらず緑にし、雰囲気の色は話のカードの帯だけに使う（夜に暗くするのは続ける）。明朝は話の文とスポットの名前だけ、話の文は 16sp。地図の初期値は淡色（選んだ人の設定は変えない）
- [x] メイン画面の骨組みを kit-ui（`MainFrame`）に移し、3 アプリで使う。要望の「さがす」を地図の右下から終えるボタンの隣へ（文字付き）
- [x] 始める前の「出発の前に」のシートを 3 アプリで使う（ボタンは 1 つ、前回の選び方を覚える）
- [x] スポットのカードを共通に（✕・聞く・読む。CycleGuide の「聞く」はその場所で話した内容の読み直し）
- [x] 記録: 合計のカードと一覧、1 回分の詳しい画面（地図と話）を 3 アプリに。削除は記録の画面の右上
- [x] 設定: 欄の順と「保存」を TabiGuide に合わせる。CycleGuide の走り方の数字は「細かく変える」の中へ
- [x] 言葉: 「近くの見どころ」「◯◯をはじめる・終える・の記録」（散策・街歩き・走行）「チャンネル・リスト」
- [x] 紹介のページとプライバシーポリシーの記録の名前と、CycleGuide の走行の記録の消し方を、新しい画面に合わせる
- [x] 歩いた道を二本の線で描く（行き先への道は今の青い線）
- [x] 4 言語・昼夜・大きい文字をエミュレータで確かめる
- [x] 要件・ストアの画像・手引き・tutorial を直す
- [x] ストアの説明文とフォアグラウンドサービスの申告の動画を、新しい画面に合わせる
- [x] 直した説明文と撮り直した画像を Play に送る

## TabiGuide（3 本目のアプリ、ECOSYSTEM E-29）

- [x] core-format に `Activity.TRAVEL`・`AppIds.TABIGUIDE`（マイナー版）
- [x] GitHub に `yorisoi-tabiguide` を作り、要件（REQ-TABIGUIDE）を書く。最初の版は SanpoGuide と同じ機能に、名所を先に話す・よく通る道はオフ・施設に観光案内所とコインロッカー・内蔵の「標準」（旅行者向け）を加える
- [x] SanpoGuide のアプリ側のコードのうち TabiGuide に要るものを platform に移す（yorisoi-tabiguide docs/design/architecture.md）。段 1（3 つのアプリで共通）は済み。段 2a（`core-walk-prompts`・`kit-walk` の散策の部品・常駐サービス・アプリの組み立て `WalkApplication`・`WalkProfile`）と段 2b（画面・`WalkActivity`）は済み。段 3 の 1 つ目（`WalkProfile` の `facilities`・`frequentWays`・`landmarksFirst`、kit-geo の観光案内所・コインロッカー）と TabiGuide の骨組みは済み
- [x] console: スポットのタイルに観光案内所（`TOURIST_INFO`）とコインロッカー（`LUGGAGE_LOCKER`）を入れる（API-SPOT-TILES。`build.sh` の `tags-filter` と `make_tiles.py` の `FACILITIES`）
- [x] console: validator の準備役の見本は `WalkPrompts.Agent.SYSTEM` を使う（SanpoGuide・TabiGuide）
- [x] console: validator にプロンプト・パックと `travel` の見本、中継の `packages`、`appStageVersions`
- [x] yorisoi-channels: 浅草界隈ガイドの `activities` に `travel` を足した版（本番は版 7）
- [x] Google Play: アプリの作成、内部テスト→クローズドテスト、商品 `plus`、プライバシーポリシー（`site/`）
- [ ] 最初の版のあと、行く前の計画（回る場所を並べる）と地域のデータを先に落とす機能を要件にする。SanpoGuide でも役に立つなら両方に入れる

## 運営の AI（中継）

[API-AI-RELAY](contracts/API-AI-RELAY.md)。中継は開発用（yorisoi-console の `YorisoiAiRelay-dev`）と本番（`YorisoiAiRelay-prod`）。

- [ ] 中継のモデルを Claude Haiku 4.5 に切り替えることがあれば、その前にアカウントで Anthropic のユースケースを申告する
- [ ] 確かめる AI を Qwen3 にしたあと、先に作った話・取り置きの雑談の指摘と作り直しの前後、近づいてから作る解説で除いた文を記録で見る（TALK-QUALITY U-5）。資料にある文を除きすぎる・見逃しが多いときは、`model-review` を Haiku 4.5 に戻すか、確かめる指示（`common/review`）に「資料の言い回しを変えただけの文は問題にしない」を足す
  - 2026-12 の記録を元の依頼文の根拠と照らした。C-2（参考の文章にある事実は引用で残す）の前は、資料の多いスポット（昌平橋・浅草寺）で、指摘した事実の文の約半分と、1 回だけ確かめる解説で除いた 34 文のうち 14 文が資料にあった。C-2 のあとのエミュレータの記録では、指摘した 32 文・除いた 27 文とも資料にない文だった。見逃しは残る（「平公雅は駒形橋を架けた」）。今は Qwen3 のままにし、SanpoGuide 1.35.0・CycleGuide 1.35.0・TabiGuide 1.8.0 の実際の散歩の記録で、S-10 と一緒に見直す

## 準備役（その場で調べて話す）

[AGENT](overview/agent.md)・[ウェブの除外リストの決まり](policies/web-exclusion.md)。


必要が見えてから着手するもの:
- [ ] 準備役の話の筋の段を、段の間で続けて話す（TALK-QUALITY S-4・AGENT A-40）。今は雑談の番ごとに 1 段。実機の記録で、筋の段の間が空きすぎて話がつながらないと分かったら
- [ ] 利用者の知らせに、その発言に使った手がかりの出どころを添える（A-50。kit-channel の `Report` と両アプリ）。今も出どころは発言と一緒に画面に出る。運営に誤りの知らせが届きはじめたら
- [ ] 準備を「Wi-Fi のときだけ」にする設定と、充電中で Wi-Fi の朝によく通る道の市区町村の筋を先に作ること（A-35。両アプリ）。既定はモバイル通信でも準備する。通信量を気にする声が出たら

## 話の中身

- [ ] 根拠で満ちた話（開発者の方針 2026-12-22、承認済）。段 1（platform 2.120.0・2.120.1、3 アプリに入った。確かめる AI は参考の文章にある事実を引用で残す C-2）は済み。流し直しの比べ（P-12・AC-16）は開発者の指示で 1% の見本だけ
  - 段 2: タイルのバッチで根拠を増やす（REQ-SPOT-REFERENCES X-9 の F-26〜F-28、REQ-WIKIDATA F-31、REQ-REQUESTS F-4 の用事の層のタグ）。アプリの読み（kit-geo の情報源 `municipal-park`・`osm-board`、用事の層の Wikidata の値を向かう先の紹介へ）は platform 2.121.0。バッチの説明板・公園一覧は yorisoi-console に入った。位置で探す Wikipedia の記事（F-26）は、中継がアプリの要求をきっかけに調べる形にした（F-29〜F-37）。中継の `POST /v1/refs`・関数・管理システムの一覧（X-10）は yorisoi-console に入り、開発用に配備して切り替えを入れた。アプリの呼び出し（X-11）は platform 2.122.0 で、3 アプリの main に入った。X-12 の本番の切り替え（Parameter Store `/yorisoi-ai-relay/prod/refs-on-request` の `on`）は入れた。本番のタイルに説明板・公園一覧が入った。3 アプリは SanpoGuide 1.35.0・CycleGuide 1.35.0・TabiGuide 1.8.0 をクローズドテストまで出した
  - 段 3: 準備役の公式サイト（AGENT A-58・A-59）は platform 2.123.1 で、3 アプリの main に入った（橋・駅の公式サイト、向かう先の店の公式サイトから事実だけ、台帳のない町でも公式サイトがあれば調べる。公式サイトはアプリが準備の前に読む）。CycleGuide は向かう先の調べものを RideService から渡す
  - 段 4: 根拠の物差し（TALK-QUALITY S-10）は `tools/prompt_replay.py metrics` に入った。段 1〜3 を変える前の 2026-12 の記録では、根拠の少ない解説が 25〜62%。SanpoGuide 1.35.0・CycleGuide 1.35.0・TabiGuide 1.8.0 の記録で測り、15% より多ければ検索を考える（P-16）
- [ ] 散策の見つけ方の値（300 m）を散歩の記録で確かめる（REQ-FREQUENT-WAYS U-1）
  - 2026-12 の実際の散歩 10 回（SanpoGuide・TabiGuide）で値を変えて流すと、300 m・3 回で家の近くの朝の道（396 m）が 3 回目に道になり、500 m では見つからない。今は 300 m のままにする。両端の 200 m ずつを使わないので、400 m より短い散歩からは道ができない（10 回のうち 3 回）。手元の記録の多くはエミュレータの確認なので、SanpoGuide で実際に歩いた記録がたまってから見直す
- [ ] チャンネルの好みの曲（`songs.prefer`。曲の ID を 1〜10 個。雑談の番で季節の歌を選ぶとき、季節の合う曲のうち好みの曲を +2 点にする）を [API-CHANNEL-PACKAGE](contracts/API-CHANNEL-PACKAGE.md) に足すか決める。場所と結んだ歌の記録（REQ-NEARBY-TALK F-35 の `why`）を見て、要ると分かったら。流さない曲の指定（`songs.skip`）は、古いアプリで効かず制限が緩むので足さない
- [ ] 季節の歌の前の一言と歌碑の話を記録で見る。英語が混ざる（SanpoGuide の「tonight」）・曲名を言わない・資料にないことを足す（花の碑の元の題名・享年）が続くようなら、プロンプトか確かめる AI で直す
- [ ] 冬の晴れた夜は、季節の歌が「冬の夜」と「ペチカ」の交互になる。冬の夜に合う曲を足すか決める
- [ ] 英語の話で、日本の人名の読みを取り違えることがある（浅草寺の「檜前」を Hinokuma でなく Hijikata と話した）。参考の文章に出てくる人名の読みを渡せるかを調べる（[place-readings.md](overview/place-readings.md) は地名だけ）

決めること:
- 準備役の指示も共通の枠にするか（TALK-QUALITY U-3）、比べる道具を promptfoo に替えるか（U-9）
- 月・警報・新しい話題（REQ-ENVIRONMENT U-1〜U-4）

## アプリ利用者の要望

- [ ] [REQ-REQUESTS](requirements/REQ-REQUESTS.md)（承認済。食事・コンビニ・トイレなどの要望を型に直し、地図のデータから候補を探して話し、道を描く。段 1 はボタンだけ、段 2 で音声・文字の自由入力）を作る。順番は REQ の「作る順番」
  - X-1〜X-3 と X-4 の配布は済み（kit-requests・kit-geo `placesFor`、タイルの用事の層 `errands` は開発用と本番の両方、platform 2.115.0。SanpoGuide 1.33.0・CycleGuide 1.33.0・TabiGuide 1.6.0 をクローズドテストまで。CycleGuide は止まっているときだけボタン）
  - 段 3（候補へ向かう間と着いたときの声かけ、向かう先の紹介、向かう間の語りの控え方。D-12〜D-20・F-25〜F-40）は承認済み。X-8（道の合図・声かけの定型文・話す順番、platform 2.119.0）と X-9（向かう先の紹介と着いたときの情報、platform 2.120.0。紹介は根拠で満ちた話の段 1 と同じ版）は済み。X-10（向かう間は道から 50 m 以内のスポットだけ・新しい雑談なし、着いたあとは安全の知らせだけ、その間は記録の `quiet_start`・`quiet_end`（`why`）で黙っていた時間の割合から除く、紹介の根拠と間に合ったかの記録）は platform 2.124.0（kit-geo `DestinationFocus`・kit-walk）で、3 アプリの main に入った（CycleGuide の走行、集計道具の向かう先の数）。X-11 のエミュレータの確認（AC-12）は 3 アプリで済み。SanpoGuide 1.35.0・CycleGuide 1.35.0・TabiGuide 1.8.0 をクローズドテストまで出した。残りは実機での確認（AC-13、開発者）
  - X-4 の残り: 利用者の記録がたまったら、種類の表を見直す（U-6）。3 アプリの記録の集計道具（SanpoGuide・TabiGuide の `analyze_walks.py`、CycleGuide の `analyze-rides.py`）で要望を数える
  - 段 2（音声・文字の自由入力）の配布は済み（X-5〜X-7。core-prompt `common/request/system`、中継の `kind: request` は開発用と本番の両方、platform 2.117.1。SanpoGuide 1.34.0・CycleGuide 1.34.0・TabiGuide 1.7.0 をクローズドテストまで。エミュレータで 3 アプリの英語の文を確かめた）
  - 実機で日本語の文字と声で頼めることを確かめた（AC-8）
  - 要望の様子の幅は地図のボタンの列の手前まで（platform 2.117.2）。声を英語・中国語でも聞く（端末の音声認識の呼び名で頼み、ない言語は取り寄せる。2.118.0）。SanpoGuide 1.35.0・CycleGuide 1.35.0・TabiGuide 1.8.0 で配った

## その場の素材（スタジオ・一言）

[REQ-STUDIO](requirements/REQ-STUDIO.md)・[REQ-NOTES](requirements/REQ-NOTES.md)・[MATERIALS](overview/materials.md)・[API-LOCAL-MATERIALS](contracts/API-LOCAL-MATERIALS.md)。サーバーは開発用と本番（`https://local.yorisoi-guide.com/`）。アプリ側の部品は [kit-local-materials](../kit-local-materials/README.md)。Play のデータ セーフティの見直しは各アプリの TODO。

決めること（REQ-STUDIO の未決事項）:
- U-4 端末での文字起こしの精度（屋外・風・自転車）、U-5 聞く設定の既定、U-6 両アプリで一言・スタジオを分けるか、U-7 電池の目標、U-8 CycleGuide のメディアボタンでのいいね
- U-9 電気通信事業法の確かめと、たっぷりプランでスタジオを消すか、U-10 画像・声・映像・即時の配信、U-12 費用の見積もり

出してよいチャンネル提供者の指定と、対価のあるスタジオ（REQ-STUDIO D-27〜D-36。この順に進める）:
- [x] yorisoi-console の配信（指定のあるスタジオを新しい種類でだけ返す）を、開発用と本番に配備する。**アプリより先**: 知らない種類を頼まれた古いサーバーは 400 を返し、そのアプリにはスタジオも一言も届かなくなる
- [ ] yorisoi 2.134.0（指定の判定、「広告です」の表示）を 3 アプリで配る（main には入っている）。`studio-ad` は頼まないまま（`WalkProfile.studioAds` は切）
- [ ] 3 アプリ: 送る情報と送り先を公表する画面（有料プランを先に売るなら、その前）。部品は yorisoi 2.135.1（3 アプリの main は 2.135.0。版を上げるとき、CycleGuide は送らない `SPOT_TEXTS` を `RIDE_DATA_SENT` から外す）。中身を総務省の窓口か専門家に確かめるのは、たっぷりプランの販売か、対価のあるスタジオの受け付けの、早いほうの前（REQ-STUDIO U-9 ①）
- [ ] SanpoGuide・TabiGuide で `studioAds` を入れて配る。同時に、Google Play の「広告を含む」の申告、初めての説明と設定の文（広告も読み上げること）、紹介ページとプライバシーポリシーの広告の文
- [ ] 行き渡ってから、yorisoi-console の画面: 範囲の指定、対価の申告、指定されたチャンネル提供者の数の画面、決まりの版の同意の取り直し
- [ ] 同時に、[スタジオの決まり](policies/studio-rules.md)を版 3 にする: 対価の申告、範囲の指定と指定先が公開の情報になること、2.4 を「運営は料金を取らない」に直す

## 第三者のチャンネル

- [ ] 関係者ごとの対応案（[関係者の課題と対応案](overview/stakeholder-needs.md)）を承認する
- [ ] 審査にかかる期間の目安と、運営が複数になる場合（承認を 2 人にするか、権限を分けるか）
- [ ] 大きな素材集（[MATERIALS](overview/materials.md) D-56〜D-61。v2.100.0、3 アプリを内部テストに、管理システムは開発用に配備済み）の残りの確かめ。エミュレータでは、浅草の素材集をファイルのまま取り込み AI の入力に使えることまで確かめた
  - 20MB の素材集を 10 個宣言したチャンネルで散歩し、きっかけの画像が出て、Java heap が素材集のない散歩より 10MB 以上増えない
  - モバイル通信だけで、チャンネルを選ぶと素材集を取り、新しい版をアプリを開いたときに取る。基準で選ぶ素材集は取らない
  - 空きの足りない端末では取らずに知らせが出る。取得の途中で回線を切ると次に取り直し、途中のファイルが残らない
  - 2MB を超える素材集を宣言したチャンネルと、素材集を 6 個宣言したチャンネルが、古い版のアプリで「アプリの更新が必要」と出る
  - 開発用の管理システムで、上限を書いていないアカウントが 51 個目で `limit_reached` になる。20MB の素材集を申請して機械審査を通る
- [ ] [REQ-CHANNEL-CONTROLS](requirements/REQ-CHANNEL-CONTROLS.md)（承認済。チャンネル提供者の回り込みのうち 5 点: 地域の外・ID で外す・きっかけの優先・地点の題材・地点の AI の解説と過ごし方ごとのきっかけ）を作る。順番は REQ の「作る順番」
  - 段 1〜5 と、段 6 の AC-2〜AC-6 は済み（エミュレータ）。浅草界隈ガイド（版 7）・東京めぐりガイド（版 4）は本番に載っている
  - AC-1 が通らない。東京めぐりガイドで鎌倉の 6 場面を DeepSeek V3.2 と Haiku 4.5 で 6 回ずつ流すと、東京・江戸の話が 72 回中 8 回（地域の外の行がないと 13 回）。ほとんどが自転車の案内（名前だけの夷堂橋）で、「江戸城の外堀の橋」のように東京にいると思い込む。スポットの案内の依頼文に、いまいる場所が入っていないため。案内の依頼文に「いまいるあたりの町: 神奈川県鎌倉市雪ノ下」を足すと 72 回中 2 回で、残りは年代の作り話（「江戸時代から続く石橋」）だった。地域の外のとき、案内の依頼文にいまいるあたりの町と市区町村を入れるか決める（町の名前はタイルの `areas`・`places` から。市区町村をどこから取るかも決める）
- [ ] [REQ-AREA-MATERIALS](requirements/REQ-AREA-MATERIALS.md)（承認済。町・川・街道を題材にした素材、素材集 30 個・`regions` 64 個、開発者のアカウントの上限 100・100）を作る。順番は REQ の「作る順番」。1〜4 と 5 の管理システムは済み（yorisoi 2.108.0、管理システムは開発用・本番に配備、3 アプリのプロンプトは SanpoGuide 6.2.0・CycleGuide 0.24.0・TabiGuide 0.4.0）。審査基準（F-17）も済み。残りは運営の上限（F-15）・6・7。使うのは yorisoi-channels の東京の水と治水（WATER-DESIGN）で、川・施設の素材集とエリアの素材集への追記はできている。申請は F-15 のあと
- [ ] OSM で今戸神社（`way/1297460706`）の `name` が「Кошкин храм 今戸神社」になっている。アプリの地図と AI にこの名前で渡る。OSM を直すか決める（yorisoi-channels の `tools/checker` の `osm` で見つけた）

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

- **有料プラン（たっぷりプラン）**: 上限と購入の確かめ方は [API-AI-RELAY](contracts/API-AI-RELAY.md) R-2・R-14〜R-23、`POST /v1/plan`。試し購入は SanpoGuide と CycleGuide で確かめた。値段と売り始める時期は yorisoi-business（非公開）で決める。残り:
  - 売り始めると決めたら、本番の中継にたっぷりプランの上限と購入の確認の鍵を入れ、各アプリの商品 `plus` を本番で出す
- **公開サーバーの負荷**: スポットは運営のタイルを先に使い、Overpass は予備。Open-Meteo の公開サーバーは、アプリ利用者が増える前に利用ポリシーを確認し、自前のサーバーや商用のサービスを検討する。Open-Meteo の無料版は、定期購入か広告のあるアプリでは使えない（利用規約の Non-Commercial Use）。たっぷりプランの販売か、対価のあるスタジオの取得の、早いほうの前に移す
