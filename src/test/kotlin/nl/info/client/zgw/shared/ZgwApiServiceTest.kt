/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.shared

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObject
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObjectCreateLockRequest
import nl.info.client.zgw.drc.model.createGebruiksrechten
import nl.info.client.zgw.drc.model.generated.Gebruiksrechten
import nl.info.client.zgw.model.createMedewerkerIdentificatie
import nl.info.client.zgw.model.createResultaat
import nl.info.client.zgw.model.createRolMedewerker
import nl.info.client.zgw.model.createRolNatuurlijkPersoon
import nl.info.client.zgw.model.createRolOrganisatorischeEenheid
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.model.createZaakInformatieobjectForReads
import nl.info.client.zgw.shared.exception.MultipleBehandelaarRolesException
import nl.info.client.zgw.shared.exception.StatusTypeNotFoundException
import nl.info.client.zgw.shared.model.Results
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.RolListParameters
import nl.info.client.zgw.zrc.model.generated.BetrokkeneTypeEnum
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.model.generated.ZaakAfsluiten
import nl.info.client.zgw.zrc.model.generated.ZaakEigenschap
import nl.info.client.zgw.zrc.model.generated.ZaakInformatieObjectRequest
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.exception.RoltypeNotFoundException
import nl.info.client.zgw.ztc.model.createBehandelaarRolType
import nl.info.client.zgw.ztc.model.createBrondatumArchiefprocedure
import nl.info.client.zgw.ztc.model.createResultaatType
import nl.info.client.zgw.ztc.model.createRolType
import nl.info.client.zgw.ztc.model.createStatusType
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.client.zgw.ztc.model.createZaakspecifiekGeautoriseerdeMedewerkerRolType
import nl.info.client.zgw.ztc.model.generated.AfleidingswijzeEnum
import nl.info.client.zgw.ztc.model.generated.Eigenschap
import nl.info.client.zgw.ztc.model.generated.OmschrijvingGeneriekEnum
import nl.info.zac.exception.ErrorCode
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.exception.NotSupportedException
import nl.info.zac.log.LogCapture
import nl.info.zac.time.ZacTime
import java.net.URI
import java.time.LocalDate
import java.util.UUID
import java.util.logging.Level

@Suppress("LargeClass")
class ZgwApiServiceTest : BehaviorSpec({
    val ztcClientService = mockk<ZtcClientService>()
    val zrcClientService = mockk<ZrcClientService>()
    val drcClientService = mockk<DrcClientService>()
    val zgwApiService = ZgwApiService(
        ztcClientService,
        zrcClientService,
        drcClientService
    )

    afterEach {
        checkUnnecessaryStub()
    }

    context("Creating a zaak") {
        given("Zaak input data and a zaaktype with a doorlooptijd and no servicenorm was ever set") {
            val zaakType = createZaakType(doorloopTijd = "P5D")
            val zaak = createZaak(
                startDate = LocalDate.of(1975, 12, 5),
                zaaktypeUri = zaakType.url
            )
            val createdZaak = createZaak()
            val zaakSlot = slot<Zaak>()
            every { ztcClientService.readZaaktype(zaak.zaaktype) } returns zaakType
            every { zrcClientService.createZaak(capture(zaakSlot)) } returns createdZaak

            `when`("a zaak is created") {
                val returnedZaak = zgwApiService.createZaak(zaak)

                then("the zaak is created in the ZGW API with the correct 'uiterlijke einddatum afdoening'") {
                    returnedZaak shouldBe createdZaak
                    with(zaakSlot.captured) {
                        this.identificatie shouldBe zaak.identificatie
                        this.zaaktype shouldBe zaakType.url
                        // the doorlooptijd is 5 days, so the uiterlijkeEinddatumAfdoening should be 5 days
                        // after the start date
                        this.uiterlijkeEinddatumAfdoening shouldBe LocalDate.of(1975, 12, 10)
                        // the zaaktype has no 'servicenorm' so the einddatumGepland should be null
                        this.einddatumGepland shouldBe null
                    }
                }
            }
        }
        given("Zaak input data and a zaaktype with a doorlooptijd and a servicenorm is set") {
            val zaakType = createZaakType(
                doorloopTijd = "P5D",
                servicenorm = "P10D"
            )
            val zaak = createZaak(
                startDate = LocalDate.of(1975, 12, 5),
                zaaktypeUri = zaakType.url
            )
            val createdZaak = createZaak()
            val zaakSlot = slot<Zaak>()
            every { ztcClientService.readZaaktype(zaak.zaaktype) } returns zaakType
            every { zrcClientService.createZaak(capture(zaakSlot)) } returns createdZaak

            `when`("a zaak is created") {
                val returnedZaak = zgwApiService.createZaak(zaak)

                then("the zaak is created in the ZGW API with the correct 'uiterlijke einddatum afdoening'") {
                    returnedZaak shouldBe createdZaak
                    with(zaakSlot.captured) {
                        this.identificatie shouldBe zaak.identificatie
                        this.zaaktype shouldBe zaakType.url
                        // the doorlooptijd is 5 days, so the uiterlijkeEinddatumAfdoening should be 5 days
                        // after the start date
                        this.uiterlijkeEinddatumAfdoening shouldBe LocalDate.of(1975, 12, 10)
                        // the servicenorm is 10 days, so the einddatumGepland should be 10 days
                        // after the start date
                        this.einddatumGepland shouldBe LocalDate.of(1975, 12, 15)
                    }
                }
            }
        }
    }

    context("Finding a BehandelaarMedewerkerRole for zaak") {
        given("A zaak with a behandelaar medewerker role") {
            val zaak = createZaak()
            val rolMedewerker = createRolMedewerker(zaakURI = zaak.url)
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns listOf(
                createRolType(
                    omschrijving = ZgwApiService.ROLTYPE_OMSCHRIJVING_BEHANDELAAR,
                    omschrijvingGeneriek = OmschrijvingGeneriekEnum.BEHANDELAAR
                )
            )
            every { zrcClientService.listRollen(any<RolListParameters>()) } returns Results(listOf(rolMedewerker), 1)

            `when`("the behandelaar medewerker rol is requested") {
                val rolMedewerker = zgwApiService.findBehandelaarMedewerkerRoleForZaak(zaak)

                then("the behandelaar medewerker role should be returned") {
                    rolMedewerker shouldNotBe null
                    with(rolMedewerker!!) {
                        this.zaak shouldBe zaak.url
                        this.betrokkeneIdentificatie shouldBe rolMedewerker.betrokkeneIdentificatie
                        this.identificatienummer shouldBe rolMedewerker.identificatienummer
                        this.naam shouldBe rolMedewerker.naam
                    }
                }
            }
        }
        given("A zaak with a behandelaar medewerker role without a betrokkene identificatie") {
            val zaak = createZaak()
            val rolMedewerker = createRolMedewerker(
                zaakURI = zaak.url,
                // in the ZGW API it is possible (strangely enough) to have a rol-medewerker object
                // without a medewerker and this also happens in practise in some circumstances
                medewerkerIdentificatie = null
            )
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns listOf(
                createRolType(
                    omschrijving = ZgwApiService.ROLTYPE_OMSCHRIJVING_BEHANDELAAR,
                    omschrijvingGeneriek = OmschrijvingGeneriekEnum.BEHANDELAAR
                )
            )
            every { zrcClientService.listRollen(any<RolListParameters>()) } returns Results(listOf(rolMedewerker), 1)

            `when`("the behandelaar medewerker rol is requested") {
                val rolMedewerker = zgwApiService.findBehandelaarMedewerkerRoleForZaak(zaak)

                then("a behandelaar medewerker role without a betrokkene identificatie should be returned") {
                    rolMedewerker shouldNotBe null
                    with(rolMedewerker!!) {
                        this.zaak shouldBe zaak.url
                        this.betrokkeneIdentificatie shouldBe null
                        this.identificatienummer shouldBe null
                        this.naam shouldBe rolMedewerker.naam
                    }
                }
            }
        }
        given("A zaak with multiple behandelaar medewerker roles") {
            val zaak = createZaak()
            val rolMedewerker = createRolMedewerker(zaakURI = zaak.url)
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns listOf(
                createRolType(
                    omschrijving = ZgwApiService.ROLTYPE_OMSCHRIJVING_BEHANDELAAR,
                    omschrijvingGeneriek = OmschrijvingGeneriekEnum.BEHANDELAAR
                )
            )
            every {
                zrcClientService.listRollen(any<RolListParameters>())
            } returns Results(listOf(rolMedewerker, rolMedewerker), 2)

            `when`("the behandelaar medewerker rol is requested") {
                val multipleBehandelaarRolesException = shouldThrow<MultipleBehandelaarRolesException> {
                    zgwApiService.findBehandelaarMedewerkerRoleForZaak(zaak)
                }

                then("an exception should be thrown") {
                    multipleBehandelaarRolesException.message shouldBe
                        "More than one behandelaar role found for zaak with identificatie '${zaak.identificatie}' and UUID: '${zaak.uuid}' (count: 2)"
                }
            }
        }
    }

    context("Finding a group for zaak") {
        given("A zaak with a group") {
            val zaak = createZaak()
            val rolOrganisatorischeEenheid = createRolOrganisatorischeEenheid(zaakURI = zaak.url)
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns listOf(
                createRolType(
                    omschrijving = ZgwApiService.ROLTYPE_OMSCHRIJVING_BEHANDELAAR,
                    omschrijvingGeneriek = OmschrijvingGeneriekEnum.BEHANDELAAR
                )
            )
            every { zrcClientService.listRollen(any<RolListParameters>()) } returns Results(
                listOf(
                    rolOrganisatorischeEenheid
                ),
                1
            )

            `when`("the group is requested") {
                val group = zgwApiService.findGroepForZaak(zaak)

                then("the group should be returned") {
                    group shouldNotBe null
                    with(group!!) {
                        this.zaak shouldBe zaak.url
                        this.identificatienummer shouldBe rolOrganisatorischeEenheid.identificatienummer
                        this.naam shouldBe rolOrganisatorischeEenheid.naam
                    }
                }
            }
        }
        given("A zaaktype without a behandelaar role type") {
            val zaak = createZaak()
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns emptyList()

            `when`("the group is requested") {
                val group = zgwApiService.findGroepForZaak(zaak)

                then("no group should be returned") {
                    group shouldBe null
                }
            }
        }
        given("A zaak without a group") {
            val zaak = createZaak()
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns listOf(
                createRolType(
                    omschrijving = ZgwApiService.ROLTYPE_OMSCHRIJVING_BEHANDELAAR,
                    omschrijvingGeneriek = OmschrijvingGeneriekEnum.BEHANDELAAR
                )
            )
            every { zrcClientService.listRollen(any<RolListParameters>()) } returns Results(emptyList(), 0)

            `when`("the group is requested") {
                val group = zgwApiService.findGroepForZaak(zaak)

                then("no group should be returned") {
                    group shouldBe null
                }
            }
        }
    }

    context("Finding an initiator role for zaak") {
        given("A zaak with an initiator") {
            val zaak = createZaak()
            val rolMedewerker = createRolNatuurlijkPersoon(zaakURI = zaak.url)
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.INITIATOR)
            } returns listOf(createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.INITIATOR))
            every { zrcClientService.listRollen(any<RolListParameters>()) } returns Results(listOf(rolMedewerker), 1)

            `when`("the initiator is requested") {
                val initiator = zgwApiService.findInitiatorRoleForZaak(zaak)

                then("the initiator should be returned") {
                    initiator shouldNotBe null
                    with(initiator!!) {
                        this.zaak shouldBe zaak.url
                        this.identificatienummer shouldBe rolMedewerker.identificatienummer
                        this.naam shouldBe rolMedewerker.naam
                    }
                }
            }
        }
        given("A zaak without an initiator") {
            val zaak = createZaak()
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.INITIATOR)
            } returns listOf(createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.INITIATOR))
            every { zrcClientService.listRollen(any<RolListParameters>()) } returns Results(emptyList(), 0)

            `when`("the initiator is requested") {
                val initiator = zgwApiService.findInitiatorRoleForZaak(zaak)

                then("the initiator should be returned") {
                    initiator shouldBe null
                }
            }
        }
        given("A zaak with multiple initiator roles") {
            val zaak = createZaak()
            val rolMedewerker = createRolNatuurlijkPersoon(zaakURI = zaak.url)
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.INITIATOR)
            } returns listOf(createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.INITIATOR))
            every {
                zrcClientService.listRollen(any<RolListParameters>())
            } returns Results(listOf(rolMedewerker, rolMedewerker), 2)

            `when`("the initiator is requested") {
                val exception = shouldThrow<IllegalStateException> { zgwApiService.findInitiatorRoleForZaak(zaak) }

                then("an exception should be thrown") {
                    exception.message shouldBe "More than one initiator role found for zaak with UUID: '${zaak.uuid}' (count: 2)"
                }
            }
        }
    }

    context("Finding roles for a zaak whose zaaktype defines a roltype more than once") {
        given("A zaaktype with two initiator roltypen, and an initiator role of the first one") {
            val zaak = createZaak()
            val firstInitiatorRolType = createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.INITIATOR)
            val initiatorRole = createRolNatuurlijkPersoon(zaakURI = zaak.url)
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.INITIATOR)
            } returns listOf(firstInitiatorRolType, createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.INITIATOR))
            every {
                zrcClientService.listRollen(any<RolListParameters>())
            } returns Results(listOf(initiatorRole), 1)

            `when`("the initiator is requested") {
                val records = LogCapture(ZgwApiService::class).use { logCapture ->
                    zgwApiService.findInitiatorRoleForZaak(zaak) shouldBe initiatorRole
                    logCapture.records
                }

                then("the role of the first roltype is returned, and a warning names the zaaktype") {
                    with(records.single { it.fields["event"] == "MultipleRoltypenForZaaktype" }) {
                        level shouldBe Level.WARNING
                        fields["zaaktypeUri"] shouldBe zaak.zaaktype.toString()
                        fields["omschrijvingGeneriek"] shouldBe "initiator"
                    }
                }
            }
        }

        given("A zaaktype with two behandelaar roltypen, and a behandelaar role of the first one") {
            val zaak = createZaak()
            val firstBehandelaarRolType = createRolType(
                omschrijving = ZgwApiService.ROLTYPE_OMSCHRIJVING_BEHANDELAAR,
                omschrijvingGeneriek = OmschrijvingGeneriekEnum.BEHANDELAAR
            )
            val behandelaarRole = createRolMedewerker(zaakURI = zaak.url)
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns listOf(
                firstBehandelaarRolType,
                createRolType(
                    omschrijving = ZgwApiService.ROLTYPE_OMSCHRIJVING_BEHANDELAAR,
                    omschrijvingGeneriek = OmschrijvingGeneriekEnum.BEHANDELAAR
                )
            )
            every {
                zrcClientService.listRollen(any<RolListParameters>())
            } returns Results(listOf(behandelaarRole), 1)

            `when`("the behandelaar medewerker role is requested") {
                val records = LogCapture(ZgwApiService::class).use { logCapture ->
                    zgwApiService.findBehandelaarMedewerkerRoleForZaak(zaak) shouldBe behandelaarRole
                    logCapture.records
                }

                then("the role of the first roltype is returned, and a warning names the zaaktype") {
                    with(records.single { it.fields["event"] == "MultipleRoltypenForZaaktype" }) {
                        level shouldBe Level.WARNING
                        fields["omschrijvingGeneriek"] shouldBe "behandelaar"
                    }
                }
            }
        }
    }

    context("Finding roles for zaak using a pre-fetched role list") {
        given("A zaak with a group, a behandelaar, and an initiator, and their pre-fetched roles") {
            val zaak = createZaak()
            val behandelaarRolType = createRolType(
                omschrijving = ZgwApiService.ROLTYPE_OMSCHRIJVING_BEHANDELAAR,
                omschrijvingGeneriek = OmschrijvingGeneriekEnum.BEHANDELAAR
            )
            val initiatorRolType = createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.INITIATOR)
            val rolOrganisatorischeEenheid = createRolOrganisatorischeEenheid(zaakURI = zaak.url, rolType = behandelaarRolType)
            val rolMedewerker = createRolMedewerker(zaakURI = zaak.url, rolType = behandelaarRolType)
            val rolNatuurlijkPersoon = createRolNatuurlijkPersoon(zaakURI = zaak.url, rolType = initiatorRolType)
            val roles = listOf(rolOrganisatorischeEenheid, rolMedewerker, rolNatuurlijkPersoon)
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns listOf(behandelaarRolType)
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.INITIATOR)
            } returns listOf(initiatorRolType)

            `when`("the group, behandelaar medewerker, and initiator are requested using the pre-fetched roles") {
                val group = zgwApiService.findGroepForZaak(zaak, roles)
                val behandelaar = zgwApiService.findBehandelaarMedewerkerRoleForZaak(zaak, roles)
                val initiator = zgwApiService.findInitiatorRoleForZaak(zaak, roles)

                then("the group, behandelaar medewerker, and initiator are resolved from the pre-fetched list") {
                    group shouldNotBe null
                    group!!.identificatienummer shouldBe rolOrganisatorischeEenheid.identificatienummer
                    behandelaar shouldNotBe null
                    behandelaar!!.identificatienummer shouldBe rolMedewerker.identificatienummer
                    initiator shouldNotBe null
                    initiator!!.identificatienummer shouldBe rolNatuurlijkPersoon.identificatienummer
                }

                then("no additional role list HTTP call is made") {
                    verify(exactly = 0) { zrcClientService.listRollen(any<RolListParameters>()) }
                }
            }
        }
        given("A zaak with a pre-fetched role list that contains no matching roles") {
            val zaak = createZaak()
            val behandelaarRolType = createRolType(
                omschrijving = ZgwApiService.ROLTYPE_OMSCHRIJVING_BEHANDELAAR,
                omschrijvingGeneriek = OmschrijvingGeneriekEnum.BEHANDELAAR
            )
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns listOf(behandelaarRolType)

            `when`("the group is requested using an empty pre-fetched role list") {
                val group = zgwApiService.findGroepForZaak(zaak, emptyList())

                then("no group is returned and no additional role list HTTP call is made") {
                    group shouldBe null
                    verify(exactly = 0) { zrcClientService.listRollen(any<RolListParameters>()) }
                }
            }
        }
    }

    context("Reading the behandelaar roltype of a zaaktype") {
        given("a zaaktype that defines the behandelaar roltype") {
            val zaakType = createZaakType()
            val behandelaarRolType = createBehandelaarRolType(zaakTypeUri = zaakType.url)
            every {
                ztcClientService.readRoltype(
                    zaakType.url,
                    OmschrijvingGeneriekEnum.BEHANDELAAR,
                    ZgwApiService.ROLTYPE_OMSCHRIJVING_BEHANDELAAR
                )
            } returns behandelaarRolType

            `when`("the behandelaar roltype is read") {
                val rolType = zgwApiService.readBehandelaarRoltype(zaakType.url)

                then("the roltype carrying the behandelaar omschrijving is returned") {
                    rolType shouldBe behandelaarRolType
                }
            }
        }

        given("a zaaktype that does not define the behandelaar roltype") {
            val zaakType = createZaakType()
            every {
                ztcClientService.readRoltype(
                    zaakType.url,
                    OmschrijvingGeneriekEnum.BEHANDELAAR,
                    ZgwApiService.ROLTYPE_OMSCHRIJVING_BEHANDELAAR
                )
            } throws RoltypeNotFoundException("fakeRoltypeNotFoundMessage")

            `when`("the behandelaar roltype is read") {
                val roltypeNotFoundException = shouldThrow<RoltypeNotFoundException> {
                    zgwApiService.readBehandelaarRoltype(zaakType.url)
                }

                then("the caller is told that the zaaktype has no behandelaar roltype") {
                    roltypeNotFoundException.message shouldBe "fakeRoltypeNotFoundMessage"
                }
            }
        }
    }

    context("Finding the zaakspecifiek geautoriseerde medewerker roltype of a zaaktype") {
        given("a zaaktype defining both the behandelaar and the zaakspecifiek geautoriseerde medewerker roltype") {
            val zaak = createZaak()
            val zaakspecifiekGeautoriseerdeMedewerkerRolType =
                createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaak.zaaktype)
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns listOf(
                createBehandelaarRolType(zaakTypeUri = zaak.zaaktype),
                zaakspecifiekGeautoriseerdeMedewerkerRolType
            )

            `when`("the zaakspecifiek geautoriseerde medewerker roltype is requested") {
                val rolType = zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaak.zaaktype)

                then("it is told apart from the behandelaar roltype by its omschrijving") {
                    rolType shouldBe zaakspecifiekGeautoriseerdeMedewerkerRolType
                }
            }
        }

        given("a zaaktype that is not zaakspecifiek autoriseerbaar and only defines the behandelaar roltype") {
            val zaak = createZaak()
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns listOf(createBehandelaarRolType(zaakTypeUri = zaak.zaaktype))

            `when`("the zaakspecifiek geautoriseerde medewerker roltype is requested") {
                val rolType = zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaak.zaaktype)

                then("no roltype is found") {
                    rolType shouldBe null
                }
            }
        }
    }

    context("Listing the zaakspecifiek geautoriseerde medewerkers of a zaak") {
        given("pre-fetched rollen holding an individually authorised medewerker, a behandelaar and a groep") {
            val zaak = createZaak()
            val behandelaarRolType = createBehandelaarRolType(zaakTypeUri = zaak.zaaktype)
            val zaakspecifiekGeautoriseerdeMedewerkerRolType =
                createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaak.zaaktype)
            val zaakspecifiekGeautoriseerdeMedewerkerRol = createRolMedewerker(
                zaakURI = zaak.url,
                rolType = zaakspecifiekGeautoriseerdeMedewerkerRolType,
                medewerkerIdentificatie = createMedewerkerIdentificatie(
                    identificatie = "fakeGeautoriseerdeMedewerkerId"
                )
            )
            val rollen = listOf(
                createRolOrganisatorischeEenheid(zaakURI = zaak.url, rolType = behandelaarRolType),
                createRolMedewerker(zaakURI = zaak.url, rolType = behandelaarRolType),
                zaakspecifiekGeautoriseerdeMedewerkerRol
            )
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns listOf(behandelaarRolType, zaakspecifiekGeautoriseerdeMedewerkerRolType)

            `when`("the individually authorised medewerkers are listed from the pre-fetched rollen") {
                val rolMedewerkers =
                    zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)

                then("only the medewerker holding that roltype is returned") {
                    rolMedewerkers shouldContainExactly listOf(zaakspecifiekGeautoriseerdeMedewerkerRol)
                }

                and("the rollen of the zaak are not fetched again") {
                    verify(exactly = 0) { zrcClientService.listRollen(any<RolListParameters>()) }
                }
            }
        }

        given("a zaak with an individually authorised medewerker whose rollen are not pre-fetched") {
            val zaak = createZaak()
            val zaakspecifiekGeautoriseerdeMedewerkerRolType =
                createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaak.zaaktype)
            val zaakspecifiekGeautoriseerdeMedewerkerRol = createRolMedewerker(
                zaakURI = zaak.url,
                rolType = zaakspecifiekGeautoriseerdeMedewerkerRolType
            )
            val rolListParametersSlot = slot<RolListParameters>()
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns listOf(zaakspecifiekGeautoriseerdeMedewerkerRolType)
            every {
                zrcClientService.listRollen(capture(rolListParametersSlot))
            } returns Results(listOf(zaakspecifiekGeautoriseerdeMedewerkerRol), 1)

            `when`("the individually authorised medewerkers are listed") {
                val rolMedewerkers = zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak)

                then("they are fetched for that roltype and for medewerker betrokkenen only") {
                    rolMedewerkers shouldContainExactly listOf(zaakspecifiekGeautoriseerdeMedewerkerRol)
                    with(rolListParametersSlot.captured) {
                        this.zaak shouldBe zaak.url
                        roltype shouldBe zaakspecifiekGeautoriseerdeMedewerkerRolType.url
                        betrokkeneType shouldBe BetrokkeneTypeEnum.MEDEWERKER.toString()
                    }
                }
            }
        }

        given("a zaak whose zaaktype has no zaakspecifiek geautoriseerde medewerker roltype") {
            val zaak = createZaak()
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns listOf(createBehandelaarRolType(zaakTypeUri = zaak.zaaktype))

            `when`("the individually authorised medewerkers are listed") {
                val rolMedewerkers = zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak)

                then("no medewerkers are returned and no rollen are fetched") {
                    rolMedewerkers.shouldBeEmpty()
                    verify(exactly = 0) { zrcClientService.listRollen(any<RolListParameters>()) }
                }
            }
        }
    }

    context("Listing the behandelaar medewerkers of a zaak") {
        given("pre-fetched rollen holding one behandelaar medewerker, a groep and an individually authorised medewerker") {
            val zaak = createZaak()
            val behandelaarRolType = createBehandelaarRolType(zaakTypeUri = zaak.zaaktype)
            val zaakspecifiekGeautoriseerdeMedewerkerRolType =
                createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaak.zaaktype)
            val behandelaarRol = createRolMedewerker(zaakURI = zaak.url, rolType = behandelaarRolType)
            val rollen = listOf(
                createRolOrganisatorischeEenheid(zaakURI = zaak.url, rolType = behandelaarRolType),
                behandelaarRol,
                createRolMedewerker(zaakURI = zaak.url, rolType = zaakspecifiekGeautoriseerdeMedewerkerRolType)
            )
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns listOf(behandelaarRolType, zaakspecifiekGeautoriseerdeMedewerkerRolType)

            `when`("the behandelaar medewerkers are listed from the pre-fetched rollen") {
                val rolMedewerkers = zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen)

                then("neither the groep nor the individually authorised medewerker is mistaken for a behandelaar") {
                    rolMedewerkers shouldContainExactly listOf(behandelaarRol)
                }
            }
        }

        given("a zaak that was given two behandelaar medewerker rollen outside ZAC") {
            val zaak = createZaak()
            val behandelaarRolType = createBehandelaarRolType(zaakTypeUri = zaak.zaaktype)
            val firstBehandelaarRol = createRolMedewerker(
                zaakURI = zaak.url,
                rolType = behandelaarRolType,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeBehandelaarId1")
            )
            val secondBehandelaarRol = createRolMedewerker(
                zaakURI = zaak.url,
                rolType = behandelaarRolType,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeBehandelaarId2")
            )
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns listOf(behandelaarRolType)
            every {
                zrcClientService.listRollen(any<RolListParameters>())
            } returns Results(listOf(firstBehandelaarRol, secondBehandelaarRol), 2)

            `when`("the behandelaar medewerkers are listed") {
                val rolMedewerkers = zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak)

                then("both rollen are returned so that the zaak can still be reassigned") {
                    rolMedewerkers shouldContainExactly listOf(firstBehandelaarRol, secondBehandelaarRol)
                }
            }
        }

        given("a zaak whose zaaktype has no behandelaar roltype") {
            val zaak = createZaak()
            every {
                ztcClientService.findRoltypen(zaak.zaaktype, OmschrijvingGeneriekEnum.BEHANDELAAR)
            } returns emptyList()

            `when`("the behandelaar medewerkers are listed") {
                val rolMedewerkers = zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak)

                then("no medewerkers are returned and no rollen are fetched") {
                    rolMedewerkers.shouldBeEmpty()
                    verify(exactly = 0) { zrcClientService.listRollen(any<RolListParameters>()) }
                }
            }
        }
    }

    context("Closing a zaak") {
        given("A zaak with resultaattype and statustype") {
            val zaakType = createZaakType()
            val zaak = createZaak(zaaktypeUri = zaakType.url)
            val resultaatTypeUUID = UUID.randomUUID()
            val resultaatType = createResultaatType(
                url = URI("https://example.com/resultaattypes/$resultaatTypeUUID"),
                brondatumArchiefprocedure = createBrondatumArchiefprocedure(
                    afleidingswijze = AfleidingswijzeEnum.VERVALDATUM_BESLUIT
                )
            )
            val statusType = createStatusType(
                uri = URI("https://example.com/statustypes/${UUID.randomUUID()}"),
                isEindstatus = true
            )
            val toelichting = "Test toelichting"
            val zaakAfsluitenSlot = slot<ZaakAfsluiten>()
            val zaakAfsluitenResult = mockk<ZaakAfsluiten>()

            every { ztcClientService.readResultaattype(resultaatTypeUUID) } returns resultaatType
            every { ztcClientService.readStatustypen(zaak.zaaktype) } returns listOf(statusType)
            every { zrcClientService.closeCase(zaak.uuid, capture(zaakAfsluitenSlot)) } returns zaakAfsluitenResult

            `when`("closeZaak is called") {
                zgwApiService.closeZaak(zaak, resultaatTypeUUID, toelichting)

                then("the zaak is closed with correct resultaat and status") {
                    verify(exactly = 1) {
                        zrcClientService.closeCase(zaak.uuid, any())
                    }
                    with(zaakAfsluitenSlot.captured) {
                        this.zaak shouldNotBe null
                        this.resultaat shouldNotBe null
                        this.resultaat!!.resultaattype shouldBe resultaatType.url
                        this.resultaat!!.toelichting shouldBe toelichting
                        this.status shouldNotBe null
                        this.status!!.statustype shouldBe statusType.url
                        this.status!!.statustoelichting shouldBe toelichting
                        this.status!!.datumStatusGezet shouldNotBe null
                    }
                }
            }
        }

        given("A zaak with resultaattype and statustype, but toelichting is null") {
            val zaakType = createZaakType()
            val zaak = createZaak(zaaktypeUri = zaakType.url)
            val resultaatTypeUUID = UUID.randomUUID()
            val resultaatType = createResultaatType(
                url = URI("https://example.com/resultaattypes/$resultaatTypeUUID"),
                brondatumArchiefprocedure = createBrondatumArchiefprocedure(
                    afleidingswijze = AfleidingswijzeEnum.VERVALDATUM_BESLUIT
                )
            )
            val statusType = createStatusType(
                uri = URI("https://example.com/statustypes/${UUID.randomUUID()}"),
                isEindstatus = true
            )
            val zaakAfsluitenSlot = slot<ZaakAfsluiten>()
            val zaakAfsluitenResult2 = mockk<ZaakAfsluiten>()

            every { ztcClientService.readResultaattype(resultaatTypeUUID) } returns resultaatType
            every { ztcClientService.readStatustypen(zaak.zaaktype) } returns listOf(statusType)
            every { zrcClientService.closeCase(zaak.uuid, capture(zaakAfsluitenSlot)) } returns zaakAfsluitenResult2

            `when`("closeZaak is called with null toelichting") {
                zgwApiService.closeZaak(zaak, resultaatTypeUUID, null)

                then("the zaak is closed with null toelichting") {
                    verify(exactly = 1) {
                        zrcClientService.closeCase(zaak.uuid, any())
                    }
                    with(zaakAfsluitenSlot.captured) {
                        this.resultaat!!.toelichting shouldBe null
                        this.status!!.statustoelichting shouldBe null
                    }
                }
            }
        }

        given("A zaaktype without an end status type") {
            val zaakType = createZaakType()
            val zaak = createZaak(zaaktypeUri = zaakType.url)
            val resultaatTypeUUID = UUID.randomUUID()
            val resultaatType = createResultaatType(
                url = URI("https://example.com/resultaattypes/$resultaatTypeUUID"),
                brondatumArchiefprocedure = createBrondatumArchiefprocedure(
                    afleidingswijze = AfleidingswijzeEnum.VERVALDATUM_BESLUIT
                )
            )
            val statusType = createStatusType(
                uri = URI("https://example.com/statustypes/${UUID.randomUUID()}"),
                isEindstatus = false
            )

            every { ztcClientService.readResultaattype(resultaatTypeUUID) } returns resultaatType
            every { ztcClientService.readStatustypen(zaak.zaaktype) } returns listOf(statusType)

            `when`("closeZaak is called") {
                val exception = shouldThrow<StatusTypeNotFoundException> {
                    zgwApiService.closeZaak(zaak, resultaatTypeUUID, "toelichting")
                }

                then("an exception should be thrown") {
                    exception.message shouldBe
                        "No status type with 'end state' found for zaaktype with URI: '${zaak.zaaktype}'."
                }
            }
        }

        given("A zaak with resultaattype that has EIGENSCHAP afleidingswijze and existing zaakeigenschap") {
            val zaakType = createZaakType()
            val zaak = createZaak(zaaktypeUri = zaakType.url)
            val resultaatTypeUUID = UUID.randomUUID()
            val datumkenmerk = "testDatumkenmerk"
            val resultaatType = createResultaatType(
                url = URI("https://example.com/resultaattypes/$resultaatTypeUUID"),
                brondatumArchiefprocedure = createBrondatumArchiefprocedure(
                    afleidingswijze = AfleidingswijzeEnum.EIGENSCHAP,
                    datumkenmerk = datumkenmerk
                )
            )
            val statusType = createStatusType(
                uri = URI("https://example.com/statustypes/${UUID.randomUUID()}"),
                isEindstatus = true
            )
            val existingZaakEigenschapUUID = UUID.randomUUID()
            val existingZaakEigenschap = mockk<ZaakEigenschap>(relaxed = true)
            every { existingZaakEigenschap.uuid } returns existingZaakEigenschapUUID
            every { existingZaakEigenschap.naam } returns datumkenmerk
            val zaakAfsluitenSlot = slot<ZaakAfsluiten>()
            val zaakAfsluitenResult = mockk<ZaakAfsluiten>()
            val brondatum = LocalDate.of(2099, 12, 1)

            every { ztcClientService.readResultaattype(resultaatTypeUUID) } returns resultaatType
            every { ztcClientService.readStatustypen(zaak.zaaktype) } returns listOf(statusType)
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(existingZaakEigenschap)
            every { zrcClientService.updateZaakeigenschap(any(), any(), any()) } returns existingZaakEigenschap
            every { zrcClientService.closeCase(zaak.uuid, capture(zaakAfsluitenSlot)) } returns zaakAfsluitenResult

            `when`("closeZaak is called") {
                zgwApiService.closeZaak(
                    zaak = zaak,
                    resultaatTypeUUID = resultaatTypeUUID,
                    description = "toelichting",
                    brondatum = brondatum
                )

                then("it should update the existing zaakeigenschap") {
                    verify { zrcClientService.updateZaakeigenschap(zaak.uuid, existingZaakEigenschapUUID, any()) }
                }

                and("it should not create a new zaakeigenschap") {
                    verify(exactly = 0) { zrcClientService.createEigenschap(zaak.uuid, any()) }
                }

                and("the zaak is closed") {
                    verify(exactly = 1) {
                        zrcClientService.closeCase(zaak.uuid, any())
                    }
                }
            }
        }

        given("A zaak with resultaattype that has EIGENSCHAP afleidingswijze and non-existing zaakeigenschap") {
            val zaakType = createZaakType()
            val zaak = createZaak(zaaktypeUri = zaakType.url)
            val resultaatTypeUUID = UUID.randomUUID()
            val datumkenmerk = "testDatumkenmerk"
            val resultaatType = createResultaatType(
                url = URI("https://example.com/resultaattypes/$resultaatTypeUUID"),
                brondatumArchiefprocedure = createBrondatumArchiefprocedure(
                    afleidingswijze = AfleidingswijzeEnum.EIGENSCHAP,
                    datumkenmerk = datumkenmerk
                )
            )
            val statusType = createStatusType(
                uri = URI("https://example.com/statustypes/${UUID.randomUUID()}"),
                isEindstatus = true
            )
            val eigenschap = mockk<Eigenschap>(relaxed = true)
            every { eigenschap.url } returns URI("https://example.com/eigenschappen/${UUID.randomUUID()}")
            val zaakEigenschapSlot = slot<ZaakEigenschap>()
            val createdZaakEigenschap = mockk<ZaakEigenschap>()
            val zaakAfsluitenSlot = slot<ZaakAfsluiten>()
            val zaakAfsluitenResult = mockk<ZaakAfsluiten>()
            val brondatum = LocalDate.of(2099, 12, 1)

            every { ztcClientService.readResultaattype(resultaatTypeUUID) } returns resultaatType
            every { ztcClientService.readStatustypen(zaak.zaaktype) } returns listOf(statusType)
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns emptyList()
            every { ztcClientService.readEigenschap(zaak.zaaktype, datumkenmerk) } returns eigenschap
            every { zrcClientService.createEigenschap(zaak.uuid, capture(zaakEigenschapSlot)) } returns createdZaakEigenschap
            every { zrcClientService.closeCase(zaak.uuid, capture(zaakAfsluitenSlot)) } returns zaakAfsluitenResult

            `when`("closeZaak is called") {
                zgwApiService.closeZaak(
                    zaak = zaak,
                    resultaatTypeUUID = resultaatTypeUUID,
                    description = "toelichting",
                    brondatum = brondatum
                )

                then("it should create a new zaakeigenschap") {
                    verify { zrcClientService.createEigenschap(zaak.uuid, any()) }
                    with(zaakEigenschapSlot.captured) {
                        this.eigenschap shouldBe eigenschap.url
                        this.zaak shouldBe zaak.url
                        this.waarde shouldBe "20991201"
                    }
                }

                and("it should not update any existing zaakeigenschap") {
                    verify(exactly = 0) { zrcClientService.updateZaakeigenschap(zaak.uuid, any(), any()) }
                }

                and("the zaak is closed") {
                    verify(exactly = 1) {
                        zrcClientService.closeCase(zaak.uuid, any())
                    }
                }
            }
        }

        given("A zaak with resultaattype that has EIGENSCHAP afleidingswijze, an einddatum, and a brondatum before it") {
            val zaakType = createZaakType()
            val einddatum = LocalDate.of(2023, 12, 1)
            val zaak = createZaak(zaaktypeUri = zaakType.url, endDate = einddatum)
            val resultaatTypeUUID = UUID.randomUUID()
            val datumkenmerk = "testDatumkenmerk"
            val resultaatType = createResultaatType(
                url = URI("https://example.com/resultaattypes/$resultaatTypeUUID"),
                brondatumArchiefprocedure = createBrondatumArchiefprocedure(
                    afleidingswijze = AfleidingswijzeEnum.EIGENSCHAP,
                    datumkenmerk = datumkenmerk
                )
            )
            val statusType = createStatusType(
                uri = URI("https://example.com/statustypes/${UUID.randomUUID()}"),
                isEindstatus = true
            )
            val brondatum = einddatum.minusDays(1)

            every { ztcClientService.readResultaattype(resultaatTypeUUID) } returns resultaatType
            every { ztcClientService.readStatustypen(zaak.zaaktype) } returns listOf(statusType)

            `when`("closeZaak is called") {
                val inputValidationFailedException = shouldThrow<InputValidationFailedException> {
                    zgwApiService.closeZaak(
                        zaak = zaak,
                        resultaatTypeUUID = resultaatTypeUUID,
                        description = "toelichting",
                        brondatum = brondatum
                    )
                }

                then("an InputValidationFailedException is thrown and the zaak is not closed") {
                    inputValidationFailedException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_BRONDATUM_CANNOT_BE_BEFORE_END_DATE
                    verify(exactly = 0) {
                        zrcClientService.closeCase(any(), any())
                        zrcClientService.createEigenschap(any(), any())
                        zrcClientService.updateZaakeigenschap(any(), any(), any())
                    }
                }
            }
        }

        given("A zaak with resultaattype that does not have EIGENSCHAP afleidingswijze") {
            val zaakType = createZaakType()
            val zaak = createZaak(zaaktypeUri = zaakType.url)
            val resultaatTypeUUID = UUID.randomUUID()
            val resultaatType = createResultaatType(
                url = URI("https://example.com/resultaattypes/$resultaatTypeUUID"),
                brondatumArchiefprocedure = createBrondatumArchiefprocedure(
                    afleidingswijze = AfleidingswijzeEnum.VERVALDATUM_BESLUIT
                )
            )
            val statusType = createStatusType(
                uri = URI("https://example.com/statustypes/${UUID.randomUUID()}"),
                isEindstatus = true
            )
            val zaakAfsluitenSlot = slot<ZaakAfsluiten>()
            val zaakAfsluitenResult = mockk<ZaakAfsluiten>()

            every { ztcClientService.readResultaattype(resultaatTypeUUID) } returns resultaatType
            every { ztcClientService.readStatustypen(zaak.zaaktype) } returns listOf(statusType)
            every { zrcClientService.closeCase(zaak.uuid, capture(zaakAfsluitenSlot)) } returns zaakAfsluitenResult

            `when`("closeZaak is called") {
                zgwApiService.closeZaak(zaak, resultaatTypeUUID, "toelichting")

                then("it should not create or update any zaakeigenschap") {
                    verify(exactly = 0) { zrcClientService.createEigenschap(zaak.uuid, any()) }
                    verify(exactly = 0) { zrcClientService.updateZaakeigenschap(zaak.uuid, any(), any()) }
                }

                and("the zaak is closed") {
                    verify(exactly = 1) {
                        zrcClientService.closeCase(zaak.uuid, any())
                    }
                }
            }
        }

        given("a resultaattype with EIGENSCHAP afleidingswijze and no brondatum") {
            val zaakType = createZaakType()
            val zaak = createZaak(zaaktypeUri = zaakType.url)
            val resultaatTypeUUID = UUID.randomUUID()
            val resultaatType = createResultaatType(
                url = URI("https://example.com/resultaattypes/$resultaatTypeUUID"),
                brondatumArchiefprocedure = createBrondatumArchiefprocedure(
                    afleidingswijze = AfleidingswijzeEnum.EIGENSCHAP,
                    datumkenmerk = "testDatumkenmerk"
                )
            )
            val statusType = createStatusType(
                uri = URI("https://example.com/statustypes/${UUID.randomUUID()}"),
                isEindstatus = true
            )
            val zaakAfsluitenResult = mockk<ZaakAfsluiten>()

            every { ztcClientService.readResultaattype(resultaatTypeUUID) } returns resultaatType
            every { ztcClientService.readStatustypen(zaak.zaaktype) } returns listOf(statusType)
            every { zrcClientService.closeCase(zaak.uuid, any()) } returns zaakAfsluitenResult

            `when`("closeZaak is called without a brondatum") {
                zgwApiService.closeZaak(zaak, resultaatTypeUUID, "toelichting")

                then("the zaak is closed without processing a brondatum procedure") {
                    verify(exactly = 1) {
                        zrcClientService.closeCase(zaak.uuid, any())
                    }
                    verify(exactly = 0) {
                        zrcClientService.createEigenschap(any(), any())
                        zrcClientService.updateZaakeigenschap(any(), any(), any())
                    }
                }
            }
        }

        given("a resultaattype with EIGENSCHAP afleidingswijze and a blank datumkenmerk") {
            val zaakType = createZaakType()
            val zaak = createZaak(zaaktypeUri = zaakType.url)
            val resultaatTypeUUID = UUID.randomUUID()
            val resultaatType = createResultaatType(
                url = URI("https://example.com/resultaattypes/$resultaatTypeUUID"),
                brondatumArchiefprocedure = createBrondatumArchiefprocedure(
                    afleidingswijze = AfleidingswijzeEnum.EIGENSCHAP,
                    datumkenmerk = " "
                )
            )
            val statusType = createStatusType(
                uri = URI("https://example.com/statustypes/${UUID.randomUUID()}"),
                isEindstatus = true
            )
            val zaakAfsluitenResult = mockk<ZaakAfsluiten>()

            every { ztcClientService.readResultaattype(resultaatTypeUUID) } returns resultaatType
            every { ztcClientService.readStatustypen(zaak.zaaktype) } returns listOf(statusType)
            every { zrcClientService.closeCase(zaak.uuid, any()) } returns zaakAfsluitenResult

            `when`("closeZaak is called with a brondatum") {
                zgwApiService.closeZaak(
                    zaak = zaak,
                    resultaatTypeUUID = resultaatTypeUUID,
                    description = "toelichting",
                    brondatum = LocalDate.of(2023, 12, 1)
                )

                then("the zaak is closed without processing a brondatum procedure") {
                    verify(exactly = 1) {
                        zrcClientService.closeCase(zaak.uuid, any())
                    }
                    verify(exactly = 0) {
                        zrcClientService.createEigenschap(any(), any())
                        zrcClientService.updateZaakeigenschap(any(), any(), any())
                    }
                }
            }
        }

        given("a resultaattype without a brondatumArchiefprocedure") {
            val zaakType = createZaakType()
            val zaak = createZaak(zaaktypeUri = zaakType.url)
            val resultaatTypeUUID = UUID.randomUUID()
            val resultaatType = createResultaatType(
                url = URI("https://example.com/resultaattypes/$resultaatTypeUUID"),
                brondatumArchiefprocedure = null
            )
            val statusType = createStatusType(
                uri = URI("https://example.com/statustypes/${UUID.randomUUID()}"),
                isEindstatus = true
            )
            val zaakAfsluitenResult = mockk<ZaakAfsluiten>()

            every { ztcClientService.readResultaattype(resultaatTypeUUID) } returns resultaatType
            every { ztcClientService.readStatustypen(zaak.zaaktype) } returns listOf(statusType)
            every { zrcClientService.closeCase(zaak.uuid, any()) } returns zaakAfsluitenResult

            `when`("closeZaak is called") {
                zgwApiService.closeZaak(zaak, resultaatTypeUUID, "toelichting")

                then("the zaak is closed without processing a brondatum procedure") {
                    verify(exactly = 1) {
                        zrcClientService.closeCase(zaak.uuid, any())
                    }
                    verify(exactly = 0) {
                        zrcClientService.createEigenschap(any(), any())
                        zrcClientService.updateZaakeigenschap(any(), any(), any())
                    }
                }
            }
        }
    }

    context("Processing the brondatum procedure for a zaak") {
        given("a zaak without a resultaat") {
            val zaak = createZaak(resultaat = null)
            val brondatum = LocalDate.of(2023, 12, 1)

            `when`("the brondatum procedure is processed") {
                zgwApiService.setBrondatum(zaak, brondatum)

                then("no resultaattype is looked up and no zaakeigenschap is created or updated") {
                    verify(exactly = 0) {
                        ztcClientService.readResultaattype(any<UUID>())
                        zrcClientService.readResultaat(any())
                        zrcClientService.createEigenschap(any(), any())
                        zrcClientService.updateZaakeigenschap(any(), any(), any())
                    }
                }
            }
        }

        given("a zaak with a resultaat and a resultaattype with EIGENSCHAP afleidingswijze") {
            val resultaatURI = URI("https://example.com/resultaten/${UUID.randomUUID()}")
            val zaak = createZaak(resultaat = resultaatURI)
            val resultaatTypeURI = URI("https://example.com/resultaattypes/${UUID.randomUUID()}")
            val datumkenmerk = "testDatumkenmerk"
            val resultaat = createResultaat(
                url = resultaatURI,
                resultaatTypeURI = resultaatTypeURI
            )
            val resultaatType = createResultaatType(
                url = resultaatTypeURI,
                brondatumArchiefprocedure = createBrondatumArchiefprocedure(
                    afleidingswijze = AfleidingswijzeEnum.EIGENSCHAP,
                    datumkenmerk = datumkenmerk
                )
            )
            val eigenschap = mockk<Eigenschap>(relaxed = true)
            every { eigenschap.url } returns URI("https://example.com/eigenschappen/${UUID.randomUUID()}")
            val zaakEigenschapSlot = slot<ZaakEigenschap>()
            val createdZaakEigenschap = mockk<ZaakEigenschap>()
            val brondatum = LocalDate.of(2099, 12, 1)

            every { zrcClientService.readResultaat(resultaatURI) } returns resultaat
            every { ztcClientService.readResultaattype(resultaatTypeURI) } returns resultaatType
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns emptyList()
            every { ztcClientService.readEigenschap(zaak.zaaktype, datumkenmerk) } returns eigenschap
            every { zrcClientService.createEigenschap(zaak.uuid, capture(zaakEigenschapSlot)) } returns createdZaakEigenschap

            `when`("the brondatum procedure is processed") {
                zgwApiService.setBrondatum(zaak, brondatum)

                then("the resultaat and resultaattype are resolved and a new zaakeigenschap is created") {
                    verify(exactly = 1) {
                        zrcClientService.readResultaat(resultaatURI)
                        ztcClientService.readResultaattype(resultaatTypeURI)
                        zrcClientService.createEigenschap(zaak.uuid, any())
                    }
                    with(zaakEigenschapSlot.captured) {
                        this.eigenschap shouldBe eigenschap.url
                        this.zaak shouldBe zaak.url
                        this.waarde shouldBe "20991201"
                    }
                }
            }
        }

        given("a zaak with a resultaat, a resultaattype with EIGENSCHAP afleidingswijze, an einddatum, and a brondatum before it") {
            val resultaatURI = URI("https://example.com/resultaten/${UUID.randomUUID()}")
            val einddatum = LocalDate.of(2023, 12, 1)
            val zaak = createZaak(resultaat = resultaatURI, endDate = einddatum)
            val resultaatTypeURI = URI("https://example.com/resultaattypes/${UUID.randomUUID()}")
            val datumkenmerk = "testDatumkenmerk"
            val resultaat = createResultaat(
                url = resultaatURI,
                resultaatTypeURI = resultaatTypeURI
            )
            val resultaatType = createResultaatType(
                url = resultaatTypeURI,
                brondatumArchiefprocedure = createBrondatumArchiefprocedure(
                    afleidingswijze = AfleidingswijzeEnum.EIGENSCHAP,
                    datumkenmerk = datumkenmerk
                )
            )
            val brondatum = einddatum.minusDays(1)

            every { zrcClientService.readResultaat(resultaatURI) } returns resultaat
            every { ztcClientService.readResultaattype(resultaatTypeURI) } returns resultaatType

            `when`("the brondatum procedure is processed") {
                val inputValidationFailedException = shouldThrow<InputValidationFailedException> {
                    zgwApiService.setBrondatum(zaak, brondatum)
                }

                then("an InputValidationFailedException is thrown and no zaakeigenschap is created or updated") {
                    inputValidationFailedException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_BRONDATUM_CANNOT_BE_BEFORE_END_DATE
                    verify(exactly = 0) {
                        zrcClientService.createEigenschap(any(), any())
                        zrcClientService.updateZaakeigenschap(any(), any(), any())
                    }
                }
            }
        }

        given("a zaak with a resultaat, a resultaattype with EIGENSCHAP afleidingswijze, no einddatum, and a brondatum before today") {
            val resultaatURI = URI("https://example.com/resultaten/${UUID.randomUUID()}")
            val zaak = createZaak(resultaat = resultaatURI, endDate = null)
            val resultaatTypeURI = URI("https://example.com/resultaattypes/${UUID.randomUUID()}")
            val datumkenmerk = "testDatumkenmerk"
            val resultaat = createResultaat(
                url = resultaatURI,
                resultaatTypeURI = resultaatTypeURI
            )
            val resultaatType = createResultaatType(
                url = resultaatTypeURI,
                brondatumArchiefprocedure = createBrondatumArchiefprocedure(
                    afleidingswijze = AfleidingswijzeEnum.EIGENSCHAP,
                    datumkenmerk = datumkenmerk
                )
            )
            val brondatum = ZacTime.today().minusDays(1)

            every { zrcClientService.readResultaat(resultaatURI) } returns resultaat
            every { ztcClientService.readResultaattype(resultaatTypeURI) } returns resultaatType

            `when`("the brondatum procedure is processed") {
                val inputValidationFailedException = shouldThrow<InputValidationFailedException> {
                    zgwApiService.setBrondatum(zaak, brondatum)
                }

                then("an InputValidationFailedException is thrown and no zaakeigenschap is created or updated") {
                    inputValidationFailedException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_BRONDATUM_CANNOT_BE_BEFORE_END_DATE
                    verify(exactly = 0) {
                        zrcClientService.createEigenschap(any(), any())
                        zrcClientService.updateZaakeigenschap(any(), any(), any())
                    }
                }
            }
        }

        given("a zaak with a resultaat, a resultaattype with EIGENSCHAP afleidingswijze, an einddatum, and a brondatum on that einddatum") {
            val resultaatURI = URI("https://example.com/resultaten/${UUID.randomUUID()}")
            val einddatum = LocalDate.of(2023, 12, 1)
            val zaak = createZaak(resultaat = resultaatURI, endDate = einddatum)
            val resultaatTypeURI = URI("https://example.com/resultaattypes/${UUID.randomUUID()}")
            val datumkenmerk = "testDatumkenmerk"
            val resultaat = createResultaat(
                url = resultaatURI,
                resultaatTypeURI = resultaatTypeURI
            )
            val resultaatType = createResultaatType(
                url = resultaatTypeURI,
                brondatumArchiefprocedure = createBrondatumArchiefprocedure(
                    afleidingswijze = AfleidingswijzeEnum.EIGENSCHAP,
                    datumkenmerk = datumkenmerk
                )
            )
            val eigenschap = mockk<Eigenschap>(relaxed = true)
            every { eigenschap.url } returns URI("https://example.com/eigenschappen/${UUID.randomUUID()}")
            val zaakEigenschapSlot = slot<ZaakEigenschap>()
            val createdZaakEigenschap = mockk<ZaakEigenschap>()
            val brondatum = einddatum

            every { zrcClientService.readResultaat(resultaatURI) } returns resultaat
            every { ztcClientService.readResultaattype(resultaatTypeURI) } returns resultaatType
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns emptyList()
            every { ztcClientService.readEigenschap(zaak.zaaktype, datumkenmerk) } returns eigenschap
            every { zrcClientService.createEigenschap(zaak.uuid, capture(zaakEigenschapSlot)) } returns createdZaakEigenschap

            `when`("the brondatum procedure is processed") {
                zgwApiService.setBrondatum(zaak, brondatum)

                then("a zaakeigenschap is created because the brondatum is not before the einddatum") {
                    verify(exactly = 1) {
                        zrcClientService.createEigenschap(zaak.uuid, any())
                    }
                    zaakEigenschapSlot.captured.waarde shouldBe "20231201"
                }
            }
        }

        given("a zaak with a resultaat and a resultaattype with a non-EIGENSCHAP afleidingswijze") {
            val resultaatURI = URI("https://example.com/resultaten/${UUID.randomUUID()}")
            val zaak = createZaak(resultaat = resultaatURI)
            val resultaatTypeURI = URI("https://example.com/resultaattypes/${UUID.randomUUID()}")
            val resultaat = createResultaat(
                url = resultaatURI,
                resultaatTypeURI = resultaatTypeURI
            )
            val resultaatType = createResultaatType(
                url = resultaatTypeURI,
                brondatumArchiefprocedure = createBrondatumArchiefprocedure(
                    afleidingswijze = AfleidingswijzeEnum.TERMIJN
                )
            )
            val brondatum = LocalDate.of(2023, 12, 1)

            every { zrcClientService.readResultaat(resultaatURI) } returns resultaat
            every { ztcClientService.readResultaattype(resultaatTypeURI) } returns resultaatType

            `when`("the brondatum procedure is processed") {
                val notSupportedException = shouldThrow<NotSupportedException> {
                    zgwApiService.setBrondatum(zaak, brondatum)
                }

                then("a NotSupportedException is thrown and no zaakeigenschap is created or updated") {
                    notSupportedException.errorCode shouldBe ErrorCode.ERROR_CODE_AFLEIDINGSWIJZE_BRONDATUM_NOT_SUPPORTED
                    verify(exactly = 0) {
                        zrcClientService.createEigenschap(any(), any())
                        zrcClientService.updateZaakeigenschap(any(), any(), any())
                    }
                }
            }
        }

        given("a zaak with a resultaat and a resultaattype without a brondatumArchiefprocedure") {
            val resultaatURI = URI("https://example.com/resultaten/${UUID.randomUUID()}")
            val zaak = createZaak(resultaat = resultaatURI)
            val resultaatTypeURI = URI("https://example.com/resultaattypes/${UUID.randomUUID()}")
            val resultaat = createResultaat(
                url = resultaatURI,
                resultaatTypeURI = resultaatTypeURI
            )
            val resultaatType = createResultaatType(
                url = resultaatTypeURI,
                brondatumArchiefprocedure = null
            )
            val brondatum = LocalDate.of(2023, 12, 1)

            every { zrcClientService.readResultaat(resultaatURI) } returns resultaat
            every { ztcClientService.readResultaattype(resultaatTypeURI) } returns resultaatType

            `when`("the brondatum procedure is processed") {
                val notSupportedException = shouldThrow<NotSupportedException> {
                    zgwApiService.setBrondatum(zaak, brondatum)
                }

                then("a NotSupportedException is thrown and no zaakeigenschap is created or updated") {
                    notSupportedException.errorCode shouldBe ErrorCode.ERROR_CODE_AFLEIDINGSWIJZE_BRONDATUM_NOT_SUPPORTED
                    verify(exactly = 0) {
                        zrcClientService.createEigenschap(any(), any())
                        zrcClientService.updateZaakeigenschap(any(), any(), any())
                    }
                }
            }
        }
    }

    context("Creating a ZaakInformatieobject for zaak") {
        given("Valid input data for creating a ZaakInformatieobject") {
            val today = ZacTime.today()
            val todayAtStartOfDay = today.atStartOfDay(ZacTime.ZONE).toOffsetDateTime()
            val zaak = createZaak()
            val enkelvoudigInformatieObjectCreateLockRequest = createEnkelvoudigInformatieObjectCreateLockRequest()
            val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(
                creatiedatum = today
            )
            val createdZaakInformatieobject = createZaakInformatieobjectForReads()
            val gebruiksrechten = createGebruiksrechten()
            val gebruiksrechtenSlot = slot<Gebruiksrechten>()
            val zaakInformatieObjectRequestSlot = slot<ZaakInformatieObjectRequest>()
            every {
                drcClientService.createEnkelvoudigInformatieobject(enkelvoudigInformatieObjectCreateLockRequest)
            } returns enkelvoudigInformatieObject
            every { drcClientService.createGebruiksrechten(capture(gebruiksrechtenSlot)) } returns gebruiksrechten
            every {
                zrcClientService.createZaakInformatieobject(capture(zaakInformatieObjectRequestSlot))
            } returns createdZaakInformatieobject

            `when`("a ZaakInformatieobject is created") {
                val returnedZaakInformatieobjectForZaak = zgwApiService.createZaakInformatieobjectForZaak(
                    zaak = zaak,
                    enkelvoudigInformatieObjectCreateLockRequest = enkelvoudigInformatieObjectCreateLockRequest,
                    titel = "fakeTitle",
                    beschrijving = "fakeDescription",
                    omschrijvingVoorwaardenGebruiksrechten = "fakeConditions"
                )

                then("a ZaakInformatieobject is created and returned") {
                    returnedZaakInformatieobjectForZaak shouldBe createdZaakInformatieobject
                }

                and("the DRC and ZRC clients are called with correct parameters") {
                    verify(exactly = 1) {
                        drcClientService.createEnkelvoudigInformatieobject(enkelvoudigInformatieObjectCreateLockRequest)
                        drcClientService.createGebruiksrechten(any())
                        zrcClientService.createZaakInformatieobject(any())
                    }
                }

                and("the created Gebruiksrechten has expected values") {
                    with(gebruiksrechtenSlot.captured) {
                        this.informatieobject shouldBe enkelvoudigInformatieObject.url
                        this.startdatum shouldBe todayAtStartOfDay
                        this.omschrijvingVoorwaarden shouldBe "fakeConditions"
                    }
                }

                and("the created ZaakInformatieobject has expected values") {
                    with(zaakInformatieObjectRequestSlot.captured) {
                        this.zaak shouldBe zaak.url
                        this.informatieobject shouldBe enkelvoudigInformatieObject.url
                        this.titel shouldBe "fakeTitle"
                        this.beschrijving shouldBe "fakeDescription"
                    }
                }
            }
        }
    }
})
