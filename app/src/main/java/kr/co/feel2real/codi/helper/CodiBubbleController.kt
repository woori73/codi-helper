/*
 * 코디 도우미 (Codi Helper) — a modified version of Mobilerun Portal.
 * Mobilerun Portal: Copyright (C) 2025 Niels Schmidt.
 * Modifications: Copyright (C) 2026 Feel2Real (woori73/codi-helper).
 * Licensed under the GNU Affero General Public License v3.0 (see LICENSE).
 */
package kr.co.feel2real.codi.helper

import android.accessibilityservice.AccessibilityService
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.mobilerun.portal.BuildConfig
import com.mobilerun.portal.R
import com.mobilerun.portal.codi.CodiBubbleReason
import com.mobilerun.portal.codi.CodiBubbleState
import com.mobilerun.portal.codi.CodiCrashGuard
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Small round Codi character floating over other apps while Codi controls the phone (TASK) or while the person
 * is in a voice call with Codi and left the Codi app (CALL). Tap = back to Codi, drag = move (snaps to an edge).
 *
 * Drawn as the accessibility service's own TYPE_ACCESSIBILITY_OVERLAY window: no SYSTEM_ALERT_WINDOW needed.
 * It never takes focus, is left out of the accessibility tree the agent reads (only application/system windows are
 * read, see AccessibilityRootResolver), is hidden during screenshots, and lets touches pass through while an
 * injected tap/swipe runs so it can never swallow a gesture the automation needs.
 *
 * Public methods are safe from any thread; all view and state work runs on the main thread.
 *
 * It must never take the accessibility service down (a crash there can leave the 「코디 도우미」 accessibility switch
 * off, and then every phone action fails): every block is guarded, and on the first error the bubble switches itself
 * off for this app version ([disable]) while phone control keeps working.
 */
class CodiBubbleController(private val service: AccessibilityService) {
    private val main = Handler(Looper.getMainLooper())
    private val windowManager by lazy { service.getSystemService(Context.WINDOW_SERVICE) as WindowManager }
    private val state = CodiBubbleState(BuildConfig.CODI_PACKAGE)
    private val prefs by lazy { service.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    /** True after an error (or a crash in an earlier run of this version): the bubble stays off, nothing else changes. */
    @Volatile
    var disabled: Boolean = isDisabled(service)
        private set

    private var root: LinearLayout? = null
    private var label: TextView? = null
    private var ring: View? = null
    private var pulse: AnimatorSet? = null
    private var params: WindowManager.LayoutParams? = null
    private var shownReason: CodiBubbleReason? = null
    private var captureHolds = 0
    private var passThroughUntil = 0L
    private val refreshRunnable = Runnable { guard { refresh() } }
    private val passThroughEnd = Runnable { guard { endPassThrough() } }

    /** A command from the Codi server (worker thread). Gestures wait until touches pass through the bubble. */
    fun onRemoteCommand(method: String, params: JSONObject) {
        if (disabled) return
        val passMs = CodiBubbleState.gesturePassThroughMs(method, params.optInt("duration", DEFAULT_SWIPE_MS))
        runOnMain(wait = passMs != null) {
            if (state.onRemoteCommand(method, now())) refresh()
            if (passMs != null) startPassThrough(passMs)
        }
    }

    fun show(reason: CodiBubbleReason) = runOnMain {
        if (disabled) return@runOnMain
        // Seed the foreground app so a SHOW sent while Codi is still in front stays hidden until the person leaves.
        state.onForegroundApp(service.rootInActiveWindow?.packageName?.toString())
        state.show(reason, now())
        refresh()
    }

    fun hide(reason: CodiBubbleReason?) = runOnMain {
        state.hide(reason)
        refresh()
    }

    /** Confirmed foreground application from accessibility window events. */
    fun onForegroundApp(packageName: String?) = runOnMain {
        if (disabled) return@runOnMain
        state.onForegroundApp(packageName)
        refresh()
    }

    /** Screenshots for the agent must not contain the bubble. Pair every call with [restoreAfterCapture]. */
    fun hideForCapture() = if (disabled) Unit else runOnMain(wait = true) {
        captureHolds++
        root?.visibility = View.INVISIBLE
    }

    fun restoreAfterCapture() = runOnMain {
        captureHolds = (captureHolds - 1).coerceAtLeast(0)
        if (captureHolds == 0) root?.visibility = View.VISIBLE
    }

    fun destroy() = runOnMain {
        state.hide(null)
        main.removeCallbacks(refreshRunnable)
        main.removeCallbacks(passThroughEnd)
        detach()
    }

    private fun refresh() {
        main.removeCallbacks(refreshRunnable)
        if (disabled) {
            detach()
            return
        }
        val now = now()
        val reason = state.visibleReason(now)
        if (reason == null) detach() else attach(reason)
        state.nextExpiryDelay(now)?.let { main.postDelayed(refreshRunnable, it + 50) }
    }

    private fun attach(reason: CodiBubbleReason) {
        if (root == null) {
            val view = buildView()
            val lp = layoutParams()
            try {
                windowManager.addView(view, lp)
            } catch (e: Exception) {
                Log.w(TAG, "Could not show Codi bubble", e)
                return
            }
            root = view
            params = lp
            if (captureHolds > 0) view.visibility = View.INVISIBLE
        }
        if (shownReason != reason) {
            shownReason = reason
            val call = reason == CodiBubbleReason.CALL
            label?.visibility = if (call) View.VISIBLE else View.GONE
            ring?.background = ringDrawable(if (call) CALL_COLOR else TASK_COLOR)
            root?.contentDescription = service.getString(
                if (call) R.string.codi_bubble_call_description else R.string.codi_bubble_task_description,
            )
            startPulse()
        }
    }

    private fun detach() {
        pulse?.cancel()
        pulse = null
        root?.let { view ->
            try {
                windowManager.removeView(view)
            } catch (e: Exception) {
                Log.w(TAG, "Could not remove Codi bubble", e)
            }
        }
        root = null
        label = null
        ring = null
        params = null
        shownReason = null
    }

    private fun startPassThrough(ms: Long) {
        passThroughUntil = maxOf(passThroughUntil, now() + ms)
        setTouchable(false)
        main.removeCallbacks(passThroughEnd)
        main.postDelayed(passThroughEnd, passThroughUntil - now())
    }

    private fun endPassThrough() {
        if (now() < passThroughUntil) {
            main.postDelayed(passThroughEnd, passThroughUntil - now())
            return
        }
        setTouchable(true)
    }

    private fun setTouchable(touchable: Boolean) {
        val view = root ?: return
        val lp = params ?: return
        val flags = if (touchable) lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        else lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        if (flags == lp.flags) return
        lp.flags = flags
        try {
            windowManager.updateViewLayout(view, lp)
        } catch (e: Exception) {
            Log.w(TAG, "Could not update Codi bubble", e)
        }
    }

    private fun layoutParams(): WindowManager.LayoutParams {
        val metrics = service.resources.displayMetrics
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        lp.gravity = Gravity.TOP or Gravity.START
        val onLeft = prefs.getBoolean(KEY_LEFT, false)
        lp.x = if (onLeft) edgeMargin() else metrics.widthPixels - dp(BUBBLE_DP) - edgeMargin()
        lp.y = prefs.getInt(KEY_Y, (metrics.heightPixels * 0.4f).toInt())
            .coerceIn(0, (metrics.heightPixels - dp(BUBBLE_DP + 24)).coerceAtLeast(0))
        if (passThroughUntil > now()) lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        return lp
    }

    private fun buildView(): LinearLayout {
        val context: Context = service
        val circle = FrameLayout(context)
        val ringView = View(context)
        circle.addView(ringView, FrameLayout.LayoutParams(dp(BUBBLE_DP), dp(BUBBLE_DP)))
        val face = ImageView(context).apply {
            setImageResource(R.drawable.codi_bubble_character)
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
            setPadding(dp(2), dp(2), dp(2), dp(2))
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
            clipToOutline = true
            elevation = dp(4).toFloat()
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        circle.addView(face, FrameLayout.LayoutParams(dp(FACE_DP), dp(FACE_DP), Gravity.CENTER))

        val callLabel = TextView(context).apply {
            setText(R.string.codi_bubble_call_label)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setPadding(dp(6), dp(1), dp(6), dp(1))
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(CALL_COLOR)
            }
            visibility = View.GONE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(circle)
            addView(callLabel, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = -dp(6) })
            setOnTouchListener(DragOrTap())
        }
        ring = ringView
        label = callLabel
        return container
    }

    private fun startPulse() {
        val view = ring ?: return
        pulse?.cancel()
        val scaleX = ObjectAnimator.ofFloat(view, View.SCALE_X, 0.8f, 1.0f)
        val scaleY = ObjectAnimator.ofFloat(view, View.SCALE_Y, 0.8f, 1.0f)
        val alpha = ObjectAnimator.ofFloat(view, View.ALPHA, 0.7f, 0f)
        listOf(scaleX, scaleY, alpha).forEach {
            it.repeatCount = ValueAnimator.INFINITE
            it.repeatMode = ValueAnimator.RESTART
        }
        pulse = AnimatorSet().apply {
            duration = PULSE_MS
            playTogether(scaleX, scaleY, alpha)
            start()
        }
    }

    private fun ringDrawable(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private inner class DragOrTap : View.OnTouchListener {
        private val slop = ViewConfiguration.get(service).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var downAt = 0L
        private var dragging = false

        override fun onTouch(view: View, event: MotionEvent): Boolean = try {
            handle(view, event)
        } catch (e: Throwable) {
            disable(e)
            false
        }

        private fun handle(view: View, event: MotionEvent): Boolean {
            val lp = params ?: return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    downAt = SystemClock.uptimeMillis()
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) dragging = true
                    if (dragging) {
                        lp.x = startX + dx.toInt()
                        lp.y = (startY + dy.toInt()).coerceAtLeast(0)
                        update(view, lp)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val longPress = SystemClock.uptimeMillis() - downAt >= ViewConfiguration.getLongPressTimeout()
                    if (dragging) snapToEdge(view, lp)
                    else if (!longPress) openCodi()
                }
                MotionEvent.ACTION_CANCEL -> if (dragging) snapToEdge(view, lp)
            }
            return true
        }

        private fun snapToEdge(view: View, lp: WindowManager.LayoutParams) {
            val width = service.resources.displayMetrics.widthPixels
            val onLeft = lp.x + view.width / 2 < width / 2
            lp.x = if (onLeft) edgeMargin() else width - view.width - edgeMargin()
            update(view, lp)
            prefs.edit().putBoolean(KEY_LEFT, onLeft).putInt(KEY_Y, lp.y).apply()
        }

        private fun update(view: View, lp: WindowManager.LayoutParams) {
            try {
                windowManager.updateViewLayout(view, lp)
            } catch (e: Exception) {
                Log.w(TAG, "Could not move Codi bubble", e)
            }
        }
    }

    /** Brings the Codi app (its existing task, e.g. the call screen) to the front. */
    private fun openCodi() {
        val intent = service.packageManager.getLaunchIntentForPackage(BuildConfig.CODI_PACKAGE)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return
        try {
            service.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Could not open Codi", e)
        }
    }

    private fun runOnMain(wait: Boolean = false, block: () -> Unit) {
        val guarded = { guard(block) }
        try {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                guarded()
                return
            }
            if (!wait) {
                main.post(guarded)
                return
            }
            val done = CountDownLatch(1)
            main.post {
                try {
                    guarded()
                } finally {
                    done.countDown()
                }
            }
            done.await(MAIN_WAIT_MS, TimeUnit.MILLISECONDS)
        } catch (e: Throwable) {
            disable(e)
        }
    }

    /** Runs bubble work; any error switches the bubble off instead of crashing the accessibility service. */
    private fun guard(block: () -> Unit) {
        try {
            block()
        } catch (e: Throwable) {
            disable(e)
        }
    }

    private fun disable(error: Throwable) {
        if (!disabled) Log.e(TAG, "Codi bubble switched off after an error; phone control keeps working", error)
        disabled = true
        try {
            markDisabled(service)
        } catch (_: Throwable) {
        }
        try {
            if (Looper.myLooper() == Looper.getMainLooper()) detach() else main.post { runCatching { detach() } }
        } catch (_: Throwable) {
        }
    }

    private fun edgeMargin() = dp(4)

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), service.resources.displayMetrics,
    ).toInt()

    private fun now() = SystemClock.elapsedRealtime()

    companion object {
        private const val TAG = "CodiBubble"
        private const val PREFS = "codi_bubble"
        private const val KEY_DISABLED_VERSION = "disabled_version"

        /** Bubble switched off for this app version after an error (a newer version tries again). */
        fun isDisabled(context: Context): Boolean = try {
            CodiCrashGuard.bubbleDisabled(
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getInt(KEY_DISABLED_VERSION, CodiCrashGuard.NONE),
                BuildConfig.VERSION_CODE,
            )
        } catch (_: Throwable) {
            false
        }

        /** Persisted synchronously: also called from the uncaught-exception handler just before the process dies. */
        fun markDisabled(context: Context) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt(KEY_DISABLED_VERSION, BuildConfig.VERSION_CODE)
                .commit()
        }
        private const val KEY_LEFT = "left"
        private const val KEY_Y = "y"
        private const val BUBBLE_DP = 64
        private const val FACE_DP = 52
        private const val PULSE_MS = 1400L
        private const val MAIN_WAIT_MS = 300L
        private const val DEFAULT_SWIPE_MS = 300
        private val TASK_COLOR = Color.argb(150, 31, 163, 122)
        private val CALL_COLOR = Color.argb(200, 232, 84, 84)
    }
}
