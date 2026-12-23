/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import jakarta.ws.rs.ProcessingException
import nl.info.client.zgw.drc.model.EnkelvoudigInformatieobjectListParameters
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObject
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.model.createZaakEigenschap
import nl.info.client.zgw.model.createZaakInformatieobjectForReads
import nl.info.client.zgw.shared.model.Results
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.model.ZaakWithEigenschappen
import nl.info.client.zgw.zrc.util.ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD
import nl.info.zac.flowable.ZaakVariabelenService.Companion.VAR_ZAAK_UUID
import nl.info.zac.flowable.task.exception.TaskNotFoundException
import nl.info.zac.search.converter.DocumentZoekObjectConverter
import nl.info.zac.search.converter.TaakZoekObjectConverter
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.search.model.createDocumentZoekObject
import nl.info.zac.search.model.createTaakZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import org.apache.solr.client.solrj.response.QueryResponse
import org.apache.solr.client.solrj.response.UpdateResponse
import org.apache.solr.common.SolrDocumentList
import org.apache.solr.common.params.CursorMarkParams
import org.flowable.task.api.Task
import java.net.URI
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue

class ReindexSupportServiceBatchTest : BehaviorSpec({
    afterEach { checkUnnecessaryStub() }

    listOf(true, false).forEach { isBatchSupported ->
        given(
            "a document without a zaak and two of one zaakspecifiek geautoriseerde zaak, " +
                if (isBatchSupported) "read in one call" else "which the Zaken API cannot return in one call"
        ) {
            val ctx = setupReindexSupportServiceTestContext()
            val zaak = createZaak()
            val zaakeigenschappen = listOf(createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, waarde = "true"))
            val zaakInformatieobject = createZaakInformatieobjectForReads(zaak = URI("https://example.com/${zaak.uuid}"))
            val linkedDocuments = List(2) { createEnkelvoudigInformatieObject(uuid = UUID.randomUUID()) }
            val documentWithoutZaak = createEnkelvoudigInformatieObject(uuid = UUID.randomUUID())
            val documentZoekObjectConverter = mockk<DocumentZoekObjectConverter>()
            val foundFlags = ConcurrentLinkedQueue<Boolean>()
            val queryResponse = mockk<QueryResponse>()
            every { queryResponse.results } returns SolrDocumentList()
            every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
            every { ctx.solrClient.query(any()) } returns queryResponse
            every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()
            every {
                ctx.drcClientService.listEnkelvoudigInformatieObjecten(any<EnkelvoudigInformatieobjectListParameters>())
            } returns Results(linkedDocuments + documentWithoutZaak, 3)
            linkedDocuments.forEach {
                every { ctx.zrcClientService.listZaakinformatieobjecten(it) } returns listOf(zaakInformatieobject)
            }
            every { ctx.zrcClientService.listZaakinformatieobjecten(documentWithoutZaak) } returns emptyList()
            if (isBatchSupported) {
                every {
                    ctx.zrcClientService.searchZakenWithEigenschappen(listOf(zaak.uuid))
                } returns listOf(ZaakWithEigenschappen(zaak, zaakeigenschappen))
            } else {
                every {
                    ctx.zrcClientService.searchZakenWithEigenschappen(any())
                } throws ProcessingException("fake Zaken API failure")
                every { ctx.zrcClientService.listZaakeigenschappen(zaak.uuid) } returns zaakeigenschappen
            }
            every { documentZoekObjectConverter.supports(ZoekObjectType.DOCUMENT) } returns true
            every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
            every { ctx.converterInstancesIterator.hasNext() } returns true
            every { ctx.converterInstancesIterator.next() } returns documentZoekObjectConverter
            every {
                documentZoekObjectConverter.convert(
                    document = any(),
                    zaakInformatieobject = zaakInformatieobject,
                    zaakAutorisatieGegevens = any(),
                    reindexCache = any()
                )
            } answers {
                foundFlags.add(thirdArg<(UUID) -> ZaakAutorisatieGegevens>().invoke(zaak.uuid).isZaakspecifiekGeautoriseerd)
                createDocumentZoekObject()
            }

            `when`("reindexAllInformatieobjecten is called") {
                val summary = ctx.reindexSupportService.reindexAllInformatieobjecten()

                then("both linked documents are indexed and the other one is skipped") {
                    summary shouldBe ReindexSummary(successCount = 2, skippedCount = 1, totalCount = 3)
                }

                and("both are marked as belonging to a zaakspecifiek geautoriseerde zaak") {
                    foundFlags.toList() shouldBe listOf(true, true)
                }

                and("the eigenschappen of the zaak are read separately only when the one call failed") {
                    verify(exactly = if (isBatchSupported) 0 else 1) { ctx.zrcClientService.listZaakeigenschappen(any()) }
                }
            }
        }
    }

    given("a page of open taken, of which one cannot be read") {
        val ctx = setupReindexSupportServiceTestContext()
        val zaak = createZaak()
        val taskInfo = mockk<Task> {
            every { processVariables } returns mapOf(VAR_ZAAK_UUID to zaak.uuid)
            every { taskLocalVariables } returns emptyMap()
            every { scopeType } returns null
        }
        val tasks = listOf("fakeTaskId", "fakeUnreadableTaskId").map { taskId -> mockk<Task> { every { id } returns taskId } }
        val taakZoekObjectConverter = mockk<TaakZoekObjectConverter>()
        val queryResponse = mockk<QueryResponse>()
        every { queryResponse.results } returns SolrDocumentList()
        every { queryResponse.nextCursorMark } returns CursorMarkParams.CURSOR_MARK_START
        every { ctx.solrClient.query(any()) } returns queryResponse
        every { ctx.solrClient.addBeans(any<Collection<*>>()) } returns UpdateResponse()
        every { ctx.flowableTaskService.countOpenTasks() } returns 2
        every { ctx.flowableTaskService.listOpenTasks(
                taakSortering = any(),
                sorteerRichting = any(),
                firstResult = any(),
                maxResults = any()
            ) } returns tasks
        every { ctx.flowableTaskService.readTask("fakeTaskId") } returns taskInfo
        every { ctx.flowableTaskService.readTask("fakeUnreadableTaskId") } throws TaskNotFoundException("fake message")
        every {
            ctx.zrcClientService.searchZakenWithEigenschappen(listOf(zaak.uuid))
        } returns listOf(ZaakWithEigenschappen(zaak, emptyList()))
        every { taakZoekObjectConverter.supports(ZoekObjectType.TAAK) } returns true
        every { ctx.converterInstances.iterator() } returns ctx.converterInstancesIterator
        every { ctx.converterInstancesIterator.hasNext() } returns true
        every { ctx.converterInstancesIterator.next() } returns taakZoekObjectConverter
        every { taakZoekObjectConverter.convert(taskInfo, any(), any()) } answers {
            thirdArg<ReindexCache>().readZaak(zaak.uuid) { error("the zaak is read again") } shouldBe zaak
            createTaakZoekObject()
        }

        `when`("reindexAllTaken is called") {
            val summary = ctx.reindexSupportService.reindexAllTaken()

            then("the other taak is indexed, with the zaak that was read in one call for the page") {
                summary shouldBe ReindexSummary(successCount = 1, skippedCount = 0, totalCount = 2)
            }
        }
    }

    given("101 documents, of which the first 100 cannot be read in one call") {
        val ctx = setupReindexSupportServiceTestContext()
        val documents = List(101) { createEnkelvoudigInformatieObject(uuid = UUID.randomUUID()) }
        val documentUUIDs = documents.map { it.url.extractUuid() }
        val reindexCache = ReindexCache()
        every {
            ctx.drcClientService.searchEnkelvoudigInformatieObjecten(documentUUIDs.take(100))
        } throws ProcessingException("fake Documenten API failure")
        every {
            ctx.drcClientService.searchEnkelvoudigInformatieObjecten(documentUUIDs.takeLast(1))
        } returns documents.takeLast(1)

        `when`("they are read into the cache") {
            ctx.reindexSupportService.readDocumentsIntoCache(documentUUIDs, reindexCache)

            then("the last one comes from the cache, and the others are still read on their own") {
                reindexCache.readDocument(documentUUIDs.last()) { error("read again") } shouldBe documents.last()
                reindexCache.readDocument(documentUUIDs.first()) { documents.first() } shouldBe documents.first()
            }
        }
    }
})
