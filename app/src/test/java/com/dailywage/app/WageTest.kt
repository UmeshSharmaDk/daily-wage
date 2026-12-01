package com.dailywage.app

import org.junit.Assert.assertEquals
import org.junit.Test

class WageTest {
    @Test fun wageCountsPresentHalfAndAbsent() {
        val roles = listOf(Role("Labour", 500.0))
        val w = Worker("1", "Satpal", "Labour", mapOf(
            "2026-11-01" to PRESENT, "2026-11-02" to HALF, "2026-11-03" to ABSENT, "2026-12-01" to PRESENT,
        ))
        assertEquals(1.5, w.days("2026-11"), 0.0)
        assertEquals(750.0, w.wage(roles, "2026-11"), 0.0)
        assertEquals(1250.0, w.wage(roles), 0.0)
        assertEquals(0.0, w.copy(role = "Gone").wage(roles), 0.0)
        assertEquals(null, w.mark("2026-11-01", null).marks["2026-11-01"])
        assertEquals(1, w.count(HALF))
        assertEquals(2500.0, Work("w", "Site", listOf(w, w)).earned(roles), 0.0)
        assertEquals("₹1,00,000", 100000.0.money())
        val p = w.copy(payments = listOf(Payment("1", "2026-11-05", 300.0), Payment("2", "2026-12-02", 1000.0)))
        assertEquals(300.0, p.paid("2026-11"), 0.0)
        assertEquals(-50.0, p.balance(roles), 0.0) // earned 1250, paid 1300
        assertEquals(-100.0, Work("w", "Site", listOf(p, p)).balance(roles), 0.0)
        assertEquals("-₹50", (-50.0).money())
        assertEquals("₹500", 500.0.money())
        assertEquals("₹12,34,567.5", 1234567.5.money())
    }
}
