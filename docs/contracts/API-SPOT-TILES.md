# スポットのタイル 配信契約書

## 文書情報

| 項目 | 内容 |
|---|---|
| 文書ID | API-SPOT-TILES |
| ドキュメント種別 | API契約書 |
| 対象システム/機能 | yorisoi エコシステムのアプリ（`kit-geo`）と、運営のスポットのタイルの配信（[API-SPOT-TILES](API-SPOT-TILES.md)） |
| 承認者 | 開発者 |
| ステータス | 承認済 |

本書は、運営が作るスポットのタイルの置き場所・形式・取り方を定めます。タイルには、地域の催し（[REQ-LOCAL-EVENTS](../requirements/REQ-LOCAL-EVENTS.md)）の層と、読み上げに使う町名の読み（[地名の読み](../overview/place-readings.md)）も含みます。タイルを作るバッチと配信の AWS の構成は、yorisoi-console の文書で定めます。

## 目的・背景

API-SPOT-TILES で、アプリはスポット・施設・お店・信号を、公開の Overpass に問い合わせる代わりに、運営が週 1 回作る geohash 5 桁のタイルから取ることにした。本書は、作る側（バッチ）と読む側（`kit-geo`）が同じものを前提にできるよう、次のことを定める。

1. タイルの URL と、層ごとの JSON の形
2. どの OSM の要素を、どの形で入れるか（今の `OverpassClient` と同じ答えになるように）
3. 取り直し（ETag）と、取れないときのアプリの動き
4. 互換性とライセンスの表示
5. 地域の催しの層（`events`）の形と取り方
6. 町名の読み（`places`）の形と作り方

## スコープ・非スコープ

スコープ:
- タイルの URL・層・JSON の形・HTTP の応答
- 抜き出しの条件と、位置・輪郭の作り方
- 地域の催しの層の形と、アプリの取り方
- 町名の読みの形と作り方
- アプリの取り方・残し方・予備の Overpass に戻る条件
- 互換性の方針

非スコープ:
- バッチと配信の AWS の構成・配備・警報（yorisoi-console の文書）
- スポットの種類の表示名や、話す判断での使い方（今と同じく `kit-geo`・`kit-companion` で決める）
- スポットの写真（`SpotPhotos`）
- 町名の読みを読み上げでどう使うか（[PLACE-READINGS](../overview/place-readings.md)。`kit-voice`）
- 催しの探し方・選び方・位置の求め方の細かい決まり（REQ-LOCAL-EVENTS F-1〜F-16。本書は結果の形だけを定める）と、話す判断（REQ-LOCAL-EVENTS F-24〜F-31）

## 対応元ID（トレーサビリティ）

| 対応元ID | 内容 | 対応状況 |
|---|---|---|
| API-SPOT-TILES S-2 | geohash 5 桁、中心があるタイルに丸ごと入れる | [タイルの単位と位置](#タイルの単位と位置) |
| API-SPOT-TILES S-3 | 基本とお店の 2 層 | [URL と層](#url-と層) |
| API-SPOT-TILES S-4 | 今の Overpass の条件、上限なし、座標 5 桁、輪郭 5m | [抜き出しの条件](#抜き出しの条件)・[JSON の形](#json-の形) |
| API-SPOT-TILES S-5 | 日本全体、週 1 回 | ST-3・ST-4 |
| API-SPOT-TILES S-8 | 版を含まない URL、ETag で取り直し | ST-5・[HTTP の応答](#http-の応答) |
| API-SPOT-TILES S-9 | 円にかかるタイル、端末で今と同じ距離に絞る、取れないときは Overpass | [アプリの取り方](#アプリの取り方) |
| API-SPOT-TILES S-10 | 端末に残す期間、先読み | [アプリの取り方](#アプリの取り方) |
| API-SPOT-TILES S-12 | 運営に届くのはタイルの番号だけ | ST-7 |
| API-SPOT-TILES S-13 | ODbL 1.0 と出典 | ST-8 |
| REQ-WIKIDATA F-1〜F-9 | スポットの Wikidata の項目の値 | ST-10・[Wikidata の値](#wikidata-の値) |
| REQ-LOCAL-EVENTS D-4・D-5・D-13、F-17〜F-20・F-23 | 地域の催しの層 | ST-11・ST-12・[催しの層](#催しの層)・AP-9〜AP-12 |
| [PLACE-READINGS](../overview/place-readings.md) | 町名の読み（タイルで配る） | ST-13・ST-14・[町名の読み](#町名の読み)・AP-13 |

## スポットのタイルの方針

### タイル

| No. | 論点 | 決定 |
|---|---|---|
| S-1 | 取り先 | 運営が地域ごとのタイルを前もって作り、静的なファイルとして配る。アプリはまずタイルを使い、取れないときだけ今の Overpass に問い合わせる（S-9） |
| S-2 | タイルの単位 | geohash 5 桁（日本の緯度で約 4km × 5km）。1 枚に、その範囲に中心がある要素をすべて入れる。公園などの輪郭は、中心があるタイルに丸ごと入れる |
| S-3 | 層 | 1 枚のタイルを 3 つの層に分けて配る。**基本**: スポット・施設（`FacilityKind` のすべて）・信号。**お店**: 店の種類（API-CHANNEL-PACKAGE の `restaurant`〜`shop`）。**用事**: アプリ利用者の要望で探す店と駅（チェーン店を含む。[REQ-REQUESTS](../requirements/REQ-REQUESTS.md) F-4）。お店の層は、チャンネルが店の種類を探すとき（`searchedKinds` が空でないとき）だけ取る。都心ではお店が約半分を占めるため。用事の層は、要望が出たときだけ取る（REQ-REQUESTS D-6） |
| S-4 | 中身 | 今の `OverpassClient.query` と同じ条件で抜き出す（名前のあるスポットの種類、施設の種類と `access` の除外、チェーン店の除外）。ただし件数の上限（`out geom 150` など）はかけない。スポットとお店は OSM のタグをそのまま持つ（AI の根拠と写真の手がかりに使うため）。施設は種類・位置・名前だけ持つ。座標は小数 5 桁、輪郭は 5m で間引く。アプリの種類の判定（`categoryOf`・`FacilityKind.of`）は今のまま端末で行う |
| S-5 | 範囲と新しさ | 日本全体。週に 1 回作り直す。日本全体でも gzip 後で約 100MB なので、地域を絞らない |

### 作り方と配り方

| No. | 論点 | 決定 |
|---|---|---|
| S-6 | 作り方 | Geofabrik の日本の抽出（`.osm.pbf`）を週 1 回取り、osmium で S-4 の条件に合う要素を抜き出し、輪郭を組み立て、タイルごとの JSON に変える。Overpass は使わない（約 1.9 万枚を取ると、混雑と利用の制限で取りきれない）。バッチは EventBridge Scheduler から ECS Fargate で動かす。作り終えたら前の週のタイルと比べ、枚数や合計の大きさが大きく減っていれば差し替えずに運営に知らせる |
| S-7 | 置き場所 | 運営の AWS アカウント（ap-northeast-1、開発用と本番用）に、管理システムとも運営の AI とも別のスタックとして置く。S3 に置き、CloudFront で配る。誰でも読める（OSM のデータで、秘密がない）。コードと配備は yorisoi-console の `infra/` に置き、CDK と GitHub Actions の配備の仕組みを共用する |
| S-8 | 版と取り直し | タイルの URL は版を含まない固定の形にし、作り直しで中身が変わったタイルだけ `ETag` が変わる。アプリは残っているタイルを、`If-None-Match` で取り直す（変わっていなければ 304 で中身を送らない） |

### アプリ

| No. | 論点 | 決定 |
|---|---|---|
| S-9 | 取り方と予備 | `kit-geo` に、タイルからスポットを取る部品を足す。検索の中心からスポットの検索の半径（1,000m）の円にかかるタイル（1〜4 枚）を取り、端末で今と同じ距離（スポット 1,000m、そのほかの施設と信号 600m、近くだけの施設 250m、お店 400m）に絞って、今と同じ `NearbyResult` にする。タイルが取れず端末にも残っていないとき、またはタイルのない場所（日本の外。404）では、今の Overpass に問い合わせる |
| S-10 | 端末に残すもの | `SpotCache` は、Overpass の答えの代わりにタイルを残す。設定の「残す・期間・消す」の意味は変えない（期間を過ぎたタイルは S-8 で取り直し、取れなければ最長 90 日まで使う）。よく通る道の先読み（REQ-FREQUENT-WAYS F-6）は、道にかかるタイルを取るだけにする。間を 10 秒空ける必要はなくなる |
| S-11 | 新しさの表示 | 開発者モードの記録の `source` に、タイルから取ったことを足す（Overpass・残っていたタイル・取り直したタイルを分ける） |

### 情報とライセンス

| No. | 論点 | 決定 |
|---|---|---|
| S-12 | 配信に届く情報 | 運営に届くのは、取られたタイルの番号（約 4km × 5km の範囲）と IP アドレスだけ。CloudFront のアクセスログは有効にせず、要求の数などの集計（CloudWatch のメトリクス）だけ見る。今の Overpass には検索の中心の正確な緯度経度が第三者に届いているので、それよりも届く情報は少なくなる。Overpass に問い合わせる予備の経路（S-9）は今と同じ |
| S-13 | OSM のライセンス | タイルは OSM から作ったデータベースとして公開することになるので、ODbL 1.0 で配る。配信の入口に、ライセンスと出典（© OpenStreetMap contributors）を書いたファイルを置く。スポットに足す Wikidata の値（CC0）も、同じファイルに書く（REQ-WIKIDATA D-9） |

```mermaid
flowchart LR
  subgraph BATCH["運営の AWS（週 1 回）"]
    GF["Geofabrik<br/>日本の .osm.pbf"] --> F["Fargate<br/>osmium で抜き出し<br/>タイルの JSON に変換"]
    F --> S3[("S3<br/>geohash5 × 基本・お店")]
    S3 --> CF["CloudFront"]
  end
  subgraph APP["アプリ（kit-geo）"]
    R["SpotRepository"] --> C[("端末のタイル<br/>SpotCache")]
  end
  CF -- "タイルの番号だけ<br/>ETag で取り直し" --> R
  R -. "取れないとき・日本の外" .-> OP["Overpass（公開サーバー）"]
```

## 方針・決定事項

| No. | 論点 | 決定 |
|---|---|---|
| ST-1 | 接続先 | 配信の基点の URL はアプリに組み込む。デバッグ版は開発用の配信を使う。リリース版は本番用の配信（独自ドメイン `https://tiles.yorisoi-guide.com/`）を使う。アプリ利用者には設定させない |
| ST-2 | 層 | `base`（スポット・施設・信号）・`shops`（お店）・`errands`（要望で探す店と駅）・`events`（地域の催し）・`refs`（参考の文章）。どれも同じタイルの番号で置く |
| ST-3 | 範囲 | `base`・`shops`・`errands` は、Geofabrik の日本の抽出の範囲（`japan.poly`）に少しでもかかるタイルを、中身が空でもすべて置く。範囲にかからないタイルは置かない（404）。`events` は、催しのあるタイルだけ置く（ST-11） |
| ST-4 | 新しさ | 週に 1 回作り直す。`base`・`shops`・`errands`・`events` を同じバッチで作る（REQ-LOCAL-EVENTS D-13）。作り直したタイルは、遅くとも 1 時間で配信に反映される |
| ST-5 | 取り直し | URL は版を含まない。中身（時刻を除く）が変わったタイルだけを置き直すので、それ以外のタイルの `ETag` は変わらない。アプリは残っているタイルの `ETag` を `If-None-Match` で送り、変わっていなければ 304 を受ける |
| ST-6 | 圧縮 | タイルは gzip で置き、`Content-Encoding: gzip` で返す。アプリの HTTP クライアントが展開する |
| ST-7 | 送るもの | アプリが送るのは、URL（層とタイルの番号）・`If-None-Match`・アプリ名と版の `User-Agent` だけ。クエリ文字列・インストール ID・位置は送らない。配信はアクセスログを残さない |
| ST-8 | ライセンス | 各タイルに `license`（`ODbL-1.0`）と `attribution`（`© OpenStreetMap contributors`）を入れる。基点に `LICENSE.txt`（ODbL 1.0 で配っていること、出典、もとのデータの取得元と日時）を置く。`events` の中身のライセンスは ST-12 |
| ST-10 | Wikidata の値 | スポットに、結び付いた Wikidata の項目から決めた値を任意の項目 `wikidata` として入れる（[Wikidata の値](#wikidata-の値)）。OSM のタグ（`tags`）には混ぜない。バッチは週 1 回、版の番号が変わった項目だけを取り直す（REQ-WIKIDATA F-6〜F-8） |
| ST-11 | 催しの層 | `events` には、そのタイルに位置がある地域の催しのうち、作った日から 30 日先までに開かれるものを入れる（[催しの層](#催しの層)）。催しのないタイルは置かず、前の週にあって今週なくなったタイルは消す（404） |
| ST-12 | 催しのライセンス | `events` のタイルも、データベースとしては ODbL 1.0 で配る（催しの位置に OSM のスポットの位置を使うことがあるため）。各催しの中身（名前・概要など）は、出どころの自治体のライセンス（CC BY 4.0・PDL1.0 など）のままとし、催しごとの `source` に自治体名・データセットの頁・ライセンスを入れる。`LICENSE.txt` に、使ったデータセットの一覧と、運営が選び、位置を求め、形を変えたこと、位置を求めるのに使った国土交通省の位置参照情報の出典（整備年・ファイル名を添える）を書く（REQ-LOCAL-EVENTS F-19） |
| ST-13 | 町名の読み | `base` に、町名とその読みを任意の項目 `places` として入れる（[町名の読み](#町名の読み)）。町名と位置は国土交通省の位置参照情報（大字・町丁目レベル）から、読みは日本郵便の郵便番号データから取る |
| ST-14 | 町名の読みの出典 | `LICENSE.txt` に、位置参照情報（整備年・ファイル名を添える）と郵便番号データ（取得した日を添える）の出典を書く |
| ST-15 | 参考の文章の層 | `refs` に、スポットと町・川・街道の参考の文章（Wikipedia の記事の要約・歴史・言い伝えの節、自治体の観光施設一覧・文化財一覧の説明）を入れる（[参考の文章の層](#参考の文章の層)、[REQ-SPOT-REFERENCES](../requirements/REQ-SPOT-REFERENCES.md)・[REQ-RICH-TALK](../requirements/REQ-RICH-TALK.md)）。スポットのタイルと同じ geohash・同じ週 1 回のバッチで作り、参考の文章のないタイルは置かない（404）。週のあいだにも、運営の中継が位置で探した Wikipedia の文を足す（形は同じ。REQ-SPOT-REFERENCES F-32）ので、`ETag` はバッチの回のあいだにも変わる |
| ST-16 | 参考の文章のライセンス | `refs` は OSM のタイルと別のファイルにし、CC BY-SA 4.0 で配る（Wikipedia の文の継承。自治体の CC BY の文も、出典を付けて同じファイルに入れる）。1 件ごとに `license`・`publisher`・`title`・`url` を持ち、アプリが出典を出す。`LICENSE.txt` に、`refs` がスポットのタイルと別のライセンスであることと、ライセンスごとの表示の文を書く |
| ST-9 | 形式の置き場所 | タイルを読むのはアプリだけなので、読み込みは `kit-geo` に置き、core-format には置かない。機械可読な形は JSON Schema [`api/spot-tile.schema.json`](api/spot-tile.schema.json) とし、バッチは書き出したタイルをこれで確かめる |

```mermaid
sequenceDiagram
    participant A as アプリ（kit-geo）
    participant C as 端末のタイル
    participant D as 配信（CloudFront）
    participant O as Overpass（予備）
    A->>A: 検索の中心から 1,000m の円にかかるタイル（1〜4 枚）
    A->>C: 残っているか・新しいか
    alt 残っていて新しい
        C-->>A: タイル
    else 残っていないか古い
        A->>D: GET /v1/base/xn76u.json（If-None-Match）
        alt 200 / 304
            D-->>A: タイル / 変わりなし
            A->>C: 残す
        else 404（範囲外）・取れない
            A->>O: 今と同じ検索
        end
    end
    A->>A: 今と同じ距離に絞って NearbyResult にする
```

## エンドポイント一覧

基点の URL を `{base}` と書く（例: `https://tiles.dev.example/`。実際の値は yorisoi-console の文書）。

| メソッド | パス | 内容 |
|---|---|---|
| GET | `{base}/v1/base/{geohash}.json` | 基本の層 |
| GET | `{base}/v1/shops/{geohash}.json` | お店の層 |
| GET | `{base}/v1/events/{geohash}.json` | 地域の催しの層 |
| GET | `{base}/v1/refs/{geohash}.json` | 参考の文章の層 |
| GET | `{base}/LICENSE.txt` | ライセンスと出典 |

`{geohash}` は geohash の 5 桁（小文字、`0-9b-hjkmnp-z`）。

## リクエスト・レスポンス仕様

### URL と層

アプリは、チャンネルが店の種類を探すとき（`searchedKinds` が空でないとき）だけ `shops` を取る。`errands` は、アプリ利用者の要望で店か駅を探すとき（AP-17）だけ取る。`events` は、近くの催しを話すとき（AP-9）だけ取る。`refs` は、チャンネルが参考の文章を使うとき（AP-14）に、`base` と同じタイルを取る。`base` はいつも取る。

### HTTP の応答

| 状態 | 意味 | アプリの動き |
|---|---|---|
| 200 | タイル。`ETag`・`Content-Encoding: gzip`・`Content-Type: application/json` | 使い、`ETag` と取った時刻と一緒に残す |
| 304 | `If-None-Match` のタイルから変わっていない | 残っているタイルを使い、取った時刻を新しくする |
| 404 | `base`・`shops`・`errands`: 範囲外のタイル（ST-3）。`events`: 催しのないタイル（ST-11）。`refs`: 参考の文章のないタイル（ST-15） | 残っているそのタイルを消す。`base`・`shops`・`errands` は、その検索を Overpass に問い合わせる。`events`・`refs` は、そのタイルに催し・参考の文章がないものとする |
| その他（5xx・通信の失敗・10 秒の時間切れ） | 取れない | 残っていれば古くても（90 日まで）使う。なければ Overpass に問い合わせる |

配信は、範囲外のタイルに 404 を返す（403 を返さない）。

### JSON の形

1 つのタイルは 1 つの JSON オブジェクト。

共通の項目:

| 項目 | 型 | 内容 |
|---|---|---|
| `format` | 文字列 | `yorisoi-spot-tile` |
| `version` | 整数 | `1`。互換の変更（項目を足す）では上げない |
| `layer` | 文字列 | `base`・`shops`・`errands`・`events`（`refs` は[参考の文章の層](#参考の文章の層)の形） |
| `tile` | 文字列 | geohash の 5 桁 |
| `osmTimestamp` | 文字列 | タイルの中身を作った OSM データの時刻（ISO 8601、UTC）。中身が変わらない週は作り直さないので、中身が最後に変わった週のもの |
| `generatedAt` | 文字列 | タイルを作った時刻（ISO 8601、UTC）。`osmTimestamp` と同じく、中身が最後に変わった週のもの |
| `license` | 文字列 | `ODbL-1.0` |
| `attribution` | 文字列 | `© OpenStreetMap contributors` |

`base` の層:

| 項目 | 型 | 内容 |
|---|---|---|
| `spots` | 配列 | スポット（下の「要素」）。輪郭を持てる |
| `facilities` | 配列 | 施設（下の「施設」） |
| `signals` | 数値の配列 | 信号の位置を `[緯度, 経度, 緯度, 経度, …]` と並べたもの |
| `places` | 配列 | 町名の読み（[町名の読み](#町名の読み)）。入れる町がなければ項目を置かない |

`shops` の層:

| 項目 | 型 | 内容 |
|---|---|---|
| `shops` | 配列 | お店（下の「要素」）。輪郭は持たない |

`errands` の層:

| 項目 | 型 | 内容 |
|---|---|---|
| `errands` | 配列 | 要望で探す店と駅（下の「要素」）。輪郭は持たない。`tags` は `name`・`name:ja`・`name:en`・`amenity`・`shop`・`railway`・`public_transport`・`brand`・`cuisine`・`opening_hours`・`wheelchair`・`outdoor_seating`・`takeaway`・`smoking`・`payment:*`・`toilets`・`toilets:wheelchair`・`website`・`description`・`start_date`・`operator` のうちあるものだけ（`payment:*` は `payment:` で始まるもの全部）。`wikidata` タグのある要素は、スポットと同じ `wikidata` の値を持てる（REQ-WIKIDATA F-31） |

要素（スポット・お店）:

| 項目 | 型 | 内容 |
|---|---|---|
| `id` | 文字列 | `node/123`・`way/123`・`relation/123`（今の `Poi.id` と同じ形。話した記録・よく通る道の記録がそのまま使える） |
| `lat`・`lon` | 数値 | 位置（[タイルの単位と位置](#タイルの単位と位置)） |
| `tags` | オブジェクト | OSM のタグをすべて（文字列から文字列）。`errands` は上のタグだけ |
| `shape` | オブジェクト | スポットだけ、輪郭があるとき。`area`（真偽。面か線か）と `lines`（線の配列。各線は `[緯度, 経度, …]`、2 点以上） |
| `wikidata` | オブジェクト | スポットと用事（`errands`）だけ、使える Wikidata の項目があるとき（[Wikidata の値](#wikidata-の値)。用事は REQ-WIKIDATA F-31） |

施設:

| 項目 | 型 | 内容 |
|---|---|---|
| `id` | 文字列 | 要素と同じ形 |
| `kind` | 文字列 | `FacilityKind` の名前（`TOILETS` など。[抜き出しの条件](#抜き出しの条件)） |
| `lat`・`lon` | 数値 | 位置 |
| `name` | 文字列 | `name:ja`、なければ `name`。どちらもなければ項目を置かない |
| `publicTransport` | 真偽 | `SHELTER` で `shelter_type=public_transport` のとき `true`。それ以外は項目を置かない |

`events` の層: [催しの層](#催しの層)

例（`base`、一部）:

```json
{
  "format": "yorisoi-spot-tile",
  "version": 1,
  "layer": "base",
  "tile": "xn70z",
  "osmTimestamp": "2026-10-28T20:21:03Z",
  "generatedAt": "2026-10-29T03:10:44Z",
  "license": "ODbL-1.0",
  "attribution": "© OpenStreetMap contributors",
  "spots": [
    {
      "id": "way/123456",
      "lat": 35.31902,
      "lon": 139.55066,
      "tags": { "name": "鶴岡八幡宮", "amenity": "place_of_worship", "religion": "shinto" },
      "shape": { "area": true, "lines": [[35.3201, 139.5492, 35.3203, 139.5521, 35.3179, 139.5523, 35.3201, 139.5492]] }
    }
  ],
  "facilities": [
    { "id": "node/987", "kind": "TOILETS", "lat": 35.31871, "lon": 139.55102 },
    { "id": "node/988", "kind": "SHELTER", "lat": 35.31702, "lon": 139.55311, "name": "八幡宮前", "publicTransport": true }
  ],
  "signals": [35.31655, 139.55012, 35.31591, 139.54977]
}
```

### Wikidata の値

スポットの OSM の `wikidata` タグが 1 つの項目の ID（`Q` と数字）で、その項目が取れ、次の確かめに通ったときだけ置く。

- 項目の座標（P625）があれば、スポットの位置から 2 km 以内
- 項目の種類（P31）が、場所でない種類（人・組織・行政の区画・家族と氏族。一覧はバッチに持つ）でない

値は日本語のものだけ。値がない項目は置かない（空の文字列・空の配列を置かない）。`id` 以外の値がひとつもないときは `wikidata` を置かない。値は Wikidata の「優先」の順位の値、なければ「通常」の値から取り、「非推奨」は使わない。1 つしか持たない項目は、そのうち最初の値。

| 項目 | 型 | もとにする値 | 内容 |
|---|---|---|---|
| `id` | 文字列 | 項目の ID | 必ずある。統合された項目は統合先の ID |
| `description` | 文字列 | 日本語の説明 | |
| `reading` | 文字列 | P1814（カナ表記） | |
| `kinds` | 文字列の配列 | P31 のラベル | 最大 3 つ |
| `inception` | 文字列 | P571 | OSM の `start_date` と同じ形: 年 `1063`、月 `1924-03`、日 `1924-03-01`、世紀 `C12`、十年 `1920年代`。紀元前と、精度が百年より粗いものは置かない |
| `heritage` | 文字列の配列 | P1435 のラベル | |
| `architects` | 文字列の配列 | P84 のラベル | |
| `founders` | 文字列の配列 | P112 のラベル | |
| `jawiki` | 文字列 | 日本語版 Wikipedia の記事名 | |
| `image` | 文字列 | P18 | Commons のファイル名（`File:` なし） |
| `website` | 文字列 | P856 | `http`・`https` の URL。準備役がスポットの公式サイトとして読む（[AGENT](../overview/agent.md) A-55） |

例:

```json
"wikidata": {
  "id": "Q1146088",
  "description": "神奈川県鎌倉市にある神社",
  "reading": "ツルガオカハチマングウ",
  "kinds": ["神社"],
  "inception": "1063",
  "heritage": ["史跡"],
  "jawiki": "鶴岡八幡宮",
  "image": "Tsurugaoka Hachimangu Kamakura.jpg"
}
```

### 町名の読み

`base` の `places` の 1 つ:

| 項目 | 型 | 内容 |
|---|---|---|
| `name` | 文字列 | 町名。位置参照情報の大字・町丁目名から丁目を除いたもの（`大谷田一丁目` → `大谷田`）。2 字以上 |
| `reading` | 文字列 | 読み。郵便番号データの町域名のカナを、ひらがなにそろえたもの（`オオヤタ` → `おおやた`）。ひらがなと長音符（`ー`）だけ |

作り方:

1. 位置参照情報の大字・町丁目と、郵便番号データの行を、全国地方公共団体コード（5 桁）と町名で突き合わせる。町名は、両方とも `isj.normalize` と同じ揃え方（全角と半角、漢数字の丁目など）で比べる。郵便番号データの町域名の括弧書き（「（次のビルを除く）」など）は除いて比べ、「以下に掲載がない場合」の行は使わない
2. 次の町名は入れない: 1 字の名前。同じ団体コード・同じ町名で読みが 2 つ以上あるもの。バッチが持つ「置き換えない名前」の一覧にあるもの（ふつうの言葉と重なる名前・読みの揺れる名前。中央・本町・新町・元町・栄町・旭町・緑・東・西・南・北など）
3. 町の代表点（同じ町名の大字・町丁目が何行もあれば、そのどれか）から 1 km 以内にかかるタイルに入れる。1 つのタイルで、同じ町名に違う読みが 2 つ以上あるときは、その町名をそのタイルに入れない。同じ町名・同じ読みは 1 つにまとめる
4. `name` の順に並べる（中身が変わらない週に `ETag` を変えないため）

例:

```json
"places": [
  { "name": "加平", "reading": "かへい" },
  { "name": "大谷田", "reading": "おおやた" },
  { "name": "谷中", "reading": "やなか" }
]
```

### 参考の文章の層

`refs` は、スポットのタイルと同じ geohash で、別の形のファイル（`spot-refs.schema.json`）にする。

| 項目 | 型 | 内容 |
|---|---|---|
| `format` | 文字列 | `yorisoi-spot-refs` |
| `version` | 整数 | `1` |
| `layer` | 文字列 | `refs` |
| `tile` | 文字列 | geohash の 5 桁 |
| `generatedAt` | 文字列 | 中身が最後に変わった週に作った時刻（ISO 8601、UTC） |
| `license` | 文字列 | `CC-BY-SA-4.0`（ファイル全体） |
| `attribution` | 文字列 | `Wikipedia の記事（CC BY-SA 4.0）と各自治体のオープンデータ（CC BY 4.0）をもとに、整えて切ったもの` |
| `notices` | オブジェクト | ライセンス（`license` の値）から、その表示の文。ファイルに出てくるライセンスだけ |
| `spots` | オブジェクト | スポットの `id`（`base` の要素と同じ）から、参考の文章の配列（1〜7 件。情報源ごとに 1 件、Wikipedia は部分ごとに 1 件。REQ-SPOT-REFERENCES F-12）。そのタイルの `base` にあるスポットだけ。ないときは項目を置かない |
| `areas` | 配列 | 町・川・街道（下の「土地」）。このタイルにかかるものだけ。ないときは項目を置かない |

`spots` と `areas` の少なくとも一方がある。

参考の文章の 1 件:

| 項目 | 型 | 内容 |
|---|---|---|
| `source` | 文字列 | `wikipedia`・`municipal-tourism`（観光施設一覧）・`municipal-heritage`（文化財一覧）・`municipal-park`（公園一覧）・`osm-board`（OSM の説明板。REQ-SPOT-REFERENCES F-26〜F-28） |
| `part` | 文字列 | `summary`（記事の冒頭の要約・自治体の説明）・`history`（歴史・沿革・由緒・由来・縁起・概要・地名の由来の節）・`legend`（伝承・伝説・逸話の節。言い伝えとして話す）。自治体は `summary` だけ |
| `text` | 文字列 | 文。読み（括弧の中のかな・ローマ字）・脚注の印・URL・メールアドレス・電話番号を除き、文の区切りで切る。`summary` 400 字・`history` 600 字・`legend` 400 字・自治体 300 字まで、30 字以上。文化財一覧は `文化財分類` を頭に添える |
| `title` | 文字列 | 記事名・データセットの名前 |
| `publisher` | 文字列 | `Wikipedia`・自治体の名前（`沖縄県南風原町` など） |
| `url` | 文字列 | 記事・データセットのページ |
| `license` | 文字列 | `CC-BY-SA-4.0`（Wikipedia）・`CC-BY-4.0`・`CC-BY-2.1-JP`・`CC-BY`（版の書かれていない CC BY）・`CC0-1.0`・`PDL-1.0`（公共データ利用規約 第1.0版）。自治体は催しの層の `source.license` と同じ値 |
| `retrieved` | 文字列 | 取った日（`YYYY-MM-DD`） |

1 つのスポットに、自治体は情報源ごとに 1 件、Wikipedia は `part` ごとに 1 件まで。並びは、自治体（文化財一覧・観光施設一覧）を先に、Wikipedia は `summary`・`history`・`legend` の順。

土地（`areas` の 1 つ）:

| 項目 | 型 | 内容 |
|---|---|---|
| `id` | 文字列 | OSM の要素（`node/…`・`way/…`・`relation/…`） |
| `name` | 文字列 | `name:ja`、なければ `name` |
| `kind` | 文字列 | `town`（OSM の `place` が `suburb`・`quarter`・`neighbourhood`・`village`・`hamlet`）・`river`（`waterway` が `river`・`canal`）・`road`（`historic=road`、名前に「街道」「道」を含む道） |
| `points` | 配列 | 位置 `[緯度, 経度, …]`（小数 5 桁、1 点以上）。町は代表点の 1 点。川と街道は線をおよそ 200 m ごとに間引いた点のうち、このタイルから 300 m 以内のもの（端の点を含む） |
| `refs` | 配列 | Wikipedia の参考の文章 1〜2 件（`summary`・`history`。`history` は地名の由来の節を先にする） |

`areas` を入れるタイル: 町は代表点から 1 km 以内にかかるタイル、川と街道は線が通るタイルすべて。市区町村（`admin_level` 7 以上の境界）の記事は入れない。`id` の順に並べる。

作り方は [REQ-SPOT-REFERENCES](../requirements/REQ-SPOT-REFERENCES.md) F-1〜F-10 と [REQ-RICH-TALK](../requirements/REQ-RICH-TALK.md) F-1〜F-8 のとおり。中身が変わらない週に `ETag` を変えないよう、`spots` のキーは `id` の順に並べる。

例:

```json
{
  "format": "yorisoi-spot-refs",
  "version": 1,
  "layer": "refs",
  "tile": "xn77k",
  "generatedAt": "2026-12-13T03:10:44Z",
  "license": "CC-BY-SA-4.0",
  "attribution": "Wikipedia の記事（CC BY-SA 4.0）と各自治体のオープンデータ（CC BY 4.0）をもとに、整えて切ったもの",
  "notices": { "CC-BY-SA-4.0": "Wikipedia の記事をもとに改変（CC BY-SA 4.0）" },
  "spots": {
    "way/123456": [
      { "source": "wikipedia", "part": "summary", "text": "東京都墨田区にある神社。…", "title": "高木神社 (墨田区)", "publisher": "Wikipedia", "url": "https://ja.wikipedia.org/wiki/…", "license": "CC-BY-SA-4.0", "retrieved": "2026-12-13" }
    ]
  },
  "areas": [
    { "id": "way/456", "name": "曳舟川", "kind": "river", "points": [35.71612, 139.81604, 35.71789, 139.81723], "refs": [
      { "source": "wikipedia", "part": "history", "text": "…", "title": "曳舟川", "publisher": "Wikipedia", "url": "https://ja.wikipedia.org/wiki/…", "license": "CC-BY-SA-4.0", "retrieved": "2026-12-13" }
    ] }
  ]
}
```

### 催しの層

`events` の層の項目（共通の項目に加えて）:

| 項目 | 型 | 内容 |
|---|---|---|
| `eventsFrom` | 文字列 | 入れた催しの期間の初め。作った日（日本時間の `YYYY-MM-DD`） |
| `eventsUntil` | 文字列 | 入れた催しの期間の終わり。`eventsFrom` の 30 日後 |
| `events` | 配列 | 催し（下の表）。1 件以上 |

`osmTimestamp` は、催しの位置をスポットと突き合わせたときの OSM データの時刻（同じバッチの `base` と同じ）。

催し:

| 項目 | 型 | 必須 | 内容 |
|---|---|---|---|
| `id` | 文字列 | ○ | `{団体コード 6 桁}:{行の ID}`。行の ID がなければ `{団体コード}:h:{名前・開始日・位置から作った 16 桁の 16 進}`。週をまたいで同じ催しは同じ `id` |
| `name` | 文字列 | ○ | イベント名 |
| `startDate`・`endDate` | 文字列 | ○ | 日本時間の `YYYY-MM-DD`。1 日だけなら同じ値 |
| `startTime`・`endTime` | 文字列 | | 日本時間の `HH:MM`。分からなければ置かない |
| `venue` | 文字列 | ○ | 場所名称 |
| `lat`・`lon` | 数値 | ○ | 位置。小数 5 桁。`precision` が `area` なら町字の代表点 |
| `precision` | 文字列 | ○ | `point`（会場の地点）か `area`（町のあたり） |
| `area` | 文字列 | | `precision` が `area` のとき必須。町字の名前（例: `垂水市本町`） |
| `summary` | 文字列 | | 概要、なければ説明の先頭。120 字まで |
| `conditions` | 文字列 | | 開催条件・開始日時特記事項（例: `雨天中止`）。80 字まで |
| `url` | 文字列 | | 催しの頁（`http`・`https`） |
| `source` | オブジェクト | ○ | `publisher`（自治体名）・`dataset`（データセットの頁の URL）・`license`（`CC-BY-4.0`・`CC-BY-2.1-JP`・`CC-BY`（版の書かれていない CC BY）・`CC0-1.0`・`PDL-1.0`） |

値がない項目は置かない（空の文字列を置かない）。催しは `startDate`・`name` の順に並べる。どの行を残し、位置をどう求めるかは REQ-LOCAL-EVENTS F-7〜F-16・F-20 に従う。

例（`events`）:

```json
{
  "format": "yorisoi-spot-tile",
  "version": 1,
  "layer": "events",
  "tile": "wvsgq",
  "osmTimestamp": "2026-11-17T20:21:03Z",
  "generatedAt": "2026-11-18T03:40:12Z",
  "license": "ODbL-1.0",
  "attribution": "© OpenStreetMap contributors",
  "eventsFrom": "2026-11-18",
  "eventsUntil": "2026-12-18",
  "events": [
    {
      "id": "462144:h:3f9a0c21b7d4e815",
      "name": "たるみず千本イチョウ祭り",
      "startDate": "2026-11-28",
      "endDate": "2026-12-06",
      "venue": "垂水千本イチョウ",
      "lat": 31.52811,
      "lon": 130.72042,
      "precision": "point",
      "url": "https://www.city.tarumizu.lg.jp/kanko/koi/miryoku/meisho/senbon.html",
      "source": { "publisher": "鹿児島県垂水市", "dataset": "https://data.bodik.jp/dataset/7b0056f5-0a24-462d-a546-bc20f84ce459", "license": "CC-BY-4.0" }
    }
  ]
}
```

## タイルの単位と位置

- 位置: ノードはその座標。ウェイとリレーションは、外接する四角形の中心（Overpass の `center` と同じ）。小数 5 桁に丸める
- タイル: 位置が入る geohash 5 桁のタイルに入れる。輪郭がタイルの外に出ていても、中心があるタイルに丸ごと入れ、ほかのタイルには入れない
- 輪郭: ウェイは自分の形。リレーションはメンバーのウェイごとの線（組み立てた輪でもよい。アプリは線の集まりとして扱う）。Douglas-Peucker で 5m に間引き、小数 5 桁に丸める
- 面か線か（`area`）: ウェイは、閉じていて `area` が `no` でなければ面。リレーションは、`type` が `multipolygon` か `boundary` なら面。今の `OverpassClient.shapeOf` と同じ
- 同じ場所がノードと面の両方にあるとき、施設が建物とノードの両方にあるときの重複は、バッチでは除かない。アプリが今と同じ規則で除く

## 抜き出しの条件

今の `OverpassClient.query` と同じ条件で抜き出す。件数の上限はかけない。条件を変えるときは、`OverpassClient` とバッチを同時に変え、本書を改める。

スポット（`base` の `spots`。`name` があるもの）:

| 条件 |
|---|
| `historic` がある |
| `tourism` が `attraction`・`museum`・`viewpoint`・`artwork`・`gallery` |
| `amenity=place_of_worship` |
| `leisure` が `park`・`garden` |
| `natural` が `tree`・`peak`・`spring`・`water`・`beach` |
| `railway=station` |
| `man_made=bridge` |
| ウェイで `highway` があり、`bridge` があって `no` でなく、`name` が「橋」で終わる |
| ウェイで `highway` があり、`name` が「坂」で終わる |
| `amenity` が `library`・`theatre` |

施設（`base` の `facilities`）。上から順に、最初に合う種類にする:

| `kind` | 条件 |
|---|---|
| `TOILETS` | `amenity=toilets`、`access` が `private`・`no` でない |
| `DRINKING_WATER` | `amenity=drinking_water`、`access` が `private`・`no` でない |
| `VENDING_MACHINE` | `amenity=vending_machine`、`vending` が `ticket`・`parking`・`cigarette`・`excrement`・`condom`・`newspaper`・`fuel`・`photo` を含まない |
| `SHELTER` | `amenity=shelter`、`access` が `private`・`no` でない |
| `BENCH` | `amenity=bench` |
| `BICYCLE_PARKING` | `amenity=bicycle_parking`、`access` が `private`・`no` でない |
| `CONVENIENCE_STORE` | `shop=convenience` |
| `BICYCLE_SHOP` | `shop=bicycle` |
| `BICYCLE_PUMP` | `amenity=bicycle_repair_station` で `service:bicycle:pump=yes`、または `amenity=compressed_air` で `access` が `private`・`no` でない |
| `TOURIST_INFO` | `tourism=information` で `information=office`。`min_age` があるもの、名前に「無料案内所」「無料情報館」「優良店」を含むもの（夜の店の案内所）を除く |
| `LUGGAGE_LOCKER` | `amenity=luggage_locker`、`access` が `private`・`no` でない |

施設の条件に合う要素は、スポットやお店に入れない。

信号（`base` の `signals`）: ノードで `highway=traffic_signals`。

お店（`shops` の `shops`。`name` があり、`brand` も `brand:wikidata` もないもの）:

| 店の種類（API-CHANNEL-PACKAGE） | 条件 |
|---|---|
| `restaurant` | `amenity=restaurant` |
| `cafe` | `amenity` が `cafe`・`ice_cream` |
| `market` | `amenity=marketplace` |
| `sweets` | `shop` が `confectionery`・`pastry`・`bakery`・`chocolate` |
| `food_shop` | `shop` が `deli`・`tea`・`coffee`・`alcohol`・`wine`・`seafood`・`butcher`・`greengrocer`・`cheese`・`spices`・`tofu`・`rice` |
| `crafts` | `shop` が `craft`・`gift`・`antiques`・`art` |
| `shop` | `shop` が `books`・`second_hand`・`stationery`・`fabric`・`clothes`・`shoes`・`bag`・`jewelry`・`leather`・`musical_instrument`・`music`・`toys`・`florist`・`kitchen`・`interior_decoration` |

スポットの条件とお店の条件の両方に合う要素は、スポットに入れる。

用事（`errands` の `errands`。`name` があり、`access` が `private`・`no` でないもの。チェーン店も入れる）。kit-requests の `RequestKind` が店と駅を探す種類（[REQ-REQUESTS](../requirements/REQ-REQUESTS.md)「要望の種類」）を合わせたもの:

| 条件 |
|---|
| `amenity` が `restaurant`・`fast_food`・`food_court`・`cafe`・`ice_cream`・`pharmacy` |
| `shop` が `confectionery`・`pastry`・`bakery`・`supermarket`・`drugstore`・`chemist`・`department_store`・`mall`、またはお店の `food_shop`・`crafts`・`shop` の値 |
| `railway=station`、または `public_transport=station` |

用事の条件は、スポット・施設・お店の条件と別に判定する。スポットやお店にも入る要素（名前のある駅・チェーンでない飲食店）は、`errands` にも入る。施設の条件に合う要素（コンビニなど）は `errands` に入れず、要望では `base` の `facilities` から探す。

## アプリの取り方

| No. | 決まり |
|---|---|
| AP-1 | 検索の中心から 1,000m の円にかかるタイル（1〜4 枚）を取る。同時に取ってよい |
| AP-2 | 取ったタイルを合わせ、Overpass と同じ距離で絞る: スポット 1,000m、`near` の施設（自販機・ベンチ）250m、そのほかの施設 600m、お店 400m、信号 600m。そのうえで `OverpassClient.parse` と同じ規則で重複を除き（同じ名前の駅・橋・坂が 300m 以内にあれば 1 つにまとめる。タイルをまたいでもまとめる）、種類を決め、`NearbyResult` にする |
| AP-3 | お店はチャンネルの店の種類（`searchedKinds`）に合うものだけ、施設はアプリが探す種類（`facilityKinds`）だけ、信号は `signals` を求めるアプリだけ使う |
| AP-4 | 残っているタイルは、取った時刻から設定の期間（`freshMs`。既定 7 日）までは取り直さずに使う。過ぎたら `If-None-Match` で取り直す。取れなければ 90 日まで使う。90 日を過ぎたタイルは消す |
| AP-5 | 残すかどうか・期間・消すは、今の設定（スポットの答えを残す）に従う。残さない設定では、取ったタイルを端末に保存せず、アプリが動いている間だけメモリに置く |
| AP-6 | よく通る道の先読み（REQ-FREQUENT-WAYS F-6）は、道から 1,000m 以内にかかるタイルのうち、新しいものが残っていないタイルを取る。間を空けなくてよい |
| AP-7 | 1 つでもタイルが使えないとき（AP-1 の円にかかるタイルのうち、取れず残ってもいないものがあるとき）は、その検索は今と同じく Overpass に問い合わせる |
| AP-8 | 知らない項目・知らない `kind` は無視する。`format` が違う、`version` が 1 でない、JSON として読めないタイルは、取れなかったものとして扱う |
| AP-9 | `events` は、チャンネルの `talk.events.localEvent` が真で、雑談（`chat`）か予告（`preview`）のどちらかが真のときだけ取る（REQ-LOCAL-EVENTS F-25）。取るタイルは AP-1 と同じ（1,000m の円にかかる 1〜4 枚） |
| AP-10 | 残し方・取り直しは AP-4・AP-5 と同じ。ただし、今日が `eventsUntil` を過ぎたタイルは使わない |
| AP-11 | `events` が取れず残ってもいないときは、近くの催しがないものとして続ける。Overpass には問い合わせない |
| AP-12 | 近くの催しを選ぶときは、端末で今日の日付と時刻、距離（1,000m）で絞る（REQ-LOCAL-EVENTS F-24）。`source` の値は AI に渡し、記録に残す |
| AP-14 | `refs` は、チャンネルの `guide.refs`（API-CHANNEL-PACKAGE）が偽でないとき、`base` と同じタイル（AP-1 の 1〜4 枚）を取る。残し方・取り直しは AP-4・AP-5 と同じ |
| AP-15 | `refs` が取れず残ってもいないときは、参考の文章がないものとして続ける。スポットの検索と Overpass への問い合わせは変えない。Overpass から取ったスポットには参考の文章を付けない |
| AP-16 | `areas` は、取った `refs`（AP-14 の 1〜4 枚）のものを `id` でまとめ、`points` は合わせて使う。知らない `source`・`part`・`kind` の件と、`points` のない件は使わない。話すのは、いまいる場所の近くのもの（町は代表点から 1 km、川と街道は点のどれかから 300 m 以内。REQ-RICH-TALK F-15）だけ |
| AP-17 | `errands` は、要望の種類が店か駅を探すとき（`RequestKind.needsErrandLayer`）だけ取る。取るタイルは、要望の範囲（REQ-REQUESTS F-3。広げたときはその範囲）の円にかかるすべてのタイル。施設を探す種類では、同じタイルの `base` も取る。残し方・取り直しは AP-4・AP-5 と同じ |
| AP-18 | AP-17 のタイルのうち 1 つでも取れず残ってもいないときは、その要望の種類と条件だけを Overpass に問い合わせる（REQ-REQUESTS F-5）。スポットの検索は変えない |
| AP-13 | `places` は、スポットの検索で取った `base`（AP-1 の 1〜4 枚）のものを合わせて使う。同じ町名に違う読みがあれば、その町名を使わない。`places` のないタイルは、町名の読みがないものとする |

## エラー表

| 場面 | アプリの動き |
|---|---|
| 404 | 範囲外。残っているそのタイルを消し、Overpass に問い合わせる |
| 5xx・通信の失敗・時間切れ | 残っているタイルを使う。なければ Overpass |
| 読めないタイル（AP-8） | 取れなかったものとして扱い、残さない |
| Overpass も失敗 | 今と同じ（待ってから問い合わせ直す、近くの残っている答えを使う） |

## 確認観点

| No. | 観点 |
|---|---|
| CK-1 | 同じ地点で、タイルから作った `NearbyResult` と Overpass の答えが、上限を除いて同じ種類・件数になる（スポット・施設・お店・信号） |
| CK-2 | タイルの境目の近くで、隣のタイルの要素も距離の中に入る |
| CK-3 | 304 で残っているタイルを使い、中身を送られない |
| CK-4 | 404 のタイルでは Overpass に問い合わせ、残っているそのタイルを消す |
| CK-5 | 配信が止まっているとき、残っているタイル、なければ Overpass で今と同じに動く |
| CK-6 | `searchedKinds` が空のチャンネルでは `shops` を取らない |
| CK-7 | バッチの書き出したタイルが `spot-tile.schema.json` に合う |
| CK-8 | アプリの要求にクエリ文字列・インストール ID・位置が入らない |
| CK-9 | `wikidata` が[Wikidata の値](#wikidata-の値)の確かめに通った項目のものだけで、空の値を持たない |
| CK-10 | `events` のタイルが `spot-tile.schema.json` に合い、`eventsFrom` から `eventsUntil` までに開かれる催しだけを持ち、すべての催しに `source` がある |
| CK-11 | 催しのなくなったタイルが消され（404）、アプリが残っていたそのタイルを消す |
| CK-12 | `talk.events.localEvent` が偽のチャンネルでは `events` を取らない。`events` が取れなくても、`base` の検索は今と同じに動く |
| CK-13 | `places` が[町名の読み](#町名の読み)の作り方どおりで（1 字の名前・読みが 2 つある名前・一覧の名前がない）、`name` の順に並ぶ |
| CK-14 | `refs` のファイルが `spot-refs.schema.json` に合い、`spots` のキーがそのタイルの `base` のスポットだけで、文に URL・メールアドレス・電話番号が残らない |
| CK-15 | `guide.refs` が偽のチャンネルでは `refs` を取らない。`refs` が取れなくても、`base` の検索は今と同じ |
| CK-16 | `errands` を足しても、`base`・`shops` の中身が変わらない（REQ-REQUESTS AC-2）。要望が出ないときは `errands` を取らない |

## 互換性方針・移行メモ

- パスは `/v1`、タイルの `version` は `1`。項目を足すこと、施設の `kind` を足すこと（`FacilityKind` に種類を足すとき）は互換の変更とし、アプリは知らないものを無視する
- 抜き出しの条件を広げること（スポットやお店の種類を足す）、`wikidata` に項目を足すことは互換の変更とする。アプリは自分が知る条件で分け、合わない要素を使わない
- `errands` の層を足すことは互換の変更とする。古いアプリは `errands` を取らない
- `events` の層を足すこと、催しに項目を足すこと、`source.license` に値を足すことは互換の変更とする。古いアプリは `events` を取らない。アプリは知らない `license` の値の催しも使う（ライセンスは運営がバッチで確かめている）
- `base` に `places` を足すことは互換の変更とする。古いアプリは `places` を無視する。足した週には、町のあるタイルの `ETag` がすべて変わる
- `refs` の層を足すこと、`part`・`source`・`kind`・`license` に値を足すことは互換の変更とする。古いアプリは `refs` を取らない
- 項目の削除・意味の変更・タイルの単位の変更は `/v2` で行い、`/v1` は古いアプリが残る間置き続ける（期間は運営が決める）
- 移行: `kit-geo` がタイルを読めるようになるまでは、アプリは今のまま Overpass を使う。タイルを読めるアプリでも、タイルが取れなければ Overpass に戻るので、配信を作る前に出してよい

## 制約

- バッチは公開の Overpass を使わない（API-SPOT-TILES）
- 配信はアクセスログを残さない（ST-7）
- 抜き出しの条件は `OverpassClient.query` と同じに保ち、チャンネルの店の種類（API-CHANNEL-PACKAGE）と `FacilityKind` に従う。種類が増えたらバッチも合わせる
- 運営の担当者は 1 人（CHANNELS C-10）。運用は警報の知らせと、前の週のタイルを残すことで回す

## 見直しの条件

- 1 枚のタイルが大きすぎる地域が出たとき（都心で gzip 後 500KB を超えるなど。geohash 6 桁に細かくするか、層を分ける）
- 1 週間の遅れが散策の案内で問題になったとき
- Geofabrik の抽出が使えなくなったとき
- 日本の外でも使うことになったとき

## 未決事項・リスク

なし。

リスク:
- 端末で 1〜4 枚を合わせて絞るので、都心では 1 回の検索で数 MB の JSON を読むことがある（gzip 前で 1 枚 約 500KB）。読み込みの時間とメモリに気をつける
- 抜き出しの条件が `OverpassClient` とずれると、予備に戻ったときと答えが変わる（CK-1 で確かめる）
- 日本全体の pbf から輪郭を組み立てるには、数 GB のメモリが要る
- 配信が止まると、端末にタイルが残っていない地域では Overpass に戻るので、遅さと失敗が増える

## 関連ドキュメント・参照リンク

- [API-SPOT-TILES](API-SPOT-TILES.md)
- [API-CHANNEL-PACKAGE](API-CHANNEL-PACKAGE.md)（店の種類）
- [REQ-FREQUENT-WAYS](../requirements/REQ-FREQUENT-WAYS.md)（F-6）
- [REQ-LOCAL-EVENTS](../requirements/REQ-LOCAL-EVENTS.md)（地域の催し）
- [地名の読み](../overview/place-readings.md)（町名の読みを読み上げでどう使うか）
- [郵便番号データ（日本郵便）](https://www.post.japanpost.jp/zipcode/download.html)・[位置参照情報（国土交通省）](https://nlftp.mlit.go.jp/isj/)
- [`api/spot-tile.schema.json`](api/spot-tile.schema.json)
- [geohash](https://en.wikipedia.org/wiki/Geohash)
- [OpenStreetMap の著作権とライセンス](https://www.openstreetmap.org/copyright)
