# ADR-TRAVELGUIDE 旅行者向けの 3 本目のアプリ

## 文書情報

| 項目 | 内容 |
|---|---|
| 文書ID | ADR-TRAVELGUIDE |
| ドキュメント種別 | ADR |
| 対象システム/機能 | 旅行者向けのアプリ（仮の名前 TabiGuide）、platform の `AppIds`・ECOSYSTEM、console の中継・審査・チャンネルの出し分け、Google Play の掲載 |
| 関連Skill | architecture-decision-record |
| 作成日 | 2026-12-08 |
| 作成者 | Claude（開発者との検討） |
| 承認者 | 開発者 |
| ステータス | 検討中 |

## 目的・背景

SanpoGuide は近所の散歩を前提にした名前と掲載で、旅行で来た人が Google Play で「旅行」を探しても見つからない。一方で、旅行者に要る仕組みの多くはすでにある。

- 4 言語（[REQ-LANGUAGES](../requirements/REQ-LANGUAGES.md)。旅行者のために作った）
- 乗り物での移動の見分け（[RIDING](../overview/riding.md)）
- 施設までのルート、周りの見どころと雑談（[REQ-NEARBY-TALK](../requirements/REQ-NEARBY-TALK.md)）、地域の催し
- 旅行で来た人に向けたチャンネル（channels の浅草界隈ガイド A-25〜A-30）

開発者の方針（2026-12-08）:

- 相手は、日本の各地から来る旅行者と、外国から来る旅行者の両方
- 別のアプリにするのは、Google Play で「旅行」の名前で見つかるようにするため
- 費用の持ち方は今と同じ（無料＋たっぷりプラン、[提供価値](../overview/value-proposition.md) P-1）

## スコープ・非スコープ

スコープ:
- アプリの名前・ID・過ごし方（`activities`）
- コードの持ち方（SanpoGuide との分け方）
- 最初の版に入れるものと、あとに回すもの
- Google Play の掲載
- platform・console で足すもの

非スコープ:
- iOS・Web（T-7）
- 旅行者から日ごとにお金を受け取る形、地域（観光協会・DMO）が払う形
- 宿・交通の予約

## 対応元ID（トレーサビリティ）

| 種別 | ID | 内容 |
|---|---|---|
| 決まり | ECOSYSTEM E-20 | 共通部分は、アプリを作りながら直す |
| 決まり | ECOSYSTEM E-22 | 名前と `applicationId` の付け方 |
| 決まり | ECOSYSTEM E-24 | `activities` の値は、そのアプリを作ると決めたときに足す |
| 決まり | ECOSYSTEM E-26 | 審査の見本は過ごし方ごとに代表のアプリ 1 つ |
| 決まり | 提供価値 P-1 | 無料 30 回・たっぷりプラン月 980 円 |
| TODO | エコシステム TODO | 新しいアプリの雛形と、生成のスキル |

## 散歩と旅行の違い

別のアプリで変えるのはここだけにし、ほかは SanpoGuide と同じにする。

| No. | 違い | SanpoGuide | 旅行者向けのアプリ |
|---|---|---|---|
| W-1 | 土地 | 近所。よく通る道がある | はじめての土地。名所を先に話し、解説は「目の前のものの意味」から入る |
| W-2 | 移動 | 歩くのが主、乗り物はたまに | 歩くのと電車・バスをくり返す一日 |
| W-3 | 行く前 | 決めずに出かける | 行きたい場所が決まっていることが多い |
| W-4 | 通信 | オンラインが前提 | 海外の SIM・プリペイドで通信が細いことがある |
| W-5 | 安心 | 損が小さい | トイレ・観光案内所・コインロッカー・両替・マナーの案内が要る |
| W-6 | 届け方 | 日本語の名前で Play | 「旅行」「travel」で Play を探す。宿・観光案内所の QR から入る |

## 決定（案）

| ID | 決定 | 理由 |
|---|---|---|
| T-1 | 名前は **TabiGuide**。リポジトリは `yorisoi-tabiguide`、`applicationId` は `io.github.duwenji.yorisoi.tabiguide`、`AppIds` の値は `tabiguide` | 開発者の決定（2026-12-08）。SanpoGuide にそろえ、日本語の言葉＋Guide にする（E-22）。外国の人にも短く読める |
| T-2 | 過ごし方は **`walk`** のまま。新しい `activities` の値は足さない | 移動の手段は歩くことと乗り物で、SanpoGuide と同じ。`walk` のチャンネル（浅草界隈ガイドなど）がそのまま出る。審査の見本の代表は SanpoGuide のまま（E-26）で、運営の確認は増えない |
| T-3 | コードは**別のリポジトリ** `yorisoi-tabiguide` に置く。SanpoGuide のアプリ側にあるコードのうち TabiGuide に要るものは、platform に移して両アプリで使う。写さない | 開発者の決定（2026-12-08）。旅行の違い（W-1〜W-6）を SanpoGuide の決まりと切り離して育てられる。コードを 2 つに増やさないのは CycleGuide D-4 と同じ |
| T-4 | プロンプト・パックは TabiGuide のものを持ち、公開する（E-18）。中身は SanpoGuide のパックをもとに、はじめての土地の人に向けて書く（W-1）。AI に話させる審査の見本は、`walk` の代表の SanpoGuide のまま | 別のリポジトリのアプリは、それぞれパックを公開する（E-18）。組み立ての確認（E-26 ①）は TabiGuide のパックでも行うが、AI を呼ばないので費用はかからない |
| T-5 | 最初の版は、SanpoGuide と同じ機能に次の既定値を加えたものにする。① 名所を先に話す（スポットの選び方）② よく通る道はオフ ③ 施設に観光案内所・コインロッカーを足す ④ 言語は端末の言語から（REQ-LANGUAGES D-3 のまま）⑤ チャンネルは、TabiGuide に内蔵する「標準」（旅行者向けに書く）と、運営の内蔵のリストの浅草界隈ガイドを最初の選択肢にする | すでにある仕組みの設定で作れる範囲にとどめ、早く Play に出す |
| T-6 | 行く前の計画（W-3、回る場所を並べる）と、地域のデータを先に落とす機能（W-4）は、最初の版のあとに要件（REQ）として決める。SanpoGuide でも役に立つなら両方に入れる | どちらも新しい仕組みで、要件を決めずに入れると、両アプリの決まりがずれる |
| T-7 | iOS・Web は作らない。外国から来る旅行者のうち iPhone の人と、Google Play が使えない中国本土の人には届かないことを、承知のうえで始める | Android だけのエコシステム（platform のキットは Android）。届かない人が多いと分かったら見直す |
| T-8 | お金は SanpoGuide・CycleGuide と同じ: 無料 30 回、たっぷりプラン（月 980 円）を TabiGuide でも別に売る（CycleGuide と同じ形）。商品 ID は `plus` | 開発者の決定（2026-12-08）。Play の購入はアプリごと |
| T-9 | Google Play では、カテゴリを「旅行＆地域」にし、日本語の名前に「旅行」、英語・中国語（簡体字）・韓国語の掲載に「travel」「旅行」「여행」を入れる | 開発者の目的（W-6）。Play の検索は掲載の名前と説明を見る |

## 足すもの

| 場所 | 中身 |
|---|---|
| platform core-format | `AppIds.TABIGUIDE`、`KNOWN` に足す（マイナー版） |
| platform のキット | SanpoGuide のアプリ側にあるコード（散歩の進め方・話の決め方など）のうち TabiGuide に要るものを移す。SanpoGuide もそれを使うように直す |
| yorisoi-tabiguide | 新しいリポジトリ（GitHub）。アプリ・プロンプト・パック・内蔵の「標準」・アイコン・掲載・`tools/play.mjs` |
| console | validator にプロンプト・パックを足す、中継の `packages` に `io.github.duwenji.yorisoi.tabiguide`、`appStageVersions` に `tabiguide` |
| Google Play | 新しいアプリの作成、内部テスト→クローズドテスト（alpha）、テスターの登録、商品 `plus` |
| サイト | プライバシーポリシー（platform `site/`） |
| tutorial | 3 本目のアプリの説明 |

## 見直しの条件

- 旅行の決まりが散歩と合わなくなり、`walk` のチャンネルが TabiGuide でうまく働かないとき（T-2。`activities` に値を足すかを決め直す）
- `walk` の見本を SanpoGuide だけで作ると、TabiGuide の審査で見落としが出たとき（T-4）
- iPhone・中国本土の人に届かないことが、使われ方の妨げだと分かったとき（T-7）

## 未決事項

| No. | 内容 |
|---|---|
| 1 | アイコンの絵の題材。色は今の 2 つのアプリと同じ緑にし、絵で見分ける（開発者の決定、2026-12-08） |
| 2 | 運営の内蔵のリストには北綾瀬の地元住民向けのチャンネルも `walk` で載っており、アプリごとに外せない（E-25）ため、TabiGuide にも出る。そのまま出すか、旅行者向けを上に並べるか、`excludeApps` を足すか |
