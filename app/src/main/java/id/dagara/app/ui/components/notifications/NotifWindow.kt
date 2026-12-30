package id.dagara.app.ui.components.notifications

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import androidx.activity.ComponentDialog
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionContext
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import id.dagara.app.R
import id.dagara.app.ui.components.window.CountActivityIn
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlin.math.roundToInt

private const val ENTER_MILLIS = 240L
private const val EXIT_MILLIS = 160L
private const val SLIDE_DP = 14
private const val CORNER_DP = 16
private const val ELEVATION_DP = 10

/** Jendela pop up notif seluruh aplikasi; dipasang sekali di akar. */
@Composable
fun NotifHost(center: NotifCenter, anchor: NotifAnchor) {
    val shown by center.current.collectAsState()
    val activity = LocalActivity.current
    // Diputar atau tema HP diganti: yang sedang tampil dianggap selesai, tidak diulang.
    DisposableEffect(center, activity) {
        onDispose {
            if (activity?.isChangingConfigurations == true) center.current.value?.let { center.dismiss(it.id) }
        }
    }
    val current = shown ?: return
    key(current.id) { NotifWindow(current, anchor, onDismiss = { center.dismiss(current.id) }) }
}

/**
 * Jendela sendiri sebesar kartunya supaya terlihat di atas lembar dan dialog. Tidak bisa difokus (kunci kasir membangun ulang
 * jendelanya bila kehilangan fokus, dan papan ketik tidak tertutup), dan ketukan di luar kotaknya diteruskan ke halaman.
 */
@Composable
private fun NotifWindow(shown: ShownNotif, anchor: NotifAnchor, onDismiss: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val parent = rememberCompositionContext()
    val latest = rememberUpdatedState(shown)
    val dismiss = rememberUpdatedState(onDismiss)
    var dialog by remember { mutableStateOf<ComponentDialog?>(null) }

    DisposableEffect(activity) {
        val created = createNotifDialog(activity, parent, latest, dismiss)
        dialog = created
        onDispose { created.close(activity) }
    }

    val window = dialog?.window ?: return
    CountActivityIn(window)

    val colors = rememberDagaraColors()
    val density = LocalDensity.current
    val area = anchor.area
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val placement = with(density) {
        notifPlacement(
            screenWidthDp = screenWidthDp,
            contentLeftDp = area?.leftPx?.toDp()?.value?.roundToInt(),
            contentWidthDp = area?.widthPx?.toDp()?.value?.roundToInt(),
            isShortHeader = area?.isShortHeader == true,
        )
    }
    SideEffect {
        val scale = density.density
        window.attributes = window.attributes.apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = (placement.left.coerceAtLeast(0) * scale).roundToInt()
            y = (placement.top * scale).roundToInt()
            width = (placement.width * scale).roundToInt()
            height = WindowManager.LayoutParams.WRAP_CONTENT
        }
        window.setBackgroundDrawable(
            GradientDrawable().apply {
                setColor(colors.notif.toArgb())
                cornerRadius = CORNER_DP * scale
            },
        )
        window.setElevation(ELEVATION_DP * scale)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.decorView.outlineSpotShadowColor = colors.bayanganNotif.toArgb()
            window.decorView.outlineAmbientShadowColor = colors.bayanganNotif.toArgb()
        }
    }

    // TalkBack: jendela yang tidak bisa difokus tidak selalu dibacakan sendiri.
    LaunchedEffect(shown.id, shown.revision) {
        @Suppress("DEPRECATION")
        window.decorView.announceForAccessibility(listOfNotNull(shown.notif.title, shown.notif.detail).joinToString(". "))
    }
}

private fun createNotifDialog(
    activity: Activity,
    parent: CompositionContext,
    shown: State<ShownNotif>,
    onDismiss: State<() -> Unit>,
): ComponentDialog {
    val dialog = ComponentDialog(activity, R.style.Theme_Dagara_NotifWindow)
    val window = requireNotNull(dialog.window)
    window.configureAsNotif()
    dialog.setCancelable(false)
    val view = ComposeView(activity).apply {
        setParentCompositionContext(parent)
        setContent {
            NotifCard(notif = shown.value.notif, colors = rememberDagaraColors(), onDismiss = onDismiss.value)
        }
    }
    dialog.setContentView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    val slide = SLIDE_DP * activity.resources.displayMetrics.density
    window.decorView.run {
        alpha = 0f
        translationY = -slide
    }
    dialog.show()
    window.decorView.animateNotif(alpha = 1f, translationY = 0f, millis = ENTER_MILLIS)
    return dialog
}

/** Dipasang sebelum jendelanya tampil, jadi fokus tidak pernah berpindah. */
internal fun Window.configureAsNotif() {
    addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
    clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
}

private fun View.animateNotif(alpha: Float, translationY: Float, millis: Long, onEnd: (() -> Unit)? = null) {
    // Animasi View mengikuti skala animasi sistem: bila dimatikan, langsung ke akhirnya.
    animate()
        .alpha(alpha)
        .translationY(translationY)
        .setDuration(if (isReduceMotionEnabled(context)) 0L else millis)
        .setInterpolator(if (onEnd == null) DecelerateInterpolator() else AccelerateInterpolator())
        .withEndAction { onEnd?.invoke() }
        .start()
}

private fun ComponentDialog.close(activity: Activity) {
    val decor = window?.decorView
    if (decor == null || activity.isFinishing || activity.isDestroyed || activity.isChangingConfigurations) {
        dismiss()
        return
    }
    val slide = SLIDE_DP * activity.resources.displayMetrics.density
    decor.animateNotif(alpha = 0f, translationY = -slide, millis = EXIT_MILLIS) { runCatching { dismiss() } }
}
