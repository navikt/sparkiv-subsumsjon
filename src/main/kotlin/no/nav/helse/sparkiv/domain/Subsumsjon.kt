package no.nav.helse.sparkiv.domain

import java.time.Instant
import java.util.*

data class Subsumsjon(
    val fødselsnummer: Identitetsnummer,
    val id: Id,
    val eventName: String,
    val tidsstempel: Instant,
    val originalJson: String,
) {
    @JvmInline
    value class Id(
        val verdi: UUID,
    ) {
        companion object {
            fun fraString(id: String) = Id(UUID.fromString(id))
        }
    }
}
