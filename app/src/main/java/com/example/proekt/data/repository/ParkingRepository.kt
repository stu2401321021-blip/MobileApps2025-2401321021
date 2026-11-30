package com.example.proekt.data.repository

import com.example.proekt.data.db.ParkingDatabaseHelper
import com.example.proekt.data.model.ScanLog
import com.example.proekt.data.model.Subscription
import com.example.proekt.data.model.SubscriptionStatus
import com.example.proekt.data.model.UserAccount
import com.example.proekt.data.model.UserProfile
import com.example.proekt.data.model.UserRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ParkingStats(
    val totalSubscriptions: Int,
    val activeSubscriptions: Int,
    val expiredSubscriptions: Int,
    val totalRevenue: Double
)

data class QrVerificationResult(
    val isValid: Boolean,
    val status: String,
    val message: String,
    val subscription: Subscription?
)

sealed class LoginResult {
    data class Success(val user: UserAccount) : LoginResult()
    data class Error(val message: String) : LoginResult()
}

sealed class RegisterResult {
    data class Success(val userId: Long) : RegisterResult()
    data class Error(val message: String) : RegisterResult()
}

interface ParkingRepository {
    // Auth
    suspend fun login(email: String, password: String): LoginResult
    suspend fun register(email: String, password: String, fullName: String, phone: String): RegisterResult
    suspend fun getUserById(id: Long): UserAccount?
    suspend fun updateUser(user: UserAccount): Boolean
    suspend fun getAllUsers(): List<UserAccount>
    suspend fun setUserRole(userId: Long, role: UserRole): Boolean

    // Subscriptions
    suspend fun getAllSubscriptions(): List<Subscription>
    suspend fun getSubscriptionsByOwner(ownerId: Long): List<Subscription>
    suspend fun searchSubscriptions(query: String, ownerId: Long? = null): List<Subscription>
    suspend fun getSubscriptionById(id: Long): Subscription?
    suspend fun getSubscriptionByPlate(plate: String): Subscription?
    suspend fun addSubscription(subscription: Subscription): Long
    suspend fun updateSubscription(subscription: Subscription): Boolean
    suspend fun deleteSubscription(id: Long): Boolean

    // Profile (legacy)
    suspend fun getProfile(): UserProfile
    suspend fun saveProfile(profile: UserProfile): Boolean

    // QR & Logs
    suspend fun verifyAndLogQr(payload: String, scanType: String = "Вход"): QrVerificationResult
    suspend fun getRecentScanLogs(): List<ScanLog>
    suspend fun getStats(): ParkingStats
    suspend fun resetToDemoData()
}

class ParkingRepositoryImpl(
    private val dbHelper: ParkingDatabaseHelper
) : ParkingRepository {

    // ── Auth ────────────────────────────────────────

    override suspend fun login(email: String, password: String): LoginResult = withContext(Dispatchers.IO) {
        if (email.isBlank() || password.isBlank())
            return@withContext LoginResult.Error("Въведете имейл и парола.")
        val user = dbHelper.login(email.trim().lowercase(), password)
        if (user != null) LoginResult.Success(user)
        else LoginResult.Error("Невалиден имейл или парола.")
    }

    override suspend fun register(email: String, password: String, fullName: String, phone: String): RegisterResult = withContext(Dispatchers.IO) {
        if (email.isBlank() || password.length < 6)
            return@withContext RegisterResult.Error("Паролата трябва да е минимум 6 символа.")
        if (fullName.isBlank())
            return@withContext RegisterResult.Error("Въведете вашето пълно ime.")
        val id = dbHelper.registerUser(email, password, fullName, phone)
        if (id > 0) RegisterResult.Success(id)
        else RegisterResult.Error("Имейл адресът вече е регистриран.")
    }

    override suspend fun getUserById(id: Long): UserAccount? = withContext(Dispatchers.IO) {
        dbHelper.getUserById(id)
    }

    override suspend fun updateUser(user: UserAccount): Boolean = withContext(Dispatchers.IO) {
        dbHelper.updateUser(user)
    }

    override suspend fun getAllUsers(): List<UserAccount> = withContext(Dispatchers.IO) {
        dbHelper.getAllUsers()
    }

    override suspend fun setUserRole(userId: Long, role: UserRole): Boolean = withContext(Dispatchers.IO) {
        dbHelper.setUserRole(userId, role)
    }

    // ── Subscriptions ───────────────────────────────

    override suspend fun getAllSubscriptions(): List<Subscription> = withContext(Dispatchers.IO) {
        dbHelper.getAllSubscriptions()
    }

    override suspend fun getSubscriptionsByOwner(ownerId: Long): List<Subscription> = withContext(Dispatchers.IO) {
        dbHelper.getSubscriptionsByOwner(ownerId)
    }

    override suspend fun searchSubscriptions(query: String, ownerId: Long?): List<Subscription> = withContext(Dispatchers.IO) {
        val base = if (query.isBlank()) {
            if (ownerId != null) dbHelper.getSubscriptionsByOwner(ownerId)
            else dbHelper.getAllSubscriptions()
        } else {
            dbHelper.searchSubscriptions(query)
        }
        if (ownerId != null) base.filter { it.ownerUserId == ownerId } else base
    }

    override suspend fun getSubscriptionById(id: Long): Subscription? = withContext(Dispatchers.IO) {
        dbHelper.getSubscriptionById(id)
    }

    override suspend fun getSubscriptionByPlate(plate: String): Subscription? = withContext(Dispatchers.IO) {
        dbHelper.getSubscriptionByPlate(plate)
    }

    override suspend fun addSubscription(subscription: Subscription): Long = withContext(Dispatchers.IO) {
        dbHelper.insertSubscription(subscription)
    }

    override suspend fun updateSubscription(subscription: Subscription): Boolean = withContext(Dispatchers.IO) {
        dbHelper.updateSubscription(subscription)
    }

    override suspend fun deleteSubscription(id: Long): Boolean = withContext(Dispatchers.IO) {
        dbHelper.deleteSubscription(id)
    }

    // ── Profile ─────────────────────────────────────

    override suspend fun getProfile(): UserProfile = withContext(Dispatchers.IO) {
        dbHelper.getProfile()
    }

    override suspend fun saveProfile(profile: UserProfile): Boolean = withContext(Dispatchers.IO) {
        dbHelper.saveProfile(profile)
    }

    // ── QR Verification ─────────────────────────────

    override suspend fun verifyAndLogQr(payload: String, scanType: String): QrVerificationResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val trimmed = payload.trim()
        var sub: Subscription? = null

        if (trimmed.startsWith("PARK-PASS|")) {
            trimmed.split("|").forEach { p ->
                if (p.startsWith("ID:")) {
                    p.removePrefix("ID:").toLongOrNull()?.let { sub = dbHelper.getSubscriptionById(it) }
                }
                if (sub == null && p.startsWith("PLATE:")) {
                    sub = dbHelper.getSubscriptionByPlate(p.removePrefix("PLATE:"))
                }
            }
        } else {
            sub = dbHelper.getSubscriptionByPlate(trimmed)
                ?: dbHelper.getAllSubscriptions().find { it.qrPayload.equals(trimmed, true) }
        }

        if (sub == null) {
            dbHelper.insertScanLog(ScanLog(
                subscriptionId = null, plateNumber = trimmed.take(15), scanType = scanType,
                timestampEpochMs = now, resultStatus = "Неразпознат",
                details = "QR не съответства на съществуващ абонамент"
            ))
            return@withContext QrVerificationResult(false, "НЕВАЛИДЕН", "Няма намерен абонамент. Бариерата остава затворена.", null)
        }

        if (now > sub!!.endDateEpochMs || sub!!.status == SubscriptionStatus.EXPIRED) {
            dbHelper.insertScanLog(ScanLog(
                subscriptionId = sub!!.id, plateNumber = sub!!.vehiclePlate, scanType = scanType,
                timestampEpochMs = now, resultStatus = "Изтекъл", details = "Абонаментът е изтекъл"
            ))
            return@withContext QrVerificationResult(false, "ИЗТЕКЪЛ",
                "Абонаментът за ${sub!!.vehiclePlate} (${sub!!.clientName}) е изтекъл! Достъпът е отказан.", sub)
        }

        dbHelper.insertScanLog(ScanLog(
            subscriptionId = sub!!.id, plateNumber = sub!!.vehiclePlate, scanType = scanType,
            timestampEpochMs = now, resultStatus = "Успешен",
            details = "Място: ${sub!!.spotNumber.ifBlank { "Свободно" }}, Зона: ${sub!!.zone.displayName}"
        ))
        QrVerificationResult(true, "УСПЕШЕН",
            "Валиден абонамент! Бариерата се отваря за ${sub!!.vehiclePlate} (${sub!!.clientName}). Зона: ${sub!!.zone.displayName}.", sub)
    }

    override suspend fun getRecentScanLogs(): List<ScanLog> = withContext(Dispatchers.IO) {
        dbHelper.getRecentScanLogs(20)
    }

    override suspend fun getStats(): ParkingStats = withContext(Dispatchers.IO) {
        val all = dbHelper.getAllSubscriptions()
        val now = System.currentTimeMillis()
        ParkingStats(
            totalSubscriptions = all.size,
            activeSubscriptions = all.count { it.status == SubscriptionStatus.ACTIVE && now in it.startDateEpochMs..it.endDateEpochMs },
            expiredSubscriptions = all.count { it.status == SubscriptionStatus.EXPIRED || now > it.endDateEpochMs },
            totalRevenue = all.sumOf { it.price }
        )
    }

    override suspend fun resetToDemoData() = withContext(Dispatchers.IO) {
        dbHelper.resetToDemoData()
    }
}
