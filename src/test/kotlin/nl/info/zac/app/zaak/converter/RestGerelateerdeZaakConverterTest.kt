/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.zaak.converter

import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.generated.GerelateerdeZaak
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.output.createZaakRechten
import nl.info.zac.time.ZacTime
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import nl.info.zac.zaak.model.RelatieType
import java.net.URI
import java.time.LocalDate
import java.util.UUID

class RestGerelateerdeZaakConverterTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest

    val zrcClientService = mockk<ZrcClientService>()
    val ztcClientService = mockk<ZtcClientService>()
    val policyService = mockk<PolicyService>()
    val zaakspecifiekeAutorisatieService = mockk<ZaakspecifiekeAutorisatieService>()
    val converter = RestGerelateerdeZaakConverter(
        zrcClientService = zrcClientService,
        ztcClientService = ztcClientService,
        policyService = policyService,
        zaakspecifiekeAutorisatieService = zaakspecifiekeAutorisatieService
    )

    afterEach {
        checkUnnecessaryStub()
    }

    context("Converting a GerelateerdeZaak to RestGerelateerdeZaak") {
        given("A GerelateerdeZaak with a URL") {
            val fakeZaakUuid = UUID.randomUUID()
            val gerelateerdeZaak = GerelateerdeZaak().apply {
                url = URI("https://example.com/zaak/$fakeZaakUuid")
            }
            val fromZaak = createZaak()
            val zaak = createZaak(
                uuid = fakeZaakUuid,
                registratiedatum = LocalDate.of(2026, 3, 10),
                startDate = LocalDate.of(2026, 2, 1)
            )
            val zaakType = createZaakType()
            val loggedInUser = createLoggedInUser()
            val fromZaakRechten = createZaakRechten()
            every { zrcClientService.readZaak(gerelateerdeZaak.url) } returns zaak
            every { ztcClientService.readZaaktype(zaak.zaaktype) } returns zaakType
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns emptyList()
            every {
                policyService.readZaakRechten(
                    zaak = zaak,
                    zaaktype = zaakType,
                    loggedInUser = loggedInUser,
                    zaakAutorisatieGegevens = any()
                )
            } returns createZaakRechten()

            `when`("convert is called with the GerelateerdeZaak and loggedInUser") {
                val result = converter.convert(fromZaak, fromZaakRechten, gerelateerdeZaak, loggedInUser)

                then("the result has relatieType GERELATEERD") {
                    result.relatieType shouldBe RelatieType.GERELATEERD
                }

                then("the result has the correct identificatie") {
                    result.identificatie shouldBe zaak.identificatie
                }

                then("the result has the startdatum of the gerelateerde zaak") {
                    result.startdatum shouldBe zaak.startdatum
                }

                then("the result has the omschrijving of the gerelateerde zaak") {
                    result.omschrijving shouldBe zaak.omschrijving
                }
            }
        }
    }

    context("Determining ontkoppelen permission for a gerelateerde zaak") {
        given("relatieType GERELATEERD with koppelen on source and lezen on linked zaak") {
            val fromZaak = createZaak()
            val gerelateerdeZaak = createZaak()
            val zaakType = createZaakType()
            val loggedInUser = createLoggedInUser()
            val fromZaakRechten = createZaakRechten(koppelen = true)
            every { ztcClientService.readZaaktype(gerelateerdeZaak.zaaktype) } returns zaakType
            every { zrcClientService.listZaakeigenschappen(gerelateerdeZaak.uuid) } returns emptyList()
            every {
                policyService.readZaakRechten(
                    zaak = gerelateerdeZaak,
                    zaaktype = zaakType,
                    loggedInUser = loggedInUser,
                    zaakAutorisatieGegevens = any()
                )
            } returns createZaakRechten(lezen = true)

            `when`("convert is called") {
                val result = converter.convert(
                    fromZaak = fromZaak,
                    fromZaakRechten = fromZaakRechten,
                    gerelateerdeZaak = gerelateerdeZaak,
                    loggedInUser = loggedInUser,
                    relatieType = RelatieType.GERELATEERD
                )

                then("ontkoppelen is true") {
                    result.canOntkoppelen shouldBe true
                }
            }
        }

        given("relatieType GERELATEERD without koppelen on source zaak") {
            val fromZaak = createZaak()
            val gerelateerdeZaak = createZaak()
            val zaakType = createZaakType()
            val loggedInUser = createLoggedInUser()
            val fromZaakRechten = createZaakRechten(koppelen = false)
            every { ztcClientService.readZaaktype(gerelateerdeZaak.zaaktype) } returns zaakType
            every { zrcClientService.listZaakeigenschappen(gerelateerdeZaak.uuid) } returns emptyList()
            every {
                policyService.readZaakRechten(
                    zaak = gerelateerdeZaak,
                    zaaktype = zaakType,
                    loggedInUser = loggedInUser,
                    zaakAutorisatieGegevens = any()
                )
            } returns createZaakRechten(lezen = true)

            `when`("convert is called") {
                val result = converter.convert(
                    fromZaak = fromZaak,
                    fromZaakRechten = fromZaakRechten,
                    gerelateerdeZaak = gerelateerdeZaak,
                    loggedInUser = loggedInUser,
                    relatieType = RelatieType.GERELATEERD
                )

                then("ontkoppelen is false") {
                    result.canOntkoppelen shouldBe false
                }
            }
        }

        given("relatieType GERELATEERD without lezen on linked zaak") {
            val fromZaak = createZaak()
            val gerelateerdeZaak = createZaak()
            val zaakType = createZaakType()
            val loggedInUser = createLoggedInUser()
            val fromZaakRechten = createZaakRechten(koppelen = true)
            every { ztcClientService.readZaaktype(gerelateerdeZaak.zaaktype) } returns zaakType
            every { zrcClientService.listZaakeigenschappen(gerelateerdeZaak.uuid) } returns emptyList()
            every {
                policyService.readZaakRechten(
                    zaak = gerelateerdeZaak,
                    zaaktype = zaakType,
                    loggedInUser = loggedInUser,
                    zaakAutorisatieGegevens = any()
                )
            } returns createZaakRechten(lezen = false)

            `when`("convert is called") {
                val result = converter.convert(
                    fromZaak = fromZaak,
                    fromZaakRechten = fromZaakRechten,
                    gerelateerdeZaak = gerelateerdeZaak,
                    loggedInUser = loggedInUser,
                    relatieType = RelatieType.GERELATEERD
                )

                then("ontkoppelen is false") {
                    result.canOntkoppelen shouldBe false
                }

                then("the startdatum is not shown, because the user may not read the gerelateerde zaak") {
                    result.startdatum shouldBe null
                }
            }
        }

        given("relatieType HOOFDZAAK with koppelen on both zaken and both open") {
            val fromZaak = createZaak()
            val gerelateerdeZaak = createZaak()
            val zaakType = createZaakType()
            val loggedInUser = createLoggedInUser()
            val fromZaakRechten = createZaakRechten(koppelen = true)
            every { ztcClientService.readZaaktype(gerelateerdeZaak.zaaktype) } returns zaakType
            every { zrcClientService.listZaakeigenschappen(gerelateerdeZaak.uuid) } returns emptyList()
            every {
                policyService.readZaakRechten(
                    zaak = gerelateerdeZaak,
                    zaaktype = zaakType,
                    loggedInUser = loggedInUser,
                    zaakAutorisatieGegevens = any()
                )
            } returns createZaakRechten(koppelen = true)

            `when`("convert is called") {
                val result = converter.convert(
                    fromZaak = fromZaak,
                    fromZaakRechten = fromZaakRechten,
                    gerelateerdeZaak = gerelateerdeZaak,
                    loggedInUser = loggedInUser,
                    relatieType = RelatieType.HOOFDZAAK
                )

                then("ontkoppelen is true") {
                    result.canOntkoppelen shouldBe true
                }
            }
        }

        given("relatieType HOOFDZAAK without koppelen on source zaak") {
            val fromZaak = createZaak()
            val gerelateerdeZaak = createZaak()
            val zaakType = createZaakType()
            val loggedInUser = createLoggedInUser()
            val fromZaakRechten = createZaakRechten(koppelen = false)
            every { ztcClientService.readZaaktype(gerelateerdeZaak.zaaktype) } returns zaakType
            every { zrcClientService.listZaakeigenschappen(gerelateerdeZaak.uuid) } returns emptyList()
            every {
                policyService.readZaakRechten(
                    zaak = gerelateerdeZaak,
                    zaaktype = zaakType,
                    loggedInUser = loggedInUser,
                    zaakAutorisatieGegevens = any()
                )
            } returns createZaakRechten(koppelen = true)

            `when`("convert is called") {
                val result = converter.convert(
                    fromZaak = fromZaak,
                    fromZaakRechten = fromZaakRechten,
                    gerelateerdeZaak = gerelateerdeZaak,
                    loggedInUser = loggedInUser,
                    relatieType = RelatieType.HOOFDZAAK
                )

                then("ontkoppelen is false") {
                    result.canOntkoppelen shouldBe false
                }
            }
        }

        given("relatieType HOOFDZAAK without koppelen on linked zaak") {
            val fromZaak = createZaak()
            val gerelateerdeZaak = createZaak()
            val zaakType = createZaakType()
            val loggedInUser = createLoggedInUser()
            val fromZaakRechten = createZaakRechten(koppelen = true)
            every { ztcClientService.readZaaktype(gerelateerdeZaak.zaaktype) } returns zaakType
            every { zrcClientService.listZaakeigenschappen(gerelateerdeZaak.uuid) } returns emptyList()
            every {
                policyService.readZaakRechten(
                    zaak = gerelateerdeZaak,
                    zaaktype = zaakType,
                    loggedInUser = loggedInUser,
                    zaakAutorisatieGegevens = any()
                )
            } returns createZaakRechten(koppelen = false)

            `when`("convert is called") {
                val result = converter.convert(
                    fromZaak = fromZaak,
                    fromZaakRechten = fromZaakRechten,
                    gerelateerdeZaak = gerelateerdeZaak,
                    loggedInUser = loggedInUser,
                    relatieType = RelatieType.HOOFDZAAK
                )

                then("ontkoppelen is false") {
                    result.canOntkoppelen shouldBe false
                }
            }
        }

        given("relatieType HOOFDZAAK with source zaak open and linked zaak closed") {
            val fromZaak = createZaak()
            val gerelateerdeZaak = createZaak(endDate = ZacTime.today())
            val zaakType = createZaakType()
            val loggedInUser = createLoggedInUser()
            val fromZaakRechten = createZaakRechten(koppelen = true)
            every { ztcClientService.readZaaktype(gerelateerdeZaak.zaaktype) } returns zaakType
            every { zrcClientService.listZaakeigenschappen(gerelateerdeZaak.uuid) } returns emptyList()
            every {
                policyService.readZaakRechten(
                    zaak = gerelateerdeZaak,
                    zaaktype = zaakType,
                    loggedInUser = loggedInUser,
                    zaakAutorisatieGegevens = any()
                )
            } returns createZaakRechten(koppelen = true)

            `when`("convert is called") {
                val result = converter.convert(
                    fromZaak = fromZaak,
                    fromZaakRechten = fromZaakRechten,
                    gerelateerdeZaak = gerelateerdeZaak,
                    loggedInUser = loggedInUser,
                    relatieType = RelatieType.HOOFDZAAK
                )

                then("ontkoppelen is false") {
                    result.canOntkoppelen shouldBe false
                }
            }
        }

        given("relatieType HOOFDZAAK with both zaken closed") {
            val fromZaak = createZaak(endDate = ZacTime.today())
            val gerelateerdeZaak = createZaak(endDate = ZacTime.today())
            val zaakType = createZaakType()
            val loggedInUser = createLoggedInUser()
            val fromZaakRechten = createZaakRechten(koppelen = true)
            every { ztcClientService.readZaaktype(gerelateerdeZaak.zaaktype) } returns zaakType
            every { zrcClientService.listZaakeigenschappen(gerelateerdeZaak.uuid) } returns emptyList()
            every {
                policyService.readZaakRechten(
                    zaak = gerelateerdeZaak,
                    zaaktype = zaakType,
                    loggedInUser = loggedInUser,
                    zaakAutorisatieGegevens = any()
                )
            } returns createZaakRechten(koppelen = true)

            `when`("convert is called") {
                val result = converter.convert(
                    fromZaak = fromZaak,
                    fromZaakRechten = fromZaakRechten,
                    gerelateerdeZaak = gerelateerdeZaak,
                    loggedInUser = loggedInUser,
                    relatieType = RelatieType.HOOFDZAAK
                )

                then("ontkoppelen is true") {
                    result.canOntkoppelen shouldBe true
                }
            }
        }

        given("relatieType DEELZAAK with koppelen on both zaken and both open") {
            val fromZaak = createZaak()
            val gerelateerdeZaak = createZaak()
            val zaakType = createZaakType()
            val loggedInUser = createLoggedInUser()
            val fromZaakRechten = createZaakRechten(koppelen = true)
            every { ztcClientService.readZaaktype(gerelateerdeZaak.zaaktype) } returns zaakType
            every { zrcClientService.listZaakeigenschappen(gerelateerdeZaak.uuid) } returns emptyList()
            every {
                policyService.readZaakRechten(
                    zaak = gerelateerdeZaak,
                    zaaktype = zaakType,
                    loggedInUser = loggedInUser,
                    zaakAutorisatieGegevens = any()
                )
            } returns createZaakRechten(koppelen = true)

            `when`("convert is called") {
                val result = converter.convert(
                    fromZaak = fromZaak,
                    fromZaakRechten = fromZaakRechten,
                    gerelateerdeZaak = gerelateerdeZaak,
                    loggedInUser = loggedInUser,
                    relatieType = RelatieType.DEELZAAK
                )

                then("ontkoppelen is true") {
                    result.canOntkoppelen shouldBe true
                }
            }
        }

        given("an unsupported relatieType") {
            val fromZaak = createZaak()
            val gerelateerdeZaak = createZaak()
            val zaakType = createZaakType()
            val loggedInUser = createLoggedInUser()
            val fromZaakRechten = createZaakRechten(koppelen = true)
            every { ztcClientService.readZaaktype(gerelateerdeZaak.zaaktype) } returns zaakType
            every { zrcClientService.listZaakeigenschappen(gerelateerdeZaak.uuid) } returns emptyList()
            every {
                policyService.readZaakRechten(
                    zaak = gerelateerdeZaak,
                    zaaktype = zaakType,
                    loggedInUser = loggedInUser,
                    zaakAutorisatieGegevens = any()
                )
            } returns createZaakRechten(koppelen = true)

            `when`("convert is called with relatieType VERVOLG") {
                val result = converter.convert(
                    fromZaak = fromZaak,
                    fromZaakRechten = fromZaakRechten,
                    gerelateerdeZaak = gerelateerdeZaak,
                    loggedInUser = loggedInUser,
                    relatieType = RelatieType.VERVOLG
                )

                then("ontkoppelen is false") {
                    result.canOntkoppelen shouldBe false
                }
            }
        }
    }
})
