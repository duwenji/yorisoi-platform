# スポットの解説 段 1（中身のない文を渡さず、根拠のない場所は決まった文にする）実装計画

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 解説に渡すものから中身のない文を除き、根拠が残らない場所では AI を呼ばずに「〇〇です。」のような決まった文を話す。

**Architecture:** 文の判定・スポットの根拠の判定・決まった文は kit-geo に 1 つずつ置き、kit-walk（SanpoGuide・TabiGuide）と CycleGuide が同じものを使う。根拠がないとき `builtin:ai-guide` は新しい理由 `UNGROUNDED` を返し、そのあとは今の候補の順に従って `builtin:fallback-text` が文を返す。

**Tech Stack:** Kotlin（platform の kit-geo・kit-channel・kit-walk、CycleGuide のアプリ）、JUnit 4、Python（`tools/prompt_replay.py`）。

**Spec:** [2027-01-01-guide-frame-design.md](../specs/2027-01-01-guide-frame-design.md) の「段 1」と「確かめ方」。段 2〜4 は、段 1 の結果を見てから別の計画にする。

## Global Constraints

- 根拠のない場所では AI を呼ばない（前もって作るとき・予告のあと・きっかけ・詳しい画面でも）。1 日の回数に数えない
- 判定に迷う文は渡す。中身のある文を落とすほうが害が大きい
- 雑談の「周りの見どころ」と「地名と土地の話」、向かう先の紹介、話しかけの指示は変えない
- 近い順に 5 つまで選ぶ決まり（REQ-RICH-TALK F-14）は変えず、選んだあとで落とす
- 判定は表示の文字（`SpotFact.label`）でなく、タグと Wikidata の値で決める
- プロンプトのファイルは変えない
- 公開のリポジトリに、記録から利用者のいた場所が分かる情報を書かない。試験の文は、有名な場所か架空の名前にする
- 正本の文書には今の状態だけを書く
- push・PR の作成・マージ・公開・リリースは、そのつど開発者の了承を得る

## Review Focus

1. 前もって作ろうとしたときは根拠がなく、着いたときに文章が届いている → AI の解説になり、距離を言ってよい「その場の解説」として扱われる（タスク 4・6）
2. 空の説明・「。」だけの文・長い説明文 → 落ちずに判定でき、時間もかからない（タスク 1）
3. 名前のない地点のきっかけ → 今までどおり何も話さない（タスク 4・6）
4. 素材集の資料だけがあり、タグも参考の文章もない場所 → AI の解説のまま（タスク 2・6）
5. AI の設定がない利用者 → 根拠のない場所でも、今までどおり設定を促す文（`fallback/guide`）が出る（タスク 4）

---

### Task 1: 中身のない文の判定（platform、ブランチ `feat/guide-frame-review`）

**Files:**
- Create: `kit-geo/src/main/java/io/github/duwenji/yorisoi/kit/geo/BareText.kt`
- Test: `kit-geo/src/test/java/io/github/duwenji/yorisoi/kit/geo/BareTextTest.kt`

**Interfaces:**
- Produces: `object BareText { fun isBare(sentence: String): Boolean; fun tells(text: String): Boolean; fun landText(text: String): String? }`
  - `isBare`: 1 文が場所・種類・宗派・運営者だけを言う
  - `tells`: 文に分けて、`isBare` でない文が 1 つでもある。空白だけなら偽
  - `landText`: 土地の話の文から、町名などの文と `isBare` の文を除いて元の順につなぐ。残りが 20 字に満たなければ null

- [ ] **Step 1: 失敗する試験を書く**

```kotlin
@Test
fun `a sentence with only the place, the kind and the sect is bare`() {
    for (s in listOf(
        "高岩寺は、東京都豊島区巣鴨にある曹洞宗の寺院。",
        "根津神社は、東京都文京区根津にある神社。",
        "真性寺（しんしょうじ、旧字体：眞性寺）は、東京都豊島区巣鴨にある真言宗豊山派の寺院。",
        "碑文谷公園は、東京都目黒区碑文谷にある目黒区立の公園である。",
        "東京都千代田区・文京区にある東日本旅客鉄道・東京都交通局の駅",
        "葛飾区柴又にある神社",
    )) assertTrue(s, BareText.isBare(s))
}

@Test
fun `a sentence that tells of the place is not bare`() {
    for (s in listOf(
        "和田倉橋とは、東京都千代田区にある、江戸城跡の内郭門のひとつである和田倉門に架かっていた橋。",
        "湯島天満宮は、東京都文京区湯島三丁目にある天満宮で、菅原道真を含む二柱の祭神を祀る神社。",
        "日枝神社は、東京都千代田区永田町二丁目にある、山王信仰の神社。",
        "山本亭は、東京都葛飾区柴又七丁目にある、1920年代に建てられた近代和風建築の邸宅。",
        "東京都北区にある日光御成道の一里塚",
        "A small shrine rebuilt in 1923",
    )) assertFalse(s, BareText.isBare(s))
}

@Test
fun `a text tells when one of its sentences does`() {
    assertTrue(BareText.tells("東京都豊島区巣鴨にある真言宗豊山派の寺院。江戸六地蔵の第3番。"))
    assertFalse(BareText.tells("葛飾区柴又にある神社"))
    for (s in listOf("", " ", "。", "。。")) assertFalse(BareText.tells(s))
}

@Test(timeout = 1000)
fun `a long text is judged at once`() {
    BareText.tells("東京都足立区の".repeat(2000))
}

@Test
fun `the land's text keeps only what tells of the land`() {
    assertNull(BareText.landText("架空町は、東京都足立区の町名。現行行政地名は架空町一丁目から架空町七丁目。郵便番号は000-0000。"))
    assertNull(BareText.landText("架空町は、東京都足立区の町名。古くは湿地だった。"))
    assertEquals(
        "江戸時代に新田として開かれ、明治まで水田が広がっていた。",
        BareText.landText("架空町は、東京都足立区の町名。江戸時代に新田として開かれ、明治まで水田が広がっていた。人口は1万人。"),
    )
}
```

- [ ] **Step 2: 失敗を確かめる**。`./gradlew :kit-geo:testDebugUnitTest --tests "*BareTextTest*"`。期待: `BareText` がなくコンパイルに失敗
- [ ] **Step 3: `BareText` を書く**。文は `。！？` で分ける。`isBare` は次の順（記録の文で確かめた式。入れ子の繰り返しを使わないので、長い文でも時間がかからない）

```kotlin
// 1. 括弧の中（…）(…) と、文末の「。」、である|です|だ、の1つ|の一つ|のひとつ を除く
// 2. 始めの「〇〇は、」「〇〇とは、」を 1 回だけ除く: ^[^、。]{1,30}?は、?
// 3. 終わりが KIND でなければ false
// 4. SPLIT で分け、空の部分を除く。最後の部分は 12 字以内で に・が・を・は・で を含まない
// 5. 残りのどの部分も「HEAD かつ PLACE」か SECT か WHO なら true
private val KIND = Regex("(?:寺院|神社|寺|社|公園|庭園|駅|停留場|橋|坂|博物館|美術館|図書館|教会|別院|分祠|施設|建物|史跡|祠|学校|大学|劇場|商店街|通り|町名|地名)$")
private val SPLIT = Regex("にある|に所在する|に位置する|に鎮座する|の|、|・|および|及び")
private val HEAD = Regex("^(?:日本$|東京都|北海道|京都府|大阪府|[^都道府県]{2,3}県|[^都道府県区市町村]{1,6}[区市町村])")
private val PLACE = Regex("^(?:日本|(?:東京都|北海道|(?:京都|大阪)府|[^都道府県]{2,3}県)?(?:[^都道府県区市町村]{1,6}[区市町村])?[^をはで]{0,16})$")
private val SECT = Regex("^.{0,12}(?:宗|派|系|派.{0,4}本山|流)$")
private val WHO = Regex("(?:地下鉄|旅客鉄道|電鉄|鉄道|交通局|区立|市立|都立)$")
// landText で除く文
private val ADMIN = Regex("町名|地名|行政|住居表示|丁目|管内|郵便番号|地域である|地域の一つ|人口|面積|世帯")
```

- [ ] **Step 4: 通ることを確かめる**。Step 2 と同じ命令。期待: PASS
- [ ] **Step 5: コミットする**。`git commit -m "kit-geo: 場所と種類だけの文を見分ける"`

### Task 2: スポットの根拠と土地の話（platform）

**Files:**
- Create: `kit-geo/src/main/java/io/github/duwenji/yorisoi/kit/geo/SpotGrounds.kt`
- Test: `kit-geo/src/test/java/io/github/duwenji/yorisoi/kit/geo/SpotGroundsTest.kt`

**Interfaces:**
- Consumes: `BareText`
- Produces:

```kotlin
object SpotGrounds {
    /** 地図データのうち、その場所だけのことを言うタグ。 */
    val TELLING_TAGS: Set<String> = setOf(
        "start_date", "historic:period", "artist_name", "architect", "heritage", "inscription", "subject", "material",
        "old_name", "name:etymology", "opening_date", "bridge:name", "height", "species", "cuisine", "ele",
    )
    /** 地図データ（タグと Wikidata）が、その場所だけのことを言うか。 */
    fun mapTells(poi: Poi): Boolean
    /** 近い順に見て、中身のある文が見つかった最初の町・川・街道。refs はその文 1 つだけにする。なければ null。 */
    fun landAt(areas: List<AreaRef>, lat: Double, lon: Double): AreaRef?
    /** 記録に残す「なぜ根拠がないか」。 */
    fun lack(poi: Poi, references: SpotReferences, refsAllowed: Boolean): Map<String, Any?>
}
```

- `mapTells`: `TELLING_TAGS` のどれかに空でない値があるか、Wikidata の `inception`・`heritage`・`architects`・`founders` のどれかがあるか、説明（タグの `description:ja`・`description` と Wikidata の `description` のどれか）が `BareText.tells`
- `landAt`: 届く範囲は今と同じ `distanceM <= reachM`。1 つの町・川・街道の中では `refs` の順に見る（要約が町名の説明だけでも、歴史に中身があれば使う）。渡す文は `BareText.landText` の結果を、`SpotReferences.cut` で `PART_MAX` のその部分の長さに収めたもの（`fit` は 30 字未満を捨て、20 字の決まりと合わないので使わない）
- `lack` の値: `"weakMap"` = 種類・宗教などの地図データはあった（`SpotFacts.of(poi).details` が空でない）、`"bareLand"` = 届く範囲に土地はあったが文が落ちた、`"refs"` = `"off"`（チャンネルが使わない）・`"unread"`（`references.isEmpty`）・`"none"`

- [ ] **Step 1: 失敗する試験を書く**

```kotlin
private fun poi(vararg tags: Pair<String, String>, wikidata: SpotWikidata? = null) =
    Poi("node/1", "架空寺", 35.0, 139.0, "寺院", mapOf(*tags), wikidata = wikidata)

@Test
fun `tags and values of the place itself tell, its kind, sect, hours and reading don't`() {
    assertFalse(SpotGrounds.mapTells(poi("religion" to "buddhist", "denomination" to "soto", "opening_hours" to "24/7", "fee" to "no", "operator" to "架空会", "name:ja-Hira" to "かくうじ", "name:en" to "Kaku-ji", "amenity" to "place_of_worship")))
    for (t in SpotGrounds.TELLING_TAGS) assertTrue(t, SpotGrounds.mapTells(poi(t to "1900")))
    assertFalse(SpotGrounds.mapTells(poi("start_date" to " ")))
}

@Test
fun `a description tells unless it says only the place and the kind`() {
    assertFalse(SpotGrounds.mapTells(poi(wikidata = SpotWikidata("Q1", description = "葛飾区柴又にある神社", kinds = listOf("神社")))))
    assertTrue(SpotGrounds.mapTells(poi(wikidata = SpotWikidata("Q1", description = "東京都北区にある日光御成道の一里塚"))))
    assertTrue(SpotGrounds.mapTells(poi("description" to "A small shrine rebuilt in 1923")))
    assertTrue(SpotGrounds.mapTells(poi(wikidata = SpotWikidata("Q1", founders = listOf("架空上人")))))
}

@Test
fun `the nearest land whose text tells is taken, its history when the summary is bare`() {
    val bare = "架空町は、東京都足立区の町名。"
    val told = "江戸時代に新田として開かれ、明治まで水田が広がっていた。"
    fun town(name: String, lat: Double, vararg texts: String) = AreaRef(
        "relation/$name", name, AreaRef.Kind.TOWN,
        texts.map { SpotRef(SpotRef.Source.WIKIPEDIA, SpotRef.Part.SUMMARY, it, name, "Wikipedia", "https://ja.wikipedia.org/wiki/x", "CC-BY-SA-4.0", "2026-12-20") },
        listOf(LatLon(lat, 139.0)),
    )
    assertEquals("乙町", SpotGrounds.landAt(listOf(town("甲町", 35.0, bare), town("乙町", 35.005, told)), 35.0, 139.0)?.name)
    assertEquals(told, SpotGrounds.landAt(listOf(town("甲町", 35.0, bare, told)), 35.0, 139.0)?.refs?.single()?.text)
    assertNull(SpotGrounds.landAt(listOf(town("甲町", 35.0, bare)), 35.0, 139.0))
    // 1 km より遠い町は見ない
    assertNull(SpotGrounds.landAt(listOf(town("丙町", 35.02, told)), 35.0, 139.0))
}
```

`lack` は、`refs` の 3 つの値と、`weakMap`・`bareLand` が真になる場合・偽になる場合を 1 つずつ確かめる。

- [ ] **Step 2: 失敗を確かめる**。`./gradlew :kit-geo:testDebugUnitTest --tests "*SpotGroundsTest*"`。期待: コンパイルに失敗
- [ ] **Step 3: `SpotGrounds` を書く**
- [ ] **Step 4: 通ることを確かめる**。期待: PASS
- [ ] **Step 5: 記録に当てて一覧を作る**。スクラッチパッドに置く使い捨ての試験で、TabiGuide と SanpoGuide の記録の解説の依頼（373 件）からタグ・地図データの情報・土地の話・一言を読み戻し、`BareText`・`SpotGrounds` に当てる。出すもの: 決まった文になる場所の一覧（名前・種類・持っていた地図データ）、落ちた一言、落ちた土地の話。期待: 決まった文は 41% 前後（記録には最も近い土地の話しか残っていないので、次に近いものを探す分の減りは出ない）。一覧は git の外の `yorisoi-tabiguide/history-data/` に置き、**開発者に見てもらう**。根拠のある場所が混ざっていたら、判定を直してから先へ進む
- [ ] **Step 6: コミットする**。`git commit -m "kit-geo: スポットの根拠と、中身のある土地の話を決める"`

### Task 3: 決まった短い文（platform）

**Files:**
- Create: `kit-geo/src/main/java/io/github/duwenji/yorisoi/kit/geo/SpotLine.kt`
- Test: `kit-geo/src/test/java/io/github/duwenji/yorisoi/kit/geo/SpotLineTest.kt`

**Interfaces:**
- Produces: `object SpotLine { fun saysKind(name: String, category: String): Boolean; fun plain(name: String, category: String, language: AppLanguage = Languages.current): String }`

`saysKind` は、名前が種類の言葉を含むか、次の終わりで終わるとき真。CycleGuide の `Lines.KINDS` の終わりをここへ移し、駅・橋・坂を足す。

| 種類 | 終わり |
|---|---|
| 寺院 | 寺・院・堂・庵・坊・不動・観音・地蔵・大師 |
| 神社 | 社・宮・稲荷・神明・権現・天神・八幡 |
| 教会 | 教会・会堂 |
| 史跡 | 跡・碑・塚・墓・像・門・城 |
| 博物館 | 館・ミュージアム・資料室 |
| 公園 | 園・広場・緑地・緑道・遊園 |
| 庭園 | 園・庭 |
| 展望スポット | 台・展望 |
| 図書館 | 館・室 |
| 劇場 | 場・座・亭・ホール |
| ギャラリー | 館・ギャラリー |
| 駅 | 駅 |
| 橋 | 橋 |
| 坂 | 坂 |

- [ ] **Step 1: 失敗する試験を書く**

```kotlin
@Test
fun `the plain line names the kind only when the name doesn't`() {
    fun ja(name: String, category: String) = SpotLine.plain(name, category, AppLanguage.JA)
    assertEquals("架空陸橋です。", ja("架空陸橋", "橋"))
    assertEquals("架空寺です。", ja("架空寺", "寺院"))
    assertEquals("かくう、カフェです。", ja("かくう", "カフェ"))
    // 駅は、地図の名前に「駅」がないことが多い
    assertEquals("架空駅です。", ja("架空", "駅"))
    assertEquals("架空駅です。", ja("架空駅", "駅"))
    // 総称は言わない
    for (c in listOf("スポット", "名所", "自然", "水辺")) assertEquals("架空の丘です。", ja("架空の丘", c))
}

@Test
fun `the plain line in the other languages`() {
    assertEquals("This is 架空寺.", SpotLine.plain("架空寺", "寺院", AppLanguage.EN))
    assertEquals("这里是架空寺。", SpotLine.plain("架空寺", "寺院", AppLanguage.ZH_HANS))
    assertEquals("여기는 架空寺입니다.", SpotLine.plain("架空寺", "寺院", AppLanguage.KO))
}
```

- [ ] **Step 2: 失敗を確かめる**。`./gradlew :kit-geo:testDebugUnitTest --tests "*SpotLineTest*"`。期待: コンパイルに失敗
- [ ] **Step 3: `SpotLine` を書く**
- [ ] **Step 4: 通ることを確かめる**。期待: PASS
- [ ] **Step 5: コミットする**。`git commit -m "kit-geo: 根拠のない場所の決まった短い文"`

### Task 4: 散歩の解説につなぐ（platform の kit-channel・kit-walk）

**Files:**
- Modify: `kit-channel/src/main/kotlin/io/github/duwenji/yorisoi/kit/channel/material/Producer.kt:105-106`
- Modify: `kit-walk/src/main/kotlin/io/github/duwenji/yorisoi/kit/walk/` の `guide/GuidePrompt.kt`（`thin`）、`guide/GuideRepository.kt`、`material/BuiltIns.kt`、`material/Narration.kt:90`、`companion/Surroundings.kt`（`guideVars`）、`app/WalkApplication.kt`（`landAt` と producer の組み立て）、`service/WalkService.kt:665-683`
- Test: `kit-channel/src/test/kotlin/.../material/ProducersTest.kt`・`CuesTest.kt`、`kit-walk/src/test/kotlin/.../guide/GroundedVarsTest.kt`・`NearbyVarsTest.kt`、Create `kit-walk/src/test/kotlin/.../material/UngroundedTest.kt`

**Interfaces:**
- Consumes: `BareText.tells`、`SpotGrounds.mapTells/landAt/lack`、`SpotLine.plain`
- Produces:
  - `MaterialResult.Reason.UNGROUNDED`（並びの最後に足す）
  - `GuidePrompt.thin(...)`: 引数は今のまま。中身は「資料・手がかり・参考の文章がなく、`SpotGrounds.mapTells` も偽」
  - `GuidePrompt.grounded(poi, grounds, researched, refs, land): Boolean` = `!thin(...) || land != null`
  - `GuideRepository.dropAhead(poiId: String)`: `makeAhead` の印を消す
  - `internal fun ungroundedLine(subject: Subject, after: MaterialResult.Unavailable?): String?`（`BuiltIns.kt`）: 理由が `UNGROUNDED` のときだけ `SpotLine.plain`。`PoiSubject` と名前のある `Subject.Point`（種類は `SpotKind.OTHER`）に答え、ほかは null
  - `AiGuideProducer` の引数 `onUngrounded: (Poi, Station) -> Unit = { _, _ -> }`

- [ ] **Step 1: 失敗する試験を書く**
  - `ProducersTest`: `UNGROUNDED` を返す部品の次の候補が呼ばれ、`context.after?.reason == Reason.UNGROUNDED` が渡る
  - `CuesTest`: 根拠なしを返す `builtin:ai-guide` を偽物で置き、①次の候補がチャンネルの素材なら、それが話される ②候補が `builtin:ai-guide` だけなら何も話されず、ほかの `present` は続く ③`narration: add` なら `builtin:fallback-text` の文が先、`present` の読み上げが後
  - `GroundedVarsTest` に足す:

```kotlin
@Test
fun `a spot with only its kind, sect and hours has nothing to go on without the land's story`() {
    val temple = Poi("node/5", "架空寺", 35.7, 139.8, "寺院", mapOf("religion" to "buddhist", "denomination" to "soto", "amenity" to "place_of_worship", "opening_hours" to "24/7"))
    assertTrue(GuidePrompt.thin(temple, emptyList(), null, emptyList()))
    assertFalse(GuidePrompt.grounded(temple, emptyList(), null, emptyList(), null))
    assertTrue(GuidePrompt.grounded(temple, emptyList(), null, emptyList(), town))
    assertTrue(GuidePrompt.grounded(temple, listOf(Ground("石段がある。", "架空の会", null, "c", 1, "r")), null, emptyList(), null))
    assertTrue(GuidePrompt.grounded(temple, emptyList(), listOf(mapOf("text" to "手がかり")), emptyList(), null))
}
```

  - `NearbyVarsTest`: 一言が「根津神社は、東京都文京区根津にある神社。」のスポットは `guideVars` に入らず、`companionVars` には今までどおり入る
  - `UngroundedTest`: `ungroundedLine` が、スポットと名前のある地点で文を返し、名前のない地点・理由が `FAILED`・`NO_KEY`・null のときは null を返す
- [ ] **Step 2: 失敗を確かめる**。`./gradlew :kit-channel:test :kit-walk:testDebugUnitTest`。期待: 新しい試験のコンパイルに失敗
- [ ] **Step 3: 実装する**
  - `AiGuideProducer.produce`: 順番は、`NO_KEY` の確認 → 参考の文章・手がかり・土地の話を集める → `GuidePrompt.grounded` が偽なら `guides.dropAhead(poi.id)`・`onUngrounded`・`Unavailable(UNGROUNDED)` → 今の `guideFor`。回数の上限の確認より前なので、上限に達したあとも決まった文が出る
  - `FallbackTextProducer.produce`: 始めに `ungroundedLine` を試し、null なら今の処理
  - `Narration.FIXED_LINE_INSTEAD` に `UNGROUNDED` を足す
  - `Surroundings.guideVars` の条件を `it.oneLine?.let(BareText::tells) == true` にする
  - `WalkApplication.landAt` の中身を `SpotGrounds.landAt(references.around(LatLon(lat, lon)).areas, lat, lon)` にする
  - `WalkApplication`: `onUngrounded` で `diagnostics.event("guide_fixed", "spot" to poi.name, …SpotGrounds.lack(poi, references.current, station.manifest.guideRefs))`
  - `WalkService.makeGuideAhead`: `spotGuide` の結果の `producer` が `builtin:ai-guide` のときだけ `guide_ahead` を記録する
- [ ] **Step 4: 通ることを確かめる**。`./gradlew :kit-geo:testDebugUnitTest :kit-channel:test :kit-walk:testDebugUnitTest`。期待: PASS
- [ ] **Step 5: コミットする**。`git commit -m "kit-walk: 根拠のない場所は AI を呼ばずに決まった文にする"`

### Task 5: 集計・正本・版（platform）

**Files:**
- Modify: `tools/prompt_replay.py`（`thin`、`metrics`）、`gradle.properties`（`yorisoiVersion=2.150.0`）
- Modify: `docs/overview/talk-quality.md`（P-4・P-15・S-10）、`docs/requirements/REQ-RICH-TALK.md`（F-13）、`docs/requirements/REQ-NEARBY-TALK.md`（スポットの解説）、`docs/contracts/API-MATERIALS.md`（組み込みの素材提供者の表と、理由の説明）

- [ ] **Step 1: 集計を直す**。`thin` を、タグは `SpotGrounds.TELLING_TAGS` と `description`、地図データの情報は「種類・宗教・開いている時間・料金・読み」以外だけを根拠に数える形にする。`metrics` に `fixed spot lines N`（`guide_fixed` の `spot` の異なり数）の 1 行を足す
- [ ] **Step 2: 確かめる**。`python tools/prompt_replay.py metrics` を、手元の記録の 1 回に流す。期待: エラーなく終わり、`guide_fixed` のない古い記録では `fixed spot lines 0`
- [ ] **Step 3: 正本を直す**
  - P-4: 根拠が残らないときは AI を呼ばず決まった短い文にする
  - P-15: 根拠の数え方を設計書 1-2 に、土地の話の選び方を 1-1 に合わせる
  - S-10: ①の数え方と、決まった文の件数
  - F-13: 解説に渡す一言は、場所と種類だけの文を除く
  - REQ-NEARBY-TALK: 決まった文の形（4 つの言語）
  - API-MATERIALS: 理由 `ungrounded` と、そのとき `builtin:fallback-text` が返す文
- [ ] **Step 4: 全部の試験を流す**。`./gradlew test lint`。期待: BUILD SUCCESSFUL
- [ ] **Step 5: コミットする**。`git commit -m "根拠のない場所の決まった文を正本と集計に反映し、2.150.0 にする"`

### Task 6: CycleGuide につなぐ（yorisoi-cycleguide、ブランチ `feat/ungrounded-spot-line`）

**Files:**
- Modify: `app/src/main/java/io/github/duwenji/yorisoi/cycleguide/` の `guide/Narrator.kt`、`cue/RideCues.kt`、`companion/Lines.kt`、`ride/RideService.kt`（628・652・668 行の `RideContext`、892 行の `makeGuideAhead`）、`CycleApp.kt:441` の近く
- Modify: `gradle/libs.versions.toml`（`yorisoi = "2.150.0"`）
- Test: `app/src/test/java/io/github/duwenji/yorisoi/cycleguide/` の `guide/NarratorTest.kt`・`guide/RichTalkTest.kt`・`cue/RideCuesTest.kt`・`companion/SpotLinesTest.kt`

**Interfaces:**
- Consumes: `MaterialResult.Reason.UNGROUNDED`、`BareText`・`SpotGrounds`・`SpotLine`
- Produces:
  - `Narrator.grounded(poi: Poi, station: Station, grounds: List<Ground>? = null): Boolean`（`spot` も同じ判定を使う）
  - `Narrator.onUngrounded: (Poi, Station) -> Unit`（`@Volatile var`、`onGuide` と同じ形）
  - `RideContext` に `again: Boolean = false`（前の走行で話したスポット）

- [ ] **Step 1: 失敗する試験を書く**
  - `NarratorTest`: 種類と宗派だけのスポットで `spot(...)` が null を返し、AI が一度も呼ばれず、`onError` でなく `onUngrounded` が呼ばれる（`ahead = true` でも同じ）。そのあと `references` に文章が入ると、同じスポットで AI が呼ばれる
  - `NarratorTest`: 資料（`grounds`）だけのスポットと、中身のある土地の話だけのスポットでは AI が呼ばれる。土地の話だけのときは `more` が空
  - `RichTalkTest`: 場所と種類だけの一言は `spotVars` の `nearby` に入らない
  - `RideCuesTest`: 根拠のないスポットで `AiGuideProducer` が `UNGROUNDED` を返す。`FallbackTextProducer` は、その理由のとき、スポットなら `Lines.ahead`、`again = true` なら `Lines.again`、名前のある地点なら `SpotLine.plain`、名前のない地点なら `None`
- [ ] **Step 2: 失敗を確かめる**。`export GRADLE_USER_HOME='C:\Users\duwen\.gradle'; ./gradlew :app:testDebugUnitTest -Pyorisoi.platformDir=../yorisoi-platform`。期待: コンパイルに失敗
- [ ] **Step 3: 実装する**
  - `Narrator.thin` は kit-walk と同じ中身、`landAt` は `SpotGrounds.landAt` を使う。`spot` は、根拠がなければ `onUngrounded` を呼んで null を返す
  - `USEFUL_TAGS` に `species`・`ele` を足す（根拠に数えるのに AI に渡していないため）
  - `Lines.named` の終わりの表を消し、`SpotLine.saysKind` を使う。文は変わらない（`SpotLinesTest` が今のまま通る）
  - `RideService` の 628・652 行の `RideContext` に `again = s.past.before(poi, now) != null` を渡す
  - `makeGuideAhead`: 結果が null で `narrator.grounded` が偽なら `guide_ahead_failed` を記録しない
  - `CycleApp`: `narrator.onUngrounded` で、タスク 4 と同じ形の `guide_fixed` を記録する
  - タグも資料もないスポットで AI の話を確かめている今の試験には、資料を 1 つ渡す。確かめる内容は変えない
- [ ] **Step 4: 通ることを確かめる**。Step 2 と同じ命令。期待: PASS
- [ ] **Step 5: 3 アプリが組み立てられることを確かめる**。SanpoGuide・TabiGuide は版を 2.150.0 に上げるだけ（ブランチ `chore/platform-2.150.0`）。それぞれ `./gradlew :app:testDebugUnitTest :app:assembleDebug -Pyorisoi.platformDir=../yorisoi-platform`。期待: BUILD SUCCESSFUL
- [ ] **Step 6: コミットする**（3 つのリポジトリ）。CycleGuide は `git commit -m "根拠のない場所は AI を呼ばずに決まった文にする"`

### Task 7: エミュレータで前後を比べる

- [ ] **Step 1: 条件をそろえる**。エミュレータは窓を表示して起動する。SanpoGuide と CycleGuide で、変える前（main）と後に、根拠のない場所と参考の文章のある場所の両方を通る同じ経路を同じ速さで 20 分ずつ流す（`adb emu geo fix`、南から北へ）。開発者モードの記録を残す
- [ ] **Step 2: 数を比べる**。`tools/prompt_replay.py metrics` と、記録の `ai`（`kind` が `guide`）の数で見る

| 見るもの | 合格 |
|---|---|
| `guide_fixed` のスポットへの解説の呼び出し | 0 回 |
| 解説のための呼び出し（作る・確かめる・作り直す） | 前より減る |
| 黙っていた時間の割合（S-1） | 増えるのは 5 ポイントまで。50% を超えたら、値を開発者に見せて決める |

- [ ] **Step 3: 画面と言葉を見る**。根拠のない場所をカードで選び、決まった文が失敗の表示なしで出る。作者の表示（文: AI）が付かない。アプリの言語を英語にして、決まった文が英語になる
- [ ] **Step 4: 足りなければ直して流し直す**。同じ条件の流し直しは 3 回まで
- [ ] **Step 5: 結果を開発者に渡す**。数の表と、話が変わった場所の例。そのうえで、push・PR・2.150.0 の公開と、段 2 に進むかを決めてもらう
