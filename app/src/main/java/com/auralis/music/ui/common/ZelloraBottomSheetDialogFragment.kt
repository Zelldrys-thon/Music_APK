package com.auralis.music.ui.common

import android.app.Dialog
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.Interpolator
import android.view.animation.PathInterpolator
import androidx.core.view.doOnPreDraw
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment

/**
 * Base BottomSheetDialogFragment providing smooth OPEN (350ms scale + fade + vertical slide)
 * and CLOSE (260ms shrink + fade + slide down before removal) animations driven by
 * postOnAnimation + SystemClock.uptimeMillis so transitions stay smooth even when
 * device Animator Duration Scale is set to 0.0x.
 */
open class ZelloraBottomSheetDialogFragment : BottomSheetDialogFragment() {

    protected open val expandFullHeight: Boolean = false
    private var isAnimatingExit: Boolean = false
    private var hasPlayedEnter: Boolean = false
    private var activeTweenToken: Int = 0

    private val openInterpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    private val closeInterpolator = PathInterpolator(0.4f, 0f, 0.8f, 1f)

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val bottomSheetDialog = object : BottomSheetDialog(requireContext(), theme) {
            override fun cancel() {
                animateExitAndDismiss()
            }
        }
        bottomSheetDialog.window?.setWindowAnimations(0)
        bottomSheetDialog.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                animateExitAndDismiss()
                true
            } else {
                false
            }
        }
        return bottomSheetDialog
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (view as? ViewGroup)?.let { GlassGlintEffect.attach(it, viewLifecycleOwner) }

        if (!hasPlayedEnter) {
            hasPlayedEnter = true
            val density = view.resources.displayMetrics.density
            val startSlidePx = density * 68f
            view.alpha = 0f
            view.scaleX = 0.86f
            view.scaleY = 0.86f
            view.translationY = startSlidePx

            view.doOnPreDraw { root ->
                val backdrop = (dialog as? BottomSheetDialog)?.findViewById<View>(
                    com.google.android.material.R.id.touch_outside
                )
                backdrop?.alpha = 0f
                root.pivotX = root.width * 0.5f
                root.pivotY = root.height * 0.88f

                runFrameTween(
                    target = root,
                    durationMs = 350L,
                    interpolator = openInterpolator,
                    onUpdate = { eased ->
                        root.alpha = eased
                        val s = 0.86f + 0.14f * eased
                        root.scaleX = s
                        root.scaleY = s
                        root.translationY = startSlidePx * (1f - eased)
                        backdrop?.alpha = eased
                    },
                    onEnd = {
                        root.alpha = 1f
                        root.scaleX = 1f
                        root.scaleY = 1f
                        root.translationY = 0f
                        backdrop?.alpha = 1f
                    }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val sheetDialog = dialog as? BottomSheetDialog ?: return
        sheetDialog.window?.setWindowAnimations(0)

        val bottomSheet = sheetDialog.findViewById<View>(
            com.google.android.material.R.id.design_bottom_sheet
        ) ?: return

        if (expandFullHeight) {
            bottomSheet.layoutParams.height = ViewGroup.LayoutParams.MATCH_PARENT
            bottomSheet.setBackgroundColor(Color.TRANSPARENT)
        }

        val behavior = BottomSheetBehavior.from(bottomSheet)
        behavior.state = BottomSheetBehavior.STATE_EXPANDED
        behavior.skipCollapsed = true
    }

    override fun dismiss() {
        animateExitAndDismiss()
    }

    override fun dismissAllowingStateLoss() {
        animateExitAndDismiss()
    }

    protected open fun onExitAnimationFinished() {}

    protected fun animateExitAndDismiss() {
        if (isAnimatingExit || !isAdded) return
        val contentRoot = view
        val sheetDialog = dialog as? BottomSheetDialog
        val backdrop = sheetDialog?.findViewById<View>(
            com.google.android.material.R.id.touch_outside
        )

        if (contentRoot == null) {
            onExitAnimationFinished()
            super.dismissAllowingStateLoss()
            return
        }

        isAnimatingExit = true
        val density = contentRoot.resources.displayMetrics.density
        val endSlidePx = density * 68f
        val startAlpha = contentRoot.alpha
        val startScale = contentRoot.scaleX
        val startTransY = contentRoot.translationY
        val startBackdropAlpha = backdrop?.alpha ?: 1f

        contentRoot.pivotX = contentRoot.width * 0.5f
        contentRoot.pivotY = contentRoot.height * 0.88f

        runFrameTween(
            target = contentRoot,
            durationMs = 260L,
            interpolator = closeInterpolator,
            onUpdate = { eased ->
                contentRoot.alpha = startAlpha * (1f - eased)
                val s = startScale + (0.86f - startScale) * eased
                contentRoot.scaleX = s
                contentRoot.scaleY = s
                contentRoot.translationY = startTransY + (endSlidePx - startTransY) * eased
                backdrop?.alpha = startBackdropAlpha * (1f - eased)
            },
            onEnd = {
                if (isAdded) {
                    onExitAnimationFinished()
                    super.dismissAllowingStateLoss()
                }
            }
        )
    }

    private fun runFrameTween(
        target: View,
        durationMs: Long,
        interpolator: Interpolator,
        onUpdate: (Float) -> Unit,
        onEnd: () -> Unit
    ) {
        val token = ++activeTweenToken
        val startTime = SystemClock.uptimeMillis()

        val step = object : Runnable {
            override fun run() {
                if (token != activeTweenToken || !target.isAttachedToWindow) {
                    onEnd()
                    return
                }
                val elapsed = SystemClock.uptimeMillis() - startTime
                val rawProgress = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                val eased = interpolator.getInterpolation(rawProgress)
                onUpdate(eased)
                if (rawProgress < 1f) {
                    target.postOnAnimation(this)
                } else {
                    onEnd()
                }
            }
        }
        target.postOnAnimation(step)
    }
}
