package com.moneybook.data.db

import androidx.room.TypeConverter
import com.moneybook.data.model.AccountKind
import com.moneybook.data.model.CaptureStatus
import com.moneybook.data.model.TxSource
import com.moneybook.data.model.TxType

/**
 * 枚举一律按名字存字符串，不存序号。
 * 存序号的话以后往枚举中间插一个值，历史数据就全错位了。
 * 反过来解析时遇到不认识的名字（比如降级安装）不抛异常，落到兜底值。
 */
class Converters {

    @TypeConverter
    fun fromTxType(value: TxType): String = value.name

    @TypeConverter
    fun toTxType(value: String): TxType =
        runCatching { TxType.valueOf(value) }.getOrDefault(TxType.EXPENSE)

    @TypeConverter
    fun fromTxSource(value: TxSource): String = value.name

    @TypeConverter
    fun toTxSource(value: String): TxSource =
        runCatching { TxSource.valueOf(value) }.getOrDefault(TxSource.MANUAL)

    @TypeConverter
    fun fromAccountKind(value: AccountKind): String = value.name

    @TypeConverter
    fun toAccountKind(value: String): AccountKind =
        runCatching { AccountKind.valueOf(value) }.getOrDefault(AccountKind.OTHER)

    @TypeConverter
    fun fromCaptureStatus(value: CaptureStatus): String = value.name

    @TypeConverter
    fun toCaptureStatus(value: String): CaptureStatus =
        runCatching { CaptureStatus.valueOf(value) }.getOrDefault(CaptureStatus.PENDING)
}
