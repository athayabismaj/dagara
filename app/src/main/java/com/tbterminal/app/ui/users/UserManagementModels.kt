package com.tbterminal.app.ui.users

enum class StaffRole {
    Owner,
    Kasir,
    Other;

    companion object {
        fun fromBackendName(name: String): StaffRole {
            return when (name.trim().uppercase()) {
                "OWNER" -> Owner
                "KASIR" -> Kasir
                else -> Other
            }
        }
    }
}

enum class StaffStatus {
    Active,
    Inactive
}

enum class UserSortOrder(val label: String) {
    NAME_ASC("Nama A\u2013Z"),
    NAME_DESC("Nama Z\u2013A"),
    RECENT_LOGIN("Login terbaru")
}

data class StaffMember(
    val id: String,
    val name: String,
    val email: String,
    val rawEmail: String?,
    val username: String,
    val roleId: String,
    val role: StaffRole,
    val status: StaffStatus,
    val lastLogin: String,
    val lastLoginEpochMillis: Long? = null,
    val initials: String,
    val outletId: String? = null,
    val outletName: String? = null,
    val userId: String = "",
)

data class StaffEditInput(
    val name: String,
    val username: String,
    val email: String,
    val roleId: String,
    val isActive: Boolean,
    val newPassword: String,
    val newPin: String
)
