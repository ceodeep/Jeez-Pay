package com.jeezpay.app.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.jeezpay.app.R
import com.jeezpay.app.network.dto.TransactionDto
import com.jeezpay.app.tx.TransactionPresentation
import com.facebook.shimmer.ShimmerFrameLayout
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

class TransactionsAdapter(
    private var displayCurrency: String = "USDT",
    private val onTransactionClick: ((TransactionDto) -> Unit)? = null
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private val nf = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }

    // --- list rows: either Header or Tx ---
    private sealed class Row {
        object Skeleton : Row()
        object Empty : Row()
        object LoadingMore : Row()
        data class Header(val title: String) : Row()
        data class Tx(val tx: TransactionDto) : Row()
    }

    private val rows = mutableListOf<Row>()

    private var fullList: List<TransactionDto> = emptyList()
    private var visibleCount = 0
    private val pageSize = 10
    private var hasMoreItems = false

    fun setCurrency(code: String) {
        displayCurrency = code
        notifyDataSetChanged()
    }

    /**
     * Replace the list. [revealAll] shows every item right away (dedicated
     * history screen, which pages on the server) instead of revealing the
     * first [pageSize] rows and growing locally.
     */
    fun submit(list: List<TransactionDto>, revealAll: Boolean = false) {
        fullList = sortDescending(list)
        visibleCount = if (revealAll) fullList.size else minOf(pageSize, fullList.size)
        rebuildRows()
    }

    /** Add a freshly fetched page without losing what is already shown. */
    fun append(more: List<TransactionDto>) {
        if (more.isEmpty()) return

        val existingIds = fullList.mapNotNull { it.id }.toSet()
        val fresh = more.filter { it.id == null || it.id !in existingIds }
        if (fresh.isEmpty()) return

        fullList = sortDescending(fullList + fresh)
        visibleCount = fullList.size
        rebuildRows()
    }

    fun loadNextPage() {
        if (!hasMoreItems) return

        val nextCount = minOf(visibleCount + pageSize, fullList.size)
        if (nextCount == visibleCount) return

        visibleCount = nextCount
        rebuildRows()
    }

    fun canLoadMore(): Boolean = hasMoreItems

    private fun sortDescending(list: List<TransactionDto>): List<TransactionDto> =
        list.sortedWith(
            compareByDescending<TransactionDto> {
                TransactionPresentation.parseDate(it.created_at)?.time ?: Long.MIN_VALUE
            }.thenByDescending { it.created_at ?: "" }
        )

    private fun rebuildRows() {
        rows.clear()

        if (fullList.isEmpty()) {
            rows.add(Row.Empty)
            notifyDataSetChanged()
            return
        }

        val visibleItems = fullList.take(visibleCount)
        val now = Calendar.getInstance()
        var lastDayKey: String? = null

        for (tx in visibleItems) {
            val date = TransactionPresentation.parseDate(tx.created_at)
            val key = TransactionPresentation.dayKey(date) ?: "unknown"

            if (key != lastDayKey) {
                rows.add(Row.Header(TransactionPresentation.dayLabel(date, now)))
                lastDayKey = key
            }

            rows.add(Row.Tx(tx))
        }

        hasMoreItems = visibleCount < fullList.size
        if (hasMoreItems) {
            rows.add(Row.LoadingMore)
        }

        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int {
        return when (rows[position]) {
            is Row.Skeleton -> 0
            is Row.Empty -> 1
            is Row.LoadingMore -> 2
            is Row.Header -> 3
            is Row.Tx -> 4
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)

        return when (viewType) {
            0 -> {
                val v = inflater.inflate(R.layout.item_tx_skeleton, parent, false)
                val shimmer = v as? ShimmerFrameLayout
                shimmer?.startShimmer()
                object : RecyclerView.ViewHolder(v) {}
            }
            1 -> {
                val v = inflater.inflate(R.layout.item_tx_empty, parent, false)
                object : RecyclerView.ViewHolder(v) {}
            }
            2 -> {
                val v = inflater.inflate(R.layout.item_tx_loading_more, parent, false)
                val shimmer = v as? ShimmerFrameLayout
                shimmer?.startShimmer()
                object : RecyclerView.ViewHolder(v) {}
            }
            3 -> {
                val v = inflater.inflate(R.layout.item_tx_header, parent, false)
                HeaderVH(v)
            }
            else -> {
                val v = inflater.inflate(R.layout.item_transaction, parent, false)
                TxVH(v, nf, onTransactionClick)
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is Row.Header -> (holder as HeaderVH).bind(row.title)
            is Row.Tx -> (holder as TxVH).bind(row.tx, displayCurrency)
            is Row.Skeleton,
            is Row.LoadingMore -> {
                val shimmer = holder.itemView as? ShimmerFrameLayout
                shimmer?.startShimmer()
            }
            is Row.Empty -> Unit
        }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        val shimmer = holder.itemView as? ShimmerFrameLayout
        shimmer?.stopShimmer()
        super.onViewRecycled(holder)
    }

    override fun getItemCount(): Int = rows.size

    // -------------------- VHs --------------------

    private class HeaderVH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvHeader: TextView = itemView.findViewById(R.id.tvHeader)
        fun bind(text: String) {
            tvHeader.text = text
        }
    }

    private class TxVH(
        itemView: View,
        private val nf: NumberFormat,
        private val onTransactionClick: ((TransactionDto) -> Unit)?
    ) :
        RecyclerView.ViewHolder(itemView) {

        private val tvTitle: TextView = itemView.findViewById(R.id.tvTitle)
        private val tvAmount: TextView = itemView.findViewById(R.id.tvAmount)
        private val tvDesc: TextView = itemView.findViewById(R.id.tvDesc)
        private val tvDate: TextView = itemView.findViewById(R.id.tvDate)
        private val txIconWrap: MaterialCardView = itemView.findViewById(R.id.txIconWrap)
        private val txIcon: ImageView = itemView.findViewById(R.id.txIcon)

        fun bind(tx: TransactionDto, displayCurrency: String) {
            val ctx = itemView.context

            val isSwap = TransactionPresentation.isSwap(tx)
            val isCredit = TransactionPresentation.isCredit(tx)
            val isDebit = TransactionPresentation.isDebit(tx)

            tvTitle.text = TransactionPresentation.title(tx)
            tvDesc.text = TransactionPresentation.subtitle(tx)
            tvDate.text = TransactionPresentation.dateTime(tx.created_at)

            val amount = tx.amount ?: 0.0
            val signed = when {
                isCredit -> "+${nf.format(amount)}"
                isDebit -> "-${nf.format(amount)}"
                else -> nf.format(amount)
            }
            tvAmount.text = "$signed $displayCurrency"

            val green = ContextCompat.getColor(ctx, R.color.tx_credit)
            val red = ContextCompat.getColor(ctx, R.color.tx_debit)
            val blueBg = android.graphics.Color.parseColor("#EEF4FF")
            val greenBg = android.graphics.Color.parseColor("#EAF7EF")
            val redBg = android.graphics.Color.parseColor("#FDECEC")
            val primary = tryColor(ctx, R.color.text_primary, android.R.color.black)

            when {
                isSwap -> {
                    txIconWrap.setCardBackgroundColor(blueBg)
                    txIcon.setImageResource(R.drawable.ic_swap)
                    txIcon.setColorFilter(tryColor(ctx, R.color.paypal_blue, android.R.color.holo_blue_dark))
                    tvAmount.setTextColor(primary)
                }
                isCredit -> {
                    txIconWrap.setCardBackgroundColor(greenBg)
                    txIcon.setImageResource(R.drawable.ic_plus)
                    txIcon.setColorFilter(green)
                    tvAmount.setTextColor(green)
                }
                isDebit -> {
                    txIconWrap.setCardBackgroundColor(redBg)
                    txIcon.setImageResource(R.drawable.ic_send)
                    txIcon.setColorFilter(red)
                    tvAmount.setTextColor(red)
                }
                else -> {
                    txIconWrap.setCardBackgroundColor(blueBg)
                    txIcon.setImageResource(R.drawable.ic_swap)
                    txIcon.setColorFilter(tryColor(ctx, R.color.paypal_blue, android.R.color.holo_blue_dark))
                    tvAmount.setTextColor(primary)
                }
            }

            itemView.setOnClickListener {
                onTransactionClick?.invoke(tx)
            }
        }

        private fun tryColor(ctx: android.content.Context, appColorRes: Int, fallbackAndroid: Int): Int {
            return try {
                ContextCompat.getColor(ctx, appColorRes)
            } catch (_: Exception) {
                ContextCompat.getColor(ctx, fallbackAndroid)
            }
        }
    }

    fun showSkeleton(count: Int = 6) {
        rows.clear()
        repeat(count) {
            rows.add(Row.Skeleton)
        }
        notifyDataSetChanged()
    }

    fun showEmpty() {
        rows.clear()
        rows.add(Row.Empty)
        notifyDataSetChanged()
    }

    fun clear() {
        rows.clear()
        fullList = emptyList()
        visibleCount = 0
        hasMoreItems = false
        notifyDataSetChanged()
    }
}
