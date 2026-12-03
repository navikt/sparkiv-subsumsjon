package no.nav.helse.sparkiv.domain

@JvmInline
value class Identitetsnummer private constructor(
    val verdi: String,
) {
    companion object {
        fun fraString(identitetsnummer: String): Identitetsnummer {
            require(identitetsnummer.matches(Regex("\\d{11}"))) { "Identitetsnummer må bestå av nøyaktig 11 siffer" }
            return Identitetsnummer(identitetsnummer)
        }
    }
}
