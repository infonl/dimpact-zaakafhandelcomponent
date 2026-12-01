/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.audience

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.ScreenEventReaderKind
import nl.info.zac.policy.ScreenEventReaders
import nl.info.zac.search.model.ZaakAutorisatieGegevens

class ScreenEventAudienceServiceTest : BehaviorSpec({
    val policyService = mockk<PolicyService>()
    val audienceService = ScreenEventAudienceService(policyService)
    val groupMember = createLoggedInUser(username = "fakeGroupMemberUsername", groups = setOf("fakeGroup"))
    val otherUser = createLoggedInUser(username = "fakeOtherUsername", groups = emptySet())
    val users = listOf(groupMember, otherUser)

    afterEach { checkUnnecessaryStub() }

    given("an event for everyone") {
        `when`("the recipients are determined") {
            then("every connected user receives it, without asking the policy") {
                audienceService.recipients(ScreenEventAudience.Everyone, users) shouldBe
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
                audienceService.recipients(ScreenEventAudience.User("fakeOtherUsername"), users) shouldBe
                    setOf("fakeOtherUsername")
            }
        }
    }

    given("an event for the members of a group") {
        `when`("the recipients are determined") {
            then("only the members receive it") {
                audienceService.recipients(ScreenEventAudience.GroupMembers("fakeGroup"), users) shouldBe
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
                recipients shouldBe setOf("fakeGroupMemberUsername")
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
                recipients shouldBe setOf("fakeGroupMemberUsername", "fakeOtherUsername")
            }

            then("the policy decides on all zaken and werklijst rights together in one call") {
                verify(exactly = 1) { policyService.readScreenEventReaders(expectedReaders, users) }
            }
        }
    }
})
