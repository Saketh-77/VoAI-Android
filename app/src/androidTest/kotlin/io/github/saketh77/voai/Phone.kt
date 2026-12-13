// A stand-in phone for the core's tests.
package io.github.saketh77.voai

import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.delay

typealias Record = CopyOnWriteArrayList<String>

/** A strip with a name and an expiry date, in the core's reading shape. `month` null: no date was read. */
fun strip(year: Int, month: Int?): String {
    val expiry = if (month == null) "null" else """{"year":$year,"month":$month,"day":null}"""
    return """{"reading":{"name":"Dolo 650","ingredient":"paracetamol","expiry":$expiry,"dosage":null,"packCount":null,"warnings":[],"nutrition":[],
        "labelId":"DOLO650|$year-$month","lines":[{"text":"Dolo 650","score":0.99,"box":{"x":500,"y":300,"w":250,"h":60}}],"frame":{"width":1280,"height":720}},
        "quality":{"sharpness":300,"contrast":60,"brightness":120,"motion":2}}"""
}

/** A phone that works: reads `label`, speaks into `said`, and shows into `views`. */
fun phone(said: Record, label: String = strip(2027, 2), views: MutableList<CoreView> = CopyOnWriteArrayList()) = HostPorts().apply {
    capture = { label }
    say = { text, _, started ->
        said.add(text)
        started()
        SpeechResult.END
    }
    // Long silences never end in a test, so no question is repeated.
    sleep = { ms -> if (ms >= 8000) delay(600_000) }
    today = { Today(2026, 11, 28) }
    onView = { views.add(it) }
}

suspend fun engine(ports: HostPorts) = CoreEngine.start(InstrumentationRegistry.getInstrumentation().targetContext, ports)

suspend fun CoreEngine.heard(text: String, language: String = "en-IN") = hear(Utterance(text, sttLang = language))

suspend fun until(done: () -> Boolean) {
    for (i in 0 until 2000) {
        if (done()) return
        delay(5)
    }
    throw AssertionError("still waiting")
}
