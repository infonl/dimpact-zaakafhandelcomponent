/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.authentication.runAsLoggedInUser
import nl.info.zac.event.EventingService
import nl.info.zac.event.RequestOrigin
import nl.info.zac.log.LogCapture
import nl.info.zac.websocket.event.ScreenEventType
import java.net.URI
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class NotificationEchoCorrelationTest : BehaviorSpec({
    val start = Instant.parse("2026-11-29T12:00:00Z")
    val rolUuid = "6a7d5c7e-2f43-4f8e-9d0a-3c1b2e4f5a6b"
    val internalRolUrl = URI("https://openzaak.internal/zaken/api/v1/rollen/$rolUuid")
    val externalRolUrl = URI("https://openzaak.example.com/zaken/api/v1/rollen/$rolUuid")
    val eventingService = mockk<EventingService>()
    val requestOrigin = RequestOrigin().apply { tabId = "fakeTabId" }

    fun correlationAt(instant: Instant, requestOrigin: RequestOrigin = RequestOrigin()) = NotificationEchoCorrelation(
        eventingService = eventingService,
        requestOrigin = requestOrigin,
        recordedWriteStore = InMemoryRecordedWriteStore(recordLifetimeSeconds = 600)
    ).apply {
        clock = Clock.fixed(instant, ZoneOffset.UTC)
    }

    fun NotificationEchoCorrelation.at(instant: Instant) = apply { clock = Clock.fixed(instant, ZoneOffset.UTC) }

    given("a write of a rol by a user that ZAC sent to Open Zaak under its internal address") {
        val correlation = correlationAt(start)
        correlation.recordWrite(internalRolUrl, Action.UPDATE, "fakeUsername")

        `when`("the notification names the rol under its external address, with an aanmaakdatum at the write") {
            correlation.at(start.plusSeconds(3))
            val write = correlation.matchNotification(externalRolUrl, Action.UPDATE, start)

            then("the notification gets that user as actor") {
                write?.actorUsername shouldBe "fakeUsername"
            }

            and("a second notification for the same write gets no actor, because a write matches once") {
                correlation.matchNotification(externalRolUrl, Action.UPDATE, start).shouldBeNull()
            }
        }
    }

    given("a write at 0.9 seconds past the second, whose notification arrives as a CloudEvent") {
        val correlation = correlationAt(start)
        correlation.recordWrite(
            resourceUrl = internalRolUrl,
            action = Action.UPDATE,
            actorUsername = "fakeUsername",
            writtenAt = start.plusMillis(900)
        )

        `when`("the CloudEvent has its time cut to the whole second, as Open Notificaties sends it") {
            val write = correlation.matchNotification(externalRolUrl, Action.UPDATE, start)

            then("the notification still gets that user as actor") {
                write?.actorUsername shouldBe "fakeUsername"
            }
        }
    }

    given("a write of a rol by a user, that one handler looks up before another handler matches it") {
        val correlation = correlationAt(start)
        correlation.recordWrite(internalRolUrl, Action.CREATE, "fakeUsername")

        `when`("the write is looked up and then matched for the same notification") {
            correlation.at(start.plusSeconds(3))
            val foundWrite = correlation.findWrite(externalRolUrl, Action.CREATE, start)
            val matchedWrite = correlation.matchNotification(externalRolUrl, Action.CREATE, start)

            then("both get that user, because looking up a write does not use it up") {
                foundWrite?.actorUsername shouldBe "fakeUsername"
                matchedWrite?.actorUsername shouldBe "fakeUsername"
            }

            and("a later look-up finds nothing, because the match used it up") {
                correlation.findWrite(externalRolUrl, Action.CREATE, start).shouldBeNull()
            }
        }
    }

    given("a write to Open Zaak, whose clock runs 30 seconds ahead of the clock of ZAC") {
        val correlation = correlationAt(start)
        val openZaakTime = start.plusSeconds(30)
        correlation.recordWrite(
            resourceUrl = internalRolUrl,
            action = Action.UPDATE,
            actorUsername = "fakeUsername",
            writtenAt = openZaakTime
        )

        `when`("the notification arrives with an aanmaakdatum by the clock of Open Zaak") {
            correlation.at(start.plusSeconds(1))
            val write = correlation.matchNotification(internalRolUrl, Action.UPDATE, openZaakTime.plusMillis(400))

            then("the notification still gets the user as actor") {
                write?.actorUsername shouldBe "fakeUsername"
            }
        }
    }

    given("a write to Open Zaak whose time by the clock of Open Zaak is not known") {
        val correlation = correlationAt(start)
        correlation.recordWrite(
            resourceUrl = internalRolUrl,
            action = Action.UPDATE,
            actorUsername = "fakeUsername",
            writtenAt = null
        )

        `when`("the notification arrives with an aanmaakdatum at the time ZAC recorded the write") {
            val write = correlation.matchNotification(internalRolUrl, Action.UPDATE, start.plusMillis(400))

            then("it gets the user as actor, by the clock of ZAC") {
                write?.actorUsername shouldBe "fakeUsername"
            }
        }
    }

    given("a write whose notification Open Notificaties delivers minutes late") {
        val correlation = correlationAt(start)
        correlation.recordWrite(internalRolUrl, Action.UPDATE, "fakeUsername")

        `when`("the notification arrives 4 minutes later with an aanmaakdatum at the write") {
            correlation.at(start.plusSeconds(240))
            val write = correlation.matchNotification(internalRolUrl, Action.UPDATE, start.plusMillis(200))

            then("it still gets the user as actor") {
                write?.actorUsername shouldBe "fakeUsername"
            }
        }
    }

    given("a write whose notification arrives after the lifetime of the record") {
        val correlation = correlationAt(start)
        correlation.recordWrite(internalRolUrl, Action.UPDATE, "fakeUsername")

        `when`("the notification arrives 11 minutes later") {
            correlation.at(start.plusSeconds(660))
            val write = correlation.matchNotification(internalRolUrl, Action.UPDATE, start)

            then("it gets no actor") {
                write.shouldBeNull()
            }
        }
    }

    given("a write by a user and a notification about another write of the same resource 20 seconds earlier") {
        val correlation = correlationAt(start)
        correlation.recordWrite(internalRolUrl, Action.UPDATE, "fakeUsername")

        `when`("that notification arrives") {
            val write = correlation.matchNotification(internalRolUrl, Action.UPDATE, start.minusSeconds(20))

            then("it does not take the write of the user, so that the user is not named for a change of somebody else") {
                write.shouldBeNull()
            }

            and("the notification about the write of the user still gets the user as actor") {
                correlation.matchNotification(internalRolUrl, Action.UPDATE, start)?.actorUsername shouldBe "fakeUsername"
            }
        }
    }

    given("writes to the same zaak by a user and 10 seconds later by another user") {
        val correlation = correlationAt(start)
        val zaakUrl = URI("https://openzaak.internal/zaken/api/v1/zaken/${UUID.randomUUID()}")
        correlation.recordWrite(zaakUrl, Action.UPDATE, "fakeUsername")
        correlation.at(start.plusSeconds(10)).recordWrite(zaakUrl, Action.UPDATE, "fakeOtherUsername")

        `when`("their notifications arrive in the reverse order") {
            correlation.at(start.plusSeconds(30))
            val actors = listOf(
                correlation.matchNotification(zaakUrl, Action.UPDATE, start.plusSeconds(10))?.actorUsername,
                correlation.matchNotification(zaakUrl, Action.UPDATE, start)?.actorUsername
            )

            then("each gets the user of its own write") {
                actors shouldBe listOf("fakeOtherUsername", "fakeUsername")
            }
        }
    }

    given("a write with another action on the same resource") {
        val correlation = correlationAt(start)
        correlation.recordWrite(internalRolUrl, Action.UPDATE, "fakeUsername")

        `when`("a delete notification for the resource arrives") {
            val write = correlation.matchNotification(internalRolUrl, Action.DELETE, start)

            then("it gets no actor") {
                write.shouldBeNull()
            }
        }
    }

    given("a write by a user that is matched 3 seconds later") {
        val correlation = correlationAt(start)
        correlation.recordWrite(internalRolUrl, Action.UPDATE, "fakeUsername")
        correlation.at(start.plusSeconds(3))

        `when`("its notification arrives") {
            val records = LogCapture(NotificationEchoCorrelation::class).use { logCapture ->
                correlation.matchNotification(internalRolUrl, Action.UPDATE, start)
                logCapture.records
            }

            then("the match is logged with the action, the resource and the time since the write, but not with the user") {
                with(records.single()) {
                    message shouldBe "Notification matched a write"
                    fields["action"] shouldBe "UPDATE"
                    fields["resource"] shouldBe "rollen/$rolUuid"
                    fields["durationMs"] shouldBe 3_000L
                    containsAnywhere("fakeUsername") shouldBe false
                }
            }
        }
    }

    given("a write made in a REST request from a browser tab") {
        val correlation = correlationAt(start, requestOrigin)
        correlation.recordWrite(internalRolUrl, Action.UPDATE, "fakeUsername")

        `when`("its notification arrives") {
            val write = correlation.matchNotification(internalRolUrl, Action.UPDATE, start)

            then("it names the tab, so that the tab that made the change does not get its event again") {
                write?.originTabId shouldBe "fakeTabId"
            }
        }
    }

    given("a write made by background work of a user") {
        val correlation = correlationAt(start, requestOrigin)
        runAsLoggedInUser(createLoggedInUser(username = "fakeUsername")) {
            correlation.recordWrite(internalRolUrl, Action.UPDATE, "fakeUsername")
        }

        `when`("its notification arrives") {
            val write = correlation.matchNotification(internalRolUrl, Action.UPDATE, start)

            then("it names the user but no tab") {
                write?.actorUsername shouldBe "fakeUsername"
                write?.originTabId.shouldBeNull()
            }
        }
    }

    context("Sending the screen events of writes directly") {
        val zaakUuid = UUID.randomUUID()
        val zaakUrl = URI("https://openzaak.internal/zaken/api/v1/zaken/$zaakUuid")

        given("writes that send the zaak event directly") {
            clearMocks(eventingService)
            every { eventingService.sendAfterCommit(any()) } just runs
            val correlation = correlationAt(start)

            `when`("they record a write") {
                val result = correlation.sendScreenEventsDirectly(setOf(ScreenEventType.ZAAK.updated(zaakUuid))) {
                    correlation.recordWrite(zaakUrl, Action.UPDATE, "fakeUsername")
                    "fakeResult"
                }

                then("they return their result and the zaak event is sent") {
                    result shouldBe "fakeResult"
                    verify(exactly = 1) { eventingService.sendAfterCommit(ScreenEventType.ZAAK.updated(zaakUuid)) }
                }

                and("the notification of the write knows that the zaak event was sent, but not that other events were") {
                    val write = correlation.matchNotification(zaakUrl, Action.UPDATE, start).shouldNotBeNull()
                    write.isSentDirectly(ScreenEventType.ZAAK.updated(zaakUuid)) shouldBe true
                    write.isSentDirectly(ScreenEventType.ZAAK_ROLLEN.updated(zaakUuid)) shouldBe false
                }
            }
        }

        given("writes that send the zaak event directly but record no write") {
            clearMocks(eventingService)
            val correlation = correlationAt(start)

            `when`("they are made") {
                correlation.sendScreenEventsDirectly(setOf(ScreenEventType.ZAAK.updated(zaakUuid))) { }

                then("no event is sent, because nothing changed or the notification sends it") {
                    verify(exactly = 0) { eventingService.sendAfterCommit(any()) }
                }
            }
        }

        given("writes that record a write and then fail") {
            clearMocks(eventingService)
            every { eventingService.sendAfterCommit(any()) } just runs
            val correlation = correlationAt(start)

            `when`("they are made") {
                shouldThrow<IllegalStateException> {
                    correlation.sendScreenEventsDirectly(setOf(ScreenEventType.ZAAK.updated(zaakUuid))) {
                        correlation.recordWrite(zaakUrl, Action.UPDATE, "fakeUsername")
                        error("fakeMessage")
                    }
                }

                then("the zaak event is still sent, because its notification will not send it") {
                    verify(exactly = 1) { eventingService.sendAfterCommit(ScreenEventType.ZAAK.updated(zaakUuid)) }
                }
            }
        }

        given("writes that send the zaak rollen event directly, inside writes that send the zaak event directly") {
            clearMocks(eventingService)
            every { eventingService.sendAfterCommit(any()) } just runs
            val correlation = correlationAt(start)

            `when`("only the inner writes record a write") {
                correlation.sendScreenEventsDirectly(setOf(ScreenEventType.ZAAK.updated(zaakUuid))) {
                    correlation.sendScreenEventsDirectly(setOf(ScreenEventType.ZAAK_ROLLEN.updated(zaakUuid))) {
                        correlation.recordWrite(internalRolUrl, Action.CREATE, "fakeUsername")
                    }
                }

                then("both events are sent") {
                    verify(exactly = 1) {
                        eventingService.sendAfterCommit(ScreenEventType.ZAAK.updated(zaakUuid))
                        eventingService.sendAfterCommit(ScreenEventType.ZAAK_ROLLEN.updated(zaakUuid))
                    }
                }

                and("the notification of the inner write knows that both were sent") {
                    val write = correlation.matchNotification(internalRolUrl, Action.CREATE, start).shouldNotBeNull()
                    write.isSentDirectly(ScreenEventType.ZAAK.updated(zaakUuid)) shouldBe true
                    write.isSentDirectly(ScreenEventType.ZAAK_ROLLEN.updated(zaakUuid)) shouldBe true
                }
            }
        }
    }
})
