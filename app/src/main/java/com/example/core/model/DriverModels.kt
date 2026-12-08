package com.example.core.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class DriverSection {
    HOME,
    SMART_MATCHES,
    VEHICLES,
    TRIPS,
    CARGO,
    FINANCE,
    MESSAGES,
    NOTIFICATIONS,
    PROFILE
}

enum class VehicleCategory(val firestoreValue: String) {
    VAN("VAN"),
    RENAULT_MASTER("RENAULT_MASTER"),
    PICKUP_TRUCK("PICKUP_TRUCK"),
    MEDIUM_TRUCK("MEDIUM_TRUCK"),
    LARGE_TRUCK("LARGE_TRUCK"),
    REFRIGERATED_TRUCK("REFRIGERATED_TRUCK"),
    OTHER_COMMERCIAL("OTHER_COMMERCIAL");

    companion object {
        fun fromFirestoreOrType(value: String?): VehicleCategory {
            val normalized = value?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.firestoreValue == normalized } ?: when {
                normalized.contains("MASTER") -> RENAULT_MASTER
                normalized.contains("REFRIG") || normalized.contains("FRIGO") -> REFRIGERATED_TRUCK
                normalized.contains("PICKUP") -> PICKUP_TRUCK
                normalized.contains("VAN") || normalized.contains("FOURGON") -> VAN
                normalized.contains("LARGE") || normalized.contains("15T") || normalized.contains("20T") -> LARGE_TRUCK
                normalized.contains("MEDIUM") || normalized.contains("5T") || normalized.contains("10T") -> MEDIUM_TRUCK
                else -> OTHER_COMMERCIAL
            }
        }
    }
}

enum class VehicleAvailabilityStatus(val firestoreValue: String) {
    AVAILABLE("AVAILABLE"),
    IN_TRIP("IN_TRIP"),
    MAINTENANCE("MAINTENANCE"),
    UNAVAILABLE("UNAVAILABLE");

    companion object {
        fun fromFirestore(value: String?): VehicleAvailabilityStatus =
            entries.firstOrNull { it.firestoreValue == value } ?: AVAILABLE
    }
}

enum class OfferDirection(val firestoreValue: String) {
    DRIVER_TO_CARGO("DRIVER_TO_CARGO"),
    OWNER_BOOKING_REQUEST("OWNER_BOOKING_REQUEST");

    companion object {
        fun fromFirestore(value: String?): OfferDirection =
            entries.firstOrNull { it.firestoreValue == value } ?: DRIVER_TO_CARGO
    }
}

enum class OfferStatus(val firestoreValue: String) {
    PENDING("PENDING"),
    ACCEPTED("ACCEPTED"),
    REJECTED("REJECTED"),
    WITHDRAWN("WITHDRAWN");

    companion object {
        fun fromFirestore(value: String?): OfferStatus =
            entries.firstOrNull { it.firestoreValue == value } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class CargoOffer(
    @DocumentId val id: String = "",
    val operationId: String = "",
    val driverUid: String = "",
    val driverName: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val ownerRole: String = AccountType.MERCHANT.firestoreValue,
    val vehicleId: String = "",
    val vehicleSummary: String = "",
    val originWilaya: String = "",
    val destinationWilaya: String = "",
    val cargoDescription: String = "",
    val proposedPriceDzd: Double = 0.0,
    val offerDirection: String = OfferDirection.DRIVER_TO_CARGO.firestoreValue,
    val status: String = OfferStatus.PENDING.firestoreValue,
    val isReturnMatch: Boolean = false,
    val message: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedDirection(): OfferDirection = OfferDirection.fromFirestore(offerDirection)
    fun resolvedStatus(): OfferStatus = OfferStatus.fromFirestore(status)
}

@Keep
@IgnoreExtraProperties
data class DriverReview(
    @DocumentId val id: String = "",
    val operationId: String = "",
    val targetUid: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorRole: String = "",
    val rating: Int = 5,
    val comment: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val driverUid: String = "",
    val driverName: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val ownerRole: String = AccountType.MERCHANT.firestoreValue,
    val operationId: String = "",
    val routeSummary: String = "",
    val contextType: String = ConversationContextType.GENERAL.firestoreValue,
    val contextTitle: String = "",
    val status: String = ConversationStatus.OPEN.firestoreValue,
    val lastMessageText: String = "",
    val lastMessageId: String = "",
    val lastSenderUid: String = "",
    val unreadCounts: Map<String, Int> = emptyMap(),
    val participantLastReadAt: Map<String, Timestamp?> = emptyMap(),
    val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedStatus(): ConversationStatus = ConversationStatus.fromFirestore(status)

    fun resolvedContextType(): ConversationContextType =
        ConversationContextType.fromFirestore(
            contextType.ifBlank {
                if (operationId.isNotBlank()) ConversationContextType.CARGO_REQUEST.firestoreValue
                else ConversationContextType.GENERAL.firestoreValue
            }
        )

    fun unreadCountFor(uid: String): Int = (unreadCounts[uid] ?: 0).coerceAtLeast(0)

    fun otherParticipantUid(currentUid: String): String =
        if (currentUid == driverUid) ownerUid else driverUid

    fun otherParticipantName(currentUid: String): String =
        if (currentUid == driverUid) {
            ownerName.ifBlank { ownerUid }
        } else {
            driverName.ifBlank { driverUid }
        }

    fun resolvedLastTimestamp(): Timestamp? = lastMessageAt ?: updatedAt ?: createdAt
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val text: String = "",
    val clientMessageId: String = "",
    val status: String = ChatMessageDeliveryStatus.SENT.firestoreValue,
    val readBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DriverNotificationItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val message: String = "",
    val titleAr: String = "",
    val titleEn: String = "",
    val messageAr: String = "",
    val messageEn: String = "",
    val category: String = "GENERAL",
    val reason: String = "",
    val relatedId: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val eventId: String = "",
    val sourceType: String = "SYSTEM",
    val read: Boolean = false,
    val readAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedCategory(): NotificationCategory = NotificationCategory.fromFirestore(category)
}

data class ReturnCargoMatchDetail(
    val matchedTripId: String,
    val matchedTripRoute: String,
    val matchedVehicleId: String,
    val matchedVehicleLabel: String,
    val routeReversedExact: Boolean,
    val dateCompatible: Boolean,
    val capacityCompatible: Boolean,
    val vehicleCategoryCompatible: Boolean,
    val score: Int
)

enum class OfferIncompatibilityReason {
    NO_ELIGIBLE_VEHICLE,
    INSUFFICIENT_CAPACITY,
    INCOMPATIBLE_CATEGORY,
    DUPLICATE_OFFER_EXISTS,
    CARGO_NO_LONGER_OPEN
}

data class CargoOpportunityItem(
    val operation: Operation,
    val isReturnMatch: Boolean,
    val matchDetail: ReturnCargoMatchDetail?,
    val existingDriverOffer: CargoOffer?,
    val compatibleVehicles: List<Vehicle>,
    val incompatibilityReason: OfferIncompatibilityReason?
) {
    val canSubmitOffer: Boolean
        get() = existingDriverOffer == null &&
            compatibleVehicles.isNotEmpty() &&
            incompatibilityReason == null
}

data class DriverEarningsSummary(
    val completedJobsCount: Int = 0,
    val pendingJobsCount: Int = 0,
    val totalCashEarningsDzd: Double = 0.0,
    val pendingCashEarningsDzd: Double = 0.0,
    val totalCommissionAccruedDzd: Double = 0.0,
    val totalCommissionCollectedDzd: Double = 0.0,
    val outstandingCommissionDzd: Double = 0.0,
    val netDriverTakeHomeDzd: Double = 0.0
)

data class MonthlyDriverCommissionSummary(
    val billingMonth: String,
    val jobsCount: Int,
    val grossCashDzd: Double,
    val commissionRate: Double,
    val commissionDzd: Double,
    val collectedDzd: Double,
    val outstandingDzd: Double
)

data class AlgerianWilaya(
    val code: Int,
    val englishName: String,
    val arabicName: String,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val majorCitiesEn: List<String> = emptyList(),
    val majorCitiesAr: List<String> = emptyList()
) {
    fun displayName(language: AppLanguage): String =
        if (language == AppLanguage.ARABIC) {
            "${code.toString().padStart(2, '0')} - $arabicName"
        } else {
            "${code.toString().padStart(2, '0')} - $englishName"
        }

    fun cities(language: AppLanguage): List<String> =
        if (language == AppLanguage.ARABIC) majorCitiesAr else majorCitiesEn

    fun capitalCoord(): GeoPointCoord = GeoPointCoord(latitude, longitude)
}

object AlgerianWilayas {
    val all: List<AlgerianWilaya> = listOf(
        AlgerianWilaya(1, "Adrar", "أدرار", 27.8743, -0.2939, listOf("Adrar", "Reggane", "Aoulef"), listOf("أدرار", "رقان", "أولف")),
        AlgerianWilaya(2, "Chlef", "الشلف", 36.1653, 1.3345, listOf("Chlef", "Tenes", "Oued Fodda"), listOf("الشلف", "تنس", "وادي الفضة")),
        AlgerianWilaya(3, "Laghouat", "الأغواط", 33.8000, 2.8651, listOf("Laghouat", "Aflou", "Ksar El Hirane"), listOf("الأغواط", "أفلو", "قصر الحيران")),
        AlgerianWilaya(4, "Oum El Bouaghi", "أم البواقي", 35.8754, 7.1135, listOf("Oum El Bouaghi", "Ain Beida", "Ain M'Lila"), listOf("أم البواقي", "عين البيضاء", "عين مليلة")),
        AlgerianWilaya(5, "Batna", "باتنة", 35.5500, 6.1667, listOf("Batna", "Barika", "Ain Touta"), listOf("باتنة", "بريكة", "عين التوتة")),
        AlgerianWilaya(6, "Bejaia", "بجاية", 36.7500, 5.0833, listOf("Bejaia", "Akbou", "El Kseur"), listOf("بجاية", "أقبو", "القصر")),
        AlgerianWilaya(7, "Biskra", "بسكرة", 34.8504, 5.7281, listOf("Biskra", "Tolga", "Sidi Okba"), listOf("بسكرة", "طولقة", "سيدي عقبة")),
        AlgerianWilaya(8, "Bechar", "بشار", 31.5833, -2.2833, listOf("Bechar", "Kenadsa", "Abadla"), listOf("بشار", "القنادسة", "العبادلة")),
        AlgerianWilaya(9, "Blida", "البليدة", 36.4722, 2.8333, listOf("Blida", "Boufarik", "Mouzaia", "Bouinan"), listOf("البليدة", "بوفاريك", "موزاية", "بوعينان")),
        AlgerianWilaya(10, "Bouira", "البويرة", 36.3833, 3.8833, listOf("Bouira", "Lakhdaria", "Sour El Ghozlane"), listOf("البويرة", "الأخضرية", "سور الغزلان")),
        AlgerianWilaya(11, "Tamanrasset", "تمنراست", 22.7850, 5.5228, listOf("Tamanrasset", "In Amguel", "Abalessa"), listOf("تمنراست", "عين أمقل", "أبلسة")),
        AlgerianWilaya(12, "Tebessa", "تبسة", 35.4042, 8.1242, listOf("Tebessa", "Bir El Ater", "Cheria"), listOf("تبسة", "بئر العاتر", "الشريعة")),
        AlgerianWilaya(13, "Tlemcen", "تلمسان", 34.8783, -1.3150, listOf("Tlemcen", "Maghnia", "Ghazaouet"), listOf("تلمسان", "مغنية", "الغزوات")),
        AlgerianWilaya(14, "Tiaret", "تيارت", 35.3710, 1.3170, listOf("Tiaret", "Frenda", "Sougueur"), listOf("تيارت", "فرندة", "السوقر")),
        AlgerianWilaya(15, "Tizi Ouzou", "تيزي وزو", 36.7167, 4.0500, listOf("Tizi Ouzou", "Azazga", "Draa Ben Khedda"), listOf("تيزي وزو", "عزازقة", "ذراع بن خدة")),
        AlgerianWilaya(16, "Algiers", "الجزائر", 36.7764, 3.0586, listOf("Algiers", "Rouiba", "Bab Ezzouar", "Hydra", "Cheraga", "Zeralda"), listOf("الجزائر الوسطى", "الرويبة", "باب الزوار", "حيدرة", "الشراقة", "زرالدة")),
        AlgerianWilaya(17, "Djelfa", "الجلفة", 34.6667, 3.2500, listOf("Djelfa", "Ain Oussera", "Messaad"), listOf("الجلفة", "عين وسارة", "مسعد")),
        AlgerianWilaya(18, "Jijel", "جيجل", 36.8206, 5.7667, listOf("Jijel", "Taher", "El Milia"), listOf("جيجل", "الطاهير", "الميلية")),
        AlgerianWilaya(19, "Setif", "سطيف", 36.1911, 5.4137, listOf("Setif", "El Eulma", "Ain Oulmene"), listOf("سطيف", "العلمة", "عين ولمان")),
        AlgerianWilaya(20, "Saida", "سعيدة", 34.8303, 0.1517, listOf("Saida", "Ain El Hadjar", "Youb"), listOf("سعيدة", "عين الحجر", "يوب")),
        AlgerianWilaya(21, "Skikda", "سكيكدة", 36.8667, 6.9000, listOf("Skikda", "Azzaba", "Collo"), listOf("سكيكدة", "عزابة", "القل")),
        AlgerianWilaya(22, "Sidi Bel Abbes", "سيدي بلعباس", 35.1899, -0.6309, listOf("Sidi Bel Abbes", "Telagh", "Sfisef"), listOf("سيدي بلعباس", "تلاغ", "سفيزف")),
        AlgerianWilaya(23, "Annaba", "عنابة", 36.9029, 7.7555, listOf("Annaba", "El Bouni", "El Hadjar"), listOf("عنابة", "البوني", "الحجار")),
        AlgerianWilaya(24, "Guelma", "قالمة", 36.4621, 7.4261, listOf("Guelma", "Oued Zenati", "Bouchegouf"), listOf("قالمة", "وادي الزناتي", "بوشقوف")),
        AlgerianWilaya(25, "Constantine", "قسنطينة", 36.3650, 6.6147, listOf("Constantine", "El Khroub", "Ali Mendjeli"), listOf("قسنطينة", "الخروب", "علي منجلي")),
        AlgerianWilaya(26, "Medea", "المدية", 36.2642, 2.7539, listOf("Medea", "Berrouaghia", "Ksar El Boukhari"), listOf("المدية", "البرواقية", "قصر البخاري")),
        AlgerianWilaya(27, "Mostaganem", "مستغانم", 35.9312, 0.0892, listOf("Mostaganem", "Ain Tedles", "Sidi Ali"), listOf("مستغانم", "عين تادلس", "سيدي علي")),
        AlgerianWilaya(28, "M'Sila", "المسيلة", 35.7058, 4.5419, listOf("M'Sila", "Bou Saada", "Sidi Aissa"), listOf("المسيلة", "بوسعادة", "سيدي عيسى")),
        AlgerianWilaya(29, "Mascara", "معسكر", 35.3966, 0.1403, listOf("Mascara", "Sig", "Mohammadia"), listOf("معسكر", "سيق", "المحمدية")),
        AlgerianWilaya(30, "Ouargla", "ورقلة", 31.9493, 5.3250, listOf("Ouargla", "Hassi Messaoud", "Rouissat"), listOf("ورقلة", "حاسي مسعود", "الرويسات")),
        AlgerianWilaya(31, "Oran", "وهران", 35.6911, -0.6417, listOf("Oran", "Es Senia", "Bir El Djir", "Arzew"), listOf("وهران", "السانية", "بئر الجير", "أرزيو")),
        AlgerianWilaya(32, "El Bayadh", "البيض", 33.6832, 1.0193, listOf("El Bayadh", "Bougtob", "Brezina"), listOf("البيض", "بوقطب", "بريزينة")),
        AlgerianWilaya(33, "Illizi", "إليزي", 26.4833, 8.4667, listOf("Illizi", "In Amenas", "Bordj Omar Driss"), listOf("إليزي", "عين أميناس", "برج عمر إدريس")),
        AlgerianWilaya(34, "Bordj Bou Arreridj", "برج بوعريريج", 36.0600, 4.6300, listOf("Bordj Bou Arreridj", "Ras El Oued", "El Achir"), listOf("برج بوعريريج", "رأس الوادي", "الياشير")),
        AlgerianWilaya(35, "Boumerdes", "بومرداس", 36.7667, 3.4730, listOf("Boumerdes", "Boudouaou", "Bordj Menaiel"), listOf("بومرداس", "بودواو", "برج منايل")),
        AlgerianWilaya(36, "El Tarf", "الطارف", 36.7672, 8.3138, listOf("El Tarf", "El Kala", "Drean"), listOf("الطارف", "القالة", "الذرعان")),
        AlgerianWilaya(37, "Tindouf", "تندوف", 27.6698, -8.1521, listOf("Tindouf", "Oum El Assel"), listOf("تندوف", "أم العسل")),
        AlgerianWilaya(38, "Tissemsilt", "تيسمسيلت", 35.6072, 1.8108, listOf("Tissemsilt", "Theniet El Had", "Bordj Bounaama"), listOf("تيسمسيلت", "ثنية الحد", "برج بونعامة")),
        AlgerianWilaya(39, "El Oued", "الوادي", 33.3561, 6.8632, listOf("El Oued", "Guemar", "Robbah"), listOf("الوادي", "قمار", "الرباح")),
        AlgerianWilaya(40, "Khenchela", "خنشلة", 35.4358, 7.1433, listOf("Khenchela", "Kais", "Chechar"), listOf("خنشلة", "قايس", "ششار")),
        AlgerianWilaya(41, "Souk Ahras", "سوق أهراس", 36.2864, 7.9511, listOf("Souk Ahras", "Sedrata", "M'Daourouch"), listOf("سوق أهراس", "سدراتة", "مداوروش")),
        AlgerianWilaya(42, "Tipaza", "تيبازة", 36.5872, 2.4431, listOf("Tipaza", "Kolea", "Cherchell"), listOf("تيبازة", "القليعة", "شرشال")),
        AlgerianWilaya(43, "Mila", "ميلة", 36.4503, 6.2644, listOf("Mila", "Chelghoum Laid", "Ferdjioua"), listOf("ميلة", "شلغوم العيد", "فرجيوة")),
        AlgerianWilaya(44, "Ain Defla", "عين الدفلى", 36.2641, 1.9679, listOf("Ain Defla", "Khemis Miliana", "Miliana"), listOf("عين الدفلى", "خميس مليانة", "مليانة")),
        AlgerianWilaya(45, "Naama", "النعامة", 33.2667, -0.3167, listOf("Naama", "Mecheria", "Ain Sefra"), listOf("النعامة", "المشرية", "عين الصفراء")),
        AlgerianWilaya(46, "Ain Temouchent", "عين تموشنت", 35.3000, -1.1333, listOf("Ain Temouchent", "Beni Saf", "Hammam Bou Hadjar"), listOf("عين تموشنت", "بني صاف", "حمام بوحجر")),
        AlgerianWilaya(47, "Ghardaia", "غرداية", 32.4833, 3.6667, listOf("Ghardaia", "Metlili", "Guerrara"), listOf("غرداية", "متليلي", "القرارة")),
        AlgerianWilaya(48, "Relizane", "غليزان", 35.7333, 0.5500, listOf("Relizane", "Oued Rhiou", "Mazouna"), listOf("غليزان", "وادي رهيو", "مازونة")),
        AlgerianWilaya(49, "Timimoun", "تيميمون", 29.2639, 0.2310, listOf("Timimoun", "Charouine", "Tinerkouk"), listOf("تيميمون", "شروين", "تينركوك")),
        AlgerianWilaya(50, "Bordj Badji Mokhtar", "برج باجي مختار", 21.3278, 0.9556, listOf("Bordj Badji Mokhtar", "Timiaouine"), listOf("برج باجي مختار", "تيمياوين")),
        AlgerianWilaya(51, "Ouled Djellal", "أولاد جلال", 34.4329, 5.0602, listOf("Ouled Djellal", "Sidi Khaled", "Doucen"), listOf("أولاد جلال", "سيدي خالد", "الدوسن")),
        AlgerianWilaya(52, "Beni Abbes", "بني عباس", 30.1333, -2.1667, listOf("Beni Abbes", "Kerzaz", "El Ouata"), listOf("بني عباس", "كرزاز", "الواتة")),
        AlgerianWilaya(53, "In Salah", "عين صالح", 27.1942, 2.4739, listOf("In Salah", "Foggaret Ezzoua", "In Ghar"), listOf("عين صالح", "فقارة الزوى", "عين غار")),
        AlgerianWilaya(54, "In Guezzam", "عين قزام", 19.5621, 5.7524, listOf("In Guezzam", "Tin Zaouatine"), listOf("عين قزام", "تين زواتين")),
        AlgerianWilaya(55, "Touggourt", "تقرت", 33.1053, 6.0580, listOf("Touggourt", "Temacine", "Megarine"), listOf("تقرت", "تماسين", "المقارين")),
        AlgerianWilaya(56, "Djanet", "جانت", 24.5543, 9.4848, listOf("Djanet", "Bordj El Haouas"), listOf("جانت", "برج الحواس")),
        AlgerianWilaya(57, "El M'Ghair", "المغير", 33.9327, 5.9304, listOf("El M'Ghair", "Djamaa", "Sidi Amrane"), listOf("المغير", "جامعة", "سيدي عمران")),
        AlgerianWilaya(58, "El Meniaa", "المنيعة", 30.5889, 2.8798, listOf("El Meniaa", "Hassi Gara", "Hassi Fehal"), listOf("المنيعة", "حاسي القارة", "حاسي الفحل"))
    )

    fun findByName(raw: String): AlgerianWilaya? {
        val cleaned = raw.trim()
        if (cleaned.isBlank()) return null
        val codeInt = cleaned.substringBefore("-").trim().toIntOrNull()
        if (codeInt != null) {
            all.firstOrNull { it.code == codeInt }?.let { return it }
        }
        return all.firstOrNull { wilaya ->
            cleaned.equals(wilaya.englishName, ignoreCase = true) ||
                cleaned.equals(wilaya.arabicName, ignoreCase = true) ||
                cleaned.endsWith("- ${wilaya.englishName}", ignoreCase = true) ||
                cleaned.endsWith("- ${wilaya.arabicName}", ignoreCase = true) ||
                wilaya.englishName.equals(cleaned.substringAfter("-").trim(), ignoreCase = true) ||
                wilaya.arabicName.equals(cleaned.substringAfter("-").trim(), ignoreCase = true)
        }
    }

    fun coordinatesFor(raw: String): GeoPointCoord? = findByName(raw)?.capitalCoord()

    fun search(query: String): List<AlgerianWilaya> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return all
        return all.filter { wilaya ->
            wilaya.code.toString().padStart(2, '0').contains(trimmed) ||
                wilaya.code.toString() == trimmed ||
                wilaya.englishName.contains(trimmed, ignoreCase = true) ||
                wilaya.arabicName.contains(trimmed, ignoreCase = true) ||
                wilaya.majorCitiesEn.any { it.contains(trimmed, ignoreCase = true) } ||
                wilaya.majorCitiesAr.any { it.contains(trimmed, ignoreCase = true) }
        }
    }

    fun normalize(raw: String): String {
        val cleaned = raw.trim()
        if (cleaned.isBlank()) return ""
        return findByName(cleaned)?.englishName ?: cleaned
    }
}
