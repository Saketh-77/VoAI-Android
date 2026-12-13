// voice: the speech stream, kept open the way the web app keeps it (web/js/io/stt.js).
package io.github.saketh77.voai

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private class FakeConnection(val language: String) : SpeechConnection {
    val server = Channel<SpeechEvent>(Channel.UNLIMITED)
    val sent = mutableListOf<ByteArray>()
    var ended = false
    override fun events() = server.receiveAsFlow()
    override fun send(audio: ByteArray) {
        sent.add(audio)
    }

    override fun end() {
        ended = true
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
private class Phone(scope: TestScope) {
    val opened = mutableListOf<FakeConnection>()
    val waits = mutableListOf<Long>()
    val heard = mutableListOf<SpeechEvent>()
    val states = mutableListOf<SpeechLink.State>()
    val link = SpeechLink(
        scope = scope.backgroundScope,
        open = { language -> FakeConnection(language).also(opened::add) },
        sleep = { waits.add(it) },
        heard = { heard.add(it) },
        changed = { states.add(it) },
    )
}

@OptIn(ExperimentalCoroutinesApi::class)
class SpeechTest {
    private fun test(block: TestScope.(Phone) -> Unit) = runTest { block(Phone(this)) }

    @Test fun aClosedStreamIsOpenedAgainWithGrowingWaits() = test { phone ->
        phone.link.listen()
        runCurrent()
        for (n in 0..5) { // the server refuses or drops it
            phone.opened[n].server.close()
            runCurrent()
        }
        assertEquals(listOf(1000L, 2000, 4000, 8000, 15000, 15000), phone.waits)
        assertEquals(SpeechLink.State.Unavailable("disconnected"), phone.states.last())
        // A stream that starts well resets the wait.
        phone.opened[6].server.trySend(SpeechEvent.Begin)
        runCurrent()
        phone.opened[6].server.close()
        runCurrent()
        assertEquals(1000L, phone.waits.last())
        assertEquals(SpeechLink.State.Listening, phone.states.last()) // the drop after a good stream says nothing
        assertEquals(8, phone.opened.size)
    }

    @Test fun aNewLanguageOpensANewStreamAtOnce() = test { phone ->
        phone.link.listen()
        runCurrent()
        phone.link.setLanguage("te-IN")
        runCurrent()
        assertEquals(listOf("auto", "te-IN"), phone.opened.map { it.language })
        assertEquals(true, phone.opened[0].ended)
        phone.link.setLanguage("te-IN")
        runCurrent()
        assertEquals(2, phone.opened.size)
        assertEquals(emptyList<Long>(), phone.waits)
        phone.link.send(byteArrayOf(1))
        runCurrent()
        assertEquals(1, phone.opened[1].sent.size)
    }

    @Test fun whatWasHeardIsPassedOnAndStoppingClosesTheStream() = test { phone ->
        phone.link.listen()
        runCurrent()
        phone.opened[0].server.trySend(SpeechEvent.Partial("how"))
        runCurrent()
        assertEquals(listOf<SpeechEvent>(SpeechEvent.Partial("how")), phone.heard)
        phone.link.stop()
        runCurrent()
        phone.opened[0].server.close()
        runCurrent()
        advanceTimeBy(60_000)
        assertEquals(1, phone.opened.size)
        assertEquals(true, phone.opened[0].ended)
    }

    @Test fun aMissingKeyIsNotRetried() = test { phone ->
        phone.link.listen()
        runCurrent()
        phone.opened[0].server.trySend(SpeechEvent.Error("key_not_set", true))
        runCurrent()
        phone.opened[0].server.close()
        runCurrent()
        assertEquals(1, phone.opened.size)
        assertEquals(SpeechLink.State.Unavailable("key_not_set"), phone.states.last())
    }
}
