package com.example.financeapp.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "group_transactions",
    indices = [
        Index("transactionDate"),
        Index("relatedClientId"),
        Index("relatedLoanId")
    ]
)
data class GroupTransaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,                 // See GroupTxType enum below
    val amount: Double,               // Always positive decimal
    val channel: String,              // "CASH" or "BANK"
    val description: String,
    val relatedClientId: Long? = null,
    val relatedLoanId: Long? = null,
    val relatedSavingsAccountId: Long? = null,
    val recordedByUserId: Long,
    val transactionDate: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    // --- Sync fields (Phase 1, issue #67) ---
    @ColumnInfo(name = "public_id") val publicId: String? = null,
    @ColumnInfo(name = "local_temp_id") val localTempId: String? = null,
    @ColumnInfo(name = "synced") val synced: Boolean = false,
    @ColumnInfo(name = "client_updated_at") val clientUpdatedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "lock_version") val lockVersion: Int = 0
)

enum class GroupTxType {
    SAVINGS_DEPOSIT,      // Inflow (+)
    SAVINGS_WITHDRAWAL,   // Outflow (-)
    LOAN_DISBURSEMENT,    // Outflow (-)
    LOAN_REPAYMENT,       // Inflow (+) (splits into principal + interest)
    INTEREST_INCOME,      // Income earned from bank deposit or penalties
    EXPENSE,              // Outflow: stationery, refreshments, audit fees
    BANK_DEPOSIT,         // Transfer: Cash -> Bank (Net 0)
    BANK_WITHDRAWAL       // Transfer: Bank -> Cash (Net 0)
}

val GroupTxType.displayName: String
    get() = when (this) {
        GroupTxType.SAVINGS_DEPOSIT -> "Savings Deposit"
        GroupTxType.SAVINGS_WITHDRAWAL -> "Savings Withdrawal"
        GroupTxType.LOAN_DISBURSEMENT -> "Loan Disbursement"
        GroupTxType.LOAN_REPAYMENT -> "Loan Repayment"
        GroupTxType.INTEREST_INCOME -> "Interest Income"
        GroupTxType.EXPENSE -> "Expense"
        GroupTxType.BANK_DEPOSIT -> "Cash → Bank Transfer"
        GroupTxType.BANK_WITHDRAWAL -> "Bank → Cash Transfer"
    }
