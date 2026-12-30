package com.jeezpay.app

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.jeezpay.app.base.BaseFintechActivity

class InvoicesActivity : BaseFintechActivity() {

    private val bg = Color.rgb(245, 247, 251)
    private val textDark = Color.rgb(28, 36, 52)
    private val textMuted = Color.rgb(103, 112, 130)
    private val cardStroke = Color.rgb(224, 231, 240)
    private val blue = Color.rgb(0, 112, 224)

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.JeezPayTheme)
        super.onCreate(savedInstanceState)
        setContentView(buildContent())
    }

    private fun buildContent(): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(bg)
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(24))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val back = ImageView(this).apply {
            setImageResource(R.drawable.ic_back)
            setColorFilter(textDark)
            layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
            setOnClickListener { finish() }
        }

        val title = TextView(this).apply {
            text = "Invoices"
            textSize = 22f
            setTextColor(textDark)
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                marginStart = dp(12)
            }
        }

        header.addView(back)
        header.addView(title)
        root.addView(header)

        val subtitle = TextView(this).apply {
            text = "Pay a merchant invoice with your JeezPay balance. Enter the invoice number you were given."
            textSize = 14f
            setTextColor(textMuted)
            setLineSpacing(dp(2).toFloat(), 1.0f)
            setPadding(0, dp(12), 0, 0)
        }
        root.addView(subtitle)

        root.addView(space(22))

        root.addView(
            providerCard(
                badge = "NL",
                name = "Nile Live",
                detail = "Ticket invoices · enter the invoice number"
            ) {
                startActivity(Intent(this, NileLiveInvoiceActivity::class.java))
            }
        )

        val footer = TextView(this).apply {
            text = "More invoice providers will be added here soon."
            textSize = 13f
            setTextColor(textMuted)
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, 0)
        }
        root.addView(footer)

        scroll.addView(root)
        return scroll
    }

    private fun providerCard(
        badge: String,
        name: String,
        detail: String,
        onClick: () -> Unit
    ): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(18))
            background = rounded(Color.WHITE, dp(20), cardStroke, 1)
            elevation = dp(2).toFloat()
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

        val badgeView = TextView(this).apply {
            text = badge
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            background = rounded(blue, dp(14))
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(46))
        }

        val textWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                marginStart = dp(14)
            }
        }

        val nameView = TextView(this).apply {
            text = name
            textSize = 17f
            setTextColor(textDark)
            setTypeface(typeface, Typeface.BOLD)
        }

        val detailView = TextView(this).apply {
            text = detail
            textSize = 13f
            setTextColor(textMuted)
            setPadding(0, dp(3), 0, 0)
        }

        textWrap.addView(nameView)
        textWrap.addView(detailView)

        val chevron = TextView(this).apply {
            text = "›"
            textSize = 26f
            setTextColor(textMuted)
        }

        card.addView(badgeView)
        card.addView(textWrap)
        card.addView(chevron)
        return card
    }

    private fun space(heightDp: Int): TextView {
        return TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(heightDp)
            )
        }
    }

    private fun rounded(
        color: Int,
        radius: Int,
        strokeColor: Int? = null,
        strokeWidth: Int = 0
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
            if (strokeColor != null && strokeWidth > 0) {
                setStroke(dp(strokeWidth), strokeColor)
            }
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}
