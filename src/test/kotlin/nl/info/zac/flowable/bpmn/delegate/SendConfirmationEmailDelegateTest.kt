/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.bpmn.delegate

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.equals.shouldBeEqual
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.verify
import nl.info.client.klant.KlantClientService
import nl.info.client.klant.createDigitalAddresses
import nl.info.client.klant.model.ContactDetails
import nl.info.client.zgw.drc.model.generated.VertrouwelijkheidaanduidingEnum
import nl.info.client.zgw.model.createNietNatuurlijkPersoonIdentificatie
import nl.info.client.zgw.model.createRolNatuurlijkPersoon
import nl.info.client.zgw.model.createRolNietNatuurlijkPersoon
import nl.info.client.zgw.model.createRolOrganisatorischeEenheid
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.shared.ZgwApiService
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.zac.admin.model.createMailTemplate
import nl.info.zac.flowable.FlowableHelper
import nl.info.zac.flowable.ZaakVariabelenService
import nl.info.zac.log.LogCapture
import nl.info.zac.log.REDACTED_VALUE
import nl.info.zac.mail.MailService
import nl.info.zac.mail.model.Bronnen
import nl.info.zac.mailtemplates.MailTemplateService
import nl.info.zac.mailtemplates.model.MailGegevens
import org.flowable.common.engine.api.delegate.Expression
import org.flowable.engine.delegate.DelegateExecution

class SendConfirmationEmailDelegateTest : BehaviorSpec({
    val delegateExecution = mockk<DelegateExecution>()
    val parentDelegateExecution = mockk<DelegateExecution>()
    val zrcClientService = mockk<ZrcClientService>()
    val klantClientService = mockk<KlantClientService>()
    val zgwApiService = mockk<ZgwApiService>()
    val mailTemplateService = mockk<MailTemplateService>()
    val mailService = mockk<MailService>()

    val zaak = createZaak()
    val fromEmail = "noreply@gemeente.nl"
    val replyToEmail = "support@gemeente.nl"
    val templateName = "Ontvangstbevestiging productaanvraag"
    val mailTemplate = createMailTemplate()
    val initiatorRole = createRolNatuurlijkPersoon()

    val fromExpression = mockk<Expression>()
    val replyToExpression = mockk<Expression>()
    val templateExpression = mockk<Expression>()

    val capturedMailGegevens = mutableListOf<MailGegevens>()

    afterEach {
        checkUnnecessaryStub()
    }

    given("a BPMN service task for sending a confirmation email after a product aanvraag") {
        mockkObject(FlowableHelper)
        val flowableHelper = mockk<FlowableHelper>()
        every { FlowableHelper.getInstance() } returns flowableHelper
        every { flowableHelper.zrcClientService } returns zrcClientService
        every { flowableHelper.klantClientService } returns klantClientService
        every { flowableHelper.mailTemplateService } returns mailTemplateService
        every { flowableHelper.mailService } returns mailService

        every { delegateExecution.parent } returns parentDelegateExecution
        every { parentDelegateExecution.getVariable(ZaakVariabelenService.VAR_ZAAK_IDENTIFICATIE) } returns zaak.identificatie
        every { zrcClientService.readZaakByID(zaak.identificatie) } returns zaak

        every { fromExpression.getValue(delegateExecution) } returns fromEmail
        every { templateExpression.getValue(delegateExecution) } returns templateName
        every { mailTemplateService.findMailtemplateByName(templateName) } returns mailTemplate

        `when`("zaak-specific contact details contain an email address") {
            capturedMailGegevens.clear()
            clearMocks(klantClientService, zgwApiService, mailService, answers = false)
            val zaakSpecificEmail = "klant-zaak@example.com"
            every { klantClientService.findZaakSpecificContactDetails(zaak.uuid) } returns ContactDetails(
                telephoneNumber = null,
                emailAddress = zaakSpecificEmail
            )
            every { mailService.sendMail(capture(capturedMailGegevens), any<Bronnen>()) } returns "mailBody"

            val records = LogCapture(SendConfirmationEmailDelegate::class).use { logCapture ->
                SendConfirmationEmailDelegate().apply {
                    from = fromExpression
                    template = templateExpression
                }.execute(delegateExecution)
                logCapture.records
            }

            then("the mail is sent to the zaak-specific contact email without consulting the initiator role") {
                capturedMailGegevens shouldHaveSize 1
                with(capturedMailGegevens.first()) {
                    to.email shouldBeEqual zaakSpecificEmail
                    from.email shouldBeEqual fromEmail
                    replyTo.shouldBeNull()
                    subject shouldBeEqual mailTemplate.onderwerp
                    body shouldBeEqual mailTemplate.body
                    isCreateDocumentFromMail shouldBe true
                    vertrouwelijkheidaanduiding shouldBe VertrouwelijkheidaanduidingEnum.OPENBAAR
                }
                verify(exactly = 0) { zgwApiService.findInitiatorRoleForZaak(any()) }
            }

            and("one record is logged with the zaak, the template, the email source and the recipient masked") {
                with(records.single()) {
                    message shouldBe "Confirmation mail recipient determined"
                    fields["zaakIdentificatie"] shouldBe zaak.identificatie
                    fields["templateName"] shouldBe templateName
                    fields["emailSource"] shouldBe "ZAAK_CONTACT_DETAILS"
                    fields["recipient"] shouldBe REDACTED_VALUE
                    containsAnywhere(zaakSpecificEmail) shouldBe false
                    containsAnywhere(fromEmail) shouldBe false
                }
            }
        }

        `when`("zaak-specific contact details have no email address and the initiator role has one") {
            capturedMailGegevens.clear()
            clearMocks(klantClientService, zgwApiService, mailService, answers = false)
            val initiatorEmail = "initiator@example.com"
            every { flowableHelper.zgwApiService } returns zgwApiService
            every { klantClientService.findZaakSpecificContactDetails(zaak.uuid) } returns ContactDetails(
                telephoneNumber = "0612345678",
                emailAddress = null
            )
            every { zgwApiService.findInitiatorRoleForZaak(zaak) } returns initiatorRole
            every {
                klantClientService.findDigitalAddressesForNaturalPerson(any())
            } returns createDigitalAddresses(email = initiatorEmail)
            every { mailService.sendMail(capture(capturedMailGegevens), any<Bronnen>()) } returns "mailBody"

            val records = LogCapture(SendConfirmationEmailDelegate::class).use { logCapture ->
                SendConfirmationEmailDelegate().apply {
                    from = fromExpression
                    template = templateExpression
                }.execute(delegateExecution)
                logCapture.records
            }

            then("the mail is sent to the initiator email") {
                capturedMailGegevens shouldHaveSize 1
                with(capturedMailGegevens.first()) {
                    to.email shouldBeEqual initiatorEmail
                    from.email shouldBeEqual fromEmail
                    replyTo.shouldBeNull()
                    isCreateDocumentFromMail shouldBe true
                }
            }

            and("one record is logged with the initiator as email source, without the initiator email") {
                with(records.single()) {
                    fields["emailSource"] shouldBe "INITIATOR"
                    containsAnywhere(initiatorEmail) shouldBe false
                }
            }
        }

        `when`("no zaak-specific contact details exist and the initiator role has an email address") {
            capturedMailGegevens.clear()
            clearMocks(klantClientService, zgwApiService, mailService, answers = false)
            val initiatorEmail = "initiator@example.com"
            every { flowableHelper.zgwApiService } returns zgwApiService
            every { klantClientService.findZaakSpecificContactDetails(zaak.uuid) } returns null
            every { zgwApiService.findInitiatorRoleForZaak(zaak) } returns initiatorRole
            every {
                klantClientService.findDigitalAddressesForNaturalPerson(any())
            } returns createDigitalAddresses(email = initiatorEmail)
            every { mailService.sendMail(capture(capturedMailGegevens), any<Bronnen>()) } returns "mailBody"

            SendConfirmationEmailDelegate().apply {
                from = fromExpression
                template = templateExpression
            }.execute(delegateExecution)

            then("the mail is sent to the initiator email") {
                capturedMailGegevens shouldHaveSize 1
                with(capturedMailGegevens.first()) {
                    to.email shouldBeEqual initiatorEmail
                    from.email shouldBeEqual fromEmail
                    isCreateDocumentFromMail shouldBe true
                }
            }
        }

        `when`("no zaak-specific contact details exist and the zaak has no initiator role") {
            capturedMailGegevens.clear()
            clearMocks(klantClientService, zgwApiService, mailService, answers = false)
            every { flowableHelper.zgwApiService } returns zgwApiService
            every { klantClientService.findZaakSpecificContactDetails(zaak.uuid) } returns null
            every { zgwApiService.findInitiatorRoleForZaak(zaak) } returns null

            val records = LogCapture(SendConfirmationEmailDelegate::class).use { logCapture ->
                SendConfirmationEmailDelegate().apply {
                    from = fromExpression
                    template = templateExpression
                }.execute(delegateExecution)
                logCapture.records
            }

            then("no mail is sent") {
                capturedMailGegevens shouldHaveSize 0
                verify(exactly = 0) { mailService.sendMail(any<MailGegevens>(), any<Bronnen>()) }
            }

            and("one record is logged without an email source and with an empty recipient") {
                with(records.single()) {
                    fields["zaakIdentificatie"] shouldBe zaak.identificatie
                    fields["emailSource"] shouldBe "NONE"
                    fields["recipient"] shouldBe null
                }
            }
        }

        `when`("no zaak-specific contact details exist and the initiator role has no email address") {
            capturedMailGegevens.clear()
            clearMocks(klantClientService, zgwApiService, answers = false)
            every { flowableHelper.zgwApiService } returns zgwApiService
            every { klantClientService.findZaakSpecificContactDetails(zaak.uuid) } returns null
            every { zgwApiService.findInitiatorRoleForZaak(zaak) } returns initiatorRole
            every { klantClientService.findDigitalAddressesForNaturalPerson(any()) } returns emptyList()

            SendConfirmationEmailDelegate().apply {
                from = fromExpression
                template = templateExpression
            }.execute(delegateExecution)

            then("no mail is sent") {
                capturedMailGegevens shouldHaveSize 0
                verify(exactly = 0) { mailService.sendMail(any<MailGegevens>(), any<Bronnen>()) }
            }
        }

        `when`(
            "no zaak-specific contact details exist and the initiator has a niet-natuurlijk persoon role with a vestiging"
        ) {
            capturedMailGegevens.clear()
            clearMocks(klantClientService, zgwApiService, mailService, answers = false)
            val initiatorEmail = "initiator@example.com"
            val vestigingsNummer = "123456789123"
            val kvkNummer = "12345678"
            val nietNatuurlijkPersoonRoleWithVestiging = createRolNietNatuurlijkPersoon(
                nietNatuurlijkPersoonIdentificatie = createNietNatuurlijkPersoonIdentificatie(
                    vestigingsnummer = vestigingsNummer,
                    kvkNummer = kvkNummer
                )
            )
            every { flowableHelper.zgwApiService } returns zgwApiService
            every { klantClientService.findZaakSpecificContactDetails(zaak.uuid) } returns null
            every { zgwApiService.findInitiatorRoleForZaak(zaak) } returns nietNatuurlijkPersoonRoleWithVestiging
            every {
                klantClientService.findDigitalAddressesForVestiging(vestigingsNummer, kvkNummer)
            } returns createDigitalAddresses(email = initiatorEmail)
            every { mailService.sendMail(capture(capturedMailGegevens), any<Bronnen>()) } returns "mailBody"

            SendConfirmationEmailDelegate().apply {
                from = fromExpression
                template = templateExpression
            }.execute(delegateExecution)

            then("the mail is sent to the vestiging email") {
                capturedMailGegevens shouldHaveSize 1
                with(capturedMailGegevens.first()) {
                    to.email shouldBeEqual initiatorEmail
                    from.email shouldBeEqual fromEmail
                    isCreateDocumentFromMail shouldBe true
                }
            }
        }

        `when`(
            "no zaak-specific contact details exist and the initiator has a niet-natuurlijk persoon role without a vestiging"
        ) {
            capturedMailGegevens.clear()
            clearMocks(klantClientService, zgwApiService, mailService, answers = false)
            val initiatorEmail = "initiator@example.com"
            val kvkNummer = "12345678"
            val nietNatuurlijkPersoonRoleWithoutVestiging = createRolNietNatuurlijkPersoon(
                nietNatuurlijkPersoonIdentificatie = createNietNatuurlijkPersoonIdentificatie(
                    vestigingsnummer = null,
                    kvkNummer = kvkNummer
                )
            )
            every { flowableHelper.zgwApiService } returns zgwApiService
            every { klantClientService.findZaakSpecificContactDetails(zaak.uuid) } returns null
            every { zgwApiService.findInitiatorRoleForZaak(zaak) } returns nietNatuurlijkPersoonRoleWithoutVestiging
            every {
                klantClientService.findDigitalAddressesForNonNaturalPerson(kvkNummer)
            } returns createDigitalAddresses(email = initiatorEmail)
            every { mailService.sendMail(capture(capturedMailGegevens), any<Bronnen>()) } returns "mailBody"

            SendConfirmationEmailDelegate().apply {
                from = fromExpression
                template = templateExpression
            }.execute(delegateExecution)

            then("the mail is sent to the niet-natuurlijk persoon email") {
                capturedMailGegevens shouldHaveSize 1
                with(capturedMailGegevens.first()) {
                    to.email shouldBeEqual initiatorEmail
                    from.email shouldBeEqual fromEmail
                    isCreateDocumentFromMail shouldBe true
                }
            }
        }

        `when`(
            "no zaak-specific contact details exist and the initiator has a niet-natuurlijk persoon role " +
                "with a vestiging but without a KVK number"
        ) {
            capturedMailGegevens.clear()
            clearMocks(klantClientService, zgwApiService, mailService, answers = false)
            val nietNatuurlijkPersoonRoleWithVestigingWithoutKvkNummer = createRolNietNatuurlijkPersoon(
                nietNatuurlijkPersoonIdentificatie = createNietNatuurlijkPersoonIdentificatie(
                    vestigingsnummer = "123456789123",
                    kvkNummer = null
                )
            )
            every { flowableHelper.zgwApiService } returns zgwApiService
            every { klantClientService.findZaakSpecificContactDetails(zaak.uuid) } returns null
            every {
                zgwApiService.findInitiatorRoleForZaak(zaak)
            } returns nietNatuurlijkPersoonRoleWithVestigingWithoutKvkNummer

            SendConfirmationEmailDelegate().apply {
                from = fromExpression
                template = templateExpression
            }.execute(delegateExecution)

            then("no digital addresses are looked up and no mail is sent") {
                verify(exactly = 0) {
                    klantClientService.findDigitalAddressesForVestiging(any(), any())
                    klantClientService.findDigitalAddressesForNonNaturalPerson(any())
                }
                capturedMailGegevens shouldHaveSize 0
                verify(exactly = 0) { mailService.sendMail(any<MailGegevens>(), any<Bronnen>()) }
            }
        }

        `when`(
            "no zaak-specific contact details exist and the initiator has a niet-natuurlijk persoon role " +
                "with a vestiging and a blank KVK number"
        ) {
            capturedMailGegevens.clear()
            clearMocks(klantClientService, zgwApiService, mailService, answers = false)
            val nietNatuurlijkPersoonRoleWithVestigingWithBlankKvkNummer = createRolNietNatuurlijkPersoon(
                nietNatuurlijkPersoonIdentificatie = createNietNatuurlijkPersoonIdentificatie(
                    vestigingsnummer = "123456789123",
                    kvkNummer = " "
                )
            )
            every { flowableHelper.zgwApiService } returns zgwApiService
            every { klantClientService.findZaakSpecificContactDetails(zaak.uuid) } returns null
            every {
                zgwApiService.findInitiatorRoleForZaak(zaak)
            } returns nietNatuurlijkPersoonRoleWithVestigingWithBlankKvkNummer

            SendConfirmationEmailDelegate().apply {
                from = fromExpression
                template = templateExpression
            }.execute(delegateExecution)

            then("no digital addresses are looked up and no mail is sent") {
                verify(exactly = 0) {
                    klantClientService.findDigitalAddressesForVestiging(any(), any())
                    klantClientService.findDigitalAddressesForNonNaturalPerson(any())
                }
                capturedMailGegevens shouldHaveSize 0
                verify(exactly = 0) { mailService.sendMail(any<MailGegevens>(), any<Bronnen>()) }
            }
        }

        `when`(
            "no zaak-specific contact details exist and the initiator has a niet-natuurlijk persoon role " +
                "with only a blank vestigingsnummer"
        ) {
            capturedMailGegevens.clear()
            clearMocks(klantClientService, zgwApiService, mailService, answers = false)
            val nietNatuurlijkPersoonRoleWithBlankVestigingsnummer = createRolNietNatuurlijkPersoon(
                nietNatuurlijkPersoonIdentificatie = createNietNatuurlijkPersoonIdentificatie(
                    vestigingsnummer = " ",
                    kvkNummer = null
                )
            )
            every { flowableHelper.zgwApiService } returns zgwApiService
            every { klantClientService.findZaakSpecificContactDetails(zaak.uuid) } returns null
            every {
                zgwApiService.findInitiatorRoleForZaak(zaak)
            } returns nietNatuurlijkPersoonRoleWithBlankVestigingsnummer

            SendConfirmationEmailDelegate().apply {
                from = fromExpression
                template = templateExpression
            }.execute(delegateExecution)

            then("no digital addresses are looked up and no mail is sent") {
                verify(exactly = 0) {
                    klantClientService.findDigitalAddressesForVestiging(any(), any())
                    klantClientService.findDigitalAddressesForNonNaturalPerson(any())
                }
                capturedMailGegevens shouldHaveSize 0
                verify(exactly = 0) { mailService.sendMail(any<MailGegevens>(), any<Bronnen>()) }
            }
        }

        `when`("no zaak-specific contact details exist and the initiator has an unsupported betrokkene type") {
            capturedMailGegevens.clear()
            clearMocks(klantClientService, zgwApiService, mailService, answers = false)
            every { flowableHelper.zgwApiService } returns zgwApiService
            every { klantClientService.findZaakSpecificContactDetails(zaak.uuid) } returns null
            every { zgwApiService.findInitiatorRoleForZaak(zaak) } returns createRolOrganisatorischeEenheid()

            SendConfirmationEmailDelegate().apply {
                from = fromExpression
                template = templateExpression
            }.execute(delegateExecution)

            then("no mail is sent") {
                capturedMailGegevens shouldHaveSize 0
                verify(exactly = 0) { mailService.sendMail(any<MailGegevens>(), any<Bronnen>()) }
            }
        }

        `when`("the configured mail template does not exist") {
            clearMocks(klantClientService, mailTemplateService)
            val zaakSpecificEmail = "klant-zaak@example.com"
            every { klantClientService.findZaakSpecificContactDetails(zaak.uuid) } returns ContactDetails(
                telephoneNumber = null,
                emailAddress = zaakSpecificEmail
            )
            every { mailTemplateService.findMailtemplateByName(templateName) } returns null

            shouldThrow<IllegalArgumentException> {
                SendConfirmationEmailDelegate().apply {
                    from = fromExpression
                    template = templateExpression
                }.execute(delegateExecution)
            }

            then("an IllegalArgumentException is thrown and no mail is sent") {
                verify(exactly = 0) { mailService.sendMail(any<MailGegevens>(), any<Bronnen>()) }
            }
        }

        `when`("a replyTo address is configured") {
            capturedMailGegevens.clear()
            clearMocks(klantClientService, mailService, answers = false)
            val zaakSpecificEmail = "klant-zaak@example.com"
            every { replyToExpression.getValue(delegateExecution) } returns replyToEmail
            every { mailTemplateService.findMailtemplateByName(templateName) } returns mailTemplate
            every { klantClientService.findZaakSpecificContactDetails(zaak.uuid) } returns ContactDetails(
                telephoneNumber = null,
                emailAddress = zaakSpecificEmail
            )
            every { mailService.sendMail(capture(capturedMailGegevens), any<Bronnen>()) } returns "mailBody"

            SendConfirmationEmailDelegate().apply {
                from = fromExpression
                replyTo = replyToExpression
                template = templateExpression
            }.execute(delegateExecution)

            then("the mail is sent with the replyTo address included") {
                capturedMailGegevens shouldHaveSize 1
                with(capturedMailGegevens.first()) {
                    to.email shouldBeEqual zaakSpecificEmail
                    from.email shouldBeEqual fromEmail
                    replyTo!!.email shouldBeEqual replyToEmail
                    isCreateDocumentFromMail shouldBe true
                }
            }
        }
    }
})
