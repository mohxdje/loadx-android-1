package com.example.core.model

enum class CustomerSection {
    HOME,
    REQUESTS,
    DRIVERS,
    OFFERS,
    TRACKING,
    FINANCE,
    MESSAGES,
    NOTIFICATIONS,
    PROFILE
}

data class CustomerNotificationPrefs(
    val notifyOffers: Boolean = true,
    val notifyShipments: Boolean = true,
    val notifyMessages: Boolean = true
)

data class CustomerFinanceSummary(
    val activeRequestsCount: Int = 0,
    val pendingOffersCount: Int = 0,
    val acceptedShipmentsCount: Int = 0,
    val activeShipmentsCount: Int = 0,
    val completedDeliveriesCount: Int = 0,
    val cancelledRequestsCount: Int = 0,
    val totalTransportationSpendingDzd: Double = 0.0,
    val completedDeliveryCostsDzd: Double = 0.0,
    val pendingDeliveryCostsDzd: Double = 0.0,
    val currentMonthSpendingDzd: Double = 0.0
)

data class MonthlyCustomerSpendingSummary(
    val billingMonth: String,
    val deliveriesCount: Int,
    val totalCashSpentDzd: Double
)
