package lib.pdftools.unlock

import org.junit.Assert.assertEquals
import org.junit.Test

class UnlockPlanTest {

    @Test
    fun aPdfWithoutProtectionStaysAsItIs() {
        assertEquals(UnlockPlan.NOT_PROTECTED, UnlockPlan.of(encrypted = false, fullAccess = true, needsPasswordToOpen = false))
    }

    @Test
    fun withThePasswordThatAllowsEverythingAllTheProtectionGoes() {
        assertEquals(UnlockPlan.REMOVE_ALL, UnlockPlan.of(encrypted = true, fullAccess = true, needsPasswordToOpen = true))
        assertEquals(UnlockPlan.REMOVE_ALL, UnlockPlan.of(encrypted = true, fullAccess = true, needsPasswordToOpen = false))
    }

    @Test
    fun withThePasswordToOpenItOnlyThatPasswordGoesAndTheAuthorsLimitsStay() {
        assertEquals(UnlockPlan.KEEP_RESTRICTIONS, UnlockPlan.of(encrypted = true, fullAccess = false, needsPasswordToOpen = true))
    }

    @Test
    fun theAuthorsLimitsNeedTheirPassword() {
        assertEquals(UnlockPlan.NEEDS_OWNER_PASSWORD, UnlockPlan.of(encrypted = true, fullAccess = false, needsPasswordToOpen = false))
    }
}
