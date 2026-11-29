/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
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
import io.mockk.verify
import nl.info.zac.admin.MailTemplateKoppelingenService
import nl.info.zac.admin.model.createMailTemplate
import nl.info.zac.admin.model.createMailtemplateKoppelingen
import nl.info.zac.admin.model.createZaaktypeBpmnConfiguration
import nl.info.zac.admin.model.createZaaktypeCmmnConfiguration
import nl.info.zac.app.admin.converter.RestZaaktypeConfigurationConverter
import nl.info.zac.app.admin.converter.toRestMailtemplateKoppeling
import nl.info.zac.app.admin.model.RestMailtemplateKoppeling
import nl.info.zac.app.admin.model.createRestMailTemplate
import nl.info.zac.app.admin.model.createRestZaaktypeConfiguration
import nl.info.zac.event.EventingService
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.exception.PolicyException
import nl.info.zac.policy.output.createOverigeRechten

class MailtemplateKoppelingRestServiceTest : BehaviorSpec({
    val mailTemplateKoppelingenService = mockk<MailTemplateKoppelingenService>()
    val restZaaktypeConfigurationConverter = mockk<RestZaaktypeConfigurationConverter>()
    val policyService = mockk<PolicyService>()
    val eventingService = mockk<EventingService>(relaxed = true)
    val service = MailtemplateKoppelingRestService(
        mailTemplateKoppelingenService,
        restZaaktypeConfigurationConverter,
        policyService,
        eventingService
    )

    afterEach { checkUnnecessaryStub() }

    context("Policy enforcement") {
        given("Policy denies beheren") {
            every { policyService.readOverigeRechten(null) } returns createOverigeRechten(beheren = false)

            `when`("readMailtemplateKoppeling is called") {
                shouldThrow<PolicyException> {
                    service.readMailtemplateKoppeling(1L)
                }

                then("service is not called") {
                    verify(exactly = 0) { mailTemplateKoppelingenService.readMailtemplateKoppeling(any()) }
                }
            }
        }
    }

    context("readMailtemplateKoppeling") {
        given("Policy permits and koppeling exists") {
            val fakeKoppeling = createMailtemplateKoppelingen(
                id = 42L,
                zaaktypeConfiguration = createZaaktypeCmmnConfiguration(),
                mailTemplate = createMailTemplate()
            )
            every { policyService.readOverigeRechten(null) } returns createOverigeRechten(beheren = true)
            every { mailTemplateKoppelingenService.readMailtemplateKoppeling(42L) } returns fakeKoppeling

            `when`("readMailtemplateKoppeling is called with ID 42") {
                val result = service.readMailtemplateKoppeling(42L)

                then("the converted RestMailtemplateKoppeling is returned") {
                    result.id shouldBe fakeKoppeling.toRestMailtemplateKoppeling().id
                }
            }
        }
    }

    context("deleteMailtemplateKoppeling") {
        given("Policy permits") {
            every { policyService.readOverigeRechten(null) } returns createOverigeRechten(beheren = true)
            every { mailTemplateKoppelingenService.delete(55L) } just runs

            `when`("deleteMailtemplateKoppeling is called with ID 55") {
                service.deleteMailtemplateKoppeling(55L)

                then("MailTemplateKoppelingenService.delete is called with the ID") {
                    verify { mailTemplateKoppelingenService.delete(55L) }
                }
            }
        }
    }

    context("listMailtemplateKoppelingen") {
        given("Policy permits and a koppeling of a zaaktype configuration exists") {
            val zaaktypeCmmnConfiguration = createZaaktypeCmmnConfiguration()
            val fakeKoppeling = createMailtemplateKoppelingen(
                id = 7L,
                zaaktypeConfiguration = zaaktypeCmmnConfiguration,
                mailTemplate = createMailTemplate()
            )
            val restZaaktypeConfiguration = createRestZaaktypeConfiguration()
            every { policyService.readOverigeRechten(null) } returns createOverigeRechten(beheren = true)
            every { mailTemplateKoppelingenService.listMailtemplateKoppelingen() } returns listOf(fakeKoppeling)
            every {
                restZaaktypeConfigurationConverter.toRestZaaktypeConfiguration(zaaktypeCmmnConfiguration, false)
            } returns restZaaktypeConfiguration

            `when`("listMailtemplateKoppelingen is called") {
                val result = service.listMailtemplateKoppelingen()

                then("each koppeling is returned with the configuration of its zaaktype") {
                    result.single().id shouldBe 7L
                    result.single().zaakafhandelParameters shouldBe restZaaktypeConfiguration
                }
            }
        }

        given("Policy permits and a koppeling of a BPMN zaaktype configuration exists") {
            val zaaktypeBpmnConfiguration = createZaaktypeBpmnConfiguration()
            val fakeKoppeling = createMailtemplateKoppelingen(
                id = 8L,
                zaaktypeConfiguration = zaaktypeBpmnConfiguration,
                mailTemplate = createMailTemplate()
            )
            val restZaaktypeConfiguration = createRestZaaktypeConfiguration()
            every { policyService.readOverigeRechten(null) } returns createOverigeRechten(beheren = true)
            every { mailTemplateKoppelingenService.listMailtemplateKoppelingen() } returns listOf(fakeKoppeling)
            every {
                restZaaktypeConfigurationConverter.toRestZaaktypeConfiguration(zaaktypeBpmnConfiguration, false)
            } returns restZaaktypeConfiguration

            `when`("listMailtemplateKoppelingen is called") {
                val result = service.listMailtemplateKoppelingen()

                then("the koppeling is returned with the converted configuration of its BPMN zaaktype") {
                    result.single().id shouldBe 8L
                    result.single().zaakafhandelParameters shouldBe restZaaktypeConfiguration
                }
            }
        }
    }

    context("storeMailtemplateKoppeling") {
        given("Policy permits and a REST koppeling is provided") {
            val fakeKoppeling = createMailtemplateKoppelingen(
                zaaktypeConfiguration = createZaaktypeCmmnConfiguration(),
                mailTemplate = createMailTemplate()
            )
            val restKoppeling = RestMailtemplateKoppeling(mailtemplate = createRestMailTemplate())
            every { policyService.readOverigeRechten(null) } returns createOverigeRechten(beheren = true)
            every { mailTemplateKoppelingenService.storeMailtemplateKoppeling(any()) } returns fakeKoppeling

            `when`("storeMailtemplateKoppeling is called") {
                val result = service.storeMailtemplateKoppeling(restKoppeling)

                then("MailTemplateKoppelingenService.storeMailtemplateKoppeling is called and result is returned") {
                    verify { mailTemplateKoppelingenService.storeMailtemplateKoppeling(any()) }
                    result.id shouldBe fakeKoppeling.toRestMailtemplateKoppeling().id
                }
            }
        }
    }
})
