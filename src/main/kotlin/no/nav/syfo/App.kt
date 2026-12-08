package no.nav.syfo

import com.typesafe.config.ConfigFactory
import io.ktor.server.application.*
import io.ktor.server.config.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import no.nav.syfo.infrastructure.clients.pdfgen.PdfGenClient
import no.nav.syfo.kartleggingssporsmal.application.IJournalforingService
import no.nav.syfo.kartleggingssporsmal.application.KartleggingssporsmalService
import no.nav.syfo.kartleggingssporsmal.application.KartleggingssporsmalVarselService
import no.nav.syfo.kartleggingssporsmal.infrastructure.clients.behandlendeenhet.BehandlendeEnhetClient
import no.nav.syfo.kartleggingssporsmal.infrastructure.clients.dokarkiv.DokarkivClient
import no.nav.syfo.kartleggingssporsmal.infrastructure.clients.oppfolgingstilfelle.OppfolgingstilfelleClient
import no.nav.syfo.kartleggingssporsmal.infrastructure.clients.pdl.PdlClient
import no.nav.syfo.kartleggingssporsmal.infrastructure.clients.vedtak14a.Vedtak14aClient
import no.nav.syfo.kartleggingssporsmal.infrastructure.cronjob.JournalforKartleggingssporsmalCronjob
import no.nav.syfo.kartleggingssporsmal.infrastructure.cronjob.FerdigstillKartleggingssporsmalVarselCronjob
import no.nav.syfo.kartleggingssporsmal.infrastructure.cronjob.KandidatStoppunktCronjob
import no.nav.syfo.kartleggingssporsmal.infrastructure.database.KartleggingssporsmalRepository
import no.nav.syfo.kartleggingssporsmal.infrastructure.kafka.BudstikkaProducer
import no.nav.syfo.kartleggingssporsmal.infrastructure.kafka.EsyfovarselHendelseSerializer
import no.nav.syfo.kartleggingssporsmal.infrastructure.journalforing.JournalforingService
import no.nav.syfo.kartleggingssporsmal.infrastructure.kafka.EsyfovarselProducer
import no.nav.syfo.kartleggingssporsmal.application.KartleggingssporsmalKandidatV2PublishService
import no.nav.syfo.kartleggingssporsmal.infrastructure.cronjob.PublishKartleggingssporsmalKandidatV2Cronjob
import no.nav.syfo.kartleggingssporsmal.infrastructure.kafka.KartleggingssporsmalKandidatProducer
import no.nav.syfo.kartleggingssporsmal.infrastructure.kafka.KartleggingssporsmalKandidatV2Producer
import no.nav.syfo.kartleggingssporsmal.infrastructure.kafka.KartleggingssporsmalKandidatV2RecordSerializer
import no.nav.syfo.kartleggingssporsmal.infrastructure.kafka.KartleggingssporsmalKandidatRecordSerializer
import no.nav.syfo.kartleggingssporsmal.infrastructure.kafka.kartleggingssporsmalsvar.launchKartleggingssporsmalSvarConsumer
import no.nav.syfo.kartleggingssporsmal.infrastructure.kafka.oppfolgingstilfelle.launchOppfolgingstilfelleConsumer
import no.nav.syfo.senoppfolging.application.SenOppfolgingService
import no.nav.syfo.senoppfolging.infrastructure.cronjob.PublishKandidatStatusCronjob
import no.nav.syfo.senoppfolging.infrastructure.database.repository.SenOppfolgingRepository
import no.nav.syfo.senoppfolging.infrastructure.kafka.consumer.launchSenOppfolgingSvarConsumer
import no.nav.syfo.senoppfolging.infrastructure.kafka.consumer.launchSenOppfolgingVarselConsumer
import no.nav.syfo.senoppfolging.infrastructure.kafka.producer.KandidatStatusProducer
import no.nav.syfo.senoppfolging.infrastructure.kafka.producer.KandidatStatusRecordSerializer
import no.nav.syfo.shared.api.apiModule
import no.nav.syfo.shared.infrastructure.clients.azuread.AzureAdClient
import no.nav.syfo.shared.infrastructure.clients.veiledertilgang.VeilederTilgangskontrollClient
import no.nav.syfo.shared.infrastructure.clients.wellknown.getWellKnown
import no.nav.syfo.shared.infrastructure.cronjob.launchCronjobs
import no.nav.syfo.shared.infrastructure.database.applicationDatabase
import no.nav.syfo.shared.infrastructure.database.databaseModule
import no.nav.syfo.shared.infrastructure.kafka.identhendelse.kafka.launchKafkaTaskIdenthendelse
import no.nav.syfo.shared.infrastructure.kafka.kafkaAivenProducerConfig
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.common.serialization.StringSerializer
import org.slf4j.LoggerFactory

const val applicationPort = 8080

fun main() {
    val applicationState = ApplicationState()
    val environment = Environment()
    val logger = LoggerFactory.getLogger("ktor.application")

    val wellKnownInternalAzureAD = getWellKnown(
        wellKnownUrl = environment.azure.appWellKnownUrl,
    )
    val azureAdClient = AzureAdClient(
        azureEnvironment = environment.azure
    )
    val veilederTilgangskontrollClient = VeilederTilgangskontrollClient(
        azureAdClient = azureAdClient,
        clientEnvironment = environment.clients.istilgangskontroll
    )
    val behandlendeEnhetClient = BehandlendeEnhetClient(
        azureAdClient = azureAdClient,
        clientEnvironment = environment.clients.syfobehandlendeenhet,
    )
    val vedtak14aClient = Vedtak14aClient(
        azureAdClient = azureAdClient,
        clientEnvironment = environment.clients.veilarbvedtaksstotte,
    )
    val pdlClient = PdlClient(
        azureAdClient = azureAdClient,
        clientEnvironment = environment.clients.pdl,
    )
    val pdfClient = PdfGenClient(
        pdfGenBaseUrl = environment.clients.esyfopdfgen.baseUrl,
    )
    val dokarkivClient = DokarkivClient(
        azureAdClient = azureAdClient,
        dokarkivEnvironment = environment.clients.dokarkiv,
    )
    val oppfolgingstilfelleClient = OppfolgingstilfelleClient(
        azureAdClient = azureAdClient,
        clientEnvironment = environment.clients.isoppfolgingstilfelle,
    )
    val esyfovarselProducer = EsyfovarselProducer(
        producer = KafkaProducer(
            kafkaAivenProducerConfig<EsyfovarselHendelseSerializer>(kafkaEnvironment = environment.kafka)
        )
    )
    val budstikkaProducer = BudstikkaProducer(
        producer = KafkaProducer(
            kafkaAivenProducerConfig<StringSerializer>(kafkaEnvironment = environment.kafka)
        ),
        kartleggingssporsmalUrl = environment.kartleggingssporsmalUrl,
    )
    val kartleggingssporsmalVarselService = KartleggingssporsmalVarselService(
        esyfovarselProducer = esyfovarselProducer,
        budstikkaProducer = budstikkaProducer,
    )
    val kartleggingssporsmalKandidatProducer = KartleggingssporsmalKandidatProducer(
        producer = KafkaProducer(
            kafkaAivenProducerConfig<KartleggingssporsmalKandidatRecordSerializer>(kafkaEnvironment = environment.kafka)
        )
    )
    val kartleggingssporsmalKandidatV2Producer = KartleggingssporsmalKandidatV2Producer(
        producer = KafkaProducer(
            kafkaAivenProducerConfig<KartleggingssporsmalKandidatV2RecordSerializer>(kafkaEnvironment = environment.kafka)
        )
    )
    val kandidatStatusProducer = KandidatStatusProducer(
        producer = KafkaProducer(
            kafkaAivenProducerConfig<KandidatStatusRecordSerializer>(kafkaEnvironment = environment.kafka)
        )
    )

    lateinit var senOppfolgingService: SenOppfolgingService
    lateinit var kartleggingssporsmalService: KartleggingssporsmalService
    lateinit var journalforingService: IJournalforingService

    val applicationEngineEnvironment =
        applicationEnvironment {
            log = logger
            config = HoconApplicationConfig(ConfigFactory.load())
        }
    val server = embeddedServer(
        factory = Netty,
        environment = applicationEngineEnvironment,
        configure = {
            connector {
                port = applicationPort
            }
            connectionGroupSize = 8
            workerGroupSize = 8
            callGroupSize = 16
        },
        module = {
            databaseModule(
                databaseEnvironment = environment.database,
            )

            val senOppfolgingRepository = SenOppfolgingRepository(database = applicationDatabase)
            val kartleggingssporsmalRepository = KartleggingssporsmalRepository(database = applicationDatabase)

            senOppfolgingService = SenOppfolgingService(
                senOppfolgingRepository = senOppfolgingRepository,
                kandidatStatusProducer = kandidatStatusProducer,
            )
            kartleggingssporsmalService = KartleggingssporsmalService(
                behandlendeEnhetClient = behandlendeEnhetClient,
                kartleggingssporsmalRepository = kartleggingssporsmalRepository,
                oppfolgingstilfelleClient = oppfolgingstilfelleClient,
                varselService = kartleggingssporsmalVarselService,
                kartleggingssporsmalKandidatProducer = kartleggingssporsmalKandidatProducer,
                pdlClient = pdlClient,
                vedtak14aClient = vedtak14aClient,
                senOppfolgingService = senOppfolgingService,
                isKandidatPublishingEnabled = environment.isKandidatPublishingEnabled,
            )
            val kandidatV2PublishService = KartleggingssporsmalKandidatV2PublishService(
                kartleggingssporsmalRepository = kartleggingssporsmalRepository,
                kandidatV2Producer = kartleggingssporsmalKandidatV2Producer,
                isKandidatV2PublishingEnabled = environment.isKandidatV2PublishingEnabled,
            )
            journalforingService = JournalforingService(
                kartleggingssporsmalRepository = kartleggingssporsmalRepository,
                dokarkivClient = dokarkivClient,
                pdlClient = pdlClient,
                pdfClient = pdfClient,
                isJournalforingRetryEnabled = environment.isJournalforingRetryEnabled,
            )

            apiModule(
                applicationState = applicationState,
                environment = environment,
                wellKnownInternalAzureAD = wellKnownInternalAzureAD,
                database = applicationDatabase,
                veilederTilgangskontrollClient = veilederTilgangskontrollClient,
                senOppfolgingService = senOppfolgingService,
                kartleggingssporsmalService = kartleggingssporsmalService,
            )
            monitor.subscribe(ApplicationStarted) {
                applicationState.ready = true
                logger.info("Application is ready, running Java VM ${Runtime.version()}")

                val cronjobs = listOf(
                    PublishKandidatStatusCronjob(senOppfolgingService),
                    KandidatStoppunktCronjob(kartleggingssporsmalService),
                    JournalforKartleggingssporsmalCronjob(journalforingService),
                    PublishKartleggingssporsmalKandidatV2Cronjob(kandidatV2PublishService),
                    FerdigstillKartleggingssporsmalVarselCronjob(kartleggingssporsmalRepository, kartleggingssporsmalVarselService),
                )

                launchCronjobs(
                    applicationState = applicationState,
                    environment = environment,
                    cronjobs = cronjobs,
                )

                launchSenOppfolgingSvarConsumer(
                    applicationState = applicationState,
                    kafkaEnvironment = environment.kafka,
                    senOppfolgingService = senOppfolgingService,
                )
                launchSenOppfolgingVarselConsumer(
                    applicationState = applicationState,
                    kafkaEnvironment = environment.kafka,
                    senOppfolgingService = senOppfolgingService,
                )
                launchKafkaTaskIdenthendelse(
                    applicationState = applicationState,
                    kafkaEnvironment = environment.kafka,
                    senOppfolgingRepository = senOppfolgingRepository,
                    kartleggingssporsmalRepository = kartleggingssporsmalRepository,
                )
                launchOppfolgingstilfelleConsumer(
                    applicationState = applicationState,
                    kafkaEnvironment = environment.kafka,
                    kartleggingssporsmalService = kartleggingssporsmalService,
                )
                launchKartleggingssporsmalSvarConsumer(
                    applicationState = applicationState,
                    kafkaEnvironment = environment.kafka,
                    kartleggingssporsmalService = kartleggingssporsmalService,
                )
            }
            monitor.subscribe(ApplicationStopping) {
                applicationState.ready = false
                logger.info("Application is stopping")
            }
        }
    )

    Runtime.getRuntime().addShutdownHook(
        Thread { applicationState.ready = false }
    )

    server.start(wait = true)
}
