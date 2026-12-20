package app.getknit.knit.ui.custom

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * Pure geometry/physics helpers for [SwipeBackWebViewContainer] (JVM-unit-testable).
 */
internal object NativeSwipeBackMath {
    const val COMMIT_PROGRESS_THRESHOLD = 0.30f
    const val COMMIT_VELOCITY_DP_PER_SEC = 550f
    const val EDGE_ZONE_DP = 44f

    fun isInLeadingEdge(
        x: Float,
        width: Float,
        edgeZonePx: Float,
        isRtl: Boolean,
    ): Boolean {
        if (width <= 0f) return false
        return if (isRtl) {
            x >= (width - edgeZonePx)
        } else {
            x <= edgeZonePx
        }
    }

    fun clampTranslation(
        rawDx: Float,
        width: Float,
        isRtl: Boolean,
    ): Float {
        if (width <= 0f) return 0f
        return if (isRtl) {
            rawDx.coerceIn(-width, 0f)
        } else {
            rawDx.coerceIn(0f, width)
        }
    }

    fun shouldCommit(
        progress: Float,
        velocityPxPerSec: Float,
        velocityThresholdPxPerSec: Float,
        isRtl: Boolean,
    ): Boolean {
        if (progress >= COMMIT_PROGRESS_THRESHOLD) return true
        return if (isRtl) {
            velocityPxPerSec <= -velocityThresholdPxPerSec
        } else {
            velocityPxPerSec >= velocityThresholdPxPerSec
        }
    }
}

/**
 * Fixed-coordinate native container that wraps the chat [android.webkit.WebView] and drives
 * 1:1 edge swipe-back directly on the UI thread at display refresh rate (60/90/120Hz).
 *
 * Because this container NEVER translates (`this.translationX == 0f`), `MotionEvent.x` always
 * remains in fixed screen-aligned coordinates while only the child WebView translates —
 * completely eliminating the WebView `clientX` coordinate-feedback oscillation jitter.
 */
class SwipeBackWebViewContainer(
    context: Context,
) : FrameLayout(context) {
    var swipeEnabled: Boolean = false
    var isRtlLayout: Boolean = false
    var onSwipeProgress: ((active: Boolean, offsetFraction: Float, progress: Float) -> Unit)? = null
    var onCommitBack: (() -> Unit)? = null

    init {
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
    }

    private var childWebView: View? = null
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val density = context.resources.displayMetrics.density
    private val edgeZonePx = NativeSwipeBackMath.EDGE_ZONE_DP * density
    private val commitVelocityPx = NativeSwipeBackMath.COMMIT_VELOCITY_DP_PER_SEC * density

    private var trackingEdge = false
    private var dragging = false
    private var downX = 0f
    private var downY = 0f
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var velocityTracker: VelocityTracker? = null
    private var settleAnimator: ValueAnimator? = null

    fun attachWebView(webView: View) {
        if (childWebView === webView && webView.parent === this) return
        cancelSettleAnimation()
        removeAllViews()
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.translationX = 0f
        addView(
            webView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        childWebView = webView
    }

    fun resetSwipeImmediate() {
        cancelSettleAnimation()
        trackingEdge = false
        dragging = false
        activePointerId = MotionEvent.INVALID_POINTER_ID
        recycleVelocityTracker()
        childWebView?.translationX = 0f
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        val wv = childWebView ?: return false
        if (!swipeEnabled || wv.visibility != View.VISIBLE || width <= 0) {
            if (dragging || trackingEdge) {
                resetSwipeImmediate()
                onSwipeProgress?.invoke(false, 0f, 0f)
            }
            return false
        }

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelSettleAnimation()
                val x = ev.x
                val y = ev.y
                trackingEdge = NativeSwipeBackMath.isInLeadingEdge(x, width.toFloat(), edgeZonePx, isRtlLayout)
                dragging = false
                if (trackingEdge) {
                    downX = x
                    downY = y
                    activePointerId = ev.getPointerId(0)
                    recycleVelocityTracker()
                    velocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
                }
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                if (!trackingEdge) return false
                val idx = ev.findPointerIndex(activePointerId)
                if (idx < 0) return false
                velocityTracker?.addMovement(ev)
                val dx = ev.getX(idx) - downX
                val dy = ev.getY(idx) - downY
                val movingInBackDir = if (isRtlLayout) dx < -touchSlop else dx > touchSlop
                if (movingInBackDir && abs(dx) > abs(dy) * 1.25f) {
                    dragging = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    applyDragDx(dx)
                    return true
                }
                if (abs(dy) > touchSlop * 1.3f || (if (isRtlLayout) dx > touchSlop else dx < -touchSlop)) {
                    trackingEdge = false
                    recycleVelocityTracker()
                }
                return false
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                trackingEdge = false
                dragging = false
                activePointerId = MotionEvent.INVALID_POINTER_ID
                recycleVelocityTracker()
                return false
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!dragging) return super.onTouchEvent(event)
        velocityTracker?.addMovement(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val idx = event.findPointerIndex(activePointerId)
                if (idx >= 0) {
                    val dx = event.getX(idx) - downX
                    applyDragDx(dx)
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val w = width.toFloat().coerceAtLeast(1f)
                val currentTx = childWebView?.translationX ?: 0f
                val progress = (abs(currentTx) / w).coerceIn(0f, 1f)
                val vx =
                    velocityTracker?.let {
                        it.computeCurrentVelocity(1000)
                        it.getXVelocity(activePointerId)
                    } ?: 0f
                val commit =
                    event.actionMasked == MotionEvent.ACTION_UP &&
                        NativeSwipeBackMath.shouldCommit(progress, vx, commitVelocityPx, isRtlLayout)

                dragging = false
                trackingEdge = false
                activePointerId = MotionEvent.INVALID_POINTER_ID
                recycleVelocityTracker()
                animateSettle(commit = commit)
                return true
            }
        }
        return true
    }

    private fun applyDragDx(rawDx: Float) {
        val wv = childWebView ?: return
        val w = width.toFloat().coerceAtLeast(1f)
        val tx = NativeSwipeBackMath.clampTranslation(rawDx, w, isRtlLayout)
        wv.translationX = tx
        val fraction = (tx / w).coerceIn(-1f, 1f)
        val progress = abs(fraction).coerceIn(0f, 1f)
        onSwipeProgress?.invoke(true, fraction, progress)
    }

    private fun animateSettle(commit: Boolean) {
        val wv = childWebView ?: return
        val w = width.toFloat().coerceAtLeast(1f)
        val startTx = wv.translationX
        val endTx =
            if (commit) {
                if (isRtlLayout) -w else w
            } else {
                0f
            }
        cancelSettleAnimation()
        settleAnimator =
            ValueAnimator.ofFloat(startTx, endTx).apply {
                duration = if (commit) 185L else 170L
                interpolator = DecelerateInterpolator(1.8f)
                addUpdateListener { anim ->
                    val tx = anim.animatedValue as Float
                    wv.translationX = tx
                    val fraction = (tx / w).coerceIn(-1f, 1f)
                    val progress = abs(fraction).coerceIn(0f, 1f)
                    onSwipeProgress?.invoke(true, fraction, progress)
                }
                addListener(
                    object : AnimatorListenerAdapter() {
                        private var cancelled = false

                        override fun onAnimationCancel(animation: Animator) {
                            cancelled = true
                        }

                        override fun onAnimationEnd(animation: Animator) {
                            settleAnimator = null
                            if (cancelled) return
                            if (commit) {
                                wv.visibility = View.INVISIBLE
                                wv.translationX = 0f
                                onCommitBack?.invoke()
                                onSwipeProgress?.invoke(false, 0f, 0f)
                            } else {
                                wv.translationX = 0f
                                onSwipeProgress?.invoke(false, 0f, 0f)
                            }
                        }
                    },
                )
                start()
            }
    }

    private fun cancelSettleAnimation() {
        settleAnimator?.cancel()
        settleAnimator = null
    }

    private fun recycleVelocityTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }

    override fun onDetachedFromWindow() {
        cancelSettleAnimation()
        recycleVelocityTracker()
        super.onDetachedFromWindow()
    }
}
