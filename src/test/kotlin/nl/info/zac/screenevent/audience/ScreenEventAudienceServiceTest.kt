/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.audience

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import jakarta.ws.rs.ProcessingException
import jakarta.ws.rs.WebApplicationException
import jakarta.ws.rs.core.Response
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.ScreenEventReaderKind
import nl.info.zac.policy.ScreenEventReaders
import nl.info.zac.policy.exception.OpaRuleNotConfiguredException
import nl.info.zac.search.model.ZaakAutorisatieGegevens

class ScreenEventAudienceServiceTest : BehaviorSpec({
    val policyService = mockk<PolicyService>()
    val audienceService = ScreenEventAudienceService(policyService)
    val groupMember = createLoggedInUser(
        username = "fakeGroupMemberUsername",
        groups = setOf("fakeGroup"),
        hasReadApplicationRole = true
    )
    val otherUser = createLoggedInUser(username = "fakeOtherUsername", groups = emptySet(), hasReadApplicationRole = true)
    val users = listOf(groupMember, otherUser)

    fun Set<LoggedInUser>.usernames() = map { it.username }.toSet()

    afterEach { checkUnnecessaryStub() }

    given("an event for everyone") {
        `when`("the recipients are determined") {
            then("every connected user receives it, without asking the policy") {
                audienceService.recipients(ScreenEventAudience.Everyone, users).usernames() shouldBe
                    setOf("fakeGroupMemberUsername", "fakeOtherUsername")
                verify(exactly = 0) { policyService.readScreenEventReaders(any(), any()) }
            }
        }
    }

    given("an event for nobody") {
        `when`("the recipients are determined") {
            then("no user receives it") {
                audienceService.recipients(ScreenEventAudience.Nobody, users) shouldBe emptySet()
            }
        }
    }

    given("an event for one user") {
        `when`("the recipients are determined") {
            then("only that user receives it") {
                audienceService.recipients(ScreenEventAudience.User("fakeOtherUsername"), users).usernames() shouldBe
                    setOf("fakeOtherUsername")
            }
        }
    }

    given("an event for the members of a group") {
        `when`("the recipients are determined") {
            then("only the members receive it") {
                audienceService.recipients(ScreenEventAudience.GroupMembers("fakeGroup"), users).usernames() shouldBe
                    setOf("fakeGroupMemberUsername")
            }
        }
    }

    given("an event for the readers of a zaak") {
        val zaakAutorisatieGegevens = ZaakAutorisatieGegevens(false) { emptyList() }
        every {
            policyService.readScreenEventReaders(
                listOf(ScreenEventReaders.OfZaak(ScreenEventReaderKind.ZAAK, "fakeZaaktype", zaakAutorisatieGegevens)),
                users
            )
        } returns setOf("fakeGroupMemberUsername")

        `when`("the recipients are determined") {
            val recipients = audienceService.recipients(
                ScreenEventAudience.ZaakReaders(ScreenEventReaderKind.ZAAK, "fakeZaaktype", zaakAutorisatieGegevens),
                users
            )

            then("the policy decides") {
                recipients.usernames() shouldBe setOf("fakeGroupMemberUsername")
            }
        }
    }

    given("an event for the readers of a document in two zaken and for the members of a group") {
        val firstZaak = ZaakAutorisatieGegevens(false) { emptyList() }
        val secondZaak = ZaakAutorisatieGegevens(true) { listOf("fakeOtherUsername") }
        val expectedReaders = listOf(
            ScreenEventReaders.OfZaak(ScreenEventReaderKind.DOCUMENT, "fakeZaaktype", firstZaak),
            ScreenEventReaders.OfZaak(ScreenEventReaderKind.DOCUMENT, "fakeOtherZaaktype", secondZaak),
            ScreenEventReaders.WithWerklijstRecht("inbox")
        )
        every { policyService.readScreenEventReaders(expectedReaders, users) } returns setOf("fakeOtherUsername")

        `when`("the recipients are determined") {
            val recipients = audienceService.recipients(
                ScreenEventAudience.AnyOf(
                    listOf(
                        ScreenEventAudience.ZaakReaders(ScreenEventReaderKind.DOCUMENT, "fakeZaaktype", firstZaak),
                        ScreenEventAudience.AnyOf(
                            listOf(
                                ScreenEventAudience.ZaakReaders(
                                    ScreenEventReaderKind.DOCUMENT,
                                    "fakeOtherZaaktype",
                                    secondZaak
                                ),
                                ScreenEventAudience.WerklijstReaders("inbox")
                            )
                        ),
                        ScreenEventAudience.GroupMembers("fakeGroup")
                    )
                ),
                users
            )

            then("the users of any part receive it") {
                recipients.usernames() shouldBe setOf("fakeGroupMemberUsername", "fakeOtherUsername")
            }

            then("the policy decides on all zaken and werklijst rights together in one call") {
                verify(exactly = 1) { policyService.readScreenEventReaders(expectedReaders, users) }
            }
        }
    }

    given("an event for everyone and a connected user without any read application role") {
        val userWithoutReadRole = createLoggedInUser(username = "fakeUserWithoutReadRole", hasReadApplicationRole = false)

        `when`("the recipients are determined") {
            val recipients = audienceService.recipients(ScreenEventAudience.Everyone, users + userWithoutReadRole)

            then("the user without a read role gets nothing, as their REST calls get nothing either") {
                recipients.usernames() shouldBe setOf("fakeGroupMemberUsername", "fakeOtherUsername")
            }
        }
    }

    given("a user who is logged in twice, once with a role that may read the zaak and once without it") {
        val zaakAutorisatieGegevens = ZaakAutorisatieGegevens(false) { emptyList() }
        val readers = listOf(ScreenEventReaders.OfZaak(ScreenEventReaderKind.ZAAK, "fakeZaaktype", zaakAutorisatieGegevens))
        val loginWithReadRole = createLoggedInUser(username = "fakeUsername", roles = setOf("fakeReadRole"))
        val loginWithoutReadRole = createLoggedInUser(username = "fakeUsername", roles = setOf("fakeOtherRole"))
        val sameLoginAgain = createLoggedInUser(username = "fakeUsername", roles = setOf("fakeReadRole"))
        every { policyService.readScreenEventReaders(readers, listOf(loginWithReadRole)) } returns setOf("fakeUsername")
        every { policyService.readScreenEventReaders(readers, listOf(loginWithoutReadRole)) } returns emptySet()

        `when`("the recipients of an event for the readers of the zaak are determined") {
            val recipients = audienceService.recipients(
                ScreenEventAudience.ZaakReaders(ScreenEventReaderKind.ZAAK, "fakeZaaktype", zaakAutorisatieGegevens),
                listOf(loginWithReadRole, loginWithoutReadRole, sameLoginAgain)
            )

            then("the policy decides on each login by its own roles, and once for logins with the same roles") {
                recipients.map { it.screenEventReaderKey() }.toSet() shouldBe setOf(loginWithReadRole.screenEventReaderKey())
                verify(exactly = 1) { policyService.readScreenEventReaders(readers, listOf(loginWithReadRole)) }
                verify(exactly = 1) { policyService.readScreenEventReaders(readers, listOf(loginWithoutReadRole)) }
            }
        }
    }

    given("an event for the readers of a zaak while OPA cannot be reached") {
        val zaakAutorisatieGegevens = ZaakAutorisatieGegevens(false) { emptyList() }
        val processingException = ProcessingException("fakeExceptionMessage")
        every { policyService.readScreenEventReaders(any(), any()) } throws processingException

        `when`("the recipients are determined") {
            val screenEventAudienceUnavailableException = shouldThrow<ScreenEventAudienceUnavailableException> {
                audienceService.recipients(
                    ScreenEventAudience.ZaakReaders(ScreenEventReaderKind.ZAAK, "fakeZaaktype", zaakAutorisatieGegevens),
                    users
                )
            }

            then("they are reported as unavailable for now, so that the delivery is tried again") {
                screenEventAudienceUnavailableException.cause shouldBe processingException
            }
        }
    }

    given("an event for the readers of a zaak while OPA has no policies") {
        val zaakAutorisatieGegevens = ZaakAutorisatieGegevens(false) { emptyList() }
        every {
            policyService.readScreenEventReaders(any(), any())
        } throws OpaRuleNotConfiguredException("fakeRulePath")

        `when`("the recipients are determined") {
            val screenEventAudienceUnavailableException = shouldThrow<ScreenEventAudienceUnavailableException> {
                audienceService.recipients(
                    ScreenEventAudience.ZaakReaders(ScreenEventReaderKind.ZAAK, "fakeZaaktype", zaakAutorisatieGegevens),
                    users
                )
            }

            then("they are reported as unavailable for now") {
                screenEventAudienceUnavailableException.cause.shouldBeInstanceOf<OpaRuleNotConfiguredException>()
            }
        }
    }

    given("an event for the readers of a zaak while OPA answers that it gets too many requests") {
        val zaakAutorisatieGegevens = ZaakAutorisatieGegevens(false) { emptyList() }
        val webApplicationException = WebApplicationException(Response.Status.TOO_MANY_REQUESTS)
        every { policyService.readScreenEventReaders(any(), any()) } throws webApplicationException

        `when`("the recipients are determined") {
            val screenEventAudienceUnavailableException = shouldThrow<ScreenEventAudienceUnavailableException> {
                audienceService.recipients(
                    ScreenEventAudience.ZaakReaders(ScreenEventReaderKind.ZAAK, "fakeZaaktype", zaakAutorisatieGegevens),
                    users
                )
            }

            then("they are reported as unavailable for now, so that the delivery is tried again") {
                screenEventAudienceUnavailableException.cause shouldBe webApplicationException
            }
        }
    }
})
