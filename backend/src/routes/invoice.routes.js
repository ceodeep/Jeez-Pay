const express = require("express");
const router = express.Router();
const supabase = require("../config/supabase");

const DEFAULT_NILE_LIVE_INVOICE_API_BASE =
  "https://api.nilelive.co/public/invoices";

function nileLiveInvoiceApiBase() {
  return (
    process.env.NILELIVE_INVOICE_API_BASE || DEFAULT_NILE_LIVE_INVOICE_API_BASE
  ).replace(/\/+$/, "");
}

function normalizeInvoiceNumber(value) {
  const compact = String(value || "")
    .trim()
    .toUpperCase()
    .replace(/[\s-]+/g, "");

  const match = /^NL([0-9A-Z]{8})$/.exec(compact);

  if (!match) {
    return null;
  }

  const suffix = match[1];

  return `NL-${suffix.slice(0, 4)}-${suffix.slice(4)}`;
}

function normalizeProvider(value) {
  return String(value || "nile-live")
    .trim()
    .toLowerCase()
    .replace(/[_\s]+/g, "-");
}

async function lookupNileLiveInvoice(invoiceNumber) {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 8000);

  try {
    const response = await fetch(
      `${nileLiveInvoiceApiBase()}/${encodeURIComponent(invoiceNumber)}`,
      {
        headers: { Accept: "application/json" },
        signal: controller.signal,
      }
    );

    let payload = null;

    try {
      payload = await response.json();
    } catch (_) {
      payload = null;
    }

    if (response.status === 404) {
      return {
        ok: false,
        status: 404,
        code: "INVOICE_NOT_FOUND",
        message: "We could not find an invoice with that number",
      };
    }

    if (
      !response.ok ||
      !payload ||
      payload.success !== true ||
      !payload.data ||
      typeof payload.data !== "object"
    ) {
      return {
        ok: false,
        status: 502,
        code: "INVOICE_LOOKUP_FAILED",
        message: "Could not load this invoice right now",
      };
    }

    return { ok: true, invoice: payload.data };
  } catch (err) {
    if (err && err.name === "AbortError") {
      return {
        ok: false,
        status: 504,
        code: "INVOICE_LOOKUP_TIMEOUT",
        message: "The invoice service took too long to respond",
      };
    }

    return {
      ok: false,
      status: 502,
      code: "INVOICE_LOOKUP_FAILED",
      message: "Could not load this invoice right now",
    };
  } finally {
    clearTimeout(timeout);
  }
}

// POST /wallet/invoices/resolve
// Body: { provider: "nile-live", invoiceNumber: "NL-XXXX-XXXX" }
//
// Resolves a shareable Nile Live invoice number to the JeezPay merchant
// payment that settles it, so the payer can continue in the existing
// merchant payment confirmation flow.
router.post("/resolve", async (req, res) => {
  try {
    const provider = normalizeProvider(
      req.body?.provider ?? req.body?.invoice_provider
    );
    const invoiceNumber = normalizeInvoiceNumber(
      req.body?.invoiceNumber ??
        req.body?.invoice_number ??
        req.body?.invoice ??
        req.body?.code
    );

    if (provider !== "nile-live" && provider !== "nilelive") {
      return res.status(400).json({
        code: "UNSUPPORTED_INVOICE_PROVIDER",
        message: "This invoice provider is not supported yet",
      });
    }

    if (!invoiceNumber) {
      return res.status(400).json({
        code: "INVALID_INVOICE_NUMBER",
        message: "Enter a valid invoice number (NL-XXXX-XXXX)",
      });
    }

    const lookup = await lookupNileLiveInvoice(invoiceNumber);

    if (!lookup.ok) {
      return res.status(lookup.status).json({
        code: lookup.code,
        message: lookup.message,
      });
    }

    const invoice = lookup.invoice;
    const paymentId = String(invoice.jeezpayPaymentId || "").trim();

    if (!paymentId) {
      return res.status(409).json({
        code: "INVOICE_PAYMENT_UNAVAILABLE",
        message: "This invoice cannot be paid in JeezPay yet",
      });
    }

    const { data: payment, error } = await supabase
      .from("merchant_payments")
      .select(
        `
        id,
        merchant_order_id,
        amount,
        currency,
        description,
        status,
        expires_at,
        paid_at,
        merchants (
          id,
          name,
          status
        )
      `
      )
      .eq("id", paymentId)
      .maybeSingle();

    if (error) {
      console.error("[invoice-resolve] payment fetch error:", error);

      return res.status(500).json({
        code: "INVOICE_LOOKUP_FAILED",
        message: "Could not load this invoice right now",
      });
    }

    if (!payment) {
      return res.status(404).json({
        code: "INVOICE_NOT_FOUND",
        message: "We could not find an invoice with that number",
      });
    }

    const merchant = payment.merchants || null;

    if (merchant && merchant.status && merchant.status !== "active") {
      return res.status(409).json({
        code: "INVOICE_MERCHANT_UNAVAILABLE",
        message: "This invoice provider is not accepting payments right now",
      });
    }

    return res.json({
      ok: true,
      invoice: {
        provider: "nile-live",
        providerName: (merchant && merchant.name) || "Nile Live",
        invoiceNumber: invoice.invoiceCode || invoiceNumber,
        status: invoice.status || "pending",
        paymentId: payment.id,
        paymentStatus: payment.status,
        amount: payment.amount,
        currency: payment.currency,
        description: payment.description,
        expiresAt: payment.expires_at,
        paidAt: payment.paid_at || invoice.paidAt || null,
        createdAt: invoice.createdAt || null,
        event: invoice.event || null,
        items: Array.isArray(invoice.items) ? invoice.items : [],
        quantity: Number(invoice.quantity || 0),
      },
    });
  } catch (err) {
    console.error("[invoice-resolve] crash:", err);

    return res.status(500).json({
      code: "INVOICE_LOOKUP_FAILED",
      message: "Could not load this invoice right now",
    });
  }
});

module.exports = router;
