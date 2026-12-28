package lib.localai

import lib.localai.model.AssistantError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException
import java.util.concurrent.ExecutionException

class AssistantErrorTest {

    private fun of(error: Throwable, isThere: Boolean = true, isIntact: Boolean = true) = AssistantError.of(error, isThere) { isIntact }

    @Test
    fun `Knows a lack of memory, however it's told`() {
        assertEquals(AssistantError.MEMORY, of(OutOfMemoryError()))
        assertEquals(AssistantError.MEMORY, of(ExecutionException(RuntimeException("RESOURCE_EXHAUSTED: arena"))))
        assertEquals(AssistantError.MEMORY, of(RuntimeException("Failed to allocate tensors")))
        assertEquals(AssistantError.MEMORY, of(RuntimeException("mmap: Cannot allocate memory")))
        assertEquals(AssistantError.MEMORY, of(RuntimeException("std::bad_alloc")))
    }

    @Test
    fun `Knows a model that is gone or damaged`() {
        assertEquals(AssistantError.MODEL_MISSING, of(RuntimeException("open() failed"), isThere = false))
        assertEquals(AssistantError.MODEL_DAMAGED, of(RuntimeException("INVALID_ARGUMENT"), isIntact = false))
    }

    @Test
    fun `Knows a full device`() {
        assertEquals(AssistantError.NO_ROOM, of(IOException("write failed: ENOSPC (No space left on device)")))
    }

    @Test
    fun `The model is only read again if nothing else explains it`() {
        assertEquals(AssistantError.MEMORY, AssistantError.of(OutOfMemoryError(), true) { throw AssertionError() })
    }

    @Test
    fun `Anything else is told as it is, unknown`() {
        assertEquals(AssistantError.OTHER, of(RuntimeException("INTERNAL")))
        assertEquals(AssistantError.OTHER, of(RuntimeException()))
    }

    @Test
    fun `A text without letters or numbers can't be worked on`() {
        assertEquals(AssistantError.NO_TEXT, AssistantError.ofText(" \n\t—•"))
        assertEquals(AssistantError.NO_TEXT, AssistantError.ofText(""))
        assertNull(AssistantError.ofText("— 7"))
        assertNull(AssistantError.ofText("ñ"))
        assertNull(AssistantError.ofText("東京"))
    }

    // When the process with the model has died

    @Test
    fun `Tells if the system ended it for its memory`() {
        assertEquals(AssistantError.MEMORY, AssistantError.ofDeath(AssistantError.LOW_MEMORY))
        assertEquals(AssistantError.MEMORY, AssistantError.ofDeath(AssistantError.EXCESSIVE_USE))
        assertEquals(AssistantError.MEMORY, AssistantError.ofDeath(AssistantError.SIGNALED, status = 9))
    }

    @Test
    fun `Other ends have no known cause`() {
        assertEquals(AssistantError.CLOSED, AssistantError.ofDeath(AssistantError.SIGNALED, status = 11))
        assertEquals(AssistantError.CLOSED, AssistantError.ofDeath(5))
        assertEquals(AssistantError.CLOSED, AssistantError.ofDeath(null))
    }
}
