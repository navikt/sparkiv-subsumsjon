package no.nav.helse.sparkiv.application

import no.nav.helse.sparkiv.domain.Identitetsnummer
import no.nav.helse.sparkiv.domain.Subsumsjon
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
