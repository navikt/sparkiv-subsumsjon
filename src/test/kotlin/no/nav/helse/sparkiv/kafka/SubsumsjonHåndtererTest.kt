package no.nav.helse.sparkiv.kafka

import no.nav.helse.sparkiv.application.MeldingDao
import no.nav.helse.sparkiv.domain.Identitetsnummer
import no.nav.helse.sparkiv.domain.Subsumsjon
import no.nav.sykepenger.libs.testing.testdata.lagIdentitetsnummer
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.intellij.lang.annotations.Language
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.Instant
import java.time.LocalDateTime
import java.util.*
import kotlin.test.assertEquals
import kotlin.test.assertSame

class SubsumsjonHåndtererTest {
    private val meldingDao = InMemoryMeldingDao()
    private val håndterer = SubsumsjonHåndterer(meldingDao)

    @Test
    fun `lagrer komplett melding`() {
        val id = UUID.randomUUID()
        val fødselsnummer = lagIdentitetsnummer()
        val json = lagJson(id = "\"$id\"", fødselsnummer = "\"$fødselsnummer\"", tidsstempel = "\"2026-06-01T12:00:00Z\"")

        håndterer.håndter(lagRecord(json))

        assertEquals(listOf(Subsumsjon(Identitetsnummer.fraString(fødselsnummer), Subsumsjon.Id(id), "subsumsjon", Instant.parse("2026-06-01T12:00:00Z"), json)), meldingDao.meldinger)
        assertEquals(emptyList(), meldingDao.mangelfulleMeldinger)
    }

    @Test
    fun `tolker tidsstempel med tidssone`() {
        håndterer.håndter(lagRecord(lagJson(tidsstempel = "\"2026-06-01T12:00:00+02:00[Europe/Oslo]\"")))

        assertEquals(Instant.parse("2026-06-01T10:00:00Z"), meldingDao.meldinger.single().tidsstempel)
    }

    @Test
    fun `tolker tidsstempel uten tidssone som Oslo-tid`() {
        håndterer.håndter(lagRecord(lagJson(tidsstempel = "\"2026-01-01T12:00:00\"")))

        assertEquals(Instant.parse("2026-01-01T11:00:00Z"), meldingDao.meldinger.single().tidsstempel)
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

        assertEquals(listOf(MangelfullMelding(2, 42, json)), meldingDao.mangelfulleMeldinger)
        assertEquals(emptyList(), meldingDao.meldinger)
    }

    @Test
    fun `lagrer melding med ugyldig id som mangelfull`() {
        val json = lagJson(id = "\"ikke-en-uuid\"")

        håndterer.håndter(lagRecord(json))

        assertEquals(listOf(MangelfullMelding(0, 0, json)), meldingDao.mangelfulleMeldinger)
        assertEquals(emptyList(), meldingDao.meldinger)
    }

    @Test
    fun `lagrer melding med ugyldig fødselsnummer som mangelfull`() {
        val json = lagJson(fødselsnummer = "\"1234\"")

        håndterer.håndter(lagRecord(json))

        assertEquals(listOf(MangelfullMelding(0, 0, json)), meldingDao.mangelfulleMeldinger)
        assertEquals(emptyList(), meldingDao.meldinger)
    }

    @Test
    fun `lagrer melding med ugyldig tidsstempel som mangelfull`() {
        val json = lagJson(tidsstempel = "\"ikke-et-tidsstempel\"")

        håndterer.håndter(lagRecord(json))

        assertEquals(listOf(MangelfullMelding(0, 0, json)), meldingDao.mangelfulleMeldinger)
        assertEquals(emptyList(), meldingDao.meldinger)
    }

    @Test
    fun `kaster feil fra lagringen videre`() {
        val feil = IllegalStateException("databasen er nede")
        val håndterer = SubsumsjonHåndterer(FeilendeMeldingDao(feil))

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

    private data class MangelfullMelding(
        val partisjon: Int,
        val offset: Long,
        val json: String,
    )

    private class FeilendeMeldingDao(
        private val feil: RuntimeException,
    ) : MeldingDao {
        override fun lagreMelding(subsumsjon: Subsumsjon) = throw feil

        override fun lagreMangelfullMelding(
            partisjon: Int,
            offset: Long,
            json: String,
        ) = throw feil

        override fun hentMeldinger(vedtaksperiodeId: UUID): List<String> = throw feil

        override fun hentMeldinger(fødselsnummer: Identitetsnummer): List<String> = throw feil
    }

    private class InMemoryMeldingDao : MeldingDao {
        val meldinger = mutableListOf<Subsumsjon>()
        val mangelfulleMeldinger = mutableListOf<MangelfullMelding>()

        override fun lagreMelding(subsumsjon: Subsumsjon) {
            meldinger.add(subsumsjon)
        }

        override fun lagreMangelfullMelding(
            partisjon: Int,
            offset: Long,
            json: String,
        ) {
            mangelfulleMeldinger.add(MangelfullMelding(partisjon, offset, json))
        }

        override fun hentMeldinger(vedtaksperiodeId: UUID): List<String> = error("Brukes ikke av håndtereren")

        override fun hentMeldinger(fødselsnummer: Identitetsnummer): List<String> = error("Brukes ikke av håndtereren")
    }
}
