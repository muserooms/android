package io.github.muserooms.words.language

/** Simplified and traditional: which of them the words come in does not follow the speaker. */
internal object Chinese : SpokenLanguage {
    override val endWords = EndWordList(
        goodbyes = listOf("再见", "再見", "拜拜", "掰掰", "结束对话", "結束對話"),
        endings = listOf("结束", "結束"),
        firstOnly = listOf("取消", "没事", "沒事", "没事了", "沒事了", "算了"),
        askable = listOf("结束对话", "結束對話"),
        leads = listOf("好的", "好", "那", "谢谢", "謝謝", "晚安"),
    )

    override val questionEndings = listOf("吗", "嗎", "你呢", "您呢", "好不好", "要不要", "告诉我", "告訴我")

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

    /** 挂了吗 asks whether it is over already. */
    private const val CUT = "挂断|掛斷|挂了(?![吗嗎])|掛了(?![吗嗎])|挂掉|掛掉"
    private const val CALL = "电话|電話|通话|通話"
    override val phoneCallWords = PhoneCallWords(
        named = "(可以|能)?(请|請)?(帮我|幫我)?((把)?($CALL)($CUT)|($CUT)($CALL)|(挂|掛)(电话|電話)|(结束|結束)(通话|通話))(吧|吗|嗎|好吗|好嗎)?",
        short = "(请|請)?(帮我|幫我)?(挂断|掛斷|挂掉|掛掉)(吧)?",
    )

    override val pictureWords = PictureWordList(
        open = listOf("全屏", "全屏显示", "全螢幕", "全螢幕顯示", "放大", "放大显示", "放大顯示"),
        next = listOf("下一张", "下一張", "下一个", "下一個"),
        previous = listOf("上一张", "上一張", "上一个", "上一個"),
        close = listOf("关闭", "關閉", "关掉", "關掉", "退出全屏", "退出全螢幕"),
        things = listOf("图片", "圖片", "照片", "视频", "影片"),
        tails = listOf("吧", "一下"),
        full = listOf("全屏", "全螢幕"),
        leave = listOf("退出", "关", "關", "不要", "取消"),
        shut = listOf("关闭", "關閉", "关掉", "關掉", "退出"),
        others = listOf("浏览器", "瀏覽器", "网页", "網頁", "小组件", "小工具", "背景", "房间", "房間", "YouTube"),
    )

    override val mainChat = listOf("主聊天", "主对话", "主對話")
    override fun chatRequests(name: String, chatWord: String) = listOf("$CHAT_GO$name(的)?((分支)?(聊天|对话|對話))$chatWord(吧)?")

    private const val CHAT_GO = "(请|請)?(帮我|幫我)?(切换|切換|切|换|換|返回|回)(到|回|去|至)*"
}
