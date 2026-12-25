package com.unverified.app.core

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/**
 * Arbitrary-precision economy engine for Unverified.
 * Uses BigDecimal/BigInteger so post-Level 200 scaling never overflows.
 */
object EconomyEngine {

    /**
     * Single exposed balancing constant controlling exponential tap growth across all 200+ levels.
     */
    const val TAP_GROWTH_FACTOR: Double = 1.048

    private val MC = MathContext(40, RoundingMode.HALF_UP)
    private val BASE_POWER_RATE = BigDecimal("1.15")
    private val GROWTH_BD = BigDecimal(TAP_GROWTH_FACTOR.toString())

    fun basePointsPerTap(level: Int): BigInteger {
        if (level <= 0) return BigInteger.ONE
        val expTerm = powBigDecimal(BASE_POWER_RATE, level)
        val linearTerm = BigDecimal.valueOf(2L * level.toLong())
        return expTerm.add(linearTerm, MC).setScale(0, RoundingMode.FLOOR).toBigInteger()
    }

    fun baselineTapsPerUpgrade(level: Int): BigInteger {
        val safeL = level.coerceAtLeast(0)
        val expTerm = powBigDecimal(GROWTH_BD, safeL).multiply(BigDecimal.valueOf(20L), MC)
        val linearTerm = BigDecimal.valueOf(22L * safeL.toLong())
        return expTerm.add(linearTerm, MC).setScale(0, RoundingMode.FLOOR).toBigInteger()
    }

    fun unreducedUpgradeCost(level: Int): BigInteger {
        return basePointsPerTap(level).multiply(baselineTapsPerUpgrade(level))
    }

    /** Running sums: milestoneCache[i] = unreducedUpgradeCost(0) + ... + unreducedUpgradeCost(i). */
    private val milestoneCache = ArrayList<BigInteger>()

    /**
     * Cumulative Amplify milestone: total points the counter must have reached for the player
     * to Amplify from [level] to level + 1. Points are never spent, so this equals the running
     * sum of unreducedUpgradeCost(0) through unreducedUpgradeCost(level).
     * The cache grows on demand, supporting endless levels past 200.
     */
    @Synchronized
    fun amplifyMilestone(level: Int): BigInteger {
        val safeL = level.coerceAtLeast(0)
        while (milestoneCache.size <= safeL) {
            val i = milestoneCache.size
            val prev = if (i == 0) BigInteger.ZERO else milestoneCache[i - 1]
            milestoneCache.add(prev.add(unreducedUpgradeCost(i)))
        }
        return milestoneCache[safeL]
    }

    fun multiplyPoints(base: BigInteger, multiplier: Double): BigInteger {
        if (base <= BigInteger.ZERO) return BigInteger.ZERO
        val bdMult = BigDecimal.valueOf(multiplier)
        val scaled = BigDecimal(base).multiply(bdMult, MC)
            .setScale(0, RoundingMode.HALF_UP)
            .toBigInteger()
        return if (scaled < BigInteger.ONE) BigInteger.ONE else scaled
    }

    private fun powBigDecimal(base: BigDecimal, exponent: Int): BigDecimal {
        if (exponent <= 0) return BigDecimal.ONE
        var result = BigDecimal.ONE
        var b = base
        var e = exponent
        while (e > 0) {
            if ((e and 1) == 1) result = result.multiply(b, MC)
            b = b.multiply(b, MC)
            e = e shr 1
        }
        return result
    }

    private val SUFFIXES = arrayOf(
        "", "K", "M", "B", "T", "Q", "Qi", "Sx", "Sp", "Oc", "No", "Dc",
        "Ud", "Dd", "Td", "Qad", "Qid", "Sxd", "Spd", "Ocd", "Nod", "Vg"
    )

    fun formatNumber(value: BigInteger): String {
        val negative = value < BigInteger.ZERO
        val abs = value.abs()
        val prefix = if (negative) "-" else ""
        if (abs < BigInteger.valueOf(1_000_000L)) {
            return prefix + NumberFormat.getIntegerInstance(Locale.US).format(abs)
        }
        val str = abs.toString()
        val digits = str.length
        val groupIndex = (digits - 1) / 3
        if (groupIndex < SUFFIXES.size) {
            val leadDigits = digits - groupIndex * 3
            val intPart = str.substring(0, leadDigits)
            val fracLen = if (leadDigits <= 2) 2 else 1
            val fracPart = str.substring(leadDigits, (leadDigits + fracLen).coerceAtMost(str.length))
            return "$prefix$intPart.$fracPart${SUFFIXES[groupIndex]}"
        }
        val exp = digits - 1
        val mantissa = "${str[0]}.${str.substring(1, 3.coerceAtMost(str.length))}"
        return "$prefix${mantissa}e$exp"
    }
}
