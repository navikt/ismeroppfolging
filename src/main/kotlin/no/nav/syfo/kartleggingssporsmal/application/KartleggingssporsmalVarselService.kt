package no.nav.syfo.kartleggingssporsmal.application

import no.nav.syfo.kartleggingssporsmal.domain.KartleggingssporsmalKandidat
import no.nav.syfo.kartleggingssporsmal.domain.Varselsystem

/**
 * Nye varsler sendes via Budstikka. Ferdigstilling må gå til samme system som sendte varselet,
 * slik at varsler sendt via esyfovarsel før overgangen fortsatt ferdigstilles der.
 */
class KartleggingssporsmalVarselService(
    private val esyfovarselProducer: IEsyfovarselProducer,
    private val budstikkaProducer: IBudstikkaProducer,
) {

    fun sendVarsel(kandidat: KartleggingssporsmalKandidat): Result<KartleggingssporsmalKandidat> =
        budstikkaProducer.sendKartleggingssporsmal(kandidat.varsle())

    fun ferdigstillVarsel(kandidat: KartleggingssporsmalKandidat): Result<KartleggingssporsmalKandidat> =
        when (kandidat.varselsystem) {
            Varselsystem.BUDSTIKKA -> budstikkaProducer.ferdigstillKartleggingssporsmalVarsel(kandidat)
            Varselsystem.ESYFOVARSEL, null -> esyfovarselProducer.ferdigstillKartleggingssporsmalVarsel(kandidat)
        }.map { it.ferdigstillVarsel() }
}
