/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import nl.info.zac.notification.Action
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent
import java.net.URI
import java.time.ZonedDateTime

class ChangeKeyTest : BehaviorSpec({
    val zaakUrl = URI("https://example.com/zaken/api/v1/zaken/fakeZaakUuid")
    val creationDateTime = ZonedDateTime.parse("2026-12-01T10:15:30.123456+01:00")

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

        `when`("their change keys are computed") {
            val classicChangeKey = classic.changeKey()
            val cloudEventChangeKey = cloudEvent.changeKey()

            then("they are the same, because the key uses the resource id and the time cut to the second") {
                cloudEventChangeKey shouldBe classicChangeKey
            }
        }

        `when`("the change keys of the change and of a change one second later are computed") {
            val classicChangeKey = classic.changeKey()
            val laterChangeKey = classic.copy(creationDateTime = creationDateTime.plusSeconds(1)).changeKey()

            then("they differ") {
                laterChangeKey shouldNotBe classicChangeKey
            }
        }
    }
})
