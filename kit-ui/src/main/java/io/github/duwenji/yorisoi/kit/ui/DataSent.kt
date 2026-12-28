package io.github.duwenji.yorisoi.kit.ui

import io.github.duwenji.yorisoi.core.text.Words

/**
 * Where an app sends something from the device, and what for (platform REQ-STUDIO F-31・D-36): one entry for each party
 * that receives it, named by who runs it, as the rule on external transmission asks (its FAQ 4-2・4-3). The app shows
 * the ones it uses ([DataSentLink]); each app's privacy policy says the same in full, so change both together.
 */
enum class DataSent(
    /** Run by the operator of the app, shown first. */
    val byOperator: Boolean,
    val service: Words,
    /** Who receives it. */
    val receiver: Words,
    val whenSent: Words,
    val sent: Words,
    /** What the app sends it for, and what the receiver uses it for. */
    val purpose: Words,
    /** The receiver's own words on it, where there is one page for it. */
    val policy: String? = null,
) {
    RELAY(
        true,
        Words("運営の AI", "The operator's AI", "运营方的 AI", "운영자의 AI"),
        OPERATOR_ON_AWS,
        Words(
            "設定で「運営の AI」を選んでいて、解説・話しかけ・言葉での「さがす」・その場の調べものをするとき。ランダムな ID と端末の判定だけは、AI の設定にかかわらず、案内を始めるときなどにも送ります",
            "With the operator's AI chosen in the settings: when a guide or a remark is written, when you ask for a place in words, and when something is looked up on the spot. Whatever AI is chosen, the random ID and the check of the device are also sent when a trip starts, among others",
            "在设置中选择“运营方的 AI”时：生成解说和搭话、用文字查找地点、现场查资料时。无论选择哪种 AI，开始导览等时候也会发送随机 ID 和设备判定",
            "설정에서 ‘운영자의 AI’를 고른 경우: 해설과 말 걸기를 만들 때, 말로 장소를 찾을 때, 그 자리에서 조사할 때. 임의의 ID와 기기 판정만은 AI 설정과 관계없이 안내를 시작할 때 등에도 보냅니다",
        ),
        Words(
            "スポットの名前・種類・距離・説明、日時・天気・市区町村の名前、移動の距離と時間、訪れた回数、前に話した内容、さがすときに書いた文（声は送りません）、読んだウェブのページの本文。このアプリが作るランダムな ID、Google Play による端末の判定。たっぷりプランを買ったときは購入の番号",
            "The names, kinds, distances and descriptions of spots; the date, the weather and the name of the municipality; how far and how long you have gone; how often you have visited; what was said before; the words you search with (never your voice); the text of web pages read. A random ID made by this app and Google Play's check of the device. If you buy the Plus plan, the purchase's number",
            "景点的名称、种类、距离和说明；日期时间、天气、市区町村名称；移动的距离和时间；到访次数；之前说过的内容；查找时输入的文字（不发送声音）；所读网页的正文。本应用生成的随机 ID、Google Play 对设备的判定。购买 Plus 套餐时还有购买编号",
            "스폿의 이름·종류·거리·설명, 일시·날씨·시구정촌 이름, 이동한 거리와 시간, 방문 횟수, 이전에 말한 내용, 찾을 때 쓴 글(목소리는 보내지 않습니다), 읽은 웹 페이지의 본문. 이 앱이 만드는 임의의 ID, Google Play의 기기 판정. 플러스 플랜을 구매하면 구매 번호",
        ),
        Words(
            "話す文を作って返すため。1 日に使える回数を数え、不正な利用を防ぐため。中身は保存しません",
            "To write what is said and send it back; to count the day's uses and keep out misuse. The contents are not kept",
            "用于生成并返回要说的内容；统计每天的使用次数、防止滥用。不保存内容",
            "말할 글을 만들어 돌려주기 위해. 하루 사용 횟수를 세고 부정 이용을 막기 위해. 내용은 저장하지 않습니다",
        ),
    ),
    STUDIO(
        true,
        Words("スタジオ（一言・地域のお知らせ）", "The studio (notes and local notices)", "工作室（留言和地区通知）", "스튜디오(한마디·지역 알림)"),
        OPERATOR_ON_AWS,
        Words(
            "案内中に近くの一言とお知らせを取るとき、一言を置く・通報する・ブロックするとき、案内の終わり",
            "While guiding, when notes and notices nearby are fetched; when you place, report or block a note; at the end",
            "导览中获取附近的留言和通知时；放置、举报或屏蔽留言时；导览结束时",
            "안내 중 근처의 한마디와 알림을 가져올 때, 한마디를 남기거나 신고·차단할 때, 안내가 끝날 때",
        ),
        Words(
            "周りの区画の名前（約 1.2 km × 0.6 km）。置いた一言の文と、その区画（約 150 m）・近くのスポットの名前・期限。聞いた・開いた・いいねしたものの番号と、そのとき使っていたチャンネル。どれにも、ランダムな ID と端末の判定で受け取る一時的な鍵を付けます。緯度経度と声は送りません",
            "The names of the areas around you (about 1.2 km × 0.6 km). For a note you place: its text, its area (about 150 m), a spot nearby and how long it stays. The numbers of what you heard, opened or liked, and the channel in use then. Each goes with a temporary key, given for the random ID and the check of the device. Never your coordinates or voice",
            "周围区块的名称（约 1.2 公里 × 0.6 公里）。您放置的留言文字及其区块（约 150 米）、附近景点名称、期限。您听过、打开过、点赞过的内容编号，以及当时使用的频道。以上均附带凭随机 ID 和设备判定获得的临时密钥。不发送经纬度和声音",
            "주변 구획의 이름(약 1.2km × 0.6km). 남긴 한마디의 글과 그 구획(약 150m)·근처 스폿 이름·기한. 듣거나 열거나 좋아요를 누른 것의 번호와 그때 쓰던 채널. 모두 임의의 ID와 기기 판정으로 받는 임시 키를 붙입니다. 위도·경도와 목소리는 보내지 않습니다",
        ),
        Words(
            "近くの一言とお知らせを返すため。だれのものか残さない合計で、聞かれた数を数えて、置いた人とお知らせの提供者に見せるため。困った一言を止めるため",
            "To send back the notes and notices nearby; to count, as totals that keep no one's identity, how often each was heard and show it to who placed it; to stop harmful notes",
            "用于返回附近的留言和通知；以不保留个人身份的合计统计被听到的次数，并展示给放置者和通知提供者；制止有害留言",
            "근처의 한마디와 알림을 돌려주기 위해. 누구의 것인지 남기지 않는 합계로 들은 수를 세어 남긴 사람과 알림 제공자에게 보여 주기 위해. 문제가 되는 한마디를 막기 위해",
        ),
    ),
    SPOT_TILES(
        true,
        Words("スポット・地域の催し・季節の歌", "Spots, local events and seasonal songs", "景点、地区活动、季节歌曲", "스폿·지역 행사·계절 노래"),
        OPERATOR_ON_AWS,
        Words(
            "周りのスポットと施設・催しを探すとき。季節の歌を前もって取るとき",
            "When spots, facilities and events around you are searched; when the season's songs are fetched ahead",
            "查找周围的景点、设施和活动时；预先获取季节歌曲时",
            "주변의 스폿·시설·행사를 찾을 때. 계절 노래를 미리 받을 때",
        ),
        Words(
            "取るファイルの名前。スポットと催しは、約 4 km × 5 km の範囲が分かります。緯度経度は送りません",
            "The names of the files fetched. For spots and events they tell an area of about 4 km × 5 km, never your coordinates",
            "所获取文件的名称。景点和活动的文件名可看出约 4 公里 × 5 公里的范围。不发送经纬度",
            "받을 파일의 이름. 스폿과 행사는 약 4km × 5km 범위를 알 수 있습니다. 위도·경도는 보내지 않습니다",
        ),
        Words(
            "周りのスポット・催しと歌を返すため。だれが取ったかの記録は残しません",
            "To send back the spots, events and songs. No record is kept of who fetched them",
            "用于返回周围的景点、活动和歌曲。不保留由谁获取的记录",
            "주변의 스폿·행사와 노래를 돌려주기 위해. 누가 받았는지는 기록하지 않습니다",
        ),
    ),
    /** Of an app that searches ahead along the frequent ways (platform REQ-FREQUENT-WAYS). */
    SPOT_TEXTS(
        true,
        Words("スポットの参考の文章", "Texts about spots", "景点的参考文章", "스폿의 참고 글"),
        OPERATOR_ON_AWS,
        Words(
            "解説するスポットに、Wikipedia の文がまだないとき（AI の設定にかかわらず。同じスポットは 1 日 1 回まで）",
            "When a spot to be told of has no Wikipedia text yet (whatever AI is chosen; once a day for each spot)",
            "要解说的景点还没有维基百科文章时（与 AI 设置无关；同一景点每天最多一次）",
            "해설할 스폿에 아직 위키백과 글이 없을 때(AI 설정과 관계없이. 같은 스폿은 하루 한 번까지)",
        ),
        Words(
            "スポットの番号と、約 4 km × 5 km の範囲の名前。ランダムな ID と端末の判定で受け取る一時的な鍵を付けます。緯度経度は送りません",
            "The number of the spot and the name of its area of about 4 km × 5 km, with a temporary key given for the random ID and the check of the device. Never your coordinates",
            "景点的编号，以及约 4 公里 × 5 公里范围的名称。附带凭随机 ID 和设备判定获得的临时密钥。不发送经纬度",
            "스폿의 번호와 약 4km × 5km 범위의 이름. 임의의 ID와 기기 판정으로 받는 임시 키를 붙입니다. 위도·경도는 보내지 않습니다",
        ),
        Words(
            "そのスポットの Wikipedia の文を探して返すため。1 日に調べる数を数え、使いすぎを防ぐため。だれが頼んだスポットかは残しません",
            "To find the spot's Wikipedia text and send it back; to count the day's look-ups and keep out overuse. Who asked about which spot is not kept",
            "用于查找并返回该景点的维基百科文章；统计每天的查询次数，防止过度使用。不保留是谁查询了哪个景点",
            "그 스폿의 위키백과 글을 찾아 돌려주기 위해. 하루에 찾는 수를 세어 지나친 이용을 막기 위해. 누가 어느 스폿을 물었는지는 남기지 않습니다",
        ),
    ),
    FREQUENT_WAYS(
        true,
        Words("よく通る道の前もっての検索", "Searching ahead along your frequent ways", "沿常走的路预先搜索", "자주 다니는 길을 따라 미리 찾기"),
        Words(
            "このアプリの運営者（duwenji）。取れないときは、下の「スポットの検索の予備」の相手", "This app's operator (duwenji); if it can't be reached, those of the fallback for spots, below",
            "本应用的运营者（duwenji）。无法获取时为下述“景点搜索的备用服务”的接收方", "이 앱의 운영자(duwenji). 받을 수 없을 때는 아래 ‘스폿 검색 예비’의 받는 곳",
        ),
        Words("案内していないあいだに、Wi-Fi などにつながっているとき", "Between trips, on Wi-Fi and the like", "未在导览且连接 Wi-Fi 等时", "안내하지 않는 동안 Wi-Fi 등에 연결되어 있을 때"),
        Words(
            "道の周りのファイルの名前（約 4 km × 5 km の範囲）。予備の相手には、道の上の点の緯度経度",
            "The names of the files along the way (areas of about 4 km × 5 km); to the fallback, the coordinates of points on it",
            "路线周围文件的名称（约 4 公里 × 5 公里的范围）；向备用服务发送路线上各点的经纬度", "길 주변 파일의 이름(약 4km × 5km 범위). 예비의 받는 곳에는 길 위 지점의 위도·경도",
        ),
        Words("次に通るときに、待たずに案内するため", "To guide without a wait the next time you go there", "以便下次经过时无需等待即可导览", "다음에 지날 때 기다리지 않고 안내하기 위해"),
    ),
    CHANNEL_LISTS(
        true,
        Words("チャンネルと素材", "Channels and materials", "频道和素材", "채널과 소재"),
        Words(
            "このアプリの運営者（duwenji）。Amazon Web Services で動かしています。自分で足したリストは、その発行元",
            "This app's operator (duwenji), on Amazon Web Services. For a list you added, its publisher",
            "本应用的运营者（duwenji），运行于 Amazon Web Services。您自行添加的列表由其发布者接收",
            "이 앱의 운영자(duwenji). Amazon Web Services에서 운영합니다. 직접 추가한 목록은 그 발행처",
        ),
        Words(
            "リストを確かめるとき（1 日 1 回まで）、選んだチャンネルと素材を取るとき",
            "When the list is checked (at most once a day) and when a channel you chose and its materials are fetched",
            "检查列表时（每天最多一次），以及获取所选频道和素材时",
            "목록을 확인할 때(하루 한 번까지), 고른 채널과 소재를 받을 때",
        ),
        Words(
            "取るファイルの名前。場所に合わせて素材を選ぶチャンネルでは、約 150 km 四方の地域が分かることがあります",
            "The names of the files fetched. With a channel that picks materials by place, they may tell a region of about 150 km square",
            "所获取文件的名称。对于按地点选择素材的频道，可能看出约 150 公里见方的地区",
            "받을 파일의 이름. 장소에 맞춰 소재를 고르는 채널에서는 사방 약 150km의 지역을 알 수 있는 경우가 있습니다",
        ),
        Words("チャンネルと素材を返すため", "To send back the channels and materials", "用于返回频道和素材", "채널과 소재를 돌려주기 위해"),
    ),
    OPEN_METEO(
        false,
        Words("天気（Open-Meteo）", "Weather (Open-Meteo)", "天气（Open-Meteo）", "날씨(Open-Meteo)"),
        Words("OpenMeteo GmbH", "OpenMeteo GmbH", "OpenMeteo GmbH", "OpenMeteo GmbH"),
        Words("天気と予報を調べるとき", "When the weather and the forecast are looked up", "查询天气和预报时", "날씨와 예보를 알아볼 때"),
        Words("今いる場所の緯度経度", "The coordinates of where you are", "您当前位置的经纬度", "지금 있는 곳의 위도·경도"),
        Words(
            "天気を話に使うため。Open-Meteo は、天気を返すことと、サーバーの保守・不正な利用の防止に使います",
            "To talk about the weather. Open-Meteo uses it to answer, to maintain its servers and to prevent misuse",
            "用于在谈话中提到天气。Open-Meteo 用于返回天气、维护服务器和防止滥用",
            "날씨를 이야기에 쓰기 위해. Open-Meteo는 날씨를 돌려주고 서버를 유지하며 부정 이용을 막는 데 씁니다",
        ),
        "https://open-meteo.com/en/terms",
    ),
    ROUTES(
        false,
        Words("道の検索（OSRM）", "Routes (OSRM)", "路线搜索（OSRM）", "길 찾기(OSRM)"),
        Words("FOSSGIS e.V.（ドイツの団体）", "FOSSGIS e.V. (Germany)", "FOSSGIS e.V.（德国的团体）", "FOSSGIS e.V.(독일의 단체)"),
        Words("スポットや施設までの道を地図に描くとき", "When the way to a spot or a facility is drawn on the map", "在地图上绘制前往景点或设施的路线时", "스폿이나 시설까지의 길을 지도에 그릴 때"),
        Words("今いる場所と、行き先の緯度経度", "The coordinates of where you are and of where you are going", "您当前位置和目的地的经纬度", "지금 있는 곳과 목적지의 위도·경도"),
        Words(
            "道を描くため。FOSSGIS は道を計算して返し、サーバーの記録に残します",
            "To draw the way. FOSSGIS works it out, sends it back and keeps it in its server's log",
            "用于绘制路线。FOSSGIS 计算并返回路线，并保留在服务器日志中",
            "길을 그리기 위해. FOSSGIS는 길을 계산해 돌려주고 서버 기록에 남깁니다",
        ),
        "https://www.fossgis.de/datenschutzerkl%C3%A4rung/",
    ),
    OVERPASS(
        false,
        Words("スポットの検索の予備（Overpass API）", "Spots, as a fallback (Overpass API)", "景点搜索的备用服务（Overpass API）", "스폿 검색 예비(Overpass API)"),
        Words(
            "FOSSGIS e.V.（ドイツ）。つながらないときは Private.coffee",
            "FOSSGIS e.V. (Germany); if it can't be reached, Private.coffee",
            "FOSSGIS e.V.（德国）。无法连接时为 Private.coffee",
            "FOSSGIS e.V.(독일). 연결되지 않으면 Private.coffee",
        ),
        Words(
            "運営のスポットのデータが取れないときだけ、周りのスポットと施設を探すとき",
            "Only when the operator's spots can't be fetched: when spots and facilities around you are searched",
            "仅在无法获取运营方的景点数据时，查找周围的景点和设施",
            "운영자의 스폿 데이터를 받을 수 없을 때만, 주변의 스폿과 시설을 찾을 때",
        ),
        Words("今いる場所の周りの緯度経度", "The coordinates around you", "您周围的经纬度", "지금 있는 곳 주변의 위도·경도"),
        Words("周りのスポットと施設を返すため", "To send back the spots and facilities", "用于返回周围的景点和设施", "주변의 스폿과 시설을 돌려주기 위해"),
    ),
    MAP_GSI(
        false,
        Words("地図（地理院タイル）", "Map (GSI Tiles)", "地图（地理院瓦片）", "지도(지리원 타일)"),
        Words("国土地理院", "Geospatial Information Authority of Japan", "日本国土地理院", "일본 국토지리원"),
        MAP_SHOWN, MAP_AREA, MAP_PURPOSE,
    ),
    MAP_OSM(
        false,
        Words("地図（OSM 標準）", "Map (OSM Standard)", "地图（OSM 标准）", "지도(OSM 표준)"),
        Words("OpenStreetMap Foundation", "OpenStreetMap Foundation", "OpenStreetMap Foundation", "OpenStreetMap Foundation"),
        Words(
            "設定で「OSM 標準」を選んでいて、地図を表示するとき", "With OSM Standard chosen in the settings: when a map is shown",
            "在设置中选择“OSM 标准”并显示地图时", "설정에서 ‘OSM 표준’을 골라 지도를 표시할 때",
        ),
        MAP_AREA, MAP_PURPOSE,
        "https://osmfoundation.org/wiki/Privacy_Policy",
    ),
    MAP_GOOGLE(
        false,
        Words("地図（Google）", "Map (Google)", "地图（Google）", "지도(Google)"),
        Words("Google LLC", "Google LLC", "Google LLC", "Google LLC"),
        Words(
            "設定で Google の地図を選び、自分の API キーを入れていて、地図を表示するとき", "With a Google map chosen and your own API key entered in the settings: when a map is shown",
            "在设置中选择 Google 地图并填入自己的 API 密钥后，显示地图时", "설정에서 Google 지도를 고르고 자신의 API 키를 넣은 뒤 지도를 표시할 때",
        ),
        Words("表示している範囲と、あなたの API キー", "The area shown and your API key", "显示的范围和您的 API 密钥", "표시하는 범위와 당신의 API 키"),
        MAP_PURPOSE,
        "https://policies.google.com/privacy",
    ),
    WIKIMEDIA(
        false,
        Words("スポットの写真（Wikimedia Commons・Wikidata）", "Photos of spots (Wikimedia Commons, Wikidata)", "景点照片（Wikimedia Commons、Wikidata）", "스폿 사진(Wikimedia Commons·Wikidata)"),
        Words("Wikimedia Foundation, Inc.", "Wikimedia Foundation, Inc.", "Wikimedia Foundation, Inc.", "Wikimedia Foundation, Inc."),
        Words("スポットの写真を表示するとき", "When a spot's photo is shown", "显示景点照片时", "스폿의 사진을 표시할 때"),
        Words(
            "写真のファイル名、スポットの項目の番号。緯度経度は送りません", "The photo's file name and the number of the spot's entry, never your coordinates",
            "照片文件名、景点条目的编号。不发送经纬度", "사진의 파일 이름, 스폿 항목의 번호. 위도·경도는 보내지 않습니다",
        ),
        Words("写真を返すため", "To send back the photo", "用于返回照片", "사진을 돌려주기 위해"),
        "https://foundation.wikimedia.org/wiki/Policy:Privacy_policy",
    ),
    WEB_PAGES(
        false,
        Words("ウェブのページ", "Web pages", "网页", "웹 페이지"),
        Words("自治体などの公のサイトの運営者", "Those who run public sites, such as municipalities", "地方政府等公共网站的运营者", "지방자치단체 등 공공 사이트의 운영자"),
        Words(
            "設定「ウェブのページを読む」がオンで、その場で調べて話すとき", "With “Read web pages” on in the settings: when something is looked up on the spot",
            "在设置中开启“阅读网页”并现场查资料时", "설정에서 ‘웹 페이지 읽기’를 켜고 그 자리에서 조사할 때",
        ),
        Words("読むページの URL", "The URL of the page read", "所读网页的 URL", "읽는 페이지의 URL"),
        Words("ページを読んで、話の材料にするため", "To read the page and talk about what it says", "用于读取网页作为谈话的素材", "페이지를 읽어 이야기의 재료로 삼기 위해"),
    ),
    GOOGLE_PLAY(
        false,
        Words("Google Play", "Google Play", "Google Play", "Google Play"),
        Words("Google LLC", "Google LLC", "Google LLC", "Google LLC"),
        Words(
            "運営者のサーバー（運営の AI・スタジオなど）を使い始めるとき（多くて 1 日 1 回）、たっぷりプランを見る・買うとき", "When the operator's servers (its AI, the studio and others) are first used in a day; when the Plus plan is viewed or bought",
            "当天首次使用运营者的服务器（运营方的 AI、工作室等）时（每天最多一次）；查看或购买 Plus 套餐时", "운영자의 서버(운영자의 AI·스튜디오 등)를 쓰기 시작할 때(하루 한 번까지), 플러스 플랜을 보거나 구매할 때",
        ),
        Words(
            "このアプリの名前・版・署名、Google Play のライセンスの状態、端末の証明。買うときは購入の内容", "This app's name, version and signature, its Google Play licence and a proof of the device; when buying, the purchase",
            "本应用的名称、版本和签名、Google Play 许可状态、设备证明。购买时还有购买内容", "이 앱의 이름·버전·서명, Google Play 라이선스 상태, 기기 증명. 구매할 때는 구매 내용",
        ),
        Words(
            "改造されていないアプリと端末かを確かめて、運営者のサーバーの不正な利用を防ぐため。購入の手続きのため",
            "To check that the app and the device are not tampered with, keeping misuse out of the operator's servers; to handle the purchase",
            "用于确认应用和设备未被篡改，防止滥用运营者的服务器；办理购买手续",
            "앱과 기기가 변조되지 않았는지 확인해 운영자의 서버 부정 이용을 막기 위해. 구매 절차를 위해",
        ),
        "https://policies.google.com/privacy",
    ),
    OWN_AI(
        false,
        Words("自分で選んだ AI サービス", "An AI service of your choice", "您自己选择的 AI 服务", "직접 고른 AI 서비스"),
        Words(
            "設定で選んだ会社（Anthropic・DeepSeek・OpenAI・Google）、または自分で指定したサービスの運営者", "The company chosen in the settings (Anthropic, DeepSeek, OpenAI or Google), or who runs the service you entered",
            "在设置中选择的公司（Anthropic、DeepSeek、OpenAI、Google），或您指定的服务的运营者", "설정에서 고른 회사(Anthropic·DeepSeek·OpenAI·Google) 또는 직접 지정한 서비스의 운영자",
        ),
        Words(
            "設定で「自分の API キー」を選んでいるときだけ。使う場面は運営の AI と同じ", "Only with your own API key chosen in the settings, on the same occasions as the operator's AI",
            "仅在设置中选择“自己的 API 密钥”时。使用场合与运营方的 AI 相同", "설정에서 ‘자신의 API 키’를 고른 때만. 쓰는 경우는 운영자의 AI와 같습니다",
        ),
        Words(
            "運営の AI に送る話の材料と同じもの、あなたの API キー。ランダムな ID と端末の判定は送りません",
            "The same material as the operator's AI is given, and your API key. Neither the random ID nor the check of the device",
            "与发送给运营方 AI 的谈话素材相同的内容，以及您的 API 密钥。不发送随机 ID 和设备判定",
            "운영자의 AI에 보내는 이야기 재료와 같은 것과 당신의 API 키. 임의의 ID와 기기 판정은 보내지 않습니다",
        ),
        Words(
            "話す文を作って返すため。送ったあとの扱いは、選んだ会社の決まりに従います", "To write what is said and send it back. What the company does with it after that follows its own terms",
            "用于生成并返回要说的内容。发送后的处理遵循所选公司的规定", "말할 글을 만들어 돌려주기 위해. 보낸 뒤의 취급은 고른 회사의 규정을 따릅니다",
        ),
    ),

    /** With [OWN_AI], for an app whose settings offer it. */
    OWN_AI_ROUTE(
        false,
        Words("自分で選んだ AI サービスへの、場所と経路", "Where you are and went, to that AI service", "向该 AI 服务发送位置和路线", "그 AI 서비스에 보내는 위치와 경로"),
        Words("上の「自分で選んだ AI サービス」と同じ", "The same as for the AI service of your choice, above", "与上述“您自己选择的 AI 服务”相同", "위의 ‘직접 고른 AI 서비스’와 같음"),
        Words(
            "設定「AI に緯度経度と歩いた経路を送る」をオンにしたときだけ（はじめはオフ）", "Only with sending your coordinates and route to the AI turned on in the settings (off at first)",
            "仅在设置中开启“向 AI 发送经纬度和走过的路线”时（初始为关闭）", "설정에서 ‘AI에 위도·경도와 걸은 경로 보내기’를 켠 때만(처음에는 꺼짐)",
        ),
        Words(
            "スポットと今いる場所の緯度経度、今回の経路（最大 20 点）", "The coordinates of the spot and of where you are, and this trip's route (up to 20 points)",
            "景点和您当前位置的经纬度、本次路线（最多 20 个点）", "스폿과 지금 있는 곳의 위도·경도, 이번 경로(최대 20개 지점)",
        ),
        Words("場所と経路に合わせて話すため", "To talk to suit the place and the route", "用于根据地点和路线来谈话", "장소와 경로에 맞춰 이야기하기 위해"),
    ),
}

private val OPERATOR_ON_AWS = Words(
    "このアプリの運営者（duwenji）。Amazon Web Services で動かしています", "This app's operator (duwenji), on Amazon Web Services",
    "本应用的运营者（duwenji），运行于 Amazon Web Services", "이 앱의 운영자(duwenji). Amazon Web Services에서 운영합니다",
)
private val MAP_SHOWN = Words("地図を表示するとき", "When a map is shown", "显示地图时", "지도를 표시할 때")
private val MAP_AREA = Words("表示している範囲", "The area shown", "显示的范围", "표시하는 범위")
private val MAP_PURPOSE = Words("その範囲の地図を返すため", "To send back the map of that area", "用于返回该范围的地图", "그 범위의 지도를 돌려주기 위해")
