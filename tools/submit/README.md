# 申請の道具（submit）

チャンネル・素材集を、管理システムの画面を使わずに申請する道具です。署名と申請を分けています。

| ファイル | すること | 通信 |
|---|---|---|
| `sign.mjs` | フォルダか署名する前の ZIP に、提供者の鍵で署名した ZIP を作る。合言葉は端末で聞く | しない |
| `submit.mjs` | 署名した ZIP を申請し、機械審査の結果まで待つ | AWS（管理システムの API の関数・表） |
| `package.mjs` | 鍵を開く・署名する・署名を確かめる（管理システムの `web/src/publisher-crypto.ts` と同じ形） | — |
| `zip.mjs` | ZIP の読み書き | — |

Node 24 と aws CLI だけで動きます（npm のパッケージは使いません）。

## 署名する

提供者が自分の端末で実行します。合言葉は画面に出ず、引数や環境変数では受け取りません。

```
node tools/submit/sign.mjs <フォルダか ZIP> --key <鍵のファイル> --out <署名した ZIP>
```

- `channel.json` か `collection.json` を一番上に置いたフォルダか ZIP を渡します。
- `channel.json` の `publisher`、`collection.json` の `producer` が鍵のアカウントIDでないと止まります。
- 改行が CRLF の `.md`・`.json`・`.txt` があると止まります。
- 署名した ZIP がチャンネルで 2MB、素材集で 20MB を超えると止まります。

## 申請する

```
node tools/submit/submit.mjs <署名した ZIP> --env dev|prod --provider <提供者ID> [--form <入力の JSON>] [--profile sanpo-dev] [--register] [--yes]
```

- 先に `aws sso login --profile sanpo-dev` が要ります。開発用は `YorisoiConsole-dev`、本番は `YorisoiConsole-prod` です。
- 管理システムの API の関数を、AWS から提供者として直接呼びます。画面のログインと MFA は通りません。記録には、提供者の操作として残ります。
- 申請の前に、署名・持ち主・版（リストにある版より新しいか）を確かめ、申請する中身を表示します。本番は `yes` と入力するまで申請しません（`--yes` で聞かずに進みます）。
- 機械審査が終わるまで待ち（最長 10 分）、状態と結果を表示します。`awaiting_review` でなければ、終了コードは 1 です。
- まだ登録していない ID は、`--register` を付けたときだけ、申請の前に提供者として登録します（画面の「チャンネル」「素材集」で登録するのと同じ）。付けないと、何もせずに止まります。登録は提供者の上限（チャンネル数・素材集の数）に数えます。
- 承認はしません。審査と承認は、運営が画面で行います。
- 素材集を使うチャンネルは、素材集の承認を待ってから申請します。

入力の JSON（チャンネルは `description`・`tags`・`regions`・`note`・`icon`、素材集は `note` だけを使います。`icon` は JSON の置き場所からの相対パスです）:

```json
{
  "description": "アプリの一覧に出る説明（1,000 字まで）",
  "tags": ["history", "faith"],
  "regions": ["xn77j"],
  "note": "運営への説明（2,000 字まで）",
  "icon": "icon.png"
}
```

`tags` は英小文字・数字・ハイフンで 8 個まで、`regions` は geohash の接頭辞で 8 個までです。提供者ID は、管理システムの表の `PUB#` の値です。
