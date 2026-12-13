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
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.zac.admin.ZaaktypeConfigurationBeheerService
import nl.info.zac.event.EventingService
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent
import nl.info.zac.websocket.event.FixedScreenEventResourceId
import nl.info.zac.websocket.event.ScreenEvent
import nl.info.zac.websocket.event.ScreenEventType
import java.net.URI

class ZaaktypeChangeEventHandlerTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val zaaktypeConfigurationBeheerService = mockk<ZaaktypeConfigurationBeheerService>()
    val eventingService = mockk<EventingService>()
    val ztcClientService = mockk<ZtcClientService>()
    val zaaktypeChangeEventHandler = ZaaktypeChangeEventHandler(
        zaaktypeConfigurationBeheerService,
        eventingService,
        ztcClientService
    )
    val zaaktypeUrl = URI("https://example.com/catalogi/api/v1/zaaktypen/fakeZaaktypeUuid")

    given("A change event that creates a zaaktype") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAAKTYPEN,
            resource = Resource.ZAAKTYPE,
            action = Action.CREATE,
            resourceUrl = zaaktypeUrl
        )
        every { zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktypeUrl) } just Runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("it is handled") {
            zaaktypeChangeEventHandler.handle(changeEvent)

            then(
                """
                the zaaktype configuration is updated first, and then the screens that show zaaktype configurations
                are told to read them again
                """
            ) {
                verifyOrder {
                    zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktypeUrl)
                    eventingService.send(
                        ScreenEventType.ZAAKTYPE_CONFIGURATIES.updated(FixedScreenEventResourceId.ZAAKTYPE_CONFIGURATIES)
                    )
                }
            }
        }
    }

    given("A change event that updates a zaaktype") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAAKTYPEN,
            resource = Resource.ZAAKTYPE,
            action = Action.UPDATE,
            resourceUrl = zaaktypeUrl
        )
        every { zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktypeUrl) } just Runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("it is handled twice") {
            zaaktypeChangeEventHandler.handle(changeEvent)
            zaaktypeChangeEventHandler.handle(changeEvent)

            then("the zaaktype configuration is brought in line with the zaaktype, which is the same twice") {
                verify(exactly = 2) {
                    zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktypeUrl)
                    eventingService.send(any<ScreenEvent>())
                }
            }
        }
    }

    given("A change event that updates a zaaktype that cannot be read") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAAKTYPEN,
            resource = Resource.ZAAKTYPE,
            action = Action.UPDATE,
            resourceUrl = zaaktypeUrl
        )
        every {
            zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktypeUrl)
        } throws ServiceUnavailableException("fakeOpenZaakUnavailable")

        `when`("it is handled") {
            val exception = shouldThrow<ServiceUnavailableException> { zaaktypeChangeEventHandler.handle(changeEvent) }

            then("the failure reaches the caller and no screen event is sent") {
                exception.message shouldBe "fakeOpenZaakUnavailable"
                verify(exactly = 0) { eventingService.send(any<ScreenEvent>()) }
            }
        }
    }

    given("A change event that deletes a zaaktype") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAAKTYPEN,
            resource = Resource.ZAAKTYPE,
            action = Action.DELETE,
            resourceUrl = zaaktypeUrl
        )

        `when`("it is checked whether the handler applies") {
            val isApplying = zaaktypeChangeEventHandler.appliesTo(changeEvent)

            then("it does not apply, because there is no zaaktype left to configure") {
                isApplying shouldBe false
            }
        }
    }

    given("A change event that updates a zaaktype that was deleted before it is handled") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAAKTYPEN,
            resource = Resource.ZAAKTYPE,
            action = Action.UPDATE,
            resourceUrl = zaaktypeUrl
        )
        every {
            zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktypeUrl)
        } throws NotFoundException("fakeNotFound")
        every { ztcClientService.readZaaktype(zaaktypeUrl) } throws NotFoundException("fakeZaaktypeNotFound")

        `when`("it is handled") {
            zaaktypeChangeEventHandler.handle(changeEvent)

            then("it succeeds without a screen event, because a retry cannot help") {
                verify(exactly = 0) { eventingService.send(any<ScreenEvent>()) }
            }
        }
    }

    given("A change event that updates a zaaktype that exists, while a resultaattype of it is not found") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAAKTYPEN,
            resource = Resource.ZAAKTYPE,
            action = Action.UPDATE,
            resourceUrl = zaaktypeUrl
        )
        every {
            zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktypeUrl)
        } throws NotFoundException("fakeResultaattypeNotFound")
        every { ztcClientService.readZaaktype(zaaktypeUrl) } returns createZaakType()

        `when`("it is handled") {
            val exception = shouldThrow<NotFoundException> { zaaktypeChangeEventHandler.handle(changeEvent) }

            then("it fails, so that it is retried, and no screen event is sent") {
                exception.message shouldBe "fakeResultaattypeNotFound"
                verify(exactly = 0) { eventingService.send(any<ScreenEvent>()) }
            }
        }
    }
})
