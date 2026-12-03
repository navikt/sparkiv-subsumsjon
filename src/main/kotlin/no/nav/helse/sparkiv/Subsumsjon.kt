package no.nav.helse.sparkiv

import java.time.ZonedDateTime
import java.util.*

data class Subsumsjon(
    val fødselsnummer: String,
    val id: UUID,
    val eventName: String,
    val tidsstempel: ZonedDateTime,
    val json: String,
)
