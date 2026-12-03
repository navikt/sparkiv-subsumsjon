package no.nav.helse.sparkiv

import no.nav.sykepenger.libs.testing.testdata.lagIdentitetsnummer
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.intellij.lang.annotations.Language
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.util.*
import kotlin.test.assertEquals
import kotlin.test.assertSame

class SubsumsjonHåndtererTest {
    private val repository = FakeMeldingRepository()
    private val håndterer = SubsumsjonHåndterer(repository)

    @Test
    fun `lagrer komplett melding`() {
        val id = UUID.randomUUID()
        val fødselsnummer = lagIdentitetsnummer()
        val json = lagJson(id = "\"$id\"", fødselsnummer = "\"$fødselsnummer\"")

        håndterer.håndter(lagRecord(json))

        assertEquals(listOf(LagretMelding(fødselsnummer, id, "subsumsjon", json)), repository.meldinger)
        assertEquals(emptyList(), repository.mangelfulleMeldinger)
    }

    @Test
    fun `lagrer komplett melding med tidsstempel med tidssone`() {
        håndterer.håndter(lagRecord(lagJson(tidsstempel = "\"${ZonedDateTime.now()}\"")))

        assertEquals(1, repository.meldinger.size)
        assertEquals(emptyList(), repository.mangelfulleMeldinger)
    }

    @ParameterizedTest
    @ValueSource(strings = ["id", "fodselsnummer", "tidsstempel", "eventName"])
    fun `lagrer melding som mangler et felt som mangelfull`(felt: String) {
        val json =
            when (felt) {
                "id" -> lagJson(id = null)
                "fodselsnummer" -> lagJson(fødselsnummer = null)
                "tidsstempel" -> lagJson(tidsstempel = null)
                else -> lagJson(eventName = null)
            }

        håndterer.håndter(lagRecord(json, partisjon = 2, offset = 42))

        assertEquals(listOf(MangelfullMelding(2, 42, json)), repository.mangelfulleMeldinger)
        assertEquals(emptyList(), repository.meldinger)
    }

    @Test
    fun `lagrer melding med ugyldig id som mangelfull`() {
        val json = lagJson(id = "\"ikke-en-uuid\"")

        håndterer.håndter(lagRecord(json))

        assertEquals(listOf(MangelfullMelding(0, 0, json)), repository.mangelfulleMeldinger)
        assertEquals(emptyList(), repository.meldinger)
    }

    @Test
    fun `lagrer melding med ugyldig tidsstempel som mangelfull`() {
        val json = lagJson(tidsstempel = "\"ikke-et-tidsstempel\"")

        håndterer.håndter(lagRecord(json))

        assertEquals(listOf(MangelfullMelding(0, 0, json)), repository.mangelfulleMeldinger)
        assertEquals(emptyList(), repository.meldinger)
    }

    @Test
    fun `kaster feil fra lagringen videre`() {
        val feil = IllegalStateException("databasen er nede")
        val håndterer = SubsumsjonHåndterer(FeilendeMeldingRepository(feil))

        assertSame(feil, assertThrows<IllegalStateException> { håndterer.håndter(lagRecord(lagJson())) })
        assertSame(feil, assertThrows<IllegalStateException> { håndterer.håndter(lagRecord(lagJson(id = null))) })
    }

    private fun lagRecord(
        json: String,
        partisjon: Int = 0,
        offset: Long = 0,
    ) = ConsumerRecord<String, String>("topic", partisjon, offset, null, json)

    @Language("JSON")
    private fun lagJson(
        id: String? = "\"${UUID.randomUUID()}\"",
        fødselsnummer: String? = "\"${lagIdentitetsnummer()}\"",
        tidsstempel: String? = "\"${LocalDateTime.now()}\"",
        eventName: String? = "\"subsumsjon\"",
    ) = listOfNotNull(
        id?.let { "\"id\": $it" },
        fødselsnummer?.let { "\"fodselsnummer\": $it" },
        tidsstempel?.let { "\"tidsstempel\": $it" },
        eventName?.let { "\"eventName\": $it" },
    ).joinToString(prefix = "{", postfix = "}", separator = ",")

    private data class LagretMelding(
        val fødselsnummer: String,
        val id: UUID,
        val eventName: String,
        val json: String,
    )

    private data class MangelfullMelding(
        val partisjon: Int,
        val offset: Long,
        val json: String,
    )

    private class FeilendeMeldingRepository(
        private val feil: RuntimeException,
    ) : MeldingRepository {
        override fun lagreMelding(
            fødselsnummer: String,
            id: UUID,
            tidsstempel: ZonedDateTime,
            eventName: String,
            json: String,
        ) = throw feil

        override fun lagreMangelfullMelding(
            partisjon: Int,
            offset: Long,
            json: String,
        ) = throw feil
    }

    private class FakeMeldingRepository : MeldingRepository {
        val meldinger = mutableListOf<LagretMelding>()
        val mangelfulleMeldinger = mutableListOf<MangelfullMelding>()

        override fun lagreMelding(
            fødselsnummer: String,
            id: UUID,
            tidsstempel: ZonedDateTime,
            eventName: String,
            json: String,
        ) {
            meldinger.add(LagretMelding(fødselsnummer, id, eventName, json))
        }

        override fun lagreMangelfullMelding(
            partisjon: Int,
            offset: Long,
            json: String,
        ) {
            mangelfulleMeldinger.add(MangelfullMelding(partisjon, offset, json))
        }
    }
}
