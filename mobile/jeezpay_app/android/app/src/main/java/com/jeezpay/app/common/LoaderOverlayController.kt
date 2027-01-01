package com.jeezpay.app.common

import android.view.View
import com.airbnb.lottie.LottieAnimationView
import com.airbnb.lottie.LottieDrawable
import com.jeezpay.app.R

/**
 * Controls the shared blocking loader (sendLoadingDim + loadingLottie) that a
 * layout opts into with `<include layout="@layout/view_loader_overlay" />`.
 *
 * The views are optional: activities whose layout does not include the overlay
 * get no-ops instead of a NullPointerException in onCreate().
 */
class LoaderOverlayController(
    root: View
) {
    private val dim: View? = root.findViewById(R.id.sendLoadingDim)
    private val lottie: LottieAnimationView? = root.findViewById(R.id.loadingLottie)

    init {
        lottie?.repeatCount = LottieDrawable.INFINITE
        lottie?.speed = 1.0f

        dim?.elevation = 20f
        lottie?.elevation = 21f
    }

    fun show() {
        val dimView = dim ?: return
        val lottieView = lottie ?: return

        dimView.visibility = View.VISIBLE
        lottieView.visibility = View.VISIBLE

        if (!lottieView.isAnimating) {
            lottieView.playAnimation()
        }
    }

    fun hide() {
        lottie?.cancelAnimation()
        lottie?.visibility = View.GONE
        dim?.visibility = View.GONE
    }

    fun setVisible(visible: Boolean) {
        if (visible) show() else hide()
    }
}
