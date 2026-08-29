package com.moneybook.data.db

import com.moneybook.data.model.AccountEntity
import com.moneybook.data.model.AccountKind
import com.moneybook.data.model.CategoryEntity
import com.moneybook.data.model.ParseRuleEntity
import com.moneybook.data.model.TxType

/**
 * 内置种子数据：账户、分类、通知解析规则。
 *
 * 两个刻意的决定：
 *
 * 1. **主键写死，不靠 autoGenerate。** 解析规则要指定默认账户（微信的通知记到微信账户），
 *    如果账户 id 是插入后才知道的，种子就得分两步走还要回查主键。写死之后一步到位，
 *    而且以后升级迁移时能靠固定 id 精确改某一条内置数据。
 *
 * 2. **在 onCreate 里用 execSQL 同步写入**，而不是建库后起协程调 DAO。
 *    协程方案有个时间窗口：界面可能在种子写完之前就查到空表，闪一下空状态。
 *    execSQL 在建库事务里跑完，任何查询看到的都已经是有数据的库。
 *
 * 规则里的正则是**基于常见文案的初始猜测**，不是实测结果。微信各版本文案有差异，
 * 真机跑几天后照着"捕获调试"页里的原始通知日志（[com.moneybook.data.model.NotificationLogEntity]）
 * 调整即可——规则存在库里，改完不用重新装包。
 */
internal object Seed {

    // ---------------- 账户 ----------------
    // id 写死，规则和快速记账都会引用
    const val ACCOUNT_WECHAT = 1L
    const val ACCOUNT_ALIPAY = 2L
    const val ACCOUNT_BANK = 3L
    const val ACCOUNT_CASH = 4L

    val accounts: List<AccountEntity> = listOf(
        AccountEntity(ACCOUNT_WECHAT, "微信", AccountKind.WECHAT, sortOrder = 0, isSystem = true),
        AccountEntity(ACCOUNT_ALIPAY, "支付宝", AccountKind.ALIPAY, sortOrder = 1, isSystem = true),
        AccountEntity(ACCOUNT_BANK, "银行卡", AccountKind.BANK_CARD, sortOrder = 2, isSystem = true),
        AccountEntity(ACCOUNT_CASH, "现金", AccountKind.CASH, sortOrder = 3, isSystem = true),
    )

    // ---------------- 分类 ----------------
    // 支出 1..16，收入 101..107。留出空档，以后加内置分类不会和用户自建的撞号。
    val categories: List<CategoryEntity> = listOf(
        expense(1, "餐饮", "Restaurant", 0xFFEF5350),
        expense(2, "交通", "DirectionsBus", 0xFF42A5F5),
        expense(3, "购物", "ShoppingBag", 0xFFAB47BC),
        expense(4, "日用", "Inventory2", 0xFF26A69A),
        expense(5, "娱乐", "SportsEsports", 0xFFFF7043),
        expense(6, "居住", "Home", 0xFF8D6E63),
        expense(7, "通讯", "SignalCellularAlt", 0xFF29B6F6),
        expense(8, "医疗", "LocalHospital", 0xFFEC407A),
        expense(9, "学习", "School", 0xFF5C6BC0),
        expense(10, "人情", "Redeem", 0xFFD4A017),
        expense(11, "宠物", "Pets", 0xFF9CCC65),
        expense(12, "运动", "FitnessCenter", 0xFF66BB6A),
        expense(13, "数码", "Devices", 0xFF78909C),
        expense(14, "服饰", "Checkroom", 0xFFFFA726),
        expense(15, "旅行", "Flight", 0xFF7E57C2),
        expense(16, "其他", "MoreHoriz", 0xFF9E9E9E),

        income(101, "工资", "Payments", 0xFF2E7D5B),
        income(102, "奖金", "EmojiEvents", 0xFFF9A825),
        income(103, "兼职", "WorkOutline", 0xFF00897B),
        income(104, "理财", "TrendingUp", 0xFF3949AB),
        income(105, "红包", "Redeem", 0xFFE53935),
        income(106, "报销", "ReceiptLong", 0xFF6D4C41),
        income(107, "其他收入", "MoreHoriz", 0xFF9E9E9E),
    )

    /** 通知抓不到分类时的兜底，落到"其他" */
    const val CATEGORY_OTHER_EXPENSE = 16L

    private fun expense(id: Long, name: String, icon: String, color: Long) =
        CategoryEntity(id, name, TxType.EXPENSE, icon, color.toInt(), sortOrder = id.toInt(), isSystem = true)

    private fun income(id: Long, name: String, icon: String, color: Long) =
        CategoryEntity(id, name, TxType.INCOME, icon, color.toInt(), sortOrder = id.toInt(), isSystem = true)

    // ---------------- 解析规则 ----------------

    const val PKG_WECHAT = "com.tencent.mm"
    const val PKG_ALIPAY = "com.eg.android.AlipayGphone"

    /**
     * 金额片段。故意不加 `^`/`$` 锚点：规则是用 find() 在正文里搜的，
     * 加了锚点反而会被通知前后多出来的字（"[2条]"、应用名前缀）顶掉。
     *
     * 小数位限定 1~2 位，避免把"满20.00减5"这种文案里的数字连着后面的字符一起吞掉。
     */
    private const val AMT = """[0-9]{1,9}(?:\.[0-9]{1,2})?"""

    /** 商家名用懒惰匹配 + 长度上限，防止正则跨过整条文案把无关内容吞进商家名 */
    private const val NAME = """.{1,24}?"""

    val parseRules: List<ParseRuleEntity> = listOf(
        // ---- 微信支出 ----
        ParseRuleEntity(
            id = 1,
            name = "微信-向商家/个人付款",
            packageName = PKG_WECHAT,
            titlePattern = null,
            pattern = """向(?<merchant>$NAME)(?:付款|转账)(?<amount>$AMT)元""",
            txType = TxType.EXPENSE,
            accountId = ACCOUNT_WECHAT,
            priority = 10,
            isSystem = true,
        ),
        ParseRuleEntity(
            id = 2,
            name = "微信-支付成功",
            packageName = PKG_WECHAT,
            titlePattern = null,
            pattern = """(?:支付成功|付款成功)[^0-9]{0,12}(?<amount>$AMT)元""",
            txType = TxType.EXPENSE,
            accountId = ACCOUNT_WECHAT,
            priority = 20,
            isSystem = true,
        ),
        ParseRuleEntity(
            id = 3,
            name = "微信-零钱/银行卡扣款",
            packageName = PKG_WECHAT,
            titlePattern = null,
            pattern = """(?:扣款|支出)(?<amount>$AMT)元""",
            txType = TxType.EXPENSE,
            accountId = ACCOUNT_WECHAT,
            priority = 30,
            isSystem = true,
        ),

        // ---- 微信收入 ----
        // 收入规则的 priority 必须比支出的小：文案里同时出现"转账"和"到账"时，
        // 先匹配到支出规则就会把一笔收款记成支出，方向错了比金额错更难发现。
        ParseRuleEntity(
            id = 4,
            name = "微信-收到转账/红包",
            packageName = PKG_WECHAT,
            titlePattern = null,
            pattern = """(?<merchant>$NAME)向你(?:转账|发送)(?<amount>$AMT)元""",
            txType = TxType.INCOME,
            accountId = ACCOUNT_WECHAT,
            priority = 5,
            isSystem = true,
        ),
        ParseRuleEntity(
            id = 5,
            name = "微信-零钱到账",
            packageName = PKG_WECHAT,
            titlePattern = null,
            pattern = """(?:已收款|收款|到账)(?<amount>$AMT)元""",
            txType = TxType.INCOME,
            accountId = ACCOUNT_WECHAT,
            priority = 6,
            isSystem = true,
        ),

        // ---- 支付宝 ----
        // 默认关掉：用户说支付宝用得少，手动记就够了。想开在设置页一键打开。
        ParseRuleEntity(
            id = 20,
            name = "支付宝-付款成功",
            packageName = PKG_ALIPAY,
            titlePattern = null,
            pattern = """(?:付款|支付|消费)(?:成功)?[^0-9]{0,12}(?<amount>$AMT)元""",
            txType = TxType.EXPENSE,
            accountId = ACCOUNT_ALIPAY,
            priority = 40,
            enabled = false,
            isSystem = true,
        ),
        ParseRuleEntity(
            id = 21,
            name = "支付宝-收款到账",
            packageName = PKG_ALIPAY,
            titlePattern = null,
            pattern = """(?:成功收款|收款|到账)(?<amount>$AMT)元""",
            txType = TxType.INCOME,
            accountId = ACCOUNT_ALIPAY,
            priority = 8,
            enabled = false,
            isSystem = true,
        ),
    )

    // ---------------- 生成建库时执行的 INSERT ----------------

    fun statements(): List<String> = buildList {
        accounts.forEach { add(insertAccount(it)) }
        categories.forEach { add(insertCategory(it)) }
        parseRules.forEach { add(insertParseRule(it)) }
    }

    private fun insertAccount(a: AccountEntity) =
        """INSERT INTO account (id, name, kind, balance, sortOrder, isSystem, archived) VALUES """ +
            "(${a.id}, ${q(a.name)}, ${q(a.kind.name)}, ${a.balance}, ${a.sortOrder}, ${b(a.isSystem)}, ${b(a.archived)})"

    private fun insertCategory(c: CategoryEntity) =
        """INSERT INTO category (id, name, type, icon, color, sortOrder, isSystem, archived) VALUES """ +
            "(${c.id}, ${q(c.name)}, ${q(c.type.name)}, ${q(c.icon)}, ${c.color}, ${c.sortOrder}, ${b(c.isSystem)}, ${b(c.archived)})"

    private fun insertParseRule(r: ParseRuleEntity) =
        """INSERT INTO parse_rule (id, name, packageName, titlePattern, pattern, txType, accountId, categoryId, priority, enabled, isSystem) VALUES """ +
            "(${r.id}, ${q(r.name)}, ${q(r.packageName)}, ${qn(r.titlePattern)}, ${q(r.pattern)}, " +
            "${q(r.txType.name)}, ${r.accountId ?: "NULL"}, ${r.categoryId ?: "NULL"}, ${r.priority}, ${b(r.enabled)}, ${b(r.isSystem)})"

    /** SQL 字符串字面量。单引号翻倍转义——正则里带反斜杠，SQLite 不把反斜杠当转义符，原样存即可。 */
    private fun q(s: String) = "'" + s.replace("'", "''") + "'"

    private fun qn(s: String?) = if (s == null) "NULL" else q(s)

    private fun b(v: Boolean) = if (v) 1 else 0
}
