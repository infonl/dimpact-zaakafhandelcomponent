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
import jakarta.ws.rs.NotFoundException
import jakarta.ws.rs.ProcessingException
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObject
import nl.info.zac.document.inboxdocument.InboxDocumentService
import nl.info.zac.log.LogCapture
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent
import java.net.URI
import java.util.UUID
import java.util.logging.Level

class InboxDocumentChangeEventHandlerTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val inboxDocumentService = mockk<InboxDocumentService>()
    val drcClientService = mockk<DrcClientService>()
    val inboxDocumentChangeEventHandler = InboxDocumentChangeEventHandler(inboxDocumentService, drcClientService)
    val documentUuid = UUID.randomUUID()
    val documentUrl = URI("https://example.com/documenten/api/v1/enkelvoudiginformatieobjecten/$documentUuid")

    given("A change event that creates a document") {
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            action = Action.CREATE,
            resourceUrl = documentUrl
        )
        every { inboxDocumentService.create(documentUuid) } returns null

        `when`("it is handled twice") {
            inboxDocumentChangeEventHandler.handle(changeEvent)
            inboxDocumentChangeEventHandler.handle(changeEvent)

            then("the inbox document service gets it both times, and creates the inbox document at most once") {
                verify(exactly = 2) { inboxDocumentService.create(documentUuid) }
            }
        }
    }

    given("A change event that deletes a document") {
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            action = Action.DELETE,
            resourceUrl = documentUrl
        )
        every { inboxDocumentService.deleteIfExists(documentUuid) } just Runs

        `when`("it is handled twice") {
            inboxDocumentChangeEventHandler.handle(changeEvent)
            inboxDocumentChangeEventHandler.handle(changeEvent)

            then("the inbox document is deleted if it exists, which is the same twice") {
                verify(exactly = 2) { inboxDocumentService.deleteIfExists(documentUuid) }
            }
        }
    }

    given("A change event that links a document to a zaak") {
        val zaakinformatieobjectUuid = UUID.randomUUID()
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAKINFORMATIEOBJECT,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/zaakinformatieobjecten/$zaakinformatieobjectUuid"),
            mainResourceUrl = URI("https://example.com/zaken/api/v1/zaken/${UUID.randomUUID()}")
        )
        every { inboxDocumentService.deleteForZaakinformatieobject(zaakinformatieobjectUuid) } just Runs

        `when`("it is handled twice") {
            inboxDocumentChangeEventHandler.handle(changeEvent)
            inboxDocumentChangeEventHandler.handle(changeEvent)

            then("the document is taken out of the inbox if it is there, which is the same twice") {
                verify(exactly = 2) { inboxDocumentService.deleteForZaakinformatieobject(zaakinformatieobjectUuid) }
            }
        }
    }

    given("A change event that deletes gebruiksrechten of a document") {
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.GEBRUIKSRECHTEN,
            action = Action.DELETE,
            resourceUrl = URI("https://example.com/documenten/api/v1/gebruiksrechten/${UUID.randomUUID()}")
        )

        `when`("it is checked whether the handler applies") {
            val isApplying = inboxDocumentChangeEventHandler.appliesTo(changeEvent)

            then("it does not apply, because only the deletion of the document itself removes its inbox document") {
                isApplying shouldBe false
            }
        }
    }

    given("A change event that creates a document that was deleted before it is handled") {
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            action = Action.CREATE,
            resourceUrl = documentUrl
        )
        every { inboxDocumentService.create(documentUuid) } throws NotFoundException("fakeNotFound")
        every { drcClientService.readEnkelvoudigInformatieobject(documentUuid) } throws NotFoundException("fakeNotFound")

        `when`("it is handled") {
            val records = LogCapture(ChangeEventHandler::class).use { logCapture ->
                inboxDocumentChangeEventHandler.handle(changeEvent)
                logCapture.records
            }

            then("it succeeds without an inbox document, because a retry cannot help, and a warning is logged") {
                with(records.single { it.message == "Resource of a notification no longer exists, handler skipped" }) {
                    level shouldBe Level.WARNING
                    fields["handler"] shouldBe ChangeEventHandlerName.INBOX_DOCUMENTS.code
                }
            }
        }
    }

    given("A change event that creates a document, while a read other than of the document gives a 404") {
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            action = Action.CREATE,
            resourceUrl = documentUrl
        )
        every { inboxDocumentService.create(documentUuid) } throws NotFoundException("fakeZaakinformatieobjectenNotFound")
        every { drcClientService.readEnkelvoudigInformatieobject(documentUuid) } returns createEnkelvoudigInformatieObject()

        `when`("it is handled") {
            val notFoundException = shouldThrow<NotFoundException> {
                inboxDocumentChangeEventHandler.handle(changeEvent)
            }

            then("the 404 reaches the caller, so that the handler is retried, because the document still exists") {
                notFoundException.message shouldBe "fakeZaakinformatieobjectenNotFound"
            }
        }
    }

    given("A change event that creates a document, while both the handling and the check whether the document exists fail") {
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            action = Action.CREATE,
            resourceUrl = documentUrl
        )
        val processingException = ProcessingException("fakeProcessingExceptionMessage")
        every { inboxDocumentService.create(documentUuid) } throws NotFoundException("fakeNotFound")
        every { drcClientService.readEnkelvoudigInformatieobject(documentUuid) } throws processingException

        `when`("it is handled") {
            val notFoundException = shouldThrow<NotFoundException> {
                inboxDocumentChangeEventHandler.handle(changeEvent)
            }

            then("the 404 reaches the caller with the failed check attached, so that the handler is retried") {
                notFoundException.message shouldBe "fakeNotFound"
                notFoundException.suppressed.toList() shouldBe listOf(processingException)
            }
        }
    }

    given("A change event that links a document to a zaak, while that link was deleted before it is handled") {
        val zaakinformatieobjectUuid = UUID.randomUUID()
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAKINFORMATIEOBJECT,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/zaakinformatieobjecten/$zaakinformatieobjectUuid")
        )
        every {
            inboxDocumentService.deleteForZaakinformatieobject(zaakinformatieobjectUuid)
        } throws NotFoundException("fakeNotFound")

        `when`("it is handled") {
            inboxDocumentChangeEventHandler.handle(changeEvent)

            then("it succeeds, because a retry cannot help") {
                verify(exactly = 1) { inboxDocumentService.deleteForZaakinformatieobject(zaakinformatieobjectUuid) }
            }
        }
    }
})
