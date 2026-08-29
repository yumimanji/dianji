package com.moneybook.data.model

/** 流水类型。储蓄单独建表，不混在这里，避免统计时重复计入。 */
enum class TxType {
    EXPENSE,
    INCOME,
    TRANSFER,
}

/** 一笔流水是怎么进来的。用来区分自动捕获和手动录入，也是对账去重的依据之一。 */
enum class TxSource {
    /** 手动录入 */
    MANUAL,

    /** 通知捕获后用户确认 */
    NOTIFICATION,

    /** 微信/支付宝账单 CSV 导入 */
    CSV,

    /** 小组件 / 磁贴快速记账 */
    QUICK,
}

/** 账户类型。图标和默认排序按这个来。 */
enum class AccountKind {
    WECHAT,
    ALIPAY,
    BANK_CARD,
    CASH,
    OTHER,
}

/** 捕获到的待确认记录的状态。 */
enum class CaptureStatus {
    /** 已捕获，等用户点一下确认 */
    PENDING,

    /** 已确认并生成流水 */
    CONFIRMED,

    /** 用户忽略 */
    IGNORED,
}
