package no.nav.helse.sparkiv

import java.time.Instant
import java.util.*

data class Subsumsjon(
    val fødselsnummer: String,
    val id: UUID,
    val eventName: String,
    val tidsstempel: Instant,
    val originalJson: String,
)
