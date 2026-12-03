package no.nav.helse.sparkiv.api

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingCall
import io.ktor.server.routing.get
import no.nav.helse.sparkiv.application.MeldingDao
import no.nav.helse.sparkiv.domain.Identitetsnummer
import java.util.*

internal fun Route.subsumsjonApi(meldingDao: MeldingDao) {
    get("/vedtaksperiode/{vedtaksperiodeId}") {
        val vedtaksperiodeId =
            try {
                UUID.fromString(call.parameters["vedtaksperiodeId"])
            } catch (_: IllegalArgumentException) {
                return@get call.respond(HttpStatusCode.BadRequest, "Ugyldig vedtaksperiodeId")
            }
        call.svarMedMeldinger(meldingDao.hentMeldinger(vedtaksperiodeId))
    }
    get("/fodselsnummer/{fodselsnummer}") {
        val fødselsnummer =
            try {
                Identitetsnummer.fraString(call.parameters["fodselsnummer"].orEmpty())
            } catch (_: IllegalArgumentException) {
                return@get call.respond(HttpStatusCode.BadRequest, "Ugyldig fødselsnummer")
            }
        call.svarMedMeldinger(meldingDao.hentMeldinger(fødselsnummer))
    }
}

private suspend fun RoutingCall.svarMedMeldinger(meldinger: List<String>) {
    if (meldinger.isEmpty()) return respond(HttpStatusCode.NotFound)
    respondText(meldinger.joinToString(prefix = "[", postfix = "]", separator = ","), ContentType.Application.Json)
}
