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
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent
import java.net.URI
import java.util.UUID

class DetachedDocumentChangeEventHandlerTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val detachedDocumentService = mockk<DetachedDocumentService>()
    val detachedDocumentChangeEventHandler = DetachedDocumentChangeEventHandler(detachedDocumentService)
    val documentUuid = UUID.randomUUID()
    val documentUrl = URI("https://example.com/documenten/api/v1/enkelvoudiginformatieobjecten/$documentUuid")

    given("A change event that deletes a document") {
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            action = Action.DELETE,
            resourceUrl = documentUrl
        )
        every { detachedDocumentService.deleteIfExists(documentUuid) } just Runs

        `when`("it is handled twice") {
            detachedDocumentChangeEventHandler.handle(changeEvent)
            detachedDocumentChangeEventHandler.handle(changeEvent)

            then("the ontkoppeld document is deleted if it exists, which is the same twice") {
                verify(exactly = 2) { detachedDocumentService.deleteIfExists(documentUuid) }
            }
        }
    }

    given("A change event that creates a document") {
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            action = Action.CREATE,
            resourceUrl = documentUrl
        )

        `when`("it is checked whether the handler applies") {
            val isApplying = detachedDocumentChangeEventHandler.appliesTo(changeEvent)

            then("it does not apply, because a new document cannot be ontkoppeld yet") {
                isApplying shouldBe false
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
            val isApplying = detachedDocumentChangeEventHandler.appliesTo(changeEvent)

            then("it does not apply, because only the deletion of the document itself removes its ontkoppeld document") {
                isApplying shouldBe false
            }
        }
    }
})
