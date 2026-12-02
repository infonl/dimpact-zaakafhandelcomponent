/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.zaak

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.client.zgw.ztc.model.generated.ZaakType
import nl.info.zac.admin.ZaaktypeConfigurationService
import nl.info.zac.admin.model.createZaaktypeCmmnConfiguration
import nl.info.zac.configuration.ConfigurationService
import nl.info.zac.exception.ErrorCode
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.flowable.ZaakProcessService
import nl.info.zac.time.ZacTime
import java.net.URI
import java.time.LocalDate
import java.util.UUID

class ZaaktypeCreationServiceTest : BehaviorSpec({
    val configurationService = mockk<ConfigurationService>()
    val zaaktypeConfigurationService = mockk<ZaaktypeConfigurationService>()
    val zaakProcessService = mockk<ZaakProcessService>()
    val ztcClientService = mockk<ZtcClientService>()
    val zaaktypeCreationService = ZaaktypeCreationService(
        configurationService = configurationService,
        zaaktypeConfigurationService = zaaktypeConfigurationService,
        zaakProcessService = zaakProcessService,
        ztcClientService = ztcClientService
    )
    val defaultCatalogusUri = URI("https://example.com/catalogussen/fakeDefaultCatalogus")
    val fakeToday = LocalDate.of(2026, 3, 10)

    fun stubToday() {
        mockkObject(ZacTime)
        every { ZacTime.today(any()) } returns fakeToday
    }

    afterEach {
        checkUnnecessaryStub()
    }

    afterSpec {
        unmockkObject(ZacTime)
    }

    fun stubZaaktypenOfferedByZtc(vararg zaaktypen: ZaakType) {
        every { configurationService.readDefaultCatalogusURI() } returns defaultCatalogusUri
        every { ztcClientService.listZaaktypen(defaultCatalogusUri, fakeToday) } returns zaaktypen.toList()
    }

    context("finding a zaaktype in the default catalogus") {
        given("a zaaktype that the ZTC lists as valid today in the default catalogus") {
            stubToday()
            val zaaktype = createZaakType()
            stubZaaktypenOfferedByZtc(createZaakType(), zaaktype)

            `when`("it is found by its UUID") {
                val foundZaaktype = zaaktypeCreationService.findZaaktypeInDefaultCatalogus(zaaktype.url.extractUuid())

                then("the zaaktype is returned") {
                    foundZaaktype shouldBe zaaktype
                }
            }
        }

        given("a UUID of a zaaktype that the ZTC does not list as valid today in the default catalogus") {
            stubToday()
            val unknownZaaktypeUuid = UUID.randomUUID()
            stubZaaktypenOfferedByZtc(createZaakType())

            `when`("it is found by its UUID") {
                val foundZaaktype = zaaktypeCreationService.findZaaktypeInDefaultCatalogus(unknownZaaktypeUuid)

                then("no zaaktype is returned") {
                    foundZaaktype shouldBe null
                }
            }
        }
    }

    context("asserting that a zaaktype is offered for zaak creation") {
        given("a zaaktype that is offered for zaak creation") {
            stubToday()
            val zaaktype = createZaakType()
            val zaaktypeConfiguration = createZaaktypeCmmnConfiguration(groupId = "fakeGroupId")
            stubZaaktypenOfferedByZtc(zaaktype)
            every {
                zaaktypeConfigurationService.findConfiguration(zaaktype.url.extractUuid())
            } returns zaaktypeConfiguration
            every { zaakProcessService.isZaaktypeReady(zaaktypeConfiguration, zaaktype.url) } returns true

            `when`("it is asserted") {
                zaaktypeCreationService.assertOfferedForZaakCreation(zaaktype)

                then("no exception is thrown and the process engine was asked") {
                    verify(exactly = 1) { zaakProcessService.isZaaktypeReady(zaaktypeConfiguration, zaaktype.url) }
                }
            }
        }

        given("a zaaktype that is not offered for zaak creation") {
            stubToday()
            val zaaktype = createZaakType()
            stubZaaktypenOfferedByZtc(createZaakType())

            `when`("it is asserted") {
                val inputValidationFailedException = shouldThrow<InputValidationFailedException> {
                    zaaktypeCreationService.assertOfferedForZaakCreation(zaaktype)
                }

                then("it is refused with the error code that tells the zaaktype is not offered") {
                    inputValidationFailedException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_ZAAKTYPE_NOT_OFFERED_FOR_ZAAK_CREATION
                    inputValidationFailedException.message shouldBe
                        "Zaaktype '${zaaktype.url.extractUuid()}' is not offered for zaak creation"
                }
            }
        }
    }

    context("checking whether a zaaktype named by its UUID is offered for zaak creation") {
        given(
            """a zaaktype that the ZTC lists as valid today in the default catalogus, that is set up completely and
            whose process can start"""
        ) {
            stubToday()
            val zaaktype = createZaakType()
            val zaaktypeConfiguration = createZaaktypeCmmnConfiguration(groupId = "fakeGroupId")
            stubZaaktypenOfferedByZtc(createZaakType(), zaaktype)
            every {
                zaaktypeConfigurationService.findConfiguration(zaaktype.url.extractUuid())
            } returns zaaktypeConfiguration
            every { zaakProcessService.isZaaktypeReady(zaaktypeConfiguration, zaaktype.url) } returns true

            `when`("it is checked") {
                val isOffered = zaaktypeCreationService.isOfferedForZaakCreation(zaaktype)

                then("it is offered") {
                    isOffered shouldBe true
                }
            }
        }

        given(
            """a zaaktype that the ZTC does not list as valid today in the default catalogus, such as a concept, a
            version that is not valid today or a zaaktype of another catalogus"""
        ) {
            stubToday()
            val zaaktype = createZaakType()
            stubZaaktypenOfferedByZtc(createZaakType())

            `when`("it is checked") {
                val isOffered = zaaktypeCreationService.isOfferedForZaakCreation(zaaktype)

                then("it is not offered, and its configuration is not read") {
                    isOffered shouldBe false
                    verify(exactly = 0) { zaaktypeConfigurationService.findConfiguration(zaaktype.url.extractUuid()) }
                }
            }
        }

        given("a zaaktype that the ZTC lists as valid today in the default catalogus, without a configuration") {
            stubToday()
            val zaaktype = createZaakType()
            stubZaaktypenOfferedByZtc(zaaktype)
            every { zaaktypeConfigurationService.findConfiguration(zaaktype.url.extractUuid()) } returns null

            `when`("it is checked") {
                val isOffered = zaaktypeCreationService.isOfferedForZaakCreation(zaaktype)

                then("it is not offered, and its process engine is not asked") {
                    isOffered shouldBe false
                    verify(exactly = 0) { zaakProcessService.isZaaktypeReady(any(), zaaktype.url) }
                }
            }
        }

        given(
            """a zaaktype that the ZTC lists as valid today in the default catalogus, whose configuration is not valid
            for zaak creation"""
        ) {
            stubToday()
            val zaaktype = createZaakType()
            stubZaaktypenOfferedByZtc(zaaktype)
            every {
                zaaktypeConfigurationService.findConfiguration(zaaktype.url.extractUuid())
            } returns createZaaktypeCmmnConfiguration(groupId = null)

            `when`("it is checked") {
                val isOffered = zaaktypeCreationService.isOfferedForZaakCreation(zaaktype)

                then("it is not offered, and its process engine is not asked") {
                    isOffered shouldBe false
                    verify(exactly = 0) { zaakProcessService.isZaaktypeReady(any(), zaaktype.url) }
                }
            }
        }

        given(
            """a zaaktype that the ZTC lists as valid today in the default catalogus, with a valid configuration whose
            process cannot start"""
        ) {
            stubToday()
            val zaaktype = createZaakType()
            val zaaktypeConfiguration = createZaaktypeCmmnConfiguration(groupId = "fakeGroupId")
            stubZaaktypenOfferedByZtc(zaaktype)
            every {
                zaaktypeConfigurationService.findConfiguration(zaaktype.url.extractUuid())
            } returns zaaktypeConfiguration
            every { zaakProcessService.isZaaktypeReady(zaaktypeConfiguration, zaaktype.url) } returns false

            `when`("it is checked") {
                val isOffered = zaaktypeCreationService.isOfferedForZaakCreation(zaaktype)

                then("it is not offered") {
                    isOffered shouldBe false
                }
            }
        }
    }

    context("checking whether a zaaktype is set up for zaak creation") {
        given("a zaaktype that is set up completely and whose process can start") {
            val zaaktype = createZaakType()
            val zaaktypeConfiguration = createZaaktypeCmmnConfiguration(groupId = "fakeGroupId")
            every {
                zaaktypeConfigurationService.findConfiguration(zaaktype.url.extractUuid())
            } returns zaaktypeConfiguration
            every { zaakProcessService.isZaaktypeReady(zaaktypeConfiguration, zaaktype.url) } returns true

            `when`("it is checked") {
                val isSetUp = zaaktypeCreationService.isSetUpForZaakCreation(zaaktype)

                then("it is set up, without a check of its publicatiestatus, geldigheid or catalogus") {
                    isSetUp shouldBe true
                    verify(exactly = 0) { ztcClientService.listZaaktypen(any(), any()) }
                }
            }
        }

        given("a zaaktype without a configuration") {
            val zaaktype = createZaakType()
            every { zaaktypeConfigurationService.findConfiguration(zaaktype.url.extractUuid()) } returns null

            `when`("it is checked") {
                val isSetUp = zaaktypeCreationService.isSetUpForZaakCreation(zaaktype)

                then("it is not set up") {
                    isSetUp shouldBe false
                }
            }
        }
    }
})
