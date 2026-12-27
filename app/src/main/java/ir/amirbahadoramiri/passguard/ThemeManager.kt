package ir.amirbahadoramiri.passguard

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewAnimationUtils
import android.view.ViewGroup
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import androidx.appcompat.app.AppCompatDelegate
import kotlin.math.hypot
import kotlin.math.max

/** Persists the chosen day/night mode and animates both directions like KalaYar. */
object ThemeManager {

    private const val PREFS = "passguard_theme"
    private const val KEY_MODE = "night_mode"

    private data class Reveal(val bitmap: Bitmap, val cx: Int, val cy: Int)

    private var pendingReveal: Reveal? = null

    fun applySavedMode(context: Context) {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_MODE, Int.MIN_VALUE)
        if (saved != Int.MIN_VALUE) AppCompatDelegate.setDefaultNightMode(saved)
    }

    fun isNight(context: Context): Boolean {
        val mode = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        return when (mode) {
            AppCompatDelegate.MODE_NIGHT_YES -> true
            AppCompatDelegate.MODE_NIGHT_NO -> false
            else -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                Configuration.UI_MODE_NIGHT_YES
        }
    }

    fun prepareReveal(context: Context, decorView: View, anchor: View, goingNight: Boolean) {
        val width = decorView.width
        val height = decorView.height
        if (width <= 0 || height <= 0) return
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
        decorView.draw(Canvas(bitmap))
        val anchorPosition = IntArray(2).also(anchor::getLocationInWindow)
        val decorPosition = IntArray(2).also(decorView::getLocationInWindow)
        pendingReveal?.bitmap?.takeIf { !it.isRecycled }?.recycle()
        pendingReveal = Reveal(
            bitmap = bitmap,
            cx = anchorPosition[0] - decorPosition[0] + anchor.width / 2,
            cy = anchorPosition[1] - decorPosition[1] + anchor.height / 2
        )
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(
                KEY_MODE,
                if (goingNight) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
            .apply()
    }

    fun applyMode(context: Context) {
        val mode = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    /** To night: old screen shrinks into the toggle. Back to day: new screen blooms out of it. */
    fun playPendingReveal(decorView: ViewGroup) {
        val reveal = pendingReveal ?: return
        pendingReveal = null
        if (isNight(decorView.context)) {
            playToNight(decorView, reveal)
        } else {
            playToDay(decorView, reveal)
        }
    }

    private fun playToNight(decorView: ViewGroup, reveal: Reveal) {
        val background = newBackground(decorView, reveal.bitmap)
        decorView.addView(
            background,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        background.post {
            if (background.parent == null) {
                recycle(reveal)
                return@post
            }
            val width = max(background.width, 1)
            val height = max(background.height, 1)
            val cx = reveal.cx.coerceIn(0, width - 1)
            val cy = reveal.cy.coerceIn(0, height - 1)
            val finalRadius = hypot(
                max(cx, width - cx).toDouble(),
                max(cy, height - cy).toDouble()
            ).toFloat()
            val animation = ViewAnimationUtils.createCircularReveal(
                background,
                cx,
                cy,
                finalRadius,
                0f
            )
            animation.duration = 800L
            animation.interpolator = DecelerateInterpolator()
            background.animate()
                .alpha(0f)
                .setDuration(800L)
                .setInterpolator(DecelerateInterpolator())
                .start()
            animation.addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    decorView.removeView(background)
                    background.setImageDrawable(null)
                    recycle(reveal)
                }
            })
            animation.start()
        }
    }

    private fun playToDay(decorView: ViewGroup, reveal: Reveal) {
        val container = decorView.findViewById<ViewGroup>(android.R.id.content) ?: decorView
        val root = decorView.findViewById<View>(R.id.main)
        if (root == null) {
            recycle(reveal)
            return
        }
        val background = newBackground(decorView, reveal.bitmap)
        container.addView(
            background,
            0,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        // Hold the new screen hidden until the reveal clip is ready, otherwise one frame flashes new content.
        root.visibility = View.INVISIBLE
        root.post {
            if (background.parent == null) {
                root.visibility = View.VISIBLE
                recycle(reveal)
                return@post
            }
            val decorPosition = IntArray(2).also(decorView::getLocationInWindow)
            val rootPosition = IntArray(2).also(root::getLocationInWindow)
            val width = max(root.width, 1)
            val height = max(root.height, 1)
            val cx = (reveal.cx - (rootPosition[0] - decorPosition[0])).coerceIn(0, width - 1)
            val cy = (reveal.cy - (rootPosition[1] - decorPosition[1])).coerceIn(0, height - 1)
            val finalRadius = hypot(
                max(cx, width - cx).toDouble(),
                max(cy, height - cy).toDouble()
            ).toFloat()
            val animation = ViewAnimationUtils.createCircularReveal(root, cx, cy, 0f, finalRadius)
            animation.duration = 800L
            animation.interpolator = AccelerateInterpolator()
            animation.addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    container.removeView(background)
                    background.setImageDrawable(null)
                    recycle(reveal)
                    root.visibility = View.VISIBLE
                }
            })
            root.visibility = View.VISIBLE
            animation.start()
        }
    }

    private fun newBackground(decorView: ViewGroup, bitmap: Bitmap) = ImageView(decorView.context).apply {
        setImageBitmap(bitmap)
        scaleType = ImageView.ScaleType.FIT_XY
        isClickable = true
    }

    private fun recycle(reveal: Reveal) {
        if (!reveal.bitmap.isRecycled) reveal.bitmap.recycle()
    }
}
