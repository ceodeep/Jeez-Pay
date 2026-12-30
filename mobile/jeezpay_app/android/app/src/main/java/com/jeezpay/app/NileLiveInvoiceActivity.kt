package com.jeezpay.app

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.jeezpay.app.base.BaseFintechActivity
import com.jeezpay.app.network.ApiClient
import com.jeezpay.app.network.ApiResult
import com.jeezpay.app.network.AppError
import com.jeezpay.app.network.dto.InvoiceDto
import com.jeezpay.app.network.dto.ResolveInvoiceRequest
import com.jeezpay.app.network.safeApiCall
import com.jeezpay.app.storage.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NileLiveInvoiceActivity : BaseFintechActivity() {

    private lateinit var input: EditText
    private lateinit var btnCheck: MaterialButton
    private lateinit var resultCard: LinearLayout
    private lateinit var tvStatus: TextView
    private lateinit var tvEvent: TextView
    private lateinit var tvMeta: TextView
    private lateinit var tvItems: TextView
    private lateinit var tvAmount: TextView
    private lateinit var tvInvoiceNumber: TextView
    private lateinit var tvHint: TextView
    private lateinit var btnPay: MaterialButton

    private var currentInvoice: InvoiceDto? = null
    private var lastCheckedNumber: String = ""
    private var paymentStarted = false
    private var loading = false

    private val bg = Color.rgb(245, 247, 251)
    private val textDark = Color.rgb(28, 36, 52)
    private val textMuted = Color.rgb(103, 112, 130)
    private val cardStroke = Color.rgb(224, 231, 240)
    private val blue = Color.rgb(0, 112, 224)

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.JeezPayTheme)
        super.onCreate(savedInstanceState)
        ApiClient.init(SessionManager(this))
        setContentView(buildContent())

        btnCheck.setOnClickListener { checkInvoice() }
        btnPay.setOnClickListener { openPayment() }
    }

    override fun onResume() {
        super.onResume()

        if (paymentStarted) {
            paymentStarted = false

            if (lastCheckedNumber.isNotBlank()) {
                checkInvoice(silent = true)
            }
        }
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
            text = "Nile Live invoice"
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
            text = "Enter the invoice number the buyer sent you. It starts with NL- and has two groups of four characters."
            textSize = 14f
            setTextColor(textMuted)
            setLineSpacing(dp(2).toFloat(), 1.0f)
            setPadding(0, dp(12), 0, 0)
        }
        root.addView(subtitle)

        root.addView(space(20))

        val inputLabel = TextView(this).apply {
            text = "INVOICE NUMBER"
            textSize = 11f
            setTextColor(textMuted)
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.12f
        }
        root.addView(inputLabel)
        root.addView(space(8))

        input = EditText(this).apply {
            hint = "NL-XXXX-XXXX"
            textSize = 22f
            setTextColor(textDark)
            setHintTextColor(Color.rgb(165, 175, 190))
            typeface = Typeface.MONOSPACE
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            filters = arrayOf(InputFilter.LengthFilter(14))
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(Color.WHITE, dp(14), cardStroke, 1)
            letterSpacing = 0.08f
        }
        root.addView(input)

        btnCheck = MaterialButton(this).apply {
            text = "Check invoice"
            textSize = 15f
            isAllCaps = false
            cornerRadius = dp(14)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(54)
            ).apply {
                topMargin = dp(14)
            }
        }
        root.addView(btnCheck)

        resultCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = rounded(Color.WHITE, dp(20), cardStroke, 1)
            elevation = dp(2).toFloat()
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(22)
            }
        }

        tvStatus = TextView(this).apply {
            textSize = 11f
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = rounded(Color.rgb(255, 244, 214), dp(16))
            setTextColor(Color.rgb(126, 87, 0))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        tvEvent = TextView(this).apply {
            textSize = 20f
            setTextColor(textDark)
            setTypeface(typeface, Typeface.BOLD)
            setLineSpacing(dp(2).toFloat(), 1.0f)
            setPadding(0, dp(14), 0, 0)
        }

        tvMeta = TextView(this).apply {
            textSize = 13f
            setTextColor(textMuted)
            setPadding(0, dp(6), 0, 0)
        }

        tvItems = TextView(this).apply {
            textSize = 14f
            setTextColor(textDark)
            setLineSpacing(dp(3).toFloat(), 1.0f)
            setPadding(0, dp(14), 0, 0)
        }

        tvAmount = TextView(this).apply {
            textSize = 30f
            setTextColor(blue)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(14), 0, 0)
        }

        tvInvoiceNumber = TextView(this).apply {
            textSize = 12f
            setTextColor(textMuted)
            typeface = Typeface.MONOSPACE
            setPadding(0, dp(6), 0, 0)
        }

        tvHint = TextView(this).apply {
            textSize = 13f
            setTextColor(textMuted)
            setLineSpacing(dp(2).toFloat(), 1.0f)
            setPadding(0, dp(14), 0, 0)
        }

        btnPay = MaterialButton(this).apply {
            text = "Pay with JeezPay"
            textSize = 15f
            isAllCaps = false
            cornerRadius = dp(14)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(54)
            ).apply {
                topMargin = dp(10)
            }
        }

        resultCard.addView(tvStatus)
        resultCard.addView(tvEvent)
        resultCard.addView(tvMeta)
        resultCard.addView(tvItems)
        resultCard.addView(tvAmount)
        resultCard.addView(tvInvoiceNumber)
        resultCard.addView(tvHint)
        resultCard.addView(btnPay)

        root.addView(resultCard)

        scroll.addView(root)
        return scroll
    }

    private fun checkInvoice(silent: Boolean = false) {
        if (loading) return

        val raw = input.text?.toString().orEmpty().trim()

        if (raw.isBlank()) {
            Toast.makeText(this, "Enter the invoice number first", Toast.LENGTH_LONG).show()
            return
        }

        loading = true
        btnCheck.isEnabled = false
        btnCheck.text = "Checking..."

        if (!silent) {
            resultCard.visibility = View.GONE
        }

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                safeApiCall {
                    ApiClient.invoiceApi.resolveInvoice(
                        ResolveInvoiceRequest(invoiceNumber = raw)
                    )
                }
            }

            loading = false
            btnCheck.isEnabled = true
            btnCheck.text = "Check invoice"

            when (result) {
                is ApiResult.Success -> {
                    val response = result.data
                    val invoice = response.invoice

                    if (response.ok == false || invoice == null) {
                        showError(response.message ?: "Could not load this invoice")
                    } else {
                        lastCheckedNumber = invoice.invoiceNumber ?: raw
                        renderInvoice(invoice)
                    }
                }

                is ApiResult.Error -> {
                    showError(appErrorMessage(result.error))
                }
            }
        }
    }

    private fun renderInvoice(invoice: InvoiceDto) {
        currentInvoice = invoice

        val status = (invoice.status ?: invoice.paymentStatus ?: "pending").lowercase()
        val currency = invoice.currency?.trim().orEmpty()
        val amount = formatAmount(invoice.amount)
        val paid = status == "paid"

        tvStatus.text = status.uppercase()

        if (paid) {
            tvStatus.setTextColor(Color.rgb(18, 125, 70))
            tvStatus.background = rounded(Color.rgb(220, 248, 232), dp(16))
        } else if (status == "pending") {
            tvStatus.setTextColor(Color.rgb(126, 87, 0))
            tvStatus.background = rounded(Color.rgb(255, 244, 214), dp(16))
        } else {
            tvStatus.setTextColor(Color.rgb(180, 35, 35))
            tvStatus.background = rounded(Color.rgb(253, 232, 232), dp(16))
        }

        val event = invoice.event
        tvEvent.text = event?.title?.takeIf { it.isNotBlank() } ?: "Nile Live ticket"

        val metaParts = mutableListOf<String>()
        event?.venue?.takeIf { it.isNotBlank() }?.let { metaParts.add(it) }
        formatEventDate(event?.startTime)?.let { metaParts.add(it) }
        tvMeta.text = metaParts.joinToString(" · ")
        tvMeta.visibility = if (metaParts.isEmpty()) View.GONE else View.VISIBLE

        val items = invoice.items.orEmpty()
        tvItems.text = if (items.isEmpty()) {
            ""
        } else {
            items.joinToString("\n") { item ->
                "${item.quantity ?: 1} × ${item.name ?: "Ticket"}"
            }
        }
        tvItems.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE

        tvAmount.text = listOf(currency, amount).filter { it.isNotBlank() }.joinToString(" ")
        tvInvoiceNumber.text = "Invoice ${invoice.invoiceNumber ?: lastCheckedNumber}"

        val paymentId = invoice.paymentId?.trim().orEmpty()
        val canPay = status == "pending" && paymentId.isNotBlank()

        if (paid) {
            tvHint.text = "This invoice is already paid. The buyer has received their ticket."
            btnPay.visibility = View.GONE
        } else if (canPay) {
            tvHint.text = "Pay from your JeezPay balance. The buyer is notified automatically the moment the payment goes through."
            btnPay.visibility = View.VISIBLE
            btnPay.isEnabled = true
            btnPay.text = "Pay $currency $amount".trim()
        } else {
            tvHint.text = "This invoice cannot be paid right now. Ask the buyer to create a new invoice."
            btnPay.visibility = View.GONE
        }

        resultCard.visibility = View.VISIBLE
    }

    private fun openPayment() {
        val invoice = currentInvoice ?: return
        val paymentId = invoice.paymentId?.trim().orEmpty()

        if (paymentId.isBlank()) {
            showError("This invoice cannot be paid right now")
            return
        }

        paymentStarted = true

        startActivity(
            Intent(this, MerchantPaymentActivity::class.java)
                .putExtra(MerchantPaymentActivity.EXTRA_PAYMENT_ID, paymentId)
        )
    }

    private fun formatAmount(value: String?): String {
        val raw = value?.trim().orEmpty()

        if (raw.isEmpty()) return ""

        return if (raw.endsWith(".00")) raw.dropLast(3) else raw
    }

    private fun formatEventDate(value: String?): String? {
        val raw = value?.trim().orEmpty()

        if (raw.isEmpty()) return null

        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"
        )

        for (pattern in patterns) {
            try {
                val parser = SimpleDateFormat(pattern, Locale.US)
                val parsed: Date = parser.parse(raw) ?: continue
                return SimpleDateFormat("EEE, MMM d · HH:mm", Locale.getDefault()).format(parsed)
            } catch (_: Exception) {
                continue
            }
        }

        return null
    }

    private fun appErrorMessage(error: AppError): String {
        return when (error) {
            is AppError.NoInternet -> "Check your internet connection and try again."
            is AppError.Server -> error.message
            is AppError.Unauthorized -> error.message
            is AppError.Validation -> error.message
            is AppError.Unknown -> error.message
        }
    }

    private fun showError(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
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
