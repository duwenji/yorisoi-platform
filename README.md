# yorisoi-platform

付き添いアプリのエコシステム **yorisoi**（寄り添い）の共通パッケージです。場所と状況に応じて AI が語りかけるアプリ（付き添いアプリ）が共通に使う部品を置いています。アプリは [SanpoGuide](https://github.com/duwenji/yorisoi-sanpoguide)・[CycleGuide](https://github.com/duwenji/yorisoi-cycleguide)・[TabiGuide](https://github.com/duwenji/yorisoi-tabiguide)、管理システムは [yorisoi-console](https://github.com/duwenji/yorisoi-console) です。

方針は [ECOSYSTEM](docs/overview/yorisoi-ecosystem.md) にあります。

## モジュール

| モジュール | 種類 | 中身 |
|---|---|---|
| `core-format` | JVM | チャンネル・素材集の形式（API-CHANNEL-PACKAGE・API-MATERIALS）、その確認と署名、承認済みチャンネル・リスト（API-CHANNEL-LIST）、エコシステム共通の語彙。使う側で org.json が要る（Android には入っている） |
| `core-text` | JVM | 文章の機械の確認（URL・メールアドレス・電話番号・見出し）と、読み上げる前に除く書き方（ト書き・Markdown・返事の書き方のメモ）。スロット・素材の確かめ（core-format）と AI の出力の確かめ（kit-llm）が同じものを使う |
| `core-web` | JVM | 話の準備で読むウェブの決まり（AGENT）: 出どころの台帳と除外リストの読み取り、読んでよい URL（同じサイトの判定に Public Suffix List（MPL 2.0）を同梱）、`robots.txt`、ページの本文とリンク、RSS・Atom。通信と保存はしない。使う側で org.json が要る |
| `core-agent` | JVM | 準備役の決まり（AGENT）: 道具の定義（`docs/contracts/api/agent-tools.v1.json` を同梱）と引数の確かめ、結果の番号、往復と回数、コンテキストの上限と縮め方、提出された筋の確かめ、手がかり作りの指示と答えの読み取り。AI と道具は口（interface）で受け、通信はしない。使う側で org.json が要る |
| `core-prompt` | JVM | プロンプトのテンプレート（Mustache の一部）と、両アプリの共通の枠（解説・話しかけ・確かめる AI・ひと続きの話の頼み方） |
| `core-walk-prompts` | JVM | 歩く 2 つのアプリ（SanpoGuide・TabiGuide）のプロンプト・パックのうちファイル以外: ファイルの名前と出来事ごとのファイル（`WalkPrompts`）、チャンネルのスロットの入れ方、枠の値とファイルの置き場所（`WalkPromptPack`。各アプリの `:prompts` がオブジェクトとして作る）。使う側で org.json が要る |
| `kit-companion` | JVM | いま何を話すかの判定のエンジン（ルールの並びとゲート）、開発者モードの記録（`SessionRecorder`。使う側で org.json が要る） |
| `kit-channel` | JVM | アプリの中のチャンネル（利用者の変更を重ねた設定値とスロット）、チャンネルの一覧と使っているチャンネル、組み込みのチャンネルの読み込み、第三者のチャンネルの素材。第三者のチャンネルの取り込み（`remote`: `ChannelSync`・`ThirdPartyChannels`）、前もって取る素材の計画と素材提供者（`material`: `MaterialPlan`・`SelectorPlan`・`Producer`・`Producers`・`CueFinder`・`CuePresenter`・`Grounding`・`ResourceProducer`・`SelectorProducer`。題材の `Subject`・素材の `Content`・アプリの文脈の `Situation` はアプリが足せる）、チャンネルの通報（`report`）。使う側で org.json が要る（`OkHttpProviderHttp`・`TinkEd25519` を使うなら OkHttp・Tink も） |
| `kit-ui` | Android | どのアプリにも共通の見た目。よりそいの緑の配色（`YorisoiTheme`、面の色まで決める `appColorScheme`）、暗い画面での時計・電池の色（`SystemBarIcons`）、画面の上部のバー（`ScreenBar`）、メイン画面の骨組み（`MainFrame`・`MainBar`・`SheetActions`・`MapNotices`）、始める前の「出発の前に」のシート（`BeforeSheet`・`ChoiceRow`・`MoreRow`）、設定の画面の枠（`SettingsFrame`・`SettingsSection`・`SettingsSwitch` など。上の「保存」と、保存しないで戻るときの確認）、端末から送る情報と送り先を示す画面（`DataSent`・`DataSentLink`）、話の文とスポットの名前の書体（`Voice`、明朝）、ホーム画面のアイコンの緑の背景（`yorisoi_launcher_background`） |
| `kit-voice` | Android | 読み上げ（オーディオフォーカス）と背景音の合成 |
| `kit-llm` | Android | AI の接続（Claude・OpenAI 互換・運営の AI の中継。中継のセッションのトークンはほかの部品にも貸せる）と鍵の暗号化、自分のキーの 1 日の呼び出しの数、使わない返事（連絡先を含む）の判定 |
| `kit-billing` | Android | たっぷりプラン（運営の AI の回数を広げる Google Play の定期購入。API-AI-RELAY R-15〜R-21）: 商品 `plus` の基本プランと値段を Play から読む、購入の画面を開く、買った購入を中継に送る（kit-llm の `PlanPurchases`）。承認は中継がする。課金の権限（BILLING）が付くので、売るアプリだけが使う |
| [`kit-geo`](kit-geo/README.md) | Android | スポット・ルート・写真・天気・地図。運営のスポットのタイル、要望の候補を探す（`SpotRepository.placesFor`。REQ-REQUESTS）、スポット検索のキャッシュ、よく通る道、市区町村の代表点の表で今いる市区町村を決める（`Municipalities`。AGENT A-14） |
| `kit-mood` | Android | 雰囲気（時間帯・季節・空模様・場所）と、話のカードの上の絵・背景音・夜に暗くする切り替え（`MoodTheme`）。配色はいつも `kit-ui` の緑 |
| [`kit-local-materials`](kit-local-materials/README.md) | Android | 区画ごとに運営から取る素材（スタジオ、一言）のアプリ側。組み込みの素材提供者 `builtin:studio`・`builtin:note`。近くのスタジオと一言を取って種類ごとに選ぶ（`LocalFeed`、`StudioProducer`・`NoteProducer`）、API-LOCAL-MATERIALS（`LocalClient`、トークンは運営の AI の中継から）、スタジオの音声（`ClipCache`・`ClipPlayer`）、一言を声で置く（`NoteRecognizer`）、設定（`LocalSettingsStore`） |
| [`kit-songs`](kit-songs/README.md) | Android | 運営が配る季節の歌。一覧と音を取って端末に残す（`SongLibrary`）、季節・時間帯・天気で選ぶ、流す・止める（`SongPlayer`）。API-SONGS |
| [`kit-calendar`](kit-calendar/README.md) | JVM | その日の暦の事実（二十四節気・七十二候・雑節・五節句と年中行事・旧暦の行事・祝日・月の満ち欠け・六曜・記念日・地域ごとの行事）。REQ-KOYOMI。気象庁の季節の観測の読み取りと、近くの観測の選び方（準備役の道具 `season_obs`。AGENT）。使う側で JitPack（Astronomy Engine）と org.json が要る |
| [`kit-requests`](kit-requests/README.md) | JVM | アプリ利用者の要望（REQ-REQUESTS）: 要望の種類と各アプリのボタン（`RequestKind`）、地図のデータに写せる条件と料理の種類（`Request`・`RequestCondition`・`CuisineKind`）、`opening_hours` から今開いているか（`OpeningHours`）、出す候補と並べ方（`Candidates`）、候補を話す定型文（`RequestLines`）。探す部分は kit-geo |
| `kit-web` | JVM | アプリの側のウェブ（AGENT）: 端末からページと RSS・Atom を読む（`robots.txt`、アプリの User-Agent、クッキーなし、同時に 2 つ・同じサイトは 1 つずつ、5 秒・1 MB まで、1 回だけやり直す）、ページと手がかりのキャッシュ（20 MB まで、古く使っていないものから消す）、運営の配信ファイル（台帳・除外リスト・季節の観測）の取得。何を読んでよいか・ページから何を取るかは core-web |
| `kit-agent` | JVM | 準備役をアプリで動かす（AGENT）: いつ準備するか（同じ日・市区町村・チャンネルの筋は作り直さない）、1 回の散歩・走行の上限（準備 4 回・AI 16 回・ページ 20 回）と 1 日の上限の 2 割、筋のキャッシュ（その日のうち・スポットは 7 日）、開発者の記録。準備の中身は core-agent、道具は kit-agent-tools |
| `kit-agent-tools` | JVM | 準備役の標準の道具（AGENT）: アプリが話のために持っている暦・天気・季節の観測・催しを番号つきの事実にして入力に入れ（先に取る道具）、`read_page`（kit-web で読み、手がかり作りの AI で手がかりにする。準備役にページの文は見せない）・`nearby_spots`・`materials` に答える。チャンネルの方針（外す暦・スポットの種類、参考の文章、`agent.web`）は道具の中でかける |
| [`kit-app`](kit-app/README.md) | Android | どのアプリでも同じ形にキットを組み合わせるもの: 準備役が端末で使うもの（`AgentHub`）と、1 回の散歩・走行の準備役（`Research`）。AGENT |
| [`kit-walk`](kit-walk/README.md) | Android | 歩く 2 つのアプリ（SanpoGuide・TabiGuide）で共通のもの: 散策モードの常駐サービス、画面、部品の組み立て、話の決め方、スポットの解説、散策の素材、散策の記録、設定、開発者モードの記録。アプリごとの違いはアプリが `WalkProfile` で渡す |

コアは Android に依存しません。管理システムがアプリと同じコードで確かめるためです。

## 使い方

すべてのモジュールを、同じ版で GitHub Packages に公開しています（座標は `io.github.duwenji.yorisoi:<モジュール名>:<版>`）。GitHub Packages の Maven は、公開のパッケージでも読むのにトークン（`read:packages`）が要ります。

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven {
            url = uri("https://maven.pkg.github.com/duwenji/yorisoi-platform")
            credentials {
                username = providers.gradleProperty("gpr.user").orNull ?: System.getenv("GITHUB_ACTOR")
                password = providers.gradleProperty("gpr.key").orNull ?: System.getenv("GITHUB_TOKEN")
            }
        }
    }
}
```

GitHub Actions からは `GITHUB_TOKEN` で読めます（このリポジトリは公開なので、パッケージの設定は要りません）。

### ソースに差し替えて試す

アプリとこのリポジトリを同時に直すときは、アプリ側で composite build を使います。モジュールの名前と `group` が座標と同じなので、Gradle が公開の版をこのリポジトリのソースに自動で置き換えます。

```kotlin
// アプリの settings.gradle.kts
providers.gradleProperty("yorisoi.platformDir").orNull?.let { includeBuild(it) }
```

```
./gradlew assembleDebug -Pyorisoi.platformDir=../yorisoi-platform
```

## 開発

```
./gradlew test lint            # テストと lint（CI と同じ）
./gradlew publishToMavenLocal  # 手元の Maven に出す
```

## 公開

1. `gradle.properties` の `yorisoiVersion` を上げる（すべてのモジュールで 1 つの版）
2. `main` にマージしてから、タグ `v<版>` を push する。`.github/workflows/publish.yml` がテストして公開する

形式や語彙を変えたときは、管理システムとアプリへの影響を契約書（[`docs/contracts/`](docs/contracts/README.md)）で確かめてから上げてください。

## 文書

エコシステム全体の文書（方針・契約書・審査基準・関係者）は [docs/](docs/README.md) にあります。一覧、置き場所の決まり、文書の番号の呼び方もそこにあります。
