package com.jeezpay.app.network

import com.jeezpay.app.network.dto.ResolveInvoiceRequest
import com.jeezpay.app.network.dto.ResolveInvoiceResponse
import retrofit2.http.Body
import retrofit2.http.POST

interface InvoiceApi {

    @POST("wallet/invoices/resolve")
    suspend fun resolveInvoice(
        @Body body: ResolveInvoiceRequest
    ): ResolveInvoiceResponse
}
