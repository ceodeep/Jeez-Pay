package com.jeezpay.app

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.jeezpay.app.network.dto.TransactionDto
import com.jeezpay.app.tx.TransactionPresentation
import java.text.NumberFormat
import java.util.Locale

class TransactionDetailsBottomSheet(
    private val tx: TransactionDto,
    private val displayCurrency: String
) : BottomSheetDialogFragment() {

    private val nf = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.bottom_sheet_transaction_details, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val tvTxAmount = view.findViewById<TextView>(R.id.tvTxAmount)
        val tvTxType = view.findViewById<TextView>(R.id.tvTxType)
        val tvTxDescription = view.findViewById<TextView>(R.id.tvTxDescription)
        val tvTxDate = view.findViewById<TextView>(R.id.tvTxDate)
        val tvTxReference = view.findViewById<TextView>(R.id.tvTxReference)
        val tvTxStatus = view.findViewById<TextView>(R.id.tvTxStatus)
        val btnClose = view.findViewById<MaterialButton>(R.id.btnCloseTxSheet)

        val isSwap = TransactionPresentation.isSwap(tx)
        val isCredit = TransactionPresentation.isCredit(tx)
        val isDebit = TransactionPresentation.isDebit(tx)

        val amount = tx.amount ?: 0.0
        val signed = when {
            isCredit -> "+${nf.format(amount)}"
            isDebit -> "-${nf.format(amount)}"
            else -> nf.format(amount)
        }

        tvTxAmount.text = "$signed $displayCurrency"
        tvTxType.text = TransactionPresentation.title(tx)
        tvTxDescription.text = TransactionPresentation.subtitle(tx)
        tvTxDate.text = TransactionPresentation.dateTime(tx.created_at)
        tvTxReference.text = resolveReference(tx)
        tvTxStatus.text = TransactionPresentation.status(tx)

        val statusColor = when {
            isSwap -> ContextCompat.getColor(requireContext(), R.color.paypal_blue)
            isCredit -> ContextCompat.getColor(requireContext(), R.color.tx_credit)
            isDebit -> ContextCompat.getColor(requireContext(), R.color.tx_debit)
            else -> ContextCompat.getColor(requireContext(), R.color.text_primary)
        }

        tvTxStatus.setTextColor(statusColor)

        btnClose.setOnClickListener { dismiss() }
    }

    private fun resolveReference(tx: TransactionDto): String {
        val reference = tx.reference?.trim().orEmpty()
        if (reference.isNotEmpty()) return reference
        val id = tx.id?.trim().orEmpty()
        return if (id.isNotEmpty()) id else "-"
    }
}
