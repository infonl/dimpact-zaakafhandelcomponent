/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.Runs
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import nl.info.zac.document.detacheddocument.DetachedDocumentService
import nl.info.zac.document.inboxdocument.InboxDocumentService
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent
import java.net.URI
import java.util.UUID

class InboxAndDetachedDocumentChangeEventHandlerTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val inboxDocumentService = mockk<InboxDocumentService>()
    val detachedDocumentService = mockk<DetachedDocumentService>()
    val inboxDocumentChangeEventHandler = InboxDocumentChangeEventHandler(inboxDocumentService)
    val detachedDocumentChangeEventHandler = DetachedDocumentChangeEventHandler(detachedDocumentService)
    val documentUUID = UUID.randomUUID()
    val documentUrl = URI("https://example.com/documenten/api/v1/enkelvoudiginformatieobjecten/$documentUUID")

    given("A change event that creates a document") {
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            action = Action.CREATE,
            resourceUrl = documentUrl
        )
        every { inboxDocumentService.create(documentUUID) } returns null

        `when`("it is handled twice") {
            inboxDocumentChangeEventHandler.handle(changeEvent)
            inboxDocumentChangeEventHandler.handle(changeEvent)

            then("the inbox document service gets it both times, and creates the inbox document at most once") {
                detachedDocumentChangeEventHandler.appliesTo(changeEvent) shouldBe false
                verify(exactly = 2) { inboxDocumentService.create(documentUUID) }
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
        every { inboxDocumentService.deleteIfExists(documentUUID) } just Runs
        every { detachedDocumentService.deleteIfExists(documentUUID) } just Runs

        `when`("both handlers handle it twice") {
            repeat(2) {
                inboxDocumentChangeEventHandler.handle(changeEvent)
                detachedDocumentChangeEventHandler.handle(changeEvent)
            }

            then("the inbox document and the ontkoppeld document are deleted if they exist, which is the same twice") {
                verify(exactly = 2) {
                    inboxDocumentService.deleteIfExists(documentUUID)
                    detachedDocumentService.deleteIfExists(documentUUID)
                }
            }
        }
    }

    given("A change event that links a document to a zaak") {
        val zaakinformatieobjectUUID = UUID.randomUUID()
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAKINFORMATIEOBJECT,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/zaakinformatieobjecten/$zaakinformatieobjectUUID"),
            mainResourceUrl = URI("https://example.com/zaken/api/v1/zaken/${UUID.randomUUID()}")
        )
        every { inboxDocumentService.deleteForZaakinformatieobject(zaakinformatieobjectUUID) } just Runs

        `when`("it is handled twice") {
            inboxDocumentChangeEventHandler.handle(changeEvent)
            inboxDocumentChangeEventHandler.handle(changeEvent)

            then("the document is taken out of the inbox if it is there, which is the same twice") {
                verify(exactly = 2) { inboxDocumentService.deleteForZaakinformatieobject(zaakinformatieobjectUUID) }
            }
        }
    }
})
