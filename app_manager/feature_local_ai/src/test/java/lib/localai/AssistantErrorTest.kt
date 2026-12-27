package lib.localai

import lib.localai.model.Engine
import lib.localai.model.Running
import lib.localai.model.AssistantError
import lib.localai.model.Closing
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

    // After the assistant's process has died

    private val onCpu = Running("LIGHT", Engine.CPU)
    private val onGpu = Running("LIGHT", Engine.GPU)

    @Test
    fun `Tells if the system closed it for its memory`() {
        assertEquals(Closing.MEMORY, Closing.of(onCpu, Closing.LOW_MEMORY))
        assertEquals(Closing.MEMORY, Closing.of(onCpu, Closing.SIGNALED, status = 9))
        assertEquals(Closing.MEMORY, Closing.of(onCpu, Closing.EXCESSIVE_USE))
    }

    @Test
    fun `The GPU is to blame if it was in use`() {
        assertEquals(Closing.GPU, Closing.of(onGpu, Closing.CRASH_NATIVE))
        assertEquals(Closing.GPU, Closing.of(onGpu, Closing.LOW_MEMORY))
        assertEquals(Closing.GPU, Closing.of(onGpu, null))
    }

    @Test
    fun `Other crashes have no known cause`() {
        assertEquals(Closing.UNKNOWN, Closing.of(onCpu, Closing.CRASH_NATIVE))
        assertEquals(Closing.UNKNOWN, Closing.of(onCpu, Closing.SIGNALED, status = 11))
        assertEquals(Closing.UNKNOWN, Closing.of(onCpu, null))
    }

    @Test
    fun `Nothing to tell if it wasn't working, or was closed on purpose`() {
        assertNull(Closing.of(null, Closing.LOW_MEMORY))
        assertNull(Closing.of(onGpu, Closing.USER_REQUESTED))
        assertNull(Closing.of(onGpu, Closing.USER_STOPPED))
        assertNull(Closing.of(onCpu, Closing.UPDATED))
        assertNull(Closing.of(onCpu, Closing.EXIT_SELF))
    }
}
