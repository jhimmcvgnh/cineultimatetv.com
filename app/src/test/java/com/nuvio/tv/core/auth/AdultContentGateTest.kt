package com.nuvio.tv.core.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AdultContentGateTest {

    @Test
    fun `valid CPF and 18 plus birth date succeeds without exposing raw CPF in hash`() {
        // 52998224725 is a well-known mathematically valid test CPF (Modulo 11)
        val result = CpfAgeValidator.validate(
            userId = "user-123",
            rawCpf = "529.982.247-25",
            dayInput = "15",
            monthInput = "05",
            yearInput = "1995",
            today = LocalDate.of(2026, 12, 13)
        )

        assertTrue(result is CpfAgeValidationResult.Valid)
        val valid = result as CpfAgeValidationResult.Valid
        assertTrue(valid.ageYears >= 18)
        assertTrue(valid.verificationHash.length == 64)
        assertFalse(valid.verificationHash.contains("52998224725"))
    }

    @Test
    fun `invalid CPF check digits or repeated digits are rejected`() {
        val repeated = CpfAgeValidator.validate(
            userId = "user-123",
            rawCpf = "11111111111",
            dayInput = "10",
            monthInput = "01",
            yearInput = "1990",
            today = LocalDate.of(2026, 12, 13)
        )
        val badDigit = CpfAgeValidator.validate(
            userId = "user-123",
            rawCpf = "52998224726",
            dayInput = "10",
            monthInput = "01",
            yearInput = "1990",
            today = LocalDate.of(2026, 12, 13)
        )

        assertTrue(repeated is CpfAgeValidationResult.Invalid)
        assertTrue(badDigit is CpfAgeValidationResult.Invalid)
    }

    @Test
    fun `minor age and invalid calendar date are rejected`() {
        val minor = CpfAgeValidator.validate(
            userId = "user-123",
            rawCpf = "52998224725",
            dayInput = "14",
            monthInput = "12",
            yearInput = "2008",
            today = LocalDate.of(2026, 12, 13)
        )
        val impossibleDate = CpfAgeValidator.validate(
            userId = "user-123",
            rawCpf = "52998224725",
            dayInput = "31",
            monthInput = "02",
            yearInput = "1995",
            today = LocalDate.of(2026, 12, 13)
        )

        assertTrue(minor is CpfAgeValidationResult.Invalid)
        assertTrue(impossibleDate is CpfAgeValidationResult.Invalid)
    }

    @Test
    fun `adult addon URL matcher strictly identifies all 3 configured +18 addons`() {
        AdultContentGate.ADULT_ADDON_URLS.forEach { url ->
            assertTrue("Expected $url to be classified as +18", AdultContentGate.isAdultAddonUrl(url))
            val stripped = url.removeSuffix("/manifest.json")
            assertTrue("Expected $stripped to be classified as +18", AdultContentGate.isAdultAddonUrl(stripped))
        }
        assertFalse(AdultContentGate.isAdultAddonUrl("https://catalog.nuvio.tv/manifest.json"))
        assertFalse(AdultContentGate.isAdultAddonUrl("https://torrentio.strem.fun/language=portuguese"))
    }

    @Test
    fun `adult addons remain locked until account has 50 percent VIP reward AND matching user verification`() {
        val standardSession = SavedHostSession(userId = "u1", email = "a@gmail.com", vipUnlocked = false, hasDiscount = false)
        val vipSession = SavedHostSession(userId = "u1", email = "a@gmail.com", vipUnlocked = false, hasDiscount = true)
        val verification = PersistedAdultVerification(
            userId = "u1",
            verificationHash = "abc123",
            verifiedAtEpochMs = 1_000L,
            adultAddonsEnabled = true
        )
        val otherUserVerification = verification.copy(userId = "u2")
        val disabledVerification = verification.copy(adultAddonsEnabled = false)

        assertFalse(AdultContentGate.computeUnlocked(standardSession, verification))
        assertFalse(AdultContentGate.computeUnlocked(vipSession, null))
        assertFalse(AdultContentGate.computeUnlocked(vipSession, otherUserVerification))
        assertFalse(AdultContentGate.computeUnlocked(vipSession, disabledVerification))
        assertTrue(AdultContentGate.computeUnlocked(vipSession, verification))
    }
}
