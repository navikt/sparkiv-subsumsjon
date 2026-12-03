package no.nav.helse.sparkiv.kafka

import no.nav.helse.sparkiv.application.MeldingDao
import no.nav.helse.sparkiv.domain.Identitetsnummer
import no.nav.helse.sparkiv.domain.Subsumsjon
import org.apache.kafka.clients.consumer.ConsumerRecord
import tools.jackson.databind.JsonNode
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeParseException

class SubsumsjonHåndterer(
    private val meldingDao: MeldingDao,
) {
    private val objectMapper = jacksonObjectMapper()

    fun håndter(record: ConsumerRecord<String, String>) {
        when (val tolkning = tolk(record.value())) {
            is Tolkning.Komplett -> meldingDao.lagreMelding(tolkning.subsumsjon)
            Tolkning.Mangelfull -> meldingDao.lagreMangelfullMelding(record.partition(), record.offset(), record.value())
        }
    }

    private fun tolk(json: String): Tolkning {
        val jsonNode = objectMapper.readTree(json)
        return try {
            Tolkning.Komplett(
                Subsumsjon(
                    fødselsnummer = jsonNode["fodselsnummer"]?.asString()?.let(Identitetsnummer::fraString) ?: return Tolkning.Mangelfull,
                    id = jsonNode["id"]?.asString()?.let(Subsumsjon.Id::fraString) ?: return Tolkning.Mangelfull,
                    eventName = jsonNode["eventName"]?.asString() ?: return Tolkning.Mangelfull,
                    tidsstempel = jsonNode["tidsstempel"]?.asInstant() ?: return Tolkning.Mangelfull,
                    originalJson = json,
                ),
            )
        } catch (_: IllegalArgumentException) {
            Tolkning.Mangelfull
        } catch (_: DateTimeParseException) {
            Tolkning.Mangelfull
        }
    }

    private sealed interface Tolkning {
        data class Komplett(
            val subsumsjon: Subsumsjon,
        ) : Tolkning

        data object Mangelfull : Tolkning
    }

    private fun JsonNode.asInstant(): Instant =
        try {
            ZonedDateTime.parse(asString()).toInstant()
        } catch (_: DateTimeParseException) {
            LocalDateTime.parse(asString()).atZone(OSLO).toInstant()
        }

    private companion object {
        val OSLO: ZoneId = ZoneId.of("Europe/Oslo")
    }
}
