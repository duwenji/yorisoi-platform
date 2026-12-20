# kit-requests

アプリ利用者の要望（食事・コンビニ・トイレなど）を決まった型に直し、出す候補と話す定型文を決める部品です。3 アプリで使います。要件は [REQ-REQUESTS](../docs/requirements/REQ-REQUESTS.md)。地図のデータから探す部分は kit-geo、画面と話す順番は各アプリと kit-walk が受け持ちます。Android に依存しません。

| 部品 | 内容 |
|---|---|
| `RequestKind` | 要望の種類（`meal`・`cafe`・`toilets`・…）。`facilities` は基本の層で探す kit-geo の `FacilityKind` の名前、`matches(tags)` は用事の層の店・駅がその種類か。`WALK`・`TRAVEL`・`CYCLE` が各アプリのボタンの並び（F-2） |
| `Request` | 要望（種類・条件・範囲・写せなかった言葉）。`of(kind, mover)` がボタンの要望、`parse(...)` が AI の答えから知っている値だけで作る要望（F-1）、`widened()` が範囲を 2 倍にした要望（F-3） |
| `Mover` | 歩き（既定 800 m、1 分 80 m）と自転車（既定 2,000 m、1 分 250 m） |
| `RequestCondition`・`CuisineKind` | OSM のタグに写せる条件（料理の種類・車いす・外の席・持ち帰り・禁煙）と、料理の種類の一覧 |
| `OpeningHours` | `opening_hours` から、ある時刻に開いているか（`OPEN`・`CLOSED`・`UNKNOWN`）。読めない書き方は `UNKNOWN`（F-6） |
| `Candidates` | 範囲・条件に合い、閉まっていない場所を、開いているもの→分からないものの順、それぞれ近い順に、チェーンは 1 つにして最大 10 件、番号を付けて返す（F-7・F-8）。施設は営業時間がないので `open` が null |
| `RequestLines` | 候補を話す定型文（最初の 3 件）と、見つからなかったときの定型文。4 言語（F-17・F-18） |

## 使い方

```kotlin
val request = Request.of(RequestKind.MEAL, Mover.WALK)
val candidates = Candidates.choose(places, request, LocalDateTime.now(ZoneOffset.ofHours(9)))
val line = if (candidates.isEmpty()) RequestLines.none(request.widened()) else RequestLines.found(request, candidates)
```

`places` は、探す側（kit-geo）が `RequestKind` の `facilities` と `matches` で集めた `Place` の一覧です。祝日（`PH`）の規則を使うには、`choose` に `holiday`・`holidayBefore` を渡します（kit-calendar の祝日）。
