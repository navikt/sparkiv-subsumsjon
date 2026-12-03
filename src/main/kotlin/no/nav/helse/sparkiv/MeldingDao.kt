package no.nav.helse.sparkiv

import java.util.*

interface MeldingDao {
    fun lagreMelding(subsumsjon: Subsumsjon)

    fun lagreMangelfullMelding(
        partisjon: Int,
        offset: Long,
        json: String,
    )

    fun hentMeldinger(vedtaksperiodeId: UUID): List<String>

    fun hentMeldinger(fødselsnummer: Identitetsnummer): List<String>
}
