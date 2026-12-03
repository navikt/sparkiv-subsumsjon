package no.nav.helse.sparkiv

import com.github.navikt.tbd_libs.kafka.ConsumerProducerFactory
import no.nav.helse.sparkiv.db.PgMeldingDao
import no.nav.helse.sparkiv.domain.Identitetsnummer
import no.nav.sykepenger.libs.kafka.test.TestKafka
import no.nav.sykepenger.libs.postgres.TestDatabase
import no.nav.sykepenger.libs.testing.testdata.lagIdentitetsnummer
import org.apache.kafka.clients.producer.ProducerRecord
import org.junit.jupiter.api.Test
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.LocalDateTime
import java.util.*
import kotlin.concurrent.thread
import kotlin.test.assertEquals

class IntegrationTest {
    private val database = TestDatabase.start()
    private val kafka = TestKafka.start()
    private val kafkaConfig = LocalKafkaConfig(kafka.connectionProperties())

    @Test
    fun `lagrer subsumsjoner fra Kafka`() {
        val topic = "subsumsjon-${UUID.randomUUID()}"
        kafka.opprettTopics(topic)
        thread(isDaemon = true) {
            app(
                env = database.env() + mapOf("KAFKA_TOPIC" to topic, "CONSUMER_GROUP_ID" to "sparkiv-${UUID.randomUUID()}"),
                kafkaConfig = kafkaConfig,
            )
        }

        val fødselsnummer = lagIdentitetsnummer()
        ConsumerProducerFactory(kafkaConfig).createProducer(withShutdownHook = false).use { producer ->
            producer
                .send(
                    ProducerRecord(
                        topic,
                        """{"id": "${UUID.randomUUID()}", "fodselsnummer": "$fødselsnummer", "tidsstempel": "${LocalDateTime.now()}", "eventName": "subsumsjon"}""",
                    ),
                ).get()
        }

        try {
            assertEquals(1, ventPåMeldinger(fødselsnummer).size)
        } finally {
            stoppKonsumenten()
            database.stop()
        }
    }

    private fun ventPåMeldinger(fødselsnummer: String): List<String> {
        val meldingDao = PgMeldingDao(database.dataSource)
        val frist = System.currentTimeMillis() + 30_000
        while (System.currentTimeMillis() < frist) {
            val meldinger = runCatching { meldingDao.hentMeldinger(Identitetsnummer.fraString(fødselsnummer)) }.getOrDefault(emptyList())
            if (meldinger.isNotEmpty()) return meldinger
            Thread.sleep(200)
        }
        return emptyList()
    }

    private fun stoppKonsumenten() {
        HttpClient.newHttpClient().send(
            HttpRequest.newBuilder(URI("http://localhost:8080/stop")).GET().build(),
            HttpResponse.BodyHandlers.discarding(),
        )
    }
}
