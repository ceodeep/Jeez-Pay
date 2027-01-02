package com.jeezpay.app

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.jeezpay.app.adapters.TransactionsAdapter
import com.jeezpay.app.base.BaseFintechActivity
import com.jeezpay.app.network.ApiClient
import com.jeezpay.app.network.ApiResult
import com.jeezpay.app.network.AppError
import com.jeezpay.app.network.dto.HistoryResponse
import com.jeezpay.app.network.dto.TransactionDto
import com.jeezpay.app.network.dto.ProductCapabilitiesResponse
import com.jeezpay.app.repository.ProductPolicyStore
import com.jeezpay.app.repository.ProductRepository
import com.jeezpay.app.repository.WalletRepository
import com.jeezpay.app.storage.SessionManager
import com.jeezpay.app.tx.TransactionPresentation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class TransactionsActivity : BaseFintechActivity() {

    companion object {
        private const val PAGE_SIZE = 20
        private const val REQ_STORAGE = 4021
    }

    private val repo = WalletRepository()
    private val productRepo = ProductRepository()

    private lateinit var btnBack: View
    private lateinit var tvCurrency: TextView
    private lateinit var tvSummary: TextView
    private lateinit var btnChangeCurrency: TextView
    private lateinit var rvTransactions: RecyclerView
    private lateinit var progressBar: View
    private lateinit var tvError: TextView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var etSearch: EditText
    private lateinit var chipAll: TextView
    private lateinit var chipIn: TextView
    private lateinit var chipOut: TextView
    private lateinit var chipPeriodAll: TextView
    private lateinit var chipPeriodWeek: TextView
    private lateinit var chipPeriodMonth: TextView
    private lateinit var chipPeriod3m: TextView
    private lateinit var btnExportCsv: TextView

    private lateinit var adapter: TransactionsAdapter

    private var periodDays: Int? = null   // null = all time
    private var exporting = false

    private var currencies: Array<String> = emptyArray()
    private var selectedCurrency = ""
    private var productPolicyLoading = false
    private var productPolicyReady = false

    // Paging / filtering state (server-side)
    private var direction: String? = null      // null = all, "in", "out"
    private var searchQuery: String = ""
    private var loadedCount = 0
    private var hasMore = false
    private var loading = false
    private var requestSerial = 0

    private val searchHandler = Handler(Looper.getMainLooper())
    private var searchRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_transactions)

        btnBack = findViewById(R.id.btnBack)
        tvCurrency = findViewById(R.id.tvCurrency)
        tvSummary = findViewById(R.id.tvSummary)
        btnChangeCurrency = findViewById(R.id.btnChangeCurrency)
        rvTransactions = findViewById(R.id.rvTransactions)
        progressBar = findViewById(R.id.progressBar)
        tvError = findViewById(R.id.tvError)
        swipeRefresh = findViewById(R.id.swipeRefresh)
        etSearch = findViewById(R.id.etSearch)
        chipAll = findViewById(R.id.chipAll)
        chipIn = findViewById(R.id.chipIn)
        chipOut = findViewById(R.id.chipOut)
        chipPeriodAll = findViewById(R.id.chipPeriodAll)
        chipPeriodWeek = findViewById(R.id.chipPeriodWeek)
        chipPeriodMonth = findViewById(R.id.chipPeriodMonth)
        chipPeriod3m = findViewById(R.id.chipPeriod3m)
        btnExportCsv = findViewById(R.id.btnExportCsv)

        adapter = TransactionsAdapter("") { tx ->
            if (selectedCurrency.isNotBlank()) {
                TransactionDetailsBottomSheet(
                    tx = tx,
                    displayCurrency = selectedCurrency
                ).show(supportFragmentManager, "TransactionDetailsBottomSheet")
            }
        }

        rvTransactions.layoutManager = LinearLayoutManager(this)
        rvTransactions.adapter = adapter

        btnBack.setOnClickListener { finish() }
        btnChangeCurrency.setOnClickListener { showCurrencyPicker() }

        swipeRefresh.setColorSchemeResources(R.color.paypal_blue)
        swipeRefresh.setOnRefreshListener { reloadTransactions(showSpinner = false) }

        rvTransactions.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy <= 0) return
                if (!recyclerView.canScrollVertically(1)) {
                    loadNextPage()
                }
            }
        })

        setupFilters()
        setupSearch()

        tvCurrency.text = "Wallet: --"
        setLoading(true)
        loadProductPolicy()
    }

    // ------------------------------------------------------------------
    // Filters + search
    // ------------------------------------------------------------------

    private fun setupFilters() {
        chipAll.setOnClickListener { setDirection(null) }
        chipIn.setOnClickListener { setDirection("in") }
        chipOut.setOnClickListener { setDirection("out") }

        chipPeriodAll.setOnClickListener { setPeriod(null) }
        chipPeriodWeek.setOnClickListener { setPeriod(7) }
        chipPeriodMonth.setOnClickListener { setPeriod(30) }
        chipPeriod3m.setOnClickListener { setPeriod(90) }

        btnExportCsv.setOnClickListener { exportCsv() }

        updateChipStyles()
    }

    private fun setDirection(value: String?) {
        if (direction == value) return
        direction = value
        updateChipStyles()
        reloadTransactions()
    }

    private fun setPeriod(days: Int?) {
        if (periodDays == days) return
        periodDays = days
        updateChipStyles()
        reloadTransactions()
    }

    private fun sinceIso(): String? {
        val days = periodDays ?: return null
        val cal = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.add(java.util.Calendar.DAY_OF_YEAR, -days)
        return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(cal.time)
    }

    private fun updateChipStyles() {
        styleChip(chipAll, direction == null)
        styleChip(chipIn, direction == "in")
        styleChip(chipOut, direction == "out")
        styleChip(chipPeriodAll, periodDays == null)
        styleChip(chipPeriodWeek, periodDays == 7)
        styleChip(chipPeriodMonth, periodDays == 30)
        styleChip(chipPeriod3m, periodDays == 90)
    }

    private fun styleChip(view: TextView, selected: Boolean) {
        view.setBackgroundResource(
            if (selected) R.drawable.bg_filter_chip_selected else R.drawable.bg_filter_chip
        )
        view.setTextColor(
            if (selected) Color.WHITE else ContextCompat.getColor(this, R.color.text_primary)
        )
    }

    private fun setupSearch() {
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

            override fun afterTextChanged(s: Editable?) {
                val text = s?.toString()?.trim().orEmpty()
                if (text == searchQuery) return
                searchQuery = text

                searchRunnable?.let { searchHandler.removeCallbacks(it) }
                val runnable = Runnable { reloadTransactions() }
                searchRunnable = runnable
                searchHandler.postDelayed(runnable, 350)
            }
        })
    }

    // ------------------------------------------------------------------
    // Product policy (unchanged behaviour)
    // ------------------------------------------------------------------

    private fun loadProductPolicy(forceRefresh: Boolean = false) {
        if (productPolicyLoading) return

        val cached = ProductPolicyStore.current()
        if (!forceRefresh && cached != null) {
            applyProductPolicy(cached)
            return
        }

        productPolicyLoading = true
        productPolicyReady = false
        setLoading(true)

        lifecycleScope.launch {
            when (val result = withContext(Dispatchers.IO) {
                productRepo.fetchCapabilitiesSafe(ProductPolicyStore.LAUNCH_COUNTRY_CODE)
            }) {
                is ApiResult.Success -> {
                    productPolicyLoading = false
                    ProductPolicyStore.replace(result.data)
                    applyProductPolicy(result.data)
                }

                is ApiResult.Error -> {
                    productPolicyLoading = false
                    productPolicyReady = false
                    ProductPolicyStore.clear(ProductPolicyStore.LAUNCH_COUNTRY_CODE)
                    currencies = emptyArray()
                    selectedCurrency = ""
                    tvCurrency.text = "Wallet: --"
                    adapter.showEmpty()
                    rvTransactions.visibility = View.GONE
                    setLoading(false)
                    showErrorText(errorMessage(result.error))
                }
            }
        }
    }

    private fun applyProductPolicy(config: ProductCapabilitiesResponse) {
        ProductPolicyStore.replace(config)

        currencies = ProductPolicyStore.enabledCurrencies().toTypedArray()
        if (currencies.isEmpty()) {
            productPolicyReady = false
            selectedCurrency = ""
            tvCurrency.text = "Wallet: --"
            adapter.showEmpty()
            rvTransactions.visibility = View.GONE
            setLoading(false)
            showErrorText("No wallet product is currently available")
            return
        }

        val requestedCurrency = intent.getStringExtra("currency")
            ?.trim()
            ?.uppercase()
            ?.takeIf { it in currencies }

        val defaultCurrency = ProductPolicyStore.defaultCurrency()
            ?.takeIf { it in currencies }

        selectedCurrency = requestedCurrency
            ?: defaultCurrency
            ?: currencies.first()

        productPolicyReady = true
        applyCurrency()
        reloadTransactions()
    }

    private fun showCurrencyPicker() {
        if (!productPolicyReady) {
            showErrorText("Wallet products are unavailable")
            return
        }

        if (currencies.size <= 1) return

        val checked = currencies.indexOf(selectedCurrency).coerceAtLeast(0)

        MaterialAlertDialogBuilder(this)
            .setTitle("Choose wallet")
            .setSingleChoiceItems(currencies, checked) { dialog, which ->
                dialog.dismiss()
                selectedCurrency = currencies[which]
                applyCurrency()
                reloadTransactions()
            }
            .show()
    }

    private fun applyCurrency() {
        tvCurrency.text = "Wallet: $selectedCurrency"
        adapter.setCurrency(selectedCurrency)
        btnChangeCurrency.isEnabled = productPolicyReady && currencies.size > 1
        btnChangeCurrency.alpha = if (btnChangeCurrency.isEnabled) 1f else 0.6f
    }

    // ------------------------------------------------------------------
    // Transactions loading
    // ------------------------------------------------------------------

    private fun reloadTransactions(showSpinner: Boolean = true) {
        if (!productPolicyReady ||
            selectedCurrency.isBlank() ||
            !ProductPolicyStore.isCurrencyEnabled(selectedCurrency)
        ) {
            setLoading(false)
            adapter.showEmpty()
            rvTransactions.visibility = View.GONE
            showErrorText("This wallet is not available right now")
            return
        }

        val serial = ++requestSerial
        loading = true
        loadedCount = 0
        hasMore = false
        tvSummary.text = ""
        hideErrorText()

        if (showSpinner) {
            setLoading(true)
            adapter.showSkeleton()
        }

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                repo.fetchHistoryPageSafe(
                    currency = selectedCurrency,
                    limit = PAGE_SIZE,
                    offset = 0,
                    direction = direction,
                    query = searchQuery,
                    since = sinceIso()
                )
            }

            if (serial != requestSerial) return@launch

            loading = false
            swipeRefresh.isRefreshing = false
            setLoading(false)

            when (result) {
                is ApiResult.Success -> applyPage(result.data, replace = true)
                is ApiResult.Error -> {
                    adapter.clear()
                    rvTransactions.visibility = View.GONE
                    showErrorText(errorMessage(result.error))
                    Toast.makeText(this@TransactionsActivity, errorMessage(result.error), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun loadNextPage() {
        if (loading || !hasMore || selectedCurrency.isBlank()) return

        val serial = requestSerial
        loading = true

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                repo.fetchHistoryPageSafe(
                    currency = selectedCurrency,
                    limit = PAGE_SIZE,
                    offset = loadedCount,
                    direction = direction,
                    query = searchQuery,
                    since = sinceIso()
                )
            }

            if (serial != requestSerial) return@launch

            loading = false
            when (result) {
                is ApiResult.Success -> applyPage(result.data, replace = false)
                is ApiResult.Error -> { /* keep what is already on screen */ }
            }
        }
    }

    private fun applyPage(response: HistoryResponse, replace: Boolean) {
        val list = response.transactions ?: emptyList()

        if (replace) {
            loadedCount = list.size
            adapter.submit(list, revealAll = true)
        } else {
            loadedCount += list.size
            adapter.append(list)
        }

        hasMore = response.hasMore
        updateSummary(response.total)

        val filterActive = direction != null || searchQuery.isNotBlank() || periodDays != null

        if (list.isEmpty() && loadedCount == 0) {
            if (filterActive) {
                rvTransactions.visibility = View.GONE
                showErrorText(
                    if (searchQuery.isNotBlank()) "No transactions match \u201C$searchQuery\u201D"
                    else "No transactions in this filter"
                )
            } else {
                rvTransactions.visibility = View.VISIBLE
                hideErrorText()
            }
        } else {
            rvTransactions.visibility = View.VISIBLE
            hideErrorText()
        }
    }

    private fun updateSummary(total: Int?) {
        tvSummary.text = when {
            total != null && total > 0 && loadedCount < total -> "$loadedCount of $total"
            total != null && total > 0 -> "$total"
            else -> ""
        }
    }

    // ------------------------------------------------------------------
    // CSV statement export
    // ------------------------------------------------------------------

    private fun exportCsv() {
        if (exporting) return
        if (selectedCurrency.isBlank()) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
                REQ_STORAGE
            )
            return
        }

        exporting = true
        btnExportCsv.isEnabled = false
        btnExportCsv.alpha = 0.6f
        Toast.makeText(this, "Preparing statement\u2026", Toast.LENGTH_SHORT).show()

        lifecycleScope.launch {
            val since = sinceIso()
            val rows = ArrayList<TransactionDto>()
            var offset = 0
            var ok = true
            var page = 0

            while (page < 40) {
                val result = withContext(Dispatchers.IO) {
                    repo.fetchHistoryPageSafe(
                        currency = selectedCurrency,
                        limit = 100,
                        offset = offset,
                        direction = null,
                        query = null,
                        since = since
                    )
                }

                if (result is ApiResult.Success) {
                    val list = result.data.transactions ?: emptyList()
                    rows.addAll(list)
                    offset += list.size
                    page += 1
                    if (!result.data.hasMore || list.isEmpty()) break
                } else {
                    ok = false
                    break
                }
            }

            val me = withContext(Dispatchers.IO) {
                try {
                    ApiClient.authApi.me()
                } catch (_: Exception) {
                    null
                }
            }

            exporting = false
            btnExportCsv.isEnabled = true
            btnExportCsv.alpha = 1f

            if (!ok) {
                Toast.makeText(
                    this@TransactionsActivity,
                    "Could not prepare the statement. Try again.",
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }

            if (rows.isEmpty()) {
                Toast.makeText(this@TransactionsActivity, "No transactions to export", Toast.LENGTH_SHORT).show()
                return@launch
            }

            try {
                val user = me?.user
                val phone = user?.phone
                    ?: try { SessionManager(this@TransactionsActivity).getPhone() } catch (_: Exception) { null }
                val (fileName, content) = buildStatementCsv(
                    rows = rows,
                    since = since,
                    holderName = user?.fullName,
                    accountNumber = user?.wallet_account_number?.toString(),
                    phone = phone
                )
                val savedName = saveStatementToDownloads(fileName, content)
                if (savedName != null) {
                    Toast.makeText(
                        this@TransactionsActivity,
                        "Statement saved to Downloads: $savedName",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    Toast.makeText(this@TransactionsActivity, "Could not save the CSV file", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@TransactionsActivity, "Could not create the CSV file", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun csv(value: String?): String {
        val raw = value ?: ""
        return if (raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')) {
            "\"" + raw.replace("\"", "\"\"") + "\""
        } else {
            raw
        }
    }

    private fun buildStatementCsv(
        rows: List<TransactionDto>,
        since: String?,
        holderName: String?,
        accountNumber: String?,
        phone: String?
    ): Pair<String, String> {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date())
        val sinceDay = since?.take(10)
        val fileName = "JeezPay_Statement_${selectedCurrency}_${sinceDay ?: "all"}_to_$today.csv"

        // Plain 0.00 formatting: a thousands separator would split the CSV column.
        val nf = java.text.DecimalFormat("0.00", java.text.DecimalFormatSymbols(Locale.US))
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val stampFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

        var totalCredits = 0.0
        var totalDebits = 0.0
        for (tx in rows) {
            val amount = tx.amount ?: 0.0
            if (TransactionPresentation.isCredit(tx)) totalCredits += amount
            if (TransactionPresentation.isDebit(tx)) totalDebits += amount
        }

        val periodText = if (sinceDay != null) "$sinceDay to $today UTC" else "All time to $today UTC"

        val sb = StringBuilder()
        sb.appendLine("Issuer,JeezPay")
        if (!holderName.isNullOrBlank()) sb.appendLine("Account holder,${csv(holderName)}")
        if (!accountNumber.isNullOrBlank()) sb.appendLine("Account number,${csv(accountNumber)}")
        if (!phone.isNullOrBlank()) sb.appendLine("Registered phone,${csv(phone)}")
        sb.appendLine("Currency,${csv(selectedCurrency)}")
        sb.appendLine("Statement period,${csv(periodText)}")
        sb.appendLine("Generated,${stampFmt.format(Date())} UTC")
        sb.appendLine("Transactions,${rows.size}")
        sb.appendLine("Total credits,${nf.format(totalCredits)}")
        sb.appendLine("Total debits,${nf.format(totalDebits)}")
        sb.appendLine()
        sb.appendLine("Date,Time (UTC),Type,Description,Reference,Debit,Credit,Currency")

        for (tx in rows) {
            val d = TransactionPresentation.parseDate(tx.created_at)
            val date = if (d != null) dateFmt.format(d) else ""
            val time = if (d != null) timeFmt.format(d) else ""
            val credit = TransactionPresentation.isCredit(tx)
            val debit = TransactionPresentation.isDebit(tx)
            val amount = nf.format(tx.amount ?: 0.0)
            sb.append(csv(date)).append(',')
            sb.append(csv(time)).append(',')
            sb.append(csv(TransactionPresentation.title(tx))).append(',')
            sb.append(csv(TransactionPresentation.subtitle(tx))).append(',')
            sb.append(csv(tx.reference?.takeIf { it.isNotBlank() } ?: tx.id ?: "-")).append(',')
            sb.append(if (debit) amount else "").append(',')
            sb.append(if (credit) amount else "").append(',')
            sb.append(csv(selectedCurrency))
            sb.append('\n')
        }

        return fileName to sb.toString().replace("\n", "\r\n")
    }

    /** Saves the statement into the public Downloads folder and returns the file name, or null on failure. */
    private fun saveStatementToDownloads(fileName: String, content: String): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var uri: Uri? = null
            return try {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "text/csv")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException("No output stream for the statement file")
                val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                contentResolver.update(uri, done, null, null)
                queryDisplayName(uri) ?: fileName
            } catch (e: Exception) {
                try {
                    uri?.let { contentResolver.delete(it, null, null) }
                } catch (_: Exception) {
                }
                null
            }
        }
        return try {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            outFile.writeText(content, Charsets.UTF_8)
            MediaScannerConnection.scanFile(
                this,
                arrayOf(outFile.absolutePath),
                arrayOf("text/csv"),
                null
            )
            outFile.name
        } catch (e: Exception) {
            null
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            contentResolver.query(
                uri,
                arrayOf(MediaStore.Downloads.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (e: Exception) {
            null
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_STORAGE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                exportCsv()
            } else {
                Toast.makeText(
                    this,
                    "Storage permission is needed to save the statement",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun setLoading(isLoading: Boolean) {
        progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
        btnChangeCurrency.isEnabled =
            !isLoading && productPolicyReady && currencies.size > 1
        btnChangeCurrency.alpha = if (btnChangeCurrency.isEnabled) 1f else 0.6f
    }

    private fun showErrorText(message: String) {
        tvError.text = message
        tvError.visibility = View.VISIBLE
    }

    private fun hideErrorText() {
        tvError.visibility = View.GONE
    }

    private fun errorMessage(error: AppError): String {
        return when (error) {
            is AppError.NoInternet -> "No internet connection"
            is AppError.Server -> error.message
            is AppError.Unauthorized -> error.message
            is AppError.Validation -> error.message
            is AppError.Unknown -> error.message
        }
    }

    override fun onDestroy() {
        searchRunnable?.let { searchHandler.removeCallbacks(it) }
        super.onDestroy()
    }
}
