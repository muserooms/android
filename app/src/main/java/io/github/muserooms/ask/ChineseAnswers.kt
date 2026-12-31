package io.github.muserooms.ask


/**
 * The owner's yes and no in Chinese, simplified and traditional. Whole answers only, never a word inside a longer
 * sentence: "可以" is a yes, "可以吗" and "不可以" are not. Takes words without spaces and marks.
 */
internal object ChineseAnswers {
    private val yes = setOf("是", "是的", "对", "對", "好", "好的", "好啊", "好呀", "可以", "行", "嗯", "没问题", "沒問題", "当然", "當然", "当然可以", "當然可以")
    private val no = setOf("不", "不是", "不要", "不用", "不用了", "不行", "不可以", "不好", "别", "別", "取消", "算了", "拒绝", "拒絕", "不允许", "不允許", "不同意")
    private val call = setOf("拨打", "撥打", "打吧", "打给他", "打給他", "打给她", "打給她", "好的打吧", "好打吧")
    private val dontCall = setOf("别打", "別打", "不要打", "不打了", "先不打", "别打了", "別打了")
    private val once = setOf("允许", "允許", "允许一次", "允許一次", "仅此一次", "僅此一次", "只允许一次", "只允許一次", "同意")
    private val always = setOf("始终允许", "始終允許", "一律允许", "一律允許", "总是允许", "總是允許", "永远允许", "永遠允許",
        "以后都允许", "以後都允許", "以后都可以", "以後都可以", "一直允许", "一直允許")
    private val notNow = listOf("等一下", "等等", "稍等", "很忙", "在忙", "晚点", "晚點", "待会", "待會", "没空", "沒空", "回头再说", "回頭再說")
    /** A yes to Muse calling, with what one says next: 好的，怎么了. */
    private val goOn = setOf("怎么了", "怎麼了", "什么事", "什麼事", "说吧", "說吧", "请说", "請說", "你说", "你說")

    /** Whether to make a phone call; null when it is something else. */
    fun yesOrNo(said: String): Boolean? = when (said) {
        in yes, in call -> true
        in no, in dontCall -> false
        else -> null
    }

    fun permission(said: String): OwnerAsk.Answer? = when (said) {
        in always -> OwnerAsk.Answer.ALWAYS
        in once, in yes -> OwnerAsk.Answer.ONCE
        in no -> OwnerAsk.Answer.DENY
        else -> null
    }

    /** A no to Muse calling, or not now. */
    fun clearNo(said: String): Boolean = said in no || notNow.any { it in said }

    fun clearYes(said: String): Boolean =
        said in yes || said in goOn || goOn.any { said.endsWith(it) && said.removeSuffix(it) in yes }
}
