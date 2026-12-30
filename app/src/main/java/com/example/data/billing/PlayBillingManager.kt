package com.example.data.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.example.BuildConfig
import com.example.data.model.PRICE_DISPLAY_DEFAULT
import com.example.data.model.PRODUCT_ID_THREE_DAY_PASS
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

sealed interface BillingStatus {
    data object Connecting : BillingStatus
    data class LiveReady(val formattedPrice: String) : BillingStatus
    data class SandboxFallback(val reason: String) : BillingStatus
    data class Unavailable(val reason: String) : BillingStatus
}

sealed interface BillingEvent {
    data class PurchaseSuccess(
        val orderId: String,
        val purchaseToken: String,
        val priceDisplay: String,
        val source: String,
        val isRestore: Boolean = false
    ) : BillingEvent

    data class RestoreNoneFound(val message: String) : BillingEvent
    data class PurchaseCancelled(val message: String) : BillingEvent
    data class PurchaseError(val message: String) : BillingEvent
}

class PlayBillingManager(
    context: Context,
    private val onEvent: (BillingEvent) -> Unit
) : PurchasesUpdatedListener {

    private val tag = "PlayBillingManager"
    private val _status = MutableStateFlow<BillingStatus>(BillingStatus.Connecting)
    val status: StateFlow<BillingStatus> = _status.asStateFlow()

    private var cachedProductDetails: ProductDetails? = null

    private val billingClient: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .build()

    fun connect() {
        if (billingClient.isReady) {
            queryThreeDayPassProduct()
            restoreUnconsumedPurchases(userInitiated = false)
            return
        }
        _status.value = BillingStatus.Connecting
        try {
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        queryThreeDayPassProduct()
                        restoreUnconsumedPurchases(userInitiated = false)
                    } else {
                        Log.w(tag, "Play Billing setup unavailable: ${result.debugMessage}")
                        _status.value = unavailableOrSandboxStatus(
                            debugReason = "Google Play Store billing isn't linked in this debug build yet. Sandbox Test Mode is enabled so you can test the full unlock and print flow.",
                            releaseReason = "Google Play Store is currently unavailable on this device. Check your connection and tap Retry."
                        )
                    }
                }

                override fun onBillingServiceDisconnected() {
                    Log.w(tag, "Play Billing service disconnected.")
                    _status.value = unavailableOrSandboxStatus(
                        debugReason = "Play Store disconnected. Sandbox Test Mode is available for debug testing.",
                        releaseReason = "Lost connection to Google Play Store. Tap Retry to reconnect."
                    )
                }
            })
        } catch (e: Exception) {
            Log.e(tag, "Play Billing init failed", e)
            _status.value = unavailableOrSandboxStatus(
                debugReason = "Running in debug Sandbox Test Mode until the app is linked to Google Play Console.",
                releaseReason = "Could not connect to Google Play Billing. Please ensure Google Play is up to date and tap Retry."
            )
        }
    }

    private fun unavailableOrSandboxStatus(debugReason: String, releaseReason: String): BillingStatus {
        return if (BuildConfig.DEBUG) {
            BillingStatus.SandboxFallback(debugReason)
        } else {
            BillingStatus.Unavailable(releaseReason)
        }
    }

    private fun queryThreeDayPassProduct() {
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_ID_THREE_DAY_PASS)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { billingResult, queryResult ->
            val detailsList = queryResult.productDetailsList
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && detailsList.isNotEmpty()) {
                val product = detailsList.first()
                cachedProductDetails = product
                val formattedPrice = product.oneTimePurchaseOfferDetails?.formattedPrice
                    ?: PRICE_DISPLAY_DEFAULT
                _status.value = BillingStatus.LiveReady(formattedPrice)
            } else {
                Log.w(tag, "Product $PRODUCT_ID_THREE_DAY_PASS not found in Play Console yet.")
                _status.value = unavailableOrSandboxStatus(
                    debugReason = "Product '$PRODUCT_ID_THREE_DAY_PASS' isn't published in Play Console yet. Use Sandbox Test Mode to verify unlocking and printing.",
                    releaseReason = "The 3-day poster pass is temporarily unavailable in Google Play. Please try again shortly."
                )
            }
        }
    }

    /**
     * Checks Google Play for any already-purchased, unconsumed 3-day poster pass tokens
     * so users never lose a paid unlock if connectivity drops before activation finishes.
     */
    fun restoreUnconsumedPurchases(userInitiated: Boolean = false) {
        if (!billingClient.isReady) {
            if (userInitiated) {
                onEvent(BillingEvent.PurchaseError("Store not connected yet. Tap Retry to connect to Google Play."))
            }
            return
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                if (userInitiated) {
                    onEvent(
                        BillingEvent.PurchaseError(
                            billingResult.debugMessage.ifBlank { "Could not check Google Play purchases right now." }
                        )
                    )
                }
                return@queryPurchasesAsync
            }

            val pendingPasses = purchases.filter { purchase ->
                purchase.products.contains(PRODUCT_ID_THREE_DAY_PASS) &&
                    purchase.purchaseState == Purchase.PurchaseState.PURCHASED
            }

            if (pendingPasses.isEmpty()) {
                if (userInitiated) {
                    onEvent(
                        BillingEvent.RestoreNoneFound(
                            "No unredeemed 3-day passes found on your Google Play account."
                        )
                    )
                }
                return@queryPurchasesAsync
            }

            pendingPasses.forEach { purchase ->
                handlePurchase(purchase, isRestore = true)
            }
        }
    }

    fun launchThreeDayPassCheckout(activity: Activity) {
        val product = cachedProductDetails
        if (billingClient.isReady && product != null) {
            val flowParams = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(
                    listOf(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                            .setProductDetails(product)
                            .build()
                    )
                )
                .build()
            val result = billingClient.launchBillingFlow(activity, flowParams)
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                onEvent(BillingEvent.PurchaseError("Could not start Play Checkout (${result.debugMessage})."))
            }
        } else {
            onEvent(
                BillingEvent.PurchaseError(
                    "Google Play checkout is currently unavailable. Please tap Retry and try again."
                )
            )
        }
    }

    fun simulateSandboxUnlock() {
        if (!BuildConfig.DEBUG) {
            Log.e(tag, "Blocked attempt to invoke sandbox unlock in a release build.")
            onEvent(BillingEvent.PurchaseError("Sandbox unlock is disabled in production builds."))
            return
        }
        val suffix = UUID.randomUUID().toString().replace("-", "").take(12).uppercase()
        onEvent(
            BillingEvent.PurchaseSuccess(
                orderId = "SANDBOX-$suffix",
                purchaseToken = "sandbox_tok_$suffix",
                priceDisplay = PRICE_DISPLAY_DEFAULT,
                source = "SANDBOX_PREVIEW",
                isRestore = false
            )
        )
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val list = purchases.orEmpty()
                list.forEach { purchase -> handlePurchase(purchase, isRestore = false) }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                onEvent(BillingEvent.PurchaseCancelled("Checkout cancelled — your poster draft is safely saved."))
            }
            else -> {
                onEvent(
                    BillingEvent.PurchaseError(
                        result.debugMessage.ifBlank { "Payment could not be completed. Please try again." }
                    )
                )
            }
        }
    }

    private fun handlePurchase(purchase: Purchase, isRestore: Boolean) {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) {
            onEvent(BillingEvent.PurchaseError("Purchase is pending confirmation from Google Play."))
            return
        }
        // Consume immediately because each 3-day poster pass is a repeatable consumable product.
        val consumeParams = ConsumeParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        billingClient.consumeAsync(consumeParams) { consumeResult, token ->
            if (consumeResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val price = cachedProductDetails?.oneTimePurchaseOfferDetails?.formattedPrice
                    ?: PRICE_DISPLAY_DEFAULT
                onEvent(
                    BillingEvent.PurchaseSuccess(
                        orderId = purchase.orderId ?: "GPA-${System.currentTimeMillis()}",
                        purchaseToken = token,
                        priceDisplay = price,
                        source = "PLAY_BILLING",
                        isRestore = isRestore
                    )
                )
            } else {
                onEvent(
                    BillingEvent.PurchaseError(
                        "Payment received, please tap Restore Purchases if unlock didn't complete (${consumeResult.debugMessage})."
                    )
                )
            }
        }
    }

    fun release() {
        try {
            if (billingClient.isReady) {
                billingClient.endConnection()
            }
        } catch (_: Exception) {
        }
    }
}
