package com.homeflixlab.bribebank.feature.home

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * What tickets are worth in money, at the family's rate (tickets per one unit of currency, set in
 * family settings). Parents only: kids see tickets, never money. The currency is the phone's
 * (its locale), falling back to dollars when the locale names no country.
 */
object TicketValue {

    /** "$2.50" for 25 tickets at 10 per $1; whole amounts drop the cents ("$5"). Null without a rate. */
    fun format(tickets: Int, ticketsPerUnit: Int?, locale: Locale = Locale.getDefault()): String? {
        if (ticketsPerUnit == null || ticketsPerUnit <= 0) return null
        val currency = currencyFor(locale)
        val digits = currency.defaultFractionDigits.coerceAtLeast(0)
        val amount = BigDecimal(tickets).divide(BigDecimal(ticketsPerUnit), digits, RoundingMode.HALF_UP)
        val whole = amount.stripTrailingZeros().scale() <= 0
        val formatter = NumberFormat.getCurrencyInstance(locale).apply {
            this.currency = currency
            minimumFractionDigits = if (whole) 0 else digits
            maximumFractionDigits = digits
        }
        return formatter.format(amount)
    }

    /** One unit of the currency, for "Tickets per $1". */
    fun oneUnit(locale: Locale = Locale.getDefault()): String = format(1, 1, locale)!!

    /** "25 tickets · $2.50", or just "25 tickets" without a rate. */
    fun label(tickets: Int, ticketsPerUnit: Int?, locale: Locale = Locale.getDefault()): String {
        val count = if (tickets == 1) "1 ticket" else "$tickets tickets"
        return format(tickets, ticketsPerUnit, locale)?.let { "$count · $it" } ?: count
    }

    private fun currencyFor(locale: Locale): Currency =
        runCatching { Currency.getInstance(locale) }.getOrNull()
            ?.takeUnless { it.currencyCode == "XXX" }
            ?: Currency.getInstance("USD")
}
