package no.nav.syfo.kartleggingssporsmal.infrastructure.database

import no.nav.syfo.kartleggingssporsmal.domain.JournalpostId
import no.nav.syfo.kartleggingssporsmal.domain.KandidatStatus
import no.nav.syfo.kartleggingssporsmal.domain.KartleggingssporsmalKandidat
import no.nav.syfo.kartleggingssporsmal.domain.KartleggingssporsmalKandidatStatusendring
import no.nav.syfo.kartleggingssporsmal.domain.KartleggingssporsmalKandidatStatusendring.*
import no.nav.syfo.kartleggingssporsmal.domain.Skjemavariant
import no.nav.syfo.kartleggingssporsmal.domain.Varselsystem
import no.nav.syfo.shared.domain.Personident
import java.time.OffsetDateTime
import java.util.*

data class PKartleggingssporsmalKandidat(
    val id: Int,
    val uuid: UUID,
    val createdAt: OffsetDateTime,
    val personident: Personident,
    val generatedByStoppunktId: Int,
    val status: String,
    val varsletAt: OffsetDateTime?,
    val varselFerdigstiltAt: OffsetDateTime?,
    val journalpostId: JournalpostId?,
    val skjemavariant: Skjemavariant,
    val shouldSendVarsel: Boolean,
    val varselsystem: Varselsystem?,
) {
    fun toKartleggingssporsmalKandidat(
        pKartleggingssporsmalKandidatStatusendringer: PKartleggingssporsmalKandidatStatusendring,
    ) =
        KartleggingssporsmalKandidat(
            uuid = this.uuid,
            createdAt = this.createdAt,
            personident = this.personident,
            status = pKartleggingssporsmalKandidatStatusendringer.toKartleggingssporsmalKandidatStatusendring(),
            varsletAt = this.varsletAt,
            varselFerdigstiltAt = this.varselFerdigstiltAt,
            journalpostId = this.journalpostId,
            skjemavariant = skjemavariant,
            shouldSendVarsel = this.shouldSendVarsel,
            varselsystem = this.varselsystem,
        )
}

data class PKartleggingssporsmalKandidatStatusendring(
    val id: Int,
    val uuid: UUID,
    val createdAt: OffsetDateTime,
    val kandidatId: Int,
    val status: String,
    val publishedAt: OffsetDateTime?,
    val svarAt: OffsetDateTime?,
    val veilederident: String?,
    val vurderingAlternativ: String?,
    val vurderingFritekst: String?,
) {
    fun toKartleggingssporsmalKandidatStatusendring(): KartleggingssporsmalKandidatStatusendring =
        when (this.status) {
            KandidatStatus.KANDIDAT.name ->
                Kandidat(
                    uuid = this.uuid,
                    createdAt = this.createdAt,
                    publishedAt = this.publishedAt,
                )
            KandidatStatus.SVAR_MOTTATT.name ->
                SvarMottatt(
                    uuid = this.uuid,
                    createdAt = this.createdAt,
                    publishedAt = this.publishedAt,
                    svarAt = this.svarAt!!,
                )
            KandidatStatus.FERDIGBEHANDLET.name ->
                Ferdigbehandlet(
                    uuid = this.uuid,
                    createdAt = this.createdAt,
                    publishedAt = this.publishedAt,
                    veilederident = this.veilederident!!,
                    vurderingAlternativ = this.vurderingAlternativ?.let { Ferdigbehandlet.VurderingAlternativ.valueOf(it) },
                    vurderingFritekst = this.vurderingFritekst,
                )
            else -> throw IllegalArgumentException("Ukjent statusendring: ${this.status}")
        }
}
