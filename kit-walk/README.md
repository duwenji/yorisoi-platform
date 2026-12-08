# kit-walk

歩く 2 つのアプリ（SanpoGuide・TabiGuide）で共通の部品です（[yorisoi-tabiguide の設計](https://github.com/duwenji/yorisoi-tabiguide/blob/main/docs/design/architecture.md) の ②）。CycleGuide は使いません。

| パッケージ | 内容 |
|---|---|
| `companion` | 話の決め方（`TalkDecider`・`WalkCompanion`・`WalkSession`）、スポットの選び方、施設の案内、天気の急変、周りの見どころ、散策の計画 |
| `guide` | スポットの解説とキャッシュ（`GuideRepository`）、参考の文章（`References`） |
| `material` | 散策の素材の窓口（`Narration`）と、組み込みの素材提供者、見せ方（`CueLayout`） |
| `history` | 散策の記録（`HistoryStore`） |
| `settings` | 設定の保存（`SettingsRepository`）、話しかけの頻度、しきい値 |
| `diagnostics` | 開発者モードの詳しい記録の項目と書き出し（`WalkExport`） |
| `station` | チャンネルの変数をアプリのプロンプト・パックに入れる、AI の回数の目安、チャンネルの値の画面での呼び方 |

アプリが渡すもの:

- プロンプト・パック（[core-walk-prompts](../core-walk-prompts) の `WalkPromptPack`）を `GuideRepository` と `WalkCompanion` に
- 運営の AI の中継があるビルドかどうかを、設定を読む前に `GuideSettings.operatorAiAvailable` に
- アプリの ID（`AppIds`）を書き出しの名前に（`WalkExport`）
