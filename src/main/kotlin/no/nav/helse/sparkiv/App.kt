package no.nav.helse.sparkiv

import com.github.navikt.tbd_libs.kafka.AivenConfig
import com.github.navikt.tbd_libs.kafka.Config
import com.github.navikt.tbd_libs.kafka.ConsumerProducerFactory
import com.github.navikt.tbd_libs.naisful.naisApp
import io.ktor.server.application.ServerReady
import io.ktor.server.http.content.staticResources
import io.ktor.server.routing.routing
import io.micrometer.prometheusmetrics.PrometheusConfig
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import no.nav.helse.sparkiv.api.subsumsjonApi
import no.nav.helse.sparkiv.db.DataSourceBuilder
import no.nav.helse.sparkiv.db.PgMeldingDao
import no.nav.helse.sparkiv.kafka.SubsumsjonHåndterer
import no.nav.sykepenger.libs.logging.navngittLogger
import org.apache.kafka.clients.consumer.ConsumerConfig
import org.slf4j.LoggerFactory
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.util.*
import kotlin.time.Duration.Companion.seconds

private val logger = navngittLogger("no.nav.helse.sparkiv")

fun main() {
    app(System.getenv(), AivenConfig.default)
}

fun app(
    env: Map<String, String>,
    kafkaConfig: Config,
) {
    val factory = ConsumerProducerFactory(kafkaConfig)
    val dataSourceBuilder = DataSourceBuilder(env)
    val meldingDao = PgMeldingDao(dataSourceBuilder.getDataSource())
    val kafkaTopic = env.getValue("KAFKA_TOPIC")
    val groupId = env.getValue("CONSUMER_GROUP_ID")
    val recordConsumer =
        factory.createRecordConsumer(
            groupId = groupId,
            topics = listOf(kafkaTopic),
            properties = Properties().apply { this[ConsumerConfig.AUTO_OFFSET_RESET_CONFIG] = "earliest" },
            håndterer = SubsumsjonHåndterer(meldingDao)::håndter,
        )
    var consumerJob: Job? = null

    // Toggle for å skru av/på søk på fødselsnummer. Skal kun være "true" i dev inntil løsningen
    // er sikret med autentisering (se KAN_SE_SUBSUMSJONER i .nais/sparkiv-subsumsjon.*-gcp.yaml).
    val kanSeSubsumsjoner = env["KAN_SE_SUBSUMSJONER"] == "true"

    val app =
        naisApp(
            meterRegistry = PrometheusMeterRegistry(PrometheusConfig.DEFAULT),
            objectMapper = jacksonObjectMapper(),
            applicationLogger = LoggerFactory.getLogger("no.nav.helse.sparkiv"),
            callLogger = LoggerFactory.getLogger("no.nav.helse.sparkiv.calls"),
            applicationModule = {
                routing {
                    // Frontendens statiske filer (bygget med pnpm i frontend/, kopiert inn i static/ av
                    // build.gradle.kts sin processResources-task) serveres på samme origin som API-et.
                    staticResources("/", "static")
                    if (kanSeSubsumsjoner) subsumsjonApi(meldingDao)
                }
            },
            gracefulShutdownDelay = 10.seconds,
            statusPagesConfig = {},
            preStopHook = {
                recordConsumer.stop()
                consumerJob?.join()
            },
        )

    app.monitor.subscribe(ServerReady) {
        val exceptionHandler =
            CoroutineExceptionHandler { _, throwable ->
                logger.error("Konsumeringen av subsumsjoner feilet, stopper appen", throwable)
                app.stop()
            }
        dataSourceBuilder.migrate()
        val scope = CoroutineScope(Dispatchers.IO + exceptionHandler)
        consumerJob =
            scope.launch {
                recordConsumer.run()
            }
    }

    app.start(wait = true)
}
