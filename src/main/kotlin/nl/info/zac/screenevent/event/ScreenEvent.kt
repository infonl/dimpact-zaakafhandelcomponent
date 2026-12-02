/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.event

import com.fasterxml.jackson.annotation.JsonIgnore
import com.fasterxml.jackson.annotation.JsonProperty
import nl.info.zac.event.AbstractEvent
import nl.info.zac.event.Opcode
import nl.info.zac.screenevent.audience.ScreenEventAudience
import org.eclipse.microprofile.openapi.annotations.media.Schema
import java.io.Serial

@Schema(requiredProperties = ["timestamp", "opcode", "objectType", "objectId"])
class ScreenEvent(
    opcode: Opcode,
    override val objectType: ScreenEventType,
    objectId: ScreenEventId
) : AbstractEvent<ScreenEventType, ScreenEventId>(opcode, objectId) {
    companion object {
        @Serial
        private const val serialVersionUID = -740125186878024703L
    }

    /**
     * The username of the user whose action caused this event, so that ZAC can mark the copy for that user as
     * [isByYou]. Holds the functionele gebruiker for changes that originate outside a user session, such as
     * notifications and cron jobs. It is not sent to clients, because it would tell every reader who works on what.
     */
    @JsonIgnore
    var actorUsername: String? = null

    /**
     * The browser tab whose REST request created this event, or `null` for an event from background work,
     * a notification or a cron job. It decides delivery on the server and is not sent to clients.
     */
    @JsonIgnore
    var originTabId: String? = null

    /**
     * Who may receive this event, when the producer already holds the facts that decide it, such as the zaak.
     * When `null`, ZAC works them out itself before it delivers the event.
     */
    @JsonIgnore
    var audience: ScreenEventAudience? = null

    /**
     * Whether the receiving user caused this event, so that a screen can tell a change it made itself in another
     * tab from one made by somebody else. Only set on the copy of the event for one recipient.
     */
    @get:JsonProperty("byYou")
    @get:Schema(name = "byYou", description = "Whether the user who receives this event caused it")
    var isByYou: Boolean? = null
        private set

    /**
     * A copy of this event for one recipient, so that the event itself stays the same for every recipient.
     */
    fun forRecipient(isByYou: Boolean) =
        ScreenEvent(opcode, objectType, objectId).also {
            it.timestamp = timestamp
            it.actorUsername = actorUsername
            it.originTabId = originTabId
            it.audience = audience
            it.isByYou = isByYou
        }
}
