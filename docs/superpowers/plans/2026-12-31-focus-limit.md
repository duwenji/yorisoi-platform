# `guide/focus` の上限を 2,000 字にする 実装計画

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** `guide/focus` を 2,000 字まで書けるようにし、1,000 字を超えるチャンネルを、読めない版のアプリには「アプリの更新が必要」と出す。

**Architecture:** 上限は core-format の `Slot` が持ち、アプリ・管理システム・手元の checker が同じものを使う。1,000 字を超えるかは core-format の `LongFocus` が答え、validator が `listing.longFocus` に残し、承認がアプリごとの設定 `appLongFocusVersions` を `minAppVersions` に反映する（`AreaMaterials` と同じ道）。

**Tech Stack:** Kotlin（core-format・validator）、TypeScript（console の api・infra、vitest）、GitHub Packages。

**Spec:** [2026-12-31-focus-limit-design.md](../specs/2026-12-31-focus-limit-design.md)

## Global Constraints

- `guide/focus` だけを 1,000 字から 2,000 字にする。スロットの合計 4,000 字と、ほかの上限は変えない
- 字数は core-format の `charCount()`（前後の空白を除いたコードポイントの数）
- `appLongFocusVersions` にないアプリは `NO_APP_VERSION`（どの版でも使えない）とする
- 正本の文書には今の状態だけを書く。経緯・変更履歴を書かない
- push・PR の作成・マージ・公開・配備・リリースは、そのつど開発者の了承を得る

## Review Focus

1. 1,000 字ちょうどのチャンネル → 必要なアプリの版は変わらない（タスク 1・2）
2. `longFocus` のない、前に申請された記録の承認 → 今までどおり承認できる（タスク 2）
3. `companion/topics` が 1,001 字 → 今までどおり `slot_too_long`（タスク 1）
4. 長い focus と、町の素材や 11 個以上の素材集を両方使うチャンネル → 大きいほうの版になる（タスク 2）
5. 設定 `APP_LONG_FOCUS_VERSIONS` がない環境 → 起動に失敗せず、長い focus のチャンネルだけ `NO_APP_VERSION` になる（タスク 2）

---

### Task 1: core-format の上限（yorisoi-platform、ブランチ `feat/focus-limit`）

**Files:**
- Modify: `core-format/src/main/kotlin/io/github/duwenji/yorisoi/core/format/Slot.kt`、`gradle.properties`（`yorisoiVersion=2.149.0`）
- Modify: `docs/contracts/API-CHANNEL-PACKAGE.md`（スロットの表、`minAppVersions` の決め方の行）、`docs/policies/channel-review.md`（字数の行）
- Test: `core-format/src/test/kotlin/io/github/duwenji/yorisoi/core/format/StationValidatorTest.kt`

**Interfaces:**
- Produces: `Slot.GUIDE_FOCUS.maxChars == 2000`、`object LongFocus { const val OLD_MAX_CHARS = 1000; fun used(station: StationPackage): Boolean }`（`Slot.kt` に置く）

- [ ] **Step 1: 失敗する試験を書く**

```kotlin
@Test
fun `the guide's focus takes 2000 characters, the companion's topics still 1000`() {
    assertTrue(StationValidator.check(files(manifest(), Slot.GUIDE_FOCUS.path to "あ".repeat(2000)), StationOrigin.BUILT_IN) is StationCheck.Ok)
    assertEquals(RejectCode.SLOT_TOO_LONG, rejected(files(manifest(), Slot.GUIDE_FOCUS.path to "あ".repeat(2001))))
    assertEquals(RejectCode.SLOT_TOO_LONG, rejected(files(manifest(), Slot.COMPANION_TOPICS.path to "あ".repeat(1001))))
}

@Test
fun `a focus over 1000 characters needs an app that reads it`() {
    fun used(n: Int) = LongFocus.used((StationValidator.check(files(manifest(), Slot.GUIDE_FOCUS.path to "あ".repeat(n)), StationOrigin.BUILT_IN) as StationCheck.Ok).station)
    assertFalse(used(1000))
    assertTrue(used(1001))
}
```

- [ ] **Step 2: 失敗を確かめる**。`./gradlew :core-format:test --tests "*StationValidatorTest*"`。期待: `LongFocus` がなくコンパイルに失敗
- [ ] **Step 3: `Slot.kt` を直す**。`LongFocus` の説明には、古い版のアプリがパッケージごと拒むことと、管理システムが `minAppVersions` に使うことを書く
- [ ] **Step 4: `./gradlew test` が通ることを確かめる**。期待: `BUILD SUCCESSFUL`
- [ ] **Step 5: 文書を直す**。channel-review は「各 300〜2,000 字」。`rg "1,000 字" docs` で、focus についての記述が残っていないこと
- [ ] **Step 6: コミット**。版を 2.149.0 に上げる

マージと公開（`publish`）は、開発者の了承を得てから行う。タスク 2 は、手元の `publishToMavenLocal` で先に作れる。

---

### Task 2: 管理システム（yorisoi-console、ブランチ `feat/focus-limit`）

**Files:**
- Modify: `packages/protocol/src/vocabulary.json`（`prompts/guide/focus.md` を 2000）、`validator/build.gradle.kts`（`yorisoi = "2.149.0"`。`validatorVersion` も DES-011 N-1 のとおり上げる）
- Modify: `validator/src/main/kotlin/console/validator/MachineReview.kt`（`ChannelListing.longFocus: Boolean = false`、`LongFocus.used(ok.station)`）、`Handler.kt`（`"longFocus" to l.longFocus`）
- Modify: `api/src/console/deps.ts`・`review.ts`・`handler.ts`、`infra/lib/config.ts`・`console-app.ts`
- Modify: `docs/design/DES-011-ecosystem.md` N-5、`docs/manual/publisher.md`、`docs/manual/editor-guide.md`
- Test: `validator/src/test/kotlin/console/validator/MaterialsReviewTest.kt`、`api/test/min-app-versions.test.ts`

**Interfaces:**
- Consumes: `LongFocus.used`、`Slot.GUIDE_FOCUS.maxChars`（タスク 1）
- Produces:
  - `appsWith(stage, large?, controls?, area?, longFocus?: Record<string, number>)`、`AppEntry.longFocusVersion`
  - `channelMinVersions(deps, stage, activities, requires, large?, controls?, area?, longFocus?: boolean)`。素材集の `collectionMinVersions` は変えない
  - 環境変数 `APP_LONG_FOCUS_VERSIONS`、設定 `appLongFocusVersions: Record<string, number>`。最初の値は、開発用・本番とも `{}`

- [ ] **Step 1: 失敗する試験を書く**

```ts
describe('minAppVersions for a long guide/focus', () => {
  it('needs a version no app has until the apps that read it are configured', () => {
    const deps = { apps: appsWith(DEFAULT_STAGE_VERSIONS) };
    expect(channelMinVersions(deps, 0, ['walk'], [], false, false, false, true)).toEqual({ sanpoguide: NO_APP_VERSION });
    expect(channelMinVersions(deps, 0, ['walk'], [])).toEqual({ sanpoguide: 1 });
  });
  it('takes the later of it and the version for areas', () => {
    const deps = { apps: appsWith(DEFAULT_STAGE_VERSIONS, {}, {}, { sanpoguide: 39, tabiguide: 90 }, { sanpoguide: 80, tabiguide: 20 }) };
    expect(channelMinVersions(deps, 1, ['walk', 'travel'], [], false, false, true, true)).toEqual({ sanpoguide: 80, tabiguide: 90 });
  });
});
```

validator の試験は `MaterialsReviewTest` の `controls` の試験にならい、focus が 1,000 字で `listing.longFocus == false`、1,001 字で `true` を確かめる。

- [ ] **Step 2: 失敗を確かめる**。`npm test --workspace api -- min-app-versions` と、validator の `./gradlew test`。期待: 新しい試験と `VocabularyTest` の `slots` が失敗
- [ ] **Step 3: 直す**。`review.ts` の `ChannelListing` は `longFocus?: boolean`（前の記録にはない）。`handler.ts` は `APP_AREA_MATERIAL_VERSIONS` と同じ読み方で、なければ `{}`
- [ ] **Step 4: 全部の試験と型の確認が通ることを確かめる**。api・web・infra の試験と validator の `./gradlew test`
- [ ] **Step 5: 文書を直してコミットする**

---

### Task 3: 説明の文書（yorisoi-channels・yorisoi-tutorial）

- [ ] **Step 1: yorisoi-channels**: 手引き 4-3 の表（`guide/focus` 2,000 字、`companion/topics` 1,000 字）、第 6 部・第 7 部の「古い版のアプリに出なくなる」項目と図に「`guide/focus` が 1,000 字を超えるか」を足す。`tools/checker` の core-format の版を 2.149.0 に合わせる
- [ ] **Step 2: yorisoi-tutorial**: `05-station-format/02-package-format.md` の字数（各 300〜2,000 字）
- [ ] **Step 3: それぞれでコミットする**

---

### Task 4: アプリと配備（開発者の了承ごとに進む）

- [ ] **Step 1:** SanpoGuide・CycleGuide・TabiGuide の `gradle/libs.versions.toml` を 2.149.0 に上げ、`tools/local-ci/check.sh` を通す
- [ ] **Step 2:** 次のリリース（`docs/operations/release.md`）で 3 アプリを公開する
- [ ] **Step 3:** `config.ts` の `appLongFocusVersions` に、公開した versionCode を書き、開発用、本番の順に配備する。サーバーは先に出してもよい（値がなければ、長い focus のチャンネルが使えないだけ）。**この値を配備するまで、focus が 1,000 字を超えるチャンネルを申請・承認しない**（`minAppVersions` は承認のときの値のままなので、先に承認すると、版を上げて申請し直すまでどのアプリでも使えない）
- [ ] **Step 4:** 開発用のリストに、focus が 1,001 字のチャンネルを載せ、新しい版で取り込め、1 つ前の版で「アプリの更新が必要」と出ることをエミュレータで確かめる
- [ ] **Step 5:** 設計書の状態を「実装済み」にする
