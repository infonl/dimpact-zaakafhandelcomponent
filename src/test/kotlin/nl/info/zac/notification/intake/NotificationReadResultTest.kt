/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.datatest.withData
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createNotificatie
import nl.info.zac.notification.inbox.deliveryIdentity
import java.net.URI
import java.util.UUID

class NotificationReadResultTest : BehaviorSpec({
    val zaakUrl = URI("https://example.com/zaken/api/v1/zaken/${UUID.randomUUID()}")

    fun validNotification(mainResourceUrl: URI, resourceUrl: URI) =
        createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAKEIGENSCHAP,
            action = Action.UPDATE,
            mainResourceUrl = mainResourceUrl,
            resourceUrl = resourceUrl
        ).let { NotificationReadResult.Valid(it.deliveryIdentity(), it.toChangeEvent()) }

    given("a notification whose URLs end in a UUID, also the URL of a resource nested under its zaak") {
        val notification = validNotification(zaakUrl, URI("$zaakUrl/zaakeigenschappen/${UUID.randomUUID()}"))

        `when`("its URLs are checked") {
            then("none is named") {
                notification.urlsWithoutUuid().shouldBeEmpty()
            }
        }
    }

    context("a resourceUrl whose last path segment is no UUID is named, because a handler cannot find its resource") {
        withData(
            "https://example.com/zaken/api/v1/zaken/fakeNotUuid",
            "https://example.com/zaken/api/v1/zaken/${UUID.randomUUID()}/",
            "file:///etc/passwd",
            "mailto:fake@example.com",
            "https://example.com/${"\uD83D\uDE00".repeat(10)}"
        ) { resourceUrl ->
            validNotification(zaakUrl, URI(resourceUrl)).urlsWithoutUuid().map { it.name to it.code } shouldBe
                listOf("resourceUrl" to InvalidParamCode.INVALID)
        }
    }

    given("a notification whose hoofdObject and resourceUrl are the same URL without a UUID") {
        val urlWithoutUuid = URI("https://example.com/zaken/api/v1/zaken/fakeNotUuid")
        val notification = validNotification(urlWithoutUuid, urlWithoutUuid)

        `when`("its URLs are checked") {
            then("both fields are named") {
                notification.urlsWithoutUuid().map { it.name } shouldBe listOf("resourceUrl", "hoofdObject")
            }
        }
    }
})
