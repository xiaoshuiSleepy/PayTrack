package com.coursework.paytrack.parser

/**
 * 规则分类器：根据商户名 / 通知原文的关键词，把账单归入消费类别。
 * 这是课程意义上「可解释的轻量级文本分类」——透明、可手工维护，
 * 也是后续接入真正模型分类的占位接口。
 */
object CategoryClassifier {

    val ALL_CATEGORIES = listOf(
        "餐饮美食", "交通出行", "购物消费", "生活缴费",
        "娱乐休闲", "医疗健康", "教育培训", "转账红包",
        "收入", "其他"
    )

    private val rules: List<Pair<String, List<String>>> = listOf(
        "餐饮美食" to listOf(
            "餐", "饭", "面", "火锅", "烧烤", "奶茶", "咖啡", "星巴克",
            "麦当劳", "肯德基", "汉堡", "外卖", "美团", "饿了么", "食堂",
            "小吃", "早点", " bakery", "蛋糕", "饮品", "茶", "水果"
        ),
        "交通出行" to listOf(
            "地铁", "公交", "出租", "滴滴", "打车", "高铁", "火车",
            "机票", "航空", "加油", "停车", "单车", "哈啰", "青桔", "ETC"
        ),
        "购物消费" to listOf(
            "淘宝", "天猫", "京东", "拼多多", "超市", "便利", "商场",
            "百货", "服装", "鞋", "化妆品", "数码", "旗舰店", "严选"
        ),
        "生活缴费" to listOf(
            "水费", "电费", "燃气", "话费", "宽带", "物业", "房租",
            "充值", "缴费"
        ),
        "娱乐休闲" to listOf(
            "电影", "游戏", "音乐", "视频", "会员", "KTV", "网吧",
            "旅游", "门票", "演出", "直播", "小说", "漫画"
        ),
        "医疗健康" to listOf(
            "医院", "药店", "诊所", "体检", "挂号", "药品", "口腔", "牙"
        ),
        "教育培训" to listOf(
            "学费", "课程", "培训", "书店", "图书", "考试", "教育", "网课"
        ),
        "转账红包" to listOf(
            "转账", "红包", "AA", "借款", "还款"
        ),
        "收入" to listOf(
            "工资", "薪水", "奖金", "退款", "报销", "兼职", "生活费"
        )
    )

    fun classify(text: String): String {
        val lower = text.lowercase()
        var bestCategory = "其他"
        var bestScore = 0
        for ((category, keywords) in rules) {
            var score = 0
            for (keyword in keywords) {
                if (lower.contains(keyword.lowercase())) score++
            }
            if (score > bestScore) {
                bestScore = score
                bestCategory = category
            }
        }
        return bestCategory
    }
}
