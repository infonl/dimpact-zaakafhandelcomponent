/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.Runs
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import jakarta.ws.rs.NotFoundException
import jakarta.ws.rs.ServiceUnavailableException
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObject
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.model.createZaakEigenschap
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.util.ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD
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
    val drcClientService = mockk<DrcClientService>()
    val indexingChangeEventHandler = IndexingChangeEventHandler(
        indexingService,
        taskService,
        zrcClientService,
        drcClientService
    )

    val zaakUuid = UUID.randomUUID()
    val zaakUrl = URI("https://example.com/zaken/api/v1/zaken/$zaakUuid")
    val task = mockk<Task>()

    given("A change event that deletes a zaak with a taak") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            action = Action.DELETE,
            resourceUrl = zaakUrl
        )
        every { task.id } returns "fakeTaskId"
        every { taskService.listTasksForZaak(zaakUuid) } returns listOf(task)
        every { indexingService.removeZaak(zaakUuid) } just Runs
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
                    taskService.listTasksForZaak(zaakUuid)
                    indexingService.removeZaak(zaakUuid)
                    indexingService.removeTaak("fakeTaskId")
                }
            }
        }

        `when`("it is handled twice") {
            indexingChangeEventHandler.handle(changeEvent)
            indexingChangeEventHandler.handle(changeEvent)

            then("the zaak and its taak are removed both times, which leaves the same index") {
                verify(exactly = 2) {
                    indexingService.removeZaak(zaakUuid)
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
        every { taskService.listTasksForZaak(zaakUuid) } returns listOf(task)
        every { task.id } returns "fakeTaskId"
        every { indexingService.removeZaak(zaakUuid) } throws IndexingException("fakeSolrFailure")

        `when`("it is handled") {
            val indexingException = shouldThrow<IndexingException> { indexingChangeEventHandler.handle(changeEvent) }

            then("the failure reaches the caller, so that the removal is tried again while the taken can be found") {
                indexingException.message shouldBe "fakeSolrFailure"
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
        every { indexingService.refreshInformatieobjectenIndexedForZaak(zaakUuid) } just Runs

        `when`("it is handled") {
            indexingChangeEventHandler.handle(changeEvent)

            then(
                """
                the documents that the index links to the zaak are refreshed, because the deleted link cannot be read
                to find its document
                """
            ) {
                verify(exactly = 1) { indexingService.refreshInformatieobjectenIndexedForZaak(zaakUuid) }
            }
        }
    }

    given("A change event that creates a document") {
        val documentUuid = UUID.randomUUID()
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/documenten/api/v1/enkelvoudiginformatieobjecten/$documentUuid")
        )
        every { indexingService.addOrUpdateInformatieobjectOrFail(documentUuid) } just Runs

        `when`("it is handled twice") {
            indexingChangeEventHandler.handle(changeEvent)
            indexingChangeEventHandler.handle(changeEvent)

            then("the document is indexed both times, which leaves the same index") {
                verify(exactly = 2) { indexingService.addOrUpdateInformatieobjectOrFail(documentUuid) }
            }
        }
    }

    given("A change event that updates a zaak") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            action = Action.UPDATE,
            resourceUrl = zaakUrl
        )
        every { indexingService.addOrUpdateZaakOrFail(zaakUuid, true) } just Runs

        `when`("it is handled") {
            indexingChangeEventHandler.handle(changeEvent)

            then("the zaak is reindexed together with its taken") {
                verify(exactly = 1) { indexingService.addOrUpdateZaakOrFail(zaakUuid, true) }
            }
        }
    }

    given("A change event that creates a status, while the search index cannot be reached") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.STATUS,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/statussen/${UUID.randomUUID()}"),
            mainResourceUrl = zaakUrl
        )
        every {
            indexingService.addOrUpdateZaakOrFail(zaakUuid, false)
        } throws IndexingException("fakeSolrFailure")

        `when`("it is handled") {
            val indexingException = shouldThrow<IndexingException> { indexingChangeEventHandler.handle(changeEvent) }

            then("the failure reaches the caller, so that the zaak is indexed again at a later attempt") {
                indexingException.message shouldBe "fakeSolrFailure"
            }
        }
    }

    given("A change event that creates a rol on a zaakspecifiek geautoriseerde zaak") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ROL,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/rollen/${UUID.randomUUID()}"),
            mainResourceUrl = zaakUrl
        )
        every { zrcClientService.listZaakeigenschappen(zaakUuid) } returns listOf(
            createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, waarde = "true")
        )
        every { indexingService.addOrUpdateZaakOrFail(zaakUuid, false) } just Runs
        every { indexingService.addOrUpdateTakenForZaakOrFail(zaakUuid) } just Runs
        every { indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUuid) } just Runs

        `when`("it is handled") {
            indexingChangeEventHandler.handle(changeEvent)

            then("the taken and documenten are reindexed too, so their authorisation data is not stale") {
                verify(exactly = 1) {
                    indexingService.addOrUpdateZaakOrFail(zaakUuid, false)
                    indexingService.addOrUpdateTakenForZaakOrFail(zaakUuid)
                    indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUuid)
                }
            }
        }
    }

    given("A change event that creates a rol on an ordinary zaak") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ROL,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/rollen/${UUID.randomUUID()}"),
            mainResourceUrl = zaakUrl
        )
        every { zrcClientService.listZaakeigenschappen(zaakUuid) } returns emptyList()
        every { indexingService.addOrUpdateZaakOrFail(zaakUuid, false) } just Runs

        `when`("it is handled") {
            indexingChangeEventHandler.handle(changeEvent)

            then("only the zaak is reindexed") {
                verify(exactly = 1) { indexingService.addOrUpdateZaakOrFail(zaakUuid, false) }
                verify(exactly = 0) {
                    indexingService.addOrUpdateTakenForZaakOrFail(zaakUuid)
                    indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUuid)
                }
            }
        }
    }

    given("A change event that updates the ZAAK_GEAUTORISEERD zaakeigenschap") {
        val zaakeigenschapUuid = UUID.randomUUID()
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAKEIGENSCHAP,
            action = Action.UPDATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/zaken/$zaakUuid/zaakeigenschappen/$zaakeigenschapUuid"),
            mainResourceUrl = zaakUrl
        )
        every {
            zrcClientService.readZaakeigenschap(zaakUuid, zaakeigenschapUuid)
        } returns createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, uuid = zaakeigenschapUuid)
        every { indexingService.addOrUpdateZaakWithTakenOrFail(zaakUuid) } just Runs
        every { indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUuid) } just Runs

        `when`("it is handled") {
            indexingChangeEventHandler.handle(changeEvent)

            then(
                """
                the zaak and its taken are reindexed, and the documenten of the zaak are reindexed asynchronously,
                without waiting for that reindex to finish
                """
            ) {
                verify(exactly = 1) {
                    indexingService.addOrUpdateZaakWithTakenOrFail(zaakUuid)
                    indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUuid)
                }
            }
        }
    }

    given("A change event that updates another zaakeigenschap than ZAAK_GEAUTORISEERD") {
        val zaakeigenschapUuid = UUID.randomUUID()
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAKEIGENSCHAP,
            action = Action.UPDATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/zaken/$zaakUuid/zaakeigenschappen/$zaakeigenschapUuid"),
            mainResourceUrl = zaakUrl
        )
        every {
            zrcClientService.readZaakeigenschap(zaakUuid, zaakeigenschapUuid)
        } returns createZaakEigenschap(naam = "fakeOtherEigenschap", uuid = zaakeigenschapUuid)

        `when`("it is handled") {
            indexingChangeEventHandler.handle(changeEvent)

            then("neither the zaak nor its documenten are reindexed") {
                verify(exactly = 0) {
                    indexingService.addOrUpdateZaakOrFail(any(), any())
                    indexingService.addOrUpdateZaakWithTakenOrFail(any())
                    indexingService.addOrUpdateInformatieobjectenForZaakAsync(any())
                }
            }
        }
    }

    given("A change event that deletes a zaakeigenschap") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAKEIGENSCHAP,
            action = Action.DELETE,
            resourceUrl = URI("https://example.com/zaken/api/v1/zaken/$zaakUuid/zaakeigenschappen/${UUID.randomUUID()}"),
            mainResourceUrl = zaakUrl
        )
        every { indexingService.addOrUpdateZaakWithTakenOrFail(zaakUuid) } just Runs
        every { indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUuid) } just Runs

        `when`("it is handled") {
            indexingChangeEventHandler.handle(changeEvent)

            then(
                """
                the zaak and its taken are reindexed, and the documenten of the zaak are reindexed asynchronously,
                without reading the deleted zaakeigenschap
                """
            ) {
                verify(exactly = 1) {
                    indexingService.addOrUpdateZaakWithTakenOrFail(zaakUuid)
                    indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUuid)
                }
                verify(exactly = 0) { zrcClientService.readZaakeigenschap(any(), any()) }
            }
        }
    }

    given("A change event that updates a zaakeigenschap that was deleted before it is handled") {
        val zaakeigenschapUuid = UUID.randomUUID()
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAKEIGENSCHAP,
            action = Action.UPDATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/zaken/$zaakUuid/zaakeigenschappen/$zaakeigenschapUuid"),
            mainResourceUrl = zaakUrl
        )
        every { zrcClientService.readZaakeigenschap(zaakUuid, zaakeigenschapUuid) } throws NotFoundException()
        every { indexingService.addOrUpdateZaakWithTakenOrFail(zaakUuid) } just Runs
        every { indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUuid) } just Runs

        `when`("it is handled") {
            indexingChangeEventHandler.handle(changeEvent)

            then("the zaak, its taken and its documenten are reindexed, the same as for a deleted zaakeigenschap") {
                verify(exactly = 1) {
                    indexingService.addOrUpdateZaakWithTakenOrFail(zaakUuid)
                    indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUuid)
                }
            }
        }
    }

    given("A change event that updates a zaakeigenschap that cannot be read because Open Zaak does not answer") {
        val zaakeigenschapUuid = UUID.randomUUID()
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAKEIGENSCHAP,
            action = Action.UPDATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/zaken/$zaakUuid/zaakeigenschappen/$zaakeigenschapUuid"),
            mainResourceUrl = zaakUrl
        )
        every {
            zrcClientService.readZaakeigenschap(zaakUuid, zaakeigenschapUuid)
        } throws ServiceUnavailableException()
        every { indexingService.addOrUpdateZaakWithTakenOrFail(zaakUuid) } just Runs
        every { indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUuid) } just Runs

        `when`("it is handled") {
            indexingChangeEventHandler.handle(changeEvent)

            then("the zaak, its taken and its documenten are reindexed anyway, instead of skipping the reindex") {
                verify(exactly = 1) {
                    indexingService.addOrUpdateZaakWithTakenOrFail(zaakUuid)
                    indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUuid)
                }
            }
        }
    }

    given("A change event that deletes a document") {
        val documentUuid = UUID.randomUUID()
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            action = Action.DELETE,
            resourceUrl = URI("https://example.com/documenten/api/v1/enkelvoudiginformatieobjecten/$documentUuid")
        )
        every { indexingService.removeInformatieobject(documentUuid) } just Runs

        `when`("it is handled") {
            indexingChangeEventHandler.handle(changeEvent)

            then("the document is removed from the index") {
                verify(exactly = 1) { indexingService.removeInformatieobject(documentUuid) }
            }
        }
    }

    given("A change event that creates a rol on a zaak that was destroyed before it is handled") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ROL,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/rollen/${UUID.randomUUID()}"),
            mainResourceUrl = zaakUrl
        )
        every { indexingService.addOrUpdateZaakOrFail(zaakUuid, false) } throws NotFoundException("fakeNotFound")
        every { zrcClientService.readZaak(zaakUuid) } throws NotFoundException("fakeZaakNotFound")

        `when`("it is handled") {
            indexingChangeEventHandler.handle(changeEvent)

            then("it succeeds without reindexing anything else, because a retry cannot help") {
                verify(exactly = 0) { indexingService.addOrUpdateTakenForZaakOrFail(any()) }
            }
        }
    }

    given("A change event that creates a status on a zaak that exists, while a resource read for the zaak is not found") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.STATUS,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/statussen/${UUID.randomUUID()}"),
            mainResourceUrl = zaakUrl
        )
        every { indexingService.addOrUpdateZaakOrFail(zaakUuid, false) } throws NotFoundException("fakeStatustypeNotFound")
        every { zrcClientService.readZaak(zaakUuid) } returns createZaak()

        `when`("it is handled") {
            val exception = shouldThrow<NotFoundException> { indexingChangeEventHandler.handle(changeEvent) }

            then("it fails, so that it is retried, because the zaak that is indexed still exists") {
                exception.message shouldBe "fakeStatustypeNotFound"
            }
        }
    }

    given("A change event that links a document to a zaak, while that link was deleted before it is handled") {
        val zaakinformatieobjectUuid = UUID.randomUUID()
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAKINFORMATIEOBJECT,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/zaakinformatieobjecten/$zaakinformatieobjectUuid"),
            mainResourceUrl = zaakUrl
        )
        every {
            indexingService.addOrUpdateInformatieobjectByZaakinformatieobjectOrFail(zaakinformatieobjectUuid)
        } throws NotFoundException("fakeNotFound")
        every {
            zrcClientService.readZaakinformatieobject(zaakinformatieobjectUuid)
        } throws NotFoundException("fakeZaakinformatieobjectNotFound")

        `when`("it is handled") {
            indexingChangeEventHandler.handle(changeEvent)

            then("it succeeds, because a retry cannot help") {
                verify(exactly = 1) {
                    indexingService.addOrUpdateInformatieobjectByZaakinformatieobjectOrFail(zaakinformatieobjectUuid)
                }
            }
        }
    }

    given("A change event that updates a document that exists, while a resource read for the document is not found") {
        val documentUuid = UUID.randomUUID()
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            action = Action.UPDATE,
            resourceUrl = URI("https://example.com/documenten/api/v1/enkelvoudiginformatieobjecten/$documentUuid")
        )
        every {
            indexingService.addOrUpdateInformatieobjectOrFail(documentUuid)
        } throws NotFoundException("fakeInformatieobjecttypeNotFound")
        every {
            drcClientService.readEnkelvoudigInformatieobject(documentUuid)
        } returns createEnkelvoudigInformatieObject()

        `when`("it is handled") {
            val exception = shouldThrow<NotFoundException> { indexingChangeEventHandler.handle(changeEvent) }

            then("it fails, so that it is retried, because the document that is indexed still exists") {
                exception.message shouldBe "fakeInformatieobjecttypeNotFound"
            }
        }
    }

    given("A change event that updates a document that was deleted before it is handled") {
        val documentUuid = UUID.randomUUID()
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            action = Action.UPDATE,
            resourceUrl = URI("https://example.com/documenten/api/v1/enkelvoudiginformatieobjecten/$documentUuid")
        )
        every { indexingService.addOrUpdateInformatieobjectOrFail(documentUuid) } throws NotFoundException("fakeNotFound")
        every {
            drcClientService.readEnkelvoudigInformatieobject(documentUuid)
        } throws NotFoundException("fakeDocumentNotFound")

        `when`("it is handled") {
            indexingChangeEventHandler.handle(changeEvent)

            then("it succeeds, because a retry cannot help") {
                verify(exactly = 1) { drcClientService.readEnkelvoudigInformatieobject(documentUuid) }
            }
        }
    }

    given("A change event whose handling is not found, while reading the zaak to check whether it is gone fails too") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.STATUS,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/statussen/${UUID.randomUUID()}"),
            mainResourceUrl = zaakUrl
        )
        every { indexingService.addOrUpdateZaakOrFail(zaakUuid, false) } throws NotFoundException("fakeStatustypeNotFound")
        every { zrcClientService.readZaak(zaakUuid) } throws ServiceUnavailableException("fakeZrcUnavailable")

        `when`("it is handled") {
            val exception = shouldThrow<NotFoundException> { indexingChangeEventHandler.handle(changeEvent) }

            then("it fails with the not found error, which carries the failed read of the zaak as suppressed") {
                exception.message shouldBe "fakeStatustypeNotFound"
                exception.suppressed.single().message shouldBe "fakeZrcUnavailable"
            }
        }
    }
})
