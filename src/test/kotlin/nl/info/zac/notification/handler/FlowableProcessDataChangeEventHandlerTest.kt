/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContainAll
import io.mockk.Runs
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import nl.info.zac.flowable.ZaakProcessService
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent
import java.net.URI
import java.util.UUID

class FlowableProcessDataChangeEventHandlerTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val zaakProcessService = mockk<ZaakProcessService>()
    val flowableProcessDataChangeEventHandler = FlowableProcessDataChangeEventHandler(zaakProcessService)

    given("A change event that deletes a zaak") {
        val zaakUuid = UUID.randomUUID()
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            action = Action.DELETE,
            resourceUrl = URI("https://example.com/zaken/api/v1/zaken/$zaakUuid")
        )
        every { zaakProcessService.deleteInAllEngines(zaakUuid) } just Runs

        `when`("it is handled twice") {
            flowableProcessDataChangeEventHandler.handle(changeEvent)
            flowableProcessDataChangeEventHandler.handle(changeEvent)

            then("the process data of the zaak is deleted in all engines, which is the same twice") {
                verify(exactly = 2) { zaakProcessService.deleteInAllEngines(zaakUuid) }
            }

            and("it runs after the handlers that find the taken of the zaak through Flowable") {
                flowableProcessDataChangeEventHandler.runsAfter shouldContainAll listOf(
                    ChangeEventHandlerName.SIGNALERINGEN,
                    ChangeEventHandlerName.INDEXING
                )
            }
        }
    }
})
