/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.admin

import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import io.mockk.verifyOrder
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.zac.admin.model.ZaaktypeConfiguration
import nl.info.zac.admin.model.createZaaktypeConfigurationsUnderTest
import nl.info.zac.exception.ErrorCode.ERROR_CODE_PRODUCTAANVRAAGTYPE_ALREADY_IN_USE
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.flowable.bpmn.BpmnService
import nl.info.zac.flowable.cmmn.CmmnService
import nl.info.zac.smartdocuments.SmartDocumentsTemplatesService
import nl.info.zac.time.ZacTime
import java.net.URI
import java.util.UUID

class ZaaktypeConfigurationBeheerServiceTest : BehaviorSpec({
    val zaaktypeConfigurationRepository = mockk<ZaaktypeConfigurationRepository>()
    val zaaktypeConfigurationService = mockk<ZaaktypeConfigurationService>()
    val ztcClientService = mockk<ZtcClientService>()
    val zrcClientService = mockk<ZrcClientService>()
    val smartDocumentsTemplatesService = mockk<SmartDocumentsTemplatesService>()
    val zaaktypeConfigurationVersioning = mockk<ZaaktypeConfigurationVersioning>()
    val bpmnService = mockk<BpmnService>()
    val cmmnService = mockk<CmmnService>()
    val zaaktypeConfigurationBeheerService = ZaaktypeConfigurationBeheerService(
        zaaktypeConfigurationRepository = zaaktypeConfigurationRepository,
        zaaktypeConfigurationService = zaaktypeConfigurationService,
        ztcClientService = ztcClientService,
        zrcClientService = zrcClientService,
        smartDocumentsTemplatesService = smartDocumentsTemplatesService,
        zaaktypeConfigurationVersioning = zaaktypeConfigurationVersioning,
        bpmnService = bpmnService,
        cmmnService = cmmnService
    )

    afterEach {
        checkUnnecessaryStub()
    }

    fun clearZtcCachesJustRuns() {
        every { ztcClientService.invalidateZaaktype(any()) } just runs
    }

    createZaaktypeConfigurationsUnderTest().forEach { (configurationType, createZaaktypeConfiguration) ->
        context("storing a $configurationType configuration") {
            given("a $configurationType configuration for a zaaktype version that already has a configuration") {
                val zaaktypeConfiguration = createZaaktypeConfiguration("fakeNietOntvankelijkResultaattype").apply { id = 999L }
                val storedZaaktypeConfiguration = createZaaktypeConfiguration("fakeNietOntvankelijkResultaattype").apply { id = 42L }
                every {
                    zaaktypeConfigurationRepository.findByZaaktypeUuid(zaaktypeConfiguration.zaaktypeUuid)
                } returns storedZaaktypeConfiguration
                every { zaaktypeConfigurationRepository.store(zaaktypeConfiguration) } returns zaaktypeConfiguration
                every { zaaktypeConfigurationService.evict(zaaktypeConfiguration.zaaktypeUuid) } just runs

                `when`("it is stored with an id that does not exist") {
                    zaaktypeConfigurationBeheerService.storeConfiguration(zaaktypeConfiguration)

                    then("the existing configuration of the zaaktype version is updated, and the cache is evicted") {
                        zaaktypeConfiguration.id shouldBe 42L
                        verifyOrder {
                            zaaktypeConfigurationRepository.store(zaaktypeConfiguration)
                            zaaktypeConfigurationService.evict(zaaktypeConfiguration.zaaktypeUuid)
                        }
                    }
                }
            }
        }

        context("handling a notification for a new version of a $configurationType zaaktype") {
            given("a $configurationType configuration of the previous version of the zaaktype") {
                val previousZaaktypeConfiguration = createZaaktypeConfiguration("fakeNietOntvankelijkResultaattype")
                val newZaaktypeUuid = UUID.randomUUID()
                val newZaaktype = createZaakType(
                    uri = URI("https://example.com/zaaktypes/$newZaaktypeUuid"),
                    omschrijving = previousZaaktypeConfiguration.zaaktypeOmschrijving
                )
                val nextZaaktypeConfiguration = createZaaktypeConfiguration("fakeNietOntvankelijkResultaattype").apply {
                    id = null
                    zaaktypeUuid = newZaaktypeUuid
                    groepID = "fakeCopiedGroup"
                }
                clearZtcCachesJustRuns()
                every { ztcClientService.readZaaktype(newZaaktype.url) } returns newZaaktype
                every { zaaktypeConfigurationRepository.findByZaaktypeUuid(newZaaktypeUuid) } returns null
                every {
                    zaaktypeConfigurationRepository.findCurrentByZaaktypeOmschrijving(newZaaktype.omschrijving)
                } returns previousZaaktypeConfiguration
                every {
                    zaaktypeConfigurationVersioning.createNextVersion(previousZaaktypeConfiguration, newZaaktype)
                } returns nextZaaktypeConfiguration
                every { zaaktypeConfigurationRepository.store(nextZaaktypeConfiguration) } returns nextZaaktypeConfiguration
                every { zaaktypeConfigurationService.evict(newZaaktypeUuid) } just runs
                every {
                    smartDocumentsTemplatesService.copySmartDocumentsTemplateMappings(
                        previousZaaktypeConfiguration.zaaktypeUuid,
                        newZaaktypeUuid
                    )
                } just runs

                `when`("the notification is handled") {
                    zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(newZaaktype.url)

                    then("the next version of the previous configuration is stored") {
                        verify(exactly = 1) { zaaktypeConfigurationRepository.store(nextZaaktypeConfiguration) }
                    }

                    and("the SmartDocuments template mappings are copied onto the new version") {
                        verify(exactly = 1) {
                            smartDocumentsTemplatesService.copySmartDocumentsTemplateMappings(
                                previousZaaktypeConfiguration.zaaktypeUuid,
                                newZaaktypeUuid
                            )
                        }
                    }
                }
            }

            given("a $configurationType configuration of the previous version of a zaaktype whose notification comes twice") {
                val previousZaaktypeConfiguration = createZaaktypeConfiguration("fakeNietOntvankelijkResultaattype")
                val newZaaktypeUuid = UUID.randomUUID()
                val newZaaktype = createZaakType(
                    uri = URI("https://example.com/zaaktypes/$newZaaktypeUuid"),
                    omschrijving = previousZaaktypeConfiguration.zaaktypeOmschrijving
                )
                val nextZaaktypeConfiguration = createZaaktypeConfiguration("fakeNietOntvankelijkResultaattype").apply {
                    id = null
                    zaaktypeUuid = newZaaktypeUuid
                    zaaktypeOmschrijving = newZaaktype.omschrijving
                }
                clearZtcCachesJustRuns()
                every { ztcClientService.readZaaktype(newZaaktype.url) } returns newZaaktype
                every {
                    zaaktypeConfigurationRepository.findByZaaktypeUuid(newZaaktypeUuid)
                } returnsMany listOf(null, null, nextZaaktypeConfiguration)
                every {
                    zaaktypeConfigurationRepository.findCurrentByZaaktypeOmschrijving(newZaaktype.omschrijving)
                } returns previousZaaktypeConfiguration
                every {
                    zaaktypeConfigurationVersioning.createNextVersion(previousZaaktypeConfiguration, newZaaktype)
                } returns nextZaaktypeConfiguration
                every { zaaktypeConfigurationRepository.store(nextZaaktypeConfiguration) } returns nextZaaktypeConfiguration
                every { zaaktypeConfigurationService.evict(newZaaktypeUuid) } just runs
                every {
                    smartDocumentsTemplatesService.copySmartDocumentsTemplateMappings(
                        previousZaaktypeConfiguration.zaaktypeUuid,
                        newZaaktypeUuid
                    )
                } just runs

                `when`("the notification is handled twice") {
                    zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(newZaaktype.url)
                    zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(newZaaktype.url)

                    then(
                        """
                        the second handling stores the configuration that the first one created again, without a second
                        next version or a second copy of the SmartDocuments template mappings
                        """
                    ) {
                        verify(exactly = 1) {
                            zaaktypeConfigurationVersioning.createNextVersion(previousZaaktypeConfiguration, newZaaktype)
                            smartDocumentsTemplatesService.copySmartDocumentsTemplateMappings(
                                previousZaaktypeConfiguration.zaaktypeUuid,
                                newZaaktypeUuid
                            )
                        }
                        verify(exactly = 2) { zaaktypeConfigurationRepository.store(nextZaaktypeConfiguration) }
                        nextZaaktypeConfiguration.zaaktypeOmschrijving shouldBe newZaaktype.omschrijving
                    }
                }
            }

            given("an existing $configurationType configuration of the zaaktype version itself") {
                val existingZaaktypeConfiguration = createZaaktypeConfiguration("fakeNietOntvankelijkResultaattype").apply {
                    zaaktypeOmschrijving = "fakeExistingZaaktype$configurationType"
                }
                val zaaktype = createZaakType(
                    uri = URI("https://example.com/zaaktypes/${existingZaaktypeConfiguration.zaaktypeUuid}"),
                    omschrijving = existingZaaktypeConfiguration.zaaktypeOmschrijving
                )
                clearZtcCachesJustRuns()
                every { ztcClientService.readZaaktype(zaaktype.url) } returns zaaktype
                every {
                    zaaktypeConfigurationRepository.findByZaaktypeUuid(existingZaaktypeConfiguration.zaaktypeUuid)
                } returns existingZaaktypeConfiguration
                every {
                    zaaktypeConfigurationRepository.store(existingZaaktypeConfiguration)
                } returns existingZaaktypeConfiguration
                every { zaaktypeConfigurationService.evict(existingZaaktypeConfiguration.zaaktypeUuid) } just runs

                `when`("a notification for that zaaktype version is handled") {
                    zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktype.url)

                    then(
                        "only that configuration is stored, without a next version or SmartDocuments template mappings"
                    ) {
                        verify(exactly = 1) {
                            zaaktypeConfigurationRepository.store(existingZaaktypeConfiguration)
                        }
                        verify(exactly = 0) {
                            zaaktypeConfigurationRepository.findCurrentByZaaktypeOmschrijving(
                                existingZaaktypeConfiguration.zaaktypeOmschrijving
                            )
                            zaaktypeConfigurationVersioning.createNextVersion(any(), any())
                            smartDocumentsTemplatesService.copySmartDocumentsTemplateMappings(
                                any(),
                                existingZaaktypeConfiguration.zaaktypeUuid
                            )
                        }
                    }

                    and("that zaaktype is removed from the ZTC caches before it is read") {
                        verifyOrder {
                            ztcClientService.invalidateZaaktype(zaaktype.url)
                            ztcClientService.readZaaktype(zaaktype.url)
                        }
                    }
                }
            }

            given("$configurationType configurations of an older and a newer version of the same zaaktype") {
                val olderZaaktypeConfiguration = createZaaktypeConfiguration("fakeNietOntvankelijkResultaattype").apply {
                    groepID = "fakeOlderGroup"
                }
                val newerZaaktypeConfiguration = createZaaktypeConfiguration("fakeNietOntvankelijkResultaattype").apply {
                    groepID = "fakeNewerGroup"
                }
                val olderZaaktype = createZaakType(
                    uri = URI("https://example.com/zaaktypes/${olderZaaktypeConfiguration.zaaktypeUuid}"),
                    omschrijving = olderZaaktypeConfiguration.zaaktypeOmschrijving
                )
                clearZtcCachesJustRuns()
                every { ztcClientService.readZaaktype(olderZaaktype.url) } returns olderZaaktype
                every {
                    zaaktypeConfigurationRepository.findByZaaktypeUuid(olderZaaktypeConfiguration.zaaktypeUuid)
                } returns olderZaaktypeConfiguration
                every {
                    zaaktypeConfigurationRepository.store(olderZaaktypeConfiguration)
                } returns olderZaaktypeConfiguration
                every { zaaktypeConfigurationService.evict(olderZaaktypeConfiguration.zaaktypeUuid) } just runs

                `when`("a notification for the older version is handled") {
                    zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(olderZaaktype.url)

                    then("the configuration of the newer version is neither stored nor replaced by a next version") {
                        newerZaaktypeConfiguration.groepID shouldBe "fakeNewerGroup"
                        verify(exactly = 0) {
                            zaaktypeConfigurationRepository.store(newerZaaktypeConfiguration)
                            zaaktypeConfigurationVersioning.createNextVersion(any(), any())
                        }
                    }
                }
            }
        }

        context("checking the productaanvraagtype of a $configurationType configuration") {
            given("a productaanvraagtype that the current configuration of another zaaktype uses") {
                val otherZaaktypeConfiguration = createZaaktypeConfiguration("fakeNietOntvankelijkResultaattype").apply {
                    zaaktypeOmschrijving = "fakeOtherZaaktype"
                }
                every {
                    zaaktypeConfigurationService.listCurrentConfigurationsByProductaanvraagtype("fakeProductaanvraagtype")
                } returns listOf(otherZaaktypeConfiguration)

                `when`("a configuration of a zaaktype with another omschrijving uses it") {
                    val inputValidationFailedException = shouldThrow<InputValidationFailedException> {
                        zaaktypeConfigurationBeheerService.checkProductaanvraagtypeIsNotInUse(
                            productaanvraagtype = "fakeProductaanvraagtype",
                            zaaktypeOmschrijving = "fakeZaaktype"
                        )
                    }

                    then("it is rejected as already in use") {
                        inputValidationFailedException.errorCode shouldBe ERROR_CODE_PRODUCTAANVRAAGTYPE_ALREADY_IN_USE
                    }
                }
            }

            given("a productaanvraagtype that the current configuration of the same zaaktype uses") {
                val previousVersionConfiguration = createZaaktypeConfiguration("fakeNietOntvankelijkResultaattype").apply {
                    zaaktypeOmschrijving = "fakeZaaktype"
                }
                every {
                    zaaktypeConfigurationService.listCurrentConfigurationsByProductaanvraagtype("fakeProductaanvraagtype")
                } returns listOf(previousVersionConfiguration)

                `when`("a configuration of a new version of that zaaktype uses it") {
                    then("it is accepted") {
                        shouldNotThrowAny {
                            zaaktypeConfigurationBeheerService.checkProductaanvraagtypeIsNotInUse(
                                productaanvraagtype = "fakeProductaanvraagtype",
                                zaaktypeOmschrijving = "fakeZaaktype"
                            )
                        }
                    }
                }
            }
        }
    }

    context("handling a zaaktype notification") {
        given("a concept zaaktype") {
            val zaaktype = createZaakType(concept = true)
            clearZtcCachesJustRuns()
            every { ztcClientService.readZaaktype(zaaktype.url) } returns zaaktype

            `when`("the notification is handled") {
                zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktype.url)

                then("no configuration is read") {
                    verify(exactly = 0) {
                        zaaktypeConfigurationRepository.findByZaaktypeUuid(zaaktype.url.extractUuid())
                    }
                }
            }
        }

        given("a zaaktype whose omschrijving has no configuration") {
            val zaaktypeUuid = UUID.randomUUID()
            val zaaktype = createZaakType(
                uri = URI("https://example.com/zaaktypes/$zaaktypeUuid"),
                omschrijving = "fakeZaaktypeWithoutConfiguration"
            )
            clearZtcCachesJustRuns()
            every { ztcClientService.readZaaktype(zaaktype.url) } returns zaaktype
            every { zaaktypeConfigurationRepository.findByZaaktypeUuid(zaaktypeUuid) } returns null
            every { zaaktypeConfigurationRepository.findCurrentByZaaktypeOmschrijving(zaaktype.omschrijving) } returns null

            `when`("the notification is handled") {
                zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktype.url)

                then("no configuration is created") {
                    verify(exactly = 0) {
                        zaaktypeConfigurationRepository.store(match { it.zaaktypeUuid == zaaktypeUuid })
                    }
                }
            }
        }
    }

    context("finding a configuration") {
        given("a stored configuration") {
            val zaaktypeUuid = UUID.randomUUID()
            val zaaktypeConfiguration = ZaaktypeConfiguration().apply { this.zaaktypeUuid = zaaktypeUuid }
            every { zaaktypeConfigurationRepository.findByZaaktypeUuid(zaaktypeUuid) } returns zaaktypeConfiguration

            `when`("the configuration is looked up") {
                val foundConfiguration = zaaktypeConfigurationBeheerService.findConfiguration(zaaktypeUuid)

                then("the stored configuration is returned") {
                    foundConfiguration shouldBe zaaktypeConfiguration
                }
            }
        }

        given("no stored configuration") {
            val zaaktypeUuid = UUID.randomUUID()
            every { zaaktypeConfigurationRepository.findByZaaktypeUuid(zaaktypeUuid) } returns null

            `when`("the configuration is looked up") {
                val foundConfiguration = zaaktypeConfigurationBeheerService.findConfiguration(zaaktypeUuid)

                then("null is returned") {
                    foundConfiguration shouldBe null
                }
            }
        }
    }

    context("upserting existing configuration without servicenorm") {
        given("an existing configuration with deadline warning and updated zaaktype without servicenorm") {
            val zaaktypeUuid = UUID.randomUUID()
            val existingConfig = ZaaktypeConfiguration().apply {
                this.zaaktypeUuid = zaaktypeUuid
                zaaktypeOmschrijving = "fakeOriginalOmschrijving"
                einddatumGeplandWaarschuwing = 5
                creatiedatum = ZacTime.now()
            }
            val updatedZaaktype = createZaakType(
                uri = URI("https://example.com/zaaktypes/$zaaktypeUuid"),
                omschrijving = "fakeUpdatedOmschrijving",
                servicenorm = null
            )
            every { zaaktypeConfigurationRepository.findByZaaktypeUuid(zaaktypeUuid) } returns existingConfig
            every { zaaktypeConfigurationRepository.store(existingConfig) } returns existingConfig
            every { zaaktypeConfigurationService.evict(zaaktypeUuid) } just runs

            `when`("upsertConfiguration is called") {
                zaaktypeConfigurationBeheerService.upsertConfiguration(updatedZaaktype)

                then("einddatumGeplandWaarschuwing is cleared and omschrijving updated") {
                    existingConfig.zaaktypeOmschrijving shouldBe "fakeUpdatedOmschrijving"
                    existingConfig.einddatumGeplandWaarschuwing shouldBe null
                    verify(exactly = 1) { zaaktypeConfigurationRepository.store(existingConfig) }
                }
            }
        }
    }
})
