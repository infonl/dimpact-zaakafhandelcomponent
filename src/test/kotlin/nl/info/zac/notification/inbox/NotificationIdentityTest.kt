/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent
import nl.info.zac.notification.createNotificatie
import java.net.URI
import java.time.ZonedDateTime

class NotificationIdentityTest : BehaviorSpec({
    val zaakUrl = URI("https://example.com/zaken/api/v1/zaken/fakeZaakUuid")
    val creationDateTime = ZonedDateTime.parse("2026-12-01T10:15:30.123456+01:00")

    given("A classic notification") {
        val notification = createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            action = Action.UPDATE,
            resourceUrl = zaakUrl,
            creationDateTime = creationDateTime
        )

        `when`("the identity of a second delivery of the same body is compared with it") {
            val secondDelivery = notification.copy(creationDateTime = ZonedDateTime.parse("2026-12-01T09:15:30.123456Z"))

            then(
                "they are the same, also when the aanmaakdatum has another offset, so that the delivery is recognised"
            ) {
                secondDelivery.deliveryIdentity() shouldBe notification.deliveryIdentity()
                notification.deliveryIdentity().source shouldBe CLASSIC_NOTIFICATION_SOURCE
                notification.deliveryIdentity().form shouldBe NotificationForm.KLASSIEK
            }
        }

        `when`("the identity of a notification of another main object is compared with it") {
            val otherMainObject = notification.copy(mainResourceUrl = URI("https://example.com/zaken/api/v1/zaken/fakeOther"))

            then("they differ, because the main object is part of the identity") {
                otherMainObject.deliveryIdentity() shouldNotBe notification.deliveryIdentity()
            }
        }
    }

    given("A change event of a classic notification and one of a CloudEvent of the same change") {
        val classic = createChangeEvent(
            resource = Resource.ZAAK,
            action = Action.UPDATE,
            resourceUrl = zaakUrl,
            creationDateTime = creationDateTime
        )
        val cloudEvent = classic.copy(
            resourceUrl = URI("https://example.com/other-base/zaken/api/v1/zaken/fakeZaakUuid"),
            mainResourceUrl = URI("https://example.com/other-base/zaken/api/v1/zaken/fakeZaakUuid"),
            creationDateTime = ZonedDateTime.parse("2026-12-01T09:15:30Z")
        )

        `when`("their change keys are compared") {
            then("they are the same, because the key uses the resource id and the time cut to the second") {
                cloudEvent.changeKey() shouldBe classic.changeKey()
            }
        }

        `when`("the change key of a change one second later is compared") {
            val later = classic.copy(creationDateTime = creationDateTime.plusSeconds(1))

            then("it differs") {
                later.changeKey() shouldNotBe classic.changeKey()
            }
        }
    }
})
