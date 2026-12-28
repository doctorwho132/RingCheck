package com.ringcheck.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumberAnalyzerTest {

    @Test
    fun normalizeTaiwanMobileVariants() {
        assertEquals("0912345678", PhoneNumberAnalyzer.normalize("0912-345-678"))
        assertEquals("0912345678", PhoneNumberAnalyzer.normalize("+886912345678"))
        assertEquals("0912345678", PhoneNumberAnalyzer.normalize("+886 912 345 678"))
        assertEquals("0912345678", PhoneNumberAnalyzer.normalize("886912345678"))
        assertEquals("0912345678", PhoneNumberAnalyzer.normalize("+8860912345678"))
    }

    @Test
    fun detectTaiwanNccMobileCarriers() {
        val cht = PhoneNumberAnalyzer.analyze("0912-345-678")
        assertEquals("中華電信", PhoneNumberAnalyzer.detectTaiwanMobileCarrier(cht.normalizedNumber))
        assertTrue(cht.regionLabel.contains("中華電信"))

        val twm = PhoneNumberAnalyzer.analyze("0920-111-222")
        assertEquals("台灣大哥大", PhoneNumberAnalyzer.detectTaiwanMobileCarrier(twm.normalizedNumber))
        assertTrue(twm.regionLabel.contains("台灣大哥大"))

        val fet = PhoneNumberAnalyzer.analyze("0916-888-999")
        assertEquals("遠傳電信", PhoneNumberAnalyzer.detectTaiwanMobileCarrier(fet.normalizedNumber))
        assertTrue(fet.regionLabel.contains("遠傳電信"))
    }

    @Test
    fun detectTaiwanAreaCodesAndTypes() {
        val taipei = PhoneNumberAnalyzer.analyze("02-2345-6789")
        assertEquals("0223456789", taipei.normalizedNumber)
        assertTrue(taipei.regionLabel.contains("台北"))
        assertFalse(taipei.isInternational)
        assertFalse(taipei.isSpoofedTaiwanFormat)

        val taichung = PhoneNumberAnalyzer.analyze("0423456789")
        assertTrue(taichung.regionLabel.contains("台中"))

        val tollFree = PhoneNumberAnalyzer.analyze("0800-080-123")
        assertTrue(tollFree.regionLabel.contains("免付費"))

        val voip = PhoneNumberAnalyzer.analyze("07012345678")
        assertTrue(voip.numberTypeLabel.contains("VoIP"))
    }

    @Test
    fun detectSpoofedPlus886LandlineAndZeroPrefix() {
        val spoofedBank = PhoneNumberAnalyzer.analyze("+886221821988")
        assertEquals("0221821988", spoofedBank.normalizedNumber)
        assertTrue(spoofedBank.isInternational)
        assertTrue(spoofedBank.isSpoofedTaiwanFormat)
        assertTrue(spoofedBank.lookupKeys.contains("0221821988"))

        val spoofedZero = PhoneNumberAnalyzer.analyze("+8860912345678")
        assertTrue(spoofedZero.isSpoofedTaiwanFormat)
    }

    @Test
    fun detectInternationalCaller() {
        val cambodia = PhoneNumberAnalyzer.analyze("+85512345678")
        assertTrue(cambodia.isInternational)
        assertFalse(cambodia.isSpoofedTaiwanFormat)
        assertTrue(cambodia.regionLabel.contains("柬埔寨"))

        val hk = PhoneNumberAnalyzer.analyze("00285298765432")
        assertTrue(hk.isInternational)
        assertTrue(hk.regionLabel.contains("香港"))
    }

    @Test
    fun detectHiddenNumber() {
        val restricted = PhoneNumberAnalyzer.analyze(null, isRestrictedPresentation = true)
        assertTrue(restricted.isHidden)
        assertEquals("HIDDEN", restricted.normalizedNumber)

        val unknownText = PhoneNumberAnalyzer.analyze("private", isRestrictedPresentation = false)
        assertTrue(unknownText.isHidden)
    }
}
