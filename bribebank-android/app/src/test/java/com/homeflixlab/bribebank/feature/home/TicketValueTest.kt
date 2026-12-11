package com.homeflixlab.bribebank.feature.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class TicketValueTest {

    private val us = Locale.US

    @Test fun `tickets turn into money at the family rate`() {
        assertEquals("\$2.50", TicketValue.format(25, 10, us))
        assertEquals("\$0.10", TicketValue.format(1, 10, us))
    }

    @Test fun `whole amounts drop the cents`() {
        assertEquals("\$5", TicketValue.format(50, 10, us))
        assertEquals("\$0", TicketValue.format(0, 10, us))
    }

    @Test fun `amounts round to the nearest cent`() {
        assertEquals("\$0.33", TicketValue.format(1, 3, us))
        assertEquals("\$0.67", TicketValue.format(2, 3, us))
    }

    @Test fun `no rate means no money`() {
        assertNull(TicketValue.format(25, 0, us))
        assertNull(TicketValue.format(25, null, us))
        assertEquals("25 tickets", TicketValue.label(25, 0, us))
    }

    @Test fun `large balances keep grouping`() {
        assertEquals("\$12,345.60", TicketValue.format(123_456, 10, us))
    }

    @Test fun `the phone's currency is used`() {
        assertEquals("2,50 €", TicketValue.format(25, 10, Locale.GERMANY)!!.replace(' ', ' '))
        assertEquals("£1", TicketValue.oneUnit(Locale.UK))
        // Yen has no minor unit: round to whole yen.
        assertEquals("￥3", TicketValue.format(25, 10, Locale.JAPAN))
    }

    @Test fun `a locale without a country falls back to dollars`() {
        assertEquals("\$1", TicketValue.oneUnit(Locale.ENGLISH))
    }

    @Test fun `labels read naturally`() {
        assertEquals("25 tickets · \$2.50", TicketValue.label(25, 10, us))
        assertEquals("1 ticket · \$0.10", TicketValue.label(1, 10, us))
    }
}
