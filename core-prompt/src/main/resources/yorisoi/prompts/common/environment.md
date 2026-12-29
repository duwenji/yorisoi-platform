{{!
  空と天気（yorisoi-platform REQ-ENVIRONMENT F-9・F-13）。両アプリの companion/situation から読む（common/environment）。
  値は kit-mood の Environment.companionVars が作る。ない値は null で、その行を書かない。
  変数:
    time_of_day    時間帯（朝・昼前・昼・夕方・夜・深夜。太陽の位置で決める。昼のうち正午より前は「昼前」）
    daylight       空の明るさ（明るい・薄明るい・暗い）
    sun_event      日の出か日の入りまで2時間以内のとき（例: 日の入り 16:32、あと約40分）
    weather        いまの天気（例: くもり、気温11℃）。取得できない／再訪の一言では null
    feels_c        体感温度（℃）。気温と3℃以上違うときだけ
    max_c, min_c   今日の最高・最低気温（℃）
    forecast       あと2時間の予報の要約（例: 30分ほどで雨が降り出す予報）
    wind           風（例: 北からのやや強い風、風はおだやか）
    relative_wind  進む向きから見た風（向かい風・追い風・横風）。自転車で進んでいるときだけ
}}
# 空と天気
- 時間帯: {{time_of_day}}（空は{{daylight}}）
{{#sun_event}}
- {{sun_event}}
{{/sun_event}}
{{#weather}}
- 天気: {{weather}}{{#feels_c}}（体感は{{feels_c}}℃ほど）{{/feels_c}}
{{/weather}}
{{#max_c}}
- 今日の気温: 最高{{max_c}}℃{{#min_c}}・最低{{min_c}}℃{{/min_c}}
{{/max_c}}
{{#forecast}}
- この先: {{forecast}}
{{/forecast}}
{{#wind}}
- 風: {{wind}}{{#relative_wind}}（進む向きには{{relative_wind}}）{{/relative_wind}}
{{/wind}}
