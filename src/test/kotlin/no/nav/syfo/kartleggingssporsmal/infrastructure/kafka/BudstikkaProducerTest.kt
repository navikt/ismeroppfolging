package no.nav.syfo.kartleggingssporsmal.infrastructure.kafka

import io.mockk.*
import no.nav.syfo.UserConstants.ARBEIDSTAKER_PERSONIDENT
import no.nav.syfo.kartleggingssporsmal.domain.KartleggingssporsmalKandidat
import no.nav.syfo.kartleggingssporsmal.domain.Skjemavariant
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerRecord
import org.apache.kafka.clients.producer.RecordMetadata
import org.junit.jupiter.api.*
import org.junit.jupiter.api.Assertions.*
import java.util.concurrent.Future

class BudstikkaProducerTest {

    private val kafkaProducer = mockk<KafkaProducer<String, String>>()
    private val budstikkaProducer = BudstikkaProducer(
        producer = kafkaProducer,
        kartleggingssporsmalUrl = "https://www.ekstern.dev.nav.no/syk/kartleggingssporsmal",
    )

    private val kandidat = KartleggingssporsmalKandidat.create(
        personident = ARBEIDSTAKER_PERSONIDENT,
        skjemavariant = Skjemavariant.FLERVALG_V2,
    )

    @BeforeEach
    fun setUp() {
        clearMocks(kafkaProducer)
        every { kafkaProducer.send(any()) } returns mockk<Future<RecordMetadata>>(relaxed = true)
    }

    private fun ProducerRecord<String, String>.eventId(): String? =
        headers().lastHeader("eventId")?.value()?.let { String(it) }

    @Nested
    @DisplayName("Send varsel")
    inner class SendVarsel {

        @Test
        fun `sendKartleggingssporsmal publishes brukervarsel and microfrontend to budstikka`() {
            val result = budstikkaProducer.sendKartleggingssporsmal(kandidat)

            assertTrue(result.isSuccess)
            val records = mutableListOf<ProducerRecord<String, String>>()
            verify(exactly = 2) { kafkaProducer.send(capture(records)) }
            assertTrue(records.all { it.topic() == "team-esyfo.budstikka.v1" })
            assertTrue(records.all { it.eventId() != null })
            assertEquals(2, records.map { it.eventId() }.toSet().size)
            assertTrue(records[0].value().contains(BudstikkaProducer.MER_OPPFOLGING_MICROFRONTEND_ID))
            assertTrue(records[1].value().contains(BudstikkaProducer.KARTLEGGINGSSPORSMAL_VARSEL_TEXT))
        }

        @Test
        fun `sendKartleggingssporsmal uses the same eventIds when retried`() {
            budstikkaProducer.sendKartleggingssporsmal(kandidat)
            budstikkaProducer.sendKartleggingssporsmal(kandidat)

            val records = mutableListOf<ProducerRecord<String, String>>()
            verify(exactly = 4) { kafkaProducer.send(capture(records)) }
            assertEquals(records.take(2).map { it.eventId() }, records.drop(2).map { it.eventId() })
        }

        @Test
        fun `sendKartleggingssporsmal returns failure when kafka fails`() {
            every { kafkaProducer.send(any()) } throws RuntimeException("Kafka error")

            val result = budstikkaProducer.sendKartleggingssporsmal(kandidat)

            assertTrue(result.isFailure)
        }
    }

    @Nested
    @DisplayName("Ferdigstill varsel")
    inner class FerdigstillVarsel {

        @Test
        fun `ferdigstillKartleggingssporsmalVarsel publishes inactivate to budstikka`() {
            val result = budstikkaProducer.ferdigstillKartleggingssporsmalVarsel(kandidat)

            assertTrue(result.isSuccess)
            val record = slot<ProducerRecord<String, String>>()
            verify(exactly = 1) { kafkaProducer.send(capture(record)) }
            assertEquals("team-esyfo.budstikka.v1", record.captured.topic())
            assertNotNull(record.captured.eventId())
        }

        @Test
        fun `ferdigstillKartleggingssporsmalVarsel returns failure when kafka fails`() {
            every { kafkaProducer.send(any()) } throws RuntimeException("Kafka error")

            val result = budstikkaProducer.ferdigstillKartleggingssporsmalVarsel(kandidat)

            assertTrue(result.isFailure)
        }
    }
}
