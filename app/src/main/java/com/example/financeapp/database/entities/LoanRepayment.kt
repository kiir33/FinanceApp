package com.example.financeapp.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "loan_repayments",
    foreignKeys = [
        ForeignKey(
            entity = Loan::class,
            parentColumns = ["id"],
            childColumns = ["loanId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("loanId")]
)
data class LoanRepayment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val loanId: Long,
    val amount: Double,
    val principalPaid: Double,
    val interestPaid: Double,
    val timestamp: Long = System.currentTimeMillis(),
    // --- Sync fields (Phase 1, issue #67) ---
    @ColumnInfo(name = "public_id") val publicId: String? = null,
    @ColumnInfo(name = "local_temp_id") val localTempId: String? = null,
    @ColumnInfo(name = "synced") val synced: Boolean = false,
    @ColumnInfo(name = "client_updated_at") val clientUpdatedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "lock_version") val lockVersion: Int = 0
)
