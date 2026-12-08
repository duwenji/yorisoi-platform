# kit-app

いくつものキットを、どのアプリでも同じ形に組み合わせる部品です。SanpoGuide・CycleGuide・TabiGuide が使います（[yorisoi-tabiguide の設計](https://github.com/duwenji/yorisoi-tabiguide/blob/main/docs/design/architecture.md) の ①）。

| 部品 | 内容 |
|---|---|
| `AgentHub` | 準備役が端末で使うもの（[AGENT](../docs/overview/agent.md) A-14・A-26・A-28・A-34）: 運営の配信ファイル（市区町村の代表点・台帳・除外リスト・季節の観測）、ページと手がかりのキャッシュ、筋のキャッシュと 1 日の呼び出しの数、先のスポットの手がかり（`SpotHint`） |
| `Research` | 1 回の散歩・走行の準備役（A-32・A-39・A-40）: 始めたとき・市区町村が変わったとき・チャンネルを変えたときに準備し、筋の段を雑談 1 回に 1 つずつ渡す。先のスポットの準備（A-41） |
