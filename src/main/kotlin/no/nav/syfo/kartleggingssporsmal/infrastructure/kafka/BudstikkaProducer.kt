package no.nav.syfo.kartleggingssporsmal.infrastructure.kafka

import no.nav.budstikka.contract.Budstikka
import no.nav.budstikka.contract.EncodedDispatch
import no.nav.budstikka.contract.EventId
import no.nav.budstikka.contract.ExternalNotification
import no.nav.budstikka.contract.PersonIdentifier
import no.nav.budstikka.contract.Varseltype
import no.nav.syfo.kartleggingssporsmal.application.IBudstikkaProducer
import no.nav.syfo.kartleggingssporsmal.domain.KartleggingssporsmalKandidat
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerRecord
import org.slf4j.LoggerFactory
import java.util.*
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

class BudstikkaProducer(
    private val producer: KafkaProducer<String, String>,
    private val kartleggingssporsmalUrl: String,
) : IBudstikkaProducer {

    override fun sendKartleggingssporsmal(kartleggingssporsmalKandidat: KartleggingssporsmalKandidat): Result<KartleggingssporsmalKandidat> {
        val sykmeldt = PersonIdentifier(kartleggingssporsmalKandidat.personident.value)
        val reference = kartleggingssporsmalKandidat.uuid.toString()
        val visibleUntil = Clock.System.now() + DAGER_SYNLIG.days

        return runCatching {
            publish(
                Budstikka.brukervarselCreate(
                    eventId = kartleggingssporsmalKandidat.eventId(Operasjon.BRUKERVARSEL_CREATE),
                    reference = reference,
                    sykmeldt = sykmeldt,
                    varseltype = Varseltype.OPPGAVE,
                    text = KARTLEGGINGSSPORSMAL_VARSEL_TEXT,
                    link = kartleggingssporsmalUrl,
                    visibleUntil = visibleUntil,
                    externalVarsling = ExternalNotification.smsAndEmail(smsText = KARTLEGGINGSSPORSMAL_SMS_TEXT),
                )
            )
            publish(
                Budstikka.microfrontendEnable(
                    eventId = kartleggingssporsmalKandidat.eventId(Operasjon.MICROFRONTEND_ENABLE),
                    reference = reference,
                    sykmeldt = sykmeldt,
                    microfrontendId = MER_OPPFOLGING_MICROFRONTEND_ID,
                    visibleUntil = visibleUntil,
                )
            )
            kartleggingssporsmalKandidat
        }.onFailure { e ->
            log.error("Exception was thrown when attempting to send kartleggingssporsmal varsel (uuid: ${kartleggingssporsmalKandidat.uuid}) to budstikka.", e)
        }
    }

    override fun ferdigstillKartleggingssporsmalVarsel(kartleggingssporsmalKandidat: KartleggingssporsmalKandidat): Result<KartleggingssporsmalKandidat> =
        runCatching {
            publish(
                Budstikka.brukervarselInactivate(
                    eventId = kartleggingssporsmalKandidat.eventId(Operasjon.BRUKERVARSEL_INACTIVATE),
                    reference = kartleggingssporsmalKandidat.uuid.toString(),
                    sykmeldt = PersonIdentifier(kartleggingssporsmalKandidat.personident.value),
                )
            )
            kartleggingssporsmalKandidat
        }.onFailure { e ->
            log.error("Exception was thrown when attempting to ferdigstille kartleggingssporsmal varsel (uuid: ${kartleggingssporsmalKandidat.uuid}) in budstikka.", e)
        }

    private fun publish(dispatch: EncodedDispatch) {
        val record = ProducerRecord(dispatch.topic, dispatch.key, dispatch.value).apply {
            dispatch.headerBytes().forEach { (name, value) -> headers().add(name, value) }
        }
        producer.send(record).get()
    }

    private enum class Operasjon {
        BRUKERVARSEL_CREATE,
        MICROFRONTEND_ENABLE,
        BRUKERVARSEL_INACTIVATE,
    }

    /**
     * EventId utledes fra kandidatens uuid og operasjonen, slik at et nytt forsøk på samme utsending
     * gjenbruker samme id og dedupliseres i Budstikka.
     */
    private fun KartleggingssporsmalKandidat.eventId(operasjon: Operasjon): EventId =
        EventId(UUID.nameUUIDFromBytes("$uuid-${operasjon.name}".toByteArray()))

    companion object {
        const val KARTLEGGINGSSPORSMAL_VARSEL_TEXT = "Svar på tre spørsmål om ditt sykefravær"
        const val KARTLEGGINGSSPORSMAL_SMS_TEXT =
            "Hei! Nav har sendt deg noen spørsmål som vi ønsker at du skal svare på. Logg inn på Nav for å svare. Vennlig hilsen Nav"
        const val MER_OPPFOLGING_MICROFRONTEND_ID = "syfo-meroppfolging"
        private const val DAGER_SYNLIG = 30
        private val log = LoggerFactory.getLogger(BudstikkaProducer::class.java)
    }
}
