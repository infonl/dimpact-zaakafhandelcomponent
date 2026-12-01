/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.admin

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import jakarta.ws.rs.core.Response
import nl.info.zac.app.admin.model.createRestMailTemplate
import nl.info.zac.event.EventingService
import nl.info.zac.mailtemplates.MailTemplateService
import nl.info.zac.mailtemplates.exception.MailTemplateNotFoundException
import nl.info.zac.mailtemplates.model.Mail
import nl.info.zac.mailtemplates.model.MailTemplate
import nl.info.zac.mailtemplates.model.MailTemplateVariables.Companion.ZAAK_VOORTGANG_VARIABELEN
import nl.info.zac.mailtemplates.model.createMailTemplate
import nl.info.zac.policy.PolicyService
import nl.info.zac.screenevent.event.ScreenEventType

class MailtemplateBeheerRestServiceTest : BehaviorSpec({
    val mailTemplateService = mockk<MailTemplateService>()
    val policyService = mockk<PolicyService>()
    val eventingService = mockk<EventingService>(relaxed = true)
    val mailtemplateBeheerRestService = MailtemplateBeheerRestService(
        mailTemplateService,
        policyService,
        eventingService
    )

    afterEach {
        checkUnnecessaryStub()
    }

    context("Creating new mail templates via POST endpoint") {
        given("A REST mail template without ID and 'beheren' rechten") {
            val restMailTemplate = createRestMailTemplate(
                mail = Mail.ZAAK_ALGEMEEN,
                subject = "New<p>Template</p>",
            ).apply { id = null } // No ID provided for creation
            val createdMailTemplate = createMailTemplate(
                id = 123L,
                mail = Mail.ZAAK_ALGEMEEN
            )
            val mailTemplateSlot = slot<MailTemplate>()
            every { policyService.readOverigeRechten().canBeheren } returns true
            every { mailTemplateService.createMailtemplate(capture(mailTemplateSlot)) } returns createdMailTemplate

            `when`("the mail template is created via POST") {
                val response = mailtemplateBeheerRestService.createMailtemplate(restMailTemplate)

                then("the mail template service should be called with convertForCreate") {
                    verify { mailTemplateService.createMailtemplate(any()) }
                    with(mailTemplateSlot.captured) {
                        id shouldBe 0L // Should be 0 for new entities
                        mailTemplateNaam shouldBe restMailTemplate.mailTemplateNaam
                        onderwerp shouldBe "NewTemplate" // HTML tags stripped
                        body shouldBe restMailTemplate.body
                        mail shouldBe restMailTemplate.mail
                        isDefaultMailtemplate shouldBe restMailTemplate.isDefaultMailtemplate
                    }
                }

                and("it should return HTTP 201 Created with the created template") {
                    response.status shouldBe Response.Status.CREATED.statusCode
                    val createdRestTemplate = response.entity as nl.info.zac.app.admin.model.RestMailtemplate
                    createdRestTemplate.id shouldBe createdMailTemplate.id
                    createdRestTemplate.mailTemplateNaam shouldBe createdMailTemplate.mailTemplateNaam
                }
            }
        }
    }

    context("Updating existing mail templates via PUT endpoint") {
        given("A REST mail template with ID and 'beheren' rechten") {
            val templateId = 456L
            val restMailTemplate = createRestMailTemplate(
                mail = Mail.ZAAK_ALGEMEEN,
                subject = "Updated<p>Template</p>",
            )
            val updatedMailTemplate = createMailTemplate(
                id = templateId,
                mail = Mail.ZAAK_ALGEMEEN
            )
            val idSlot = slot<Long>()
            val mailTemplateSlot = slot<MailTemplate>()
            every { policyService.readOverigeRechten().canBeheren } returns true
            every {
                mailTemplateService.updateMailtemplate(capture(idSlot), capture(mailTemplateSlot))
            } returns updatedMailTemplate

            `when`("the mail template is updated via PUT") {
                val updatedRestTemplate = mailtemplateBeheerRestService.updateMailtemplate(templateId, restMailTemplate)

                then("the mail template service should be called with the correct ID and convertForUpdate") {
                    verify { mailTemplateService.updateMailtemplate(templateId, any()) }
                    idSlot.captured shouldBe templateId
                    with(mailTemplateSlot.captured) {
                        mailTemplateNaam shouldBe restMailTemplate.mailTemplateNaam
                        onderwerp shouldBe "UpdatedTemplate" // HTML tags stripped
                        body shouldBe restMailTemplate.body
                        mail shouldBe restMailTemplate.mail
                        isDefaultMailtemplate shouldBe restMailTemplate.isDefaultMailtemplate
                    }
                }

                and("it should return the updated template") {
                    updatedRestTemplate.id shouldBe updatedMailTemplate.id
                    updatedRestTemplate.mailTemplateNaam shouldBe updatedMailTemplate.mailTemplateNaam
                }
            }
        }
    }

    context("Retrieving variables for a mail template") {
        given("A mail template for ZAAK_ALGEMEEN") {
            val mail = Mail.ZAAK_ALGEMEEN

            `when`("retrieveMailVariables is called") {
                val mailTemplateVariables = mailtemplateBeheerRestService.getMailTemplateVariables(mail)

                then("it should return the associated variables") {
                    mailTemplateVariables shouldBe ZAAK_VOORTGANG_VARIABELEN
                }
            }
        }
    }

    context("Error handling for POST requests") {
        given("'beheren' rechten") {
            `when`("creating a mail template with provided ID") {
                val restMailTemplate = createRestMailTemplate(
                    mail = Mail.ZAAK_ALGEMEEN
                ).apply { id = 999L } // ID provided in POST request
                then("it should ignore the provided ID and create successfully") {
                    every { policyService.readOverigeRechten().canBeheren } returns true
                    val createdMailTemplate = createMailTemplate(id = 123L, mail = Mail.ZAAK_ALGEMEEN)
                    every { mailTemplateService.createMailtemplate(any()) } returns createdMailTemplate
                    val response = mailtemplateBeheerRestService.createMailtemplate(restMailTemplate)

                    response.status shouldBe Response.Status.CREATED.statusCode
                    // Verify that the ID was ignored (set to null before processing)
                    restMailTemplate.id shouldBe null
                }
            }
        }
    }

    context("Error handling for PUT requests") {
        given("'beheren' rechten") {
            `when`("updating a non-existent mail template") {
                then("it should propagate MailTemplateNotFoundException (404)") {
                    every { policyService.readOverigeRechten().canBeheren } returns true
                    val restMailTemplate = createRestMailTemplate()
                    every { mailTemplateService.updateMailtemplate(999L, any()) } throws MailTemplateNotFoundException(999L)

                    shouldThrow<MailTemplateNotFoundException> {
                        mailtemplateBeheerRestService.updateMailtemplate(999L, restMailTemplate)
                    }
                }
            }
        }
    }

    context("Error handling for GET requests") {
        given("'beheren' rechten") {
            `when`("reading a non-existent mail template") {
                then("it should propagate MailTemplateNotFoundException (404)") {
                    every { policyService.readOverigeRechten().canBeheren } returns true
                    every { mailTemplateService.readMailTemplate(999L) } throws MailTemplateNotFoundException(999L)
                    shouldThrow<MailTemplateNotFoundException> {
                        mailtemplateBeheerRestService.readMailtemplate(999L)
                    }
                }
            }
        }
    }

    context("Deleting a mail template") {
        given("a beheerder") {
            every { policyService.readOverigeRechten().canBeheren } returns true
            every { mailTemplateService.delete(1L) } just runs

            `when`("a mail template is deleted") {
                mailtemplateBeheerRestService.deleteMailtemplate(1L)

                then("every connection is told that the mail templates changed, so no form uses the old one") {
                    verify {
                        eventingService.sendAfterCommit(
                            match { it.objectType == ScreenEventType.MAIL_TEMPLATES && it.objectId.resource == "mail-templates" }
                        )
                    }
                }
            }
        }
    }
})
