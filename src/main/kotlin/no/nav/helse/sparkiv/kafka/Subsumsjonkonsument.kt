package no.nav.helse.sparkiv.kafka

import com.github.navikt.tbd_libs.kafka.RecordConsumer
import no.nav.sykepenger.libs.logging.loggError
import kotlin.concurrent.thread

internal class Subsumsjonkonsument(
    private val recordConsumer: RecordConsumer<*, *>,
) {
    @Volatile
    private var tråd: Thread? = null

    fun start(vedFeil: () -> Unit) {
        tråd =
            thread(name = "subsumsjonkonsument") {
                try {
                    recordConsumer.run()
                } catch (err: Throwable) {
                    loggError("Konsumeringen av subsumsjoner feilet, stopper appen", err)
                    vedFeil()
                }
            }
    }

    fun stopp() {
        recordConsumer.stop()
        tråd?.join()
    }
}
