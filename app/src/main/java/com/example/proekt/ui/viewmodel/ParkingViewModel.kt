package com.example.proekt.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.proekt.data.db.ParkingDatabaseHelper
import com.example.proekt.data.model.ParkingZone
import com.example.proekt.data.model.ScanLog
import com.example.proekt.data.model.Subscription
import com.example.proekt.data.model.SubscriptionStatus
import com.example.proekt.data.model.UserAccount
import com.example.proekt.data.model.UserProfile
import com.example.proekt.data.model.UserRole
import com.example.proekt.data.repository.LoginResult
import com.example.proekt.data.repository.ParkingRepository
import com.example.proekt.data.repository.ParkingRepositoryImpl
import com.example.proekt.data.repository.ParkingStats
import com.example.proekt.data.repository.QrVerificationResult
import com.example.proekt.data.repository.RegisterResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SubscriptionFilter(val title: String) {
    ALL("Всички"),
    ACTIVE("Активни"),
    EXPIRED("Изтекли"),
    PAID("Платени"),
    UNPAID("Неплатени"),
    ZONE_A("Зона А"),
    VIP("VIP")
}

class ParkingViewModel(
    application: Application,
    private val repository: ParkingRepository
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application,
        ParkingRepositoryImpl(ParkingDatabaseHelper(application))
    )

    // ── Auth state ──────────────────────────────────
    private val _loggedInUser = MutableStateFlow<UserAccount?>(null)
    val loggedInUser: StateFlow<UserAccount?> = _loggedInUser.asStateFlow()

    val isLoggedIn get() = _loggedInUser.value != null
    val isAdmin get() = _loggedInUser.value?.role == UserRole.ADMIN
    val isStaff get() = _loggedInUser.value?.role == UserRole.STAFF || isAdmin
    val isUser get() = _loggedInUser.value?.role == UserRole.USER

    private val _allUsersList = MutableStateFlow<List<UserAccount>>(emptyList())
    val allUsersList: StateFlow<List<UserAccount>> = _allUsersList.asStateFlow()

    private val prefs = application.getSharedPreferences("parking_session", android.content.Context.MODE_PRIVATE)

    init {
        val savedUserId = prefs.getLong("logged_in_user_id", -1L)
        if (savedUserId > 0L) {
            viewModelScope.launch {
                val user = repository.getUserById(savedUserId)
                if (user != null) {
                    _loggedInUser.value = user
                    loadAllData()
                }
            }
        }
    }

    // ── Subscriptions ───────────────────────────────
    private val _rawSubscriptions = MutableStateFlow<List<Subscription>>(emptyList())
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(SubscriptionFilter.ALL)
    val selectedFilter: StateFlow<SubscriptionFilter> = _selectedFilter.asStateFlow()

    val filteredSubscriptions: StateFlow<List<Subscription>> = combine(
        _rawSubscriptions, _searchQuery, _selectedFilter
    ) { subs, query, filter ->
        subs.filter { sub ->
            val matchesQuery = query.isBlank() ||
                    sub.vehiclePlate.contains(query, ignoreCase = true) ||
                    sub.clientName.contains(query, ignoreCase = true) ||
                    sub.spotNumber.contains(query, ignoreCase = true) ||
                    sub.vehicleModel.contains(query, ignoreCase = true)

            val matchesFilter = when (filter) {
                SubscriptionFilter.ALL -> true
                SubscriptionFilter.ACTIVE -> sub.isCurrentlyActive
                SubscriptionFilter.EXPIRED -> !sub.isCurrentlyActive || sub.status == SubscriptionStatus.EXPIRED
                SubscriptionFilter.PAID -> sub.isPaid
                SubscriptionFilter.UNPAID -> !sub.isPaid
                SubscriptionFilter.ZONE_A -> sub.zone == ParkingZone.ZONE_A
                SubscriptionFilter.VIP -> sub.zone == ParkingZone.VIP
            }

            matchesQuery && matchesFilter
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _userProfile = MutableStateFlow(UserProfile(1, "", "", "", "", ""))
    val userProfile: StateFlow<UserProfile> = _userProfile.asStateFlow()

    private val _stats = MutableStateFlow(ParkingStats(0, 0, 0, 0.0))
    val stats: StateFlow<ParkingStats> = _stats.asStateFlow()

    private val _recentLogs = MutableStateFlow<List<ScanLog>>(emptyList())
    val recentLogs: StateFlow<List<ScanLog>> = _recentLogs.asStateFlow()

    private val _selectedSubscription = MutableStateFlow<Subscription?>(null)
    val selectedSubscription: StateFlow<Subscription?> = _selectedSubscription.asStateFlow()

    private val _verificationResult = MutableStateFlow<QrVerificationResult?>(null)
    val verificationResult: StateFlow<QrVerificationResult?> = _verificationResult.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    // ══════════════════════════════════════════════════
    // AUTH
    // ══════════════════════════════════════════════════

    fun login(email: String, password: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            when (val result = repository.login(email, password)) {
                is LoginResult.Success -> {
                    _loggedInUser.value = result.user
                    prefs.edit().putLong("logged_in_user_id", result.user.id).apply()
                    loadAllData()
                    onResult(true, "Добре дошли, ${result.user.fullName}!")
                }
                is LoginResult.Error -> onResult(false, result.message)
            }
            _isLoading.value = false
        }
    }

    fun register(email: String, password: String, fullName: String, phone: String,
                 onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            when (val result = repository.register(email, password, fullName, phone)) {
                is RegisterResult.Success -> {
                    login(email, password) { ok, msg -> onResult(ok, if (ok) "Регистрацията е успешна!" else msg) }
                }
                is RegisterResult.Error -> {
                    onResult(false, result.message)
                    _isLoading.value = false
                }
            }
        }
    }

    fun logout() {
        prefs.edit().remove("logged_in_user_id").apply()
        _loggedInUser.value = null
        _rawSubscriptions.value = emptyList()
        _selectedSubscription.value = null
        _verificationResult.value = null
        _searchQuery.value = ""
        _selectedFilter.value = SubscriptionFilter.ALL
    }

    fun loadAllData() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val user = _loggedInUser.value
                val subs = if (user != null && !isAdmin && !isStaff) {
                    repository.getSubscriptionsByOwner(user.id)
                } else {
                    repository.getAllSubscriptions()
                }
                _rawSubscriptions.value = subs
                _userProfile.value = repository.getProfile()
                _stats.value = repository.getStats()
                _recentLogs.value = repository.getRecentScanLogs()

                if (_selectedSubscription.value == null && subs.isNotEmpty()) {
                    _selectedSubscription.value = subs.firstOrNull { it.isCurrentlyActive } ?: subs.first()
                }

                if (isAdmin) {
                    _allUsersList.value = repository.getAllUsers()
                }
            } catch (e: Exception) {
                _userMessage.value = "Грешка при зареждане: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun togglePaymentStatus(sub: Subscription) {
        viewModelScope.launch {
            val updated = sub.copy(isPaid = !sub.isPaid)
            val ok = repository.updateSubscription(updated)
            if (ok) {
                val statusStr = if (updated.isPaid) "Платен" else "Неплатен"
                _userMessage.value = "Плащането за ${sub.vehiclePlate} бе отбелязано като: $statusStr"
                loadAllData()
            } else {
                _userMessage.value = "Грешка при промяна на плащането."
            }
        }
    }

    // ══════════════════════════════════════════════════
    // USER MANAGEMENT (ADMIN)
    // ══════════════════════════════════════════════════

    fun setUserRole(userId: Long, role: UserRole) {
        viewModelScope.launch {
            val ok = repository.setUserRole(userId, role)
            if (ok) {
                _allUsersList.value = repository.getAllUsers()
                _userMessage.value = "Ролята е променена."
            }
        }
    }

    // ══════════════════════════════════════════════════
    // SUBSCRIPTIONS
    // ══════════════════════════════════════════════════

    fun onSearchQueryChanged(query: String) { _searchQuery.value = query }
    fun onFilterSelected(filter: SubscriptionFilter) { _selectedFilter.value = filter }
    fun selectSubscription(sub: Subscription?) { _selectedSubscription.value = sub }

    fun addSubscription(sub: Subscription, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                // Automatically assign owner
                val ownerSub = if (sub.ownerUserId == 0L) {
                    sub.copy(ownerUserId = _loggedInUser.value?.id ?: 0L)
                } else sub
                val id = repository.addSubscription(ownerSub)
                if (id > 0) {
                    _userMessage.value = "Успешно добавен абонамент за ${sub.vehiclePlate}!"
                    loadAllData()
                    repository.getSubscriptionById(id)?.let { _selectedSubscription.value = it }
                    onComplete()
                } else _userMessage.value = "Неуспешен запис."
            } catch (e: Exception) {
                _userMessage.value = "Грешка: ${e.localizedMessage}"
            } finally { _isLoading.value = false }
        }
    }

    fun updateSubscription(sub: Subscription, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val ok = repository.updateSubscription(sub)
                if (ok) {
                    _userMessage.value = "Абонаментът е обновен!"
                    loadAllData()
                    _selectedSubscription.value = sub
                    onComplete()
                } else _userMessage.value = "Грешка при обновяване."
            } catch (e: Exception) {
                _userMessage.value = "Грешка: ${e.localizedMessage}"
            } finally { _isLoading.value = false }
        }
    }

    fun deleteSubscription(id: Long, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val ok = repository.deleteSubscription(id)
                if (ok) {
                    _userMessage.value = "Абонаментът беше изтрит."
                    if (_selectedSubscription.value?.id == id) _selectedSubscription.value = null
                    loadAllData()
                    onComplete()
                } else _userMessage.value = "Неуспешно изтриване."
            } catch (e: Exception) {
                _userMessage.value = "Грешка: ${e.localizedMessage}"
            } finally { _isLoading.value = false }
        }
    }

    fun verifyQrCode(payload: String, scanType: String = "Вход") {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                _verificationResult.value = repository.verifyAndLogQr(payload, scanType)
                _recentLogs.value = repository.getRecentScanLogs()
                _stats.value = repository.getStats()
            } catch (e: Exception) {
                _userMessage.value = "Грешка при верификация: ${e.localizedMessage}"
            } finally { _isLoading.value = false }
        }
    }

    fun clearVerificationResult() { _verificationResult.value = null }

    fun saveProfile(profile: UserProfile, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                repository.saveProfile(profile)
                _userProfile.value = profile
                _userMessage.value = "Профилът е запазен успешно!"
                onComplete()
            } catch (e: Exception) {
                _userMessage.value = "Грешка: ${e.localizedMessage}"
            } finally { _isLoading.value = false }
        }
    }

    fun saveCurrentUser(fullName: String, phone: String, plate: String, model: String,
                        onComplete: () -> Unit = {}) {
        val cur = _loggedInUser.value ?: return
        viewModelScope.launch {
            _isLoading.value = true
            val updated = cur.copy(fullName = fullName, phone = phone, defaultPlate = plate.uppercase(), defaultVehicleModel = model)
            repository.updateUser(updated)
            _loggedInUser.value = updated
            _userMessage.value = "Профилът е обновен!"
            onComplete()
            _isLoading.value = false
        }
    }

    fun resetToDemoData() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                repository.resetToDemoData()
                _searchQuery.value = ""
                _selectedFilter.value = SubscriptionFilter.ALL
                loadAllData()
                _userMessage.value = "Демо данните са възстановени!"
            } catch (e: Exception) {
                _userMessage.value = "Грешка: ${e.localizedMessage}"
            } finally { _isLoading.value = false }
        }
    }

    fun clearUserMessage() { _userMessage.value = null }
}
