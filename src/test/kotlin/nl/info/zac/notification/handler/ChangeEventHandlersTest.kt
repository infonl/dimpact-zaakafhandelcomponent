/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent

class ChangeEventHandlersTest : BehaviorSpec({
    val signaleringenChangeEventHandler = mockk<SignaleringenChangeEventHandler>()
    val productaanvraagChangeEventHandler = mockk<ProductaanvraagChangeEventHandler>()
    val indexingChangeEventHandler = mockk<IndexingChangeEventHandler>()
    val inboxDocumentChangeEventHandler = mockk<InboxDocumentChangeEventHandler>()
    val detachedDocumentChangeEventHandler = mockk<DetachedDocumentChangeEventHandler>()
    val flowableProcessDataChangeEventHandler = mockk<FlowableProcessDataChangeEventHandler>()
    val zaaktypeChangeEventHandler = mockk<ZaaktypeChangeEventHandler>()
    val besluittypeAndInformatieobjecttypeChangeEventHandler =
        mockk<BesluittypeAndInformatieobjecttypeChangeEventHandler>()
    val screenEventChangeEventHandler = mockk<ScreenEventChangeEventHandler>()
    val handlersByName = mapOf(
        ChangeEventHandlerName.SIGNALERINGEN to signaleringenChangeEventHandler,
        ChangeEventHandlerName.PRODUCTAANVRAAG to productaanvraagChangeEventHandler,
        ChangeEventHandlerName.INDEXING to indexingChangeEventHandler,
        ChangeEventHandlerName.INBOX_DOCUMENTS to inboxDocumentChangeEventHandler,
        ChangeEventHandlerName.DETACHED_DOCUMENTS to detachedDocumentChangeEventHandler,
        ChangeEventHandlerName.FLOWABLE_PROCESS_DATA to flowableProcessDataChangeEventHandler,
        ChangeEventHandlerName.ZAAKTYPE to zaaktypeChangeEventHandler,
        ChangeEventHandlerName.BESLUITTYPE_AND_INFORMATIEOBJECTTYPE to
            besluittypeAndInformatieobjecttypeChangeEventHandler,
        ChangeEventHandlerName.SCREEN_EVENTS to screenEventChangeEventHandler
    )
    val changeEventHandlers = ChangeEventHandlers(
        signaleringenChangeEventHandler = signaleringenChangeEventHandler,
        productaanvraagChangeEventHandler = productaanvraagChangeEventHandler,
        indexingChangeEventHandler = indexingChangeEventHandler,
        inboxDocumentChangeEventHandler = inboxDocumentChangeEventHandler,
        detachedDocumentChangeEventHandler = detachedDocumentChangeEventHandler,
        flowableProcessDataChangeEventHandler = flowableProcessDataChangeEventHandler,
        zaaktypeChangeEventHandler = zaaktypeChangeEventHandler,
        besluittypeAndInformatieobjecttypeChangeEventHandler = besluittypeAndInformatieobjecttypeChangeEventHandler,
        screenEventChangeEventHandler = screenEventChangeEventHandler
    )

    afterEach { checkUnnecessaryStub() }

    given("A change event to which every handler applies") {
        val changeEvent = createChangeEvent(channel = Channel.ZAKEN, resource = Resource.ZAAK, action = Action.DELETE)
        handlersByName.forEach { (name, handler) ->
            every { handler.name } returns name
            every { handler.appliesTo(changeEvent) } returns true
        }

        `when`("the handlers that apply to it are listed") {
            val handlers = changeEventHandlers.applyingTo(changeEvent)

            then(
                """
                they are listed in the order in which they run: signaleringen first, which looks up the write of ZAC
                that the screen events use up last, and signaleringen and indexing before the Flowable process data,
                which runs after them
                """
            ) {
                handlers.map { it.name } shouldBe listOf(
                    ChangeEventHandlerName.SIGNALERINGEN,
                    ChangeEventHandlerName.PRODUCTAANVRAAG,
                    ChangeEventHandlerName.INDEXING,
                    ChangeEventHandlerName.INBOX_DOCUMENTS,
                    ChangeEventHandlerName.DETACHED_DOCUMENTS,
                    ChangeEventHandlerName.FLOWABLE_PROCESS_DATA,
                    ChangeEventHandlerName.ZAAKTYPE,
                    ChangeEventHandlerName.BESLUITTYPE_AND_INFORMATIEOBJECTTYPE,
                    ChangeEventHandlerName.SCREEN_EVENTS
                )
            }
        }
    }

    given("A change event to which only some handlers apply") {
        val changeEvent = createChangeEvent(channel = Channel.ZAKEN, resource = Resource.ZAAK, action = Action.DELETE)
        val applying = setOf(ChangeEventHandlerName.SCREEN_EVENTS, ChangeEventHandlerName.SIGNALERINGEN)
        handlersByName.forEach { (name, handler) ->
            every { handler.appliesTo(changeEvent) } returns (name in applying)
        }
        every { signaleringenChangeEventHandler.name } returns ChangeEventHandlerName.SIGNALERINGEN
        every { screenEventChangeEventHandler.name } returns ChangeEventHandlerName.SCREEN_EVENTS

        `when`("the handlers that apply to it are listed") {
            val handlers = changeEventHandlers.applyingTo(changeEvent)

            then("only those handlers are listed, in the order in which they run") {
                handlers.map { it.name } shouldBe listOf(
                    ChangeEventHandlerName.SIGNALERINGEN,
                    ChangeEventHandlerName.SCREEN_EVENTS
                )
            }
        }
    }

    given("A change event on the test kanaal, with which Open Notificaties checks an abonnement") {
        val changeEvent = createChangeEvent(
            channel = Channel.TEST,
            resource = Resource.INFORMATIEOBJECT,
            action = Action.DELETE
        )

        `when`("the handlers that apply to it are listed") {
            val handlers = changeEventHandlers.applyingTo(changeEvent)

            then("no handler applies and none is asked, because the change event changes nothing") {
                handlers.shouldBeEmpty()
                handlersByName.values.forEach { verify(exactly = 0) { it.appliesTo(any()) } }
            }
        }
    }

    given("The handlers") {
        handlersByName.forEach { (name, handler) -> every { handler.name } returns name }

        `when`("the handlers with some names are looked up") {
            val handlers = changeEventHandlers.named(
                listOf(ChangeEventHandlerName.SCREEN_EVENTS, ChangeEventHandlerName.INDEXING)
            )

            then("they are the handlers with those names, in the order in which they run") {
                handlers shouldBe listOf(indexingChangeEventHandler, screenEventChangeEventHandler)
            }
        }
    }

    given("The handler names") {
        `when`("each stored code is read back") {
            val names = ChangeEventHandlerName.entries.map { ChangeEventHandlerName.fromCode(it.code) }

            then("it gives the same name, so that a stored handler status keeps its handler") {
                names shouldBe ChangeEventHandlerName.entries
            }
        }
    }
})
