/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import java.net.URI

class ChangeEventTest : BehaviorSpec({
    given("A classic notification of a new status of a zaak") {
        val zaakUrl = URI("https://example.com/zaken/api/v1/zaken/fakeZaakUuid")
        val statusUrl = URI("https://example.com/zaken/api/v1/statussen/fakeStatusUuid")
        val notification = createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.STATUS,
            action = Action.CREATE,
            resourceUrl = statusUrl,
            mainResourceUrl = zaakUrl,
            properties = mutableMapOf("bronorganisatie" to "fakeBronorganisatie")
        )

        `when`("it is turned into a change event") {
            val changeEvent = notification.toChangeEvent()

            then("the change event has the fields of the notification") {
                changeEvent shouldBe ChangeEvent(
                    channel = Channel.ZAKEN,
                    mainResourceUrl = zaakUrl,
                    resource = Resource.STATUS,
                    resourceUrl = statusUrl,
                    action = Action.CREATE,
                    creationDateTime = notification.creationDateTime,
                    properties = mapOf("bronorganisatie" to "fakeBronorganisatie")
                )
            }

            and("the new status is an update of the zaak") {
                changeEvent.mainResourceInfo() shouldBe ResourceInfo(Resource.ZAAK, zaakUrl, Action.UPDATE)
                changeEvent.resourceInfo() shouldBe ResourceInfo(Resource.STATUS, statusUrl, Action.CREATE)
            }
        }
    }

    given("A classic notification without kenmerken of a new zaak") {
        val zaakUrl = URI("https://example.com/zaken/api/v1/zaken/fakeZaakUuid")
        val notification = createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            action = Action.CREATE,
            resourceUrl = zaakUrl
        ).apply { properties = null }

        `when`("it is turned into a change event") {
            val changeEvent = notification.toChangeEvent()

            then("the change event has no kenmerken and the creation of the zaak is its main change") {
                changeEvent.properties shouldBe emptyMap()
                changeEvent.mainResourceInfo() shouldBe ResourceInfo(Resource.ZAAK, zaakUrl, Action.CREATE)
            }
        }
    }
})
