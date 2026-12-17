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
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent
import nl.info.zac.productaanvraag.ProductaanvraagService
import java.net.URI
import java.util.UUID

class ProductaanvraagChangeEventHandlerTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val productaanvraagService = mockk<ProductaanvraagService>()
    val productaanvraagChangeEventHandler = ProductaanvraagChangeEventHandler(productaanvraagService)
    val objectUuid = UUID.randomUUID()

    given("A change event that creates an object with an objecttype") {
        val changeEvent = createChangeEvent(
            channel = Channel.OBJECTEN,
            resource = Resource.OBJECT,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/objects/api/v2/objects/$objectUuid"),
            properties = mapOf("objectType" to "https://example.com/objecttypes/fakeObjecttypeUuid")
        )
        every { productaanvraagService.handleProductaanvraag(objectUuid) } just Runs

        `when`("it is handled twice") {
            productaanvraagChangeEventHandler.handle(changeEvent)
            productaanvraagChangeEventHandler.handle(changeEvent)

            then("the productaanvraag service gets the object both times, and its claim decides whether a zaak is created") {
                productaanvraagChangeEventHandler.appliesTo(changeEvent) shouldBe true
                verify(exactly = 2) { productaanvraagService.handleProductaanvraag(objectUuid) }
            }
        }
    }

    given("A change event that creates an object without an objecttype") {
        val changeEvent = createChangeEvent(
            channel = Channel.OBJECTEN,
            resource = Resource.OBJECT,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/objects/api/v2/objects/$objectUuid")
        )

        `when`("it is checked whether the handler applies") {
            then("it does not apply, because only an object with an objecttype can be a productaanvraag") {
                productaanvraagChangeEventHandler.appliesTo(changeEvent) shouldBe false
            }
        }
    }
})
