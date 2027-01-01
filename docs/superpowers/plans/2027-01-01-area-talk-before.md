# 土地の話の「前に話した文」の渡し方 実装計画

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 町・川・街道に、まだ話していない素材があれば、初めての土地として話す（前に話した文を渡さず、話していない土地として選ぶ）。

**Architecture:** 端末に残す話した記録（kit-geo の `AreaTalks`）に、使った素材の文のハッシュを足し、初めてかどうかを `AreaTalks` の 1 か所で決める。kit-walk と CycleGuide は、いま当たる素材の文を渡すだけにする。素材の文は、選ぶときと依頼を作るときで同じ 1 つの関数から取る。

**Tech Stack:** Kotlin（kit-geo・kit-walk・CycleGuide の app）、JUnit 4、Python 3（話の確かめ）、Android エミュレータ

**Spec:** [2027-01-01-area-talk-before-design.md](../specs/2027-01-01-area-talk-before-design.md)

## Global Constraints

- いま当たる素材のうち 1 つでも記録になければ、初めての土地。いま素材が当たらない土地は、今と同じ結果にする
- しるしのない古い記録は「素材を使わなかった」と読む。記録のファイルは捨てない
- `chat.md` の指示・素材集とチャンネルの形式・AI の呼び出しの数・外へ送る情報は変えない
- 文書には今の状態だけを書く。platform は公開のリポジトリなので、記録から分かる人のいた場所を書かない
- push・PR の作成・マージ・公開・リリースは、そのつど開発者の了承を得る

## Review Focus

1. 取り置いた雑談を、あとでチャンネルや素材が変わってから話す → 話したときではなく、作ったときに使った素材が残る（タスク 1・2 の `KeptArea.grounds`）
2. 素材の文が 1,300 字を超えて切られる土地 → 選ぶときと残すときで同じ文になり、毎回「初めて」にならない（タスク 1・2 の `placeGrounds`、タスク 1 の試験）
3. 素材のあるチャンネルから、素材のないチャンネルに替える → 今までどおり前の文を渡し、話した土地として後に回る（タスク 1 の試験）
4. 古い記録の多い人が版を上げる → 落ちずに読め、素材のある土地だけが 1 回、初めてになる（タスク 1 の試験・タスク 4）
5. 壊れた記録・`grounds` が配列でない記録 → 落ちずに、しるしなしと読む（タスク 1 の試験）

---

### Task 1: 記録と kit-walk（yorisoi-platform、ブランチ `feat/area-talk-before`）

ブランチは `docs/area-talk-before` から切る。

**Files:**
- Modify: `kit-geo/src/main/java/io/github/duwenji/yorisoi/kit/geo/AreaTalks.kt`
- Modify: `kit-walk/src/main/kotlin/io/github/duwenji/yorisoi/kit/walk/companion/WalkSession.kt`（`KeptArea`）、`.../walk/service/WalkService.kt`（`sayKeptChat`・`sayLongPlace`・`makeChats`・`placeFor`・`placeBasis`・`placeVars`）
- Modify: `docs/requirements/REQ-RICH-TALK.md`（F-16）、`gradle.properties`（`yorisoiVersion=2.151.0`）
- Test: `kit-geo/src/test/java/io/github/duwenji/yorisoi/kit/geo/AreaTalksTest.kt`（新規）、`kit-walk/src/test/kotlin/io/github/duwenji/yorisoi/kit/walk/guide/RichTalkTest.kt`（呼び出しを新しい形に）

**Interfaces:**
- Produces（kit-geo）:
  - `AreaTalks.choose(areas: List<AreaRef>, skip: Set<String>, grounds: (AreaRef) -> List<String> = { emptyList() }): AreaRef?` — 今の `first` を置き換える。素材のある土地を先にするのは `grounds` が空でないことで決める
  - `AreaTalks.before(key: String, grounds: List<String>): String?` — 初めての土地なら null
  - `AreaTalks.said(key: String, text: String, grounds: List<String>, at: Long)`
  - 3 つとも、`grounds` は渡す素材の文そのもの。ハッシュ（SHA-256 の先頭 16 文字）は `AreaTalks` の中で取り、JSON の `grounds` に配列で残す。前の一覧に足す。`grounds` が空で前の一覧があれば、前の `text` を残す
- Produces（kit-walk）: `WalkSession.KeptArea(id, name, credits, grounds: List<String>)`。既定値を付けない（渡し忘れをコンパイルで見つける）

- [ ] **Step 1: 失敗する試験を書く**（`AreaTalksTest`）。土地は `AreaRef("way/$it", it, AreaRef.Kind.TOWN, emptyList())`、ファイルは `TemporaryFolder`

```kotlin
@Test
fun `a place told without the channel's text is new once there is one`() {
    talks.said("town:一", "前の話。", emptyList(), 10)
    assertNull(talks.before("town:一", listOf("素材。")))
    assertEquals("前の話。", talks.before("town:一", emptyList()))
    // 二 has not been told of at all, but 一 has a text not told of yet.
    assertEquals("一", talks.choose(areas("二", "一"), emptySet()) { if (it.name == "一") listOf("素材。") else emptyList() }?.name)
}

@Test
fun `a place told from the same text is told another way, after the others`() {
    talks.said("town:一", "素材の話。", listOf("素材。"), 10)
    val again = AreaTalks(file)
    assertEquals("素材の話。", again.before("town:一", listOf("素材。")))
    assertEquals("二", again.choose(areas("一", "二"), emptySet()) { if (it.name == "一") listOf("素材。") else emptyList() }?.name)
}

@Test
fun `a changed or a second text makes it new, one text fewer does not`() {
    talks.said("town:一", "話。", listOf("甲。", "乙。"), 10)
    assertNull(talks.before("town:一", listOf("甲。", "乙を直した。")))
    assertNull(talks.before("town:一", listOf("甲。", "乙。", "丙。")))
    assertEquals("話。", talks.before("town:一", listOf("乙。")))
    assertEquals("話。", talks.before("town:一", emptyList()))
}

@Test
fun `an older or broken record is read as told without a text`() {
    file.writeText("""{"town:一":{"at":10,"text":"前の話。"},"town:二":{"at":20,"text":"二の話。","grounds":"x"}}""")
    val read = AreaTalks(file)
    assertEquals("前の話。", read.before("town:一", emptyList()))
    assertNull(read.before("town:一", listOf("素材。")))
    assertEquals("二の話。", read.before("town:二", emptyList()))
}
```

- [ ] **Step 2: 失敗を確かめる。** `./gradlew :kit-geo:testDebugUnitTest --tests "*AreaTalksTest*"`。Expected: 引数が合わずコンパイルに失敗
- [ ] **Step 3: `AreaTalks` を直す。** 初めてかどうかは `private fun told(key, grounds): Boolean`（記録があり、`grounds` のハッシュがすべて記録にある）の 1 か所で決め、`choose` と `before` が使う。Run: Step 2 と同じ。Expected: 4 件とも PASS
- [ ] **Step 4: kit-walk を直す。**
  - `WalkService` に `private fun placeGrounds(area: AreaRef, station: Station): List<Ground>`（`AreaGrounding.collect(area.materialSubject(), station, maxChars = PLACE_CHARS)`）を作り、`placeBasis` と `placeFor` の両方で使う。`placeFor` の `written` は `placeGrounds` が空でないこと
  - `PlaceBasis` に `val texts: List<String> get() = grounds.map { it.text }` を足し、`placeVars` の `before`、`sayLongPlace` の `said`、2 か所の `KeptArea` に渡す。`sayKeptChat` の `said` には `area.grounds` を渡す
  - `RichTalkTest` の呼び出しを直す。確かめている中身は変えない（`{ it.name == "三" }` は、三だけに文を返す形にする）
- [ ] **Step 5: 全体の試験。** `./gradlew :kit-geo:testDebugUnitTest :kit-walk:testDebugUnitTest lint`。Expected: BUILD SUCCESSFUL
- [ ] **Step 6: F-16 を直し、版を上げる。** F-16 は次の文にする。コミットは、コード・文書・版を 1 つにまとめる

  > 話した `areas` は、話した文と、根拠にした面の素材のしるしと一緒に端末に残す。いま当たる面の素材のうち、記録にないものが 1 つでもあれば、まだ話していないものとして選び、前に話した文を渡さない。それ以外で、同じものを次の散歩・走行で選ぶときは、前に話した文を渡し、別の切り口で話す（解説の「前に話したこと」と同じ）。全部話し終えたら、話した日の古いものから選び直す

### Task 2: CycleGuide（yorisoi-cycleguide、ブランチ `feat/area-talk-before`）

**Files:**
- Modify: `app/src/main/java/io/github/duwenji/yorisoi/cycleguide/companion/RideSession.kt`（`KeptArea`）、`.../cycleguide/ride/RideService.kt`（取り置きを話す所・`longPlace`・雑談を作る所・`placeFor`・`placeBasis`・`placeVars`）
- Modify: `docs/design/architecture.md`（「地名と土地の話」の行に、前の文を渡す条件を足す）
- Test: `app/src/test/java/io/github/duwenji/yorisoi/cycleguide/guide/RichTalkTest.kt`・`.../companion/RideSessionKeptTest.kt`

**Interfaces:**
- Consumes: タスク 1 の `AreaTalks` の 3 つの関数
- Produces: `RideSession.KeptArea(id, name, credits, grounds: List<String>)`（既定値なし）

- [ ] **Step 1: 失敗を確かめる。** `./gradlew :app:testDebugUnitTest -Pyorisoi.platformDir=../yorisoi-platform`。Expected: `AreaTalks` の引数が合わずコンパイルに失敗
- [ ] **Step 2: タスク 1 の Step 4 と同じ形に直す。** `RichTalkTest` に、素材なしで話したあとに素材を渡すと `before` が null になる 1 件を足す
- [ ] **Step 3: 試験。** `./gradlew :app:testDebugUnitTest lint -Pyorisoi.platformDir=../yorisoi-platform`。Expected: BUILD SUCCESSFUL。コミット。platform の版上げは、2.151.0 の公開のあとに 3 アプリまとめて行う

### Task 3: 試しの町の話を確かめ直す（yorisoi-channels、git の外 `dist/authoring/土地の物語/`）

- [ ] **Step 1: 依頼を作る。** 直したあとの依頼は、試しの 3 回目の文を入れ、前に話した文の段を除いたもの。記録の依頼のほかの指示が今の `chat.md`（TabiGuide の main）と違う所は、今の文に替える。Expected: 今の `chat.md` との違いが、材料と変数の所だけ
- [ ] **Step 2: 話を 3 件作り、素材を渡す前の話 3 件（1 回目のもの）と混ぜて評価役に渡す。** Expected: 後の 2 件以上が物語（②③を含む 3 場面以上）、`major` の合計が前以下、`C-safety` が 0。作り直しは 3 回まで
- [ ] **Step 3:** 結果を yorisoi-channels の計画 `2027-01-01-land-stories.md` の「結果」に足してコミットする

### Task 4: エミュレータで確かめる

- [ ] **Step 1:** TabiGuide と CycleGuide のデバッグ版を `-Pyorisoi.platformDir=../yorisoi-platform` で作り、窓を表示したエミュレータに入れる。チャンネルは、町の素材がある場所のもの（柴又）を選ぶ
- [ ] **Step 2:** アプリを止め、`run-as` で `files/area-talks.json` に、柴又の古い形の記録（`{"town:柴又":{"at":1,"text":"確認用の前の話。"}}`）を置く
- [ ] **Step 3:** 柴又で散歩（走行）を始め、土地の話が話されるまで進める。Expected: 依頼に `<資料` があり、`確認用の前の話` がない。話したあとの `area-talks.json` の柴又に `grounds` がある
- [ ] **Step 4:** ほかの土地に話した記録を足して柴又がいちばん古くなるようにし、もう一度始める。Expected: 柴又の依頼に `<前に話した文>` と Step 3 で話した文がある
- [ ] **Step 5:** 2 つのアプリの結果を、この計画の「結果」に書いてコミットする

## 結果

- **小台の試し直し（タスク 3）: 合格。** 1 回目は物語 2/3・重い誤り 2→3 で不合格。根拠の文を直した 2 回目は物語 3/3・重い誤り 3→0、危ない行動の促し 0
- **エミュレータ（タスク 4）: 合格。** 柴又で、TabiGuide と CycleGuide の両方を確かめた

  | アプリ | 経路 | 1 回目 | 2 回目 |
  |---|---|---|---|
  | TabiGuide | 休憩の長い話 | 資料が渡り、古い記録の文は渡らない。しるしが残る | 前に話した文が渡る |
  | CycleGuide | 取り置きの雑談 | 同じ | 同じ |

- **レビューで直したこと。** 素材のあるチャンネルとないチャンネルを行き来すると初めてに戻る誤りを、しるしを足していく形に直した
- **エミュレータで見つけて直したこと。** CycleGuide の 2 回目で、土地の話の 1 段目が確かめで除かれ、次の話題（寺社の話）が土地の話として話され、記録にも残った。話題と返事を番号で結び付ける形にした（kit-companion の `TalkLines.bundle`）。この直しは単体テストで確かめ、エミュレータでは流し直していない
- **残ったこと。** 2 回目の話は 1 回目とかなり重なる。「別の切り口で」の頼みが効ききらない。この計画の対象の外
