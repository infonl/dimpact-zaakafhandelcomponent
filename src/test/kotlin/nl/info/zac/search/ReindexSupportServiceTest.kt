/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import jakarta.enterprise.inject.Instance
import jakarta.ws.rs.ProcessingException
import kotlinx.coroutines.Dispatchers
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.EnkelvoudigInformatieobjectListParameters
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObject
import nl.info.client.zgw.model.createMedewerkerIdentificatie
import nl.info.client.zgw.model.createRolMedewerker
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.model.createZaakEigenschap
import nl.info.client.zgw.model.createZaakWithRelations
import nl.info.client.zgw.shared.model.Results
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.exception.ZaakGeometrieNotSupportedException
import nl.info.client.zgw.zrc.model.ZaakListParameters
import nl.info.client.zgw.zrc.model.ZaakUuid
import nl.info.client.zgw.zrc.util.ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD
import nl.info.zac.authentication.LoggedInUserProvider
import nl.info.zac.authentication.runAsSystemUser
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.log.LogCapture
import nl.info.zac.log.captureLogTexts
import nl.info.zac.search.converter.DocumentZoekObjectConverter
import nl.info.zac.search.converter.ZaakZoekObjectConverter
import nl.info.zac.search.converter.ZoekObjectConverter
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.search.model.createDocumentZoekObject
import nl.info.zac.search.model.createZaakZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.shared.model.SorteerRichting
import nl.info.zac.solr.SolrClientFactory
import nl.info.zac.task.model.TaakSortering
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import nl.info.zac.zaak.model.createZaakToewijzing
import org.apache.solr.client.solrj.jetty.HttpJettySolrClient
import org.apache.solr.client.solrj.request.SolrQuery
import org.apache.solr.client.solrj.response.QueryResponse
import org.apache.solr.client.solrj.response.UpdateResponse
import org.apache.solr.common.SolrDocument
import org.apache.solr.common.SolrDocumentList
import org.apache.solr.common.params.CursorMarkParams
import org.flowable.task.api.Task
import java.util.UUID

private data class ReindexSupportServiceTestContext(
    val solrClient: HttpJettySolrClient,
    val converterInstances: Instance<ZoekObjectConverter<out ZoekObject>>,
    val converterInstancesIterator: MutableIterator<ZoekObjectConverter<out ZoekObject>>,
    val zrcClientService: ZrcClientService,
    val drcClientService: DrcClientService,
    val flowableTaskService: FlowableTaskService,
    val zaakspecifiekeAutorisatieService: ZaakspecifiekeAutorisatieService,
    val reindexSupportService: ReindexSupportService
)


private fun setupContext(): ReindexSupportServiceTestContext {
    val solrClient = mockk<HttpJettySolrClient>()
    val solrClientFactory = mockk<SolrClientFactory> {
        every { createSolrClient(any()) } returns solrClient
    }

    val converterInstances = mockk<Instance<ZoekObjectConverter<out ZoekObject>>>()
    val converterInstancesIterator = mockk<MutableIterator<ZoekObjectConverter<out ZoekObject>>>()
    val zrcClientService = mockk<ZrcClientService>()
    val drcClientService = mockk<DrcClientService>()
    val flowableTaskService = mockk<FlowableTaskService>()
    val zaakspecifiekeAutorisatieService = mockk<ZaakspecifiekeAutorisatieService>()

    val reindexSupportService = ReindexSupportService(
        converterInstances = converterInstances,
        zrcClientService = zrcClientService,
        drcClientService = drcClientService,
        flowableTaskService = flowableTaskService,
        zaakspecifiekeAutorisatieService = zaakspecifiekeAutorisatieService,
        solrClientFactory = solrClientFactory,
        dispatcher = Dispatchers.IO
    )

    return ReindexSupportServiceTestContext(
        solrClient,
        converterInstances,
        converterInstancesIterator,
        zrcClientService,
        drcClientService,
        flowableTaskService,
        zaakspecifiekeAutorisatieService,
        reindexSupportService
    )
}

class ReindexSupportServiceTest : BehaviorSpec({
    afterEach { checkUnnecessaryStub() }

    given("getConverter for an object type a registered converter supports") {
        val ctx = setupContext()
        val zaakZoekObjectConverter = mockk<ZoekObjectConverter<out ZoekObject>>()
        every { zaakZoekObjectConverter.supports(ZoekObjectType.ZAAK) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns zaakZoekObjectConverter

        `when`("getConverter is called for ZAAK") {
            val converter = ctx.reindexSupportService.getConverter(ZoekObjectType.ZAAK)

            then("the converter that supports ZAAK is returned") {
                converter shouldBe zaakZoekObjectConverter
            }
        }
    }

    given("getConverter when no registered converter supports the object type") {
        val ctx = setupContext()
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns false

        `when`("getConverter is called for ZAAK") {
            val indexingException = shouldThrow<IndexingException> {
                ctx.reindexSupportService.getConverter(ZoekObjectType.ZAAK)
            }

            then("it throws an IndexingException naming the object type") {
                indexingException.message shouldBe "[${ZoekObjectType.ZAAK}] No converter found"
            }
        }
    }

    given("addToSolrIndex with an empty list of zoekobjecten") {
        val ctx = setupContext()

        `when`("addToSolrIndex is called") {
            ctx.reindexSupportService.addToSolrIndex(emptyList(), performCommit = false)

            then("nothing is sent to the Solr client") {
                verify(exactly = 0) { ctx.solrClient.addBeans(any<Collection<*>>()) }
            }
        }
    }

    given("addToSolrIndex with performCommit set to true") {
        val ctx = setupContext()
        val zaakZoekObject = createZaakZoekObject()
        every { ctx.solrClient.addBeans(listOf(zaakZoekObject)) } returns UpdateResponse()
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        `when`("addToSolrIndex is called") {
            ctx.reindexSupportService.addToSolrIndex(listOf(zaakZoekObject), performCommit = true)

            then("the zoekobject is added and a hard Solr commit is performed") {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(zaakZoekObject))
                    ctx.solrClient.commit(null, true, true)
                }
            }
        }
    }

    given("removeFromSolrIndex for a single id") {
        val ctx = setupContext()
        val taskID = "fakeTaskId1"
        every { ctx.solrClient.deleteById(taskID) } returns UpdateResponse()

        `when`("removeFromSolrIndex is called") {
            ctx.reindexSupportService.removeFromSolrIndex(taskID)

            then("the id is deleted from the Solr client") {
                verify(exactly = 1) { ctx.solrClient.deleteById(taskID) }
            }
        }
    }

    given("commit") {
        val ctx = setupContext()
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        `when`("commit is called") {
            ctx.reindexSupportService.commit()

            then("a hard Solr commit is performed") {
                verify(exactly = 1) { ctx.solrClient.commit(null, true, true) }
            }
        }
    }

    given("softCommit") {
        val ctx = setupContext()
        every { ctx.solrClient.commit(null, true, true, true) } returns UpdateResponse()

        `when`("softCommit is called") {
            ctx.reindexSupportService.softCommit()

            then("a soft Solr commit is performed, which makes the changes searchable without flushing them to disk") {
                verify(exactly = 1) { ctx.solrClient.commit(null, true, true, true) }
            }
        }
    }

    given("finishReindex when reindexing was aborted, i.e. the summary is null") {
        val ctx = setupContext()
        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { ctx.solrClient.query(any()) } returns queryResponse

        `when`("finishReindex is called with a null summary after the reindex started") {
            val records = LogCapture(ReindexSupportService::class).use { logCapture ->
                ctx.reindexSupportService.reindexStarted(ZoekObjectType.TAAK)
                ctx.reindexSupportService.finishReindex(ZoekObjectType.TAAK, null)
                logCapture.records
            }

            then("no Solr commit is performed") {
                verify(exactly = 0) { ctx.solrClient.commit(null, true, true) }
            }

            then("the reindex is logged as aborted, with outcome FAILURE and its duration") {
                with(records.single { it.message == "Reindexing aborted" }) {
                    fields["outcome"] shouldBe "FAILURE"
                    fields["durationMs"].shouldNotBeNull()
                }
            }
        }
    }

    given("finishReindex when reindexing finished, i.e. the summary is non-null") {
        val ctx = setupContext()
        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        `when`("finishReindex is called with a non-null summary after the reindex started") {
            val records = LogCapture(ReindexSupportService::class).use { logCapture ->
                ctx.reindexSupportService.reindexStarted(ZoekObjectType.TAAK)
                ctx.reindexSupportService.finishReindex(
                    ZoekObjectType.TAAK,
                    ReindexSummary(successCount = 1, skippedCount = 0, totalCount = 1)
                )
                logCapture.records
            }

            then("a Solr commit is performed so the reindexed entities become visible") {
                verify(exactly = 1) { ctx.solrClient.commit(null, true, true) }
            }

            then("the reindex is logged as finished, with outcome SUCCESS and its duration") {
                with(records.single { it.message == "Reindexing finished" }) {
                    fields["outcome"] shouldBe "SUCCESS"
                    fields["durationMs"].shouldNotBeNull()
                }
            }
        }
    }

    given("continueOnExceptions when the wrapped function completes normally") {
        val ctx = setupContext()

        `when`("continueOnExceptions is called") {
            val result = ctx.reindexSupportService.continueOnExceptions(ZoekObjectType.ZAAK) { "fakeResult" }

            then("the function's result is returned") {
                result shouldBe "fakeResult"
            }
        }
    }

    given("continueOnExceptions when the wrapped function throws") {
        val ctx = setupContext()

        `when`("continueOnExceptions is called") {
            var result: String? = "not yet overwritten"
            val logRecords = captureLogTexts(ReindexSupportService::class) {
                result = ctx.reindexSupportService.continueOnExceptions(ZoekObjectType.ZAAK) {
                    throw IllegalStateException("fake failure")
                }
            }

            then("null is returned instead of the exception propagating") {
                result shouldBe null
            }

            then("the failure is logged") {
                logRecords.any {
                    it.message == "Error during indexing [objectType=${ZoekObjectType.ZAAK}]" &&
                        it.thrown?.cause?.message == "fake failure"
                } shouldBe true
            }
        }
    }

    given("memoizedIsZaakspecifiekGeautoriseerd invoked twice for the same zaak") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()
        every { ctx.zrcClientService.listZaakeigenschappen(zaakUUID) } returns listOf(
            createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, waarde = "true")
        )

        `when`("the returned lookup is invoked twice for the same zaak UUID") {
            val zaakAutorisatieGegevens = ctx.reindexSupportService.memoizedZaakAutorisatieGegevens()
            val firstResult = zaakAutorisatieGegevens(zaakUUID)
            val secondResult = zaakAutorisatieGegevens(zaakUUID)

            then("both calls report the zaak as zaakspecifiek geautoriseerd") {
                firstResult.isZaakspecifiekGeautoriseerd shouldBe true
                secondResult.isZaakspecifiekGeautoriseerd shouldBe true
            }

            then("the ZGW API is only queried once for that zaak") {
                verify(exactly = 1) { ctx.zrcClientService.listZaakeigenschappen(zaakUUID) }
            }
        }
    }

    given("a zaakspecifiek geautoriseerde zaak whose behandelaar handed it over to another medewerker") {
        val ctx = setupContext()
        val zaak = createZaak()
        every { ctx.zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(
            createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, waarde = "true")
        )
        every {
            ctx.zaakspecifiekeAutorisatieService.readZaakToewijzing(zaak = zaak, isZaakspecifiekGeautoriseerd = true)
        } returns createZaakToewijzing(
            behandelaarRollen = listOf(
                createRolMedewerker(
                    medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeBehandelaarId")
                )
            ),
            zaakspecifiekGeautoriseerdeMedewerkers = listOf(
                createRolMedewerker(
                    medewerkerIdentificatie = createMedewerkerIdentificatie(
                        identificatie = "fakePreviousBehandelaarId"
                    )
                )
            ),
            isZaakspecifiekGeautoriseerd = true
        )

        `when`("its geautoriseerde medewerkers are resolved") {
            val geautoriseerdeMedewerkers =
                ctx.reindexSupportService.zaakAutorisatieGegevens(zaak).geautoriseerdeMedewerkers

            then("both the current behandelaar and the zaakspecifiek geautoriseerde medewerker are returned") {
                geautoriseerdeMedewerkers shouldBe listOf("fakeBehandelaarId", "fakePreviousBehandelaarId")
            }

            then("the zaak is not read again, since the caller already provided it") {
                verify(exactly = 0) { ctx.zrcClientService.readZaak(zaak.uuid) }
            }

            then("the zaakspecifieke autorisatie of the zaak is read only once") {
                verify(exactly = 1) { ctx.zrcClientService.listZaakeigenschappen(zaak.uuid) }
            }
        }
    }

    given("a zaakspecifiek geautoriseerde zaak with a medewerker that only holds a zaakspecifieke autorisatie") {
        val ctx = setupContext()
        val zaak = createZaak()
        every { ctx.zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(
            createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, waarde = "true")
        )
        every { ctx.zrcClientService.readZaak(zaak.uuid) } returns zaak
        every {
            ctx.zaakspecifiekeAutorisatieService.readZaakToewijzing(zaak = zaak, isZaakspecifiekGeautoriseerd = true)
        } returns createZaakToewijzing(
            zaakspecifiekGeautoriseerdeMedewerkers = listOf(
                createRolMedewerker(
                    medewerkerIdentificatie = createMedewerkerIdentificatie(
                        identificatie = "fakeZaakspecifiekGeautoriseerdeMedewerkerId"
                    )
                )
            ),
            isZaakspecifiekGeautoriseerd = true
        )

        `when`("its geautoriseerde medewerkers are resolved from the zaak UUID alone") {
            val zaakAutorisatieGegevens = ctx.reindexSupportService.zaakAutorisatieGegevens(zaak.uuid)
            val geautoriseerdeMedewerkers = zaakAutorisatieGegevens.geautoriseerdeMedewerkers

            then("the zaak is reported as zaakspecifiek geautoriseerd") {
                zaakAutorisatieGegevens.isZaakspecifiekGeautoriseerd shouldBe true
            }

            then("that medewerker is reported as geautoriseerd even though the zaak has no behandelaar") {
                geautoriseerdeMedewerkers shouldBe listOf("fakeZaakspecifiekGeautoriseerdeMedewerkerId")
            }
        }
    }

    given("reindexAllZaken when the zaken count cannot be determined") {
        val ctx = setupContext()
        every {
            ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 1 })
        } throws RuntimeException("fake zaken count failure")

        `when`("reindexAllZaken is called") {
            val summary = ctx.reindexSupportService.reindexAllZaken()

            then("it returns null without deleting any existing ZAAK entities") {
                summary shouldBe null
                verify(exactly = 0) { ctx.solrClient.query(any()) }
            }
        }
    }

    given("a zaakspecifiek geautoriseerde zaak that the Zaken API returns with its relations") {
        val ctx = setupContext()
        val zaakWithRelations = createZaakWithRelations(
            zaakeigenschappen = listOf(createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, waarde = "true"))
        )
        val zaak = zaakWithRelations.zaak
        val zaakZoekObject = createZaakZoekObject()
        val zaakZoekObjectConverter = mockk<ZaakZoekObjectConverter>()
        val zaakAutorisatieGegevens = slot<(UUID) -> ZaakAutorisatieGegevens>()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns SolrDocumentList()
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.addBeans(listOf(zaakZoekObject)) } returns UpdateResponse()
        every { ctx.zrcClientService.listZakenUuids(any()) } returns Results(listOf(ZaakUuid(zaak.uuid)), 1)
        every {
            ctx.zrcClientService.listZakenWithRelations(match { it.page == 1 })
        } returns Results(listOf(zaakWithRelations), 1)
        every { zaakZoekObjectConverter.supports(ZoekObjectType.ZAAK) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true
        every { ctx.converterInstancesIterator.next() } returns zaakZoekObjectConverter
        every {
            zaakZoekObjectConverter.convert(
                zaak = zaak,
                zaakAutorisatieGegevens = capture(zaakAutorisatieGegevens),
                zaakWithRelations = zaakWithRelations,
                reindexCache = any()
            )
        } returns zaakZoekObject

        `when`("reindexAllZaken is called") {
            val summary = ctx.reindexSupportService.reindexAllZaken()

            then("the zaak is indexed without reading it or its eigenschappen one by one") {
                summary shouldBe ReindexSummary(successCount = 1, skippedCount = 0, totalCount = 1)
                verify(exactly = 0) {
                    ctx.zrcClientService.readZaak(any<UUID>())
                    ctx.zrcClientService.listZaakeigenschappen(any())
                }
            }

            and("the zaak is still marked as zaakspecifiek geautoriseerd") {
                zaakAutorisatieGegevens.captured(zaak.uuid).isZaakspecifiekGeautoriseerd shouldBe true
            }
        }
    }

    given("a page of zaken that cannot be read with their relations") {
        val ctx = setupContext()
        val processingException = ProcessingException("fake deserialization failure")
        every { ctx.zrcClientService.listZakenWithRelations(any()) } throws processingException

        `when`("the page is read") {
            val zakenWithRelations = ctx.reindexSupportService.findZakenWithRelations(pageNumber = 1)

            then("the caller learns that it has to read the zaken one by one") {
                zakenWithRelations shouldBe null
            }
        }
    }

    given("reindexAllZaken with a single zaak") {
        val ctx = setupContext()
        val zaak = createZaak()
        val zaakZoekObject = createZaakZoekObject()
        val zaakZoekObjectConverter = mockk<ZaakZoekObjectConverter>()

        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.addBeans(listOf(zaakZoekObject)) } returns UpdateResponse()

        every {
            ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 1 })
        } returns Results(listOf(ZaakUuid(zaak.uuid)), 1)
        every { zaakZoekObjectConverter.supports(ZoekObjectType.ZAAK) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns zaakZoekObjectConverter
        every { zaakZoekObjectConverter.convert(zaak.uuid.toString(), any(), any()) } returns zaakZoekObject

        `when`("reindexAllZaken is called") {
            val summary = ctx.reindexSupportService.reindexAllZaken()

            then("existing ZAAK entities are deleted and the zaak is reindexed") {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(zaakZoekObject))
                }
                summary shouldBe ReindexSummary(successCount = 1, skippedCount = 0, totalCount = 1)
            }
        }
    }

    given(
        "reindexAllZaken with one zaak whose zaakgeometrie is unsupported and another zaak that converts successfully"
    ) {
        val ctx = setupContext()
        val zaakWithUnsupportedZaakgeometrie = createZaak()
        val zaakThatConvertsSuccessfully = createZaak()
        val zaakZoekObject = createZaakZoekObject()
        val zaakZoekObjectConverter = mockk<ZaakZoekObjectConverter>()

        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.addBeans(listOf(zaakZoekObject)) } returns UpdateResponse()

        every {
            ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 1 })
        } returns Results(
            listOf(ZaakUuid(zaakWithUnsupportedZaakgeometrie.uuid), ZaakUuid(zaakThatConvertsSuccessfully.uuid)),
            2
        )
        every { zaakZoekObjectConverter.supports(ZoekObjectType.ZAAK) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns zaakZoekObjectConverter
        every { zaakZoekObjectConverter.convert(zaakWithUnsupportedZaakgeometrie.uuid.toString(), any(), any()) } throws
            ZaakGeometrieNotSupportedException(
                "Zaak '${zaakWithUnsupportedZaakgeometrie.uuid}' has an unsupported zaakgeometrie type. " +
                    "Only 'Point' zaakgeometrie is supported.",
                ProcessingException("fake JSON-B deserialization failure")
            )
        every { zaakZoekObjectConverter.convert(zaakThatConvertsSuccessfully.uuid.toString(), any(), any()) } returns
            zaakZoekObject

        `when`("reindexAllZaken is called") {
            val summary = ctx.reindexSupportService.reindexAllZaken()

            then("the zaak with the unsupported zaakgeometrie is not added to the Solr index") {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(zaakZoekObject))
                }
            }

            then("the reindex does not abort and still adds the other zaak to the Solr index") {
                summary shouldBe ReindexSummary(successCount = 1, skippedCount = 0, totalCount = 2)
            }
        }
    }

    given("reindexAllInformatieobjecten when the informatieobjecten count cannot be determined") {
        val ctx = setupContext()
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(any<EnkelvoudigInformatieobjectListParameters>())
        } throws RuntimeException("fake informatieobjecten count failure")

        `when`("reindexAllInformatieobjecten is called") {
            val summary = ctx.reindexSupportService.reindexAllInformatieobjecten()

            then("it returns null without deleting any existing DOCUMENT entities") {
                summary shouldBe null
                verify(exactly = 0) { ctx.solrClient.query(any()) }
            }
        }
    }

    given("reindexAllInformatieobjecten with a single informatieobject") {
        val ctx = setupContext()
        val informatieobjectUUID = UUID.randomUUID()
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(uuid = informatieobjectUUID)
        val documentZoekObject = createDocumentZoekObject()
        val documentZoekObjectConverter = mockk<DocumentZoekObjectConverter>()

        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.addBeans(listOf(documentZoekObject)) } returns UpdateResponse()

        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(match<EnkelvoudigInformatieobjectListParameters> { it.page == 1 })
        } returns Results(listOf(enkelvoudigInformatieObject), 1)
        every { documentZoekObjectConverter.supports(ZoekObjectType.DOCUMENT) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns documentZoekObjectConverter
        every {
            documentZoekObjectConverter.convert(enkelvoudigInformatieObject, any(), any())
        } returns documentZoekObject

        `when`("reindexAllInformatieobjecten is called") {
            val summary = ctx.reindexSupportService.reindexAllInformatieobjecten()

            then("existing DOCUMENT entities are deleted and the informatieobject is reindexed") {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(documentZoekObject))
                }
                summary shouldBe ReindexSummary(successCount = 1, skippedCount = 0, totalCount = 1)
            }
        }
    }

    given("reindexAllTaken when the taken count cannot be determined") {
        val ctx = setupContext()
        every { ctx.flowableTaskService.countOpenTasks() } throws RuntimeException("fake taken count failure")

        `when`("reindexAllTaken is called") {
            val summary = ctx.reindexSupportService.reindexAllTaken()

            then("it returns null without deleting any existing TAAK entities") {
                summary shouldBe null
                verify(exactly = 0) { ctx.solrClient.query(any()) }
            }
        }
    }

    given("reindexAllTaken with a single open taak") {
        val ctx = setupContext()
        val openTask = mockk<Task>().apply { every { id } returns "fakeOpenTaskId" }
        val taakZoekObject = createZaakZoekObject()
        val taakZoekObjectConverter = mockk<ZoekObjectConverter<out ZoekObject>>()

        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.addBeans(listOf(taakZoekObject)) } returns UpdateResponse()

        every { ctx.flowableTaskService.countOpenTasks() } returns 1
        every {
            ctx.flowableTaskService.listOpenTasks(
                taakSortering = TaakSortering.CREATIEDATUM,
                sorteerRichting = SorteerRichting.DESCENDING,
                firstResult = 0,
                maxResults = 100
            )
        } returns listOf(openTask)
        every { taakZoekObjectConverter.supports(ZoekObjectType.TAAK) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns taakZoekObjectConverter
        every { taakZoekObjectConverter.convert("fakeOpenTaskId", any(), any<ReindexCache>()) } returns taakZoekObject

        `when`("reindexAllTaken is called") {
            val summary = ctx.reindexSupportService.reindexAllTaken()

            then("existing TAAK entities are deleted and the open taak is reindexed") {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(taakZoekObject))
                }
                summary shouldBe ReindexSummary(successCount = 1, skippedCount = 0, totalCount = 1)
            }
        }
    }

    context("Running page conversions as the system user") {
        given("page conversions started inside system user work") {
            val reindexSupportService = setupContext().reindexSupportService

            `when`("a conversion runs on the page conversion dispatcher") {
                var isSystemUserDuringConversion: Boolean? = null
                runAsSystemUser {
                    reindexSupportService.runConcurrentPageConversions(listOf("fakeItem")) {
                        isSystemUserDuringConversion = LoggedInUserProvider.systemUser.get()
                    }
                }

                then("the conversion runs as the system user too, not on an unattributed worker thread") {
                    isSystemUserDuringConversion shouldBe true
                }
            }
        }
    }

    given("a zaak with more indexed documents than fit on one page of Solr results") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()
        val firstPage = mockk<QueryResponse>()
        val secondPage = mockk<QueryResponse>()
        every { firstPage.results } returns SolrDocumentList().apply {
            add(SolrDocument(mutableMapOf<String, Any>("id" to "fakeFirstDocumentId")))
        }
        every { firstPage.nextCursorMark } returns "fakeSecondCursorMark"
        every { secondPage.results } returns SolrDocumentList().apply {
            add(SolrDocument(mutableMapOf<String, Any>("id" to "fakeSecondDocumentId")))
        }
        every { secondPage.nextCursorMark } returns "fakeSecondCursorMark"
        val cursorMarks = mutableListOf<String>()
        every { ctx.solrClient.query(any()) } answers {
            val cursorMark = firstArg<SolrQuery>().get(CursorMarkParams.CURSOR_MARK_PARAM)
            cursorMarks.add(cursorMark)
            if (cursorMark == CursorMarkParams.CURSOR_MARK_START) firstPage else secondPage
        }

        `when`("the documents indexed for the zaak are listed") {
            val documentIds = ctx.reindexSupportService.listDocumentIdsIndexedForZaak(zaakUUID)

            then("the documents of every page are listed, so that a detached document on a later page is refreshed too") {
                documentIds shouldBe listOf("fakeFirstDocumentId", "fakeSecondDocumentId")
                cursorMarks shouldBe listOf(CursorMarkParams.CURSOR_MARK_START, "fakeSecondCursorMark")
            }
        }
    }
})
