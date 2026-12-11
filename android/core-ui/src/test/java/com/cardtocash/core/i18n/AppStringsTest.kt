package com.cardtocash.core.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStringsTest {
    @Test
    fun englishAndTamilStringsAreDistinctAndNonBlank() {
        assertEquals(EnStrings, stringsFor(AppLanguage.ENGLISH))
        assertEquals(TaStrings, stringsFor(AppLanguage.TAMIL))
        assertNotEquals(EnStrings.loginTitle, TaStrings.loginTitle)
        assertNotEquals(EnStrings.submitWithdrawal, TaStrings.submitWithdrawal)
        assertTrue(TaStrings.appCustomerTitle.isNotBlank())
        assertTrue(TaStrings.appAdminTitle.isNotBlank())
    }

    @Test
    fun appLanguageFromCodeDefaultsToEnglish() {
        assertEquals(AppLanguage.TAMIL, AppLanguage.fromCode("ta"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("en"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode(null))
    }
}
