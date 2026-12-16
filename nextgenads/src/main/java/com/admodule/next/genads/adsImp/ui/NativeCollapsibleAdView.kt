package com.admodule.next.genads.adsImp.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.admodule.next.genads.adsImp.R
import com.admodule.next.genads.adsImp.AdUnitIds
import com.admodule.next.genads.adsImp.manager.AdsManager
import com.google.android.libraries.ads.mobile.sdk.common.AdChoicesView
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAd
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdView

/**
 * A native ad that works like Google's collapsible banner, anchored at the BOTTOM of the screen:
 *  - it opens EXPANDED, sliding up over the app content (large media, icon, headline, rating, body,
 *    full-width call-to-action);
 *  - the round chevron button in its top-right corner slides it down to a COLLAPSED ad that stays pinned
 *    at the bottom: media on the left; headline, rating, body and call-to-action on the right. (The
 *    app icon is left out there: next to the small media it reads as the same picture twice.)
 *  - like the banner, collapsing is final: the button is gone afterwards;
 *  - the screen content only ever reserves the collapsed ad's height, so the expanded ad
 *    overlays the content exactly like a collapsible banner does.
 *
 *     CollapsibleNativeAdScaffold(adsManager) { padding ->
 *         MyScreenContent(Modifier.padding(padding))   // never hidden behind the collapsed ad
 *     }
 *
 * The collapsed media is 120dp x 120dp, the smallest size AdMob allows for a MediaView, so image and
 * video ads behave the same.
 *
 * NOTE: a true Google collapsible banner can't be custom-designed — its creative is served and
 * controlled by Google. This reproduces the experience with a fully customizable native ad.
 *
 * @param startCollapsed open as the collapsed ad. The button then expands it once; collapsing it is final.
 * @param content the screen, given the bottom padding that keeps it clear of the collapsed ad
 *                and the navigation bar.
 */
@Composable
fun CollapsibleNativeAdScaffold(
    adsManager: AdsManager,
    modifier: Modifier = Modifier,
    adUnitId: String = AdUnitIds.NATIVE,
    isEnabled: Boolean = true,
    startCollapsed: Boolean = false,
    content: @Composable (PaddingValues) -> Unit
) = CollapsibleNativeScaffold(
    adsManager, modifier, adUnitId, isEnabled, startCollapsed, fullWidthCta = false, content = content
)

/**
 * Second design of [CollapsibleNativeAdScaffold], with the same behaviour. Only the COLLAPSED ad
 * differs: a small image (the 64dp app icon), headline, rating and body are on top, and the
 * call-to-action is a full-width button below them. A video ad, or one without an icon, keeps the
 * 120dp media there instead, because AdMob allows no MediaView smaller than that.
 */
@Composable
fun CollapsibleNativeAdScaffold2(
    adsManager: AdsManager,
    modifier: Modifier = Modifier,
    adUnitId: String = AdUnitIds.NATIVE,
    isEnabled: Boolean = true,
    startCollapsed: Boolean = false,
    content: @Composable (PaddingValues) -> Unit
) = CollapsibleNativeScaffold(
    adsManager, modifier, adUnitId, isEnabled, startCollapsed, fullWidthCta = true, content = content
)

@Composable
private fun CollapsibleNativeScaffold(
    adsManager: AdsManager,
    modifier: Modifier,
    adUnitId: String,
    isEnabled: Boolean,
    startCollapsed: Boolean,
    fullWidthCta: Boolean,
    content: @Composable (PaddingValues) -> Unit
) {
    var collapsedHeightPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(isEnabled) { if (!isEnabled) collapsedHeightPx = 0 }
    val density = LocalDensity.current
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(modifier.fillMaxSize()) {
        content(PaddingValues(bottom = with(density) { collapsedHeightPx.toDp() } + navigationBar))

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            NativeCollapsibleAdContent(
                adsManager = adsManager,
                modifier = Modifier.fillMaxWidth(),
                adUnitId = adUnitId,
                isEnabled = isEnabled,
                startCollapsed = startCollapsed,
                fullWidthCta = fullWidthCta,
                showPlaceholder = false, // like a banner: nothing until the ad is ready
                onCollapsedHeightChange = { collapsedHeightPx = it }
            )
            if (collapsedHeightPx > 0) {
                // The ad's white surface continues behind the navigation bar.
                Spacer(
                    Modifier
                        .fillMaxWidth()
                        .background(androidx.compose.ui.graphics.Color.White)
                        .windowInsetsBottomHeight(WindowInsets.navigationBars)
                )
            }
        }
    }
}

/**
 * The collapsible native ad on its own, for when you anchor it yourself (e.g. in a Scaffold's
 * bottomBar). Placed in a layout it takes its full height, so the expanded ad pushes content up
 * instead of overlaying it — use [CollapsibleNativeAdScaffold] for the overlay behaviour.
 */
@Composable
fun NativeCollapsibleAdView(
    adsManager: AdsManager,
    modifier: Modifier = Modifier,
    adUnitId: String = AdUnitIds.NATIVE,
    isEnabled: Boolean = true,
    startCollapsed: Boolean = false
) {
    NativeCollapsibleAdContent(
        adsManager = adsManager,
        modifier = modifier,
        adUnitId = adUnitId,
        isEnabled = isEnabled,
        startCollapsed = startCollapsed,
        fullWidthCta = false,
        showPlaceholder = true,
        onCollapsedHeightChange = {}
    )
}

/** [NativeCollapsibleAdView] with the design of [CollapsibleNativeAdScaffold2]. */
@Composable
fun NativeCollapsibleAdView2(
    adsManager: AdsManager,
    modifier: Modifier = Modifier,
    adUnitId: String = AdUnitIds.NATIVE,
    isEnabled: Boolean = true,
    startCollapsed: Boolean = false
) {
    NativeCollapsibleAdContent(
        adsManager = adsManager,
        modifier = modifier,
        adUnitId = adUnitId,
        isEnabled = isEnabled,
        startCollapsed = startCollapsed,
        fullWidthCta = true,
        showPlaceholder = true,
        onCollapsedHeightChange = {}
    )
}

@Composable
private fun NativeCollapsibleAdContent(
    adsManager: AdsManager,
    modifier: Modifier,
    adUnitId: String,
    isEnabled: Boolean,
    startCollapsed: Boolean,
    fullWidthCta: Boolean,
    showPlaceholder: Boolean,
    onCollapsedHeightChange: (Int) -> Unit
) {
    NativeTemplateHost(
        adsManager = adsManager,
        modifier = modifier,
        adUnitId = adUnitId,
        isEnabled = isEnabled,
        placeholder = {
            if (showPlaceholder) {
                if (startCollapsed) {
                    if (fullWidthCta) NativeAdPlaceholder(isMedium = false) else NativeHorizontalPlaceholder(ctaBelow = false)
                } else {
                    NativeAdPlaceholder(isMedium = true)
                }
            }
        },
        build = { context, nativeAd, colors ->
            createCollapsibleNativeView(context, nativeAd, colors, startCollapsed, fullWidthCta, onCollapsedHeightChange)
        }
    )
}

private fun createCollapsibleNativeView(
    context: Context,
    nativeAd: NativeAd,
    colors: NativeTemplateColors,
    startCollapsed: Boolean,
    fullWidthCta: Boolean,
    onCollapsedHeightChange: (Int) -> Unit
): NativeAdView {
    val bandHeight = context.dp(48)

    val adView = NativeAdView(context).apply {
        layoutParams = FrameLayout.LayoutParams(MATCH, WRAP)
        clipChildren = false
        clipToPadding = false
    }
    // White surface with a flat top edge, like the banner, and a shadow cast upwards over the content.
    val outer = vertical(context).apply {
        setBackgroundColor(colors.card)
        elevation = context.dp(6).toFloat()
    }

    // 1) Strip above the media: the collapse/expand button on the right, AdChoices on the left. The
    //    button has its own strip so it never covers the media or AdChoices (AdMob forbids that).
    val band = FrameLayout(context).apply { layoutParams = linearParams(MATCH, bandHeight) }
    // Placed and sized like Google's collapsible banner's (24dp circle, 16dp from the ad's top and
    // right edges), but flat: a light grey fill instead of a shadow. The transparent frame around it is the larger touch target.
    val chevron = ImageView(context).apply {
        setImageResource(R.drawable.nextgenads_ic_collapse)
        scaleType = ImageView.ScaleType.CENTER
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(colors.placeholder)
        }
        layoutParams = FrameLayout.LayoutParams(context.dp(24), context.dp(24), Gravity.TOP or Gravity.END).apply {
            topMargin = context.dp(16)
            marginEnd = context.dp(16)
        }
    }
    val handle = FrameLayout(context).apply {
        addView(chevron)
        layoutParams = FrameLayout.LayoutParams(context.dp(56), MATCH, Gravity.END)
        isClickable = true
        isFocusable = true
    }
    val adChoicesTab = FrameLayout(context)
    val adChoices = AdChoicesView(context).apply {
        layoutParams = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER)
    }
    adChoicesTab.addView(adChoices)
    band.addView(handle)
    outer.addView(band)

    // 2) The ad itself.
    val card = vertical(context)
    outer.addView(card)

    // One set of views for both states; only the arrangement changes:
    //   expanded  = media on top, info below      collapsed = media on the left, info on the right
    val content = LinearLayout(context).apply { layoutParams = linearParams(MATCH, WRAP) }
    card.addView(content)

    val expandedMediaHeight = mediaHeightFor(context, nativeAd, horizontalInsetDp = 20, maxDp = 200)
    val media = templateMedia(context, colors, MATCH, expandedMediaHeight)
    content.addView(media)

    // Info: icon + (headline / "Ad" badge, rating, store) / body / call-to-action.
    val info = vertical(context)
    val header = horizontal(context)
    val icon = templateIcon(context, colors, nativeAd, sizeDp = 48)
    val titleColumn = vertical(context, linearParams(0, WRAP, 1f))
    val headline = templateText(context, colors.title, 15f, bold = true).apply { text = nativeAd.headline }
    val metaRow = horizontal(context, linearParams(MATCH, WRAP) { topMargin = context.dp(4) })
    val rating = starRatingText(context, colors, nativeAd.starRating).apply {
        layoutParams = linearParams(WRAP, WRAP) { marginStart = context.dp(6) }
    }
    val store = templateText(context, colors.muted, 12f).apply {
        layoutParams = linearParams(WRAP, WRAP) { marginStart = context.dp(6) }
        bindOrHide(nativeAd.store)
    }
    // No rating/store (e.g. a non-app ad): show the advertiser on that line instead.
    val advertiser = templateText(context, colors.muted, 12f).apply {
        layoutParams = linearParams(WRAP, WRAP) { marginStart = context.dp(6) }
        val hasMeta = rating.visibility == View.VISIBLE || store.visibility == View.VISIBLE
        bindOrHide(if (hasMeta) null else nativeAd.advertiser)
    }
    metaRow.addView(adBadge(context, colors))
    metaRow.addView(rating)
    metaRow.addView(store)
    metaRow.addView(advertiser)
    titleColumn.addView(headline)
    titleColumn.addView(metaRow)
    header.addView(icon)
    header.addView(titleColumn)

    val body = templateText(context, colors.muted, 13f, maxLines = 2).apply { bindOrHide(nativeAd.body) }
    val cta = templateCta(context, colors, nativeAd.callToAction, fallback = "Install")
    info.addView(header)
    info.addView(body)
    content.addView(info)
    // Inside the info block the button sits beside the collapsed media; in the card, below everything.
    if (fullWidthCta) card.addView(cta) else info.addView(cta)

    adView.addView(outer)

    adView.headlineView = headline
    adView.callToActionView = cta
    adView.adChoicesView = adChoices
    if (body.visibility == View.VISIBLE) adView.bodyView = body
    if (rating.visibility == View.VISIBLE) adView.starRatingView = rating
    if (store.visibility == View.VISIBLE) adView.storeView = store
    if (advertiser.visibility == View.VISIBLE) adView.advertiserView = advertiser

    val hasIcon = icon.visibility == View.VISIBLE
    // The second design collapses to the small icon instead of the media, wherever that is allowed.
    val collapsesToIcon = fullWidthCta && hasIcon && !nativeAd.mediaContent.hasVideoContent
    // [showButton] is false once the user has collapsed the ad: the whole strip goes away, and
    // AdChoices moves from the strip into the header so it stays visible.
    fun applyState(expanded: Boolean, showButton: Boolean) {
        band.visibility = if (showButton) View.VISIBLE else View.GONE
        (adChoicesTab.parent as? ViewGroup)?.removeView(adChoicesTab)
        if (showButton) {
            adChoicesTab.layoutParams = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.START or Gravity.CENTER_VERTICAL)
                .apply { marginStart = context.dp(CARD_HORIZONTAL_PADDING_DP) }
            band.addView(adChoicesTab)
        } else {
            adChoicesTab.layoutParams = linearParams(WRAP, WRAP) { marginStart = context.dp(6) }
            header.addView(adChoicesTab)
        }

        val horizontalPadding = context.dp(CARD_HORIZONTAL_PADDING_DP)
        card.setPadding(horizontalPadding, if (showButton) 0 else context.dp(12), horizontalPadding, context.dp(10))

        val smallImage = !expanded && collapsesToIcon
        media.visibility = if (smallImage) View.GONE else View.VISIBLE
        // Beside the small icon the body continues the title column; otherwise it has its own row.
        (body.parent as? ViewGroup)?.removeView(body)
        if (smallImage) titleColumn.addView(body) else info.addView(body, info.indexOfChild(header) + 1)

        if (expanded) {
            content.orientation = LinearLayout.VERTICAL
            content.gravity = Gravity.TOP
            media.layoutParams = linearParams(MATCH, expandedMediaHeight)
            info.layoutParams = linearParams(MATCH, WRAP) { topMargin = context.dp(10) }
        } else {
            content.orientation = LinearLayout.HORIZONTAL
            content.gravity = Gravity.CENTER_VERTICAL
            media.layoutParams = linearParams(context.dp(MIN_MEDIA_DP), context.dp(MIN_MEDIA_DP))
            info.layoutParams = linearParams(0, WRAP, 1f) { marginStart = if (smallImage) 0 else context.dp(10) }
        }

        val showIcon = hasIcon && (expanded || smallImage)
        val iconSize = context.dp(if (smallImage) 64 else 48)
        icon.layoutParams = linearParams(iconSize, iconSize) { marginEnd = context.dp(10) }
        icon.visibility = if (showIcon) View.VISIBLE else View.GONE
        adView.iconView = if (showIcon) icon else null
        headline.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (expanded) 15f else 14f)
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (expanded) 13f else 12f)
        body.layoutParams = linearParams(MATCH, WRAP) { topMargin = context.dp(if (expanded) 8 else 6) }
        // With the button out of the info block there is room for more text beside the collapsed media.
        body.maxLines = if (!expanded && fullWidthCta && !smallImage) 4 else 2
        val largeCta = expanded || fullWidthCta
        cta.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (largeCta) 14f else 13f)
        cta.layoutParams = linearParams(MATCH, context.dp(if (largeCta) 44 else 34)) {
            topMargin = context.dp(if (largeCta) 12 else 8)
        }
        cta.background = roundedBackground(colors.primary, context.dp(if (largeCta) 12 else 10).toFloat())

        chevron.rotation = if (expanded) 0f else 180f
        handle.contentDescription = if (expanded) "Collapse ad" else "Expand ad"
        // Again after every change, so the SDK knows which asset views are on screen now.
        adView.registerNativeAd(nativeAd, if (smallImage) null else media)
    }

    // The scaffold reserves exactly the COLLAPSED height for the screen content, so the expanded ad
    // overlays it. Measured up front (the ad may open expanded), then kept in sync with real layouts.
    var reportedHeight = -1
    fun reportCollapsedHeight(height: Int) {
        if (height > 0 && height != reportedHeight) {
            reportedHeight = height
            onCollapsedHeightChange(height)
        }
    }
    applyState(expanded = false, showButton = false)
    adView.measure(
        View.MeasureSpec.makeMeasureSpec(context.resources.displayMetrics.widthPixels, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    )
    val collapsedHeight = adView.measuredHeight

    var expanded = !startCollapsed
    applyState(expanded, showButton = true)

    // Toggling slides the ad like a collapsible banner. Collapsing: slide the expanded ad down until
    // only the collapsed height shows, then swap the arrangement and drop the button. Expanding: swap first, then slide up
    // from the collapsed position (started in the layout listener, once the new height is known).
    var collapsing = false
    var expandFromHeight = 0
    adView.addOnLayoutChangeListener { v, _, top, _, bottom, _, _, _, _ ->
        val height = bottom - top
        if (!expanded) {
            reportCollapsedHeight(height)
        } else if (expandFromHeight in 1 until height) {
            v.translationY = (height - expandFromHeight).toFloat()
            expandFromHeight = 0
            v.slideTo(0f)
        }
    }
    handle.setOnClickListener {
        if (collapsing) return@setOnClickListener
        if (expanded) {
            collapsing = true
            adView.slideTo((adView.height - collapsedHeight).coerceAtLeast(0).toFloat()) {
                collapsing = false
                expanded = false
                applyState(expanded = false, showButton = false)
                adView.translationY = 0f
            }
        } else {
            expandFromHeight = adView.height
            expanded = true
            applyState(expanded = true, showButton = true)
        }
    }

    // Slide up from the bottom edge when the ad first appears, like a collapsible banner.
    adView.alpha = 0f
    adView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {
            v.removeOnAttachStateChangeListener(this)
            v.post {
                v.translationY = v.height.toFloat()
                v.alpha = 1f
                if (expanded) reportCollapsedHeight(collapsedHeight)
                v.slideTo(0f)
            }
        }

        override fun onViewDetachedFromWindow(v: View) = Unit
    })

    return adView
}

private fun View.slideTo(targetY: Float, onEnd: () -> Unit = {}) {
    animate()
        .translationY(targetY)
        .setDuration(300)
        .setInterpolator(DecelerateInterpolator())
        .withEndAction(onEnd)
        .start()
}
