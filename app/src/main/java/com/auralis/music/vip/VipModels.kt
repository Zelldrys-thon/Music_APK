package com.auralis.music.vip

import kotlinx.serialization.Serializable

@Serializable
data class VipPackage(
    val id: String,
    val name: String,
    val durationDays: Int = 30,
    val isLifetime: Boolean = false,
    val price: Long = 0L,
    val active: Boolean = true,
    val badge: String = "",
    val benefits: List<String> = emptyList()
)

@Serializable
data class VipBcaConfig(
    val bankName: String = "BCA",
    val accountNumber: String = "",
    val accountName: String = "",
    val configured: Boolean = false
)

@Serializable
data class VipQrisConfig(
    val mode: String = "STATIC_ADMIN_VERIFIED",
    val merchantName: String = "Zellora Official",
    val autoVerifySupported: Boolean = false
)

@Serializable
data class VipPaymentConfig(
    val bca: VipBcaConfig = VipBcaConfig(),
    val qris: VipQrisConfig = VipQrisConfig()
)

@Serializable
data class VipStatus(
    val userId: String = "",
    val displayName: String = "Pendengar Zellora",
    val isVip: Boolean = false,
    val isLifetime: Boolean = false,
    val vipStartedAt: Long? = null,
    val vipExpiresAt: Long? = null,
    val serverTime: Long = 0L
)

@Serializable
data class VipTransaction(
    val transactionId: String,
    val userId: String = "",
    val packageId: String = "",
    val packageName: String = "",
    val durationDays: Int = 0,
    val isLifetime: Boolean = false,
    val amount: Long = 0L,
    val paymentMethod: String = "BCA_TRANSFER",
    val status: String = "PENDING",
    val proofReference: String? = null,
    val proofNote: String? = null,
    val proofAttempts: Int = 0,
    val createdAt: Long = 0L,
    val expiresAt: Long = 0L,
    val verifiedAt: Long? = null
)

@Serializable
data class VipConfigResponse(
    val success: Boolean = false,
    val packages: List<VipPackage> = emptyList(),
    val paymentConfig: VipPaymentConfig? = null,
    val serverTime: Long = 0L
)

@Serializable
data class VipSessionResponse(
    val success: Boolean = false,
    val userId: String = "",
    val token: String = "",
    val displayName: String = "",
    val vipStatus: VipStatus? = null
)

@Serializable
data class VipStatusResponse(
    val success: Boolean = false,
    val data: VipStatus? = null,
    val message: String? = null
)

@Serializable
data class VipTransactionResponse(
    val success: Boolean = false,
    val data: VipTransaction? = null,
    val paymentConfig: VipPaymentConfig? = null,
    val message: String? = null
)

@Serializable
data class VipTransactionsResponse(
    val success: Boolean = false,
    val data: List<VipTransaction> = emptyList(),
    val message: String? = null
)
