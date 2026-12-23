/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.search

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import jakarta.enterprise.inject.Instance
import jakarta.ws.rs.NotFoundException
import jakarta.ws.rs.ProcessingException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.EnkelvoudigInformatieobjectListParameters
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObject
import nl.info.client.zgw.drc.model.generated.EnkelvoudigInformatieObject
import nl.info.client.zgw.model.createMedewerkerIdentificatie
import nl.info.client.zgw.model.createRolMedewerker
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.model.createZaakEigenschap
import nl.info.client.zgw.model.createZaakInformatieobjectForReads
import nl.info.client.zgw.shared.model.Results
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.exception.ZaakGeometrieNotSupportedException
import nl.info.client.zgw.zrc.model.ZaakListParameters
import nl.info.client.zgw.zrc.model.ZaakUuid
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.model.generated.ZaakInformatieObject
import nl.info.client.zgw.zrc.util.ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.zac.authentication.LoggedInUserProvider
import nl.info.zac.flowable.ZaakVariabelenService.Companion.VAR_ZAAK_UUID
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.log.CapturedLogText
import nl.info.zac.log.captureLogTexts
import nl.info.zac.log.captureUnitOfWorkRecords
import nl.info.zac.search.converter.DocumentZoekObjectConverter
import nl.info.zac.search.converter.TaakZoekObjectConverter
import nl.info.zac.search.converter.ZaakZoekObjectConverter
import nl.info.zac.search.converter.ZoekObjectConverter
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.search.model.createDocumentZoekObject
import nl.info.zac.search.model.createTaakZoekObject
import nl.info.zac.search.model.createZaakZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.shared.model.SorteerRichting
import nl.info.zac.solr.SolrClientFactory
import nl.info.zac.task.model.TaakSortering
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import nl.info.zac.zaak.model.createZaakToewijzing
import org.apache.solr.client.solrj.SolrServerException
import org.apache.solr.client.solrj.jetty.HttpJettySolrClient
import org.apache.solr.client.solrj.request.SolrQuery
import org.apache.solr.client.solrj.response.QueryResponse
import org.apache.solr.client.solrj.response.SolrPingResponse
import org.apache.solr.client.solrj.response.UpdateResponse
import org.apache.solr.client.solrj.util.ClientUtils
import org.apache.solr.common.SolrDocument
import org.apache.solr.common.SolrDocumentList
import org.apache.solr.common.params.CursorMarkParams
import org.flowable.task.api.Task
import org.flowable.task.api.TaskInfo
import org.flowable.task.api.history.HistoricTaskInstance
import java.io.IOException
import java.net.URI
import java.time.Duration
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.logging.Level

private data class TestContext(
    val solrClient: HttpJettySolrClient,
    val zaakZoekObjectConverter: ZaakZoekObjectConverter,
    val taakZoekObjectConverter: TaakZoekObjectConverter,
    val converterInstances: Instance<ZoekObjectConverter<out ZoekObject>>,
    val converterInstancesIterator: MutableIterator<ZoekObjectConverter<out ZoekObject>>,
    val drcClientService: DrcClientService,
    val flowableTaskService: FlowableTaskService,
    val zrcClientService: ZrcClientService,
    val zaakspecifiekeAutorisatieService: ZaakspecifiekeAutorisatieService,
    val documentZoekObjectConverter: DocumentZoekObjectConverter,
    val indexingService: IndexingService,
    val testDispatcher: TestDispatcher,
    val searchIndexChangeNotifier: SearchIndexChangeNotifier,
    val searchIndexRetries: SearchIndexRetries
)

@Suppress("LongMethod")
private fun setupContext(): TestContext {
    val solrClient = mockk<HttpJettySolrClient>()
    val solrClientFactory = mockk<SolrClientFactory> {
        every { createSolrClient(any()) } returns solrClient
    }

    val zaakZoekObjectConverter = mockk<ZaakZoekObjectConverter>()
    val taakZoekObjectConverter = mockk<TaakZoekObjectConverter>()
    val converterInstances = mockk<Instance<ZoekObjectConverter<out ZoekObject>>>()
    val converterInstancesIterator = mockk<MutableIterator<ZoekObjectConverter<out ZoekObject>>>()
    val drcClientService = mockk<DrcClientService>()
    val flowableTaskService = mockk<FlowableTaskService>()
    val zrcClientService = mockk<ZrcClientService>()
    val zaakspecifiekeAutorisatieService = mockk<ZaakspecifiekeAutorisatieService>()
    val testDispatcher = StandardTestDispatcher()
    val documentZoekObjectConverter = mockk<DocumentZoekObjectConverter>()

    val reindexSupportService = ReindexSupportService(
        converterInstances = converterInstances,
        zrcClientService = zrcClientService,
        drcClientService = drcClientService,
        flowableTaskService = flowableTaskService,
        zaakspecifiekeAutorisatieService = zaakspecifiekeAutorisatieService,
        solrClientFactory = solrClientFactory,
        dispatcher = Dispatchers.IO
    )
    val zaakGedrevenReindexService = ZaakGedrevenReindexService(
        reindexSupportService,
        zrcClientService,
        drcClientService,
        flowableTaskService,
        documentZoekObjectConverter,
        zaakZoekObjectConverter,
        taakZoekObjectConverter
    )
    val searchIndexChangeNotifier = mockk<SearchIndexChangeNotifier>(relaxed = true)
    val searchIndexRetries = SearchIndexRetries()
    val indexingService = IndexingService(
        reindexSupportService = reindexSupportService,
        zaakGedrevenReindexService = zaakGedrevenReindexService,
        zrcClientService = zrcClientService,
        flowableTaskService = flowableTaskService,
        documentZoekObjectConverter = documentZoekObjectConverter,
        zaakZoekObjectConverter = zaakZoekObjectConverter,
        taakZoekObjectConverter = taakZoekObjectConverter,
        searchIndexChangeNotifier = searchIndexChangeNotifier,
        searchIndexRetries = searchIndexRetries,
        dispatcher = testDispatcher
    )

    return TestContext(
        solrClient,
        zaakZoekObjectConverter,
        taakZoekObjectConverter,
        converterInstances,
        converterInstancesIterator,
        drcClientService,
        flowableTaskService,
        zrcClientService,
        zaakspecifiekeAutorisatieService,
        documentZoekObjectConverter,
        indexingService,
        testDispatcher,
        searchIndexChangeNotifier,
        searchIndexRetries
    )
}

private fun createZaakToewijzingWithBehandelaar(behandelaarId: String?) = createZaakToewijzing(
    behandelaarRollen = listOfNotNull(
        behandelaarId?.let {
            createRolMedewerker(medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = it))
        }
    ),
    isZaakspecifiekGeautoriseerd = true
)

private fun TestContext.stubZaakGeautoriseerdeMedewerkersLookup(
    zaak: Zaak,
    medewerkerId: String? = "fakeBehandelaarId"
) {
    every {
        zaakspecifiekeAutorisatieService.readZaakToewijzing(zaak = zaak, isZaakspecifiekGeautoriseerd = any())
    } returns
        createZaakToewijzingWithBehandelaar(medewerkerId)
}

private fun TestContext.stubZaakGeautoriseerdeMedewerkersLookup(
    zaakUUID: UUID,
    medewerkerId: String? = "fakeBehandelaarId"
) {
    val zaak = createZaak(uuid = zaakUUID)
    every { zrcClientService.readZaak(zaakUUID) } returns zaak
    stubZaakGeautoriseerdeMedewerkersLookup(zaak, medewerkerId)
}

@Suppress("LargeClass")
class IndexingServiceTest : BehaviorSpec({
    afterEach {
        checkUnnecessaryStub()
    }

    given("A zaak whose link to a document was deleted, with three documents that the index links to the zaak") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()
        val stillLinkedDocumentZoekObject = createDocumentZoekObject(uuidAsString = "fakeStillLinkedDocumentId")
        val solrDocuments = SolrDocumentList().apply {
            listOf("fakeStillLinkedDocumentId", "fakeDetachedDocumentId", "fakeDeletedDocumentId").forEach {
                add(SolrDocument(mutableMapOf<String, Any>("id" to it)))
            }
        }
        val solrQuery = slot<SolrQuery>()
        every { ctx.solrClient.query(capture(solrQuery)) } returns mockk<QueryResponse> {
            every { results } returns solrDocuments
            every { nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        }
        every {
            ctx.documentZoekObjectConverter.convertUnlessDeleted("fakeStillLinkedDocumentId", any())
        } returns stillLinkedDocumentZoekObject
        every { ctx.documentZoekObjectConverter.convertUnlessDeleted("fakeDetachedDocumentId", any()) } returns null
        every { ctx.documentZoekObjectConverter.convertUnlessDeleted("fakeDeletedDocumentId", any()) } returns null
        every { ctx.solrClient.addBeans(listOf(stillLinkedDocumentZoekObject)) } returns UpdateResponse()
        every { ctx.solrClient.deleteById(any<String>()) } returns UpdateResponse()
        every { ctx.solrClient.commit(null, true, true, true) } returns UpdateResponse()

        `when`("the documents indexed for the zaak are refreshed") {
            ctx.indexingService.refreshInformatieobjectenIndexedForZaak(zaakUUID)

            then(
                """
                the index is committed before the documents of the zaak are looked up, so that a document that was
                indexed but not committed yet is found too
                """
            ) {
                verifyOrder {
                    ctx.solrClient.commit(null, true, true, true)
                    ctx.solrClient.query(any())
                }
            }

            then("only the documents of the zaak are looked up in the index") {
                solrQuery.captured.filterQueries.toList() shouldContainExactlyInAnyOrder listOf(
                    "type:DOCUMENT",
                    "informatieobject_zaakUuid:${ClientUtils.escapeQueryChars(zaakUUID.toString())}"
                )
            }

            and("the document that is still linked is reindexed") {
                verify(exactly = 1) { ctx.solrClient.addBeans(listOf(stillLinkedDocumentZoekObject)) }
            }

            and("the documents that are no longer linked or no longer exist are removed from the index") {
                verify(exactly = 1) {
                    ctx.solrClient.deleteById("fakeDetachedDocumentId")
                    ctx.solrClient.deleteById("fakeDeletedDocumentId")
                }
                verify(exactly = 0) { ctx.solrClient.deleteById("fakeStillLinkedDocumentId") }
            }
        }
    }

    given("A zaak whose link to a document was deleted, of whose indexed documents the first fails to convert") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()
        val solrDocuments = SolrDocumentList().apply {
            listOf("fakeFailingDocumentId", "fakeDetachedDocumentId").forEach {
                add(SolrDocument(mutableMapOf<String, Any>("id" to it)))
            }
        }
        every { ctx.solrClient.query(any()) } returns mockk<QueryResponse> {
            every { results } returns solrDocuments
            every { nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        }
        every {
            ctx.documentZoekObjectConverter.convertUnlessDeleted("fakeFailingDocumentId", any())
        } throws ProcessingException("fakeTimeout")
        every { ctx.documentZoekObjectConverter.convertUnlessDeleted("fakeDetachedDocumentId", any()) } returns null
        every { ctx.solrClient.deleteById("fakeDetachedDocumentId") } returns UpdateResponse()
        every { ctx.solrClient.commit(null, true, true, true) } returns UpdateResponse()

        `when`("the documents indexed for the zaak are refreshed") {
            val exception = shouldThrow<ProcessingException> {
                ctx.indexingService.refreshInformatieobjectenIndexedForZaak(zaakUUID)
            }

            then("the other documents are still refreshed, so that one failing document does not keep them stale") {
                verify(exactly = 1) { ctx.solrClient.deleteById("fakeDetachedDocumentId") }
                verify(exactly = 0) { ctx.solrClient.deleteById("fakeFailingDocumentId") }
            }

            and("the failure is thrown afterwards, so that the refresh is retried") {
                exception.message shouldBe "fakeTimeout"
            }
        }
    }

    given("Two zaken") {
        val ctx = setupContext()
        val zaakType = createZaakType()
        val zaaktypeURI = URI("https://example.com/${zaakType.url}")
        val zaken = listOf(
            createZaak(zaaktypeUri = zaaktypeURI),
            createZaak(zaaktypeUri = zaaktypeURI)
        )
        val zaakZoekObjecten = listOf(
            createZaakZoekObject(),
            createZaakZoekObject()
        )
        every { ctx.zaakZoekObjectConverter.supports(ZoekObjectType.ZAAK) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen true andThen false
        every { ctx.converterInstancesIterator.next() } returns ctx.zaakZoekObjectConverter andThen ctx.zaakZoekObjectConverter
        zaken.forEachIndexed { index, zaak ->
            every { ctx.zaakZoekObjectConverter.convert(zaak.uuid.toString(), any(), any()) } returns zaakZoekObjecten[index]
        }
        every { ctx.solrClient.addBeans(zaakZoekObjecten) } returns UpdateResponse()

        `when`(
            """The indexeer direct method is called to index the two zaken"""
        ) {
            ctx.indexingService.indexeerDirect(zaken.map { it.uuid.toString() }, ZoekObjectType.ZAAK, false)

            then(
                """
                two zaak zoek objecten should be added to the Solr client and 
                both related object ids should be removed as 'marked for indexing'                
                """
            ) {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(any<Collection<*>>())
                }
            }
        }
    }

    given("Three zaken where one fails to convert") {
        val ctx = setupContext()
        val zaakType = createZaakType()
        val zaaktypeURI = URI("https://example.com/${zaakType.url}")
        val zaken = listOf(
            createZaak(zaaktypeUri = zaaktypeURI),
            createZaak(zaaktypeUri = zaaktypeURI),
            createZaak(zaaktypeUri = zaaktypeURI)
        )
        val zaakZoekObjecten = listOf(
            createZaakZoekObject(),
            createZaakZoekObject()
        )
        every { ctx.zaakZoekObjectConverter.supports(ZoekObjectType.ZAAK) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns ctx.zaakZoekObjectConverter
        every { ctx.zaakZoekObjectConverter.convert(zaken[0].uuid.toString(), any(), any()) } returns zaakZoekObjecten[0]
        every { ctx.zaakZoekObjectConverter.convert(zaken[1].uuid.toString(), any(), any()) } throws
            RuntimeException("fake conversion failure")
        every { ctx.zaakZoekObjectConverter.convert(zaken[2].uuid.toString(), any(), any()) } returns zaakZoekObjecten[1]
        every { ctx.solrClient.addBeans(zaakZoekObjecten) } returns UpdateResponse()

        `when`(
            """The indexeer direct method is called to index the three zaken"""
        ) {
            ctx.indexingService.indexeerDirect(zaken.map { it.uuid.toString() }, ZoekObjectType.ZAAK, false)

            then(
                """
                the two successfully converted zaak zoek objecten are still added to the Solr client,
                even though one zaak failed to convert
                """
            ) {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(zaakZoekObjecten)
                }
            }
        }
    }

    given("A page with more zaken than the configured conversion concurrency limit") {
        val ctx = setupContext()
        val zaakType = createZaakType()
        val zaaktypeURI = URI("https://example.com/${zaakType.url}")
        val pageSize = 20
        // must stay in sync with IndexingService.PAGE_CONVERSION_PARALLELISM
        val expectedConcurrencyLimit = 8
        val zaken = List(pageSize) { createZaak(zaaktypeUri = zaaktypeURI) }
        val zaakZoekObjecten = List(pageSize) { createZaakZoekObject() }
        val activeConversions = AtomicInteger(0)
        val maxObservedConcurrency = AtomicInteger(0)

        every { ctx.zaakZoekObjectConverter.supports(ZoekObjectType.ZAAK) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns ctx.zaakZoekObjectConverter
        zaken.forEachIndexed { index, zaak ->
            every { ctx.zaakZoekObjectConverter.convert(zaak.uuid.toString(), any(), any()) } answers {
                val current = activeConversions.incrementAndGet()
                maxObservedConcurrency.updateAndGet { previousMax -> maxOf(previousMax, current) }
                try {
                    // the converter is a blocking call made from a worker thread, so blocking that thread is the point
                    @Suppress("SleepInsteadOfDelay")
                    Thread.sleep(50)
                } finally {
                    activeConversions.decrementAndGet()
                }
                zaakZoekObjecten[index]
            }
        }
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        `when`("indexeerDirect is called for the page") {
            ctx.indexingService.indexeerDirect(zaken.map { it.uuid.toString() }, ZoekObjectType.ZAAK, false)

            then("no more conversions than the configured limit run concurrently") {
                (maxObservedConcurrency.get() <= expectedConcurrencyLimit) shouldBe true
            }

            then("all zaken in the page are still converted and added to the Solr index") {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(match<Collection<*>> { it.size == pageSize })
                }
            }
        }
    }

    given("A page of documenten, all linked to the same zaak, exceeding the conversion concurrency limit") {
        val ctx = setupContext()
        val pageSize = 20
        val zaakUUID = UUID.randomUUID()
        val informatieobjectUUIDs = List(pageSize) { UUID.randomUUID().toString() }
        val documentZoekObjecten = List(pageSize) { createDocumentZoekObject() }

        every { ctx.documentZoekObjectConverter.supports(ZoekObjectType.DOCUMENT) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns ctx.documentZoekObjectConverter
        every { ctx.zrcClientService.listZaakeigenschappen(zaakUUID) } returns listOf(
            createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, waarde = "true")
        )
        ctx.stubZaakGeautoriseerdeMedewerkersLookup(zaakUUID)
        informatieobjectUUIDs.forEachIndexed { index, informatieobjectUUID ->
            every { ctx.documentZoekObjectConverter.convert(informatieobjectUUID, any(), any()) } answers {
                // simulates the converter resolving the memoized flag lookup for the shared zaak,
                // concurrently with the other documents on this page
                secondArg<(UUID) -> ZaakAutorisatieGegevens>().invoke(zaakUUID).geautoriseerdeMedewerkers
                documentZoekObjecten[index]
            }
        }
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        `when`("indexeerDirect is called for the page") {
            ctx.indexingService.indexeerDirect(informatieobjectUUIDs, ZoekObjectType.DOCUMENT, false)

            then(
                "the shared zaak's zaakspecifiek geautoriseerd flag is looked up only once, despite " +
                    "every document on the page resolving it concurrently"
            ) {
                verify(exactly = 1) {
                    ctx.zrcClientService.listZaakeigenschappen(zaakUUID)
                }
            }

            then(
                "the shared zaak's geautoriseerde medewerkers are resolved only once as well, so their " +
                    "lazy resolution is safe to share across the page's concurrent conversions"
            ) {
                verify(exactly = 1) {
                    ctx.zrcClientService.readZaak(zaakUUID)
                    ctx.zaakspecifiekeAutorisatieService.readZaakToewijzing(any(), any(), any())
                }
            }
        }
    }

    given("A zaak with two documenten attached") {
        val ctx = setupContext()
        val zaak = createZaak()
        val zaakInformatieobjecten = listOf(
            createZaakInformatieobjectForReads(zaak = zaak.url),
            createZaakInformatieobjectForReads(zaak = zaak.url)
        )
        val documentZoekObjecten = listOf(createDocumentZoekObject(), createDocumentZoekObject())

        every { ctx.zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { ctx.zrcClientService.listZaakinformatieobjecten(zaak) } returns zaakInformatieobjecten
        every { ctx.zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(
            createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, waarde = "true")
        )
        ctx.stubZaakGeautoriseerdeMedewerkersLookup(zaak)
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()
        zaakInformatieobjecten.forEachIndexed { index, zaakInformatieobject ->
            every {
                ctx.documentZoekObjectConverter.convert(
                    zaakInformatieobject.informatieobject.extractUuid().toString(),
                    any(),
                    any()
                )
            } answers {
                // simulates the converter resolving the document against this same zaak,
                // which is what actually triggers the memoized flag lookup
                secondArg<(UUID) -> ZaakAutorisatieGegevens>().invoke(zaak.uuid).geautoriseerdeMedewerkers
                documentZoekObjecten[index]
            }
        }

        `when`("addOrUpdateInformatieobjectenForZaak is called for the zaak's UUID") {
            ctx.indexingService.addOrUpdateInformatieobjectenForZaak(zaak.uuid)

            then("both of the zaak's documenten are (re)indexed in Solr") {
                verify(exactly = 1) {
                    ctx.documentZoekObjectConverter.convert(
                        zaakInformatieobjecten[0].informatieobject.extractUuid().toString(),
                        any(),
                        any()
                    )
                    ctx.documentZoekObjectConverter.convert(
                        zaakInformatieobjecten[1].informatieobject.extractUuid().toString(),
                        any(),
                        any()
                    )
                }
            }

            then("the zaak's zaakspecifiek geautoriseerd flag is read only once, not once per document") {
                verify(exactly = 1) {
                    ctx.zrcClientService.listZaakeigenschappen(zaak.uuid)
                }
            }
        }
    }

    given("A zaak with two documenten, one of which the converter resolves against a different zaak") {
        val ctx = setupContext()
        val zaak = createZaak()
        val otherZaakUUID = UUID.randomUUID()
        val zaakInformatieobjecten = listOf(
            createZaakInformatieobjectForReads(zaak = zaak.url),
            createZaakInformatieobjectForReads(zaak = zaak.url)
        )
        val documentZoekObjecten = listOf(createDocumentZoekObject(), createDocumentZoekObject())

        every { ctx.zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { ctx.zrcClientService.listZaakinformatieobjecten(zaak) } returns zaakInformatieobjecten
        every { ctx.zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(
            createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, waarde = "true")
        )
        every { ctx.zrcClientService.listZaakeigenschappen(otherZaakUUID) } returns listOf(
            createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, waarde = "false")
        )
        ctx.stubZaakGeautoriseerdeMedewerkersLookup(zaak)
        ctx.stubZaakGeautoriseerdeMedewerkersLookup(otherZaakUUID, medewerkerId = "fakeOtherBehandelaarId")
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()
        every {
            ctx.documentZoekObjectConverter.convert(
                zaakInformatieobjecten[0].informatieobject.extractUuid().toString(),
                any(),
                any()
            )
        } answers {
            // resolves against the iterated zaak, like a document only linked to this one zaak
            secondArg<(UUID) -> ZaakAutorisatieGegevens>().invoke(zaak.uuid).geautoriseerdeMedewerkers
            documentZoekObjecten[0]
        }
        every {
            ctx.documentZoekObjectConverter.convert(
                zaakInformatieobjecten[1].informatieobject.extractUuid().toString(),
                any(),
                any()
            )
        } answers {
            // resolves against a different zaak, like a document linked to more than one zaak
            secondArg<(UUID) -> ZaakAutorisatieGegevens>().invoke(otherZaakUUID).geautoriseerdeMedewerkers
            documentZoekObjecten[1]
        }

        `when`("addOrUpdateInformatieobjectenForZaak is called for the zaak's UUID") {
            ctx.indexingService.addOrUpdateInformatieobjectenForZaak(zaak.uuid)

            then(
                "the flag is looked up for the zaak the second document actually resolves against, " +
                    "not forced to the iterated zaak's own flag"
            ) {
                verify(exactly = 1) {
                    ctx.zrcClientService.listZaakeigenschappen(zaak.uuid)
                    ctx.zrcClientService.listZaakeigenschappen(otherZaakUUID)
                }
            }
        }
    }

    given("A zaak with one open taak, called with inclusiefTaken true") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()
        val openTask = mockk<Task>().apply { every { id } returns "fakeOpenTaskId" }
        val zaakZoekObject = createZaakZoekObject()
        val taakZoekObject = createTaakZoekObject()

        every { ctx.zrcClientService.listZaakeigenschappen(zaakUUID) } returns listOf(
            createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, waarde = "true")
        )
        ctx.stubZaakGeautoriseerdeMedewerkersLookup(zaakUUID)
        every { ctx.zaakZoekObjectConverter.convert(zaakUUID.toString(), any(), any()) } answers {
            // simulates the converter resolving the memoized flag lookup for this same zaak
            secondArg<(UUID) -> ZaakAutorisatieGegevens>().invoke(zaakUUID).isZaakspecifiekGeautoriseerd
            zaakZoekObject
        }
        every { ctx.taakZoekObjectConverter.convert("fakeOpenTaskId", any(), any<ReindexCache>()) } answers {
            secondArg<(UUID) -> ZaakAutorisatieGegevens>().invoke(zaakUUID).geautoriseerdeMedewerkers
            taakZoekObject
        }
        every { ctx.flowableTaskService.listOpenTasksForZaak(zaakUUID) } returns listOf(openTask)
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        `when`("addOrUpdateZaak is called") {
            val isZaakIndexed = ctx.indexingService.addOrUpdateZaak(zaakUUID, true)

            then("it reports that the zaak itself was indexed successfully") {
                isZaakIndexed shouldBe true
            }

            then("the zaak and only its open taken are reindexed, without listing its completed taken") {
                verify(exactly = 1) {
                    ctx.zaakZoekObjectConverter.convert(zaakUUID.toString(), any(), any())
                    ctx.flowableTaskService.listOpenTasksForZaak(zaakUUID)
                    ctx.taakZoekObjectConverter.convert("fakeOpenTaskId", any(), any<ReindexCache>())
                }
                verify(exactly = 0) {
                    ctx.flowableTaskService.listTasksForZaak(any())
                }
            }

            then("the zaak's zaakspecifiek geautoriseerd flag is read only once, shared by the zaak and its taak") {
                verify(exactly = 1) {
                    ctx.zrcClientService.listZaakeigenschappen(zaakUUID)
                }
            }

            then("the zaak's geautoriseerde medewerkers are resolved only once, shared by the zaak and its taak") {
                verify(exactly = 1) {
                    ctx.zrcClientService.readZaak(zaakUUID)
                    ctx.zaakspecifiekeAutorisatieService.readZaakToewijzing(any(), any(), any())
                }
            }
        }
    }

    given("A zaak with one open and one finished taak") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()
        val openTask = mockk<Task>().apply {
            every { id } returns "fakeOpenTaskId"
            every { assignee } returns null
        }
        val finishedTask = mockk<HistoricTaskInstance>().apply { every { id } returns "fakeFinishedTaskId" }
        val taakZoekObject = createTaakZoekObject()

        every { ctx.zrcClientService.listZaakeigenschappen(zaakUUID) } returns listOf(
            createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, waarde = "true")
        )
        ctx.stubZaakGeautoriseerdeMedewerkersLookup(zaakUUID)
        every { ctx.taakZoekObjectConverter.convert("fakeOpenTaskId", any(), any<ReindexCache>()) } answers {
            // simulates the converter resolving the memoized flag lookup for this same zaak
            secondArg<(UUID) -> ZaakAutorisatieGegevens>().invoke(zaakUUID).geautoriseerdeMedewerkers
            taakZoekObject
        }
        every { ctx.flowableTaskService.listTasksForZaak(zaakUUID) } returns listOf(openTask, finishedTask)
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()
        every { ctx.solrClient.deleteById("fakeFinishedTaskId") } returns UpdateResponse()

        `when`("addOrUpdateTakenForZaak is called") {
            ctx.indexingService.addOrUpdateTakenForZaak(zaakUUID)

            then("the open taak is reindexed") {
                verify(exactly = 1) {
                    ctx.taakZoekObjectConverter.convert("fakeOpenTaskId", any(), any<ReindexCache>())
                }
            }

            then(
                "the finished taak is removed from the index instead of reindexed, so that it does not appear in " +
                    "werklijsten and zoekresultaten, also when it was terminated instead of completed"
            ) {
                verify(exactly = 1) {
                    ctx.solrClient.deleteById("fakeFinishedTaskId")
                }
                verify(exactly = 0) {
                    ctx.taakZoekObjectConverter.convert("fakeFinishedTaskId", any(), any<ReindexCache>())
                }
            }

            then("the zaak's zaakspecifiek geautoriseerd flag is read only once, not once per taak") {
                verify(exactly = 1) {
                    ctx.zrcClientService.listZaakeigenschappen(zaakUUID)
                }
            }
        }
    }

    given("A zaak with an open taak, a finished taak and a document, whose search visibility changed") {
        val ctx = setupContext()
        val zaak = createZaak()
        val openTask = mockk<Task>().apply {
            every { id } returns "fakeOpenTaskId"
            every { assignee } returns null
        }
        val finishedTask = mockk<HistoricTaskInstance>().apply { every { id } returns "fakeFinishedTaskId" }
        val zaakInformatieobject = createZaakInformatieobjectForReads(zaak = zaak.url)
        val documentUUID = zaakInformatieobject.informatieobject.extractUuid().toString()
        every { ctx.zaakZoekObjectConverter.convert(zaak.uuid.toString(), any(), any()) } returns createZaakZoekObject()
        every { ctx.flowableTaskService.listTasksForZaak(zaak.uuid) } returns listOf(openTask, finishedTask)
        every { ctx.taakZoekObjectConverter.convert(any<String>(), any(), any<ReindexCache>()) } returns createTaakZoekObject()
        every { ctx.solrClient.deleteById("fakeFinishedTaskId") } returns UpdateResponse()
        every { ctx.zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { ctx.zrcClientService.listZaakinformatieobjecten(zaak) } returns listOf(zaakInformatieobject)
        every { ctx.documentZoekObjectConverter.convert(documentUUID, any(), any()) } returns createDocumentZoekObject()
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        `when`("the zaak is reindexed with its taken and informatieobjecten") {
            ctx.indexingService.addOrUpdateZaakWithTakenAndInformatieobjecten(zaak.uuid)

            then("the zaak, its open taak and its document are reindexed, and its finished taak is removed") {
                verify(exactly = 1) {
                    ctx.zaakZoekObjectConverter.convert(zaak.uuid.toString(), any(), any())
                    ctx.taakZoekObjectConverter.convert("fakeOpenTaskId", any(), any<ReindexCache>())
                    ctx.documentZoekObjectConverter.convert(documentUUID, any(), any())
                    ctx.solrClient.deleteById("fakeFinishedTaskId")
                }
            }
        }
    }

    given("A zaak with a taak and a document, whose zaak itself did not change") {
        val ctx = setupContext()
        val zaak = createZaak()
        val task = mockk<Task>().apply {
            every { id } returns "fakeTaskId"
            every { assignee } returns null
        }
        val zaakInformatieobject = createZaakInformatieobjectForReads(zaak = zaak.url)
        val documentUUID = zaakInformatieobject.informatieobject.extractUuid().toString()
        every { ctx.flowableTaskService.listTasksForZaak(zaak.uuid) } returns listOf(task)
        every { ctx.taakZoekObjectConverter.convert("fakeTaskId", any(), any<ReindexCache>()) } returns createTaakZoekObject()
        every { ctx.zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { ctx.zrcClientService.listZaakinformatieobjecten(zaak) } returns listOf(zaakInformatieobject)
        every { ctx.documentZoekObjectConverter.convert(documentUUID, any(), any()) } returns createDocumentZoekObject()
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        `when`("only the taken and informatieobjecten of the zaak are reindexed") {
            ctx.indexingService.addOrUpdateTakenAndInformatieobjectenForZaak(zaak.uuid)

            then("the taak and the document are reindexed, but not the zaak itself") {
                verify(exactly = 1) {
                    ctx.taakZoekObjectConverter.convert("fakeTaskId", any(), any<ReindexCache>())
                    ctx.documentZoekObjectConverter.convert(documentUUID, any(), any())
                }
                verify(exactly = 0) {
                    ctx.zaakZoekObjectConverter.convert(any<String>(), any<(UUID) -> ZaakAutorisatieGegevens>(), any())
                }
            }
        }
    }

    given("Solr indexing exists") {
        val ctx = setupContext()
        val queryResponse = mockk<QueryResponse>()

        val documentList = SolrDocumentList().apply {
            addAll(
                listOf(
                    SolrDocument(mapOf("id" to 1)),
                    SolrDocument(mapOf("id" to 2))
                )
            )
        }

        val zakenUuid = listOf(
            ZaakUuid(UUID.randomUUID()),
            ZaakUuid(UUID.randomUUID())
        )
        val zaakZoekObjecten = listOf(
            createZaakZoekObject(),
            createZaakZoekObject()
        )

        beforeContainer {
            clearMocks(ctx.solrClient)

            every { queryResponse.results } returns documentList
            every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START

            every { ctx.solrClient.query(any()) } returns queryResponse
            every { ctx.solrClient.deleteById(listOf("1", "2")) } returns UpdateResponse()
            every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

            every { ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>()) } returnsMany listOf(
                Results(zakenUuid, 2),
                Results(zakenUuid, 2),
                Results(emptyList(), 0)
            )

            every { ctx.zaakZoekObjectConverter.supports(ZoekObjectType.ZAAK) } returns true
            every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
            every { ctx.converterInstancesIterator.hasNext() } returns true andThen true andThen false
            every { ctx.converterInstancesIterator.next() } returns ctx.zaakZoekObjectConverter andThen ctx.zaakZoekObjectConverter
            zakenUuid.forEachIndexed { index, zaak ->
                every { ctx.zaakZoekObjectConverter.convert(zaak.uuid.toString(), any(), any()) } returns zaakZoekObjecten[index]
            }
        }

        `when`("reindexing of zaken is called") {
            every { ctx.solrClient.addBeans(zaakZoekObjecten) } returns UpdateResponse()

            ctx.indexingService.reindex(ZoekObjectType.ZAAK)

            then("it finishes successfully") {
                verify(exactly = 1) {
                    ctx.solrClient.deleteById(any<List<String>>())
                    ctx.solrClient.addBeans(any<Collection<*>>())
                }
            }
        }

        `when`("adding beans in Solr errors") {
            val solrException = SolrServerException("Solr exception")
            every { ctx.solrClient.addBeans(any<Collection<*>>()) } throws solrException

            ctx.indexingService.reindex(ZoekObjectType.ZAAK)

            then("ignores errors") {
                verify(exactly = 1) {
                    ctx.solrClient.deleteById(any<List<String>>())
                    ctx.solrClient.addBeans(any<Collection<*>>())
                }
            }
        }
    }

    given("Solr indexing exists and zaak count cannot be obtained") {
        val ctx = setupContext()
        val queryResponse = mockk<QueryResponse>()
        val documentList = SolrDocumentList().apply {
            addAll(
                listOf(
                    SolrDocument(mapOf("id" to 1)),
                    SolrDocument(mapOf("id" to 2))
                )
            )
        }
        every { queryResponse.results } returns documentList
        every { ctx.solrClient.query(any()) } returns queryResponse

        val ioException = IOException("IO exception")
        every { ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>()) } throws ioException

        `when`("reading zaak count throws an error") {
            ctx.indexingService.reindex(ZoekObjectType.ZAAK)

            then("aborts and does not try to list zaken") {
                verify(exactly = 1) {
                    ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>())
                }
            }

            then("existing Solr documents of that type are left untouched") {
                verify(exactly = 0) {
                    ctx.solrClient.deleteById(any<List<String>>())
                    ctx.solrClient.commit(null, true, true)
                }
            }
        }
    }

    given("Solr indexing exists and zaak count is available") {
        val ctx = setupContext()
        val queryResponse = mockk<QueryResponse>()
        val documentList = SolrDocumentList().apply {
            addAll(
                listOf(
                    SolrDocument(mapOf("id" to 1)),
                    SolrDocument(mapOf("id" to 2))
                )
            )
        }
        val zakenUuid = listOf(
            ZaakUuid(UUID.randomUUID()),
            ZaakUuid(UUID.randomUUID())
        )
        val zaakZoekObjecten = listOf(
            createZaakZoekObject(),
            createZaakZoekObject()
        )

        every { queryResponse.results } returns documentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.deleteById(listOf("1", "2")) } returns UpdateResponse()
        every { ctx.solrClient.addBeans(zaakZoekObjecten) } returns UpdateResponse()
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        every {
            ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 1 })
        } returns Results(zakenUuid, 102)

        every { ctx.zaakZoekObjectConverter.supports(ZoekObjectType.ZAAK) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen true andThen false
        every { ctx.converterInstancesIterator.next() } returns ctx.zaakZoekObjectConverter andThen ctx.zaakZoekObjectConverter
        zakenUuid.forEachIndexed { index, zaak ->
            every { ctx.zaakZoekObjectConverter.convert(zaak.uuid.toString(), any(), any()) } returns zaakZoekObjecten[index]
        }

        `when`("reading zaak list throws an `IOException`") {
            every {
                ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 2 })
            } throws IOException("exception")

            ctx.indexingService.reindex(ZoekObjectType.ZAAK)

            then("continues without exception") {
                verify(exactly = 3) {
                    ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>())
                }
            }
        }
    }

    given("Solr indexing exists and informatieobjecten count is available") {
        val ctx = setupContext()
        val queryResponse = mockk<QueryResponse>()
        val documentList = SolrDocumentList().apply {
            addAll(
                listOf(
                    SolrDocument(mapOf("id" to 1)),
                    SolrDocument(mapOf("id" to 2))
                )
            )
        }
        val documentZoekObjectConverter = mockk<DocumentZoekObjectConverter>()
        val informatieobjectenPage1 = listOf(
            createEnkelvoudigInformatieObject(),
            createEnkelvoudigInformatieObject()
        )
        val informatieobjectPage2 = createEnkelvoudigInformatieObject()
        val documentZoekObjectenPage1 = listOf(
            createDocumentZoekObject(),
            createDocumentZoekObject()
        )
        val documentZoekObjectPage2 = createDocumentZoekObject()

        every { queryResponse.results } returns documentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.deleteById(listOf("1", "2")) } returns UpdateResponse()
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(
                match<EnkelvoudigInformatieobjectListParameters> { it.page == 1 }
            )
        } returns Results(informatieobjectenPage1, 102)
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(
                match<EnkelvoudigInformatieobjectListParameters> { it.page == 2 }
            )
        } returns Results(listOf(informatieobjectPage2), 102)

        every { documentZoekObjectConverter.supports(ZoekObjectType.DOCUMENT) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true
        every { ctx.converterInstancesIterator.next() } returns documentZoekObjectConverter
        every { ctx.zrcClientService.listZaakinformatieobjecten(any<EnkelvoudigInformatieObject>()) } returns
            listOf(createZaakInformatieobjectForReads(zaak = URI("https://example.com/zaken/${UUID.randomUUID()}")))
        informatieobjectenPage1.forEachIndexed { index, informatieobject ->
            every {
                documentZoekObjectConverter.convert(
                    document = informatieobject,
                    zaakInformatieobject = any(),
                    zaakAutorisatieGegevens = any(),
                    reindexCache = any()
                )
            } returns documentZoekObjectenPage1[index]
        }
        every {
            documentZoekObjectConverter.convert(
                document = informatieobjectPage2,
                zaakInformatieobject = any(),
                zaakAutorisatieGegevens = any(),
                reindexCache = any()
            )
        } returns documentZoekObjectPage2

        `when`("reindexing of informatieobjecten is called") {
            ctx.indexingService.reindex(ZoekObjectType.DOCUMENT)

            then("the second page is fetched using its own page number instead of always page one") {
                verify(exactly = 1) {
                    ctx.drcClientService.listEnkelvoudigInformatieObjecten(
                        match<EnkelvoudigInformatieobjectListParameters> { it.page == 2 }
                    )
                    documentZoekObjectConverter.convert(
                        document = informatieobjectPage2,
                        zaakInformatieobject = any(),
                        zaakAutorisatieGegevens = any(),
                        reindexCache = any()
                    )
                }
            }
        }
    }

    given("Two documenten on separate reindex pages, both linked to the same zaak") {
        val ctx = setupContext()
        val queryResponse = mockk<QueryResponse>()
        val documentList = SolrDocumentList().apply {
            addAll(listOf(SolrDocument(mapOf("id" to 1)), SolrDocument(mapOf("id" to 2))))
        }
        val documentZoekObjectConverter = mockk<DocumentZoekObjectConverter>()
        val zaakUUID = UUID.randomUUID()
        val informatieobjectPage1 = createEnkelvoudigInformatieObject()
        val informatieobjectPage2 = createEnkelvoudigInformatieObject()

        every { queryResponse.results } returns documentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.deleteById(listOf("1", "2")) } returns UpdateResponse()
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()
        every { ctx.zrcClientService.listZaakeigenschappen(zaakUUID) } returns listOf(
            createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, waarde = "true")
        )
        ctx.stubZaakGeautoriseerdeMedewerkersLookup(zaakUUID)

        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(
                match<EnkelvoudigInformatieobjectListParameters> { it.page == 1 }
            )
        } returns Results(listOf(informatieobjectPage1), 102)
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(
                match<EnkelvoudigInformatieobjectListParameters> { it.page == 2 }
            )
        } returns Results(listOf(informatieobjectPage2), 102)

        every { documentZoekObjectConverter.supports(ZoekObjectType.DOCUMENT) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true
        every { ctx.converterInstancesIterator.next() } returns documentZoekObjectConverter
        every { ctx.zrcClientService.listZaakinformatieobjecten(any<EnkelvoudigInformatieObject>()) } returns
            listOf(createZaakInformatieobjectForReads(zaak = URI("https://example.com/zaken/$zaakUUID")))
        listOf(informatieobjectPage1, informatieobjectPage2).forEach { informatieobject ->
            every {
                documentZoekObjectConverter.convert(
                    document = informatieobject,
                    zaakInformatieobject = any(),
                    zaakAutorisatieGegevens = any(),
                    reindexCache = any()
                )
            } answers {
                thirdArg<(UUID) -> ZaakAutorisatieGegevens>().invoke(zaakUUID).geautoriseerdeMedewerkers
                createDocumentZoekObject()
            }
        }

        `when`("reindexing of informatieobjecten is called") {
            ctx.indexingService.reindex(ZoekObjectType.DOCUMENT)

            then(
                "the shared zaak's zaakspecifiek geautoriseerd flag is looked up only once across both pages"
            ) {
                verify(exactly = 1) {
                    ctx.zrcClientService.listZaakeigenschappen(zaakUUID)
                }
            }
        }
    }

    given("Reindexing exactly one page's worth of taken through reindex()") {
        val ctx = setupContext()
        val queryResponse = mockk<QueryResponse>()
        val documentList = SolrDocumentList()
        every { queryResponse.results } returns documentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        val takenMaxResults = 100
        val taakZoekObjectConverter = mockk<TaakZoekObjectConverter>()
        val tasks = List(takenMaxResults) { index ->
            mockk<Task>().apply { every { id } returns "fakeTaskId$index" }
        }

        every { ctx.flowableTaskService.countOpenTasks() } returns takenMaxResults.toLong()
        every {
            ctx.flowableTaskService.listOpenTasks(
                taakSortering = TaakSortering.CREATIEDATUM,
                sorteerRichting = SorteerRichting.DESCENDING,
                firstResult = 0,
                maxResults = takenMaxResults
            )
        } returns tasks

        every { taakZoekObjectConverter.supports(ZoekObjectType.TAAK) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns taakZoekObjectConverter
        every { ctx.flowableTaskService.readTask(any()) } returns mockk<Task> {
            every { processVariables } returns mapOf(VAR_ZAAK_UUID to UUID.randomUUID())
            every { taskLocalVariables } returns emptyMap()
            every { scopeType } returns null
        }
        every { taakZoekObjectConverter.convert(any<TaskInfo>(), any(), any()) } throws RuntimeException("fake conversion failure")

        `when`("reindexing of taken is called") {
            ctx.indexingService.reindex(ZoekObjectType.TAAK)

            then("only one page is fetched, since the task count exactly fills one page") {
                verify(exactly = 1) {
                    ctx.flowableTaskService.listOpenTasks(
                        taakSortering = any(),
                        sorteerRichting = any(),
                        firstResult = any(),
                        maxResults = any()
                    )
                }
            }
        }
    }

    given("Reindexing informatieobjecten where one converts, one is skipped and one errors") {
        val ctx = setupContext()
        val queryResponse = mockk<QueryResponse>()
        val documentList = SolrDocumentList().apply {
            addAll(listOf(SolrDocument(mapOf("id" to 1)), SolrDocument(mapOf("id" to 2))))
        }
        every { queryResponse.results } returns documentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.deleteById(listOf("1", "2")) } returns UpdateResponse()
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        val documentZoekObjectConverter = mockk<DocumentZoekObjectConverter>()
        val informatieobjecten = listOf(
            createEnkelvoudigInformatieObject(),
            createEnkelvoudigInformatieObject(),
            createEnkelvoudigInformatieObject()
        )
        val convertedDocumentZoekObject = createDocumentZoekObject()

        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(
                match<EnkelvoudigInformatieobjectListParameters> { it.page == 1 }
            )
        } returns Results(informatieobjecten, 3)

        every { documentZoekObjectConverter.supports(ZoekObjectType.DOCUMENT) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns documentZoekObjectConverter
        every {
            documentZoekObjectConverter.convert(
                document = informatieobjecten[0],
                zaakInformatieobject = any(),
                zaakAutorisatieGegevens = any(),
                reindexCache = any()
            )
        } returns convertedDocumentZoekObject
        listOf(informatieobjecten[0], informatieobjecten[2]).forEach { informatieobject ->
            every { ctx.zrcClientService.listZaakinformatieobjecten(informatieobject) } returns
                listOf(createZaakInformatieobjectForReads())
        }
        every { ctx.zrcClientService.listZaakinformatieobjecten(informatieobjecten[1]) } returns emptyList()
        every {
            documentZoekObjectConverter.convert(
                document = informatieobjecten[2],
                zaakInformatieobject = any(),
                zaakAutorisatieGegevens = any(),
                reindexCache = any()
            )
        } throws RuntimeException("fake conversion failure")
        every { ctx.solrClient.addBeans(listOf(convertedDocumentZoekObject)) } returns UpdateResponse()

        `when`("reindexing of informatieobjecten is called") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindex(ZoekObjectType.DOCUMENT)
            }

            then(
                "the finished log reports the skipped informatieobject separately from the errored one"
            ) {
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=1, objectType=DOCUMENT, outcome=SUCCESS, reindexedCount=1, skippedCount=1, solrDocumentCount=0, totalCount=3]"
            }
        }
    }

    given("Reindexing zaken through reindex() where one of three conversions fails") {
        val ctx = setupContext()
        val queryResponse = mockk<QueryResponse>()
        val documentList = SolrDocumentList().apply {
            addAll(listOf(SolrDocument(mapOf("id" to 1)), SolrDocument(mapOf("id" to 2))))
        }
        every { queryResponse.results } returns documentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.deleteById(listOf("1", "2")) } returns UpdateResponse()
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        val zakenUuid = listOf(
            ZaakUuid(UUID.randomUUID()),
            ZaakUuid(UUID.randomUUID()),
            ZaakUuid(UUID.randomUUID())
        )
        val zaakZoekObjecten = listOf(createZaakZoekObject(), createZaakZoekObject())

        every {
            ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 1 })
        } returns Results(zakenUuid, 3)

        every { ctx.zaakZoekObjectConverter.supports(ZoekObjectType.ZAAK) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns ctx.zaakZoekObjectConverter
        every { ctx.zaakZoekObjectConverter.convert(zakenUuid[0].uuid.toString(), any(), any()) } returns zaakZoekObjecten[0]
        every { ctx.zaakZoekObjectConverter.convert(zakenUuid[1].uuid.toString(), any(), any()) } throws
            RuntimeException("fake conversion failure")
        every { ctx.zaakZoekObjectConverter.convert(zakenUuid[2].uuid.toString(), any(), any()) } returns zaakZoekObjecten[1]
        every { ctx.solrClient.addBeans(zaakZoekObjecten) } returns UpdateResponse()

        `when`("reindexing of zaken is called") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindex(ZoekObjectType.ZAAK)
            }

            then("the finished log includes a summary reporting 2 out of 3 zaken reindexed with 1 error") {
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=1, objectType=ZAAK, outcome=SUCCESS, reindexedCount=2, skippedCount=0, solrDocumentCount=0, totalCount=3]"
            }
        }
    }

    given("Reindexing zaken through reindex() where all conversions succeed") {
        val ctx = setupContext()
        val queryResponse = mockk<QueryResponse>()
        val documentList = SolrDocumentList().apply {
            addAll(listOf(SolrDocument(mapOf("id" to 1)), SolrDocument(mapOf("id" to 2))))
        }
        every { queryResponse.results } returns documentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.deleteById(listOf("1", "2")) } returns UpdateResponse()
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        val zakenUuid = listOf(ZaakUuid(UUID.randomUUID()), ZaakUuid(UUID.randomUUID()))
        val zaakZoekObjecten = listOf(createZaakZoekObject(), createZaakZoekObject())

        every {
            ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 1 })
        } returns Results(zakenUuid, 2)

        every { ctx.zaakZoekObjectConverter.supports(ZoekObjectType.ZAAK) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns ctx.zaakZoekObjectConverter
        zakenUuid.forEachIndexed { index, zaak ->
            every { ctx.zaakZoekObjectConverter.convert(zaak.uuid.toString(), any(), any()) } returns zaakZoekObjecten[index]
        }
        every { ctx.solrClient.addBeans(zaakZoekObjecten) } returns UpdateResponse()

        `when`("reindexing of zaken is called") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindex(ZoekObjectType.ZAAK)
            }

            then("the finished log includes a summary reporting all zaken reindexed with 0 errors") {
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=ZAAK, outcome=SUCCESS, reindexedCount=2, skippedCount=0, solrDocumentCount=0, totalCount=2]"
            }

            then("Solr is committed before the finished Solr document count is queried") {
                verifyOrder {
                    ctx.solrClient.addBeans(zaakZoekObjecten)
                    ctx.solrClient.commit(null, true, true)
                    ctx.solrClient.query(match<SolrQuery> { it.rows == 0 })
                }
            }

            then("the open lists of zaken are told once that the search index changed") {
                verify(exactly = 1) { ctx.searchIndexChangeNotifier.reindexed(ZoekObjectType.ZAAK) }
            }
        }
    }

    given("Reindexing zaken through reindex() where more zaken are returned than the count snapshot reported") {
        val ctx = setupContext()
        val queryResponse = mockk<QueryResponse>()
        val documentList = SolrDocumentList().apply {
            addAll(listOf(SolrDocument(mapOf("id" to 1)), SolrDocument(mapOf("id" to 2))))
        }
        every { queryResponse.results } returns documentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.deleteById(listOf("1", "2")) } returns UpdateResponse()
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        val zakenUuid = listOf(ZaakUuid(UUID.randomUUID()), ZaakUuid(UUID.randomUUID()))
        val zaakZoekObjecten = listOf(createZaakZoekObject(), createZaakZoekObject())

        every {
            ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 1 })
        } returns Results(zakenUuid, 1)

        every { ctx.zaakZoekObjectConverter.supports(ZoekObjectType.ZAAK) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns ctx.zaakZoekObjectConverter
        zakenUuid.forEachIndexed { index, zaak ->
            every { ctx.zaakZoekObjectConverter.convert(zaak.uuid.toString(), any(), any()) } returns zaakZoekObjecten[index]
        }
        every { ctx.solrClient.addBeans(zaakZoekObjecten) } returns UpdateResponse()

        `when`("reindexing of zaken is called") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindex(ZoekObjectType.ZAAK)
            }

            then("the finished log clamps the negative error count to zero instead of reporting it") {
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=ZAAK, outcome=SUCCESS, reindexedCount=2, skippedCount=0, solrDocumentCount=0, totalCount=1]"
            }
        }
    }

    given("Reindexing zaken through reindex() where the zaak count cannot be determined") {
        val ctx = setupContext()
        val queryResponse = mockk<QueryResponse>()
        val documentList = SolrDocumentList().apply {
            addAll(listOf(SolrDocument(mapOf("id" to 1)), SolrDocument(mapOf("id" to 2))))
        }
        every { queryResponse.results } returns documentList
        every { ctx.solrClient.query(any()) } returns queryResponse
        every {
            ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>())
        } throws IOException("exception")

        `when`("reindexing of zaken is called") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindex(ZoekObjectType.ZAAK)
            }

            then("the log reports the reindex as aborted, not finished, with no reindexed/error summary") {
                logRecords.map { it.message } shouldContain
                    "Reindexing aborted [objectType=ZAAK, outcome=FAILURE, solrDocumentCount=0]"
                logRecords.any { it.message.startsWith("Reindexed [") } shouldBe false
                logRecords.any { it.message.contains("Reindexing finished") } shouldBe false
            }
        }
    }

    given("reindexAll() reindexes every object type as one complete process") {
        val ctx = setupContext()
        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        every { ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>()) } returns Results(emptyList(), 0)
        every { ctx.flowableTaskService.countOpenTasks() } returns 0
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(any<EnkelvoudigInformatieobjectListParameters>())
        } returns Results(emptyList(), 0)

        `when`("reindexAll is called with the default set of all object types") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll()
            }

            then("the complete reindexing process logs its own start and finish, in addition to the per-type ones") {
                logRecords.first().message shouldBe
                    "Complete reindexing process started [objectTypes=[ZAAK, TAAK, DOCUMENT]]"
                logRecords.last().message shouldBe
                    "Complete reindexing process finished [objectTypes=[ZAAK, TAAK, DOCUMENT], outcome=SUCCESS]"
                logRecords.map { it.message } shouldContain
                    "Reindexing started [objectType=ZAAK, solrDocumentCount=0]"
                logRecords.map { it.message } shouldContain
                    "Reindexing started [objectType=TAAK, solrDocumentCount=0]"
                logRecords.map { it.message } shouldContain
                    "Reindexing started [objectType=DOCUMENT, solrDocumentCount=0]"
            }

            then("Solr document counts are queried before and after reindexing, for every object type") {
                verify(exactly = 6) {
                    ctx.solrClient.query(match<SolrQuery> { it.rows == 0 })
                }
            }
        }

        `when`("reindexAll is called with an unordered Set of object types") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll(hashSetOf(ZoekObjectType.DOCUMENT, ZoekObjectType.ZAAK, ZoekObjectType.TAAK))
            }

            then("the reindex order and logged object type list are still ZAAK, TAAK, DOCUMENT") {
                logRecords.first().message shouldBe
                    "Complete reindexing process started [objectTypes=[ZAAK, TAAK, DOCUMENT]]"
                logRecords.last().message shouldBe
                    "Complete reindexing process finished [objectTypes=[ZAAK, TAAK, DOCUMENT], outcome=SUCCESS]"
            }
        }
    }

    given("reindexAll() where the zaak count cannot be determined and its reindex aborts early") {
        val ctx = setupContext()
        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        every { ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>()) } throws IOException("exception")
        every { ctx.flowableTaskService.countOpenTasks() } returns 0
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(any<EnkelvoudigInformatieobjectListParameters>())
        } returns Results(emptyList(), 0)

        `when`("reindexAll is called with the default set of all object types") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll()
            }

            then("the complete reindexing process is reported as failed, since ZAAK was aborted") {
                logRecords.last().message shouldBe
                    "Complete reindexing process finished [objectTypes=[ZAAK, TAAK, DOCUMENT], outcome=FAILURE]"
            }

            then("the remaining object types are still reindexed") {
                verify(exactly = 1) {
                    ctx.flowableTaskService.countOpenTasks()
                }
                verify(exactly = 1) {
                    ctx.drcClientService.listEnkelvoudigInformatieObjecten(any<EnkelvoudigInformatieobjectListParameters>())
                }
            }
        }
    }

    given("reindexAll() where the Solr commit fails for one object type") {
        val ctx = setupContext()
        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        // ZAAK is reindexed first; only its commit fails, so TAAK and DOCUMENT commits still succeed
        every { ctx.solrClient.commit(null, true, true) } throws
            SolrServerException("fake commit failure") andThen UpdateResponse() andThen UpdateResponse()

        every { ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>()) } returns Results(emptyList(), 0)
        every { ctx.flowableTaskService.countOpenTasks() } returns 0
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(any<EnkelvoudigInformatieobjectListParameters>())
        } returns Results(emptyList(), 0)

        `when`("reindexAll is called with the default set of all object types") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll()
            }

            then("the remaining object types are still reindexed") {
                verify(exactly = 1) {
                    ctx.flowableTaskService.countOpenTasks()
                }
                verify(exactly = 1) {
                    ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>())
                }
                verify(exactly = 1) {
                    ctx.drcClientService.listEnkelvoudigInformatieObjecten(any<EnkelvoudigInformatieobjectListParameters>())
                }
            }

            then("ZAAK itself is still reported as finished, not as a failed type") {
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=ZAAK, outcome=SUCCESS, reindexedCount=0, skippedCount=0, solrDocumentCount=0, totalCount=0]"
                logRecords.map { it.message } shouldNotContain
                    "Reindexing failed, continuing with remaining object types [objectTypes=[ZAAK]]"
            }

            then("the complete reindexing process still reports it finished") {
                logRecords.last().message shouldBe
                    "Complete reindexing process finished [objectTypes=[ZAAK, TAAK, DOCUMENT], outcome=SUCCESS]"
            }
        }
    }

    given("reindexAll() where a Solr document count query fails once for one object type") {
        val ctx = setupContext()
        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        // ZAAK is reindexed first; its "Reindexing started" Solr document count query fails once,
        // but that count is purely informational, so ZAAK is still reindexed despite it
        every { ctx.solrClient.query(any()) } throws
            SolrServerException("fake count failure") andThen queryResponse andThen queryResponse andThen
            queryResponse andThen queryResponse andThen queryResponse andThen queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        every { ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>()) } returns Results(emptyList(), 0)
        every { ctx.flowableTaskService.countOpenTasks() } returns 0
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(any<EnkelvoudigInformatieobjectListParameters>())
        } returns Results(emptyList(), 0)

        `when`("reindexAll is called with the default set of all object types") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll()
            }

            then("ZAAK is still reindexed despite its started-message document count failing") {
                verify(exactly = 1) {
                    ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>())
                }
                logRecords.map { it.message } shouldContain
                    "Reindexing started [objectType=ZAAK, solrDocumentCount=null]"
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=ZAAK, outcome=SUCCESS, reindexedCount=0, skippedCount=0, solrDocumentCount=0, totalCount=0]"
            }

            then("the remaining object types are still reindexed") {
                verify(exactly = 1) {
                    ctx.flowableTaskService.countOpenTasks()
                }
                verify(exactly = 1) {
                    ctx.drcClientService.listEnkelvoudigInformatieObjecten(any<EnkelvoudigInformatieobjectListParameters>())
                }
            }

            then("the complete reindexing process still reports it finished") {
                logRecords.last().message shouldBe
                    "Complete reindexing process finished [objectTypes=[ZAAK, TAAK, DOCUMENT], outcome=SUCCESS]"
            }
        }
    }

    given("An object type to reindex asynchronously") {
        val ctx = setupContext()
        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()
        every { ctx.flowableTaskService.countOpenTasks() } returns 0

        `when`("reindexAsync is called") {
            val isStarted = ctx.indexingService.reindexAsync(ZoekObjectType.TAAK)

            then(
                """reindexing is reported as started, but does not run until the coroutine dispatcher
                   is advanced"""
            ) {
                isStarted shouldBe true
                verify(exactly = 0) {
                    ctx.flowableTaskService.countOpenTasks()
                }

                ctx.testDispatcher.scheduler.advanceUntilIdle()

                verify(exactly = 1) {
                    ctx.flowableTaskService.countOpenTasks()
                }
            }
        }
    }

    given("An object type whose reindex is already in progress") {
        val ctx = setupContext()
        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()
        every { ctx.flowableTaskService.countOpenTasks() } returns 0
        ctx.indexingService.reindexAsync(ZoekObjectType.TAAK)

        `when`("reindexAsync is called again before the first launch has run") {
            val isStartedAgain = ctx.indexingService.reindexAsync(ZoekObjectType.TAAK)

            then("the second call is rejected instead of running a duplicate reindex") {
                isStartedAgain shouldBe false

                // let the still-pending launch from the first call run, so it releases its viewfinder
                // entry and does not leak into any other test relying on the
                // (companion-object-shared) viewfinder
                ctx.testDispatcher.scheduler.advanceUntilIdle()
            }
        }
    }

    given("An asynchronously launched reindex that fails with an error not caught anywhere internally") {
        val ctx = setupContext()
        every { ctx.solrClient.query(any()) } throws Error("fakeUnexpectedFailure")

        `when`("reindexAsync is called and the coroutine dispatcher is advanced") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAsync(ZoekObjectType.TAAK)
                ctx.testDispatcher.scheduler.advanceUntilIdle()
            }

            then("the failure is logged instead of crashing the coroutine, and the object type is released") {
                logRecords.any {
                    it.message == "Unexpected failure while reindexing" &&
                        it.thrown?.message == "fakeUnexpectedFailure"
                } shouldBe true

                val isStartedAgain = ctx.indexingService.reindexAsync(ZoekObjectType.TAAK)
                isStartedAgain shouldBe true
                ctx.testDispatcher.scheduler.advanceUntilIdle()
            }
        }
    }

    given("A shut down IndexingService") {
        // uses reindexAllAsync, not reindexAsync: reindexAllAsync does not reserve a viewfinder
        // entry synchronously before launching, so a cancelled, never-run launch here cannot leak
        // a permanently "in progress" object type into the (companion-object-shared) viewfinder
        // that other tests rely on
        val ctx = setupContext()
        ctx.indexingService.shutdown()

        `when`("reindexAllAsync is called after shutdown") {
            ctx.indexingService.reindexAllAsync()
            ctx.testDispatcher.scheduler.advanceUntilIdle()

            then("the launched reindex never runs, since its coroutine scope was cancelled") {
                verify(exactly = 0) {
                    ctx.flowableTaskService.countOpenTasks()
                }
            }
        }
    }

    given("A zaak with an open taak, where indexing the zaak itself to Solr fails") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()
        val openTask = mockk<Task>().apply { every { id } returns "fakeOpenTaskId" }
        val zaakZoekObject = createZaakZoekObject()
        val taakZoekObject = createTaakZoekObject()

        every { ctx.zaakZoekObjectConverter.convert(zaakUUID.toString(), any(), any()) } returns zaakZoekObject
        every { ctx.taakZoekObjectConverter.convert("fakeOpenTaskId", any(), any<ReindexCache>()) } returns taakZoekObject
        every { ctx.flowableTaskService.listOpenTasksForZaak(zaakUUID) } returns listOf(openTask)
        every { ctx.solrClient.addBeans(listOf(zaakZoekObject)) } throws SolrServerException("fake Solr failure")
        every { ctx.solrClient.addBeans(listOf(taakZoekObject)) } returns UpdateResponse()

        `when`("addOrUpdateZaak is called") {
            var isZaakIndexed = true
            val logRecords = captureReindexLogTexts {
                isZaakIndexed = ctx.indexingService.addOrUpdateZaak(zaakUUID, true)
            }

            then("the zaak's open taak is still indexed despite the zaak's own Solr indexing failing") {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(taakZoekObject))
                }
            }

            then("the zaak's Solr indexing failure is logged instead of being thrown to the caller") {
                logRecords.any {
                    it.message == "Error during indexing [objectType=ZAAK]" &&
                        it.thrown?.cause?.message == "fake Solr failure"
                } shouldBe true
            }

            then("the return value reports that indexing the zaak itself failed") {
                isZaakIndexed shouldBe false
            }
        }
    }

    given("A zaak with an open taak, where converting the zaak itself fails because its zaakgeometrie is unsupported") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()
        val openTask = mockk<Task>().apply { every { id } returns "fakeOpenTaskId" }
        val taakZoekObject = createTaakZoekObject()

        every { ctx.zaakZoekObjectConverter.convert(zaakUUID.toString(), any(), any()) } throws
            ZaakGeometrieNotSupportedException(
                "Zaak '$zaakUUID' has an unsupported zaakgeometrie type. Only 'Point' zaakgeometrie is supported.",
                ProcessingException("fake JSON-B deserialization failure")
            )
        every { ctx.taakZoekObjectConverter.convert("fakeOpenTaskId", any(), any<ReindexCache>()) } returns taakZoekObject
        every { ctx.flowableTaskService.listOpenTasksForZaak(zaakUUID) } returns listOf(openTask)
        every { ctx.solrClient.addBeans(listOf(taakZoekObject)) } returns UpdateResponse()

        `when`("addOrUpdateZaak is called") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.addOrUpdateZaak(zaakUUID, true)
            }

            then("the zaak itself is not added to the Solr index, only its taak is") {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(any<Collection<*>>())
                }
            }

            then("the zaak's open taak is still indexed despite the zaak itself failing to convert") {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(taakZoekObject))
                }
            }

            then("the unsupported zaakgeometrie failure is logged instead of being thrown to the caller") {
                logRecords.any {
                    it.message == "Error during indexing [objectType=ZAAK]" &&
                        it.thrown?.cause is ZaakGeometrieNotSupportedException
                } shouldBe true
            }
        }
    }

    given("A zaak with an open taak, where indexing the zaak itself to Solr fails, called via addOrUpdateZaakOrThrow") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()
        val openTask = mockk<Task>().apply { every { id } returns "fakeOpenTaskId" }
        val zaakZoekObject = createZaakZoekObject()
        val taakZoekObject = createTaakZoekObject()

        every { ctx.zaakZoekObjectConverter.convert(zaakUUID.toString(), any(), any()) } returns zaakZoekObject
        every { ctx.taakZoekObjectConverter.convert("fakeOpenTaskId", any(), any<ReindexCache>()) } returns taakZoekObject
        every { ctx.flowableTaskService.listOpenTasksForZaak(zaakUUID) } returns listOf(openTask)
        every { ctx.solrClient.addBeans(listOf(zaakZoekObject)) } throws SolrServerException("fake Solr failure")
        every { ctx.solrClient.addBeans(listOf(taakZoekObject)) } returns UpdateResponse()

        `when`("addOrUpdateZaakOrThrow is called") {
            val indexingException = shouldThrow<IndexingException> {
                ctx.indexingService.addOrUpdateZaakOrThrow(zaakUUID, true)
            }

            then("it throws instead of silently reporting success to the caller") {
                indexingException.message shouldBe "[ZAAK] Failed to index zaak '$zaakUUID'"
            }

            then("the zaak's open taak is still indexed despite the zaak itself failing to index") {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(taakZoekObject))
                }
            }
        }
    }

    given("A zaak with an open taak, where indexing the zaak itself to Solr fails, called via addOrUpdateZaakOrFail") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()
        val zaakZoekObject = createZaakZoekObject()

        every { ctx.zaakZoekObjectConverter.convert(zaakUUID.toString(), any(), any()) } returns zaakZoekObject
        every { ctx.solrClient.addBeans(listOf(zaakZoekObject)) } throws SolrServerException("fake Solr failure")

        `when`("addOrUpdateZaakOrFail is called") {
            val indexingException = shouldThrow<IndexingException> {
                ctx.indexingService.addOrUpdateZaakOrFail(zaakUUID, inclusiefTaken = true)
            }

            then("the Solr failure is thrown, so that the caller tries the zaak again") {
                indexingException.cause?.message shouldBe "fake Solr failure"
            }

            then("the zaak is not left to the background retries as well, because the caller tries it again") {
                ctx.searchIndexRetries.pending().shouldBeEmpty()
            }

            then("its taken are not indexed, because the caller tries the whole zaak again") {
                verify(exactly = 0) { ctx.flowableTaskService.listOpenTasksForZaak(any()) }
            }
        }
    }

    given("A zaak that Open Zaak no longer has, called via addOrUpdateZaakOrFail") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()

        every {
            ctx.zaakZoekObjectConverter.convert(zaakUUID.toString(), any(), any())
        } throws NotFoundException("fakeZaakNotFound")

        `when`("addOrUpdateZaakOrFail is called") {
            val notFoundException = shouldThrow<NotFoundException> {
                ctx.indexingService.addOrUpdateZaakOrFail(zaakUUID, inclusiefTaken = false)
            }

            then("the not found error is thrown as it is, so that the caller can tell that the zaak is gone") {
                notFoundException.message shouldBe "fakeZaakNotFound"
                ctx.searchIndexRetries.pending().shouldBeEmpty()
            }
        }
    }

    given("A zaak with two open taken, the first of which fails to convert, called via addOrUpdateZaakOrFail") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()
        val zaakZoekObject = createZaakZoekObject()
        val taakZoekObject = createTaakZoekObject()
        val failingTask = mockk<Task>().apply { every { id } returns "fakeFailingTaskId" }
        val openTask = mockk<Task>().apply { every { id } returns "fakeOpenTaskId" }

        every { ctx.zaakZoekObjectConverter.convert(zaakUUID.toString(), any(), any()) } returns zaakZoekObject
        every { ctx.flowableTaskService.listOpenTasksForZaak(zaakUUID) } returns listOf(failingTask, openTask)
        every {
            ctx.taakZoekObjectConverter.convert("fakeFailingTaskId", any(), any<ReindexCache>())
        } throws ProcessingException("fake Open Zaak failure")
        every { ctx.taakZoekObjectConverter.convert("fakeOpenTaskId", any(), any<ReindexCache>()) } returns taakZoekObject
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        `when`("addOrUpdateZaakOrFail is called") {
            val processingException = shouldThrow<ProcessingException> {
                ctx.indexingService.addOrUpdateZaakOrFail(zaakUUID, inclusiefTaken = true)
            }

            then("the failure of the first taak is thrown after the zaak and the other taak were indexed") {
                processingException.message shouldBe "fake Open Zaak failure"
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(zaakZoekObject))
                    ctx.solrClient.addBeans(listOf(taakZoekObject))
                }
                ctx.searchIndexRetries.pending().shouldBeEmpty()
            }
        }
    }

    given("A zaak with an open and a finished taak, whose removal from Solr fails") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()
        val zaakZoekObject = createZaakZoekObject()
        val taakZoekObject = createTaakZoekObject()
        val openTask = mockk<Task>().apply {
            every { id } returns "fakeOpenTaskId"
            every { assignee } returns null
        }
        val finishedTask = mockk<HistoricTaskInstance>().apply { every { id } returns "fakeFinishedTaskId" }

        every { ctx.zaakZoekObjectConverter.convert(zaakUUID.toString(), any(), any()) } returns zaakZoekObject
        every { ctx.flowableTaskService.listTasksForZaak(zaakUUID) } returns listOf(finishedTask, openTask)
        every { ctx.taakZoekObjectConverter.convert("fakeOpenTaskId", any(), any<ReindexCache>()) } returns taakZoekObject
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()
        every { ctx.solrClient.deleteById("fakeFinishedTaskId") } throws SolrServerException("fake Solr failure")

        `when`("addOrUpdateZaakWithTakenOrFail is called") {
            val indexingException = shouldThrow<IndexingException> {
                ctx.indexingService.addOrUpdateZaakWithTakenOrFail(zaakUUID)
            }

            then("the failed removal is thrown after the zaak and the open taak were indexed") {
                indexingException.cause?.message shouldBe "fake Solr failure"
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(zaakZoekObject))
                    ctx.solrClient.addBeans(listOf(taakZoekObject))
                }
            }

            then("the finished taak is not left to the background retries as well, because the caller tries it again") {
                ctx.searchIndexRetries.pending().shouldBeEmpty()
            }
        }
    }

    given("A document whose indexing to Solr fails, called via addOrUpdateInformatieobjectOrFail") {
        val ctx = setupContext()
        val documentUUID = UUID.randomUUID()
        val documentZoekObject = createDocumentZoekObject()

        every { ctx.documentZoekObjectConverter.convert(documentUUID.toString()) } returns documentZoekObject
        every { ctx.solrClient.addBeans(listOf(documentZoekObject)) } throws SolrServerException("fake Solr failure")

        `when`("addOrUpdateInformatieobjectOrFail is called") {
            val indexingException = shouldThrow<IndexingException> {
                ctx.indexingService.addOrUpdateInformatieobjectOrFail(documentUUID)
            }

            then("the Solr failure is thrown, and the document is not left to the background retries as well") {
                indexingException.cause?.message shouldBe "fake Solr failure"
                ctx.searchIndexRetries.pending().shouldBeEmpty()
            }
        }
    }

    given("A document that the Documenten API cannot give, called via addOrUpdateInformatieobjectOrFail") {
        val ctx = setupContext()
        val documentUUID = UUID.randomUUID()

        every {
            ctx.documentZoekObjectConverter.convert(documentUUID.toString())
        } throws ProcessingException("fake Documenten API failure")

        `when`("addOrUpdateInformatieobjectOrFail is called") {
            val processingException = shouldThrow<ProcessingException> {
                ctx.indexingService.addOrUpdateInformatieobjectOrFail(documentUUID)
            }

            then("the failure is thrown instead of logged, so that the caller tries the document again") {
                processingException.message shouldBe "fake Documenten API failure"
                verify(exactly = 0) { ctx.solrClient.addBeans(any<Collection<*>>()) }
            }
        }
    }

    given("A zaak with two documenten, where indexing the first document to Solr fails") {
        val ctx = setupContext()
        val zaak = createZaak()
        val zaakInformatieobjecten = listOf(
            createZaakInformatieobjectForReads(zaak = zaak.url),
            createZaakInformatieobjectForReads(zaak = zaak.url)
        )
        val documentZoekObjecten = listOf(createDocumentZoekObject(), createDocumentZoekObject())

        every { ctx.zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { ctx.zrcClientService.listZaakinformatieobjecten(zaak) } returns zaakInformatieobjecten
        zaakInformatieobjecten.forEachIndexed { index, zaakInformatieobject ->
            every {
                ctx.documentZoekObjectConverter.convert(
                    zaakInformatieobject.informatieobject.extractUuid().toString(),
                    any(),
                    any()
                )
            } returns documentZoekObjecten[index]
        }
        every { ctx.solrClient.addBeans(listOf(documentZoekObjecten[0])) } throws
            SolrServerException("fake Solr failure")
        every { ctx.solrClient.addBeans(listOf(documentZoekObjecten[1])) } returns UpdateResponse()

        `when`("addOrUpdateInformatieobjectenForZaak is called for the zaak's UUID") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.addOrUpdateInformatieobjectenForZaak(zaak.uuid)
            }

            then("the second document is still indexed despite the first document's Solr indexing failing") {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(documentZoekObjecten[1]))
                }
            }

            then("the first document's Solr indexing failure is logged instead of being thrown to the caller") {
                logRecords.any {
                    it.message == "Error during indexing [objectType=DOCUMENT]" &&
                        it.thrown?.cause?.message == "fake Solr failure"
                } shouldBe true
            }
        }
    }

    given("A zaak with two open taken, where indexing the first taak to Solr fails") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()
        val firstTask = mockk<Task>().apply {
            every { id } returns "fakeFirstTaskId"
            every { assignee } returns null
        }
        val secondTask = mockk<Task>().apply {
            every { id } returns "fakeSecondTaskId"
            every { assignee } returns null
        }
        val taakZoekObjecten = listOf(createTaakZoekObject(), createTaakZoekObject())

        every { ctx.taakZoekObjectConverter.convert("fakeFirstTaskId", any(), any<ReindexCache>()) } returns taakZoekObjecten[0]
        every { ctx.taakZoekObjectConverter.convert("fakeSecondTaskId", any(), any<ReindexCache>()) } returns taakZoekObjecten[1]
        every { ctx.flowableTaskService.listTasksForZaak(zaakUUID) } returns listOf(firstTask, secondTask)
        every { ctx.solrClient.addBeans(listOf(taakZoekObjecten[0])) } throws
            SolrServerException("fake Solr failure")
        every { ctx.solrClient.addBeans(listOf(taakZoekObjecten[1])) } returns UpdateResponse()

        `when`("addOrUpdateTakenForZaak is called") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.addOrUpdateTakenForZaak(zaakUUID)
            }

            then("the second taak is still indexed despite the first taak's Solr indexing failing") {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(taakZoekObjecten[1]))
                }
            }

            then("the first taak's Solr indexing failure is logged instead of being thrown to the caller") {
                logRecords.any {
                    it.message == "Error during indexing [objectType=TAAK]" &&
                        it.thrown?.cause?.message == "fake Solr failure"
                } shouldBe true
            }
        }
    }

    given("A zaak whose indexing failed because Solr was down") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()
        val zaakZoekObject = createZaakZoekObject()
        every { ctx.zaakZoekObjectConverter.convert(zaakUUID.toString(), any(), any()) } returns zaakZoekObject
        every { ctx.zaakZoekObjectConverter.supports(ZoekObjectType.ZAAK) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns ctx.zaakZoekObjectConverter
        every { ctx.solrClient.addBeans(listOf(zaakZoekObject)) } throws
            SolrServerException("fake Solr failure") andThen UpdateResponse()
        captureReindexLogTexts { ctx.indexingService.addOrUpdateZaak(zaakUUID, false) }

        `when`("the failed indexing is retried once Solr is reachable again") {
            ctx.indexingService.retryFailedIndexing()

            then("the zaak is indexed and the open lists are told about it") {
                verify(exactly = 2) { ctx.solrClient.addBeans(listOf(zaakZoekObject)) }
                verify(exactly = 1) { ctx.searchIndexChangeNotifier.indexed(listOf(zaakZoekObject)) }
            }

            then("nothing is left to retry") {
                ctx.searchIndexRetries.pending().shouldBeEmpty()
            }
        }
    }

    given("A taak whose removal from the index failed because Solr was down") {
        val ctx = setupContext()
        every { ctx.solrClient.deleteById("fakeTaskId") } throws
            SolrServerException("fake Solr failure") andThen UpdateResponse()
        shouldThrow<IndexingException> { ctx.indexingService.removeTaak("fakeTaskId") }

        `when`("the failed removal is retried once Solr is reachable again") {
            ctx.indexingService.retryFailedIndexing()

            then("the taak is removed and the open lists of taken are told about it") {
                verify(exactly = 2) { ctx.solrClient.deleteById("fakeTaskId") }
                verify(exactly = 1) { ctx.searchIndexChangeNotifier.removed(ZoekObjectType.TAAK) }
                ctx.searchIndexRetries.pending().shouldBeEmpty()
            }
        }
    }

    given("A document whose removal from the index failed, and that was linked to a zaak again since") {
        val ctx = setupContext()
        val documentUUID = UUID.randomUUID()
        val documentZoekObject = createDocumentZoekObject(uuidAsString = documentUUID.toString())
        every { ctx.solrClient.deleteById(documentUUID.toString()) } throws SolrServerException("fake Solr failure")
        shouldThrow<IndexingException> { ctx.indexingService.removeInformatieobject(documentUUID) }
        every { ctx.documentZoekObjectConverter.convertUnlessDeleted(documentUUID.toString(), any()) } returns documentZoekObject
        every { ctx.solrClient.addBeans(listOf(documentZoekObject)) } returns UpdateResponse()

        `when`("the failed removal is retried") {
            ctx.indexingService.retryFailedIndexing()

            then("the document is indexed instead of removed, so that the retry does not hide a linked document") {
                verify(exactly = 1) { ctx.solrClient.addBeans(listOf(documentZoekObject)) }
                verify(exactly = 1) { ctx.solrClient.deleteById(documentUUID.toString()) }
                ctx.searchIndexRetries.pending().shouldBeEmpty()
            }
        }
    }

    given("A document whose removal from the index failed, and that no longer exists") {
        val ctx = setupContext()
        val documentUUID = UUID.randomUUID()
        every { ctx.solrClient.deleteById(documentUUID.toString()) } throws
            SolrServerException("fake Solr failure") andThen UpdateResponse()
        shouldThrow<IndexingException> { ctx.indexingService.removeInformatieobject(documentUUID) }
        every { ctx.documentZoekObjectConverter.convertUnlessDeleted(documentUUID.toString(), any()) } returns null

        `when`("the failed removal is retried") {
            ctx.indexingService.retryFailedIndexing()

            then("the document is removed") {
                verify(exactly = 2) { ctx.solrClient.deleteById(documentUUID.toString()) }
                verify(exactly = 1) { ctx.searchIndexChangeNotifier.removed(ZoekObjectType.DOCUMENT) }
                ctx.searchIndexRetries.pending().shouldBeEmpty()
            }
        }
    }

    given("A document whose removal from the index failed, and whose reads from the Documenten API keep failing") {
        val ctx = setupContext()
        val documentUUID = UUID.randomUUID()
        every { ctx.solrClient.deleteById(documentUUID.toString()) } throws
            SolrServerException("fake Solr failure") andThen UpdateResponse()
        shouldThrow<IndexingException> { ctx.indexingService.removeInformatieobject(documentUUID) }
        every {
            ctx.documentZoekObjectConverter.convertUnlessDeleted(documentUUID.toString(), any())
        } throws ProcessingException("fakeTimeout")

        `when`("the failed removal is retried one time less than allowed") {
            repeat(SearchIndexRetries.MAX_ATTEMPTS - 1) { ctx.indexingService.retryFailedIndexing() }

            then("the document is not removed yet, so that a document that is linked to a zaak again is not hidden") {
                verify(exactly = 1) { ctx.solrClient.deleteById(documentUUID.toString()) }
                ctx.searchIndexRetries.pending().size shouldBe 1
            }
        }

        `when`("the failed removal is retried for the last time") {
            ctx.indexingService.retryFailedIndexing()

            then("the document is removed anyway, so that a deleted or detached document does not stay searchable") {
                verify(exactly = 2) { ctx.solrClient.deleteById(documentUUID.toString()) }
                verify(exactly = 1) { ctx.searchIndexChangeNotifier.removed(ZoekObjectType.DOCUMENT) }
                ctx.searchIndexRetries.pending().shouldBeEmpty()
            }
        }
    }

    given("A taak whose removal from the index keeps failing") {
        val ctx = setupContext()
        every { ctx.solrClient.deleteById("fakeTaskId") } throws SolrServerException("fake Solr failure")
        shouldThrow<IndexingException> { ctx.indexingService.removeTaak("fakeTaskId") }

        `when`("the failed removal is retried as often as allowed") {
            val logRecords = captureLogTexts(IndexingService::class, SearchIndexRetries::class) {
                repeat(SearchIndexRetries.MAX_ATTEMPTS) { ctx.indexingService.retryFailedIndexing() }
            }

            then("ZAC gives up on it and logs that a reindex brings it up to date") {
                ctx.searchIndexRetries.pending().shouldBeEmpty()
                logRecords.map { it.message }.single { it.startsWith("Indexing an object again failed too often") } shouldBe
                    "Indexing an object again failed too often, or too many objects wait for it; " +
                    "a reindex brings it up to date [attempts=${SearchIndexRetries.MAX_ATTEMPTS}, zoekObjectType=TAAK]"
            }
        }
    }

    given("Five taken whose removal from the index keeps failing while Solr answers") {
        val ctx = setupContext()
        val taskIds = (1..5).map { "fakeTaskId$it" }
        taskIds.forEach { every { ctx.solrClient.deleteById(it) } throws SolrServerException("fake failure") }
        every { ctx.solrClient.ping() } returns SolrPingResponse()
        taskIds.forEach { shouldThrow<IndexingException> { ctx.indexingService.removeTaak(it) } }

        `when`("the failed removals are retried") {
            ctx.indexingService.retryFailedIndexing()

            then("every taak is tried again, so that taken that fail on their own do not hold up the others") {
                taskIds.forEach { verify(exactly = 2) { ctx.solrClient.deleteById(it) } }
                verify(exactly = 1) { ctx.solrClient.ping() }
                ctx.searchIndexRetries.pending().keys.map { it.objectId } shouldContainExactlyInAnyOrder taskIds
            }
        }
    }

    given("Five taken whose removal from the index failed, while Solr is still down") {
        val ctx = setupContext()
        val taskIds = (1..5).map { "fakeTaskId$it" }
        taskIds.forEach { every { ctx.solrClient.deleteById(it) } throws SolrServerException("fake failure") }
        every { ctx.solrClient.ping() } throws SolrServerException("fake Solr down")
        taskIds.forEach { shouldThrow<IndexingException> { ctx.indexingService.removeTaak(it) } }

        `when`("the failed removals are retried") {
            ctx.indexingService.retryFailedIndexing()

            then("the round stops after three failures in a row, so that an outage of Solr costs three attempts") {
                verify(exactly = 5 + 3) { ctx.solrClient.deleteById(any<String>()) }
                verify(exactly = 1) { ctx.solrClient.ping() }
            }
        }
    }

    given("A taak whose removal from the index failed, and the periodic retry that is started") {
        val ctx = setupContext()
        every { ctx.solrClient.deleteById("fakeTaskId") } throws SolrServerException("fake failure") andThen UpdateResponse()
        shouldThrow<IndexingException> { ctx.indexingService.removeTaak("fakeTaskId") }
        ctx.indexingService.retryFailedIndexingEvery(Duration.ofSeconds(30))

        `when`("30 seconds pass") {
            ctx.testDispatcher.scheduler.advanceTimeBy(Duration.ofSeconds(31).toMillis())

            then("the removal is retried in the background work of the indexing service") {
                verify(exactly = 2) { ctx.solrClient.deleteById("fakeTaskId") }
                ctx.searchIndexRetries.pending().shouldBeEmpty()
            }
        }

        `when`("the indexing service shuts down") {
            ctx.indexingService.shutdown()
            ctx.testDispatcher.scheduler.advanceTimeBy(Duration.ofMinutes(5).toMillis())

            then("no later round runs") {
                verify(atMost = 2) { ctx.solrClient.deleteById("fakeTaskId") }
            }
        }
    }

    given("A zaak's documenten to reindex asynchronously via addOrUpdateInformatieobjectenForZaakAsync") {
        val ctx = setupContext()
        val zaak = createZaak()
        every { ctx.zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { ctx.zrcClientService.listZaakinformatieobjecten(zaak) } returns emptyList()

        `when`("addOrUpdateInformatieobjectenForZaakAsync is called") {
            ctx.indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaak.uuid)

            then(
                "nothing runs yet, since it launches on the coroutine dispatcher, until that " +
                    "dispatcher is advanced"
            ) {
                verify(exactly = 0) {
                    ctx.zrcClientService.readZaak(zaak.uuid)
                }

                ctx.testDispatcher.scheduler.advanceUntilIdle()

                verify(exactly = 1) {
                    ctx.zrcClientService.readZaak(zaak.uuid)
                }
            }
        }
    }

    given("A zaak's documenten to reindex asynchronously, outside any user session") {
        val testContext = setupContext()
        val zaak = createZaak()
        val runsAsSystemUser = mutableListOf<Boolean>()
        every { testContext.zrcClientService.readZaak(zaak.uuid) } answers {
            runsAsSystemUser += LoggedInUserProvider.systemUser.get()
            zaak
        }
        every { testContext.zrcClientService.listZaakinformatieobjecten(zaak) } answers {
            runsAsSystemUser += LoggedInUserProvider.systemUser.get()
            emptyList()
        }

        `when`("addOrUpdateInformatieobjectenForZaakAsync is called and the coroutine dispatcher is advanced") {
            testContext.indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaak.uuid)
            testContext.testDispatcher.scheduler.advanceUntilIdle()

            then("the ZGW calls run as the system user instead of falling back to the functionele gebruiker") {
                runsAsSystemUser shouldBe listOf(true, true)
            }
        }
    }

    given("A zaak whose asynchronous documenten reindex fails with an error not caught anywhere internally") {
        val ctx = setupContext()
        val zaak = createZaak()
        every { ctx.zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { ctx.zrcClientService.listZaakinformatieobjecten(zaak) } throws
            RuntimeException("fake unexpected failure")

        `when`("addOrUpdateInformatieobjectenForZaakAsync is called and the coroutine dispatcher is advanced") {
            lateinit var reindexLogTexts: List<CapturedLogText>
            val unitOfWorkRecords = captureUnitOfWorkRecords(IndexingService::class) {
                reindexLogTexts = captureReindexLogTexts {
                    ctx.indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaak.uuid)
                    ctx.testDispatcher.scheduler.advanceUntilIdle()
                }
            }

            then(
                "the failure is logged once, in the failed record of the unit of work, and not again by the " +
                    "backstop of reindexAsync"
            ) {
                with(unitOfWorkRecords.single()) {
                    level shouldBe Level.SEVERE
                    fields["outcome"] shouldBe "FAILURE"
                    thrown?.message shouldBe "fake unexpected failure"
                }
                reindexLogTexts shouldBe emptyList()
            }
        }
    }

    given("All object types to reindex asynchronously") {
        val ctx = setupContext()
        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()
        every { ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>()) } returns Results(emptyList(), 0)
        every { ctx.flowableTaskService.countOpenTasks() } returns 0
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(any<EnkelvoudigInformatieobjectListParameters>())
        } returns Results(emptyList(), 0)

        `when`("reindexAllAsync is called") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAllAsync()
            }

            then(
                """nothing has run yet, since it launches on the coroutine dispatcher, and the complete
                   reindexing process runs once that dispatcher is advanced"""
            ) {
                logRecords shouldBe emptyList()

                ctx.testDispatcher.scheduler.advanceUntilIdle()

                verify(exactly = 1) {
                    ctx.flowableTaskService.countOpenTasks()
                }
            }
        }
    }

    given("reindexAll() combining ZAAK, TAAK and DOCUMENT for a zaak with one open taak and one linked document") {
        val ctx = setupContext()
        val zaak = createZaak()
        val documentUUID = UUID.randomUUID()
        val openTask = mockk<Task>().apply { every { id } returns "fakeOpenTaskId" }
        val zaakInformatieobject = createZaakInformatieobjectForReads(
            zaak = zaak.url,
            informatieobject = URI("https://example.com/$documentUUID")
        )
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(uuid = documentUUID)
        val zaakZoekObject = createZaakZoekObject()
        val taakZoekObject = createTaakZoekObject()
        val documentZoekObject = createDocumentZoekObject()

        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        every {
            ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 1 })
        } returns Results(listOf(ZaakUuid(zaak.uuid)), 1)
        every { ctx.zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { ctx.flowableTaskService.listOpenTasksForZaak(zaak.uuid) } returns listOf(openTask)
        every { ctx.flowableTaskService.countOpenTasks() } returns 1
        every { ctx.zrcClientService.listZaakinformatieobjecten(zaak) } returns listOf(zaakInformatieobject)
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(match<EnkelvoudigInformatieobjectListParameters> { it.page == 1 })
        } returns Results(listOf(enkelvoudigInformatieObject), 1)

        every {
            ctx.zaakZoekObjectConverter.convert(
                zaak = zaak,
                zaakAutorisatieGegevens = any(),
                zaakWithRelations = any(),
                reindexCache = any()
            )
        } returns zaakZoekObject
        every {
            ctx.taakZoekObjectConverter.convert(
                id = "fakeOpenTaskId",
                zaak = zaak,
                zaakAutorisatieGegevens = any(),
                reindexCache = any()
            )
        } returns taakZoekObject
        every {
            ctx.documentZoekObjectConverter.convert(
                zaakInformatieobject = zaakInformatieobject,
                zaak = zaak,
                zaakAutorisatieGegevens = any(),
                reindexCache = any()
            )
        } returns documentZoekObject

        every { ctx.documentZoekObjectConverter.supports(ZoekObjectType.DOCUMENT) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns ctx.documentZoekObjectConverter

        `when`("reindexAll is called with the default set of all object types") {
            ctx.indexingService.reindexAll()

            then("the zaak is retrieved from the ZRC API exactly once, shared by the zaak, its taak and its document") {
                verify(exactly = 1) {
                    ctx.zrcClientService.readZaak(zaak.uuid)
                }
            }

            then("the zaak, its open taak and its linked document are all reindexed") {
                verify(exactly = 1) {
                    ctx.zaakZoekObjectConverter.convert(
                        zaak = zaak,
                        zaakAutorisatieGegevens = any(),
                        zaakWithRelations = any(),
                        reindexCache = any()
                    )
                    ctx.taakZoekObjectConverter.convert(
                        id = "fakeOpenTaskId",
                        zaak = zaak,
                        zaakAutorisatieGegevens = any(),
                        reindexCache = any()
                    )
                    ctx.documentZoekObjectConverter.convert(
                        zaakInformatieobject = zaakInformatieobject,
                        zaak = zaak,
                        zaakAutorisatieGegevens = any(),
                        reindexCache = any()
                    )
                }
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(zaakZoekObject))
                    ctx.solrClient.addBeans(listOf(taakZoekObject))
                    ctx.solrClient.addBeans(listOf(documentZoekObject))
                }
            }

            then("the document is not reconverted by the orphan sweep, since it was already reindexed via its zaak") {
                verify(exactly = 0) {
                    ctx.documentZoekObjectConverter.convert(any<String>(), any<(UUID) -> ZaakAutorisatieGegevens>(), any())
                }
            }
        }
    }

    given("reindexAll() combining ZAAK and DOCUMENT where one document is linked to two zaken") {
        val ctx = setupContext()
        val zaakA = createZaak()
        val zaakB = createZaak()
        val documentUUID = UUID.randomUUID()
        val zaakInformatieobjectForA = createZaakInformatieobjectForReads(
            zaak = zaakA.url,
            informatieobject = URI("https://example.com/$documentUUID")
        )
        val zaakInformatieobjectForB = createZaakInformatieobjectForReads(
            zaak = zaakB.url,
            informatieobject = URI("https://example.com/$documentUUID")
        )
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(uuid = documentUUID)
        val zaakZoekObjectA = createZaakZoekObject()
        val zaakZoekObjectB = createZaakZoekObject()
        val documentZoekObject = createDocumentZoekObject()

        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        every {
            ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 1 })
        } returns Results(listOf(ZaakUuid(zaakA.uuid), ZaakUuid(zaakB.uuid)), 2)
        every { ctx.zrcClientService.readZaak(zaakA.uuid) } returns zaakA
        every { ctx.zrcClientService.readZaak(zaakB.uuid) } returns zaakB
        every { ctx.zrcClientService.listZaakinformatieobjecten(zaakA) } returns listOf(zaakInformatieobjectForA)
        every { ctx.zrcClientService.listZaakinformatieobjecten(zaakB) } returns listOf(zaakInformatieobjectForB)
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(match<EnkelvoudigInformatieobjectListParameters> { it.page == 1 })
        } returns Results(listOf(enkelvoudigInformatieObject), 1)
        every {
            ctx.zaakZoekObjectConverter.convert(
                zaak = zaakA,
                zaakAutorisatieGegevens = any(),
                zaakWithRelations = any(),
                reindexCache = any()
            )
        } returns zaakZoekObjectA
        every {
            ctx.zaakZoekObjectConverter.convert(
                zaak = zaakB,
                zaakAutorisatieGegevens = any(),
                zaakWithRelations = any(),
                reindexCache = any()
            )
        } returns zaakZoekObjectB
        every {
            ctx.documentZoekObjectConverter.convert(
                zaakInformatieobject = any<ZaakInformatieObject>(),
                zaak = any<Zaak>(),
                zaakAutorisatieGegevens = any(),
                reindexCache = any()
            )
        } returns documentZoekObject

        every { ctx.documentZoekObjectConverter.supports(ZoekObjectType.DOCUMENT) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns ctx.documentZoekObjectConverter

        `when`("reindexAll is called for ZAAK and DOCUMENT") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll(setOf(ZoekObjectType.ZAAK, ZoekObjectType.DOCUMENT))
            }

            then("the shared document is converted and indexed exactly once, not once per linked zaak") {
                verify(exactly = 1) {
                    ctx.documentZoekObjectConverter.convert(
                        zaakInformatieobject = any<ZaakInformatieObject>(),
                        zaak = any<Zaak>(),
                        zaakAutorisatieGegevens = any(),
                        reindexCache = any()
                    )
                    ctx.solrClient.addBeans(listOf(documentZoekObject))
                }
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=DOCUMENT, outcome=SUCCESS, reindexedCount=1, skippedCount=0, solrDocumentCount=0, totalCount=1]"
            }
        }
    }

    given("reindexAll() combining ZAAK and TAAK only, without DOCUMENT") {
        val ctx = setupContext()
        val zaak = createZaak()
        val openTask = mockk<Task>().apply { every { id } returns "fakeOpenTaskId" }
        val zaakZoekObject = createZaakZoekObject()
        val taakZoekObject = createTaakZoekObject()

        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        every {
            ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 1 })
        } returns Results(listOf(ZaakUuid(zaak.uuid)), 1)
        every { ctx.zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { ctx.flowableTaskService.listOpenTasksForZaak(zaak.uuid) } returns listOf(openTask)
        every { ctx.flowableTaskService.countOpenTasks() } returns 1
        every {
            ctx.zaakZoekObjectConverter.convert(
                zaak = zaak,
                zaakAutorisatieGegevens = any(),
                zaakWithRelations = any(),
                reindexCache = any()
            )
        } returns zaakZoekObject
        every {
            ctx.taakZoekObjectConverter.convert(
                id = "fakeOpenTaskId",
                zaak = zaak,
                zaakAutorisatieGegevens = any(),
                reindexCache = any()
            )
        } returns taakZoekObject

        `when`("reindexAll is called for ZAAK and TAAK") {
            ctx.indexingService.reindexAll(setOf(ZoekObjectType.ZAAK, ZoekObjectType.TAAK))

            then("the zaak and its open taak are reindexed, without ever listing its documenten") {
                verify(exactly = 1) {
                    ctx.zrcClientService.readZaak(zaak.uuid)
                    ctx.zaakZoekObjectConverter.convert(
                        zaak = zaak,
                        zaakAutorisatieGegevens = any(),
                        zaakWithRelations = any(),
                        reindexCache = any()
                    )
                    ctx.taakZoekObjectConverter.convert(
                        id = "fakeOpenTaskId",
                        zaak = zaak,
                        zaakAutorisatieGegevens = any(),
                        reindexCache = any()
                    )
                }
                verify(exactly = 0) {
                    ctx.zrcClientService.listZaakinformatieobjecten(any<Zaak>())
                }
            }
        }
    }

    given("reindexAll() combining ZAAK and TAAK where one zaak's own conversion fails") {
        val ctx = setupContext()
        val failingZaakUUID = UUID.randomUUID()
        val succeedingZaak = createZaak()
        val openTask = mockk<Task>().apply { every { id } returns "fakeOpenTaskId" }
        val zaakZoekObject = createZaakZoekObject()
        val taakZoekObject = createTaakZoekObject()

        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        every {
            ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 1 })
        } returns Results(listOf(ZaakUuid(failingZaakUUID), ZaakUuid(succeedingZaak.uuid)), 2)
        every { ctx.zrcClientService.readZaak(failingZaakUUID) } throws RuntimeException("fake read zaak failure")
        every { ctx.zrcClientService.readZaak(succeedingZaak.uuid) } returns succeedingZaak
        every { ctx.flowableTaskService.listOpenTasksForZaak(succeedingZaak.uuid) } returns listOf(openTask)
        every { ctx.flowableTaskService.countOpenTasks() } returns 1
        every {
            ctx.zaakZoekObjectConverter.convert(
                zaak = succeedingZaak,
                zaakAutorisatieGegevens = any(),
                zaakWithRelations = any(),
                reindexCache = any()
            )
        } returns zaakZoekObject
        every {
            ctx.taakZoekObjectConverter.convert(
                id = "fakeOpenTaskId",
                zaak = succeedingZaak,
                zaakAutorisatieGegevens = any(),
                reindexCache = any()
            )
        } returns taakZoekObject

        `when`("reindexAll is called for ZAAK and TAAK") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll(setOf(ZoekObjectType.ZAAK, ZoekObjectType.TAAK))
            }

            then("the failing zaak's taken are never attempted, but the other zaak and its taak are still reindexed") {
                verify(exactly = 0) {
                    ctx.flowableTaskService.listOpenTasksForZaak(failingZaakUUID)
                }
                verify(exactly = 1) {
                    ctx.taakZoekObjectConverter.convert(
                        id = "fakeOpenTaskId",
                        zaak = succeedingZaak,
                        zaakAutorisatieGegevens = any(),
                        reindexCache = any()
                    )
                }
                logRecords.any {
                    it.message == "Error during indexing [objectType=ZAAK]" &&
                        it.thrown?.cause?.message == "fake read zaak failure"
                } shouldBe true
            }
        }
    }

    given("reindexAll() combining ZAAK and TAAK where the taak's own conversion fails") {
        val ctx = setupContext()
        val zaak = createZaak()
        val openTask = mockk<Task>().apply { every { id } returns "fakeOpenTaskId" }
        val zaakZoekObject = createZaakZoekObject()

        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        every {
            ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 1 })
        } returns Results(listOf(ZaakUuid(zaak.uuid)), 1)
        every { ctx.zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { ctx.flowableTaskService.listOpenTasksForZaak(zaak.uuid) } returns listOf(openTask)
        every { ctx.flowableTaskService.countOpenTasks() } returns 1
        every {
            ctx.zaakZoekObjectConverter.convert(
                zaak = zaak,
                zaakAutorisatieGegevens = any(),
                zaakWithRelations = any(),
                reindexCache = any()
            )
        } returns zaakZoekObject
        every {
            ctx.taakZoekObjectConverter.convert(
                id = "fakeOpenTaskId",
                zaak = zaak,
                zaakAutorisatieGegevens = any(),
                reindexCache = any()
            )
        } throws
            RuntimeException("fake taak conversion failure")

        `when`("reindexAll is called for ZAAK and TAAK") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll(setOf(ZoekObjectType.ZAAK, ZoekObjectType.TAAK))
            }

            then("the zaak is still reindexed despite its taak failing to convert") {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(zaakZoekObject))
                }
                logRecords.any {
                    it.message == "Error during indexing [objectType=TAAK]" &&
                        it.thrown?.cause?.message == "fake taak conversion failure"
                } shouldBe true
            }
        }
    }

    given("reindexAll() combining ZAAK and DOCUMENT where the document's own conversion fails") {
        val ctx = setupContext()
        val zaak = createZaak()
        val documentUUID = UUID.randomUUID()
        val zaakInformatieobject = createZaakInformatieobjectForReads(
            zaak = zaak.url,
            informatieobject = URI("https://example.com/$documentUUID")
        )
        val zaakZoekObject = createZaakZoekObject()

        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        every {
            ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 1 })
        } returns Results(listOf(ZaakUuid(zaak.uuid)), 1)
        every { ctx.zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { ctx.zrcClientService.listZaakinformatieobjecten(zaak) } returns listOf(zaakInformatieobject)
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(match<EnkelvoudigInformatieobjectListParameters> { it.page == 1 })
        } returns Results(emptyList(), 0)
        every {
            ctx.zaakZoekObjectConverter.convert(
                zaak = zaak,
                zaakAutorisatieGegevens = any(),
                zaakWithRelations = any(),
                reindexCache = any()
            )
        } returns zaakZoekObject
        every {
            ctx.documentZoekObjectConverter.convert(
                zaakInformatieobject = zaakInformatieobject,
                zaak = zaak,
                zaakAutorisatieGegevens = any(),
                reindexCache = any()
            )
        } throws RuntimeException("fake document conversion failure")

        `when`("reindexAll is called for ZAAK and DOCUMENT") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll(setOf(ZoekObjectType.ZAAK, ZoekObjectType.DOCUMENT))
            }

            then("the zaak is still reindexed despite its document failing to convert") {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(zaakZoekObject))
                }
                logRecords.any {
                    it.message == "Error during indexing [objectType=DOCUMENT]" &&
                        it.thrown?.cause?.message == "fake document conversion failure"
                } shouldBe true
            }
        }
    }

    given("reindexAll() combining TAAK and DOCUMENT, without ZAAK") {
        val ctx = setupContext()
        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        every { ctx.flowableTaskService.countOpenTasks() } returns 0
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(any<EnkelvoudigInformatieobjectListParameters>())
        } returns Results(emptyList(), 0)

        `when`("reindexAll is called for TAAK and DOCUMENT, which cannot be combined without ZAAK") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll(setOf(ZoekObjectType.TAAK, ZoekObjectType.DOCUMENT))
            }

            then("TAAK and DOCUMENT are still each fully reindexed independently, and ZAAK is never touched") {
                verify(exactly = 0) {
                    ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>())
                }
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=TAAK, outcome=SUCCESS, reindexedCount=0, skippedCount=0, solrDocumentCount=0, totalCount=0]"
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=DOCUMENT, outcome=SUCCESS, reindexedCount=0, skippedCount=0, solrDocumentCount=0, totalCount=0]"
            }
        }
    }

    given("reindexAll() combining ZAAK and TAAK where the taak count itself cannot be determined") {
        val ctx = setupContext()
        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        every { ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>()) } returns Results(emptyList(), 0)
        every { ctx.flowableTaskService.countOpenTasks() } throws RuntimeException("fake taak count failure")

        `when`("reindexAll is called for ZAAK and TAAK") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll(setOf(ZoekObjectType.ZAAK, ZoekObjectType.TAAK))
            }

            then("ZAAK still finishes normally while TAAK is reported as aborted") {
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=ZAAK, outcome=SUCCESS, reindexedCount=0, skippedCount=0, solrDocumentCount=0, totalCount=0]"
                logRecords.map { it.message } shouldContain
                    "Reindexing aborted [objectType=TAAK, outcome=FAILURE, solrDocumentCount=0]"
            }

            then("the complete reindexing process is reported as failed, since TAAK was aborted") {
                logRecords.last().message shouldBe
                    "Complete reindexing process finished [objectTypes=[ZAAK, TAAK], outcome=FAILURE]"
            }
        }
    }

    given("reindexAll() combining ZAAK and DOCUMENT where the informatieobjecten count itself cannot be determined") {
        val ctx = setupContext()
        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        every { ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>()) } returns Results(emptyList(), 0)
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(any<EnkelvoudigInformatieobjectListParameters>())
        } throws RuntimeException("fake informatieobjecten count failure")

        `when`("reindexAll is called for ZAAK and DOCUMENT") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll(setOf(ZoekObjectType.ZAAK, ZoekObjectType.DOCUMENT))
            }

            then("ZAAK still finishes normally while DOCUMENT is reported as aborted") {
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=ZAAK, outcome=SUCCESS, reindexedCount=0, skippedCount=0, solrDocumentCount=0, totalCount=0]"
                logRecords.map { it.message } shouldContain
                    "Reindexing aborted [objectType=DOCUMENT, outcome=FAILURE, solrDocumentCount=0]"
            }
        }
    }

    given(
        "reindexAll() combining ZAAK, TAAK and DOCUMENT where the taak count cannot be determined " +
            "despite the zaak having an open taak and a linked document"
    ) {
        val ctx = setupContext()
        val zaak = createZaak()
        val documentUUID = UUID.randomUUID()
        val zaakInformatieobject = createZaakInformatieobjectForReads(
            zaak = zaak.url,
            informatieobject = URI("https://example.com/$documentUUID")
        )
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(uuid = documentUUID)
        val zaakZoekObject = createZaakZoekObject()
        val documentZoekObject = createDocumentZoekObject()

        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        every {
            ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 1 })
        } returns Results(listOf(ZaakUuid(zaak.uuid)), 1)
        every { ctx.zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { ctx.flowableTaskService.countOpenTasks() } throws RuntimeException("fake taak count failure")
        every { ctx.zrcClientService.listZaakinformatieobjecten(zaak) } returns listOf(zaakInformatieobject)
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(match<EnkelvoudigInformatieobjectListParameters> { it.page == 1 })
        } returns Results(listOf(enkelvoudigInformatieObject), 1)

        every {
            ctx.zaakZoekObjectConverter.convert(
                zaak = zaak,
                zaakAutorisatieGegevens = any(),
                zaakWithRelations = any(),
                reindexCache = any()
            )
        } returns zaakZoekObject
        every {
            ctx.documentZoekObjectConverter.convert(
                zaakInformatieobject = zaakInformatieobject,
                zaak = zaak,
                zaakAutorisatieGegevens = any(),
                reindexCache = any()
            )
        } returns documentZoekObject

        `when`("reindexAll is called with the default set of all object types") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll()
            }

            then("TAAK is left untouched - neither deleted nor repopulated - and reported as aborted") {
                verify(exactly = 0) {
                    ctx.flowableTaskService.listOpenTasksForZaak(zaak.uuid)
                    ctx.taakZoekObjectConverter.convert(any<String>(), any(), any<ReindexCache>())
                }
                logRecords.map { it.message } shouldContain
                    "Reindexing aborted [objectType=TAAK, outcome=FAILURE, solrDocumentCount=0]"
            }

            then("ZAAK and DOCUMENT still finish normally, unaffected by the TAAK count failure") {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(zaakZoekObject))
                    ctx.solrClient.addBeans(listOf(documentZoekObject))
                }
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=ZAAK, outcome=SUCCESS, reindexedCount=1, skippedCount=0, solrDocumentCount=0, totalCount=1]"
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=DOCUMENT, outcome=SUCCESS, reindexedCount=1, skippedCount=0, solrDocumentCount=0, totalCount=1]"
            }
        }
    }

    given(
        "reindexAll() combining ZAAK, TAAK and DOCUMENT where the informatieobjecten count cannot be " +
            "determined despite the zaak having an open taak and a linked document"
    ) {
        val ctx = setupContext()
        val zaak = createZaak()
        val openTask = mockk<Task>().apply { every { id } returns "fakeOpenTaskId" }
        val zaakZoekObject = createZaakZoekObject()
        val taakZoekObject = createTaakZoekObject()

        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        every {
            ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 1 })
        } returns Results(listOf(ZaakUuid(zaak.uuid)), 1)
        every { ctx.zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { ctx.flowableTaskService.listOpenTasksForZaak(zaak.uuid) } returns listOf(openTask)
        every { ctx.flowableTaskService.countOpenTasks() } returns 1
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(any<EnkelvoudigInformatieobjectListParameters>())
        } throws RuntimeException("fake informatieobjecten count failure")

        every {
            ctx.zaakZoekObjectConverter.convert(
                zaak = zaak,
                zaakAutorisatieGegevens = any(),
                zaakWithRelations = any(),
                reindexCache = any()
            )
        } returns zaakZoekObject
        every {
            ctx.taakZoekObjectConverter.convert(
                id = "fakeOpenTaskId",
                zaak = zaak,
                zaakAutorisatieGegevens = any(),
                reindexCache = any()
            )
        } returns taakZoekObject

        `when`("reindexAll is called with the default set of all object types") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll()
            }

            then(
                "DOCUMENT is left untouched - neither deleted, repopulated nor swept for orphans - " +
                    "and reported as aborted"
            ) {
                verify(exactly = 0) {
                    ctx.zrcClientService.listZaakinformatieobjecten(zaak)
                    ctx.documentZoekObjectConverter.convert(any<ZaakInformatieObject>(), any(), any())
                }
                logRecords.map { it.message } shouldContain
                    "Reindexing aborted [objectType=DOCUMENT, outcome=FAILURE, solrDocumentCount=0]"
            }

            then("ZAAK and TAAK still finish normally, unaffected by the DOCUMENT count failure") {
                verify(exactly = 1) {
                    ctx.solrClient.addBeans(listOf(zaakZoekObject))
                    ctx.solrClient.addBeans(listOf(taakZoekObject))
                }
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=ZAAK, outcome=SUCCESS, reindexedCount=1, skippedCount=0, solrDocumentCount=0, totalCount=1]"
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=TAAK, outcome=SUCCESS, reindexedCount=1, skippedCount=0, solrDocumentCount=0, totalCount=1]"
            }
        }
    }

    given("reindexAll() combining ZAAK and DOCUMENT where the orphan sweep's own page fetch fails") {
        val ctx = setupContext()
        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        every { ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>()) } returns Results(emptyList(), 0)
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(match<EnkelvoudigInformatieobjectListParameters> { it.page == 1 })
        } returns Results(emptyList(), 5) andThenThrows RuntimeException("fake sweep page failure")

        `when`("reindexAll is called for ZAAK and DOCUMENT") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll(setOf(ZoekObjectType.ZAAK, ZoekObjectType.DOCUMENT))
            }

            then("DOCUMENT still reports finished, with the sweep's page failure logged instead of propagating") {
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=5, objectType=DOCUMENT, outcome=SUCCESS, reindexedCount=0, skippedCount=0, solrDocumentCount=0, totalCount=5]"
            }
        }
    }

    given("reindexAll() combining ZAAK and DOCUMENT where one document has no linked zaak") {
        val ctx = setupContext()
        val zaak = createZaak()
        val orphanDocumentUUID = UUID.randomUUID()
        val orphanEnkelvoudigInformatieObject = createEnkelvoudigInformatieObject(uuid = orphanDocumentUUID)
        val zaakZoekObject = createZaakZoekObject()

        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        every {
            ctx.zrcClientService.listZakenUuids(match<ZaakListParameters> { it.page == 1 })
        } returns Results(listOf(ZaakUuid(zaak.uuid)), 1)
        every { ctx.zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { ctx.zrcClientService.listZaakinformatieobjecten(zaak) } returns emptyList()
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(match<EnkelvoudigInformatieobjectListParameters> { it.page == 1 })
        } returns Results(listOf(orphanEnkelvoudigInformatieObject), 1)
        every { ctx.zrcClientService.listZaakinformatieobjecten(orphanEnkelvoudigInformatieObject) } returns emptyList()

        every {
            ctx.zaakZoekObjectConverter.convert(
                zaak = zaak,
                zaakAutorisatieGegevens = any(),
                zaakWithRelations = any(),
                reindexCache = any()
            )
        } returns zaakZoekObject
        every { ctx.documentZoekObjectConverter.supports(ZoekObjectType.DOCUMENT) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true andThen false
        every { ctx.converterInstancesIterator.next() } returns ctx.documentZoekObjectConverter

        `when`("reindexAll is called for ZAAK and DOCUMENT") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll(setOf(ZoekObjectType.ZAAK, ZoekObjectType.DOCUMENT))
            }

            then("the orphan document is still found by the sweep and counted as skipped") {
                verify(exactly = 1) {
                    ctx.zrcClientService.listZaakinformatieobjecten(orphanEnkelvoudigInformatieObject)
                }
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=DOCUMENT, outcome=SUCCESS, reindexedCount=0, skippedCount=1, solrDocumentCount=0, totalCount=1]"
            }
        }
    }

    given("reindexAll() combining all object types while TAAK is already being reindexed") {
        val ctx = setupContext()
        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        every { ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>()) } returns Results(emptyList(), 0)
        every { ctx.flowableTaskService.countOpenTasks() } returns 0
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(any<EnkelvoudigInformatieobjectListParameters>())
        } returns Results(emptyList(), 0)
        ctx.indexingService.reindexAsync(ZoekObjectType.TAAK)

        `when`("reindexAll is called while TAAK is already reserved by another in-progress reindex") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll()
            }

            then(
                "ZAAK and DOCUMENT are still reindexed independently, TAAK logs that it is still in progress, " +
                    "and the complete reindexing process succeeds, since the TAAK reindex in progress reports its own outcome"
            ) {
                logRecords.map { it.message } shouldContain
                    "Reindexing not started, still in progress [objectType=TAAK]"
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=ZAAK, outcome=SUCCESS, reindexedCount=0, skippedCount=0, solrDocumentCount=0, totalCount=0]"
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=DOCUMENT, outcome=SUCCESS, reindexedCount=0, skippedCount=0, solrDocumentCount=0, totalCount=0]"
                logRecords.last().message shouldBe
                    "Complete reindexing process finished [objectTypes=[ZAAK, TAAK, DOCUMENT], outcome=SUCCESS]"

                // let the still-pending TAAK reindex launched above actually run, so it releases its
                // viewfinder entry and does not leak into any other test relying on the
                // (companion-object-shared) viewfinder
                ctx.testDispatcher.scheduler.advanceUntilIdle()
            }
        }
    }

    given("reindexAll() combining all object types while TAAK is already being reindexed and the DOCUMENT count fails") {
        val ctx = setupContext()
        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.commit(null, true, true) } returns UpdateResponse()

        every { ctx.zrcClientService.listZakenUuids(any<ZaakListParameters>()) } returns Results(emptyList(), 0)
        every { ctx.flowableTaskService.countOpenTasks() } returns 0
        every {
            ctx.drcClientService.listEnkelvoudigInformatieObjecten(any<EnkelvoudigInformatieobjectListParameters>())
        } throws RuntimeException("fake informatieobjecten count failure")
        ctx.indexingService.reindexAsync(ZoekObjectType.TAAK)

        `when`("reindexAll is called while TAAK is already reserved by another in-progress reindex") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll()
            }

            then("ZAAK is still reindexed, DOCUMENT is aborted, and the complete reindexing process is reported as failed") {
                logRecords.map { it.message } shouldContain
                    "Reindexing finished [errorCount=0, objectType=ZAAK, outcome=SUCCESS, reindexedCount=0, skippedCount=0, solrDocumentCount=0, totalCount=0]"
                logRecords.map { it.message } shouldContain
                    "Reindexing aborted [objectType=DOCUMENT, outcome=FAILURE, solrDocumentCount=0]"
                logRecords.last().message shouldBe
                    "Complete reindexing process finished [objectTypes=[ZAAK, TAAK, DOCUMENT], outcome=FAILURE]"

                // let the still-pending TAAK reindex launched above actually run, so it releases its
                // viewfinder entry and does not leak into any other test relying on the
                // (companion-object-shared) viewfinder
                ctx.testDispatcher.scheduler.advanceUntilIdle()
            }
        }
    }

    given("reindexAll() for TAAK only, where the taak count cannot be determined") {
        val ctx = setupContext()
        val emptyDocumentList = SolrDocumentList()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns emptyDocumentList
        every { ctx.solrClient.query(any()) } returns queryResponse

        every { ctx.flowableTaskService.countOpenTasks() } throws RuntimeException("fake taak count failure")

        `when`("reindexAll is called for TAAK") {
            val logRecords = captureReindexLogTexts {
                ctx.indexingService.reindexAll(setOf(ZoekObjectType.TAAK))
            }

            then("TAAK is aborted and the complete reindexing process is reported as failed") {
                logRecords.map { it.message } shouldContain
                    "Reindexing aborted [objectType=TAAK, outcome=FAILURE, solrDocumentCount=0]"
                logRecords.last().message shouldBe
                    "Complete reindexing process finished [objectTypes=[TAAK], outcome=FAILURE]"
            }
        }
    }

    given("a zaak indexed on its own, without its taken or documenten") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()

        every { ctx.zrcClientService.listZaakeigenschappen(zaakUUID) } returns emptyList()
        every { ctx.zaakZoekObjectConverter.convert(zaakUUID.toString(), any(), any()) } answers {
            secondArg<(UUID) -> ZaakAutorisatieGegevens>().invoke(zaakUUID).isZaakspecifiekGeautoriseerd
            createZaakZoekObject()
        }
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        `when`("addOrUpdateZaak is called without its taken") {
            ctx.indexingService.addOrUpdateZaak(zaakUUID, false)

            then("the zaak's geautoriseerde medewerkers are never resolved, since a zaak conversion knows them") {
                verify(exactly = 0) {
                    ctx.zrcClientService.readZaak(any<UUID>())
                    ctx.zaakspecifiekeAutorisatieService.readZaakToewijzing(any(), any(), any())
                }
            }
        }
    }

    given("a zaak whose geautoriseerde medewerkers change between two separate indexing operations") {
        val ctx = setupContext()
        val zaakUUID = UUID.randomUUID()
        val zaak = createZaak(uuid = zaakUUID)
        val openTask = mockk<Task>().apply {
            every { id } returns "fakeOpenTaskId"
            every { assignee } returns null
        }
        val observedMedewerkers = mutableListOf<String>()

        every { ctx.zrcClientService.listZaakeigenschappen(zaakUUID) } returns listOf(
            createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, waarde = "true")
        )
        every { ctx.zrcClientService.readZaak(zaakUUID) } returns zaak
        every {
            ctx.zaakspecifiekeAutorisatieService.readZaakToewijzing(zaak = zaak, isZaakspecifiekGeautoriseerd = any())
        } returnsMany listOf(
            createZaakToewijzingWithBehandelaar("fakeFirstMedewerkerId"),
            createZaakToewijzingWithBehandelaar("fakeSecondMedewerkerId")
        )
        every { ctx.taakZoekObjectConverter.convert("fakeOpenTaskId", any(), any<ReindexCache>()) } answers {
            observedMedewerkers += secondArg<(UUID) -> ZaakAutorisatieGegevens>()
                .invoke(zaakUUID)
                .geautoriseerdeMedewerkers
            createTaakZoekObject()
        }
        every { ctx.flowableTaskService.listTasksForZaak(zaakUUID) } returns listOf(openTask)
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()

        `when`("the zaak's taken are reindexed twice") {
            ctx.indexingService.addOrUpdateTakenForZaak(zaakUUID)
            ctx.indexingService.addOrUpdateTakenForZaak(zaakUUID)

            then("each operation sees the medewerkers of that moment, so a change in between lands") {
                observedMedewerkers shouldBe listOf("fakeFirstMedewerkerId", "fakeSecondMedewerkerId")
            }

            then("the memoization does not outlive a single operation") {
                verify(exactly = 2) {
                    ctx.zrcClientService.listZaakeigenschappen(zaakUUID)
                    ctx.zrcClientService.readZaak(zaakUUID)
                    ctx.zaakspecifiekeAutorisatieService.readZaakToewijzing(any(), any(), any())
                }
            }
        }
    }
})

private val DURATION_FIELD = Regex("durationMs=\\d+, ")

/**
 * The reindex records without their `durationMs` field, whose value differs on every run.
 */
private fun captureReindexLogTexts(block: () -> Unit) =
    captureLogTexts(IndexingService::class, ReindexSupportService::class, ZaakGedrevenReindexService::class, block = block)
        .map { CapturedLogText(it.message.replace(DURATION_FIELD, ""), it.thrown) }
