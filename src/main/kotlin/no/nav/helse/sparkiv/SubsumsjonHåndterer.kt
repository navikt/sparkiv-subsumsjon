package no.nav.helse.sparkiv

import org.apache.kafka.clients.consumer.ConsumerRecord
import tools.jackson.databind.JsonNode
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeParseException
import java.util.*

class SubsumsjonHåndterer(
    private val meldingRepository: MeldingRepository,
) {
    private val objectMapper = jacksonObjectMapper()

    fun håndter(record: ConsumerRecord<String, String>) {
        val subsumsjon =
            try {
                tolk(record.value())
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: DateTimeParseException) {
                null
            }
        if (subsumsjon == null) {
            return meldingRepository.lagreMangelfullMelding(record.partition(), record.offset(), record.value())
        }
        meldingRepository.lagreMelding(subsumsjon)
    }

    private fun tolk(json: String): Subsumsjon? {
        val jsonNode = objectMapper.readTree(json)
        return Subsumsjon(
            fødselsnummer = jsonNode["fodselsnummer"]?.asString() ?: return null,
            id = jsonNode["id"]?.asUuid() ?: return null,
            eventName = jsonNode["eventName"]?.asString() ?: return null,
            tidsstempel = jsonNode["tidsstempel"]?.asInstant() ?: return null,
            originalJson = json,
        )
    }

    private fun JsonNode.asInstant(): Instant =
        try {
            ZonedDateTime.parse(asString()).toInstant()
        } catch (_: DateTimeParseException) {
            LocalDateTime.parse(asString()).atZone(OSLO).toInstant()
        }

    private fun JsonNode.asUuid() = UUID.fromString(asString())

    private companion object {
        val OSLO: ZoneId = ZoneId.of("Europe/Oslo")
    }
}
