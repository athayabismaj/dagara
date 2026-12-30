package id.dagara.app.data.session

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import id.dagara.app.BuildConfig
import id.dagara.app.data.remote.TenantOption
import java.io.IOException
import java.security.KeyStore
import java.util.concurrent.CopyOnWriteArrayList
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

interface TokenStore {
    fun readAccessToken(): String?

    /**
     * Checks session presence without decrypting the token. Implementations backed by
     * Android Keystore must override this so startup never waits for Keystore I/O.
     */
    fun hasStoredAccessToken(): Boolean = !readAccessToken().isNullOrBlank()
    fun readRefreshToken(): String?
    fun saveAccessToken(token: String)
    fun saveTokens(accessToken: String, refreshToken: String)
    fun readSessionUser(): SessionUser?
    fun saveSessionUser(user: SessionUser)
    fun clearAccessToken()

    fun readLastCashierTenantCode(): String? = null
    fun saveLastCashierTenantCode(tenantCode: String) {}
    fun readCachedOwnerTenants(): List<TenantOption> = emptyList()
    fun saveCachedOwnerTenants(tenants: List<TenantOption>) {}

    /** Layar sedang terkunci. Hanya tandanya yang disimpan, tanpa PIN, dan ikut terhapus bersama sesinya. */
    fun isScreenLocked(): Boolean = false
    fun saveScreenLocked(locked: Boolean) {}

    /** Penanda HP menyala dan versi aplikasi saat PIN terakhir diterima; ikut terhapus bersama sesinya. */
    fun readOpenedMarker(): String? = null
    fun saveOpenedMarker(marker: String) {}
}

data class SessionUser(
    val name: String,
    val role: String,
    val isActive: Boolean,
    val joinedAt: String = "",
    val lastLoginAt: String? = null,
    val userId: String? = null,
    val username: String? = null,
    val email: String? = null,
    val mustChangePassword: Boolean = false,
    val membershipId: String? = null,
    val membershipStatus: String = "ACTIVE",
    val outletId: String? = null,
    val outletCode: String? = null,
    val outletName: String? = null,
    val tenantId: String? = null,
    val tenantCode: String? = null,
    val tenantName: String? = null,
    val tenantTimezone: String = "Asia/Jakarta",
    val tenantStatus: String = "ACTIVE",
    val capabilities: Set<String> = emptySet(),
)

/** Harga beli, nilai stok, dan laba hanya untuk pemilik. */
internal fun SessionUser.canSeeStockValue(): Boolean = role.trim().equals("OWNER", ignoreCase = true)

class SharedPreferencesTokenStore(
    context: Context
) : TokenStore {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val cacheLock = Any()

    @Volatile
    private var hasStoredAccessTokenLoaded = false

    @Volatile
    private var cachedHasStoredAccessToken = false

    @Volatile
    private var sessionUserLoaded = false

    @Volatile
    private var cachedSessionUser: SessionUser? = null

    @Volatile
    private var accessTokenLoaded = false

    @Volatile
    private var cachedAccessToken: String? = null

    @Volatile
    private var refreshTokenLoaded = false

    @Volatile
    private var cachedRefreshToken: String? = null

    override fun readAccessToken(): String? {
        if (accessTokenLoaded) return cachedAccessToken
        return synchronized(cacheLock) {
            if (!accessTokenLoaded) {
                cachedAccessToken = readSecret(ACCESS_TOKEN_KEY)
                accessTokenLoaded = true
            }
            cachedAccessToken
        }
    }

    override fun hasStoredAccessToken(): Boolean {
        if (hasStoredAccessTokenLoaded) return cachedHasStoredAccessToken
        return synchronized(cacheLock) {
            if (!hasStoredAccessTokenLoaded) {
                cachedHasStoredAccessToken = !preferences.getString(ACCESS_TOKEN_KEY, null).isNullOrBlank()
                hasStoredAccessTokenLoaded = true
            }
            cachedHasStoredAccessToken
        }
    }

    override fun saveAccessToken(token: String) {
        synchronized(cacheLock) {
            writeSecret(ACCESS_TOKEN_KEY, token)
            cachedAccessToken = token
            accessTokenLoaded = true
        }
    }

    override fun readRefreshToken(): String? {
        if (refreshTokenLoaded) return cachedRefreshToken
        return synchronized(cacheLock) {
            if (!refreshTokenLoaded) {
                cachedRefreshToken = readSecret(REFRESH_TOKEN_KEY)
                refreshTokenLoaded = true
            }
            cachedRefreshToken
        }
    }

    override fun saveTokens(accessToken: String, refreshToken: String) {
        synchronized(cacheLock) {
            if (accessTokenLoaded &&
                refreshTokenLoaded &&
                cachedAccessToken == accessToken &&
                cachedRefreshToken == refreshToken
            ) {
                return
            }
            check(
                preferences.edit()
                    .putString(ACCESS_TOKEN_KEY, encrypt(accessToken))
                    .putString(REFRESH_TOKEN_KEY, encrypt(refreshToken))
                    .commit()
            ) { "Token terenkripsi gagal disimpan" }
            cachedAccessToken = accessToken
            accessTokenLoaded = true
            cachedRefreshToken = refreshToken
            refreshTokenLoaded = true
            cachedHasStoredAccessToken = accessToken.isNotBlank()
            hasStoredAccessTokenLoaded = true
        }
    }

    override fun readSessionUser(): SessionUser? {
        if (sessionUserLoaded) return cachedSessionUser
        return synchronized(cacheLock) {
            if (!sessionUserLoaded) {
                val name = preferences.getString(USER_NAME_KEY, null)
                val role = preferences.getString(USER_ROLE_KEY, null)
                val userId = preferences.getString(USER_ID_KEY, null)
                val username = preferences.getString(USER_USERNAME_KEY, null)
                val email = preferences.getString(USER_EMAIL_KEY, null)
                val isActive = preferences.getBoolean(USER_IS_ACTIVE_KEY, true)
                val joinedAt = preferences.getString(USER_JOINED_AT_KEY, null).orEmpty()
                val lastLoginAt = preferences.getString(USER_LAST_LOGIN_KEY, null)
                val mustChangePassword = preferences.getBoolean(USER_MUST_CHANGE_PASSWORD_KEY, false)
                val membershipId = preferences.getString(MEMBERSHIP_ID_KEY, null)
                val membershipStatus = preferences.getString(MEMBERSHIP_STATUS_KEY, "ACTIVE") ?: "ACTIVE"
                val outletId = preferences.getString(OUTLET_ID_KEY, null)
                val outletCode = preferences.getString(OUTLET_CODE_KEY, null)
                val outletName = preferences.getString(OUTLET_NAME_KEY, null)
                val tenantId = preferences.getString(TENANT_ID_KEY, null)
                val tenantCode = preferences.getString(TENANT_CODE_KEY, null)
                val tenantName = preferences.getString(TENANT_NAME_KEY, null)
                val tenantTimezone = preferences.getString(TENANT_TIMEZONE_KEY, "Asia/Jakarta") ?: "Asia/Jakarta"
                val tenantStatus = preferences.getString(TENANT_STATUS_KEY, "ACTIVE") ?: "ACTIVE"
                val capabilities = preferences.getStringSet(CAPABILITIES_KEY, emptySet()).orEmpty()

                cachedSessionUser = if (name.isNullOrBlank() || role.isNullOrBlank()) {
                    null
                } else {
                    SessionUser(
                        name = name,
                        role = role,
                        isActive = isActive,
                        joinedAt = joinedAt,
                        lastLoginAt = lastLoginAt,
                        userId = userId?.takeIf(String::isNotBlank),
                        username = username?.takeIf(String::isNotBlank),
                        email = email?.takeIf(String::isNotBlank),
                        mustChangePassword = mustChangePassword,
                        membershipId = membershipId?.takeIf(String::isNotBlank),
                        membershipStatus = membershipStatus,
                        outletId = outletId?.takeIf(String::isNotBlank),
                        outletCode = outletCode?.takeIf(String::isNotBlank),
                        outletName = outletName?.takeIf(String::isNotBlank),
                        tenantId = tenantId?.takeIf(String::isNotBlank),
                        tenantCode = tenantCode?.takeIf(String::isNotBlank),
                        tenantName = tenantName?.takeIf(String::isNotBlank),
                        tenantTimezone = tenantTimezone,
                        tenantStatus = tenantStatus,
                        capabilities = capabilities,
                    )
                }
                sessionUserLoaded = true
            }
            cachedSessionUser
        }
    }

    override fun saveSessionUser(user: SessionUser) {
        val normalizedUser = user.copy(
            userId = user.userId?.takeIf(String::isNotBlank),
            username = user.username?.takeIf(String::isNotBlank),
            email = user.email?.takeIf(String::isNotBlank),
            membershipId = user.membershipId?.takeIf(String::isNotBlank),
            outletId = user.outletId?.takeIf(String::isNotBlank),
            outletCode = user.outletCode?.takeIf(String::isNotBlank),
            outletName = user.outletName?.takeIf(String::isNotBlank),
            tenantId = user.tenantId?.takeIf(String::isNotBlank),
            tenantCode = user.tenantCode?.takeIf(String::isNotBlank),
            tenantName = user.tenantName?.takeIf(String::isNotBlank),
        )
        synchronized(cacheLock) {
            cachedSessionUser = normalizedUser
            sessionUserLoaded = true
        }
        preferences.edit().apply {
            putNullableString(USER_ID_KEY, normalizedUser.userId)
            putNullableString(USER_USERNAME_KEY, normalizedUser.username)
            putNullableString(USER_EMAIL_KEY, normalizedUser.email)
            putNullableString(MEMBERSHIP_ID_KEY, normalizedUser.membershipId)
            putString(MEMBERSHIP_STATUS_KEY, normalizedUser.membershipStatus)
            putNullableString(OUTLET_ID_KEY, normalizedUser.outletId)
            putNullableString(OUTLET_CODE_KEY, normalizedUser.outletCode)
            putNullableString(OUTLET_NAME_KEY, normalizedUser.outletName)
            putNullableString(TENANT_ID_KEY, normalizedUser.tenantId)
            putNullableString(TENANT_CODE_KEY, normalizedUser.tenantCode)
            putNullableString(TENANT_NAME_KEY, normalizedUser.tenantName)
            putString(TENANT_TIMEZONE_KEY, normalizedUser.tenantTimezone)
            putString(TENANT_STATUS_KEY, normalizedUser.tenantStatus)
            putStringSet(CAPABILITIES_KEY, normalizedUser.capabilities)
            putBoolean(USER_MUST_CHANGE_PASSWORD_KEY, normalizedUser.mustChangePassword)
            putString(USER_NAME_KEY, normalizedUser.name)
            putString(USER_ROLE_KEY, normalizedUser.role)
            putBoolean(USER_IS_ACTIVE_KEY, normalizedUser.isActive)
            putString(USER_JOINED_AT_KEY, normalizedUser.joinedAt)
            putString(USER_LAST_LOGIN_KEY, normalizedUser.lastLoginAt)
        }.commit()
    }

    override fun clearAccessToken() {
        synchronized(cacheLock) {
            cachedAccessToken = null
            accessTokenLoaded = true
            cachedRefreshToken = null
            refreshTokenLoaded = true
            cachedHasStoredAccessToken = false
            hasStoredAccessTokenLoaded = true
            cachedSessionUser = null
            sessionUserLoaded = true
            preferences.edit()
                .remove(ACCESS_TOKEN_KEY)
                .remove(REFRESH_TOKEN_KEY)
                .remove(USER_ID_KEY)
                .remove(USER_USERNAME_KEY)
                .remove(USER_EMAIL_KEY)
                .remove(USER_NAME_KEY)
                .remove(USER_ROLE_KEY)
                .remove(USER_IS_ACTIVE_KEY)
                .remove(USER_JOINED_AT_KEY)
                .remove(USER_LAST_LOGIN_KEY)
                .remove(USER_MUST_CHANGE_PASSWORD_KEY)
                .remove(MEMBERSHIP_ID_KEY)
                .remove(MEMBERSHIP_STATUS_KEY)
                .remove(OUTLET_ID_KEY)
                .remove(OUTLET_CODE_KEY)
                .remove(OUTLET_NAME_KEY)
                .remove(TENANT_ID_KEY)
                .remove(TENANT_CODE_KEY)
                .remove(TENANT_NAME_KEY)
                .remove(TENANT_TIMEZONE_KEY)
                .remove(TENANT_STATUS_KEY)
                .remove(CAPABILITIES_KEY)
                .remove(CACHED_OWNER_TENANTS_KEY)
                .remove(SCREEN_LOCKED_KEY)
                .remove(OPENED_MARKER_KEY)
                .commit()
        }
    }

    override fun readLastCashierTenantCode(): String? {
        return preferences.getString(LAST_CASHIER_TENANT_CODE_KEY, null)?.trim()?.takeIf(String::isNotBlank)
    }

    override fun saveLastCashierTenantCode(tenantCode: String) {
        val cleaned = tenantCode.trim()
        if (cleaned.isEmpty()) return
        preferences.edit().putString(LAST_CASHIER_TENANT_CODE_KEY, cleaned).commit()
    }

    override fun isScreenLocked(): Boolean = preferences.getBoolean(SCREEN_LOCKED_KEY, false)

    /** Ditulis langsung ke penyimpanan, supaya tetap ada walau aplikasi ditutup paksa sesaat kemudian. */
    override fun saveScreenLocked(locked: Boolean) {
        if (locked == isScreenLocked()) return
        val editor = preferences.edit()
        if (locked) editor.putBoolean(SCREEN_LOCKED_KEY, true) else editor.remove(SCREEN_LOCKED_KEY)
        if (!editor.commit()) LockLog.failure("Menyimpan tanda terkunci", IOException())
    }

    override fun readOpenedMarker(): String? = preferences.getString(OPENED_MARKER_KEY, null)

    override fun saveOpenedMarker(marker: String) {
        if (marker != readOpenedMarker()) preferences.edit().putString(OPENED_MARKER_KEY, marker).commit()
    }

    override fun readCachedOwnerTenants(): List<TenantOption> {
        val raw = preferences.getString(CACHED_OWNER_TENANTS_KEY, null)?.takeIf(String::isNotBlank) ?: return emptyList()
        return runCatching { tenantJson.decodeFromString<List<TenantOption>>(raw) }.getOrDefault(emptyList())
    }

    override fun saveCachedOwnerTenants(tenants: List<TenantOption>) {
        if (tenants.isEmpty()) return
        val encoded = runCatching { tenantJson.encodeToString(tenants) }.getOrNull() ?: return
        preferences.edit().putString(CACHED_OWNER_TENANTS_KEY, encoded).commit()
    }

    private fun android.content.SharedPreferences.Editor.putNullableString(key: String, value: String?) {
        if (value == null) remove(key) else putString(key, value)
    }

    private fun writeSecret(key: String, value: String) {
        check(preferences.edit().putString(key, encrypt(value)).commit()) { "Token terenkripsi gagal disimpan" }
        if (key == ACCESS_TOKEN_KEY) {
            synchronized(cacheLock) {
                cachedHasStoredAccessToken = value.isNotBlank()
                hasStoredAccessTokenLoaded = true
            }
        }
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        return listOf(
            ENCRYPTED_VALUE_VERSION,
            Base64.encodeToString(cipher.iv, Base64.NO_WRAP),
            Base64.encodeToString(cipher.doFinal(value.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        ).joinToString(":")
    }

    private fun readSecret(key: String): String? {
        val stored = preferences.getString(key, null)?.takeIf(String::isNotBlank) ?: return null
        if (!stored.startsWith("$ENCRYPTED_VALUE_VERSION:")) {
            // One-time migration for sessions created before production hardening.
            writeSecret(key, stored)
            return stored
        }
        return try {
            val parts = stored.split(':', limit = 3)
            require(parts.size == 3)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateSecretKey(),
                GCMParameterSpec(128, Base64.decode(parts[1], Base64.NO_WRAP))
            )
            cipher.doFinal(Base64.decode(parts[2], Base64.NO_WRAP)).toString(Charsets.UTF_8)
        } catch (_: Exception) {
            // A key invalidated by device security changes must not expose or reuse a stale session.
            preferences.edit().remove(key).commit()
            null
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE).apply {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
        }.generateKey()
    }

    private companion object {
        val tenantJson = Json { ignoreUnknownKeys = true }
        const val PREFERENCES_NAME = "dagara_session"
        const val ACCESS_TOKEN_KEY = "access_token"
        const val REFRESH_TOKEN_KEY = "refresh_token"
        const val USER_ID_KEY = "user_id"
        const val USER_USERNAME_KEY = "user_username"
        const val USER_EMAIL_KEY = "user_email"
        const val USER_NAME_KEY = "user_name"
        const val USER_ROLE_KEY = "user_role"
        const val USER_IS_ACTIVE_KEY = "user_is_active"
        const val USER_JOINED_AT_KEY = "user_joined_at"
        const val USER_LAST_LOGIN_KEY = "user_last_login"
        const val USER_MUST_CHANGE_PASSWORD_KEY = "user_must_change_password"
        const val MEMBERSHIP_ID_KEY = "membership_id"
        const val MEMBERSHIP_STATUS_KEY = "membership_status"
        const val OUTLET_ID_KEY = "outlet_id"
        const val OUTLET_CODE_KEY = "outlet_code"
        const val OUTLET_NAME_KEY = "outlet_name"
        const val TENANT_ID_KEY = "tenant_id"
        const val TENANT_CODE_KEY = "tenant_code"
        const val TENANT_NAME_KEY = "tenant_name"
        const val TENANT_TIMEZONE_KEY = "tenant_timezone"
        const val TENANT_STATUS_KEY = "tenant_status"
        const val CAPABILITIES_KEY = "capabilities"
        const val LAST_CASHIER_TENANT_CODE_KEY = "last_cashier_tenant_code"
        const val CACHED_OWNER_TENANTS_KEY = "cached_owner_tenants"
        const val SCREEN_LOCKED_KEY = "screen_locked"
        const val OPENED_MARKER_KEY = "opened_marker"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val KEY_ALIAS = "dagara_session_key_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val ENCRYPTED_VALUE_VERSION = "v1"
    }
}

sealed interface SessionEvent {
    data class Unauthorized(val reason: String? = null) : SessionEvent
    data object PasswordChanged : SessionEvent
    data object PasswordChangeRequired : SessionEvent
    data class AppUpdateRequired(
        val message: String,
        val minVersion: String? = null,
        val latestVersion: String? = null,
    ) : SessionEvent
    data class AccountSuspended(
        val code: String,
        val message: String,
    ) : SessionEvent
}

class SessionManager(
    private val tokenStore: TokenStore,
    readOpenedMarker: () -> String? = { null },
) {
    private val currentOpenedMarker by lazy(readOpenedMarker)

    @Volatile
    private var remoteLogout: ((accessToken: String, refreshToken: String?) -> Unit)? = null
    private val lockMonitor = Any()

    @Volatile
    private var requiresPinUnlock = hasAccessToken()

    /** Bertambah setiap status kunci ditetapkan, jadi pemeriksaan yang terlambat selesai tahu jawabannya sudah basi. */
    private var lockChanges = 0L
    private var isLockLogged = false
    private val sessionClearedListeners = CopyOnWriteArrayList<() -> Unit>()
    private val beforeSessionClearedListeners = CopyOnWriteArrayList<() -> Unit>()
    private val _activeUserIdFlow = MutableStateFlow(resolveOwnerUserId())
    val activeUserIdFlow: StateFlow<String?> = _activeUserIdFlow.asStateFlow()
    private val _activeSessionFlow = MutableStateFlow(tokenStore.readSessionUser())
    val activeSessionFlow: StateFlow<SessionUser?> = _activeSessionFlow.asStateFlow()
    private val _pinUnlockRequiredFlow = MutableStateFlow(requiresPinUnlock)
    val pinUnlockRequiredFlow: StateFlow<Boolean> = _pinUnlockRequiredFlow.asStateFlow()

    init {
        if (requiresPinUnlock) {
            logPinStateTransition(source = "init", previous = false, next = true)
        }
    }

    private val _events = MutableSharedFlow<SessionEvent>(
        replay = 0,
        extraBufferCapacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val events: SharedFlow<SessionEvent> = _events.asSharedFlow()

    fun addSessionClearedListener(listener: () -> Unit) {
        sessionClearedListeners.addIfAbsent(listener)
    }

    fun removeSessionClearedListener(listener: () -> Unit) {
        sessionClearedListeners.remove(listener)
    }

    fun addBeforeSessionClearedListener(listener: () -> Unit) {
        beforeSessionClearedListeners.addIfAbsent(listener)
    }

    fun removeBeforeSessionClearedListener(listener: () -> Unit) {
        beforeSessionClearedListeners.remove(listener)
    }

    fun resolveOwnerUserId(): String? {
        return resolveSessionIdentity(tokenStore.readSessionUser())
    }

    fun saveAccessToken(token: String) {
        tokenStore.saveAccessToken(token)
    }

    /**
     * Masuk dengan akun termasuk membuka aplikasi dari awal, jadi PIN tetap diminta kecuali [requirePin] dimatikan. Layar yang
     * sedang terkunci tidak pernah terbuka lewat sini: hanya PIN atau sidik jari yang membukanya.
     */
    fun saveAuthenticatedSession(token: String, refreshToken: String, user: SessionUser, requirePin: Boolean = true) {
        val hadSession = hasAccessToken()
        val previousIdentity = resolveSessionIdentity(tokenStore.readSessionUser())
        val nextIdentity = resolveSessionIdentity(user)
        if (previousIdentity != null && nextIdentity != null && previousIdentity != nextIdentity) {
            notifyBeforeSessionClearedListeners()
            notifySessionClearedListeners()
        }
        tokenStore.saveTokens(token, refreshToken)
        tokenStore.saveSessionUser(user)
        _activeSessionFlow.value = tokenStore.readSessionUser() ?: user
        _activeUserIdFlow.value = nextIdentity
        synchronized(lockMonitor) {
            val isLocked = requirePin || (hadSession && requiresPinUnlock)
            setLockState(LockReason.SIGNED_IN.takeIf { isLocked }, source = "login")
        }
    }

    fun updateTokens(accessToken: String, refreshToken: String) {
        tokenStore.saveTokens(accessToken, refreshToken)
    }

    fun readAccessToken(): String? {
        return tokenStore.readAccessToken()
    }

    fun readRefreshToken(): String? {
        return tokenStore.readRefreshToken()
    }

    fun readSessionUser(): SessionUser? {
        return tokenStore.readSessionUser()
    }

    fun updateSessionUser(user: SessionUser) {
        tokenStore.saveSessionUser(user)
        _activeSessionFlow.value = tokenStore.readSessionUser() ?: user
        _activeUserIdFlow.value = resolveSessionIdentity(user)
    }

    fun readLastCashierTenantCode(): String? = tokenStore.readLastCashierTenantCode()

    fun saveLastCashierTenantCode(tenantCode: String) {
        tokenStore.saveLastCashierTenantCode(tenantCode)
    }

    fun readCachedOwnerTenants(): List<TenantOption> = tokenStore.readCachedOwnerTenants()

    fun saveCachedOwnerTenants(tenants: List<TenantOption>) {
        tokenStore.saveCachedOwnerTenants(tenants)
    }

    fun hasAccessToken(): Boolean {
        return tokenStore.hasStoredAccessToken()
    }

    /** Layar dikunci dan belum dibuka dengan PIN, termasuk sebelum aplikasi terakhir ditutup. */
    fun isScreenLockRemembered(): Boolean = hasAccessToken() && tokenStore.isScreenLocked()

    /** PIN sudah diterima sejak HP terakhir menyala dan sejak aplikasi terakhir diperbarui. */
    fun isOpenedSinceRestartOrUpdate(): Boolean {
        val current = currentOpenedMarker ?: return true
        return current == tokenStore.readOpenedMarker()
    }

    /** Status kuncinya sudah pernah ditetapkan sejak aplikasi hidup, dan hasilnya terkunci. */
    internal fun isLockedInThisProcess(): Boolean = synchronized(lockMonitor) { lockChanges > 0L && requiresPinUnlock() }

    /**
     * Mengingat bahwa layar dikunci, supaya tetap terkunci bila aplikasi mati sebelum PIN dimasukkan. Layar kunci bisa baru selesai
     * tampil setelah PIN diterima; tandanya tidak ditulis lagi, karena akan meminta PIN tanpa sebab di kemudian waktu.
     */
    fun rememberScreenLock() = synchronized(lockMonitor) {
        if (requiresPinUnlock()) tokenStore.saveScreenLocked(true)
    }

    fun lockForResume(reason: LockReason = LockReason.OTHER) = synchronized(lockMonitor) {
        if (hasAccessToken()) setLockState(reason, source = "lockForResume")
    }

    fun markPinUnlocked() = synchronized(lockMonitor) {
        if (hasAccessToken()) {
            currentOpenedMarker?.let(tokenStore::saveOpenedMarker)
            setLockState(null, source = "markPinUnlocked")
        }
    }

    /** Dipanggil sebelum memeriksa apakah aplikasi harus terkunci; hasilnya diserahkan ke [finishLockCheck]. */
    internal fun beginLockCheck(): Long = synchronized(lockMonitor) { lockChanges }

    /**
     * Menerapkan hasil pemeriksaan: [reason] terisi berarti terkunci, `null` berarti terbuka. Bila status kuncinya sudah berubah
     * sejak [startedAt], hasilnya dibuang: PIN yang baru diterima tidak terkunci lagi, dan layar yang baru dikunci tidak terbuka.
     */
    internal fun finishLockCheck(startedAt: Long, reason: LockReason?): Boolean = synchronized(lockMonitor) {
        val isAlreadyOpen = reason == null && hasAccessToken() && !requiresPinUnlock
        // Yang memang sudah terbuka bukan perubahan, jadi tidak membuang pemeriksaan lain yang hasilnya terkunci.
        if (lockChanges == startedAt && !isAlreadyOpen) setLockState(reason.takeIf { hasAccessToken() }, source = "lockCheck")
        requiresPinUnlock()
    }

    fun requiresPinUnlock(): Boolean {
        return hasAccessToken() && requiresPinUnlock
    }

    fun clearSession(reason: LockReason = LockReason.SESSION_ENDED) {
        notifyBeforeSessionClearedListeners()
        id.dagara.app.data.local.document.DocumentSessionStore.clearAllDrafts()
        val hadSession = hasAccessToken()
        tokenStore.clearAccessToken()
        synchronized(lockMonitor) {
            val previous = requiresPinUnlock
            lockChanges++
            requiresPinUnlock = false
            isLockLogged = false
            _pinUnlockRequiredFlow.value = false
            logPinStateTransition(source = "clearSession", previous = previous, next = false)
        }
        if (hadSession) LockLog.locked(reason)
        _activeUserIdFlow.value = null
        _activeSessionFlow.value = null
        notifySessionClearedListeners()
    }

    /** Satu-satunya tempat status kunci sesi yang aktif berubah. Dipanggil sambil memegang [lockMonitor]. */
    private fun setLockState(reason: LockReason?, source: String) {
        val isLocked = reason != null
        val previous = requiresPinUnlock
        lockChanges++
        // Di memori dulu, jadi tetap terkunci walau penulisannya gagal.
        if (isLocked) requiresPinUnlock = true
        tokenStore.saveScreenLocked(isLocked)
        requiresPinUnlock = isLocked
        _pinUnlockRequiredFlow.value = isLocked
        logPinStateTransition(source = source, previous = previous, next = isLocked)
        if (reason != null && !isLockLogged) LockLog.locked(reason)
        isLockLogged = isLocked
    }

    private fun logPinStateTransition(source: String, previous: Boolean, next: Boolean) {
        if (!BuildConfig.DEBUG) return
        if (previous != next || next) {
            runCatching {
                android.util.Log.i(
                    "SessionPinState",
                    "pinUnlockRequired=$previous->$next source=$source hasToken=${hasAccessToken()}"
                )
            }
        }
    }

    private fun notifyBeforeSessionClearedListeners() {
        beforeSessionClearedListeners.forEach { listener ->
            runCatching { listener() }
        }
    }

    private fun notifySessionClearedListeners() {
        sessionClearedListeners.forEach { listener ->
            runCatching { listener() }
        }
    }

    private fun resolveSessionIdentity(user: SessionUser?): String? {
        if (user == null) return null
        return user.userId?.takeIf(String::isNotBlank)
            ?: user.username?.takeIf(String::isNotBlank)
            ?: user.name.takeIf(String::isNotBlank)
    }

    fun configureRemoteLogout(action: (accessToken: String, refreshToken: String?) -> Unit) {
        remoteLogout = action
    }

    fun logout() {
        val accessToken = tokenStore.readAccessToken()?.takeIf(String::isNotBlank)
        val refreshToken = tokenStore.readRefreshToken()?.takeIf(String::isNotBlank)
        clearSession(LockReason.SIGNED_OUT)
        if (accessToken != null) {
            runCatching { remoteLogout?.invoke(accessToken, refreshToken) }
        }
    }

    fun handleUnauthorized(reason: String? = null) {
        clearSession()
        _events.tryEmit(SessionEvent.Unauthorized(reason))
    }

    fun handlePasswordChanged() {
        clearSession()
        _events.tryEmit(SessionEvent.PasswordChanged)
    }

    fun handlePasswordChangeRequired() {
        readSessionUser()?.let { current ->
            if (!current.mustChangePassword) {
                updateSessionUser(current.copy(mustChangePassword = true))
            }
        }
        _events.tryEmit(SessionEvent.PasswordChangeRequired)
    }

    fun handleAppUpdateRequired(
        message: String,
        minVersion: String? = null,
        latestVersion: String? = null,
    ) {
        _events.tryEmit(
            SessionEvent.AppUpdateRequired(
                message = message.ifBlank { "Versi aplikasi sudah tidak didukung. Silakan perbarui aplikasi." },
                minVersion = minVersion,
                latestVersion = latestVersion,
            )
        )
    }

    fun handleAccountSuspended(code: String, message: String) {
        clearSession()
        _events.tryEmit(
            SessionEvent.AccountSuspended(
                code = code,
                message = message,
            )
        )
    }
}
