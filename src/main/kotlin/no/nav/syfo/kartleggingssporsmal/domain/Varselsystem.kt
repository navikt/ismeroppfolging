package no.nav.syfo.kartleggingssporsmal.domain

/**
 * Systemet som sendte varselet til kandidaten. Ferdigstilling av varselet må gå til samme system.
 */
enum class Varselsystem {
    ESYFOVARSEL,
    BUDSTIKKA,
}
