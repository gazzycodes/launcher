package com.urujlabs.unplain

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.billingclient.api.*
import com.urujlabs.unplain.core.Pro

/**
 * Google Play's version: one purchase, once, that never has to be made again on the same Google account.
 * The purchase itself goes through Google Play's own app, so Unplain still needs no internet permission.
 */
object Shop {
    /**
     * Off until there is a Play Console account to test buying with. While it is off, nothing is locked, nothing asks for money, and Google Play isn't contacted.
     * To switch it on: make a one-time product named [PRODUCT] in the Console, test it there with a licence tester, then set this to true.
     */
    private const val ON = false
    private const val PRODUCT = "pro"
    private var till: BillingClient? = null; private var pro: ProductDetails? = null
    /** What Google Play asks for it, in the person's own currency. Never written in the app. */
    var price by mutableStateOf<String?>(null); private set
    /** Whether it was bought, as something the screen notices when it changes. */
    var mine by mutableStateOf(false); private set
    private lateinit var kept: android.content.SharedPreferences

    fun start(c: Context) { Pro.sold = ON; if (!ON) return
        // what was bought is remembered, so it also counts without a connection. Google Play has the last word whenever it answers
        kept = c.getSharedPreferences("shop", 0); Pro.bought = kept.getBoolean(PRODUCT, false); mine = Pro.bought
        val b = BillingClient.newBuilder(c.applicationContext).setListener { r, l -> if (r.responseCode == BillingClient.BillingResponseCode.OK) l?.forEach(::take) }.enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()).enableAutoServiceReconnection().build(); till = b
        b.startConnection(object : BillingClientStateListener { override fun onBillingServiceDisconnected() {}
            override fun onBillingSetupFinished(r: BillingResult) { if (r.responseCode != BillingClient.BillingResponseCode.OK) return; again {}
                b.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(listOf(QueryProductDetailsParams.Product.newBuilder().setProductId(PRODUCT).setProductType(BillingClient.ProductType.INAPP).build())).build()) { _, found -> pro = found.productDetailsList.firstOrNull(); price = pro?.oneTimePurchaseOfferDetails?.formattedPrice } } }) }
    /** Opens Google Play's own payment page. */
    fun buy(a: Activity, say: (String) -> Unit) { val p = pro; val b = till; if (p == null || b == null) { say("Google Play isn't answering. Try again in a moment."); return }
        b.launchBillingFlow(a, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(p).build())).build()) }
    /** Looks for a purchase made earlier, on this phone or another. */
    fun again(say: (String) -> Unit) { val b = till; if (b == null) { say("Google Play isn't answering. Try again in a moment."); return }
        b.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { r, l -> if (r.responseCode != BillingClient.BillingResponseCode.OK) { say("Google Play isn't answering. Try again in a moment."); return@queryPurchasesAsync }
            val mine = l.filter { PRODUCT in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED }; if (mine.isEmpty()) { own(false); say("No earlier purchase was found on this Google account.") } else { mine.forEach(::take); say("Pro is yours.") } } }
    private fun own(v: Boolean) { Pro.bought = v; mine = v; kept.edit().putBoolean(PRODUCT, v).apply() }
    /** A purchase that is still being paid gives nothing yet. One that isn't confirmed within three days is paid back by Google. */
    private fun take(p: Purchase) { if (PRODUCT !in p.products || p.purchaseState != Purchase.PurchaseState.PURCHASED) return; own(true); if (!p.isAcknowledged) till?.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) {} }
}
