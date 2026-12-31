package io.github.muserooms.words.language

/** Simplified and traditional: which of them the words come in does not follow the speaker. */
internal object Chinese : SpokenLanguage {
    override val endWords = EndWordList(
        goodbyes = listOf("再见", "再見", "拜拜", "掰掰", "结束对话", "結束對話"),
        endings = listOf("结束", "結束"),
        firstOnly = listOf("取消", "没事", "沒事", "没事了", "沒事了", "算了"),
        leads = listOf("好的", "好", "那", "谢谢", "謝謝", "晚安"),
    )

    override val quickWords = QuickWordList(
        next = listOf("下一首", "下一首歌", "下一曲", "切歌"),
        previous = listOf("上一首", "上一首歌", "上一曲"),
        restart = listOf("从头播放", "從頭播放", "从头开始", "從頭開始"),
        play = listOf("播放", "继续播放", "繼續播放", "继续", "繼續", "放点", "放點"),
        pause = listOf("停止", "暂停", "暫停", "停止播放", "暂停播放", "暫停播放"),
        show = listOf("显示", "顯示", "打开", "打開"),
        hide = listOf("关闭", "關閉", "关掉", "關掉", "收起"),
        quieter = listOf("太吵", "太大声", "太大聲", "安静", "安靜"),
        brighter = listOf("调亮", "調亮"),
        darker = listOf("调暗", "調暗"),
        up = listOf("调高", "調高", "调大", "調大", "大声", "大聲"),
        down = listOf("调低", "調低", "调小", "調小", "小声", "小聲"),
        music = listOf("音乐", "音樂", "歌曲"),
        playlist = listOf("播放列表", "播放清單", "歌单", "歌單"),
        volume = listOf("音量", "声音", "聲音"),
        light = listOf("亮度", "屏幕", "螢幕"),
        widget = listOf("小组件", "小工具"),
        player = listOf("音乐播放器", "音樂播放器", "播放器"),
        little = listOf("一点", "一點"),
        fillers = listOf("请", "請", "一下", "一点", "一點", "帮我", "幫我", "给我", "給我", "把", "的", "了", "吧"),
        talk = listOf("什么", "什麼", "怎么", "怎麼", "吗", "嗎", "告诉", "告訴", "谁", "誰", "为什么", "為什麼", "哪"),
    )

    val simplifiedTopics = mapOf(
        "天气" to listOf("weather"), "天气预报" to listOf("weather", "forecast"), "新闻" to listOf("news"),
        "日程" to listOf("schedule", "calendar", "agenda"), "日历" to listOf("calendar"), "时钟" to listOf("clock"),
        "股票" to listOf("stock"), "汇率" to listOf("fx", "currency", "rate"), "备忘录" to listOf("memo", "note"),
        "待办事项" to listOf("todo", "task"), "菜谱" to listOf("recipe", "menu"),
    )
    val traditionalTopics = mapOf(
        "天氣" to listOf("weather"), "天氣預報" to listOf("weather", "forecast"), "新聞" to listOf("news"),
        "行程" to listOf("schedule", "calendar", "agenda"), "行事曆" to listOf("calendar"), "時鐘" to listOf("clock"),
        "股票" to listOf("stock"), "匯率" to listOf("fx", "currency", "rate"), "備忘錄" to listOf("memo", "note"),
        "待辦事項" to listOf("todo", "task"), "食譜" to listOf("recipe", "menu"),
    )
    override val topics = simplifiedTopics + traditionalTopics

    override val mainChat = listOf("主聊天", "主对话", "主對話")
    override fun chatRequests(name: String, chatWord: String) = listOf("$CHAT_GO$name(的)?((分支)?(聊天|对话|對話))$chatWord(吧)?")

    private const val CHAT_GO = "(请|請)?(帮我|幫我)?(切换|切換|切|换|換|返回|回)(到|回|去|至)*"
}
