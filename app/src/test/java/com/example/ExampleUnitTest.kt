package com.example

import com.example.core.model.AccountStatus
import com.example.core.model.AccountType
import com.example.core.model.AdminRole
import com.example.core.model.AdminSection
import com.example.core.model.AlgerianWilayas
import com.example.core.model.AppLanguage
import com.example.core.model.CargoCategory
import com.example.core.model.CargoOffer
import com.example.core.model.CargoRequestDraft
import com.example.core.model.CargoRequestValidator
import com.example.core.model.CargoValidationError
import com.example.core.model.ChatMessage
import com.example.core.model.ChatMessageDeliveryStatus
import com.example.core.model.CommissionPaymentStatus
import com.example.core.model.CommissionRecord
import com.example.core.model.Conversation
import com.example.core.model.ConversationContextType
import com.example.core.model.ConversationListFilter
import com.example.core.model.ConversationStatus
import com.example.core.model.CoordinateValidator
import com.example.core.model.CustomerSection
import com.example.core.model.DriverAvailabilityStatus
import com.example.core.model.DriverPublicProfile
import com.example.core.model.DriverSearchFilter
import com.example.core.model.DriverSection
import com.example.core.model.MapsConfigHelper
import com.example.core.model.MatchIncompatibilityReason
import com.example.core.model.MatchingWeights
import com.example.core.model.MerchantSection
import com.example.core.model.OfferDirection
import com.example.core.model.OfferIncompatibilityReason
import com.example.core.model.OfferStatus
import com.example.core.model.Operation
import com.example.core.model.OperationStatus
import com.example.core.model.OperationTypeCategory
import com.example.core.model.PendingOutgoingMessage
import com.example.core.model.PolylineDecoder
import com.example.core.model.RouteCalculationResult
import com.example.core.model.RouteUnavailableReason
import com.example.core.model.SmartMatchRouteType
import com.example.core.model.ThemeMode
import com.example.core.model.UserProfile
import com.example.core.model.Vehicle
import com.example.core.model.VehicleAvailabilityStatus
import com.example.core.model.VehicleCategory
import com.example.core.model.VehicleStatus
import com.example.core.validation.AuthValidator
import com.example.core.validation.ValidationError
import com.example.data.ComputeRoutesRequest
import com.example.data.ComputeRoutesResponse
import com.example.data.ComputedPolyline
import com.example.data.ComputedRoute
import com.example.data.GoogleRoutesApiService
import com.example.data.RoutesRepository
import com.example.domain.CustomerFinanceCalculator
import com.example.domain.DriverFinanceCalculator
import com.example.domain.MerchantFinanceCalculator
import com.example.domain.MessagingLogic
import com.example.domain.ReturnCargoMatcher
import com.example.domain.SmartMatchingEngine
import com.example.ui.AuthSessionState
import com.example.ui.MainUiState
import com.example.ui.navigation.LoadxRoute
import com.example.ui.screens.admin.AdminMetricsCalculator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class ExampleUnitTest {

    @Test
    fun `arabic is default language with rtl enabled`() {
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromCode(null))
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromCode("fr"))
        assertTrue(AppLanguage.ARABIC.isRtl)
        assertEquals("ar", AppLanguage.ARABIC.code)
    }

    @Test
    fun `english language uses ltr`() {
        val english = AppLanguage.fromCode("en")
        assertEquals(AppLanguage.ENGLISH, english)
        assertFalse(english.isRtl)
    }

    @Test
    fun `theme mode falls back to system default`() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey(null))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromKey("light"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey("dark"))
    }

    @Test
    fun `initial main ui state defaults to system theme arabic and loading auth`() {
        val state = MainUiState()
        assertEquals(ThemeMode.SYSTEM, state.themeMode)
        assertEquals(AppLanguage.ARABIC, state.language)
        assertFalse(state.onboardingCompleted)
        assertTrue(state.rememberMe)
        assertEquals(AuthSessionState.Loading, state.sessionState)
    }

    @Test
    fun `navigation routes are unique`() {
        val routes = listOf(
            LoadxRoute.Splash.route,
            LoadxRoute.Onboarding.route,
            LoadxRoute.Login.route,
            LoadxRoute.Register.route,
            LoadxRoute.ForgotPassword.route,
            LoadxRoute.EmailVerification.route,
            LoadxRoute.AdminLogin.route,
            LoadxRoute.AdminDashboard.route,
            LoadxRoute.DriverDashboard.route,
            LoadxRoute.MerchantDashboard.route,
            LoadxRoute.CustomerDashboard.route,
            LoadxRoute.AuthenticatedHome.route,
            LoadxRoute.Preferences.route
        )
        assertEquals(routes.size, routes.toSet().size)
    }

    @Test
    fun `registration input validation enforces name email phone password and role`() {
        assertEquals(ValidationError.FULL_NAME_REQUIRED, AuthValidator.validateFullName("   "))
        assertEquals(ValidationError.FULL_NAME_TOO_SHORT, AuthValidator.validateFullName("A"))
        assertNull(AuthValidator.validateFullName("Karim Mansouri"))

        assertEquals(ValidationError.EMAIL_INVALID, AuthValidator.validateEmail("bad-email"))
        assertNull(AuthValidator.validateEmail("Karim@LOADX.dz"))
        assertEquals("karim@loadx.dz", AuthValidator.normalizeEmail("  Karim@LOADX.dz "))

        assertEquals(ValidationError.PHONE_INVALID, AuthValidator.validatePhoneNumber("1234"))
        assertNull(AuthValidator.validatePhoneNumber("+213 550 12 34 56"))

        assertEquals(ValidationError.PASSWORD_TOO_SHORT, AuthValidator.validatePassword("Abc12"))
        assertEquals(ValidationError.PASSWORD_WEAK, AuthValidator.validatePassword("abcdefgh"))
        assertNull(AuthValidator.validatePassword("Loadx2026"))

        assertEquals(
            ValidationError.CONFIRM_PASSWORD_MISMATCH,
            AuthValidator.validateConfirmPassword("Loadx2026", "Loadx2027")
        )
        assertNull(AuthValidator.validateConfirmPassword("Loadx2026", "Loadx2026"))

        assertEquals(ValidationError.ACCOUNT_TYPE_REQUIRED, AuthValidator.validateAccountType(null))
        assertNull(AuthValidator.validateAccountType(AccountType.DRIVER))
    }

    @Test
    fun `account types and admin roles remain strictly separated`() {
        assertEquals(setOf("DRIVER", "MERCHANT", "CUSTOMER"), AccountType.entries.map { it.firestoreValue }.toSet())
        assertEquals(setOf("CEO", "CTO", "CMO"), AdminRole.entries.map { it.firestoreValue }.toSet())
        assertNull(AccountType.fromFirestore("CEO"))
        assertNull(AdminRole.fromFirestore("DRIVER"))
    }

    @Test
    fun `user profile create map includes all required fields without id key`() {
        val profile = UserProfile(
            uid = "uid_123",
            fullName = "Yacine Boudiaf",
            email = "yacine@loadx.dz",
            phoneNumber = "+213550123456",
            accountType = AccountType.MERCHANT.firestoreValue,
            emailVerified = false,
            accountStatus = AccountStatus.PENDING_VERIFICATION.firestoreValue
        )
        val map = profile.toCreateMap()
        assertFalse(map.containsKey("id"))
        assertEquals("uid_123", map["uid"])
        assertEquals("MERCHANT", map["accountType"])
        assertEquals(false, map["emailVerified"])
        assertEquals("PENDING_VERIFICATION", map["accountStatus"])
        assertTrue(map.containsKey("registrationDate"))
        assertTrue(map.containsKey("acceptedTermsAt"))
        assertTrue(map.containsKey("acceptedPrivacyAt"))
        assertTrue(map.containsKey("updatedAt"))
    }

    @Test
    fun `executive dashboard exposes all 11 navigation sections and banned status`() {
        assertEquals(11, AdminSection.entries.size)
        assertEquals(AccountStatus.BANNED, AccountStatus.fromFirestore("BANNED"))
    }

    @Test
    fun `dashboard metrics and monthly reports enforce dual-party confirmation for commissions`() {
        val users = listOf(
            UserProfile(uid = "d1", fullName = "Driver 1", accountType = AccountType.DRIVER.firestoreValue),
            UserProfile(uid = "m1", fullName = "Merchant 1", accountType = AccountType.MERCHANT.firestoreValue),
            UserProfile(uid = "c1", fullName = "Customer 1", accountType = AccountType.CUSTOMER.firestoreValue)
        )
        val vehicles = listOf(Vehicle(id = "v1", driverUid = "d1"))
        val operations = listOf(
            Operation(
                id = "op1",
                type = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
                status = OperationStatus.REQUESTED.firestoreValue
            ),
            Operation(
                id = "op2",
                type = OperationTypeCategory.PUBLISHED_TRIP.firestoreValue,
                status = OperationStatus.ACTIVE.firestoreValue
            ),
            Operation(
                id = "op3",
                type = OperationTypeCategory.SHIPMENT.firestoreValue,
                status = OperationStatus.COMPLETED.firestoreValue,
                driverConfirmedCompletion = true,
                counterpartyConfirmedCompletion = true
            ),
            Operation(
                id = "op4",
                type = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
                status = OperationStatus.CANCELLED.firestoreValue
            )
        )
        val commissions = listOf(
            CommissionRecord(
                id = "c1",
                payerUid = "d1",
                payerRole = AccountType.DRIVER.firestoreValue,
                billingMonth = "2026-12",
                commissionRate = 0.15,
                commissionAmountDzd = 1500.0,
                paymentStatus = CommissionPaymentStatus.COLLECTED.firestoreValue,
                confirmedByBothParties = true
            ),
            CommissionRecord(
                id = "c2",
                payerUid = "m1",
                payerRole = AccountType.MERCHANT.firestoreValue,
                billingMonth = "2026-12",
                commissionRate = 0.10,
                commissionAmountDzd = 1000.0,
                paymentStatus = CommissionPaymentStatus.OUTSTANDING.firestoreValue,
                confirmedByBothParties = true
            ),
            // Unconfirmed record must NEVER be counted
            CommissionRecord(
                id = "c3",
                payerUid = "d1",
                payerRole = AccountType.DRIVER.firestoreValue,
                billingMonth = "2026-12",
                commissionRate = 0.15,
                commissionAmountDzd = 9999.0,
                paymentStatus = CommissionPaymentStatus.OUTSTANDING.firestoreValue,
                confirmedByBothParties = false
            )
        )

        val metrics = AdminMetricsCalculator.computeDashboardMetrics(users, vehicles, operations, commissions)
        assertEquals(3, metrics.totalUsers)
        assertEquals(1, metrics.totalDrivers)
        assertEquals(1, metrics.totalMerchants)
        assertEquals(1, metrics.totalCustomers)
        assertEquals(1, metrics.totalVehicles)
        assertEquals(1, metrics.activeTransportRequests)
        assertEquals(1, metrics.activeTrips)
        assertEquals(1, metrics.completedTrips)
        assertEquals(1, metrics.cancelledOperations)
        assertEquals(2500.0, metrics.totalPlatformCommissionsDzd, 0.01)
        assertEquals(1500.0, metrics.collectedCommissionsDzd, 0.01)
        assertEquals(1000.0, metrics.outstandingCommissionsDzd, 0.01)

        val monthly = AdminMetricsCalculator.computeMonthlyFinancialReports(commissions)
        assertEquals(1, monthly.size)
        assertEquals("2026-12", monthly.first().billingMonth)
        assertEquals(1500.0, monthly.first().driverCommissionsDzd, 0.01)
        assertEquals(1000.0, monthly.first().merchantCommissionsDzd, 0.01)
        assertEquals(2, monthly.first().confirmedOperationsCount)
    }

    @Test
    fun `user filter matches by name email phone and account type`() {
        val users = listOf(
            UserProfile(
                uid = "1",
                fullName = "Karim Benali",
                email = "karim@loadx.dz",
                phoneNumber = "+213550112233",
                accountType = AccountType.DRIVER.firestoreValue
            ),
            UserProfile(
                uid = "2",
                fullName = "Amine Trade",
                email = "amine@loadx.dz",
                phoneNumber = "+213661998877",
                accountType = AccountType.MERCHANT.firestoreValue
            )
        )
        assertEquals(1, AdminMetricsCalculator.filterUsers(users, "karim", null).size)
        assertEquals(1, AdminMetricsCalculator.filterUsers(users, "661998877", null).size)
        assertEquals(1, AdminMetricsCalculator.filterUsers(users, "", AccountType.MERCHANT).size)
        assertEquals(0, AdminMetricsCalculator.filterUsers(users, "karim", AccountType.MERCHANT).size)
    }

    @Test
    fun `driver dashboard exposes 8 navigation sections and 7 required vehicle categories`() {
        assertEquals(8, DriverSection.entries.size)
        assertEquals(
            setOf(
                VehicleCategory.VAN,
                VehicleCategory.RENAULT_MASTER,
                VehicleCategory.PICKUP_TRUCK,
                VehicleCategory.MEDIUM_TRUCK,
                VehicleCategory.LARGE_TRUCK,
                VehicleCategory.REFRIGERATED_TRUCK,
                VehicleCategory.OTHER_COMMERCIAL
            ),
            VehicleCategory.entries.toSet()
        )
        assertEquals(VehicleCategory.RENAULT_MASTER, VehicleCategory.fromFirestoreOrType("Renault Master"))
    }

    @Test
    fun `return cargo matcher separates return matches from normal opportunities and prevents duplicate or incompatible offers`() {
        val now = 1_760_000_000_000L
        val day = 86_400_000L
        val vehicle = Vehicle(
            id = "veh_1",
            driverUid = "drv_1",
            vehicleCategory = VehicleCategory.RENAULT_MASTER.firestoreValue,
            plateNumber = "00456-116-16",
            capacityKg = 1800.0,
            maxCapacityKg = 1800.0,
            availableCapacityKg = 1800.0,
            availabilityStatus = VehicleAvailabilityStatus.AVAILABLE.firestoreValue,
            status = VehicleStatus.APPROVED.firestoreValue
        )
        val trip = Operation(
            id = "trip_1",
            type = OperationTypeCategory.PUBLISHED_TRIP.firestoreValue,
            status = OperationStatus.PUBLISHED.firestoreValue,
            driverUid = "drv_1",
            vehicleId = "veh_1",
            vehicleCategory = VehicleCategory.RENAULT_MASTER.firestoreValue,
            originWilaya = "Algiers",
            destinationWilaya = "Oran",
            departureDateMillis = now,
            returnDateMillis = now + 2 * day,
            availableCapacityKg = 1800.0
        )
        val returnCargo = Operation(
            id = "cargo_return",
            type = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
            status = OperationStatus.REQUESTED.firestoreValue,
            originWilaya = "Oran",
            destinationWilaya = "Algiers",
            weightKg = 1000.0,
            preferredDateMillis = now + day,
            agreedCashAmountDzd = 24000.0
        )
        val normalCargo = Operation(
            id = "cargo_normal",
            type = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
            status = OperationStatus.REQUESTED.firestoreValue,
            originWilaya = "Setif",
            destinationWilaya = "Annaba",
            weightKg = 700.0,
            agreedCashAmountDzd = 18000.0
        )
        val tooHeavyCargo = Operation(
            id = "cargo_heavy",
            type = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
            status = OperationStatus.REQUESTED.firestoreValue,
            originWilaya = "Oran",
            destinationWilaya = "Algiers",
            weightKg = 5000.0,
            agreedCashAmountDzd = 60000.0
        )

        val classified = ReturnCargoMatcher.classifyOpportunities(
            openCargoRequests = listOf(normalCargo, tooHeavyCargo, returnCargo),
            driverTrips = listOf(trip),
            driverVehicles = listOf(vehicle),
            driverOffers = emptyList()
        )

        val returnItem = classified.first { it.operation.id == "cargo_return" }
        assertTrue(returnItem.isReturnMatch)
        assertNotNull(returnItem.matchDetail)
        assertTrue(returnItem.canSubmitOffer)

        val normalItem = classified.first { it.operation.id == "cargo_normal" }
        assertFalse(normalItem.isReturnMatch)
        assertTrue(normalItem.canSubmitOffer)

        val heavyItem = classified.first { it.operation.id == "cargo_heavy" }
        assertFalse(heavyItem.isReturnMatch)
        assertFalse(heavyItem.canSubmitOffer)
        assertEquals(OfferIncompatibilityReason.INSUFFICIENT_CAPACITY, heavyItem.incompatibilityReason)

        val existingOffer = CargoOffer(
            id = "cargo_return_drv_1",
            operationId = "cargo_return",
            driverUid = "drv_1",
            offerDirection = OfferDirection.DRIVER_TO_CARGO.firestoreValue,
            status = OfferStatus.PENDING.firestoreValue
        )
        assertEquals(
            OfferIncompatibilityReason.DUPLICATE_OFFER_EXISTS,
            ReturnCargoMatcher.validateOfferSubmission(
                cargo = returnCargo,
                vehicle = vehicle,
                proposedPriceDzd = 23000.0,
                existingOffers = listOf(existingOffer)
            )
        )
    }

    @Test
    fun `driver finance calculator computes 15 percent commission pending earnings and monthly totals`() {
        val completedShipment = Operation(
            id = "ship_1",
            type = OperationTypeCategory.SHIPMENT.firestoreValue,
            status = OperationStatus.COMPLETED.firestoreValue,
            agreedCashAmountDzd = 40000.0,
            driverConfirmedCompletion = true,
            counterpartyConfirmedCompletion = true
        )
        val pendingShipment = Operation(
            id = "ship_2",
            type = OperationTypeCategory.SHIPMENT.firestoreValue,
            status = OperationStatus.ACTIVE.firestoreValue,
            agreedCashAmountDzd = 15000.0
        )
        val commissions = listOf(
            CommissionRecord(
                id = "c_1",
                operationId = "ship_1",
                payerUid = "drv_1",
                payerRole = AccountType.DRIVER.firestoreValue,
                billingMonth = "2026-12",
                grossCashAmountDzd = 40000.0,
                commissionRate = 0.15,
                commissionAmountDzd = DriverFinanceCalculator.calculateDriverCommission(40000.0),
                paymentStatus = CommissionPaymentStatus.OUTSTANDING.firestoreValue,
                confirmedByBothParties = true
            )
        )

        val (summary, monthly) = DriverFinanceCalculator.summarize(
            driverOperations = listOf(completedShipment, pendingShipment),
            commissionRecords = commissions
        )

        assertEquals(1, summary.completedJobsCount)
        assertEquals(1, summary.pendingJobsCount)
        assertEquals(40000.0, summary.totalCashEarningsDzd, 0.01)
        assertEquals(15000.0, summary.pendingCashEarningsDzd, 0.01)
        assertEquals(6000.0, summary.totalCommissionAccruedDzd, 0.01)
        assertEquals(0.0, summary.totalCommissionCollectedDzd, 0.01)
        assertEquals(6000.0, summary.outstandingCommissionDzd, 0.01)
        assertEquals(34000.0, summary.netDriverTakeHomeDzd, 0.01)
        assertEquals(1, monthly.size)
        assertEquals("2026-12", monthly.first().billingMonth)
    }

    @Test
    fun `merchant dashboard exposes 8 navigation sections and cargo request validator enforces all required fields`() {
        assertEquals(8, MerchantSection.entries.size)

        val now = 1_760_000_000_000L
        val valid = CargoRequestDraft(
            cargoTitle = "Olive Oil Pallets",
            cargoDescription = "24 pallets sealed bottles",
            cargoCategory = CargoCategory.FOOD_BEVERAGE,
            originWilaya = "Bejaia",
            originCity = "Akbou",
            pickupAddress = "Zone Industrielle Taharacht",
            destinationWilaya = "Algiers",
            destinationCity = "Rouiba",
            deliveryAddress = "Depot Logistique Est",
            weightKg = 1200.0,
            lengthCm = 240.0,
            widthCm = 140.0,
            heightCm = 130.0,
            packageCount = 24,
            requiredVehicleCategory = VehicleCategory.RENAULT_MASTER,
            preferredDateMillis = now,
            deliveryDeadlineMillis = now + 86_400_000L,
            agreedCashAmountDzd = 32000.0
        )
        assertNull(CargoRequestValidator.validate(valid))
        assertEquals(
            CargoValidationError.DEADLINE_BEFORE_PREFERRED,
            CargoRequestValidator.validate(valid.copy(deliveryDeadlineMillis = now - 1000L))
        )
        assertEquals(
            CargoValidationError.INVALID_WEIGHT,
            CargoRequestValidator.validate(valid.copy(weightKg = 0.0))
        )
        assertEquals(
            CargoValidationError.INVALID_PRICE,
            CargoRequestValidator.validate(valid.copy(agreedCashAmountDzd = -50.0))
        )
    }

    @Test
    fun `merchant driver matcher prioritizes return trip drivers over non-return drivers`() {
        val now = 1_760_000_000_000L
        val day = 86_400_000L
        val cargo = Operation(
            id = "cargo_oran_alg",
            type = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
            status = OperationStatus.REQUESTED.firestoreValue,
            originWilaya = "Oran",
            destinationWilaya = "Algiers",
            weightKg = 900.0,
            requiredVehicleCategory = VehicleCategory.RENAULT_MASTER.firestoreValue,
            preferredDateMillis = now + day
        )
        val profiles = listOf(
            DriverPublicProfile(
                id = "drv_normal",
                driverUid = "drv_normal",
                fullName = "Normal Driver",
                availabilityStatus = DriverAvailabilityStatus.AVAILABLE.firestoreValue,
                verified = true,
                rating = 4.9
            ),
            DriverPublicProfile(
                id = "drv_return",
                driverUid = "drv_return",
                fullName = "Return Driver",
                availabilityStatus = DriverAvailabilityStatus.AVAILABLE.firestoreValue,
                verified = true,
                rating = 4.6
            )
        )
        val vehicles = listOf(
            Vehicle(
                id = "v_normal",
                driverUid = "drv_normal",
                vehicleCategory = VehicleCategory.RENAULT_MASTER.firestoreValue,
                maxCapacityKg = 1500.0,
                availableCapacityKg = 1500.0,
                availabilityStatus = VehicleAvailabilityStatus.AVAILABLE.firestoreValue,
                status = VehicleStatus.APPROVED.firestoreValue
            ),
            Vehicle(
                id = "v_return",
                driverUid = "drv_return",
                vehicleCategory = VehicleCategory.RENAULT_MASTER.firestoreValue,
                maxCapacityKg = 1500.0,
                availableCapacityKg = 1500.0,
                availabilityStatus = VehicleAvailabilityStatus.AVAILABLE.firestoreValue,
                status = VehicleStatus.APPROVED.firestoreValue
            )
        )
        val returnTrip = Operation(
            id = "trip_ret",
            type = OperationTypeCategory.PUBLISHED_TRIP.firestoreValue,
            status = OperationStatus.PUBLISHED.firestoreValue,
            driverUid = "drv_return",
            vehicleId = "v_return",
            originWilaya = "Algiers",
            destinationWilaya = "Oran",
            departureDateMillis = now,
            returnDateMillis = now + 2 * day,
            availableCapacityKg = 1500.0
        )

        val matches = ReturnCargoMatcher.matchDriversAndTripsForCargo(
            driverProfiles = profiles,
            approvedVehicles = vehicles,
            publishedTrips = listOf(returnTrip),
            filter = DriverSearchFilter(selectedCargoId = "cargo_oran_alg"),
            selectedCargo = cargo
        )

        assertEquals(2, matches.size)
        assertEquals("drv_return", matches.first().driverUid)
        assertTrue(matches.first().isReturnMatch)
        assertFalse(matches[1].isReturnMatch)
    }

    @Test
    fun `merchant finance calculator tracks 10 percent merchant commission without fabricating collected amounts`() {
        val completedShipment = Operation(
            id = "ship_m1",
            type = OperationTypeCategory.SHIPMENT.firestoreValue,
            status = OperationStatus.COMPLETED.firestoreValue,
            billingMonth = "2026-12",
            agreedCashAmountDzd = 50000.0,
            driverConfirmedCompletion = true,
            counterpartyConfirmedCompletion = true
        )
        val activeShipment = Operation(
            id = "ship_m2",
            type = OperationTypeCategory.SHIPMENT.firestoreValue,
            status = OperationStatus.ACTIVE.firestoreValue,
            agreedCashAmountDzd = 20000.0
        )
        val unconfirmedCommission = CommissionRecord(
            id = "cm_bad",
            operationId = "ship_m2",
            payerUid = "mer_1",
            payerRole = AccountType.MERCHANT.firestoreValue,
            billingMonth = "2026-12",
            grossCashAmountDzd = 20000.0,
            commissionRate = 0.10,
            commissionAmountDzd = 2000.0,
            paymentStatus = CommissionPaymentStatus.OUTSTANDING.firestoreValue,
            confirmedByBothParties = false
        )
        val confirmedCommission = CommissionRecord(
            id = "cm_ok",
            operationId = "ship_m1",
            payerUid = "mer_1",
            payerRole = AccountType.MERCHANT.firestoreValue,
            billingMonth = "2026-12",
            grossCashAmountDzd = 50000.0,
            commissionRate = 0.10,
            commissionAmountDzd = MerchantFinanceCalculator.calculateMerchantCommission(50000.0),
            paymentStatus = CommissionPaymentStatus.OUTSTANDING.firestoreValue,
            confirmedByBothParties = true
        )

        val (summary, monthly) = MerchantFinanceCalculator.summarize(
            merchantOperations = listOf(completedShipment, activeShipment),
            pendingOffersCount = 2,
            commissionRecords = listOf(unconfirmedCommission, confirmedCommission),
            currentBillingMonth = "2026-12"
        )

        assertEquals(2, summary.pendingOffersCount)
        assertEquals(1, summary.activeShipmentsCount)
        assertEquals(1, summary.completedShipmentsCount)
        assertEquals(50000.0, summary.completedCostsDzd, 0.01)
        assertEquals(20000.0, summary.pendingTransactionsDzd, 0.01)
        assertEquals(5000.0, summary.totalCommissionAccruedDzd, 0.01)
        assertEquals(0.0, summary.totalCommissionCollectedDzd, 0.01)
        assertEquals(5000.0, summary.outstandingCommissionDzd, 0.01)
        assertEquals(55000.0, summary.totalCashSpentDzd, 0.01)
        assertEquals(55000.0, summary.currentMonthSpendingDzd, 0.01)
        assertEquals(1, monthly.size)
        assertEquals("2026-12", monthly.first().billingMonth)
    }

    @Test
    fun `customer dashboard exposes 8 sections and resolves individual customer role aliases`() {
        assertEquals(8, CustomerSection.entries.size)
        assertEquals(AccountType.CUSTOMER, AccountType.fromFirestore("CUSTOMER"))
        assertEquals(AccountType.CUSTOMER, AccountType.fromFirestore("INDIVIDUAL_CUSTOMER"))
    }

    @Test
    fun `customer finance calculator computes direct cash spending with zero commissions and monthly totals`() {
        val openRequest = Operation(
            id = "req_c1",
            type = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
            status = OperationStatus.REQUESTED.firestoreValue,
            agreedCashAmountDzd = 12000.0
        )
        val cancelledRequest = Operation(
            id = "req_c2",
            type = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
            status = OperationStatus.CANCELLED.firestoreValue,
            agreedCashAmountDzd = 8000.0
        )
        val acceptedDelivery = Operation(
            id = "ship_c1",
            type = OperationTypeCategory.SHIPMENT.firestoreValue,
            status = OperationStatus.ACCEPTED.firestoreValue,
            agreedCashAmountDzd = 14000.0
        )
        val activeDelivery = Operation(
            id = "ship_c2",
            type = OperationTypeCategory.SHIPMENT.firestoreValue,
            status = OperationStatus.ACTIVE.firestoreValue,
            agreedCashAmountDzd = 16000.0
        )
        val completedDelivery = Operation(
            id = "ship_c3",
            type = OperationTypeCategory.SHIPMENT.firestoreValue,
            status = OperationStatus.COMPLETED.firestoreValue,
            billingMonth = "2026-12",
            agreedCashAmountDzd = 22000.0,
            driverConfirmedCompletion = true,
            counterpartyConfirmedCompletion = true,
            commissionRate = 0.0,
            commissionAmountDzd = 0.0
        )

        val (summary, monthly) = CustomerFinanceCalculator.summarize(
            customerOperations = listOf(
                openRequest,
                cancelledRequest,
                acceptedDelivery,
                activeDelivery,
                completedDelivery
            ),
            pendingOffersCount = 3,
            currentBillingMonth = "2026-12"
        )

        assertEquals(1, summary.activeRequestsCount)
        assertEquals(3, summary.pendingOffersCount)
        assertEquals(1, summary.acceptedShipmentsCount)
        assertEquals(1, summary.activeShipmentsCount)
        assertEquals(1, summary.completedDeliveriesCount)
        assertEquals(1, summary.cancelledRequestsCount)
        assertEquals(22000.0, summary.completedDeliveryCostsDzd, 0.01)
        assertEquals(30000.0, summary.pendingDeliveryCostsDzd, 0.01)
        assertEquals(22000.0, summary.totalTransportationSpendingDzd, 0.01)
        assertEquals(22000.0, summary.currentMonthSpendingDzd, 0.01)
        assertEquals(1, monthly.size)
        assertEquals("2026-12", monthly.first().billingMonth)
        assertEquals(1, monthly.first().deliveriesCount)
        assertEquals(22000.0, monthly.first().totalCashSpentDzd, 0.01)
    }

    @Test
    fun `all 58 algerian wilayas are uniquely coded with valid algeria coordinates and bilingual search`() {
        val all = AlgerianWilayas.all
        assertEquals(58, all.size)
        assertEquals((1..58).toList(), all.map { it.code })
        all.forEach { wilaya ->
            assertTrue("Missing English name for code ${wilaya.code}", wilaya.englishName.isNotBlank())
            assertTrue("Missing Arabic name for code ${wilaya.code}", wilaya.arabicName.isNotBlank())
            assertTrue(
                "Coordinates outside Algeria bounds for ${wilaya.englishName}",
                CoordinateValidator.isWithinAlgeriaBounds(wilaya.latitude, wilaya.longitude)
            )
            assertTrue(wilaya.majorCitiesEn.isNotEmpty())
            assertTrue(wilaya.majorCitiesAr.isNotEmpty())
        }

        assertEquals("Algiers", AlgerianWilayas.search("16").first().englishName)
        assertTrue(AlgerianWilayas.search("وهران").any { it.code == 31 })
        assertTrue(AlgerianWilayas.search("Rouiba").any { it.code == 16 })
        assertEquals("Oran", AlgerianWilayas.normalize("31 - وهران"))
    }

    @Test
    fun `coordinate validator rejects zero or out-of-range coordinates and maps nearest wilaya`() {
        assertFalse(CoordinateValidator.isValidCoordinate(0.0, 0.0))
        assertFalse(CoordinateValidator.isValidCoordinate(95.0, 3.0))
        assertFalse(CoordinateValidator.isValidCoordinate(36.7, 200.0))
        assertFalse(CoordinateValidator.isWithinAlgeriaBounds(48.8566, 2.3522)) // Paris
        assertTrue(CoordinateValidator.isWithinAlgeriaBounds(36.7764, 3.0586)) // Algiers

        assertEquals(16, CoordinateValidator.findNearestWilaya(36.75, 3.05).code)
        assertEquals(31, CoordinateValidator.findNearestWilaya(35.69, -0.64).code)
        assertEquals(11, CoordinateValidator.findNearestWilaya(22.79, 5.52).code)
    }

    @Test
    fun `polyline decoder and duration formatter handle valid and edge inputs`() {
        val decoded = PolylineDecoder.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, decoded.size)
        assertEquals(38.5, decoded[0].latitude, 0.001)
        assertEquals(-120.2, decoded[0].longitude, 0.001)
        assertTrue(PolylineDecoder.decode("").isEmpty())

        assertEquals(154, PolylineDecoder.parseDurationMinutes("9240s"))
        assertEquals(1, PolylineDecoder.parseDurationMinutes("15s"))
        assertEquals(0, PolylineDecoder.parseDurationMinutes("0s"))
        assertNull(PolylineDecoder.parseDurationMinutes("invalid"))
        assertEquals(412.6, PolylineDecoder.metersToKilometers(412640L), 0.01)
    }

    @Test
    fun `routes repository returns unavailable rather than estimating straight-line distance when unconfigured or offline`() =
        runBlocking {
            val fakeService = object : GoogleRoutesApiService {
                override suspend fun computeRoutes(
                    apiKey: String,
                    fieldMask: String,
                    request: ComputeRoutesRequest
                ): Response<ComputeRoutesResponse> {
                    return Response.success(
                        ComputeRoutesResponse(
                            routes = listOf(
                                ComputedRoute(
                                    distanceMeters = 415_200L,
                                    duration = "16200s",
                                    polyline = ComputedPolyline("_p~iF~ps|U_ulLnnqC")
                                )
                            )
                        )
                    )
                }
            }

            assertFalse(MapsConfigHelper.isMapsApiKeyConfigured("MAPS_API_KEY_DEFAULT_VALUE"))
            assertFalse(MapsConfigHelper.isMapsApiKeyConfigured(""))

            val unconfiguredRepo = RoutesRepository(
                apiKeyProvider = { "MAPS_API_KEY_DEFAULT_VALUE" },
                apiService = fakeService,
                networkChecker = { true }
            )
            val missingKeyResult = unconfiguredRepo.computeDrivingRoute(36.7764, 3.0586, 35.6911, -0.6417)
            assertTrue(missingKeyResult is RouteCalculationResult.Unavailable)
            assertEquals(
                RouteUnavailableReason.API_KEY_NOT_CONFIGURED,
                (missingKeyResult as RouteCalculationResult.Unavailable).reason
            )

            val offlineRepo = RoutesRepository(
                apiKeyProvider = { "AIzaSyValidConfiguredTestKey12345" },
                apiService = fakeService,
                networkChecker = { false }
            )
            val offlineResult = offlineRepo.computeDrivingRoute(36.7764, 3.0586, 35.6911, -0.6417)
            assertTrue(offlineResult is RouteCalculationResult.Unavailable)
            assertEquals(
                RouteUnavailableReason.NETWORK_UNAVAILABLE,
                (offlineResult as RouteCalculationResult.Unavailable).reason
            )

            val invalidCoordsResult = offlineRepo.computeDrivingRoute(0.0, 0.0, 35.6911, -0.6417)
            assertTrue(invalidCoordsResult is RouteCalculationResult.Unavailable)
            assertEquals(
                RouteUnavailableReason.INVALID_COORDINATES,
                (invalidCoordsResult as RouteCalculationResult.Unavailable).reason
            )

            val onlineRepo = RoutesRepository(
                apiKeyProvider = { "AIzaSyValidConfiguredTestKey12345" },
                apiService = fakeService,
                networkChecker = { true }
            )
            val successResult = onlineRepo.computeDrivingRoute(36.7764, 3.0586, 35.6911, -0.6417)
            assertTrue(successResult is RouteCalculationResult.Success)
            val ok = successResult as RouteCalculationResult.Success
            assertEquals(415.2, ok.distanceKm, 0.01)
            assertEquals(270, ok.durationMinutes)
            assertEquals(2, ok.polylinePoints.size)
        }

    @Test
    fun `smart matching classifies exact direct exact return and partial corridor routes accurately`() {
        val now = 1_760_000_000_000L
        val day = 86_400_000L
        val vehicle = Vehicle(
            id = "v_master",
            driverUid = "drv_1",
            vehicleCategory = VehicleCategory.RENAULT_MASTER.firestoreValue,
            maxCapacityKg = 1800.0,
            availableCapacityKg = 1800.0,
            availabilityStatus = VehicleAvailabilityStatus.AVAILABLE.firestoreValue,
            status = VehicleStatus.APPROVED.firestoreValue
        )
        // Trip from Algiers -> Constantine
        val trip = Operation(
            id = "trip_alg_cst",
            type = OperationTypeCategory.PUBLISHED_TRIP.firestoreValue,
            status = OperationStatus.PUBLISHED.firestoreValue,
            driverUid = "drv_1",
            vehicleId = "v_master",
            originWilaya = "Algiers",
            destinationWilaya = "Constantine",
            departureDateMillis = now,
            returnDateMillis = now + 2 * day,
            availableCapacityKg = 1800.0
        )

        // 1. Exact Direct: Algiers -> Constantine on departure date
        val exactDirectCargo = Operation(
            id = "cargo_direct",
            type = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
            status = OperationStatus.REQUESTED.firestoreValue,
            originWilaya = "Algiers",
            destinationWilaya = "Constantine",
            weightKg = 1000.0,
            requiredVehicleCategory = VehicleCategory.RENAULT_MASTER.firestoreValue,
            preferredDateMillis = now
        )
        // 2. Exact Return: Constantine -> Algiers on return date
        val exactReturnCargo = Operation(
            id = "cargo_return",
            type = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
            status = OperationStatus.REQUESTED.firestoreValue,
            originWilaya = "Constantine",
            destinationWilaya = "Algiers",
            weightKg = 1000.0,
            requiredVehicleCategory = VehicleCategory.RENAULT_MASTER.firestoreValue,
            preferredDateMillis = now + 2 * day
        )
        // 3a. Partial outbound corridor: Setif -> Constantine
        val partialOutboundCargo = Operation(
            id = "cargo_partial_out",
            type = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
            status = OperationStatus.REQUESTED.firestoreValue,
            originWilaya = "Setif",
            destinationWilaya = "Constantine",
            weightKg = 800.0,
            requiredVehicleCategory = VehicleCategory.RENAULT_MASTER.firestoreValue,
            preferredDateMillis = now
        )
        // 3b. Partial return corridor: Setif -> Algiers
        val partialReturnCargo = Operation(
            id = "cargo_partial_ret",
            type = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
            status = OperationStatus.REQUESTED.firestoreValue,
            originWilaya = "Setif",
            destinationWilaya = "Algiers",
            weightKg = 800.0,
            requiredVehicleCategory = VehicleCategory.RENAULT_MASTER.firestoreValue,
            preferredDateMillis = now + 2 * day
        )
        // Off-corridor: Oran -> Tamanrasset
        val offCorridorCargo = Operation(
            id = "cargo_off_corridor",
            type = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
            status = OperationStatus.REQUESTED.firestoreValue,
            originWilaya = "Oran",
            destinationWilaya = "Tamanrasset",
            weightKg = 800.0,
            requiredVehicleCategory = VehicleCategory.RENAULT_MASTER.firestoreValue,
            preferredDateMillis = now + 2 * day
        )

        val directEval = SmartMatchingEngine.evaluateSingleCargoForDriver(exactDirectCargo, listOf(trip), listOf(vehicle))
        assertTrue(directEval.isCompatible)
        assertEquals(SmartMatchRouteType.EXACT_DIRECT, directEval.routeType)
        assertTrue(directEval.matchScore in 70..100)

        val returnEval = SmartMatchingEngine.evaluateSingleCargoForDriver(exactReturnCargo, listOf(trip), listOf(vehicle))
        assertTrue(returnEval.isCompatible)
        assertEquals(SmartMatchRouteType.EXACT_RETURN, returnEval.routeType)
        assertTrue(returnEval.isReturnMatch)
        assertTrue(returnEval.matchScore >= directEval.matchScore)

        val partialOutEval = SmartMatchingEngine.evaluateSingleCargoForDriver(partialOutboundCargo, listOf(trip), listOf(vehicle))
        assertTrue(partialOutEval.isCompatible)
        assertEquals(SmartMatchRouteType.PARTIAL_ROUTE, partialOutEval.routeType)

        val partialRetEval = SmartMatchingEngine.evaluateSingleCargoForDriver(partialReturnCargo, listOf(trip), listOf(vehicle))
        assertTrue(partialRetEval.isCompatible)
        assertEquals(SmartMatchRouteType.PARTIAL_ROUTE, partialRetEval.routeType)
        assertTrue(partialRetEval.isReturnMatch)

        val offCorridorEval = SmartMatchingEngine.evaluateSingleCargoForDriver(offCorridorCargo, listOf(trip), listOf(vehicle))
        assertTrue(offCorridorEval.isCompatible)
        assertEquals(SmartMatchRouteType.GENERAL_COMPATIBLE, offCorridorEval.routeType)

        // Wrong direction on outbound leg (Constantine -> Setif) without matching return date fails return leg check
        // Wait: Constantine -> Setif IS on return leg (Constantine -> Algiers), so check Oran -> Setif which is off-corridor
        val crossCorridorCargo = offCorridorCargo.copy(id = "cargo_cross", originWilaya = "Oran", destinationWilaya = "Setif")
        val crossEval = SmartMatchingEngine.evaluateSingleCargoForDriver(crossCorridorCargo, listOf(trip), listOf(vehicle))
        assertEquals(SmartMatchRouteType.GENERAL_COMPATIBLE, crossEval.routeType)

        // Prioritization puts EXACT_RETURN first, then PARTIAL_ROUTE, ahead of EXACT_DIRECT / GENERAL_COMPATIBLE
        val ranked = SmartMatchingEngine.evaluateDriverOpportunities(
            openCargoRequests = listOf(offCorridorCargo, exactDirectCargo, partialOutboundCargo, exactReturnCargo),
            driverTrips = listOf(trip),
            driverVehicles = listOf(vehicle),
            driverOffers = emptyList()
        )
        assertEquals("cargo_return", ranked.first().operation.id)
    }

    @Test
    fun `smart matching enforces hard incompatibility gates for capacity category dimensions dates status and availability`() {
        val now = 1_760_000_000_000L
        val day = 86_400_000L
        val approvedVan = Vehicle(
            id = "v_van",
            driverUid = "drv_1",
            vehicleCategory = VehicleCategory.VAN.firestoreValue, // Bay limit: 260 x 165 x 155 cm
            maxCapacityKg = 1000.0,
            availableCapacityKg = 1000.0,
            availabilityStatus = VehicleAvailabilityStatus.AVAILABLE.firestoreValue,
            status = VehicleStatus.APPROVED.firestoreValue
        )
        val pendingVan = approvedVan.copy(id = "v_pending", status = VehicleStatus.PENDING.firestoreValue)
        val busyVan = approvedVan.copy(id = "v_busy", availabilityStatus = VehicleAvailabilityStatus.IN_TRIP.firestoreValue)
        val trip = Operation(
            id = "trip_1",
            type = OperationTypeCategory.PUBLISHED_TRIP.firestoreValue,
            status = OperationStatus.PUBLISHED.firestoreValue,
            driverUid = "drv_1",
            vehicleId = "v_van",
            originWilaya = "Algiers",
            destinationWilaya = "Oran",
            departureDateMillis = now,
            returnDateMillis = now + 2 * day,
            availableCapacityKg = 1000.0
        )

        // 4. Insufficient Capacity
        val heavyCargo = Operation(
            id = "c_heavy",
            type = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
            status = OperationStatus.REQUESTED.firestoreValue,
            originWilaya = "Oran",
            destinationWilaya = "Algiers",
            weightKg = 1500.0,
            requiredVehicleCategory = VehicleCategory.VAN.firestoreValue,
            preferredDateMillis = now + 2 * day
        )
        val heavyEval = SmartMatchingEngine.evaluateSingleCargoForDriver(heavyCargo, listOf(trip), listOf(approvedVan))
        assertFalse(heavyEval.isCompatible)
        assertEquals(0, heavyEval.matchScore)
        assertTrue(MatchIncompatibilityReason.INSUFFICIENT_CAPACITY in heavyEval.incompatibilityReasons)

        // 5. Vehicle Category Mismatch
        val fridgeCargo = heavyCargo.copy(
            id = "c_fridge",
            weightKg = 400.0,
            requiredVehicleCategory = VehicleCategory.REFRIGERATED_TRUCK.firestoreValue
        )
        val catEval = SmartMatchingEngine.evaluateSingleCargoForDriver(fridgeCargo, listOf(trip), listOf(approvedVan))
        assertFalse(catEval.isCompatible)
        assertEquals(0, catEval.matchScore)
        assertTrue(MatchIncompatibilityReason.INCOMPATIBLE_VEHICLE_CATEGORY in catEval.incompatibilityReasons)

        // 6. Cargo Dimension Overflow (400cm long cargo into 260cm VAN)
        val oversizedCargo = heavyCargo.copy(
            id = "c_dims",
            weightKg = 400.0,
            cargoLengthCm = 400.0,
            cargoWidthCm = 120.0,
            cargoHeightCm = 120.0
        )
        val dimsEval = SmartMatchingEngine.evaluateSingleCargoForDriver(oversizedCargo, listOf(trip), listOf(approvedVan))
        assertFalse(dimsEval.isCompatible)
        assertEquals(0, dimsEval.matchScore)
        assertTrue(MatchIncompatibilityReason.DIMENSIONS_EXCEED_VEHICLE in dimsEval.incompatibilityReasons)

        // 7. Date Mismatch (cargo scheduled 14 days after trip return, when driver only runs that trip)
        val lateCargo = heavyCargo.copy(
            id = "c_late",
            weightKg = 400.0,
            preferredDateMillis = now + 14 * day,
            deliveryDeadlineMillis = now + 15 * day
        )
        // Evaluate directly with trip constraint via evaluateVehicleTripPair semantics using Merchant/Customer cargo search on trip date
        val drvProfile = DriverPublicProfile(
            id = "drv_1",
            driverUid = "drv_1",
            fullName = "Driver 1",
            availabilityStatus = DriverAvailabilityStatus.AVAILABLE.firestoreValue,
            verified = true
        )
        val dateFilteredMatches = SmartMatchingEngine.evaluateCompatibleDriversForCargo(
            driverProfiles = listOf(drvProfile),
            allVehicles = listOf(approvedVan),
            publishedTrips = listOf(trip),
            filter = DriverSearchFilter(),
            selectedCargo = lateCargo,
            includeIncompatible = false
        )
        // Standalone van still exists when trip isn't binding, whereas on a scheduled trip pair DATE_MISMATCH rejects the trip match type
        assertTrue(dateFilteredMatches.none { it.routeType == SmartMatchRouteType.EXACT_RETURN })

        // 8. Unapproved & Unavailable Vehicles & Unavailable Driver
        val validCargo = heavyCargo.copy(id = "c_ok", weightKg = 400.0)
        val unapprovedEval = SmartMatchingEngine.evaluateSingleCargoForDriver(validCargo, emptyList(), listOf(pendingVan))
        assertFalse(unapprovedEval.isCompatible)
        assertTrue(MatchIncompatibilityReason.VEHICLE_NOT_APPROVED in unapprovedEval.incompatibilityReasons)

        val unavailableVehEval = SmartMatchingEngine.evaluateSingleCargoForDriver(validCargo, emptyList(), listOf(busyVan))
        assertFalse(unavailableVehEval.isCompatible)
        assertTrue(MatchIncompatibilityReason.VEHICLE_UNAVAILABLE in unavailableVehEval.incompatibilityReasons)

        val unavailableDrvEval = SmartMatchingEngine.evaluateSingleCargoForDriver(
            cargo = validCargo,
            activeTrips = emptyList(),
            driverVehicles = listOf(approvedVan),
            driverAvailability = DriverAvailabilityStatus.UNAVAILABLE
        )
        assertFalse(unavailableDrvEval.isCompatible)
        assertTrue(MatchIncompatibilityReason.DRIVER_UNAVAILABLE in unavailableDrvEval.incompatibilityReasons)

        // 9. Cancelled / Closed Request
        val cancelledCargo = validCargo.copy(status = OperationStatus.CANCELLED.firestoreValue)
        val closedEval = SmartMatchingEngine.evaluateSingleCargoForDriver(cancelledCargo, listOf(trip), listOf(approvedVan))
        assertFalse(closedEval.isCompatible)
        assertTrue(MatchIncompatibilityReason.REQUEST_NOT_OPEN in closedEval.incompatibilityReasons)
    }

    @Test
    fun `smart matching computes configurable weighted score breakdown 0 to 100 and evaluates live draft requests`() {
        val customWeights = MatchingWeights(
            routeWeight = 0.50,
            vehicleCategoryWeight = 0.20,
            capacityWeight = 0.15,
            dateWeight = 0.10,
            cargoCategoryWeight = 0.05
        )
        val fullBreakdown = SmartMatchingEngine.computeScoreBreakdown(
            weights = customWeights,
            routeRatio = 1.0,
            vehicleCategoryRatio = 1.0,
            capacityRatio = 1.0,
            dateRatio = 1.0,
            cargoCategoryRatio = 1.0
        )
        assertEquals(100, fullBreakdown.totalScore)
        assertEquals(
            fullBreakdown.totalScore,
            fullBreakdown.routePoints +
                fullBreakdown.vehicleCategoryPoints +
                fullBreakdown.capacityPoints +
                fullBreakdown.datePoints +
                fullBreakdown.cargoCategoryPoints
        )
        assertEquals(50, fullBreakdown.maxRoutePoints)

        // Live Draft Preview for Merchant/Customer form
        val draft = CargoRequestDraft(
            cargoTitle = "Cold Meds",
            cargoDescription = "Temperature controlled boxes",
            cargoCategory = CargoCategory.PHARMACEUTICAL,
            originWilaya = "Blida",
            destinationWilaya = "Algiers",
            weightKg = 600.0,
            lengthCm = 150.0,
            widthCm = 100.0,
            heightCm = 100.0,
            requiredVehicleCategory = VehicleCategory.REFRIGERATED_TRUCK,
            agreedCashAmountDzd = 15000.0
        )
        val profiles = listOf(
            DriverPublicProfile(
                id = "d_fridge",
                driverUid = "d_fridge",
                fullName = "Fridge Carrier",
                availabilityStatus = DriverAvailabilityStatus.AVAILABLE.firestoreValue,
                verified = true,
                rating = 4.9
            ),
            DriverPublicProfile(
                id = "d_pickup",
                driverUid = "d_pickup",
                fullName = "Small Pickup",
                availabilityStatus = DriverAvailabilityStatus.AVAILABLE.firestoreValue,
                verified = true,
                rating = 4.9
            )
        )
        val vehicles = listOf(
            Vehicle(
                id = "v_fridge",
                driverUid = "d_fridge",
                vehicleCategory = VehicleCategory.REFRIGERATED_TRUCK.firestoreValue,
                maxCapacityKg = 2000.0,
                availableCapacityKg = 2000.0,
                availabilityStatus = VehicleAvailabilityStatus.AVAILABLE.firestoreValue,
                status = VehicleStatus.APPROVED.firestoreValue
            ),
            Vehicle(
                id = "v_pickup",
                driverUid = "d_pickup",
                vehicleCategory = VehicleCategory.PICKUP_TRUCK.firestoreValue,
                maxCapacityKg = 2000.0,
                availableCapacityKg = 2000.0,
                availabilityStatus = VehicleAvailabilityStatus.AVAILABLE.firestoreValue,
                status = VehicleStatus.APPROVED.firestoreValue
            )
        )

        val draftMatches = SmartMatchingEngine.evaluateDraftDrivers(
            draft = draft,
            driverProfiles = profiles,
            approvedVehicles = vehicles,
            publishedTrips = emptyList()
        )
        assertEquals(1, draftMatches.size)
        assertEquals("d_fridge", draftMatches.first().driverUid)
        assertTrue(draftMatches.first().isCompatible)
        assertTrue(draftMatches.first().matchScore in 1..100)
    }

    @Test
    fun `messaging builds deterministic duplicate-free conversation ids with sha256 fallback for long ids`() {
        val generalId = MessagingLogic.buildConversationId("drv_1", "mer_1", "")
        assertEquals("drv_1_mer_1", generalId)

        val cargoId = MessagingLogic.buildConversationId("drv_1", "mer_1", "cargo_99")
        val cargoIdAgain = MessagingLogic.buildConversationId(" drv_1 ", " mer_1 ", " cargo_99 ")
        assertEquals("drv_1_mer_1_cargo_99", cargoId)
        assertEquals(cargoId, cargoIdAgain)

        val otherCargoId = MessagingLogic.buildConversationId("drv_1", "mer_1", "cargo_100")
        assertTrue(cargoId != otherCargoId)

        val longOpId = "op_" + "a".repeat(140)
        val hashedId = MessagingLogic.buildConversationId("drv_1", "mer_1", longOpId)
        assertTrue(hashedId.startsWith("conv_"))
        assertTrue(hashedId.length <= 128)
        assertTrue(Regex("^[a-zA-Z0-9_-]{1,128}$").matches(hashedId))
        assertEquals(hashedId, MessagingLogic.buildConversationId("drv_1", "mer_1", longOpId))

        assertEquals(ConversationContextType.GENERAL, MessagingLogic.inferContextType("", null))
        assertEquals(ConversationContextType.CARGO_REQUEST, MessagingLogic.inferContextType("cargo_1", null))
        assertEquals(ConversationContextType.SHIPMENT, MessagingLogic.inferContextType("ship_1", ConversationContextType.SHIPMENT))
    }

    @Test
    fun `messaging validates empty whitespace and 1000 character bounds`() {
        assertTrue(MessagingLogic.validateMessageText("").isFailure)
        assertTrue(MessagingLogic.validateMessageText("   \n\t  ").isFailure)
        assertTrue(MessagingLogic.validateMessageText("a".repeat(1001)).isFailure)

        val exactMax = MessagingLogic.validateMessageText("  ${"b".repeat(1000)}  ")
        assertTrue(exactMax.isSuccess)
        assertEquals(1000, exactMax.getOrThrow().length)
    }

    @Test
    fun `messaging merges paginated older messages live tail and optimistic pending messages chronologically`() {
        val conv = Conversation(
            id = "drv_1_mer_1_op1",
            participantUids = listOf("drv_1", "mer_1"),
            driverUid = "drv_1",
            ownerUid = "mer_1",
            participantLastReadAt = mapOf(
                "mer_1" to com.google.firebase.Timestamp(200L, 0)
            )
        )
        val older1 = ChatMessage(
            id = "m_1",
            senderUid = "mer_1",
            text = "First earlier message",
            createdAt = com.google.firebase.Timestamp(100L, 0)
        )
        val overlap = ChatMessage(
            id = "m_2",
            senderUid = "drv_1",
            text = "Overlap message",
            clientMessageId = "m_2",
            status = "SENT",
            readBy = listOf("drv_1"),
            createdAt = com.google.firebase.Timestamp(150L, 0)
        )
        val newerConfirmed = ChatMessage(
            id = "client_confirmed",
            senderUid = "drv_1",
            text = "Confirmed on server",
            clientMessageId = "client_confirmed",
            status = "READ",
            readBy = listOf("drv_1", "mer_1"),
            createdAt = com.google.firebase.Timestamp(250L, 0)
        )
        val pendingAlreadyConfirmed = PendingOutgoingMessage(
            clientMessageId = "client_confirmed",
            conversationId = conv.id,
            senderUid = "drv_1",
            senderName = "Driver",
            text = "Confirmed on server",
            createdAtMillis = 250_000L,
            isFailed = false
        )
        val pendingSending = PendingOutgoingMessage(
            clientMessageId = "client_sending",
            conversationId = conv.id,
            senderUid = "drv_1",
            senderName = "Driver",
            text = "Still sending",
            createdAtMillis = 300_000L,
            isFailed = false
        )
        val pendingFailed = PendingOutgoingMessage(
            clientMessageId = "client_failed",
            conversationId = conv.id,
            senderUid = "drv_1",
            senderName = "Driver",
            text = "Failed once",
            createdAtMillis = 310_000L,
            isFailed = true,
            errorMessage = "Offline"
        )

        val resolved = MessagingLogic.mergeAndResolveMessages(
            conversation = conv,
            currentUid = "drv_1",
            olderMessages = listOf(older1, overlap),
            liveTailMessages = listOf(overlap, newerConfirmed),
            pendingMessages = listOf(pendingAlreadyConfirmed, pendingSending, pendingFailed)
        )

        // Total = older1 + overlap + newerConfirmed + pendingSending + pendingFailed = 5
        assertEquals(5, resolved.size)
        assertEquals(listOf("m_1", "m_2", "client_confirmed", "client_sending", "client_failed"), resolved.map { it.stableKey })
        // overlap was before mer_1 lastReadAt(200), so it resolves READ
        assertEquals(ChatMessageDeliveryStatus.READ, resolved[1].deliveryStatus)
        assertEquals(ChatMessageDeliveryStatus.READ, resolved[2].deliveryStatus)
        assertEquals(ChatMessageDeliveryStatus.SENDING, resolved[3].deliveryStatus)
        assertEquals(ChatMessageDeliveryStatus.FAILED, resolved[4].deliveryStatus)
        assertTrue(resolved[4].isFailed)
    }

    @Test
    fun `messaging aggregates unread counts and filters by unread archived and search query`() {
        val unreadConv = Conversation(
            id = "c1",
            participantUids = listOf("drv_1", "mer_1"),
            driverUid = "drv_1",
            driverName = "Amine",
            ownerUid = "mer_1",
            ownerName = "Maghreb Logistics",
            routeSummary = "Algiers -> Oran",
            contextTitle = "Olive Oil Pallets",
            status = ConversationStatus.OPEN.firestoreValue,
            lastMessageText = "Loading at gate B",
            unreadCounts = mapOf("drv_1" to 3, "mer_1" to 0)
        )
        val readConv = Conversation(
            id = "c2",
            participantUids = listOf("drv_1", "cust_1"),
            driverUid = "drv_1",
            driverName = "Amine",
            ownerUid = "cust_1",
            ownerName = "Nabil Cherif",
            routeSummary = "Blida -> Algiers",
            status = ConversationStatus.OPEN.firestoreValue,
            lastMessageText = "Thanks!",
            unreadCounts = mapOf("drv_1" to 0, "cust_1" to 2)
        )
        val archivedConv = Conversation(
            id = "c3",
            participantUids = listOf("drv_1", "mer_2"),
            driverUid = "drv_1",
            driverName = "Amine",
            ownerUid = "mer_2",
            ownerName = "Setif Trade",
            routeSummary = "Setif -> Annaba",
            status = ConversationStatus.ARCHIVED.firestoreValue,
            lastMessageText = "Delivered",
            unreadCounts = mapOf("drv_1" to 4, "mer_2" to 0)
        )
        val all = listOf(unreadConv, readConv, archivedConv)

        // Archived conversation unread count is excluded from active badge total
        assertEquals(3, MessagingLogic.computeTotalUnreadCount(all, "drv_1"))
        assertEquals(2, MessagingLogic.computeTotalUnreadCount(all, "cust_1"))

        assertEquals(listOf("c1", "c2"), MessagingLogic.filterConversations(all, "drv_1", "", ConversationListFilter.ALL).map { it.id })
        assertEquals(listOf("c1"), MessagingLogic.filterConversations(all, "drv_1", "", ConversationListFilter.UNREAD).map { it.id })
        assertEquals(listOf("c3"), MessagingLogic.filterConversations(all, "drv_1", "", ConversationListFilter.ARCHIVED).map { it.id })
        assertEquals(listOf("c1"), MessagingLogic.filterConversations(all, "drv_1", "olive", ConversationListFilter.ALL).map { it.id })
        assertEquals(listOf("c2"), MessagingLogic.filterConversations(all, "drv_1", "blida", ConversationListFilter.ALL).map { it.id })
    }
}

