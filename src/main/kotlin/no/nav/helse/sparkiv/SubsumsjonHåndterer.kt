package no.nav.helse.sparkiv

import org.apache.kafka.clients.consumer.ConsumerRecord
import tools.jackson.databind.JsonNode
import tools.jackson.module.kotlin.jacksonObjectMapper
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
        meldingRepository.lagreMelding(subsumsjon.fødselsnummer, subsumsjon.id, subsumsjon.tidsstempel, subsumsjon.eventName, record.value())
    }

    private fun tolk(json: String): Subsumsjon? {
        val jsonNode = objectMapper.readTree(json)
        return Subsumsjon(
            fødselsnummer = jsonNode["fodselsnummer"]?.asString() ?: return null,
            id = jsonNode["id"]?.asUuid() ?: return null,
            eventName = jsonNode["eventName"]?.asString() ?: return null,
            tidsstempel = jsonNode["tidsstempel"]?.asZonedDateTime() ?: return null,
        )
    }

    private class Subsumsjon(
        val fødselsnummer: String,
        val id: UUID,
        val eventName: String,
        val tidsstempel: ZonedDateTime,
    )

    private fun JsonNode.asZonedDateTime() =
        try {
            ZonedDateTime.parse(asString())
        } catch (err: DateTimeParseException) {
            LocalDateTime.parse(asString()).atZone(ZoneId.systemDefault())
        }

    private fun JsonNode.asUuid() = UUID.fromString(asString())
}
