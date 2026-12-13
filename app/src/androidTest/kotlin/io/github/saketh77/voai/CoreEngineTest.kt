// core-bridge: the released core, run as the app runs it.
package io.github.saketh77.voai

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CoreEngineTest {
    private fun asset(path: String, ofTheTest: Boolean = false): String {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = if (ofTheTest) instrumentation.context else instrumentation.targetContext
        return context.assets.open(path).bufferedReader().use { it.readText() }
    }

    @Test fun sameAnswersAsTheWebApp() = runBlocking {
        val cases = json.parseToJsonElement(asset("web-answers.json", ofTheTest = true)).jsonObject.getValue("cases").jsonArray.map { it.jsonObject }
        assertTrue(cases.size >= 7)
        for (case in cases) {
            val name = case.getValue("name").jsonPrimitive.content
            val said = Record()
            val views = CopyOnWriteArrayList<CoreView>()
            val ports = phone(said, case.getValue("capture").toString(), views)
            case["count"]?.let { count -> ports.countTablets = { count.toString() } }
            val engine = engine(ports)
            for (utterance in case.getValue("said") as JsonArray) {
                engine.heard(utterance.jsonArray[0].jsonPrimitive.content, utterance.jsonArray[1].jsonPrimitive.content)
            }
            assertEquals(name, case.getValue("spoken").jsonArray.map { it.jsonPrimitive.content }, said.toList())
            assertEquals(name, json.decodeFromJsonElement(CoreView.serializer(), case.getValue("view")), views.last())
            engine.end()
        }
    }

    @Test fun everyHostFunctionInTheContractIsSupplied() = runBlocking {
        val ports = HostPorts()
        ports.countTablets = { "{}" }
        ports.agent = { null }
        ports.haptic = { _, _, _ -> }
        val engine = engine(ports)
        val asked = Regex("\\bports\\.(\\w+)").findAll(asset("vendor/voai-core.js")).map { it.groupValues[1] }.toSortedSet()
        assertTrue(asked.size > 15)
        for (name in asked) assertNotEquals("ports.$name", "undefined", engine.evaluate("typeof ports.$name"))
        engine.end()
    }

    @Test fun whatTheServerCannotDoIsTurnedOff() = runBlocking {
        val ports = phone(Record())
        ports.agent = { null }
        ports.countTablets = { "{}" }
        val engine = engine(ports)
        engine.apply(ServerStatus.NOTHING)
        assertEquals("null", engine.evaluate("ports.agent"))
        assertEquals("null", engine.evaluate("ports.countTablets"))
        engine.apply(ServerStatus(voice = true, agent = true, cloud = true, visionFallback = true, textReader = "google"))
        assertEquals("function", engine.evaluate("typeof ports.countTablets"))
        assertEquals("function", engine.evaluate("typeof ports.agent.decide"))
        engine.end()
    }

    @Test fun anEndedSessionIsSilent() = runBlocking {
        val said = Record()
        val views = CopyOnWriteArrayList<CoreView>()
        val engine = engine(phone(said, views = views))
        engine.heard("How many are left?")
        val before = said.size to views.size
        assertTrue(before.first > 0)
        engine.end()
        engine.heard("open settings")
        engine.say("settings.sample")
        delay(300)
        assertEquals(before, said.size to views.size)
    }

    @Test fun cannotCountIsNullAndSaidAsSuch() = runBlocking {
        val said = Record()
        val engine = engine(phone(said))
        assertEquals("null", engine.evaluate("ports.countTablets"))
        engine.heard("How many are left?")
        assertTrue("$said", said.last().contains("count") && said.none { it.contains("entire strip") })
        engine.end()
    }

    @Test fun aFailingFunctionDoesNotStopTheApp() = runBlocking {
        val said = Record()
        val views = CopyOnWriteArrayList<CoreView>()
        val ports = phone(said, views = views)
        var time = 0L
        ports.capture = { error("broken") }
        ports.now = { time += 1000; time } // each look at the clock is a second later
        ports.say = { text, _, _ ->
            said.add(text)
            error("broken")
        }
        ports.cloud = { error("broken") }
        ports.cloudState = { CloudState(enabled = true, keyConfigured = true) }
        ports.agent = { error("broken") }
        ports.countTablets = { error("broken") }
        val engine = engine(ports)
        for (question in listOf("When does this expire?", "How many are left?", "What do you see around me?", "start over")) engine.heard(question)
        assertTrue(said.isNotEmpty())
        assertEquals("1", views.last().screen)
        engine.end()
    }

    @Test fun aSlowServerDoesNotBlockAndCanBeStopped() = runBlocking {
        val said = Record()
        val views = CopyOnWriteArrayList<CoreView>()
        val gate = CompletableDeferred<Unit>()
        var asked = false
        val ports = phone(said, views = views)
        ports.agent = {
            asked = true
            gate.await()
            null
        }
        val engine = engine(ports)
        val first = async { engine.heard("When does this expire?") }
        until { asked }
        engine.heard("start over")
        assertTrue("handled while the first still waits", first.isActive)
        assertEquals("1", views.last().screen)
        gate.complete(Unit)
        first.await()
        assertTrue("$said", said.isEmpty())
        engine.end()
    }

    @Test fun aSecondQuestionWaitsItsTurn() = runBlocking {
        val said = Record()
        val gate = CompletableDeferred<Unit>()
        var reads = 0
        val ports = phone(said)
        ports.capture = {
            if (reads++ == 0) gate.await()
            strip(2027, 2)
        }
        val engine = engine(ports)
        val first = async { engine.heard("When does this expire?") }
        until { reads > 0 }
        val second = async { engine.heard("What is this medicine?") }
        delay(100)
        gate.complete(Unit)
        first.await()
        second.await()
        until { said.size >= 2 }
        assertEquals("$said", 2, said.size)
        assertTrue("$said", said.first().contains("February 2027") && said.last().contains("Dolo 650"))
        engine.end()
    }

    private suspend fun cuesAndWords(label: String, ports: (Record) -> HostPorts = { phone(it, label) }): Record {
        val events = Record()
        val built = ports(events)
        built.haptic = { name, _, _ -> events.add("buzz:$name") }
        val engine = engine(built)
        engine.heard("Is this medicine expired?")
        delay(1000)
        engine.end()
        return events
    }

    @Test fun anExpiredMedicineBuzzesBeforeTheWarning() = runBlocking {
        val events = cuesAndWords(strip(2025, 2))
        assertEquals("$events", "buzz:expired", events.first())
        assertTrue("$events", events.size > 1)
    }

    @Test fun aGoodMedicineDoesNotBuzz() = runBlocking {
        val events = cuesAndWords(strip(2027, 2))
        assertTrue("$events", events.none { it.startsWith("buzz:") })
    }

    @Test fun aStripWithNoReadableExpiryEndsWithACaution() = runBlocking {
        val label = strip(2027, null)
        var time = 0L
        val events = cuesAndWords(label) { heard ->
            phone(heard, label).also { it.now = { time += 6000; time } } // the core's time budgets pass at once
        }
        assertEquals("$events", "buzz:caution", events.takeLast(2).first())
    }

    /** Why the app holds a call until the next sentence ends (HeldCall). */
    @Test fun theCoreDialsBeforeItSpeaks() = runBlocking {
        val events = Record()
        val ports = phone(events)
        ports.dial = { events.add("dial:$it") }
        val engine = engine(ports)
        engine.heard("I can not breathe please help")
        assertEquals("$events", "dial:108", events.first())
        assertTrue("$events", events.size > 1)
        engine.end()
    }

    @Test fun screenTextCuesAndLanguageComeFromTheCore() = runBlocking {
        val asked = Record()
        val ports = phone(Record())
        ports.setSpeechLanguage = { asked.add(it) }
        val engine = engine(ports)
        assertEquals("Start over", engine.strings("en")["startOver"])
        assertNotEquals("Start over", engine.strings("te")["startOver"])
        assertEquals(listOf(90.0, 90.0, 90.0, 120.0), engine.pattern("expired").pulses.map { it.ms })
        assertEquals(4, engine.pattern("count", 4).pulses.size)
        assertEquals(3, engine.pattern("caution").pulses.size)
        assertTrue(engine.pattern("nothing").pulses.isEmpty())
        assertTrue(engine.isEcho("this has expired", "Warning: this has expired. Please do not take it."))
        engine.heard("దీని ఎక్స్పైరీ ఎంత?", "te-IN")
        assertEquals(listOf("te-IN"), asked.toList())
        assertEquals("v1.6.0\n", asset("vendor/VERSION"))
        engine.end()
    }
}
