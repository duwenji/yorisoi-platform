# kit-walk

歩く 2 つのアプリ（SanpoGuide・TabiGuide）で共通の部品です（[yorisoi-tabiguide の設計](https://github.com/duwenji/yorisoi-tabiguide/blob/main/docs/design/architecture.md) の ②）。CycleGuide は使いません。

| パッケージ | 内容 |
|---|---|
| `app` | 部品の組み立て（`WalkApplication`）と、アプリごとの違い（`WalkProfile`） |
| `service` | 散策モードの常駐サービス（`WalkService`）、きっかけの見せ方（`CueShow`）、散策中の計画の保存 |
| `ui` | 画面（`WalkActivity` の中のメイン・散策の計画・設定・散策の記録・よく通る道・チャンネル）と ViewModel、問題を知らせる入口（`ReportLink`） |
| `ui` の要望 | 地図の「要望」のボタン・言葉の入口と種類の並び・候補の様子（kit-geo `map.RequestViews`）。言葉は `WalkApplication.requests.askWords` から AI（`AiGateway.readRequest`）へ、声は `LocalHub.recognizer` でアプリの言語のまま文字にする。種類は `WalkProfile.requestKinds`、探すのは `WalkApplication.requests`（kit-geo `RequestDesk`）。候補の話は、散策中は安全の出来事の次に話し（`TalkDecider.requestFirst`）、散策していないときはすぐ話す。選んだ候補・施設への道の声かけ（段 3）は、画面の `RouteKeeper` から `WalkApplication.onDestination`（kit-geo `DestinationTalk`）に渡り、候補の話と同じ順番で話す（`requestLines` の候補の話は新しいものが古いものに代わり、道の声かけは順に並ぶ）。向かう先の紹介は、準備役が調べられるときは調べてから（`researchDestination`、`WalkService` の `researchSpot` と同じ）、名前と種類のほかに根拠があるときだけ `GuideRepository.introFor` で作る（なければ地図のデータの定型文） |
| `companion` | 話の決め方（`TalkDecider`・`WalkCompanion`・`WalkSession`）、スポットの選び方、施設の案内、天気の急変、周りの見どころ、散策の計画 |
| `guide` | スポットの解説とキャッシュ（`GuideRepository`）、参考の文章（`References`）。解説に渡すタグは `GuidePrompt.USEFUL_TAGS`、根拠の少ないスポット（`GuidePrompt.thin`）には町・川・街道の参考の文章を「土地の話」（`land`）として渡す（platform TALK-QUALITY P-14・P-15）。要望の向かう先の紹介は `GuideRepository.introFor`（`core-prompt` の `common/destination_intro`。REQ-REQUESTS F-28） |
| `material` | 散策の素材の窓口（`Narration`）と、組み込みの素材提供者、見せ方（`CueLayout`） |
| `history` | 散策の記録（`HistoryStore`） |
| `settings` | 設定の保存（`SettingsRepository`）、話しかけの頻度、しきい値 |
| `diagnostics` | 開発者モードの詳しい記録の項目と書き出し（`WalkExport`） |
| `station` | チャンネルの変数をアプリのプロンプト・パックに入れる、AI の回数の目安、チャンネルの値の画面での呼び方 |

アプリは `WalkApplication` を継いだ `Application` と、`WalkActivity` を継いだ `MainActivity`（中身なし。マニフェストで起動の画面にする）を作り、`WalkProfile` を渡します:

```kotlin
class SanpoApp : WalkApplication() {
    override val profile = WalkProfile(
        name = "SanpoGuide", versionName = BuildConfig.VERSION_NAME, debug = BuildConfig.DEBUG,
        app = SanpoProfile.of(BuildConfig.VERSION_CODE), prompts = Prompts, channels = BuiltInChannels,
        urls = WalkUrls(/* BuildConfig のつなぐ先 */),
        mainActivity = MainActivity::class.java, notificationIcon = R.drawable.ic_walk, report = AppReport.report,
        privacyPolicy = "https://…/privacy-policy",
    )
}
```

- `WalkProfile` の中身: 名前（サーバーに伝える）・版・開発用のビルドか、`AppProfile`（ID・過ごし方・出せる範囲・版のコード）、プロンプト・パック（[core-walk-prompts](../core-walk-prompts) の `WalkPromptPack`）、組み込みのチャンネル（kit-channel の `ResourceChannels`）、つなぐ先（`WalkUrls`）、通知から開く画面、通知のアイコン、問題の知らせ先（kit-channel の `Report`）、プライバシーポリシーの URL（kit-ui の「送る情報と送り先」の画面から開く）。アプリで違う振る舞いは、探す施設の種類（`facilities`）、よく通る道を使うか（`frequentWays`。使わないときは設定と散策の記録にも出さない）、名所を先に話すか（`landmarksFirst`。Wikipedia・文化財の印のあるもの、`tourism=attraction`・`historic` を先にし、まだ話していない名所が 300m 以内にあるあいだは小さな見どころを待たせる）
- `WalkService` は kit-walk のマニフェストにあり、アプリのマニフェストには書きません。アプリの画面は `WalkService.start`・`WalkService.stop` で散策を始め・終えます
- 画面と通知の文字列（4 言語）は kit-walk の資源です。アプリで言い方を変えるとき（「散策者」と「旅行者」など）は、同じ名前の文字列をアプリに置きます。アプリの名前 `app_name` はアプリが持ちます
- 通知から解説を開くときの `Intent` の extra は `WalkApplication.EXTRA_CUE` です
