/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent

class ChangeEventHandlersTest : BehaviorSpec({
    val changeEventHandlers = ChangeEventHandlers(
        signaleringenChangeEventHandler = SignaleringenChangeEventHandler(
            signaleringService = mockk(),
            taskService = mockk(),
            eventingService = mockk(),
            notificationEchoCorrelation = mockk()
        ),
        productaanvraagChangeEventHandler = ProductaanvraagChangeEventHandler(mockk()),
        indexingChangeEventHandler = IndexingChangeEventHandler(
            indexingService = mockk(),
            taskService = mockk(),
            zrcClientService = mockk(),
            drcClientService = mockk()
        ),
        inboxDocumentChangeEventHandler = InboxDocumentChangeEventHandler(mockk()),
        detachedDocumentChangeEventHandler = DetachedDocumentChangeEventHandler(mockk()),
        flowableProcessDataChangeEventHandler = FlowableProcessDataChangeEventHandler(mockk()),
        zaaktypeChangeEventHandler = ZaaktypeChangeEventHandler(mockk(), mockk(), mockk()),
        besluittypeAndInformatieobjecttypeChangeEventHandler =
        BesluittypeAndInformatieobjecttypeChangeEventHandler(mockk(), mockk()),
        screenEventChangeEventHandler = ScreenEventChangeEventHandler(mockk(), mockk(), mockk())
    )

    given("A change event that deletes a zaak") {
        val changeEvent = createChangeEvent(channel = Channel.ZAKEN, resource = Resource.ZAAK, action = Action.DELETE)

        `when`("the handlers that apply to it are listed") {
            val handlers = changeEventHandlers.applyingTo(changeEvent)

            then("they are listed in the order in which they run") {
                handlers.map { it.name } shouldBe listOf(
                    ChangeEventHandlerName.SIGNALERINGEN,
                    ChangeEventHandlerName.INDEXING,
                    ChangeEventHandlerName.FLOWABLE_PROCESS_DATA,
                    ChangeEventHandlerName.SCREEN_EVENTS
                )
            }

            and("every handler that a handler runs after comes before it") {
                val names = handlers.map { it.name }
                handlers.forEachIndexed { index, handler ->
                    names.take(index) shouldContainAll handler.runsAfter.intersect(names.toSet())
                }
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

            then("no handler applies, because the change event changes nothing") {
                handlers.shouldBeEmpty()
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
