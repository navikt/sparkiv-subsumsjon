package no.nav.helse.sparkiv

import kotliquery.queryOf
import kotliquery.sessionOf
import no.nav.sykepenger.libs.postgres.TestDatabase
import no.nav.sykepenger.libs.testing.testdata.lagIdentitetsnummer
import org.intellij.lang.annotations.Language
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.*
import kotlin.random.Random
import kotlin.test.assertEquals

class MeldingDaoTest {
    @Test
    fun `lagre melding`() {
        val fødselsnummer = Identitetsnummer.fraString(lagIdentitetsnummer())
        val id = Subsumsjon.Id(UUID.randomUUID())
        val tidsstempel = Instant.now().truncatedTo(ChronoUnit.SECONDS)
        val eventName = "subsumsjon"

        @Language("JSON")
        val melding = """{"foo": "bar"}"""

        val dao = MeldingDao(database.dataSource)
        dao.lagreMelding(Subsumsjon(fødselsnummer, id, eventName, tidsstempel, melding))
        assertMeldingIDb(
            forventetId = id.verdi,
            forventetFødselsnummer = fødselsnummer.verdi,
            forventetEventName = eventName,
            forventetTidsstempel = tidsstempel,
            forventetJson = melding,
        )
    }

    @Test
    fun `hent meldinger for vedtaksperiodeId`() {
        val fødselsnummer = Identitetsnummer.fraString(lagIdentitetsnummer())
        val vedtaksperiodeId = UUID.randomUUID()
        val behandlingId = UUID.randomUUID()
        val dao = MeldingDao(database.dataSource)

        val meldinger =
            listOf(
                """{"vedtaksperiodeId": "$vedtaksperiodeId", "behandlingId": "$behandlingId", "paragraf": "8-2"}""",
                """{"vedtaksperiodeId": "$vedtaksperiodeId", "behandlingId": "$behandlingId", "paragraf": "8-13"}""",
            )
        meldinger.forEach { melding ->
            dao.lagreMelding(lagSubsumsjon(fødselsnummer, melding))
        }
        // en melding for en annen vedtaksperiode skal ikke være med i resultatet
        dao.lagreMelding(lagSubsumsjon(fødselsnummer, """{"vedtaksperiodeId": "${UUID.randomUUID()}"}"""))

        val resultat = dao.hentMeldinger(vedtaksperiodeId)
        assertEquals(meldinger.size, resultat.size)
    }

    @Test
    fun `hent meldinger for fødselsnummer`() {
        val fødselsnummer = Identitetsnummer.fraString(lagIdentitetsnummer())
        val dao = MeldingDao(database.dataSource)

        val meldinger =
            listOf(
                """{"vedtaksperiodeId": "${UUID.randomUUID()}", "paragraf": "8-2"}""",
                """{"vedtaksperiodeId": "${UUID.randomUUID()}", "paragraf": "8-13"}""",
            )
        meldinger.forEach { melding ->
            dao.lagreMelding(lagSubsumsjon(fødselsnummer, melding))
        }
        // en melding for et annet fødselsnummer skal ikke være med i resultatet
        dao.lagreMelding(lagSubsumsjon(Identitetsnummer.fraString(lagIdentitetsnummer()), """{"vedtaksperiodeId": "${UUID.randomUUID()}"}"""))

        val resultat = dao.hentMeldinger(fødselsnummer)
        assertEquals(meldinger.size, resultat.size)
    }

    @Test
    fun `lagre mangelfull melding`() {
        @Language("JSON")
        val melding = """{"foo": "bar"}"""
        val partisjon = Random.nextInt()
        val offset = Random.nextLong()

        val dao = MeldingDao(database.dataSource)
        dao.lagreMangelfullMelding(partisjon, offset, melding)
        assertMangelfullMeldingIDb(
            forventetPartisjon = partisjon,
            forventetOffset = offset,
            forventetJson = melding,
        )
    }

    private fun lagSubsumsjon(
        fødselsnummer: Identitetsnummer,
        json: String,
    ) = Subsumsjon(fødselsnummer, Subsumsjon.Id(UUID.randomUUID()), "subsumsjon", Instant.now(), json)

    private fun assertMeldingIDb(
        forventetId: UUID,
        forventetFødselsnummer: String,
        forventetEventName: String,
        forventetTidsstempel: Instant,
        forventetJson: String,
    ) {
        data class Result(
            val id: UUID,
            val fødselsnummer: String,
            val tidsstempel: Instant,
            val eventName: String,
            val json: String,
        )

        @Language("PostgreSQL")
        val query = "SELECT fødselsnummer, id, tidsstempel, event_name, json FROM melding WHERE id = :id"
        val result =
            sessionOf(database.dataSource).use { session ->
                session.run(
                    queryOf(query, mapOf("id" to forventetId))
                        .map { row ->
                            Result(
                                id = UUID.fromString(row.string("id")),
                                fødselsnummer = row.string("fødselsnummer"),
                                tidsstempel = row.instant("tidsstempel"),
                                eventName = row.string("event_name"),
                                json = row.string("json"),
                            )
                        }.asSingle,
                )
            }
        assertNotNull(result)
        assertEquals(forventetId, result?.id)
        assertEquals(forventetFødselsnummer, result?.fødselsnummer)
        assertEquals(forventetTidsstempel, result?.tidsstempel)
        assertEquals(forventetEventName, result?.eventName)
        assertEquals(forventetJson, result?.json)
    }

    private fun assertMangelfullMeldingIDb(
        forventetPartisjon: Int,
        forventetOffset: Long,
        forventetJson: String,
    ) {
        data class Result(
            val partisjon: Int,
            val offset: Long,
            val json: String,
        )

        @Language("PostgreSQL")
        val query = "SELECT partisjon, commit_offset, json FROM mangelfull_melding WHERE partisjon = :partisjon AND commit_offset = :commit_offset"
        val result =
            sessionOf(database.dataSource).use { session ->
                session.run(
                    queryOf(query, mapOf("partisjon" to forventetPartisjon, "commit_offset" to forventetOffset))
                        .map { row ->
                            Result(
                                partisjon = row.int("partisjon"),
                                offset = row.long("commit_offset"),
                                json = row.string("json"),
                            )
                        }.asList,
                )
            }
        assertEquals(1, result.size)
        assertEquals(forventetPartisjon, result.single().partisjon)
        assertEquals(forventetOffset, result.single().offset)
        assertEquals(forventetJson, result.single().json)
    }

    private companion object {
        val database = TestDatabase.start().apply { migrer() }
    }
}
