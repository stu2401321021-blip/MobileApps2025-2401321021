package com.example.proekt.data.db

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.proekt.data.model.ParkingZone
import com.example.proekt.data.model.ScanLog
import com.example.proekt.data.model.Subscription
import com.example.proekt.data.model.SubscriptionStatus
import com.example.proekt.data.model.SubscriptionType
import com.example.proekt.data.model.UserAccount
import com.example.proekt.data.model.UserProfile
import com.example.proekt.data.model.UserRole
import java.security.MessageDigest

class ParkingDatabaseHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "parking_manager.db"
        private const val DATABASE_VERSION = 2  // Upgraded to v2

        // ── Subscriptions ──────────────────────────────
        const val TABLE_SUBSCRIPTIONS = "subscriptions"
        const val COL_SUB_ID = "id"
        const val COL_SUB_CLIENT_NAME = "client_name"
        const val COL_SUB_PHONE = "phone"
        const val COL_SUB_VEHICLE_PLATE = "vehicle_plate"
        const val COL_SUB_VEHICLE_MODEL = "vehicle_model"
        const val COL_SUB_SPOT_NUMBER = "spot_number"
        const val COL_SUB_ZONE = "zone"
        const val COL_SUB_TYPE = "type"
        const val COL_SUB_START_DATE = "start_date"
        const val COL_SUB_END_DATE = "end_date"
        const val COL_SUB_PRICE = "price"
        const val COL_SUB_IS_PAID = "is_paid"           // NEW
        const val COL_SUB_STATUS = "status"
        const val COL_SUB_QR_PAYLOAD = "qr_payload"
        const val COL_SUB_NOTES = "notes"
        const val COL_SUB_OWNER_USER_ID = "owner_user_id" // NEW

        // ── Profiles (legacy single-profile) ───────────
        const val TABLE_PROFILES = "profiles"
        const val COL_PROF_ID = "id"
        const val COL_PROF_NAME = "full_name"
        const val COL_PROF_PHONE = "phone"
        const val COL_PROF_EMAIL = "email"
        const val COL_PROF_PLATE = "default_plate"
        const val COL_PROF_MODEL = "default_model"

        // ── Users (accounts with login) ─────────────────
        const val TABLE_USERS = "users"
        const val COL_USER_ID = "id"
        const val COL_USER_EMAIL = "email"
        const val COL_USER_PASSWORD_HASH = "password_hash"
        const val COL_USER_FULL_NAME = "full_name"
        const val COL_USER_PHONE = "phone"
        const val COL_USER_PLATE = "default_plate"
        const val COL_USER_MODEL = "default_model"
        const val COL_USER_ROLE = "role"
        const val COL_USER_CREATED_AT = "created_at"

        // ── Scan Logs ──────────────────────────────────
        const val TABLE_SCAN_LOGS = "scan_logs"
        const val COL_LOG_ID = "id"
        const val COL_LOG_SUB_ID = "subscription_id"
        const val COL_LOG_PLATE = "plate_number"
        const val COL_LOG_TYPE = "scan_type"
        const val COL_LOG_TIMESTAMP = "timestamp"
        const val COL_LOG_STATUS = "result_status"
        const val COL_LOG_DETAILS = "details"

        fun hashPassword(raw: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val bytes = digest.digest(raw.toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }

    // ══════════════════════════════════════════════════
    // onCreate – create all tables fresh
    // ══════════════════════════════════════════════════
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE $TABLE_USERS (
                $COL_USER_ID            INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_USER_EMAIL         TEXT NOT NULL UNIQUE,
                $COL_USER_PASSWORD_HASH TEXT NOT NULL,
                $COL_USER_FULL_NAME     TEXT NOT NULL,
                $COL_USER_PHONE         TEXT,
                $COL_USER_PLATE         TEXT,
                $COL_USER_MODEL         TEXT,
                $COL_USER_ROLE          TEXT NOT NULL DEFAULT 'USER',
                $COL_USER_CREATED_AT    INTEGER NOT NULL
            );
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE $TABLE_SUBSCRIPTIONS (
                $COL_SUB_ID           INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_SUB_CLIENT_NAME  TEXT NOT NULL,
                $COL_SUB_PHONE        TEXT,
                $COL_SUB_VEHICLE_PLATE TEXT NOT NULL,
                $COL_SUB_VEHICLE_MODEL TEXT,
                $COL_SUB_SPOT_NUMBER  TEXT,
                $COL_SUB_ZONE         TEXT NOT NULL,
                $COL_SUB_TYPE         TEXT NOT NULL,
                $COL_SUB_START_DATE   INTEGER NOT NULL,
                $COL_SUB_END_DATE     INTEGER NOT NULL,
                $COL_SUB_PRICE        REAL NOT NULL,
                $COL_SUB_IS_PAID      INTEGER NOT NULL DEFAULT 0,
                $COL_SUB_STATUS       TEXT NOT NULL,
                $COL_SUB_QR_PAYLOAD   TEXT,
                $COL_SUB_NOTES        TEXT,
                $COL_SUB_OWNER_USER_ID INTEGER NOT NULL DEFAULT 0
            );
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE $TABLE_PROFILES (
                $COL_PROF_ID    INTEGER PRIMARY KEY,
                $COL_PROF_NAME  TEXT NOT NULL,
                $COL_PROF_PHONE TEXT,
                $COL_PROF_EMAIL TEXT,
                $COL_PROF_PLATE TEXT,
                $COL_PROF_MODEL TEXT
            );
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE $TABLE_SCAN_LOGS (
                $COL_LOG_ID        INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_LOG_SUB_ID    INTEGER,
                $COL_LOG_PLATE     TEXT NOT NULL,
                $COL_LOG_TYPE      TEXT NOT NULL,
                $COL_LOG_TIMESTAMP INTEGER NOT NULL,
                $COL_LOG_STATUS    TEXT NOT NULL,
                $COL_LOG_DETAILS   TEXT
            );
        """.trimIndent())

        db.execSQL("CREATE INDEX idx_sub_plate ON $TABLE_SUBSCRIPTIONS($COL_SUB_VEHICLE_PLATE);")
        db.execSQL("CREATE INDEX idx_sub_status ON $TABLE_SUBSCRIPTIONS($COL_SUB_STATUS);")
        db.execSQL("CREATE UNIQUE INDEX idx_user_email ON $TABLE_USERS($COL_USER_EMAIL);")

        seedInitialData(db)
    }

    // ══════════════════════════════════════════════════
    // onUpgrade – migrate from v1 → v2
    // ══════════════════════════════════════════════════
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            // Create users table
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS $TABLE_USERS (
                    $COL_USER_ID            INTEGER PRIMARY KEY AUTOINCREMENT,
                    $COL_USER_EMAIL         TEXT NOT NULL UNIQUE,
                    $COL_USER_PASSWORD_HASH TEXT NOT NULL,
                    $COL_USER_FULL_NAME     TEXT NOT NULL,
                    $COL_USER_PHONE         TEXT,
                    $COL_USER_PLATE         TEXT,
                    $COL_USER_MODEL         TEXT,
                    $COL_USER_ROLE          TEXT NOT NULL DEFAULT 'USER',
                    $COL_USER_CREATED_AT    INTEGER NOT NULL
                );
            """.trimIndent())
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_user_email ON $TABLE_USERS($COL_USER_EMAIL);")

            // Add new columns to subscriptions
            try { db.execSQL("ALTER TABLE $TABLE_SUBSCRIPTIONS ADD COLUMN $COL_SUB_IS_PAID INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE $TABLE_SUBSCRIPTIONS ADD COLUMN $COL_SUB_OWNER_USER_ID INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}

            // Seed default admin and user accounts
            seedUsers(db)
        }
    }

    // ══════════════════════════════════════════════════
    // Seed
    // ══════════════════════════════════════════════════
    private fun seedInitialData(db: SQLiteDatabase) {
        seedUsers(db)

        // Profile row (legacy)
        db.insert(TABLE_PROFILES, null, ContentValues().apply {
            put(COL_PROF_ID, 1)
            put(COL_PROF_NAME, "Иван Иванов")
            put(COL_PROF_PHONE, "+359 888 123 456")
            put(COL_PROF_EMAIL, "ivan@smartpark.bg")
            put(COL_PROF_PLATE, "PB 1234 AB")
            put(COL_PROF_MODEL, "Audi A4 (Черен)")
        })

        val now = System.currentTimeMillis()
        val day = 24L * 3600 * 1000

        db.insert(TABLE_SUBSCRIPTIONS, null, ContentValues().apply {
            put(COL_SUB_CLIENT_NAME, "Иван Иванов")
            put(COL_SUB_PHONE, "+359 888 123 456")
            put(COL_SUB_VEHICLE_PLATE, "PB 1234 AB")
            put(COL_SUB_VEHICLE_MODEL, "Audi A4 (Черен)")
            put(COL_SUB_SPOT_NUMBER, "A-12")
            put(COL_SUB_ZONE, ParkingZone.ZONE_A.name)
            put(COL_SUB_TYPE, SubscriptionType.MONTHLY.name)
            put(COL_SUB_START_DATE, now - 5 * day)
            put(COL_SUB_END_DATE, now + 25 * day)
            put(COL_SUB_PRICE, 220.0)
            put(COL_SUB_IS_PAID, 1)
            put(COL_SUB_STATUS, SubscriptionStatus.ACTIVE.name)
            put(COL_SUB_QR_PAYLOAD, "PARK-PASS|ID:1|PLATE:PB 1234 AB|ZONE:ZONE_A|EXPIRES:${now + 25 * day}")
            put(COL_SUB_NOTES, "Централен вход, запазено място до асансьора")
            put(COL_SUB_OWNER_USER_ID, 2L)
        })

        db.insert(TABLE_SUBSCRIPTIONS, null, ContentValues().apply {
            put(COL_SUB_CLIENT_NAME, "Мария Петрова")
            put(COL_SUB_PHONE, "+359 899 987 654")
            put(COL_SUB_VEHICLE_PLATE, "CA 5678 TX")
            put(COL_SUB_VEHICLE_MODEL, "BMW X5 (Бял)")
            put(COL_SUB_SPOT_NUMBER, "VIP-01")
            put(COL_SUB_ZONE, ParkingZone.VIP.name)
            put(COL_SUB_TYPE, SubscriptionType.YEARLY.name)
            put(COL_SUB_START_DATE, now - 30 * day)
            put(COL_SUB_END_DATE, now + 335 * day)
            put(COL_SUB_PRICE, 2100.0)
            put(COL_SUB_IS_PAID, 1)
            put(COL_SUB_STATUS, SubscriptionStatus.ACTIVE.name)
            put(COL_SUB_QR_PAYLOAD, "PARK-PASS|ID:2|PLATE:CA 5678 TX|ZONE:VIP|EXPIRES:${now + 335 * day}")
            put(COL_SUB_NOTES, "Денонощен персонален охраняем достъп")
            put(COL_SUB_OWNER_USER_ID, 2L)
        })

        db.insert(TABLE_SUBSCRIPTIONS, null, ContentValues().apply {
            put(COL_SUB_CLIENT_NAME, "Георги Димитров")
            put(COL_SUB_PHONE, "+359 878 555 444")
            put(COL_SUB_VEHICLE_PLATE, "B 4321 CH")
            put(COL_SUB_VEHICLE_MODEL, "VW Golf 7 (Сребрист)")
            put(COL_SUB_SPOT_NUMBER, "B-08")
            put(COL_SUB_ZONE, ParkingZone.ZONE_B.name)
            put(COL_SUB_TYPE, SubscriptionType.WEEKLY.name)
            put(COL_SUB_START_DATE, now - 14 * day)
            put(COL_SUB_END_DATE, now - 7 * day)
            put(COL_SUB_PRICE, 70.0)
            put(COL_SUB_IS_PAID, 0)
            put(COL_SUB_STATUS, SubscriptionStatus.EXPIRED.name)
            put(COL_SUB_QR_PAYLOAD, "PARK-PASS|ID:3|PLATE:B 4321 CH|ZONE:ZONE_B|EXPIRES:${now - 7 * day}")
            put(COL_SUB_NOTES, "Нужно е подновяване")
            put(COL_SUB_OWNER_USER_ID, 2L)
        })

        db.insert(TABLE_SCAN_LOGS, null, ContentValues().apply {
            put(COL_LOG_SUB_ID, 1)
            put(COL_LOG_PLATE, "PB 1234 AB")
            put(COL_LOG_TYPE, "Вход")
            put(COL_LOG_TIMESTAMP, now - 2 * 3600 * 1000)
            put(COL_LOG_STATUS, "Успешен")
            put(COL_LOG_DETAILS, "QR сканиране – бариерата се отвори автоматично")
        })
    }

    private fun seedUsers(db: SQLiteDatabase) {
        // Admin account
        db.insertWithOnConflict(TABLE_USERS, null, ContentValues().apply {
            put(COL_USER_EMAIL, "admin@smartpark.bg")
            put(COL_USER_PASSWORD_HASH, hashPassword("admin123"))
            put(COL_USER_FULL_NAME, "Администратор SmartPark")
            put(COL_USER_PHONE, "+359 888 000 000")
            put(COL_USER_PLATE, "")
            put(COL_USER_MODEL, "")
            put(COL_USER_ROLE, UserRole.ADMIN.name)
            put(COL_USER_CREATED_AT, System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_IGNORE)

        // Staff account
        db.insertWithOnConflict(TABLE_USERS, null, ContentValues().apply {
            put(COL_USER_EMAIL, "staff@smartpark.bg")
            put(COL_USER_PASSWORD_HASH, hashPassword("staff123"))
            put(COL_USER_FULL_NAME, "Служител Паркинг")
            put(COL_USER_PHONE, "+359 888 555 111")
            put(COL_USER_PLATE, "")
            put(COL_USER_MODEL, "")
            put(COL_USER_ROLE, UserRole.STAFF.name)
            put(COL_USER_CREATED_AT, System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_IGNORE)

        // Demo user
        db.insertWithOnConflict(TABLE_USERS, null, ContentValues().apply {
            put(COL_USER_EMAIL, "ivan@smartpark.bg")
            put(COL_USER_PASSWORD_HASH, hashPassword("ivan123"))
            put(COL_USER_FULL_NAME, "Иван Иванов")
            put(COL_USER_PHONE, "+359 888 123 456")
            put(COL_USER_PLATE, "PB 1234 AB")
            put(COL_USER_MODEL, "Audi A4 (Черен)")
            put(COL_USER_ROLE, UserRole.USER.name)
            put(COL_USER_CREATED_AT, System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_IGNORE)
    }

    // ══════════════════════════════════════════════════
    // USER ACCOUNT CRUD
    // ══════════════════════════════════════════════════

    fun login(email: String, password: String): UserAccount? {
        val hash = hashPassword(password)
        val db = readableDatabase
        val cursor = db.query(
            TABLE_USERS, null,
            "$COL_USER_EMAIL = ? AND $COL_USER_PASSWORD_HASH = ?",
            arrayOf(email.trim().lowercase(), hash),
            null, null, null
        )
        cursor.use { if (it.moveToFirst()) return cursorToUser(it) }
        return null
    }

    fun registerUser(email: String, password: String, fullName: String, phone: String): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COL_USER_EMAIL, email.trim().lowercase())
            put(COL_USER_PASSWORD_HASH, hashPassword(password))
            put(COL_USER_FULL_NAME, fullName.trim())
            put(COL_USER_PHONE, phone.trim())
            put(COL_USER_PLATE, "")
            put(COL_USER_MODEL, "")
            put(COL_USER_ROLE, UserRole.USER.name)
            put(COL_USER_CREATED_AT, System.currentTimeMillis())
        }
        return try {
            db.insertOrThrow(TABLE_USERS, null, values)
        } catch (e: Exception) {
            -1L  // email already exists
        }
    }

    fun getUserById(id: Long): UserAccount? {
        val db = readableDatabase
        val cursor = db.query(TABLE_USERS, null, "$COL_USER_ID = ?", arrayOf(id.toString()), null, null, null)
        cursor.use { if (it.moveToFirst()) return cursorToUser(it) }
        return null
    }

    fun updateUser(user: UserAccount): Boolean {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COL_USER_FULL_NAME, user.fullName)
            put(COL_USER_PHONE, user.phone)
            put(COL_USER_PLATE, user.defaultPlate.uppercase())
            put(COL_USER_MODEL, user.defaultVehicleModel)
        }
        return db.update(TABLE_USERS, values, "$COL_USER_ID = ?", arrayOf(user.id.toString())) > 0
    }

    fun getAllUsers(): List<UserAccount> {
        val list = mutableListOf<UserAccount>()
        val db = readableDatabase
        val cursor = db.query(TABLE_USERS, null, null, null, null, null, "$COL_USER_CREATED_AT ASC")
        cursor.use { while (it.moveToNext()) list.add(cursorToUser(it)) }
        return list
    }

    fun setUserRole(userId: Long, role: UserRole): Boolean {
        val db = writableDatabase
        val values = ContentValues().apply { put(COL_USER_ROLE, role.name) }
        return db.update(TABLE_USERS, values, "$COL_USER_ID = ?", arrayOf(userId.toString())) > 0
    }

    private fun cursorToUser(c: Cursor) = UserAccount(
        id = c.getLong(c.getColumnIndexOrThrow(COL_USER_ID)),
        email = c.getString(c.getColumnIndexOrThrow(COL_USER_EMAIL)),
        passwordHash = c.getString(c.getColumnIndexOrThrow(COL_USER_PASSWORD_HASH)),
        fullName = c.getString(c.getColumnIndexOrThrow(COL_USER_FULL_NAME)),
        phone = c.getString(c.getColumnIndexOrThrow(COL_USER_PHONE)) ?: "",
        defaultPlate = c.getString(c.getColumnIndexOrThrow(COL_USER_PLATE)) ?: "",
        defaultVehicleModel = c.getString(c.getColumnIndexOrThrow(COL_USER_MODEL)) ?: "",
        role = UserRole.fromString(c.getString(c.getColumnIndexOrThrow(COL_USER_ROLE))),
        createdAtEpochMs = c.getLong(c.getColumnIndexOrThrow(COL_USER_CREATED_AT))
    )

    // ══════════════════════════════════════════════════
    // SUBSCRIPTION CRUD
    // ══════════════════════════════════════════════════

    fun insertSubscription(sub: Subscription): Long {
        val db = writableDatabase
        val values = subToValues(sub)
        val newId = db.insert(TABLE_SUBSCRIPTIONS, null, values)
        if (sub.qrPayload.isBlank() && newId > 0) {
            val updatedPayload = "PARK-PASS|ID:$newId|PLATE:${sub.vehiclePlate.uppercase()}|ZONE:${sub.zone.name}|EXPIRES:${sub.endDateEpochMs}"
            db.update(TABLE_SUBSCRIPTIONS,
                ContentValues().apply { put(COL_SUB_QR_PAYLOAD, updatedPayload) },
                "$COL_SUB_ID = ?", arrayOf(newId.toString()))
        }
        return newId
    }

    fun getAllSubscriptions(): List<Subscription> = querySubscriptions(null, null)

    fun getSubscriptionsByOwner(ownerId: Long): List<Subscription> =
        querySubscriptions("$COL_SUB_OWNER_USER_ID = ?", arrayOf(ownerId.toString()))

    fun searchSubscriptions(query: String): List<Subscription> {
        val q = "%$query%"
        val db = readableDatabase
        val cursor = db.query(TABLE_SUBSCRIPTIONS, null,
            "$COL_SUB_VEHICLE_PLATE LIKE ? OR $COL_SUB_CLIENT_NAME LIKE ? OR $COL_SUB_SPOT_NUMBER LIKE ?",
            arrayOf(q, q, q), null, null, "$COL_SUB_ID DESC")
        return buildList { cursor.use { while (it.moveToNext()) add(cursorToSubscription(it)) } }
    }

    fun getSubscriptionById(id: Long): Subscription? {
        val list = querySubscriptions("$COL_SUB_ID = ?", arrayOf(id.toString()))
        return list.firstOrNull()
    }

    fun getSubscriptionByPlate(plate: String): Subscription? {
        val list = querySubscriptions("$COL_SUB_VEHICLE_PLATE = ?", arrayOf(plate.trim().uppercase()))
        return list.firstOrNull()
    }

    fun updateSubscription(sub: Subscription): Boolean {
        val db = writableDatabase
        return db.update(TABLE_SUBSCRIPTIONS, subToValues(sub), "$COL_SUB_ID = ?", arrayOf(sub.id.toString())) > 0
    }

    fun deleteSubscription(id: Long): Boolean {
        return writableDatabase.delete(TABLE_SUBSCRIPTIONS, "$COL_SUB_ID = ?", arrayOf(id.toString())) > 0
    }

    private fun querySubscriptions(where: String?, args: Array<String>?): List<Subscription> {
        val list = mutableListOf<Subscription>()
        val cursor = readableDatabase.query(TABLE_SUBSCRIPTIONS, null, where, args, null, null, "$COL_SUB_ID DESC")
        cursor.use { while (it.moveToNext()) list.add(cursorToSubscription(it)) }
        return list
    }

    private fun subToValues(sub: Subscription) = ContentValues().apply {
        put(COL_SUB_CLIENT_NAME, sub.clientName)
        put(COL_SUB_PHONE, sub.phone)
        put(COL_SUB_VEHICLE_PLATE, sub.vehiclePlate.trim().uppercase())
        put(COL_SUB_VEHICLE_MODEL, sub.vehicleModel)
        put(COL_SUB_SPOT_NUMBER, sub.spotNumber)
        put(COL_SUB_ZONE, sub.zone.name)
        put(COL_SUB_TYPE, sub.type.name)
        put(COL_SUB_START_DATE, sub.startDateEpochMs)
        put(COL_SUB_END_DATE, sub.endDateEpochMs)
        put(COL_SUB_PRICE, sub.price)
        put(COL_SUB_IS_PAID, if (sub.isPaid) 1 else 0)
        put(COL_SUB_STATUS, sub.status.name)
        put(COL_SUB_QR_PAYLOAD, sub.qrPayload.ifBlank { sub.generateDefaultQrPayload() })
        put(COL_SUB_NOTES, sub.notes)
        put(COL_SUB_OWNER_USER_ID, sub.ownerUserId)
    }

    private fun cursorToSubscription(c: Cursor): Subscription {
        val id = c.getLong(c.getColumnIndexOrThrow(COL_SUB_ID))
        val plate = c.getString(c.getColumnIndexOrThrow(COL_SUB_VEHICLE_PLATE))
        val zone = ParkingZone.fromString(c.getString(c.getColumnIndexOrThrow(COL_SUB_ZONE)))
        val type = SubscriptionType.fromString(c.getString(c.getColumnIndexOrThrow(COL_SUB_TYPE)))
        val endDate = c.getLong(c.getColumnIndexOrThrow(COL_SUB_END_DATE))
        var status = SubscriptionStatus.fromString(c.getString(c.getColumnIndexOrThrow(COL_SUB_STATUS)))
        if (status == SubscriptionStatus.ACTIVE && System.currentTimeMillis() > endDate) {
            status = SubscriptionStatus.EXPIRED
        }
        return Subscription(
            id = id,
            clientName = c.getString(c.getColumnIndexOrThrow(COL_SUB_CLIENT_NAME)),
            phone = c.getString(c.getColumnIndexOrThrow(COL_SUB_PHONE)) ?: "",
            vehiclePlate = plate,
            vehicleModel = c.getString(c.getColumnIndexOrThrow(COL_SUB_VEHICLE_MODEL)) ?: "",
            spotNumber = c.getString(c.getColumnIndexOrThrow(COL_SUB_SPOT_NUMBER)) ?: "",
            zone = zone,
            type = type,
            startDateEpochMs = c.getLong(c.getColumnIndexOrThrow(COL_SUB_START_DATE)),
            endDateEpochMs = endDate,
            price = c.getDouble(c.getColumnIndexOrThrow(COL_SUB_PRICE)),
            isPaid = c.getInt(c.getColumnIndexOrThrow(COL_SUB_IS_PAID)) == 1,
            status = status,
            qrPayload = c.getString(c.getColumnIndexOrThrow(COL_SUB_QR_PAYLOAD)) ?: "",
            notes = c.getString(c.getColumnIndexOrThrow(COL_SUB_NOTES)) ?: "",
            ownerUserId = c.getLong(c.getColumnIndexOrThrow(COL_SUB_OWNER_USER_ID))
        )
    }

    // ══════════════════════════════════════════════════
    // LEGACY PROFILE
    // ══════════════════════════════════════════════════

    fun getProfile(): UserProfile {
        val c = readableDatabase.query(TABLE_PROFILES, null, "$COL_PROF_ID = 1", null, null, null, null)
        c.use {
            if (it.moveToFirst()) return UserProfile(
                it.getLong(it.getColumnIndexOrThrow(COL_PROF_ID)),
                it.getString(it.getColumnIndexOrThrow(COL_PROF_NAME)),
                it.getString(it.getColumnIndexOrThrow(COL_PROF_PHONE)) ?: "",
                it.getString(it.getColumnIndexOrThrow(COL_PROF_EMAIL)) ?: "",
                it.getString(it.getColumnIndexOrThrow(COL_PROF_PLATE)) ?: "",
                it.getString(it.getColumnIndexOrThrow(COL_PROF_MODEL)) ?: ""
            )
        }
        return UserProfile(1, "Клиент", "", "", "", "")
    }

    fun saveProfile(profile: UserProfile): Boolean {
        val values = ContentValues().apply {
            put(COL_PROF_ID, 1)
            put(COL_PROF_NAME, profile.fullName)
            put(COL_PROF_PHONE, profile.phone)
            put(COL_PROF_EMAIL, profile.email)
            put(COL_PROF_PLATE, profile.defaultPlate.uppercase())
            put(COL_PROF_MODEL, profile.defaultVehicleModel)
        }
        return writableDatabase.insertWithOnConflict(TABLE_PROFILES, null, values, SQLiteDatabase.CONFLICT_REPLACE) > 0
    }

    // ══════════════════════════════════════════════════
    // SCAN LOGS
    // ══════════════════════════════════════════════════

    fun insertScanLog(log: ScanLog): Long {
        val values = ContentValues().apply {
            put(COL_LOG_SUB_ID, log.subscriptionId)
            put(COL_LOG_PLATE, log.plateNumber.uppercase())
            put(COL_LOG_TYPE, log.scanType)
            put(COL_LOG_TIMESTAMP, log.timestampEpochMs)
            put(COL_LOG_STATUS, log.resultStatus)
            put(COL_LOG_DETAILS, log.details)
        }
        return writableDatabase.insert(TABLE_SCAN_LOGS, null, values)
    }

    fun getRecentScanLogs(limit: Int = 20): List<ScanLog> {
        val list = mutableListOf<ScanLog>()
        val c = readableDatabase.query(TABLE_SCAN_LOGS, null, null, null, null, null, "$COL_LOG_TIMESTAMP DESC", limit.toString())
        c.use {
            while (it.moveToNext()) list.add(ScanLog(
                id = it.getLong(it.getColumnIndexOrThrow(COL_LOG_ID)),
                subscriptionId = if (it.isNull(it.getColumnIndexOrThrow(COL_LOG_SUB_ID))) null else it.getLong(it.getColumnIndexOrThrow(COL_LOG_SUB_ID)),
                plateNumber = it.getString(it.getColumnIndexOrThrow(COL_LOG_PLATE)),
                scanType = it.getString(it.getColumnIndexOrThrow(COL_LOG_TYPE)),
                timestampEpochMs = it.getLong(it.getColumnIndexOrThrow(COL_LOG_TIMESTAMP)),
                resultStatus = it.getString(it.getColumnIndexOrThrow(COL_LOG_STATUS)),
                details = it.getString(it.getColumnIndexOrThrow(COL_LOG_DETAILS)) ?: ""
            ))
        }
        return list
    }

    fun resetToDemoData() {
        val db = writableDatabase
        db.execSQL("DELETE FROM $TABLE_SUBSCRIPTIONS")
        db.execSQL("DELETE FROM $TABLE_PROFILES")
        db.execSQL("DELETE FROM $TABLE_SCAN_LOGS")
        seedInitialData(db)
    }
}
