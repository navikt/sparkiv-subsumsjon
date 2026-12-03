package no.nav.helse.sparkiv.db

import kotliquery.Query
import kotliquery.queryOf
import kotliquery.sessionOf
import no.nav.helse.sparkiv.application.MeldingDao
import no.nav.helse.sparkiv.domain.Identitetsnummer
import no.nav.helse.sparkiv.domain.Subsumsjon
import org.intellij.lang.annotations.Language
import java.util.*
import javax.sql.DataSource

class PgMeldingDao(
    private val dataSource: DataSource,
) : MeldingDao {
    override fun lagreMelding(subsumsjon: Subsumsjon) {
        @Language("PostgreSQL")
        val query = "INSERT INTO melding (id, fødselsnummer, tidsstempel, event_name, json) VALUES (:id, :fodselsnummer, :tidsstempel, :event_name, :json::jsonb) ON CONFLICT DO NOTHING"
        oppdater(
            queryOf(
                query,
                mapOf(
                    "id" to subsumsjon.id.verdi,
                    "fodselsnummer" to subsumsjon.fødselsnummer.verdi,
                    "tidsstempel" to subsumsjon.tidsstempel,
                    "event_name" to subsumsjon.eventName,
                    "json" to subsumsjon.originalJson,
                ),
            ),
        )
    }

    override fun lagreMangelfullMelding(
        partisjon: Int,
        offset: Long,
        json: String,
    ) {
        @Language("PostgreSQL")
        val query = "INSERT INTO mangelfull_melding (partisjon, commit_offset, json) VALUES (:partisjon, :commit_offset, :json::jsonb)"
        oppdater(
            queryOf(
                query,
                mapOf(
                    "partisjon" to partisjon,
                    "commit_offset" to offset,
                    "json" to json,
                ),
            ),
        )
    }

    override fun hentMeldinger(vedtaksperiodeId: UUID): List<String> {
        @Language("PostgreSQL")
        val query = "SELECT json FROM melding WHERE json ->> 'vedtaksperiodeId' = :vedtaksperiodeId ORDER BY tidsstempel"
        return hentJson(queryOf(query, mapOf("vedtaksperiodeId" to vedtaksperiodeId.toString())))
    }

    override fun hentMeldinger(fødselsnummer: Identitetsnummer): List<String> {
        @Language("PostgreSQL")
        val query = "SELECT json FROM melding WHERE fødselsnummer = :fodselsnummer ORDER BY tidsstempel"
        return hentJson(queryOf(query, mapOf("fodselsnummer" to fødselsnummer.verdi)))
    }

    private fun oppdater(query: Query) {
        sessionOf(dataSource).use { it.run(query.asUpdate) }
    }

    private fun hentJson(query: Query): List<String> = sessionOf(dataSource).use { it.run(query.map { row -> row.string("json") }.asList) }
}
