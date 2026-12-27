# 手元の CI（local-ci）

非公開の 3 アプリ（SanpoGuide・CycleGuide・TabiGuide）は、GitHub Actions を使わず、開発用の PC で確かめて公開します。非公開のリポジトリの Actions は有料の枠を使うためです。公開のリポジトリ（platform・console）は Actions のままです。

| ファイル | すること |
|---|---|
| `check.sh` | PR の先頭（か main）を一時の worktree に出し、`./gradlew test lint assembleRelease` を流す。結果を、そのコミットの印（commit status、名前は `local-ci`）として GitHub に付ける。一時の worktree は `%LOCALAPPDATA%/yorisoi-local-ci` に作る。ほかのプロセスがつかんで消せなかったものは、次に流すときに消す |
| `publish-prompts.sh` | main の最新でタグ `prompts-v<版>` を打って push し、`:prompts:test :prompts:publish` で GitHub Packages に公開して、公開されたことを確かめる |

前提: Git Bash、`gh` にログインしている、`~/.gradle/gradle.properties` に `gpr.key`（`write:packages` の付いたトークン）。アプリのリポジトリは、このリポジトリと同じフォルダに `yorisoi-<アプリ>` の名前で並んでいるものとする。違う場所なら `ROOT=<フォルダ>` を付ける。

## PR を確かめる

```bash
tools/local-ci/check.sh sanpoguide 228      # PR の番号
tools/local-ci/check.sh cycleguide main     # main の最新
```

- 作業ツリーには触れない。改行は LF のまま出す（Windows の `autocrlf` で CRLF にならない）
- 同時に 2 つ流さない。始めに、前の回の一時のフォルダを消すため
- 途中で止めると、Gradle の daemon が残って一時のフォルダを消せないことがある。次の回は知らせを出して、そのまま流れる
- 印は PR の画面の「checks」に `local-ci` として出る。マージは印が成功のときにする
- PR に新しいコミットを足したら、流し直す（印はコミットごと）
- ログは `$TEMP/local-ci-<アプリ>-<コミット>.log`

## プロンプトを公開する

```bash
tools/local-ci/publish-prompts.sh tabiguide
```

同じ版は二度公開できない。直すときは `gradle.properties` の `<アプリ>PromptsVersion` を上げる。
