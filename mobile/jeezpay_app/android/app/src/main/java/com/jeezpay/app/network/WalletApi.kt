package com.jeezpay.app.network

import com.jeezpay.app.network.dto.HistoryResponse
import com.jeezpay.app.network.dto.TransferRequest
import com.jeezpay.app.network.dto.TransferResponse
import com.jeezpay.app.network.dto.WalletBalanceResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import com.jeezpay.app.network.dto.ResolveRecipientResponse
import com.jeezpay.app.network.dto.SwapConfirmRequest
import com.jeezpay.app.network.dto.SwapConfirmResponse
import com.jeezpay.app.network.dto.SwapPreviewRequest
import com.jeezpay.app.network.dto.SwapPreviewResponse
import com.jeezpay.app.network.dto.CryptoDepositAddressResponse
import com.jeezpay.app.network.dto.CryptoDepositsResponse
import com.jeezpay.app.network.dto.TransferQuoteRequest
import com.jeezpay.app.network.dto.TransferQuoteResponse
import com.jeezpay.app.network.dto.CryptoWithdrawRequest
import com.jeezpay.app.network.dto.CryptoWithdrawResponse
import com.jeezpay.app.network.dto.WithdrawalsResponse


interface WalletApi {

    // ✅ backend returns ALL balances: { balances: [...] }
    @GET("wallet/balance")
    suspend fun getBalances(): com.jeezpay.app.network.dto.BalanceResponse

    @GET("wallet/history")
    suspend fun getHistory(
        @Query("currency") currency: String,
        @Query("limit") limit: Int? = null,
        @Query("offset") offset: Int? = null,
        @Query("direction") direction: String? = null,
        @Query("q") query: String? = null,
        @Query("since") since: String? = null
    ): com.jeezpay.app.network.dto.HistoryResponse

    @POST("wallet/transfer")
    suspend fun transfer(
        @Body body: com.jeezpay.app.network.dto.TransferRequest
    ): com.jeezpay.app.network.dto.TransferResponse

    @GET("wallet/recipient/resolve")
    suspend fun resolveRecipient(
        @Query("identifier") identifier: String
    ): ResolveRecipientResponse

    @POST("wallet/swap/preview")
    suspend fun swapPreview(
        @Body body: SwapPreviewRequest
    ): SwapPreviewResponse

    @POST("wallet/swap/confirm")
    suspend fun swapConfirm(
        @Body body: SwapConfirmRequest
    ): SwapConfirmResponse

    @GET("wallet/crypto/deposit-address")
    suspend fun cryptoDepositAddress(
        @Query("token") token: String = "USDT",
        @Query("network") network: String = "TRON"
    ): CryptoDepositAddressResponse

    @GET("wallet/crypto/deposits")
    suspend fun cryptoDeposits(
        @Query("token") token: String = "USDT",
        @Query("network") network: String = "TRON"
    ): CryptoDepositsResponse

    @POST("wallet/transfer-quote")
    suspend fun transferQuote(
        @Body body: TransferQuoteRequest
    ): TransferQuoteResponse

    @POST("wallet/crypto/withdraw")
    suspend fun cryptoWithdraw(
        @Body body: CryptoWithdrawRequest
    ): CryptoWithdrawResponse

    @GET("wallet/crypto/withdrawals")
    suspend fun cryptoWithdrawals(): WithdrawalsResponse

}