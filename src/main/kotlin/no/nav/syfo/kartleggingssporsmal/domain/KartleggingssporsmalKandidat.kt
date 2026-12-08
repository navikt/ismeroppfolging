package no.nav.syfo.kartleggingssporsmal.domain

import no.nav.syfo.kartleggingssporsmal.domain.KartleggingssporsmalKandidatStatusendring.Ferdigbehandlet.VurderingAlternativ
import no.nav.syfo.shared.domain.Personident
import no.nav.syfo.shared.util.nowUTC
import java.time.OffsetDateTime
import java.util.*

/**
 * KartleggingssporsmalKandidat representerer en kandidat for kartleggingsspørsmål.
 *
 * Se også [KartleggingssporsmalKandidatStatusendring] for å se statusendringer over tid knyttet til kandidaten.
 *
 * @property status forteller om nåværende status for kandidaten
 * @property varsletAt tidspunktet kandidaten fikk tilsendt kartleggingsspørsmål
 * @property journalpostId er id'en fra journalposten som ble opprettet når kartleggingsspørsmål ble sendt
 * @property skjemavariant forteller hvilket spørsmålskjema den sykmeldte får tilsendt og skal svare på
 * @property varselsystem forteller hvilket system varselet ble sendt via, og dermed hvor det skal ferdigstilles
 */
data class KartleggingssporsmalKandidat(
    val uuid: UUID,
    val createdAt: OffsetDateTime,
    val personident: Personident,
    val status: KartleggingssporsmalKandidatStatusendring,
    val varsletAt: OffsetDateTime?,
    val varselFerdigstiltAt: OffsetDateTime? = null,
    val journalpostId: JournalpostId? = null,
    val skjemavariant: Skjemavariant,
    val shouldSendVarsel: Boolean,
    val varselsystem: Varselsystem? = null,
) {

    fun registrerSvarMottatt(svarAt: OffsetDateTime): KartleggingssporsmalKandidat {
        if (this.status is KartleggingssporsmalKandidatStatusendring.Kandidat ||
            this.status is KartleggingssporsmalKandidatStatusendring.SvarMottatt
        ) {
            return this.copy(
                status = KartleggingssporsmalKandidatStatusendring.SvarMottatt(svarAt = svarAt),
            )
        } else {
            throw IllegalArgumentException("Kandidat må være Kandidat eller SvarMottatt for å registrere SvarMottatt")
        }
    }

    fun ferdigbehandleVurdering(
        veilederident: String,
        vurderingAlternativ: VurderingAlternativ,
        vurderingFritekst: String? = null,
    ): KartleggingssporsmalKandidat {
        if (this.status !is KartleggingssporsmalKandidatStatusendring.SvarMottatt) {
            throw IllegalArgumentException("Ferdigbehandling feilet: Kandidaten (${this.uuid}) må ha status ${KartleggingssporsmalKandidatStatusendring.SvarMottatt::class.simpleName} for å ferdigbehandles, men var ${status.kandidatStatus} ")
        }
        return this.copy(
            status = KartleggingssporsmalKandidatStatusendring.Ferdigbehandlet(
                veilederident = veilederident,
                vurderingAlternativ = vurderingAlternativ,
                vurderingFritekst = vurderingFritekst,
            )
        )
    }

    fun varsle() = this.copy(varsletAt = nowUTC(), varselsystem = Varselsystem.BUDSTIKKA)

    fun ferdigstillVarsel() = this.copy(varselFerdigstiltAt = nowUTC())

    companion object {
        fun create(
            personident: Personident,
            skjemavariant: Skjemavariant,
            shouldSendVarsel: Boolean = true,
        ) = KartleggingssporsmalKandidat(
            uuid = UUID.randomUUID(),
            createdAt = nowUTC(),
            personident = personident,
            status = KartleggingssporsmalKandidatStatusendring.Kandidat(),
            varsletAt = null,
            varselFerdigstiltAt = null,
            skjemavariant = skjemavariant,
            journalpostId = null,
            shouldSendVarsel = shouldSendVarsel,
        )
    }
}

enum class Skjemavariant {
    FLERVALG_V1,
    FLERVALG_V2,
    FLERVALG_V3,
    FLERVALG_V4,
    FLERVALG_FRITEKST_V1,
    FLERVALG_FRITEKST_V2,
    FLERVALG_FRITEKST_V3,
    FLERVALG_FRITEKST_V4,
}
