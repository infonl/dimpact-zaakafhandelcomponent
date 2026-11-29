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
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.ScreenEventReaderKind
import nl.info.zac.search.model.ZaakAutorisatieGegevens

class ScreenEventAudienceServiceTest : BehaviorSpec({
    val policyService = mockk<PolicyService>()
    val audienceService = ScreenEventAudienceService(policyService)
    val anna = createLoggedInUser(username = "anna", groups = setOf("fakeGroup"))
    val bram = createLoggedInUser(username = "bram", groups = emptySet())
    val users = listOf(anna, bram)

    afterEach { checkUnnecessaryStub() }

    given("an event for everyone") {
        `when`("the recipients are determined") {
            then("every connected user receives it") {
                audienceService.recipients(ScreenEventAudience.Everyone, users) shouldBe setOf("anna", "bram")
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
                audienceService.recipients(ScreenEventAudience.User("bram"), users) shouldBe setOf("bram")
            }
        }
    }

    given("an event for the members of a group") {
        `when`("the recipients are determined") {
            then("only the members receive it") {
                audienceService.recipients(ScreenEventAudience.GroupMembers("fakeGroup"), users) shouldBe setOf("anna")
            }
        }
    }

    given("an event for the readers of a zaak") {
        val zaakAutorisatieGegevens = ZaakAutorisatieGegevens(false) { emptyList() }
        every {
            policyService.readScreenEventReaders(
                kind = ScreenEventReaderKind.ZAAK,
                zaaktypeOmschrijving = "fakeZaaktype",
                zaakAutorisatieGegevens = zaakAutorisatieGegevens,
                users = users
            )
        } returns setOf("anna")

        `when`("the recipients are determined") {
            val recipients = audienceService.recipients(
                ScreenEventAudience.ZaakReaders(ScreenEventReaderKind.ZAAK, "fakeZaaktype", zaakAutorisatieGegevens),
                users
            )

            then("the policy decides") {
                recipients shouldBe setOf("anna")
            }
        }
    }

    given("an event for the users of two audiences") {
        every { policyService.readScreenEventWerklijstReaders("inbox", users) } returns setOf("anna")
        every { policyService.readScreenEventWerklijstReaders("ontkoppelde_documenten_verwijderen", users) } returns
            setOf("bram")

        `when`("the recipients are determined") {
            val recipients = audienceService.recipients(
                ScreenEventAudience.AnyOf(
                    listOf(
                        ScreenEventAudience.WerklijstReaders("inbox"),
                        ScreenEventAudience.WerklijstReaders("ontkoppelde_documenten_verwijderen")
                    )
                ),
                users
            )

            then("the users of either audience receive it") {
                recipients shouldBe setOf("anna", "bram")
            }
        }
    }
})
