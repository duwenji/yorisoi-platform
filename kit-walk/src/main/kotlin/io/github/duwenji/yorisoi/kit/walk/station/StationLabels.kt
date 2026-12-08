package io.github.duwenji.yorisoi.kit.walk.station

import io.github.duwenji.yorisoi.core.format.GuideLength
import io.github.duwenji.yorisoi.core.format.SoundChoice
import io.github.duwenji.yorisoi.core.format.TalkEventKind
import io.github.duwenji.yorisoi.core.text.localized

/** How the channel format's values are named on screen, in the app's language (platform REQ-LANGUAGES F-4). */
object StationLabels {
    fun of(kind: TalkEventKind): String = when (kind) {
        TalkEventKind.SPOT -> localized("初めてのスポットの解説", "Guide to a new spot", "首次到访地点的解说", "처음 가는 장소의 해설")
        TalkEventKind.REVISIT -> localized("再訪したスポットの一言", "A word at a spot visited before", "再次到访地点的一句话", "다시 찾은 장소의 한마디")
        TalkEventKind.MILESTONE -> localized("距離・時間の区切り", "Distance and time milestones", "距离和时间的节点", "거리·시간의 마디")
        TalkEventKind.REST -> localized("休憩の声かけ", "A word on a break", "休息时的问候", "휴식 때 말 걸기")
        TalkEventKind.START -> localized("開始のあいさつ", "Greeting at the start", "开始时的问候", "시작 인사")
        TalkEventKind.FINISH -> localized("終了の振り返り", "Looking back at the end", "结束时的回顾", "끝날 때 돌아보기")
        TalkEventKind.PREVIEW -> localized("少し先の見どころの予告", "Sights a little ahead", "前方不远处景点的预告", "조금 앞 볼거리 예고")
        TalkEventKind.CHAT -> localized("話すことがないときの雑談", "Small talk when there's nothing to say", "没有话说时的闲聊", "할 말이 없을 때의 잡담")
        TalkEventKind.SONG -> localized("季節の歌", "Songs of the season", "季节的歌曲", "계절의 노래")
        TalkEventKind.CALENDAR -> localized("暦の雑談", "Talk about the calendar", "关于历法的闲聊", "달력 이야기")
        TalkEventKind.LOCAL_EVENT -> localized("近くの催しの雑談・予告", "Talk about events nearby", "附近活动的闲聊与预告", "근처 행사 이야기·예고")
    }

    fun of(length: GuideLength): String = when (length) {
        GuideLength.SHORT -> localized("短め", "Short", "较短", "짧게")
        GuideLength.NORMAL -> localized("ふつう", "Normal", "普通", "보통")
        GuideLength.LONG -> localized("長め", "Long", "较长", "길게")
    }

    fun of(sound: SoundChoice): String = when (sound) {
        SoundChoice.AUTO -> localized("自動", "Auto", "自动", "자동")
        SoundChoice.RAIN -> localized("雨音", "Rain", "雨声", "빗소리")
        SoundChoice.WAVES -> localized("波の音", "Waves", "海浪声", "파도 소리")
        SoundChoice.WIND -> localized("風の音", "Wind", "风声", "바람 소리")
        SoundChoice.BIRDS -> localized("鳥の声", "Birds", "鸟鸣", "새소리")
        SoundChoice.INSECTS -> localized("虫の音", "Insects", "虫鸣", "벌레 소리")
        SoundChoice.TEMPLE -> localized("遠くの鐘", "A distant bell", "远处的钟声", "먼 종소리")
    }
}
