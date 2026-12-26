# kit-geo

スポット・ルート・写真・天気・地図の部品です（Android）。

## スポット検索のキャッシュ

スポットと施設は、運営のタイル（[`SpotTiles`](#運営のタイルspottiles)）を渡していればそれを先に使い、なければ OpenStreetMap の公開の Overpass サーバーに問い合わせて探します（`OverpassClient`）。公開のサーバーはよく混んでいて、成功しても 20〜30 秒かかり、3 つのサーバーすべてで失敗することもあります。そこで `SpotRepository` に `SpotCache` を渡すと、近くで取った答えを端末に残して使い回します。OpenStreetMap のデータはゆっくりとしか変わらないので、数日前の答えでも散歩には十分です。

```kotlin
val spots = SpotRepository(
    OverpassClient(),
    shops = { /* いまのチャンネルが探すお店の種類 */ },
    cache = SpotCache(File(context.cacheDir, "spots")),
)
```

`cache` を渡さないと、キャッシュを使わずに検索します（失敗したあとに待つのは同じ）。

使う人が設定で変えられるように、次の 2 つを関数で渡せます。検索のたびに読みます。

| 引数 | 既定 | 意味 |
|---|---|---|
| `useCache` | `{ true }` | `false` のあいだは、残した答えを使わず、新しい答えも残さない。残っている答えは消さない（消すのは `SpotCache.clear()`） |
| `freshMs` | `{ SpotCache.FRESH_MS }`（7 日） | そのまま使う答えの新しさ。90 日（`SpotCache.MAX_AGE_MS`）までに切り詰める |

### 検索のしかた

位置が届くたびに、次の順に決めます。

1. 表示中の答えの中心から 500m 以内で、お店の種類が同じなら、何もしない
2. 500m 以内に、同じお店の種類で 7 日（`freshMs`）以内の答えが残っていれば、それを表示する。サーバーには問い合わせない
3. 失敗したあとの待ち時間の間なら、1,000m 以内に残っている答えを表示して終わる
4. 500m 以内に `freshMs` より古い答えが残っていれば、それをすぐに表示しておき、サーバーに問い合わせる
5. 問い合わせが成功したら、その答えを表示して残す
6. すべてのサーバーで失敗したら、1,000m 以内に残っている答えを表示し、例外を投げる

1 回の検索は、スポットを中心から 1,000m（`OverpassClient.SPOT_RADIUS_M`、最大 150 件）、施設と信号を 600m、お店を 400m、ベンチと自動販売機を 250m で探します（[REQ-NEARBY-TALK](../docs/requirements/REQ-NEARBY-TALK.md) F-1）。1,000m を超えて離れた答えは、その場所のスポットを含まないので使いません。半径が 600m だったころに残した答えは使いません（ファイル名に半径が入る）。

スポットの種類は、史跡・名所・博物館・展望スポット・アート・ギャラリー・礼拝所・公園・庭園・自然のほかに、名前のある駅・橋・坂・図書館・劇場です。坂や橋は道のウェイが何本にも分かれ、駅は路線ごとに点があるので、同じ名前・同じ種類で 300m 以内のものは 1 つのスポットにまとめます（線はすべて持つ。ID は小さいほう）。

`onLocation(location, forceRefresh = true)`（画面の「再検索」）は、2 と 3 を飛ばして必ず問い合わせます。

### 速く動くアプリ（自転車など）

作るときに次の 3 つを渡せます。どれも既定は散歩のときと同じです。

| 引数 | 既定 | 意味 |
|---|---|---|
| `searchCenter` | 位置そのもの | 位置から、検索の中心を決める。速く動くアプリは、進む向きの少し先の点にする（`RouteGeometry.destination`・`bearingDeg`）。上の「中心から 500m」も、この中心で数える |
| `signals` | `false` | `true` なら、信号（OSM の `highway=traffic_signals`）の位置も 600m 以内で探し、`trafficSignals` に出す。信号の近くで話さないアプリ用。信号ありの答えと信号なしの答えは、別のものとして残す |
| `facilityKinds` | `FacilityKind.WALK` | 探す施設の種類。散歩はトイレ・水飲み場・自動販売機・休憩所・ベンチ（ベンチと自動販売機は 250m 以内だけ）。自転車のアプリは、駐輪場・コンビニ・自転車店・空気入れ（`bicycle_repair_station` で `service:bicycle:pump=yes` のもの、`compressed_air`）も選べる。旅行のアプリは `FacilityKind.TRAVEL`（散歩の種類に、観光案内所 `tourism=information` で `information=office` と、コインロッカー `amenity=luggage_locker` を足したもの）。散歩の種類のときだけ、選べるようになる前に残した答えをそのまま使う。ほかの種類の答えは別のものとして残す |

### 失敗したあとに待つ

すべてのサーバーで失敗したら、次の問い合わせまで待ちます。待つ時間は、続けて失敗した回数で延ばします。

| 続けて失敗した回数 | 次に問い合わせるまで |
|---|---|
| 1 | 30 秒 |
| 2 | 1 分 |
| 3 | 2 分 |
| 4 以上 | 5 分 |

成功すると、回数は 0 に戻ります。待つのは、混んでいるサーバーに、位置が届くたびに問い合わせ直して負荷をかけないためです。

上の表は既定の値（`SpotRepository.RETRY_DELAYS_MS`）です。速く動くアプリは `retryDelaysMs` で短くできます。5 分待つと自転車は 1 km ほど進み、残っている答えを使う範囲（500m）を出てしまうためです。

### 残す答え

| 項目 | 値 |
|---|---|
| 1 件 | 1 回の検索の答え（Overpass の JSON そのまま）。ファイル名に、検索の中心・取った時刻・お店の種類・信号を含むか |
| そのまま使う | 7 日以内（`freshMs`。既定は `SpotCache.FRESH_MS`） |
| 残す期間 | 90 日（`SpotCache.MAX_AGE_MS`）。過ぎたものは、次に残すときに消す |
| 大きさ | 合計 10MB まで（`SpotCache.MAX_BYTES`）。超えたら古い順に消す |
| 重なり | 新しい答えを残すとき、同じお店の種類で中心が 150m 以内の古い答えは消す |

お店の種類はチャンネルによって違うので、種類の組が同じ答えだけを使います。信号を含むかどうかも同じものだけを使います。

残した答えから、使った人がおおよそどこを歩いたかが分かります。アプリは、散歩の記録を消すときに `SpotCache.clear()` で一緒に消してください。置き場所は `cacheDir` にして、端末の空きが少ないときは OS が消せるようにします。

### 記録

`SpotRepository.source` は、表示中のスポットをどこから得たかです。

| 値 | 意味 |
|---|---|
| `NETWORK` | いま Overpass から |
| `CACHE` | 7 日（`freshMs`）以内に残した答え |
| `STALE` | `freshMs` より古い答え（問い合わせ中） |
| `FALLBACK` | 問い合わせの失敗、または待ち時間の間に使った、残っている答え |
| `TILES` | 運営のタイル。少なくとも 1 枚をいま配信に問い合わせた（200 か 304） |
| `KEPT_TILES` | 端末に残っている運営のタイル。問い合わせなかった（新しいか、配信に問い合わせられなかった） |

`onLocation` は、その呼び出しで表示するスポットを入れ替えたときに true を返します。位置が続けて届くと、呼び出しは前の問い合わせが終わるのを待ちます。`SpotRepository.updates`（入れ替えた回数）を前後で比べると、ほかの呼び出しの入れ替えまで数えてしまうので、記録には戻り値を使ってください。

`SpotRepository.searchedAt` は、最後に Overpass に問い合わせた中心です（答えがあったかどうかに関わらない）。すべてのサーバーで失敗したときの `IOException` のメッセージには、サーバーごとの失敗（ホスト名・HTTP の状態または例外の名前・かかった時間）が並びます。

## 運営のタイル（`SpotTiles`）

運営が週に 1 回、OpenStreetMap から作って配るタイル（[API-SPOT-TILES](../docs/contracts/API-SPOT-TILES.md)）を、Overpass より先に使います。`SpotRepository` に `tiles` を渡すと有効になります。渡さなければ Overpass だけを使います。

```kotlin
val spots = SpotRepository(
    OverpassClient(),
    shops = { /* いまのチャンネルが探すお店の種類 */ },
    cache = SpotCache(File(context.cacheDir, "spots")),
    tiles = SpotTiles(baseUrl = /* 配信の基点（BuildConfig） */, userAgent = "SanpoGuide/1.7.0"),
)
```

- 検索の中心から 1,000m の円にかかるタイル（geohash 5 桁、約 4km × 5km。1〜4 枚）を使い、端末で Overpass の検索と同じ距離（スポット 1,000m、施設と信号 600m、ベンチと自動販売機 250m、お店 400m）・同じ種類（`shops`・`facilityKinds`・`signals`）に絞る。輪郭のあるスポットは輪郭までの距離で数える
- お店の層は、`shops` が空でないときだけ取る
- タイルは `SpotCache` のフォルダの `tiles/` に残す（合計 30MB まで）。`freshMs` 以内のタイルは問い合わせずに使い、古ければ ETag を付けて問い合わせ直す（変わっていなければ 304）。問い合わせられなければ 90 日まで使う。`useCache` が `false` のあいだは端末に残さず、アプリが動いている間だけメモリに置く。`SpotCache.clear()` でタイルも消える
- 1 枚でもタイルが使えないとき（配信が止まっていて残ってもいない、範囲外の 404、読めないタイル）は、その検索は上の「検索のしかた」のとおり Overpass に問い合わせる。404 のタイルは、アプリが動いている間は問い合わせ直さない
- 配信に送るのは URL（層とタイルの名前）・`If-None-Match`・`userAgent` だけ

## スポットの情報（`SpotFacts`）と Wikidata

タイルのスポットには、結び付いた Wikidata の項目の値（`Poi.wikidata`、`SpotWikidata`）が入っています（[REQ-WIKIDATA](../docs/requirements/REQ-WIKIDATA.md)）。Overpass から取ったスポットは `null` で、`Poi.fromTile` が `false` です。

- `SpotFacts.of(poi)`: 解説シートと AI の手がかりに使う行。OSM のタグを先にし、OSM にない行だけを Wikidata の値（説明・種類・創建・文化財・創設者・設計・読み・Wikipedia・公式サイト）で埋める。Wikidata の種類のうち、スポットの種類（`Poi.category`）と同じものは出さない
- `Poi.notability`: 日本語版 Wikipedia の記事（OSM の `wikipedia` タグか Wikidata）があれば 2、ほかの言語や Wikidata への結び付きだけなら 1。国の文化財の指定（OSM の `heritage` が 1・2、または Wikidata の国宝・重要文化財・史跡・名勝・天然記念物・世界遺産など）で 1、主要な種類で 1 を足す
- `SpotPhotos`: 写真のファイルは OSM のタグ → Wikidata の画像の順に探す。タイルのスポットでは Wikidata に問い合わせない。Overpass から取ったスポットだけ、今までどおり項目の画像（P18）を問い合わせる
- スポットを後のために残すアプリは、`SpotFacts.KEYS` のタグと `SpotWikidata.toJson()` を残し、`SpotWikidata.fromJson` で読み戻す

## 地名の読み（`NearbyResult.readings`）

読み上げで地名を土地の読みで読ませるための表です（[地名の読み](../docs/overview/place-readings.md)）。

- `SpotTiles` は `base` のタイルの `places`（町名と読み）を読み、`NearbyResult.places` にまとめる。タイルをまたいで同じ町名に読みが 2 つあれば除く
- `NearbyResult.readings()`: 周りのスポットの読み（`SpotFacts.reading`）を、そのスポットの名前に。そのあとに町名の読み。同じ名前はスポットの読みを先にする（`NameReading.fromSpot`）
- `SpotRepository.readings`: 画面に出した答えの読みの表。アプリはこれを kit-voice の `Readings` にして `Speaker.readings` に渡す

## 周りの見どころ（`NearbyHighlights`）

要件は [REQ-NEARBY-TALK](../docs/requirements/REQ-NEARBY-TALK.md) F-6・F-7。取ったスポットから、AI に「周りに何があるか」として渡すものを選びます。

- `pick(spots, here, headingDeg, exclude, prefer, skip)`: 1,000m 以内から最大 6 件（`MAX`）。`exclude`（今回の散歩・走行で話したもの、今解説しているもの）と `skip` の種類は除く。並べ方は `prefer` の種類 → 注目度（`Poi.notability`）の高い順 → 近い順
- 1 件は `NearbyHighlight`: スポット・距離（50m 単位。50m より近くても 50m）・方角（8 方位: 北・北東・…）・進む向きから見た側（`relativeDirection`: 前方・右手・左手・後ろ。`headingDeg` がなければ null）
- 距離は、輪郭のあるスポットは輪郭まで、ないものは点まで

## 近くの催し（`LocalEvents`）

要件は [REQ-LOCAL-EVENTS](../docs/requirements/REQ-LOCAL-EVENTS.md) F-23〜F-27・F-30。運営のタイルの `events` の層（[API-SPOT-TILES](../docs/contracts/API-SPOT-TILES.md) の「催しの層」）から、自治体のオープンデータの催しを取り、話すものを選びます。

- `SpotRepository.localEvents(at)`: `at`（省略すると最後の位置の検索の中心。CycleGuide なら前方の点）から 1,000m の円にかかるタイル（1〜4 枚）の催し（`LocalEvent`）。チャンネルが近くの催しを話すとき（`talk.events.localEvent` が真で、雑談か予告が真）だけ呼ぶ（AP-9）。`tiles` がなければ空
- 取り方・残し方はほかの層と同じ（`freshMs`・`useCache`・ETag・90 日）。404 は「そのタイルに催しがない」で、範囲外ではない。端末には残さず、アプリが動いている間だけ覚えて、`freshMs` を過ぎたら問い合わせ直す
- `eventsUntil` を過ぎたタイル（週のバッチが止まった）は使わない。1 時間に 1 回まで問い合わせ直す。取れなければ催しはないものとして続け、Overpass には問い合わせない（AP-11）
- 読めない催し（必須の値がない、`area` なのに町字の名前がない、日付が読めない）は除く。タイルの形や `eventsUntil` が読めなければ、タイルごと取れなかったものとする
- `LocalEvents.nearby(events, here, nowMs, headingDeg, exclude)`: 今日開かれている（日本の日付。終了時刻があればまだ終わっていない。終了時刻が開始時刻より前なら終了時刻はないものとする）1,000m 以内の催しを近い順に。`exclude` は今回の散歩・走行で話した催しの `id`
- 1 件は `NearbyLocalEvent`: 催し・距離（50m 単位）・方角（8 方位）・進む向きから見た側（`relativeDirection`）。`precision` が `AREA` の催しは方角と側が null（AI は町の名前だけを言う）
- `LocalEvents.ahead(events, here, headingDeg, nowMs, exclude)`: 予告用。前方（`relativeDirection` が前方）300m 以内の、`precision` が `POINT` の今日の催しのうち、いちばん近いもの

## 要望の候補（`placesFor`・`RequestDesk`）

アプリ利用者の要望（[REQ-REQUESTS](../docs/requirements/REQ-REQUESTS.md)、型は [kit-requests](../kit-requests/README.md)）の候補を探します。

- `SpotRepository.placesFor(request, from)` は、範囲にかかるタイルの用事の層（`errands`）と基本の層の施設から、その種類の場所を返します。タイルが取れないときは、その種類と条件だけを Overpass に問い合わせます。どちらも取れないときは `failed` を返します
- `SpotRepository.wikidataOf(id)` は、`placesFor` で取った用事の層の場所の Wikidata の値を返します（REQ-WIKIDATA F-31）。`DestinationTalk` は、これを向かう先の紹介の `Poi.wikidata` にします
- `RequestDesk` は、要望を 1 つずつ受けて、探す・候補を選ぶ（`Candidates`）・候補がなければ範囲を 2 倍にして 1 回探し直す・定型文（`RequestLines`）を `say` に渡す、までをします。どこまで進んだかは `state`（探している・候補あり・なし・探せなかった）で見せ、要望ごとに `record` へ `request`、候補を選んだときに `request_chosen` を渡します。新しい要望は進んでいる要望を取り消します
- 段 2 の言葉の要望は `askWords` で受けます。`read`（kit-llm `AiGateway.readRequest`）で文を AI に渡し、`RequestReply` で読めなければ 1 回だけ聞き直し、要望なら上と同じに探します。種類が空なら「できること」（`inWords`）を話し、読めない・AI を呼べないときは `Misread`（画面は種類のボタンを出し直す）にします。`record` には `request_words`（入口・文字数・聞いた回数・結果。文そのものは入れない）を渡します
- 画面の部品（`map.RequestViews`）: 言葉の入口と種類の並び（`RequestSheet`。`WordsEntry` で、AI がないときは隠し、使い切ったときはそう書く。声は `listen` で端末の中で文字にする。結果は `Heard` で、聞き取れなかった・端末が言語を用意している・端末がその言語を聞けない（このときはマイクを隠す）を書き分ける）、候補の様子（`RequestPill`）。開くのは kit-ui `SheetActions` の「さがす」。3 アプリが同じものを使います
- スポットの画面の部品: 近い順の一覧（`map.SpotSheet`）、選んだスポットのカード（`map.SpotCard`。名前・種類・要点の 1 行・「聞く」「読む」・✕）、全文（`map.SpotReading`）。「聞く」で何を話すかはアプリが決めます（散策・街歩きは AI の解説、CycleGuide はその場所で話した内容の読み直し）。3 アプリが同じものを使います
- `SpotMap` の `candidates`（`CandidateMark`）は番号付きの緑の丸で描き、出たときに候補と現在地が収まる縮尺にします。地図の上に重なるカード（話のカード・施設の帯・要望の様子）の高さを `coveredTop` に渡すと、その下に収めます。押すと `onCandidateClick` を呼びます。候補への道は `RouteTarget(picked = true)` で描き、着くか消すまで残ります
- 向かう先（段 3）: 選んだ候補・施設（`picked`）への道では、`RouteKeeper` が `onDestination` に道の様子（`DestinationEvent`: 向かい始め・半分・残りわずか・着いた・道を探し直した・離れた・終わった）を渡します。数えるのは `DestinationTracker`（残りは道に沿って `RouteGeometry.remainingM`、道がなければ直線。4 回の節目は 1 回ずつ、探し直しは 2 分に 1 回、向かい始めより 300 m 遠ざかったら道を消す）。残りわずかの距離は `nearM`（歩き 100 m・自転車 200 m・走行中 500 m）。記録の項目は `DestinationRecord`。何を話すかは `DestinationTalk`: 向かい始め・紹介・残りわずか・着いた（その場の情報つき）の 4 回と、言い直し・道を消したとき。紹介は向かい始めに作り始め（アプリの AI の紹介 `introByAi`、使えなければ地図のデータの定型文）、半分の節目（短い道は作れしだい、残りわずかが先ならその前）に話し、着くまでに作れなければ話さない。AI に渡すタグからは着いたときに話すものを除く（`DestinationSubject`）

## よく通る道

要件は [REQ-FREQUENT-WAYS](../docs/requirements/REQ-FREQUENT-WAYS.md)。散歩や走行で何度も通る道を見つけて残し、その道のスポットを前もって取っておきます。

```mermaid
flowchart LR
    T["走行・散歩が終わる<br/>（Trip）"] --> S["FrequentWayStore.afterTrip"]
    H["過去 60 日の記録<br/>（アプリの履歴）"] --> S
    S --> F["FrequentWayFinder<br/>通ったか・新しい道"]
    S --> J["ways.json<br/>（端末内）"]
    J --> P["SpotRepository.prefetch<br/>道に沿って 500 m おき"]
    P --> C["SpotCache"]
    C --> R["走行・散歩中の検索<br/>（CACHE で使う）"]
```

### 見つけ方（`FrequentWayFinder`）

1. 記録の道を、出発と到着から `trimM`（200 m）切り、25 m おきの点にする。自宅や職場の場所を道に残さないため
2. いちばん新しい記録の点ごとに、30 m 以内を通った記録の数を数える（新しい記録を含む）。点は 30 m 四方の格子に入れて、近くの格子だけを見る
3. `times`（3）回以上の点が `minLengthM` 以上続くところを、新しい道にする。GPS のぶれで 3 点（75 m）までは途切れてもつなぐ
4. 半分以上が既にある道か、利用者が消した道に重なるものは作らない

道の 7 割以上を 30 m 以内で通ったら、その道を「通った」とします（`passes`）。

| 値 | サイクル | 散策 | 根拠 |
|---|---|---|---|
| `minLengthM` | 500 m | 300 m | CycleGuide の 2026-10-26〜28 の 5 回の走行で、3 回目以降の 14〜15 km のうち 12〜14 km が道になった。20 m にすると細切れになり、2 回にすると最初の通勤だけで道ができる。散策の値は記録が少なく仮 |
| `times` | 3 | 3 | 同上 |
| `nearM` | 30 m | 30 m | 同上 |

### 残し方（`FrequentWayStore`）

- 1 つのファイル（アプリが渡す。`filesDir` の下に置き、バックアップしない）に、道と、利用者が消した自動の道を残す
- `afterTrip` は記録が終わるたびに呼ぶ。通った道の回数を増やし、保存していない自動の道で 60 日通っていないものを消し、`find` なら新しい道を探す。返り値は通った道（新しい道を含む）と何回目か
- 道は 50 本まで。超えたら、保存していない自動の道を、最後に通った日の古い順に消す
- `clearFound` は履歴を消すときに呼ぶ。保存していない自動の道と、消した道の記録を消す。保存した道と利用者が作った道は残す
- 名前は `FrequentWayFinder.nameFrom` で、道の真ん中にいちばん近いスポット（道から 100 m 以内）から付ける（「曳舟川親水公園のあたりの道」）。なければ「よく通る道 3」のように番号にする

### 前もっての取得（`SpotRepository.prefetch`）

- 渡した道ごとに、道に沿って 500 m おきの点を中心に、表示を変えずに問い合わせて `SpotCache` に残す（道と道の間は問い合わせない）。残っている答えは中心から 500 m 以内で使うので、500 m おきなら道の上に隙間はない
- 新しい答え（`freshMs` 以内）が 250 m（間隔の半分）以内にある点は飛ばす
- 1 回で 20 問い合わせまで、間は 10 秒空ける。失敗したらその回はやめる（混んでいるサーバーに続けて問い合わせない）
- 問い合わせの種類（お店・信号・施設）は、そのアプリの `SpotRepository` と同じ。走行・散歩中の検索でそのまま使える
- いつ呼ぶかはアプリが決める。走行・散歩をしていないときに、従量制でないネットワークで呼ぶ（REQ-FREQUENT-WAYS F-7）
- `tiles` があるときは、上の点から 1,000 m の円にかかるタイルのうち、新しいものが残っていないタイルを取る。1 回で 40 枚（`PREFETCH_MAX_TILES`）まで、間は空けない。タイルが取れなければ、残りを上のとおり Overpass で問い合わせる

### 画面（`map/FrequentWaysScreen`）

両アプリで同じ画面を使います。言葉の違い（歩く・走る、散歩・走行）は `WayWords.WALK`・`WayWords.RIDE` で渡します。

- `FrequentWaysScreen`: 一覧（名前・長さ・回数・最後に通った日・作り方）と 1 件の画面（地図・名前の変更・保存・削除・その道で話した見どころ）。道の操作と、その道で話した見どころの読み出しは `WayActions` でアプリが渡す
- `NewWayFromTrip`: 履歴の 1 件の道から、範囲のつまみで始まりと終わりを選び（最初は両端の 200 m を除く）、名前を付けて保存する。範囲は `FrequentWayFinder.section` で切り出す

## 記録の画面（`map/TripScreens`）

散歩・街歩き・走行の記録を、3 つのアプリで同じ画面で見せます。アプリは自分の記録を `TripRow`・`TripDetail` に直して渡し、呼び方は `TripWords` で渡します。

- `TripListScreen`: 合計（回数・距離・時間）と一覧。右上に「記録をすべて削除」（確かめてから）と、渡したときだけ書き出し
- `TripScreen`: 1 回分。上に通った道と見どころの地図、下に振り返りと見どころごとの話。見どころを押すと地図で選ばれる。よく通る道を作るボタンは `onMakeWay` を渡したときだけ
- `TripMap`・`SaidSpotCard`: 地図だけ、話し終えた見どころのカードだけを使うとき。「聞く」はそのとき話した内容の読み直しで、新しく作らない

## 地図の印

`SpotMap` は、スポットを丸、施設（トイレ・水飲み場など）を角の丸い四角で描きます。形が違うので、色が近くても見分けられます。施設が進む向きのどちらにあるかを言うときは `relativeDirection`（進む向きに対して前方・右手・左手・後ろ）を使います。

`fitWalked` を付けると、現在地を追わずに、歩いた道（`walked`）の全体が収まる範囲を出します。終わった散歩や走行を振り返るときに使います。地図の大きさが後から変わったとき（下のシートの高さが決まったときなど）は収め直し、利用者が地図に触れたらやめます。拡大はタイルの最大ズームまでで、ほとんど動かなかった道はズーム 17 で出します。

歩いた道は、ふつうは `walked` をそのまま、緑の二本の線（寄り添って歩いた道）で描きます。行き先への道は青の一本の線です。乗り物で移動した区間があるときは、アプリが `walkedParts`（歩いた・自転車で走った部分、二本の線）と `rode`（乗り物の区間、細い点線）に分けて渡します（[RIDING](../docs/overview/riding.md) R-9）。`walked` は全体として、`fitWalked` で収める範囲と、描き直すかの判断に使います。

`up` に向き（北から時計回りの度）を渡すと、その向きが上になるように地図を回し、右上に北を指す矢印を出します。渡さなければ北が上です。現在地の向きのビームは地図と一緒に回るので、どちらでも向いている方を指します。

スポットの丸の色は `SpotGroup` で決まります。種類（`SpotKind`）を 5 つのまとまりに分けたもので、アプリの一覧の絞り込みにも同じまとまりを使えます。

| まとまり | 種類 |
|---|---|
| 寺社 | 神社・寺院・教会・礼拝所 |
| 史跡 | 史跡・名所 |
| 文化 | 博物館・ギャラリー・アート |
| 自然 | 展望スポット・公園・庭園・海辺・水辺・自然 |
| お店ほか | 飲食店・カフェ・菓子・パン・食品店・市場・工芸・土産・専門店、どの種類でもないもの |

`selected` に渡したスポットは大きく描いていちばん上に重ね、ほかのスポットは薄くします。`selected` が変わると、地図はそのスポットへ動きます。`recenterRequests` を変えるたびに、地図は現在地へ戻ります。
