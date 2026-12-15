/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.zaak

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import jakarta.enterprise.inject.Instance
import jakarta.ws.rs.NotFoundException
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.client.zgw.ztc.model.generated.VertrouwelijkheidaanduidingEnum
import nl.info.client.zgw.ztc.model.generated.ZaakType
import nl.info.zac.admin.ZaaktypeConfigurationService
import nl.info.zac.admin.model.createBetrokkeneKoppelingen
import nl.info.zac.admin.model.createZaaktypeCmmnConfiguration
import nl.info.zac.app.shared.RestVertrouwelijkheidaanduiding
import nl.info.zac.app.zaak.model.RestZaaktypeAanmaakInstellingen
import nl.info.zac.app.zaak.model.RestZaaktypeKeuze
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.configuration.ConfigurationService
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.exception.PolicyException
import nl.info.zac.time.ZacTime
import nl.info.zac.zaak.ZaaktypeCreationService
import java.net.URI
import java.time.LocalDate
import java.util.UUID

class ZaaktypeRestServiceTest : BehaviorSpec({
    val configurationService = mockk<ConfigurationService>()
    val loggedInUserInstance = mockk<Instance<LoggedInUser>>()
    val policyService = mockk<PolicyService>()
    val zaaktypeConfigurationService = mockk<ZaaktypeConfigurationService>()
    val zaaktypeCreationService = mockk<ZaaktypeCreationService>()
    val ztcClientService = mockk<ZtcClientService>()
    val zaaktypeRestService = ZaaktypeRestService(
        configurationService = configurationService,
        loggedInUserInstance = loggedInUserInstance,
        policyService = policyService,
        zaaktypeConfigurationService = zaaktypeConfigurationService,
        zaaktypeCreationService = zaaktypeCreationService,
        ztcClientService = ztcClientService
    )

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

    fun stubZaaktypenOfDefaultCatalogus(vararg zaaktypes: ZaakType) {
        val defaultCatalogusUri = URI("https://example.com/catalogussen/${UUID.randomUUID()}")
        every { configurationService.readDefaultCatalogusURI() } returns defaultCatalogusUri
        every { ztcClientService.listZaaktypen(defaultCatalogusUri, fakeToday) } returns zaaktypes.toList()
    }

    fun stubZaaktypeInDefaultCatalogus(zaaktype: ZaakType) {
        every { zaaktypeCreationService.findZaaktypeInDefaultCatalogus(zaaktype.url.extractUuid()) } returns zaaktype
    }

    fun stubZaaktypeSetUpForZaakCreation(zaaktype: ZaakType, isSetUp: Boolean = true) {
        every { zaaktypeCreationService.isSetUpForZaakCreation(zaaktype) } returns isSetUp
    }

    context("Listing the zaaktypen that the user can start") {
        given("Three zaaktypes of the default catalogus that are set up for zaak creation") {
            stubToday()
            val zaaktypes = listOf("Zaaktype 1", "Zaaktype 2", "Zaaktype 3").map {
                createZaakType(omschrijving = it)
            }
            val restZaaktypeKeuzes = zaaktypes.map {
                RestZaaktypeKeuze(uuid = it.url.extractUuid(), omschrijving = it.omschrijving)
            }
            stubZaaktypenOfDefaultCatalogus(*zaaktypes.toTypedArray())
            zaaktypes.forEach { stubZaaktypeSetUpForZaakCreation(it) }
            every { policyService.readStartrollen() } returns setOf("fakeStartrol")

            and("the user has a start role for all zaaktypes") {
                every { loggedInUserInstance.get() } returns createLoggedInUser(
                    applicationRolesPerZaaktype = zaaktypes.associate { it.omschrijving to setOf("fakeStartrol") }
                )

                `when`("the zaaktypes are listed") {
                    val returnedRestZaaktypes = zaaktypeRestService.listZaaktypen()

                    then("all zaaktypes are returned and the start roles are read from OPA once for all zaaktypes") {
                        returnedRestZaaktypes shouldBe restZaaktypeKeuzes
                        verify(exactly = 1) { policyService.readStartrollen() }
                    }
                }
            }

            and("the user has no start role for one of the zaaktypes") {
                every { loggedInUserInstance.get() } returns createLoggedInUser(
                    applicationRolesPerZaaktype = mapOf(
                        zaaktypes[0].omschrijving to setOf("fakeStartrol"),
                        zaaktypes[1].omschrijving to setOf("fakeOtherRole"),
                        zaaktypes[2].omschrijving to setOf("fakeStartrol")
                    )
                )

                `when`("the zaaktypes are listed") {
                    val returnedRestZaaktypes = zaaktypeRestService.listZaaktypen()

                    then("only the zaaktypes for which the user is authorised are returned") {
                        returnedRestZaaktypes shouldBe listOf(restZaaktypeKeuzes[0], restZaaktypeKeuzes[2])
                    }
                }
            }

            and("the user has a start role and a role that is not a start role for every zaaktype") {
                every { loggedInUserInstance.get() } returns createLoggedInUser(
                    applicationRolesPerZaaktype = zaaktypes.associate {
                        it.omschrijving to setOf("fakeStartrol", "fakeOtherRole")
                    }
                )

                `when`("the zaaktypes are listed") {
                    val returnedRestZaaktypes = zaaktypeRestService.listZaaktypen()

                    then("all zaaktypes are returned, because one start role is enough to start a zaak") {
                        returnedRestZaaktypes shouldBe restZaaktypeKeuzes
                    }
                }
            }

            and("the user has no roles at all") {
                every { loggedInUserInstance.get() } returns createLoggedInUser(
                    applicationRolesPerZaaktype = emptyMap(),
                    overallRoles = emptySet()
                )

                `when`("the zaaktypes are listed") {
                    val returnedRestZaaktypes = zaaktypeRestService.listZaaktypen()

                    then("no zaaktypes are returned") {
                        returnedRestZaaktypes shouldBe emptyList()
                    }
                }
            }
        }

        given(
            """A version of a zaaktype whose einde geldigheid is today and its next version that begins today, which
            the ZTC both lists as valid today, which the user may start and of which the next version is set up for
            zaak creation"""
        ) {
            stubToday()
            val endingZaaktype = createZaakType(
                omschrijving = "fakeVersionedZaaktype",
                beginGeldigheid = fakeToday.minusDays(10),
                eindeGeldigheid = fakeToday
            )
            val nextZaaktype = createZaakType(omschrijving = "fakeVersionedZaaktype", beginGeldigheid = fakeToday)
            stubZaaktypenOfDefaultCatalogus(endingZaaktype, nextZaaktype)
            stubZaaktypeSetUpForZaakCreation(nextZaaktype)
            every { loggedInUserInstance.get() } returns createLoggedInUser(
                applicationRolesPerZaaktype = mapOf("fakeVersionedZaaktype" to setOf("fakeStartrol"))
            )
            every { policyService.readStartrollen() } returns setOf("fakeStartrol")

            `when`("the zaaktypes are listed") {
                val returnedRestZaaktypes = zaaktypeRestService.listZaaktypen()

                then(
                    "only the version that begins today is returned, because on the day that a version ends only " +
                        "its next version is valid, without checking whether the ending version is set up for zaak " +
                        "creation"
                ) {
                    returnedRestZaaktypes shouldBe listOf(
                        RestZaaktypeKeuze(uuid = nextZaaktype.url.extractUuid(), omschrijving = "fakeVersionedZaaktype")
                    )
                    verify(exactly = 0) { zaaktypeCreationService.isSetUpForZaakCreation(endingZaaktype) }
                }
            }
        }

        given("Two versions of a zaaktype with the same omschrijving that are set up for zaak creation") {
            stubToday()
            val zaaktypes = listOf(
                createZaakType(omschrijving = "fakeVersionedZaaktype", beginGeldigheid = fakeToday.minusDays(2)),
                createZaakType(omschrijving = "fakeVersionedZaaktype", beginGeldigheid = fakeToday.minusDays(1))
            )
            stubZaaktypenOfDefaultCatalogus(*zaaktypes.toTypedArray())
            zaaktypes.forEach { stubZaaktypeSetUpForZaakCreation(it) }
            every { loggedInUserInstance.get() } returns createLoggedInUser(
                applicationRolesPerZaaktype = mapOf("fakeVersionedZaaktype" to setOf("fakeStartrol"))
            )
            every { policyService.readStartrollen() } returns setOf("fakeStartrol")

            `when`("the zaaktypes are listed") {
                val returnedRestZaaktypes = zaaktypeRestService.listZaaktypen()

                then("both versions are returned and the start roles are read from OPA once") {
                    returnedRestZaaktypes shouldBe zaaktypes.map {
                        RestZaaktypeKeuze(uuid = it.url.extractUuid(), omschrijving = "fakeVersionedZaaktype")
                    }
                    verify(exactly = 1) { policyService.readStartrollen() }
                }
            }
        }

        given("A zaaktype the user may start, that is not set up for zaak creation") {
            stubToday()
            val zaaktype = createZaakType(omschrijving = "fakeUnreadyZaaktype")
            stubZaaktypenOfDefaultCatalogus(zaaktype)
            stubZaaktypeSetUpForZaakCreation(zaaktype, isSetUp = false)
            every { loggedInUserInstance.get() } returns createLoggedInUser(
                applicationRolesPerZaaktype = mapOf(zaaktype.omschrijving to setOf("fakeStartrol"))
            )
            every { policyService.readStartrollen() } returns setOf("fakeStartrol")

            `when`("the zaaktypes are listed") {
                val returnedRestZaaktypes = zaaktypeRestService.listZaaktypen()

                then("the zaaktype is not returned") {
                    returnedRestZaaktypes shouldBe emptyList()
                }
            }
        }

        given("A zaaktype that is set up for zaak creation and a user without roles for it, but with an overall start role") {
            stubToday()
            val zaaktype = createZaakType(omschrijving = "fakeZaaktypeWithoutRoles")
            stubZaaktypenOfDefaultCatalogus(zaaktype)
            stubZaaktypeSetUpForZaakCreation(zaaktype)
            every { loggedInUserInstance.get() } returns createLoggedInUser(overallRoles = setOf("fakeStartrol"))
            every { policyService.readStartrollen() } returns setOf("fakeStartrol")

            `when`("the zaaktypes are listed") {
                val returnedRestZaaktypes = zaaktypeRestService.listZaaktypen()

                then("the zaaktype is returned, because the overall roles count for every zaaktype") {
                    returnedRestZaaktypes shouldBe listOf(
                        RestZaaktypeKeuze(uuid = zaaktype.url.extractUuid(), omschrijving = "fakeZaaktypeWithoutRoles")
                    )
                }
            }
        }

        given("A zaaktype that is set up for zaak creation and a user with only a non-start role for it") {
            stubToday()
            val zaaktype = createZaakType(omschrijving = "fakeZaaktypeWithReadRole")
            stubZaaktypenOfDefaultCatalogus(zaaktype)
            every { loggedInUserInstance.get() } returns createLoggedInUser(
                applicationRolesPerZaaktype = mapOf(zaaktype.omschrijving to setOf("fakeReadRole"))
            )
            every { policyService.readStartrollen() } returns setOf("fakeStartrol")

            `when`("the zaaktypes are listed") {
                val returnedRestZaaktypes = zaaktypeRestService.listZaaktypen()

                then("no zaaktypes are returned, without checking whether the zaaktype is set up for zaak creation") {
                    returnedRestZaaktypes shouldBe emptyList()
                    verify(exactly = 0) { zaaktypeCreationService.isSetUpForZaakCreation(zaaktype) }
                }
            }
        }
    }

    context("Reading the settings of a zaaktype for zaak creation") {
        given(
            """
            A zaaktype that is set up for zaak creation and that the user may start, with vertrouwelijkheidaanduiding
            openbaar, a default groep, a default behandelaar, the KVK koppeling switched on and the BRP koppeling
            switched off
            """
        ) {
            val zaaktype = createZaakType(
                omschrijving = "fakeOfferedZaaktype",
                vertrouwelijkheidaanduiding = VertrouwelijkheidaanduidingEnum.OPENBAAR
            )
            val zaaktypeUuid = zaaktype.url.extractUuid()
            stubZaaktypeInDefaultCatalogus(zaaktype)
            stubZaaktypeSetUpForZaakCreation(zaaktype)
            every { loggedInUserInstance.get() } returns createLoggedInUser(
                applicationRolesPerZaaktype = mapOf(zaaktype.omschrijving to setOf("fakeStartrol"))
            )
            every { policyService.readStartrollen() } returns setOf("fakeStartrol")
            every { zaaktypeConfigurationService.readConfiguration(zaaktypeUuid) } returns createZaaktypeCmmnConfiguration(
                zaaktypeUUID = zaaktypeUuid,
                groupId = "fakeDefaultGroepId",
                defaultBehandelaarId = "fakeDefaultBehandelaarId",
                zaaktypeBetrokkeneParameters = createBetrokkeneKoppelingen(kvkKoppelen = true, brpKoppelen = false)
            )

            `when`("the settings of the zaaktype are read") {
                val restZaaktypeAanmaakInstellingen = zaaktypeRestService.readZaaktype(zaaktypeUuid)

                then("the settings that the Zaak aanmaken form applies are returned") {
                    restZaaktypeAanmaakInstellingen shouldBe RestZaaktypeAanmaakInstellingen(
                        uuid = zaaktypeUuid,
                        omschrijving = "fakeOfferedZaaktype",
                        vertrouwelijkheidaanduiding = RestVertrouwelijkheidaanduiding.OPENBAAR,
                        defaultGroepId = "fakeDefaultGroepId",
                        defaultBehandelaarId = "fakeDefaultBehandelaarId",
                        isKvkKoppelenEnabled = true,
                        isBrpKoppelenEnabled = false
                    )
                }
            }
        }

        given("A zaaktype that the user may not start") {
            val zaaktype = createZaakType(omschrijving = "fakeForbiddenZaaktype")
            stubZaaktypeInDefaultCatalogus(zaaktype)
            every { loggedInUserInstance.get() } returns createLoggedInUser(
                applicationRolesPerZaaktype = mapOf(zaaktype.omschrijving to setOf("fakeReadRole"))
            )
            every { policyService.readStartrollen() } returns setOf("fakeStartrol")

            `when`("the settings of the zaaktype are read") {
                shouldThrow<PolicyException> {
                    zaaktypeRestService.readZaaktype(zaaktype.url.extractUuid())
                }

                then(
                    "the request is refused by the start right, before it is checked whether the zaaktype is " +
                        "offered, and without reading the configuration of the zaaktype"
                ) {
                    verify(exactly = 1) { policyService.readStartrollen() }
                    verify(exactly = 0) {
                        zaaktypeCreationService.isSetUpForZaakCreation(zaaktype)
                        zaaktypeConfigurationService.readConfiguration(zaaktype.url.extractUuid())
                    }
                }
            }
        }

        given("A zaaktype that the user may start, but that is not set up for zaak creation") {
            val zaaktype = createZaakType(omschrijving = "fakeUnreadyZaaktype")
            stubZaaktypeInDefaultCatalogus(zaaktype)
            stubZaaktypeSetUpForZaakCreation(zaaktype, isSetUp = false)
            every { loggedInUserInstance.get() } returns createLoggedInUser(
                applicationRolesPerZaaktype = mapOf(zaaktype.omschrijving to setOf("fakeStartrol"))
            )
            every { policyService.readStartrollen() } returns setOf("fakeStartrol")

            `when`("the settings of the zaaktype are read") {
                val notFoundException = shouldThrow<NotFoundException> {
                    zaaktypeRestService.readZaaktype(zaaktype.url.extractUuid())
                }

                then("the zaaktype is not found, because it is not offered for zaak creation") {
                    notFoundException.message shouldBe
                        "Zaaktype '${zaaktype.url.extractUuid()}' is not offered for zaak creation"
                }
            }
        }

        given("A zaaktype that the user may start, whose einde geldigheid is today") {
            stubToday()
            val zaaktype = createZaakType(
                omschrijving = "fakeEndingZaaktype",
                beginGeldigheid = fakeToday.minusDays(10),
                eindeGeldigheid = fakeToday
            )
            stubZaaktypeInDefaultCatalogus(zaaktype)
            every { loggedInUserInstance.get() } returns createLoggedInUser(
                applicationRolesPerZaaktype = mapOf(zaaktype.omschrijving to setOf("fakeStartrol"))
            )
            every { policyService.readStartrollen() } returns setOf("fakeStartrol")

            `when`("the settings of the zaaktype are read") {
                val notFoundException = shouldThrow<NotFoundException> {
                    zaaktypeRestService.readZaaktype(zaaktype.url.extractUuid())
                }

                then(
                    "the zaaktype is not found, because it is no longer valid on the day of its einde geldigheid, " +
                        "without checking whether it is set up for zaak creation"
                ) {
                    notFoundException.message shouldBe
                        "Zaaktype '${zaaktype.url.extractUuid()}' is not offered for zaak creation"
                    verify(exactly = 0) { zaaktypeCreationService.isSetUpForZaakCreation(zaaktype) }
                }
            }
        }

        given("A zaaktype UUID that is not in the default catalogus") {
            val unknownZaaktypeUuid = UUID.randomUUID()
            every { zaaktypeCreationService.findZaaktypeInDefaultCatalogus(unknownZaaktypeUuid) } returns null

            `when`("the settings of the zaaktype are read") {
                val notFoundException = shouldThrow<NotFoundException> {
                    zaaktypeRestService.readZaaktype(unknownZaaktypeUuid)
                }

                then("the zaaktype is not found") {
                    notFoundException.message shouldBe
                        "Zaaktype '$unknownZaaktypeUuid' is not offered for zaak creation"
                }
            }
        }
    }
})
