# Sparkiv-subsumsjon

Arkiverer subsumsjonene fra etterlevelsesstrømmen, så vi kan se i ettertid hvilke lovbestemmelser som ble vurdert i en sak.

## Hva appen gjør

- Leser alle meldinger på `flex.omrade-helse-etterlevelse` og lagrer dem. Meldinger som mangler opplysninger appen trenger for å finne dem igjen, lagres for seg.
- I dev kan du søke opp subsumsjonene for en vedtaksperiode eller et fødselsnummer i en enkel nettside på <https://sparkiv-subsumsjon.ansatt.dev.nav.no>. Søket er skrudd av i prod, fordi det ikke har innlogging ennå.

## Integrasjoner

- **Mottar** subsumsjoner på `flex.omrade-helse-etterlevelse`. Fra team SAS sendes de dit av [spre-subsumsjon](https://github.com/navikt/helse-spre/tree/main/subsumsjon).
- **Lagrer** meldingene i en egen Postgres-database i GCP.

## Kom i gang

`LocalApp.kt` i testkoden starter appen lokalt med testdata. Se [frontend/README.md](frontend/README.md) for hvordan du kjører nettsiden mot den.

## Henvendelser

Spørsmål knyttet til koden eller prosjektet kan stilles som issues her på GitHub.

### For Nav-ansatte

Interne henvendelser kan sendes via Slack i kanalen [#sykepenger-værsågod](https://nav-it.slack.com/archives/C019637N90X).

## Kode generert av GitHub Copilot

Dette repoet bruker GitHub Copilot til å generere kode.
