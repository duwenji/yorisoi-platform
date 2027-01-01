# kit-local-materials

その場の素材（区画ごとに運営から取る素材。今はスタジオと一言。[MATERIALS](../docs/overview/materials.md) D-44・D-51、[API-LOCAL-MATERIALS](../docs/contracts/API-LOCAL-MATERIALS.md)）のアプリ側の部品です（Android）。散歩・走行の間に近くのスタジオと一言を取り、チャンネルのきっかけから組み込みの素材提供者 `builtin:studio`・`builtin:note` として出し、一言を声で置きます。SanpoGuide と CycleGuide が使います。スタジオの要件は [REQ-STUDIO](../docs/requirements/REQ-STUDIO.md)、一言の要件は [REQ-NOTES](../docs/requirements/REQ-NOTES.md) です。

## 部品

| 部品 | 受け持つこと |
|---|---|
| `LocalClient` | API-LOCAL-MATERIALS の HTTP。トークンは kit-llm の `RelayClient` から借りる（API-LOCAL-MATERIALS ST-2）。`token_invalid` で 1 回だけセッションを作り直して送り直す。セッションを取れないとき（中継が断る・つながらない・Play Integrity の失敗）も `LocalException` にし、散歩・走行は続ける |
| `LocalFeed` | 散歩・走行 1 回分の頭脳。位置を受け取り、区画の一覧を取り、種類ごとに上限と順番に従って 1 つずつ渡す（`nextStudio`・`nextNote`）。聞いた・開いた・いいねをためる |
| `StudioProducer`・`NoteProducer` | `builtin:studio`・`builtin:note`（kit-channel の `Producer`）。きっかけの場所（`idle` なら端末の位置）で `LocalFeed` から 1 つ選び、前置きと出どころの紹介を付けて返す。素材の中身は `LocalReading`（読み上げる文と、もとのスタジオ・一言） |
| `LocalMemory` | 端末に残すもの（読み上げた一言・今日読み上げたスタジオ・送れていない反応・ブロックしたときの一言の文）。ファイル 1 つ、バックアップしない |
| `ClipCache` | スタジオの音声（M4A）を、一覧を取ったときに先に取っておく（REQ-STUDIO D-22）。流すのは kit-voice の `Speaker.play` |
| `NoteRecognizer` | 一言を声で話して、端末の中で文字にする（Android 12 以上の端末内の音声認識。REQ-NOTES F-2・U-4）。要望の声（`hear`）は、アプリの言語を端末の音声認識の呼び名で頼む（`VoiceTags`。Google は中国語を `cmn-Hans-CN` で持つ）。端末にない言語は、取り寄せられれば取り寄せ（Android 13 以上）、取り寄せられなければそう返す（REQ-REQUESTS F-12・F-15） |
| `LocalSettings` | 一言を聞く・スタジオを聞くの設定（種類ごと）、初めての説明を済ませたか、同意した一言の利用規約の版 |

## 散歩・走行の間の流れ

```mermaid
sequenceDiagram
    participant S as WalkService / RideService
    participant K as CueFinder・CuePresenter（kit-channel）
    participant P as StudioProducer・NoteProducer
    participant F as LocalFeed
    participant C as LocalClient
    S->>F: start()（送れていない反応を先に送る）
    loop 位置が届くたび
        S->>F: onLocation(lat, lon)
        opt 区画の組が変わった、または 5 分たった
            F->>C: GET /v1/local/cells
            C-->>F: スタジオ・一言（スタジオの音声も先に取る）
        end
    end
    loop 語りの合間（話すことがない tick）
        S->>K: events(station.cueMedia, IDLE)
        K->>P: produce（分類・前置き）
        P->>F: nextStudio(categories) / nextNote()
        F-->>P: 1 つ（なければ null）
        P-->>K: LocalReading
        K-->>S: 読み上げる文
        S->>S: 読み上げ、スタジオなら音声を流す
    end
    S->>F: finish()
    F->>C: POST /v1/local/reactions（まとめて。ST-5）
```

- チャンネルが `cues` で `builtin:studio`・`builtin:note` を書いていなければ、kit-channel の `Station.cueMedia` が省略形の `idle` のきっかけを足す（スタジオ、一言の順）。`shorthands` で止めた種類は足さない（API-MATERIALS「省略形の展開」）
- アプリは、語りの合間の 1 回の tick で、`idle` のきっかけを上から試し、最初に出せた 1 つだけを読み上げる
- 選んだものは、選んだ時に読み上げたものとして数える。アプリは、ほかの話をしていない（話す番が取れた）ときだけ選び、選んだらそのまま読み上げる（kit-walk `TalkTurn`）
- `spot`・`point` のきっかけに書かれていれば、そのスポット・地点の区画から選び、AI の解説の後に出す（kit-walk `CueWords`）。解説を捨てることがあるアプリは、解説を話してから選ぶ（kit-channel `CuePart`）。先に選ぶと、読まないまま数えてしまうため

### 取る（API-LOCAL-MATERIALS）

- 区画は、今いる位置の geohash6 と、その周りの 8 区画（kit-geo `Geohash`）
- 取るのは、区画の組が変わったときと、前に取ってから `refetchAfterSec`（300 秒）たったとき。`too_many_requests` のときは次の機会まで待つ。`local_paused` のときは一覧を空にする
- `kinds` には、設定で聞くとしたものだけを入れる。どちらも聞かない設定なら取らない。スタジオは、指定のないもの（`studio`）と指定のあるもの（`studio-designated`）を頼む。対価のあるもの（`studio-ad`）は、アプリが `LocalHub(ads = true)`（kit-walk では `WalkProfile.studioAds`）にしたときだけ頼む。初めは切で、Google Play で「広告を含む」と申告する版で入れる（REQ-STUDIO D-36）
- 使っているチャンネルもその提供者も送らない（API-LOCAL-MATERIALS ST-9）。スタジオの音声は、使っているチャンネルでは読めないものも取る
- スタジオの音声は、一覧を取ったときに取ってキャッシュ（アプリの cache 下、`sha256` の名前）に置く。従量制のネットワークでも取る（音声は 30 秒・512 KB まで）。`sha256` が合わなければ使わない

### 近づいたか

| もの | 近づいたとする範囲 |
|---|---|
| スタジオ | スタジオの区画（geohash6）のどれかに、選ぶ場所が入っている |
| 一言 | 一言の区画（geohash7、約 150 m 四方）か、その周りの 8 区画に、選ぶ場所が入っている |

選ぶ場所は、`idle` なら端末の位置、`spot`・`point` ならそのスポット・地点。一言は周りの区画まで広げる。一言の区画はとても小さく、歩く向きによっては中に入らずに通り過ぎるため。

### 選ぶ（REQ-STUDIO・REQ-NOTES D-21・F-8・F-9）

- `nextStudio(categories, near, channel, publishers)`: 期間・`hours` の中、出してよいチャンネル提供者の指定があれば、使っているチャンネルの提供者がそこに入っている（`StationSource.publisherIds`。鍵を替える前の ID も見る。組み込みのチャンネルには提供者がない）、今日まだ読み上げていない、チャンネルの分類に入る（分類の指定がなければすべて）、この 1 時間のスタジオが 2 件未満。区画の数の少ないもの、終わりの近いもの
- `nextNote(near)`: まだ読み上げていない、自分のものでない、この 1 時間の一言が 10 件未満。サーバーの並び（いいねの多い順・新しい順）

上限は「直近の 60 分」で、チャンネルにかかわらずアプリ全体で数える。読み上げた一言の ID は 7 日、スタジオは日付と一緒に残し、同じものを読み上げない。

### 読み上げる（MATERIALS D-38・D-49、API-MATERIALS P-8）

- 前置き（チャンネルが選んだもの。なければなし）、出どころの紹介、原文の順。AI に渡さず、言い換えない。AI の呼び出しには数えない
  - スタジオ: 「〇〇（素材提供者）からのお知らせです。」に続けて文。音声は、読み上げと同じ 1 本の列（kit-voice `Speaker`）に入れ、そのお知らせの文のすぐ後に流す。流れている間は、ほかの読み上げを待たせ、季節の歌を始めず、背景音とほかのアプリの音楽を小さくする。対価のあるものは、前置きを付けずに「広告です。」から始める（REQ-STUDIO D-29）
  - 一言: 「この辺りを通った人の一言です。」に続けて文。スポットの名前があれば「〇〇のそばで、」を前に足す
- アプリの言語と違う言語で書かれたもの（core-text `LanguageCheck.isForeign`。REQ-LANGUAGES D-9）は、読み上げず、音声も流さず、原文のままカードに出す（`Reading.silent`）
  - 読み上げられるものが先。カードは、スタジオと一言を合わせて 10 分に 1 つまで。1 時間の読み上げの上限には数えない
  - 語りの合間だけに出す。`spot`・`point` のきっかけでは出さず、次の候補に回す
  - 出したあと 10 秒は、アプリが雑談・歌・話の続き・語りの合間のきっかけを出さず、カードを読めるようにする。スポットの案内・天気・施設の知らせは待たせない
- 画面の会話の一覧には、AI の発言と分けて「一言」「お知らせ」の印を付けて出す。対価のあるスタジオは「広告・お知らせ」

### 反応（API-LOCAL-MATERIALS ST-5・ST-6）

- 読み上げたら `heard`（カードだけのものは入れない。スタジオには、読み上げたチャンネルの ID を付ける。試用中のチャンネルでは付けない）、画面で開いたら `opened`、いいねは `liked` としてためる。散歩・走行を終えたときにまとめて送り、送れなかった分は残して次の開始のときに送る
- 通報とブロックはその場で送る

## 一言を置く（REQ-NOTES F-1〜F-5）

1. マイクのボタンを押して話す（`NoteRecognizer`。端末内の音声認識が使えない端末では、ボタンを出さない）
2. 文字にしたものと、期限（1 時間・24 時間・7 日。既定は 24 時間）、近くのスポットの名前を付けるかを出す。何もしなければ 3 秒で送る。送る前は取り消せる
3. 初めて置くときは、送る前に一言の利用規約（`GET /v1/local/terms` の URL）を見せて同意を得る。版が上がったときも同じ
4. 置いた位置は geohash7 に丸めて送る。結果（置けた・置けなかった・今日の上限・締め出し・置けない場所・今は置けない）を短く知らせる
5. 自分の一言の一覧（残りの時間・聞いた人・いいねの概数）と、期限の前に消すことは、設定の画面から

## アプリごとの違い

| | SanpoGuide | CycleGuide |
|---|---|---|
| つなぐ場所 | `WalkService` | `RideService` |
| 置く・反応 | 歩きながらでもできる | 止まっているときだけ（走り出すと置きかけの一言をやめる） |
| 語りの合間 | `TalkDecider` の `Nothing` | `RideDecider` の `Nothing` で、話さない場面（`QuietZones`）でもないとき |
| 一言に付けるスポットの名前 | 案内しているスポット | 150 m 以内でいちばん近い見どころ |

CycleGuide では、走行中は一言を置く・いいね・通報・ブロック・スタジオを開くことはできない。読み上げとスタジオの音声は走行中も行う（REQ-STUDIO・REQ-NOTES D-13・F-16）。

## 接続先

接続先の URL はアプリに組み込む（API-LOCAL-MATERIALS ST-1）。中継と同じく、今はどのビルドも開発用の配信（`YorisoiLocalMaterials-dev`）を使う。

## 未決事項

| No. | 内容 | 決める時期 |
|---|---|---|
| 1 | 端末内の音声認識の精度（屋外・風）。悪ければ決まった言葉から選ぶ形に替える（REQ-NOTES U-4） | 実機の確認のとき |
| 2 | 一言の近づいた範囲（周りの 8 区画まで広げる）が広すぎないか | 実機の確認のとき |
