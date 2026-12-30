package com.soumen.inventorypro.core.database

import androidx.room.TypeConverter
import com.soumen.inventorypro.core.model.ApprovalStatus
import com.soumen.inventorypro.core.model.CostingMethod
import com.soumen.inventorypro.core.model.LedgerType
import com.soumen.inventorypro.core.model.MrPriority
import com.soumen.inventorypro.core.model.MrStatus
import com.soumen.inventorypro.core.model.OrderStatus
import com.soumen.inventorypro.core.model.PartyType
import com.soumen.inventorypro.core.model.PaymentMode
import com.soumen.inventorypro.core.model.WorkspaceMode

class Converters {

    @TypeConverter
    fun fromWorkspaceMode(value: WorkspaceMode): String = value.name

    @TypeConverter
    fun toWorkspaceMode(value: String): WorkspaceMode =
        enumValueOfOrDefault(value, WorkspaceMode.COMMERCIAL)

    @TypeConverter
    fun fromCostingMethod(value: CostingMethod): String = value.name

    @TypeConverter
    fun toCostingMethod(value: String): CostingMethod =
        enumValueOfOrDefault(value, CostingMethod.WEIGHTED_AVG)

    @TypeConverter
    fun fromLedgerType(value: LedgerType): String = value.name

    @TypeConverter
    fun toLedgerType(value: String): LedgerType =
        enumValueOfOrDefault(value, LedgerType.AUDIT_ADJUSTMENT)

    @TypeConverter
    fun fromPartyType(value: PartyType): String = value.name

    @TypeConverter
    fun toPartyType(value: String): PartyType =
        enumValueOfOrDefault(value, PartyType.BOTH)

    @TypeConverter
    fun fromOrderStatus(value: OrderStatus): String = value.name

    @TypeConverter
    fun toOrderStatus(value: String): OrderStatus =
        enumValueOfOrDefault(value, OrderStatus.PENDING)

    @TypeConverter
    fun fromApprovalStatus(value: ApprovalStatus): String = value.name

    @TypeConverter
    fun toApprovalStatus(value: String): ApprovalStatus =
        enumValueOfOrDefault(value, ApprovalStatus.PENDING)

    @TypeConverter
    fun fromPaymentMode(value: PaymentMode): String = value.name

    @TypeConverter
    fun toPaymentMode(value: String): PaymentMode =
        enumValueOfOrDefault(value, PaymentMode.CASH)

    @TypeConverter
    fun fromMrStatus(value: MrStatus): String = value.name

    @TypeConverter
    fun toMrStatus(value: String): MrStatus =
        enumValueOfOrDefault(value, MrStatus.DRAFT)

    @TypeConverter
    fun fromMrPriority(value: MrPriority): String = value.name

    @TypeConverter
    fun toMrPriority(value: String): MrPriority =
        enumValueOfOrDefault(value, MrPriority.NORMAL)

    private inline fun <reified T : Enum<T>> enumValueOfOrDefault(name: String, default: T): T =
        try {
            enumValueOf<T>(name)
        } catch (_: IllegalArgumentException) {
            default
        }
}
