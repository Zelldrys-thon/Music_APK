package com.auralis.music.ui.common

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator

object UiAnimations {

    fun isReducedMotion(context: Context): Boolean {
        return try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun applyPressFeedback(view: View, scaleDown: Float = 0.96f) {
        view.setOnTouchListener { v, event ->
            if (isReducedMotion(v.context)) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate()
                        .scaleX(scaleDown)
                        .scaleY(scaleDown)
                        .alpha(0.9f)
                        .setDuration(120)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .setDuration(160)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }
            }
            false
        }
    }

    fun fadeSlideIn(view: View, delayMs: Long = 0L, translationYDp: Float = 14f) {
        if (isReducedMotion(view.context)) {
            view.alpha = 1f
            view.translationY = 0f
            return
        }
        val density = view.resources.displayMetrics.density
        view.alpha = 0f
        view.translationY = translationYDp * density
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(delayMs)
            .setDuration(240)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    fun animateArtworkChange(view: View) {
        if (isReducedMotion(view.context)) {
            view.scaleX = 1f
            view.scaleY = 1f
            view.alpha = 1f
            return
        }
        view.scaleX = 0.94f
        view.scaleY = 0.94f
        view.alpha = 0.65f
        view.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(260)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    fun startSkeletonPulse(view: View): ObjectAnimator? {
        if (isReducedMotion(view.context)) return null
        val alphaHolder = PropertyValuesHolder.ofFloat(View.ALPHA, 0.35f, 0.85f)
        return ObjectAnimator.ofPropertyValuesHolder(view, alphaHolder).apply {
            duration = 850L
            repeatMode = ObjectAnimator.REVERSE
            repeatCount = ObjectAnimator.INFINITE
            start()
        }
    }
}
