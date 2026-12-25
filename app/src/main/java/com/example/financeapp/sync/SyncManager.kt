package com.example.financeapp.sync

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import com.example.financeapp.database.AppDatabase
import com.example.financeapp.database.dao.AppSettingsDao
import com.example.financeapp.database.dao.ClientDao
import com.example.financeapp.database.dao.LoanDao
import com.example.financeapp.database.dao.SavingsDao
import com.example.financeapp.database.dao.SyncOutboxDao
import com.example.financeapp.database.entities.Client
import com.example.financeapp.database.entities.Loan
import com.example.financeapp.database.entities.SavingsAccount
import com.example.financeapp.database.entities.SyncOutboxEntry
import com.example.financeapp.network.ApiEnvelope
import com.example.financeapp.network.ApiModule
import com.example.financeapp.network.ApiService
import com.example.financeapp.network.SyncDownloadResponse
import com.example.financeapp.network.SyncUploadResponse
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import retrofit2.Response

sealed interface ConflictResolution {
    object Discard : ConflictResolution
    object Save : ConflictResolution
    object Merge : ConflictResolution
}

data class ConflictContext(
    val recordType: String,
    val localTempId: String?,
    val publicId: String?,
    val localPayload: String,
    val serverPayload: String?,
)

sealed interface ConflictEvent {
    data class ConflictDetected(val context: ConflictContext) : ConflictEvent
    object SyncCompleted : ConflictEvent
    data class SyncError(val message: String) : ConflictEvent
    data class SyncStatus(val message: String) : ConflictEvent
}

class SyncManager(
    private val application: Application,
    private val db: AppDatabase,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    @Volatile
    private var apiService: ApiService? = null
    private val service: ApiService
        get() = apiService ?: ApiModule.service.also { apiService = it }
    private val _conflictEvent = MutableSharedFlow<ConflictEvent>(replay = 0, extraBufferCapacity = 8)
    val conflictEvent: SharedFlow<ConflictEvent> = _conflictEvent.asSharedFlow()
    @Volatile
    var currentConflict: ConflictContext? = null
        private set
    @Volatile
    private var conflictDeferred: CompletableDeferred<ConflictResolution>? = null

    suspend fun sync() = withContext(ioDispatcher) {
        emitStatus("Checking network…")
        if (!isNetworkAvailable()) {
            emitError("No network connection. Sync requires internet.")
            return@withContext
        }
        emitStatus("Reading last sync timestamp…")
        val lastSyncedAt: Long? = db.appSettingsDao().getLastSyncedAt()
        val since: String? = lastSyncedAt?.toString()
        emitStatus("Uploading pending changes…")
        uploadPendingChanges()
        emitStatus("Downloading delta…")
        val downloadResponse: Response<ApiEnvelope<SyncDownloadResponse>> = try {
            service.downloadSync(since)
        } catch (e: IOException) {
            emitError("Network error downloading delta: ${e.message}")
            return@withContext
        }
        if (downloadResponse.isSuccessful) {
            val changes = downloadResponse.body()?.data?.changes ?: emptyList()
            emitStatus("Applying delta (${changes.size})…")
            applyDeltaToRoom(changes)
            val serverTime = downloadResponse.body()?.data?.last_synced_at
            val newLastSyncedAt = parseEpochMs(serverTime)
            db.appSettingsDao().setLastSyncedAt(newLastSyncedAt)
            emitStatus("Sync complete.")
            _conflictEvent.tryEmit(ConflictEvent.SyncCompleted)
        } else {
            val code = downloadResponse.code()
            if (code == 409) {
                emitStatus("Download conflict (HTTP 409) — conflict dialog emitted.")
                _conflictEvent.tryEmit(ConflictEvent.ConflictDetected(
                    ConflictContext(
                        recordType = "download",
                        localTempId = null,
                        publicId = null,
                        localPayload = "",
                        serverPayload = "Download conflict - server data changed",
                    )
                ))
            } else {
                emitError("Download failed: HTTP $code")
            }
        }
    }

    suspend fun resolveConflict(resolution: ConflictResolution) {
        val deferred = conflictDeferred ?: return
        conflictDeferred = null
        currentConflict = null
        deferred.complete(resolution)
    }

    private suspend fun uploadPendingChanges() {
        val outboxDao: SyncOutboxDao = db.syncOutboxDao()
        val entries = outboxDao.getUnsyncedChanges().first()
        if (entries.isEmpty()) {
            emitStatus("Nothing pending to upload.")
            return
        }
        emitStatus("Uploading ${entries.size} pending change(s)…")
        for (entry in entries) {
            val response: Response<ApiEnvelope<SyncUploadResponse>> = try {
                service.uploadSync(listOf(toJsonElement(entry.payload)))
            } catch (e: IOException) {
                emitError("Network error uploading ${entry.recordType}: ${e.message}")
                outboxDao.incrementAttempts(entry.id)
                return
            }
            if (response.isSuccessful) {
                finalizeUploadedEntry(outboxDao, entry, response.body()?.data?.mappings)
                emitStatus("Uploaded ${entry.recordType} (${entry.localTempId}).")
            } else {
                val code = response.code()
                if (code == 409) {
                    val serverPayload = response.errorBody()?.string()
                    currentConflict = ConflictContext(
                        recordType = entry.recordType,
                        localTempId = entry.localTempId,
                        publicId = entry.publicId,
                        localPayload = entry.payload,
                        serverPayload = serverPayload,
                    )
                    emitStatus("Conflict detected on ${entry.recordType} — awaiting your choice…")
                    _conflictEvent.tryEmit(ConflictEvent.ConflictDetected(currentConflict!!))
                    val deferred = CompletableDeferred<ConflictResolution>()
                    conflictDeferred = deferred
                    val resolution = deferred.await()
                    if (resolution == ConflictResolution.Discard) {
                        emitStatus("Discarded local changes; server version kept.")
                        outboxDao.markSynced(entry.localTempId ?: "", entry.publicId ?: "")
                        outboxDao.deleteEntry(entry.id)
                    } else if (resolution == ConflictResolution.Save) {
                        val forced = forcePayload(entry.payload)
                        val retry = try {
                            service.uploadSync(listOf(toJsonElement(forced)))
                        } catch (e: IOException) {
                            emitError("Network error re-uploading ${entry.recordType}: ${e.message}")
                            outboxDao.incrementAttempts(entry.id)
                            return
                        }
                        if (retry.isSuccessful) {
                            finalizeUploadedEntry(outboxDao, entry, retry.body()?.data?.mappings)
                            emitStatus("Saved (force overwrite) ${entry.recordType}.")
                        } else {
                            val retryCode = retry.code()
                            emitError("Force overwrite failed: HTTP $retryCode")
                            outboxDao.incrementAttempts(entry.id)
                            return
                        }
                    } else {
                        emitStatus("Merge deferred; ${entry.recordType} left pending.")
                    }
                } else {
                    emitError("Upload failed for ${entry.recordType}: HTTP $code")
                    outboxDao.incrementAttempts(entry.id)
                    return
                }
            }
        }
    }

    private suspend fun finalizeUploadedEntry(outboxDao: SyncOutboxDao, entry: SyncOutboxEntry, mappings: Map<String, String>?) {
        val publicId = entry.localTempId?.let { mappings?.get(it) } ?: entry.publicId
        if (publicId != null) outboxDao.markSynced(entry.localTempId ?: "", publicId)
        outboxDao.deleteEntry(entry.id)
    }

    private suspend fun applyDeltaToRoom(changes: List<JsonElement>) {
        if (changes.isEmpty()) return
        val clientDao = db.clientDao()
        val loanDao = db.loanDao()
        val savingsDao = db.savingsDao()

        changes.forEach { change ->
            val obj = change.asJsonObject
            val recordType = obj.get("record_type").asString
            val op = obj.get("op").asString
            val publicId = obj.get("public_id").asString

            when (recordType) {
                "member" -> {
                    when (op) {
                        "delete" -> {
                            clientDao.getAllClients().first()
                                .firstOrNull { it.publicId == publicId }
                                ?.let { clientDao.updateClient(it.copy(deletedAt = System.currentTimeMillis())) }
                        }
                        else -> {
                            clientDao.insertClient(
                                Client(
                                    clientId = 0,
                                    name = obj.get("name").asString,
                                    phoneNumber = obj.get("phone_number").asString,
                                    address = obj.get("address").asString,
                                    createdAt = obj.get("created_at").asLong,
                                    publicId = publicId,
                                    synced = true,
                                    lockVersion = obj.get("lock_version").asInt
                                )
                            )
                        }
                    }
                }
                "loan" -> {
                    when (op) {
                        "delete" -> {
                            loanDao.getAllLoans().first()
                                .firstOrNull { it.publicId == publicId }
                                ?.let { loanDao.updateLoan(it.copy(deletedAt = System.currentTimeMillis())) }
                        }
                        else -> {
                            loanDao.insertLoan(
                                Loan(
                                    clientId = obj.get("member_id").asLong,
                                    amount = obj.get("amount").asDouble,
                                    interestRate = obj.get("interest_rate").asDouble,
                                    tenureMonths = obj.get("tenure_months").asInt,
                                    outstandingBalance = obj.get("outstanding_balance").asDouble,
                                    status = obj.get("status").asString,
                                    loanDate = obj.get("loan_date").asLong,
                                    createdAt = obj.get("created_at").asLong,
                                    publicId = publicId,
                                    synced = true,
                                    lockVersion = obj.get("lock_version").asInt
                                )
                            )
                        }
                    }
                }
                "savings_account" -> {
                    when (op) {
                        "delete" -> {
                            savingsDao.getAllSavingsAccounts().first()
                                .firstOrNull { it.publicId == publicId }
                                ?.let { savingsDao.updateAccount(it.copy(deletedAt = System.currentTimeMillis())) }
                        }
                        else -> {
                            savingsDao.insertAccount(
                                SavingsAccount(
                                    clientId = obj.get("member_id").asLong,
                                    accountNumber = obj.get("account_number").asString,
                                    balance = obj.get("balance").asDouble,
                                    createdAt = obj.get("created_at").asLong,
                                    publicId = publicId,
                                    synced = true,
                                    lockVersion = obj.get("lock_version").asInt
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun emitStatus(message: String) { _conflictEvent.tryEmit(ConflictEvent.SyncStatus(message)) }
    private suspend fun emitError(message: String) { _conflictEvent.tryEmit(ConflictEvent.SyncError(message)) }

    private suspend fun isNetworkAvailable(): Boolean = withContext(Dispatchers.IO) {
        val cm = application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return@withContext false
        val network = cm.activeNetwork
        network != null && cm.getNetworkCapabilities(network) != null
    }
    private fun toJsonElement(json: String): JsonElement = JsonParser.parseString(json)
    private fun forcePayload(json: String): String {
        val obj = JsonParser.parseString(json) as? JsonObject ?: return json
        obj.addProperty("force", true)
        return obj.toString()
    }
    private fun parseEpochMs(iso8601: String?): Long {
        if (iso8601.isNullOrBlank()) return System.currentTimeMillis()
        return try { java.time.Instant.parse(iso8601).toEpochMilli() } catch (e: Exception) { System.currentTimeMillis() }
    }
}
