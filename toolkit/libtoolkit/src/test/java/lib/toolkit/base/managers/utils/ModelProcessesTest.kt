package lib.toolkit.base.managers.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelProcessesTest {

    @Test
    fun `The processes of the models`() {
        assertTrue(ModelProcesses.isOne("app.androffice:ai"))
        assertTrue(ModelProcesses.isOne("app.androffice:gpu"))
    }

    @Test
    fun `Those with something on the screen are others`() {
        assertFalse(ModelProcesses.isOne("app.androffice"))
        assertFalse(ModelProcesses.isOne("app.androffice:second"))
        assertFalse(ModelProcesses.isOne("app.androffice:air"))
        assertFalse(ModelProcesses.isOne(null))
    }
}
