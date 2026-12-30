package com.jeezpay.app.network.dto

import com.google.gson.annotations.SerializedName

data class ResolveInvoiceRequest(
    val provider: String = "nile-live",
    @SerializedName("invoiceNumber")
    val invoiceNumber: String
)

data class ResolveInvoiceResponse(
    val ok: Boolean? = null,
    val invoice: InvoiceDto? = null,
    val code: String? = null,
    val message: String? = null
)

data class InvoiceDto(
    val provider: String? = null,
    @SerializedName("providerName")
    val providerName: String? = null,
    @SerializedName("invoiceNumber")
    val invoiceNumber: String? = null,
    val status: String? = null,
    @SerializedName("paymentId")
    val paymentId: String? = null,
    @SerializedName("paymentStatus")
    val paymentStatus: String? = null,
    val amount: String? = null,
    val currency: String? = null,
    val description: String? = null,
    @SerializedName("expiresAt")
    val expiresAt: String? = null,
    @SerializedName("paidAt")
    val paidAt: String? = null,
    @SerializedName("createdAt")
    val createdAt: String? = null,
    val event: InvoiceEventDto? = null,
    val items: List<InvoiceItemDto>? = null,
    val quantity: Int? = null
)

data class InvoiceEventDto(
    val id: String? = null,
    val title: String? = null,
    val venue: String? = null,
    @SerializedName("locationText")
    val locationText: String? = null,
    @SerializedName("startTime")
    val startTime: String? = null
)

data class InvoiceItemDto(
    val name: String? = null,
    val quantity: Int? = null,
    @SerializedName("unitPrice")
    val unitPrice: Double? = null,
    @SerializedName("totalPrice")
    val totalPrice: Double? = null
)
