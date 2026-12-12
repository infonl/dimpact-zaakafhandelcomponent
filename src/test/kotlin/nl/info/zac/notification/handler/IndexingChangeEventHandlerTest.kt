/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.style.BehaviorSpec
import io.mockk.Runs
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent
import nl.info.zac.search.IndexingException
import nl.info.zac.search.IndexingService
import nl.info.zac.task.TaskService
import org.flowable.task.api.Task
import java.net.URI
import java.util.UUID

class IndexingChangeEventHandlerTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val indexingService = mockk<IndexingService>()
    val taskService = mockk<TaskService>()
    val zrcClientService = mockk<ZrcClientService>()
    val indexingChangeEventHandler = IndexingChangeEventHandler(indexingService, taskService, zrcClientService)

    val zaakUUID = UUID.randomUUID()
    val zaakUrl = URI("https://example.com/zaken/api/v1/zaken/$zaakUUID")
    val task = mockk<Task>()

    given("A change event that deletes a zaak with a taak") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            action = Action.DELETE,
            resourceUrl = zaakUrl
        )
        every { task.id } returns "fakeTaskId"
        every { taskService.listTasksForZaak(zaakUUID) } returns listOf(task)
        every { indexingService.removeZaak(zaakUUID) } just Runs
        every { indexingService.removeTaak("fakeTaskId") } just Runs

        `when`("it is handled") {
            indexingChangeEventHandler.handle(changeEvent)

            then(
                """
                the taken are listed before the zaak is removed from the index, because they can no longer be found
                once the Flowable data of the zaak is deleted, and then the zaak and its taak are removed
                """
            ) {
                verifyOrder {
                    taskService.listTasksForZaak(zaakUUID)
                    indexingService.removeZaak(zaakUUID)
                    indexingService.removeTaak("fakeTaskId")
                }
            }
        }

        `when`("it is handled twice") {
            indexingChangeEventHandler.handle(changeEvent)
            indexingChangeEventHandler.handle(changeEvent)

            then("the zaak and its taak are removed both times, which leaves the same index") {
                verify(exactly = 2) {
                    indexingService.removeZaak(zaakUUID)
                    indexingService.removeTaak("fakeTaskId")
                }
            }
        }
    }

    given("A change event that deletes a zaak, while the search index cannot be reached") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            action = Action.DELETE,
            resourceUrl = zaakUrl
        )
        every { taskService.listTasksForZaak(zaakUUID) } returns listOf(task)
        every { task.id } returns "fakeTaskId"
        every { indexingService.removeZaak(zaakUUID) } throws IndexingException("fakeSolrFailure")

        `when`("it is handled") {
            then("the failure reaches the caller, so that the removal is tried again while the taken can be found") {
                shouldThrow<IndexingException> { indexingChangeEventHandler.handle(changeEvent) }
                verify(exactly = 0) { indexingService.removeTaak(any()) }
            }
        }
    }

    given("A change event that deletes the link between a zaak and a document") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAKINFORMATIEOBJECT,
            action = Action.DELETE,
            resourceUrl = URI("https://example.com/zaken/api/v1/zaakinformatieobjecten/${UUID.randomUUID()}"),
            mainResourceUrl = zaakUrl
        )
        every { indexingService.refreshInformatieobjectenIndexedForZaak(zaakUUID) } just Runs

        `when`("it is handled") {
            indexingChangeEventHandler.handle(changeEvent)

            then(
                """
                the documents that the index links to the zaak are refreshed, because the deleted link cannot be read
                to find its document
                """
            ) {
                verify(exactly = 1) { indexingService.refreshInformatieobjectenIndexedForZaak(zaakUUID) }
            }
        }
    }

    given("A change event that creates a document") {
        val documentUUID = UUID.randomUUID()
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/documenten/api/v1/enkelvoudiginformatieobjecten/$documentUUID")
        )
        every { indexingService.addOrUpdateInformatieobject(documentUUID) } just Runs

        `when`("it is handled twice") {
            indexingChangeEventHandler.handle(changeEvent)
            indexingChangeEventHandler.handle(changeEvent)

            then("the document is indexed both times, which leaves the same index") {
                verify(exactly = 2) { indexingService.addOrUpdateInformatieobject(documentUUID) }
            }
        }
    }
})
