# kit-requests

アプリ利用者の要望（食事・コンビニ・トイレなど）を決まった型に直し、出す候補と話す定型文を決める部品です。3 アプリで使います。要件は [REQ-REQUESTS](../docs/requirements/REQ-REQUESTS.md)。地図のデータから探す部分は kit-geo、画面と話す順番は各アプリと kit-walk が受け持ちます。Android に依存しません。

| 部品 | 内容 |
|---|---|
| `RequestKind` | 要望の種類（`meal`・`cafe`・`toilets`・…）。`facilities` は基本の層で探す kit-geo の `FacilityKind` の名前、`errand` は用事の層の店・駅を見分けるタグと値（タイルのバッチと kit-geo の Overpass の問い合わせも同じ一覧を使う）、`matches(tags)` は名前のある店・駅がその種類か。`WALK`・`TRAVEL`・`CYCLE` が各アプリのボタンの並び（F-2） |
| `Request` | 要望（種類・条件・範囲・写せなかった言葉）。`of(kind, mover)` がボタンの要望、`parse(...)` が AI の答えから知っている値だけで作る要望（F-1）、`widened()` が範囲を 2 倍にした要望（F-3） |
| `Mover` | 歩き（既定 800 m、1 分 80 m）と自転車（既定 2,000 m、1 分 250 m） |
| `RequestCondition`・`CuisineKind` | OSM のタグに写せる条件（料理の種類・車いす・外の席・持ち帰り・禁煙）と、料理の種類の一覧 |
| `OpeningHours` | `opening_hours` から、ある時刻に開いているか（`OPEN`・`CLOSED`・`UNKNOWN`）。読めない書き方は `UNKNOWN`（F-6）。開いているときに次に閉まる時刻（`closesAt`、段 3 の F-32） |
| `Candidates` | 範囲・条件に合い、閉まっていない場所を、開いているもの→分からないものの順、それぞれ近い順に、チェーンは 1 つにして最大 10 件、番号を付けて返す（F-7・F-8）。施設と駅は営業時間を言わないので `open` が null（`RequestKind.hasHours`） |
| `RequestLines` | 候補を話す定型文（最初の 3 件）と、見つからなかったときの定型文。選んだ候補・施設へ向かう間の定型文（`destinationStarted`・`destinationNear`・`destinationArrived`・`destinationRerouted`・`destinationLeft`。段 3 の F-29〜F-34）。4 言語（F-17・F-18） |
| `DestinationFacts` | 向かう先のタグから話すこと（段 3）: AI が使えないときの紹介（`intro`。「〇〇は、ラーメンの店です。」）と、着いたときのその場の情報（`arrival`。閉まる時刻・支払い・禁煙・車いす・持ち帰り・トイレ）。着いたときに話すタグは紹介に渡さない（`forIntro`） |

段 2 の自由入力では、文を運営の AI の中継に `kind: request` で送り、要望の型の JSON に直してもらう（F-13）。固定の指示は core-prompt の `common/request/system`（`CommonPrompts.Request.SYSTEM`）で、種類・条件・料理の綴りはこのモジュールの一覧と同じ（`RequestPromptTest` で確かめる）。答えは `RequestReply.read` で読む。最初の `{` から最後の `}` までを JSON として読み（モデルがコードの囲みを付けることがある）、要望（`Read`）・地図では答えられない頼み（`NotAKind`、種類が空）・読めない答え（`Unreadable`、知らない種類も）に分ける。中身は `Request.parse` に渡す。種類が空のときに話す「できること」は `RequestLines.canDo`（種類は `RequestKind.inWords`: ボタンの種類と、言葉でだけ頼める食料品・日用品と買い物）。org.json は compileOnly（Android の中にある）。

## 使い方

```kotlin
val request = Request.of(RequestKind.MEAL, Mover.WALK)
val candidates = Candidates.choose(places, request, LocalDateTime.now(ZoneOffset.ofHours(9)))
val line = if (candidates.isEmpty()) RequestLines.none(request.widened()) else RequestLines.found(request, candidates)
```

`places` は、kit-geo の `SpotRepository.placesFor(request, from)` が返す `RequestPlaces` の `places` です（タイルの用事の層・基本の層、取れなければ Overpass）。祝日（`PH`）の規則を使うには、`choose` に `holiday`・`holidayBefore` を渡します（kit-calendar の祝日）。
