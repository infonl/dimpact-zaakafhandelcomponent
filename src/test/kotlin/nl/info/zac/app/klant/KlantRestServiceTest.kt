/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.app.klant

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import jakarta.enterprise.inject.Instance
import kotlinx.coroutines.Dispatchers
import nl.info.client.brp.BrpClientService
import nl.info.client.brp.exception.BrpPersonNotFoundException
import nl.info.client.brp.model.createPersoon
import nl.info.client.brp.model.createPersoonBeperkt
import nl.info.client.brp.model.createZoekMetGeslachtsnaamEnGeboortedatumResponse
import nl.info.client.klant.KlantClientService
import nl.info.client.klant.createDigitalAddresses
import nl.info.client.kvk.KvkClientService
import nl.info.client.kvk.model.BedrijfType
import nl.info.client.kvk.model.createAdresWithBinnenlandsAdres
import nl.info.client.kvk.model.createBasisprofiel
import nl.info.client.kvk.model.createBasisprofielAdres
import nl.info.client.kvk.model.createBasisprofielSBIActiviteit
import nl.info.client.kvk.model.createEigenaar
import nl.info.client.kvk.model.createHandelsnaam
import nl.info.client.kvk.model.createResultaatItem
import nl.info.client.kvk.model.createSBIActiviteit
import nl.info.client.kvk.model.createVestiging
import nl.info.client.kvk.model.createVestigingsAdres
import nl.info.client.pabc.ROLE_NAME_BRP_ZOEKEN
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.zac.app.klant.exception.RechtspersoonNotFoundException
import nl.info.zac.app.klant.exception.VestigingNotFoundException
import nl.info.zac.app.klant.model.bedrijven.RestBedrijfAdresType
import nl.info.zac.app.klant.model.contactmoment.RestListContactmomentenParameters
import nl.info.zac.app.klant.model.personen.RestListPersonenParameters
import nl.info.zac.app.klant.model.personen.RestPersonenParameters
import nl.info.zac.app.klant.model.personen.createRestListBedrijvenParameters
import nl.info.zac.app.klant.model.personen.toPersonenQuery
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.identification.IdentificationService
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.exception.PolicyException
import nl.info.zac.policy.output.createBrpRechten
import java.time.LocalDate
import java.util.UUID

const val NON_BREAKING_SPACE = '\u00A0'.toString()

@Suppress("LargeClass")
class KlantRestServiceTest : BehaviorSpec({
    val zaaktypeUuid = UUID.randomUUID()
    val brpClientService = mockk<BrpClientService>()
    val kvkClientService = mockk<KvkClientService>()
    val ztcClientService = mockk<ZtcClientService>()
    val klantClientService = mockk<KlantClientService>()
    val identificationService = mockk<IdentificationService>()
    val policyService = mockk<PolicyService>()
    val loggedInUserInstance = mockk<Instance<LoggedInUser>>()
    val klantRestService = KlantRestService(
        brpClientService = brpClientService,
        kvkClientService = kvkClientService,
        ztcClientService = ztcClientService,
        klantClientService = klantClientService,
        identificationService = identificationService,
        policyService = policyService,
        loggedInUserInstance = loggedInUserInstance,
        dispatcher = Dispatchers.IO
    )

    afterEach {
        checkUnnecessaryStub()
        clearAllMocks()
    }

    context("Read vestiging by vestigingsnummer but without KVK nummer") {
        given(
            """
        a vestiging for which a company exists in the KVK client
        """
        ) {
            val vestigingsnummer = "fakeVestigingsnummer"
            val kvkNummer = "fakeKvkNummer"
            val adres = createAdresWithBinnenlandsAdres()
            val kvkResultaatItem = createResultaatItem(
                adres = adres,
                type = "nevenvestiging",
                kvkNummer = kvkNummer,
                vestingsnummer = vestigingsnummer
            )

            `when`("a request is made to get the vestiging by vestigingsnummer") {
                every {
                    kvkClientService.findVestiging(vestigingsnummer)
                } returns kvkResultaatItem
                val restBedrijf = klantRestService.readVestigingByVestigingsnummer(vestigingsnummer)

                then("it should return the vestiging but not any contact details") {
                    with(restBedrijf) {
                        this.vestigingsnummer shouldBe vestigingsnummer
                        with(this.adres!!) {
                            type shouldBe RestBedrijfAdresType.BEZOEKADRES
                            isAfgeschermd shouldBe false
                            postcode shouldBe adres.binnenlandsAdres!!.postcode
                            volledigAdres shouldBe "Postbus ${adres.binnenlandsAdres!!.postbusnummer}, " +
                                "${adres.binnenlandsAdres!!.postcode}$NON_BREAKING_SPACE${adres.binnenlandsAdres!!.plaats}"
                        }
                        naam shouldBe kvkResultaatItem.naam
                        kvkNummer shouldBe kvkNummer
                        rsin shouldBe kvkResultaatItem.rsin
                        type shouldBe BedrijfType.NEVENVESTIGING
                        telefoonnummer shouldBe null
                        emailadres shouldBe null
                    }
                }
            }
        }

        given("a vestiging by vestigingsnummer which does not exist in the KVK client") {
            val vestigingsnummer = "fakeVestigingsnummer"
            every {
                kvkClientService.findVestiging(vestigingsnummer)
            } returns null

            `when`("a request is made to get the vestiging") {
                val exception =
                    shouldThrow<VestigingNotFoundException> {
                        klantRestService.readVestigingByVestigingsnummer(
                            vestigingsnummer
                        )
                    }

                then("it should throw an exception") {
                    exception.message shouldBe "Geen vestiging gevonden voor vestiging met vestigingsnummer '$vestigingsnummer'"
                }
            }
        }
    }

    context("Read vestiging by vestigingsnummer and KVK nummer") {
        given(
            """
        a vestiging for which a company exists in the KVK client and for which a customer exists in the klanten client
        """
        ) {
            val vestigingsnummer = "fakeVestigingsnummer"
            val kvkNummer = "fakeKvkNummer"
            val adres = createAdresWithBinnenlandsAdres()
            val kvkResultaatItem = createResultaatItem(
                adres = adres,
                type = "nevenvestiging",
                kvkNummer = kvkNummer,
                vestingsnummer = vestigingsnummer
            )
            val digitalAddressesList = createDigitalAddresses("+123-456-789", "fake@example.com")

            every {
                klantClientService.findDigitalAddressesForVestiging(vestigingsnummer, kvkNummer)
            } returns digitalAddressesList

            `when`("a request is made to get the vestiging by vestigingsnummer and kvkNummer") {
                every {
                    kvkClientService.findVestiging(vestigingsnummer, kvkResultaatItem.kvkNummer)
                } returns kvkResultaatItem

                val restBedrijf = klantRestService.readVestigingByVestigingsnummerAndKvkNummer(
                    vestigingsnummer,
                    kvkResultaatItem.kvkNummer
                )

                then("it should return the vestiging including contact details") {
                    with(restBedrijf) {
                        this.vestigingsnummer shouldBe vestigingsnummer
                        with(this.adres!!) {
                            type shouldBe RestBedrijfAdresType.BEZOEKADRES
                            isAfgeschermd shouldBe false
                            postcode shouldBe adres.binnenlandsAdres!!.postcode
                            volledigAdres shouldBe "Postbus ${adres.binnenlandsAdres!!.postbusnummer}, " +
                                "${adres.binnenlandsAdres!!.postcode}$NON_BREAKING_SPACE${adres.binnenlandsAdres!!.plaats}"
                        }
                        naam shouldBe kvkResultaatItem.naam
                        kvkNummer shouldBe kvkResultaatItem.kvkNummer
                        rsin shouldBe kvkResultaatItem.rsin
                        type shouldBe BedrijfType.NEVENVESTIGING
                        telefoonnummer shouldBe "+123-456-789"
                        emailadres shouldBe "fake@example.com"
                    }
                }
            }
        }

        given(
            "a vestiging which does not exist in the KVK client nor in in the klanten client"
        ) {
            val vestigingsnummer = "fakeVestigingsnummer"
            val kvkNummer = "fakeKvkNummer"
            every {
                kvkClientService.findVestiging(vestigingsnummer, kvkNummer)
            } returns null

            `when`("a request is made to get the vestiging") {
                val exception =
                    shouldThrow<VestigingNotFoundException> {
                        klantRestService.readVestigingByVestigingsnummerAndKvkNummer(
                            vestigingsnummer,
                            kvkNummer
                        )
                    }

                then("it should throw an exception") {
                    exception.message shouldBe "Geen vestiging gevonden voor vestiging met vestigingsnummer '$vestigingsnummer' " +
                        "en KVK nummer '$kvkNummer'"
                }
            }
        }
    }

    context("Reading a person") {
        given("A person with a BSN which exists in the klanten client and in the BRP client") {
            val bsn = "123456789"
            val temporaryPersonId = UUID.randomUUID()
            val telephoneNumber = "0612345678"
            val emailAddress = "test@example.com"
            val userName = "fakeUserName"
            val digitaalAdresses = createDigitalAddresses(
                phone = telephoneNumber,
                email = emailAddress
            )
            val persoon = createPersoon(bsn = bsn)
            every {
                klantClientService.findDigitalAddressesForNaturalPerson(bsn)
            } returns digitaalAdresses
            every { loggedInUserInstance.get().username } returns userName
            every { brpClientService.retrievePersoon(bsn, zaaktypeUuid, userName) } returns persoon
            every { identificationService.replaceKeyWithBsn(temporaryPersonId) } returns bsn

            `when`("when the person is retrieved") {
                val restPersoon = klantRestService.readPersoon(temporaryPersonId, zaaktypeUuid)

                then("the person should be returned and should have contact details") {
                    with(restPersoon) {
                        this.temporaryPersonId shouldBe temporaryPersonId
                        this.bsn shouldBe bsn
                        this.geslacht shouldBe persoon.geslacht
                        this.emailadres shouldBe emailAddress
                        this.telefoonnummer shouldBe telephoneNumber
                    }
                }
            }
        }

        given("A person with a BSN which does not exist in the klanten client but does exist in the BRP client") {
            val bsn = "123456789"
            val temporaryPersonId = UUID.randomUUID()
            val userName = "fakeUserName"
            val persoon = createPersoon(bsn = bsn)
            every { loggedInUserInstance.get().username } returns userName
            every { brpClientService.retrievePersoon(bsn, zaaktypeUuid, userName) } returns persoon
            every { klantClientService.findDigitalAddressesForNaturalPerson(bsn) } returns emptyList()
            every { identificationService.replaceKeyWithBsn(temporaryPersonId) } returns bsn

            `when`("when the person is retrieved") {
                val restPersoon = klantRestService.readPersoon(temporaryPersonId, zaaktypeUuid)

                then("the person should be returned and should not have contact details") {
                    with(restPersoon) {
                        this.temporaryPersonId shouldBe temporaryPersonId
                        this.bsn shouldBe bsn
                        this.geslacht shouldBe persoon.geslacht
                        this.emailadres shouldBe null
                        this.telefoonnummer shouldBe null
                    }
                }
            }
        }

        given("A person with a BSN which exists in the klanten client but not in the BRP client") {
            val bsn = "123456789"
            val temporaryPersonId = UUID.randomUUID()
            val userName = "fakeUserName"
            every { loggedInUserInstance.get().username } returns userName
            every { brpClientService.retrievePersoon(bsn, zaaktypeUuid, userName) } returns null
            every { identificationService.replaceKeyWithBsn(temporaryPersonId) } returns bsn

            `when`("when the person is retrieved") {
                val exception = shouldThrow<BrpPersonNotFoundException> {
                    klantRestService.readPersoon(temporaryPersonId, zaaktypeUuid)
                }

                then("an exception should be thrown") {
                    exception.message shouldBe "Geen persoon gevonden voor BSN '$bsn'"
                }
            }
        }

        given("A person with a BSN which does not exist in the klanten client nor in the BRP client") {
            val bsn = "123456789"
            val userName = "fakeUserName"
            val temporaryPersonId = UUID.randomUUID()
            every { loggedInUserInstance.get().username } returns userName
            every { brpClientService.retrievePersoon(bsn, null, userName) } returns null
            every { identificationService.replaceKeyWithBsn(temporaryPersonId) } returns bsn

            `when`("when the person is retrieved") {
                val exception = shouldThrow<BrpPersonNotFoundException> {
                    klantRestService.readPersoon(temporaryPersonId)
                }

                then("an exception should be thrown") {
                    exception.message shouldBe "Geen persoon gevonden voor BSN '$bsn'"
                }
            }
        }

        given("No logged-in user is available") {
            val temporaryPersonId = UUID.randomUUID()
            every { loggedInUserInstance.get() } returns null

            `when`("when the person is retrieved") {
                val exception =
                    shouldThrow<NullPointerException> { klantRestService.readPersoon(temporaryPersonId, zaaktypeUuid) }

                then(
                    "a NullPointerException should be thrown since the logged-in user is required to retrieve a person"
                ) {
                    exception.message shouldBe "Cannot invoke \"nl.info.zac.authentication.LoggedInUser.getUsername()\" because " +
                        "the return value of \"jakarta.enterprise.inject.Instance.get()\" is null"
                }
            }
        }
    }

    context("Reading a rechtspersoon by RSIN") {
        given("A rechtspersoon with a matching RSIN in the KVK client") {
            val rsin = "123456789"
            val name = "fakeName"
            val kvkNummer = "912345678"
            val postcode = "1234AB"
            every { kvkClientService.findRechtspersoonByRsin(rsin) } returns createResultaatItem(
                rsin = rsin,
                naam = name,
                kvkNummer = kvkNummer,
                vestingsnummer = null,
                adres = createAdresWithBinnenlandsAdres(postcode = postcode),
                type = "rechtspersoon"
            )

            `when`("when the rechtspersoon is retrieved by RSIN") {
                val restBedrijf = klantRestService.readRechtspersoonByRsin(rsin)

                then("the rechtspersoon should be returned") {
                    with(restBedrijf) {
                        this.rsin shouldBe rsin
                        this.naam shouldBe name
                        this.kvkNummer shouldBe kvkNummer
                        this.vestigingsnummer shouldBe null
                        this.type shouldBe BedrijfType.RECHTSPERSOON
                        with(this.adres!!) {
                            type shouldBe RestBedrijfAdresType.BEZOEKADRES
                            isAfgeschermd shouldBe false
                            this.postcode shouldBe postcode
                        }
                    }
                }
            }
        }

        given("A person with a BSN which does not exist in the klanten client but does exist in the BRP client") {
            val bsn = "123456789"
            val temporaryPersonId = UUID.randomUUID()
            val userName = "fakeUserName"
            val persoon = createPersoon(bsn = bsn)
            every { loggedInUserInstance.get().username } returns userName
            every { brpClientService.retrievePersoon(bsn, null, userName) } returns persoon
            every { klantClientService.findDigitalAddressesForNaturalPerson(bsn) } returns emptyList()
            every { identificationService.replaceKeyWithBsn(temporaryPersonId) } returns bsn

            `when`("when the person is retrieved") {
                val restPersoon = klantRestService.readPersoon(temporaryPersonId)

                then("the person should be returned and should not have contact details") {
                    with(restPersoon) {
                        this.temporaryPersonId shouldBe temporaryPersonId
                        this.bsn shouldBe bsn
                        this.geslacht shouldBe persoon.geslacht
                        this.emailadres shouldBe null
                        this.telefoonnummer shouldBe null
                    }
                }
            }
        }

        given("A person with a BSN which exists in the klanten client but not in the BRP client") {
            val bsn = "123456789"
            val temporaryPersonId = UUID.randomUUID()
            val userName = "fakeUserName"
            every { loggedInUserInstance.get().username } returns userName
            every { brpClientService.retrievePersoon(bsn, null, userName) } returns null
            every { identificationService.replaceKeyWithBsn(temporaryPersonId) } returns bsn

            `when`("when the person is retrieved") {
                val exception = shouldThrow<BrpPersonNotFoundException> {
                    klantRestService.readPersoon(temporaryPersonId)
                }

                then("an exception should be thrown") {
                    exception.message shouldBe "Geen persoon gevonden voor BSN '$bsn'"
                }
            }
        }

        given("A person with a BSN which does not exist in the klanten client nor in the BRP client") {
            val bsn = "123456789"
            val temporaryPersonId = UUID.randomUUID()
            val userName = "fakeUserName"
            every { loggedInUserInstance.get().username } returns userName
            every { brpClientService.retrievePersoon(bsn, zaaktypeUuid, userName) } returns null
            every { identificationService.replaceKeyWithBsn(temporaryPersonId) } returns bsn

            `when`("when the person is retrieved") {
                val exception = shouldThrow<BrpPersonNotFoundException> {
                    klantRestService.readPersoon(temporaryPersonId, zaaktypeUuid)
                }

                then("an exception should be thrown") {
                    exception.message shouldBe "Geen persoon gevonden voor BSN '$bsn'"
                }
            }
        }
    }

    context("Reading a rechtspersoon by KVK nummer") {
        given(
            "A rechtspersoon with a matching KVK nummer in the KVK client and contact details in the klanten client"
        ) {
            val rsin = "123456789"
            val name = "fakeName"
            val kvkNummer = "12345678"
            val postcode = "fakePostcode"
            val digitalAddressesList = createDigitalAddresses("+123-456-789", "fake@example.com")
            every { kvkClientService.findRechtspersoonByKvkNummer(kvkNummer) } returns createResultaatItem(
                rsin = rsin,
                naam = name,
                kvkNummer = kvkNummer,
                vestingsnummer = null,
                adres = createAdresWithBinnenlandsAdres(postcode = postcode),
                type = "rechtspersoon"
            )
            every {
                klantClientService.findDigitalAddressesForNonNaturalPerson(kvkNummer)
            } returns digitalAddressesList

            `when`("when the rechtspersoon is retrieved by KVK nummer") {
                val restBedrijf = klantRestService.readRechtspersoonByKvkNummer(kvkNummer)

                then("the rechtspersoon should be returned including contact details") {
                    with(restBedrijf) {
                        this.rsin shouldBe rsin
                        this.naam shouldBe name
                        this.kvkNummer shouldBe kvkNummer
                        this.vestigingsnummer shouldBe null
                        this.type shouldBe BedrijfType.RECHTSPERSOON
                        this.telefoonnummer shouldBe "+123-456-789"
                        this.emailadres shouldBe "fake@example.com"
                        with(this.adres!!) {
                            type shouldBe RestBedrijfAdresType.BEZOEKADRES
                            isAfgeschermd shouldBe false
                            this.postcode shouldBe postcode
                        }
                    }
                }
            }
        }

        given(
            "A rechtspersoon with a matching KVK nummer in the KVK client but no contact details in the klanten client"
        ) {
            val rsin = "123456789"
            val name = "fakeName"
            val kvkNummer = "12345678"
            val postcode = "fakePostcode"
            every { kvkClientService.findRechtspersoonByKvkNummer(kvkNummer) } returns createResultaatItem(
                rsin = rsin,
                naam = name,
                kvkNummer = kvkNummer,
                vestingsnummer = null,
                adres = createAdresWithBinnenlandsAdres(postcode = postcode),
                type = "rechtspersoon"
            )
            every {
                klantClientService.findDigitalAddressesForNonNaturalPerson(kvkNummer)
            } returns emptyList()

            `when`("when the rechtspersoon is retrieved by KVK nummer") {
                val restBedrijf = klantRestService.readRechtspersoonByKvkNummer(kvkNummer)

                then("the rechtspersoon should be returned without contact details") {
                    with(restBedrijf) {
                        this.rsin shouldBe rsin
                        this.naam shouldBe name
                        this.kvkNummer shouldBe kvkNummer
                        this.vestigingsnummer shouldBe null
                        this.telefoonnummer shouldBe null
                        this.emailadres shouldBe null
                        with(this.adres!!) {
                            type shouldBe RestBedrijfAdresType.BEZOEKADRES
                            isAfgeschermd shouldBe false
                            this.postcode shouldBe postcode
                        }
                    }
                }
            }
        }

        given("A person with a BSN which does not exist in the klanten client but does exist in the BRP client") {
            val bsn = "123456789"
            val temporaryPersonId = UUID.randomUUID()
            val userName = "fakeUserName"
            val persoon = createPersoon(bsn = bsn)
            every { loggedInUserInstance.get().username } returns userName
            every { brpClientService.retrievePersoon(bsn, null, userName) } returns persoon
            every { klantClientService.findDigitalAddressesForNaturalPerson(bsn) } returns emptyList()
            every { identificationService.replaceKeyWithBsn(temporaryPersonId) } returns bsn

            `when`("when the person is retrieved") {
                val restPersoon = klantRestService.readPersoon(temporaryPersonId)

                then("the person should be returned and should not have contact details") {
                    with(restPersoon) {
                        this.temporaryPersonId shouldBe temporaryPersonId
                        this.bsn shouldBe bsn
                        this.geslacht shouldBe persoon.geslacht
                        this.emailadres shouldBe null
                        this.telefoonnummer shouldBe null
                    }
                }
            }
        }

        given("A person with a BSN which exists in the klanten client but not in the BRP client") {
            val bsn = "123456789"
            val temporaryPersonId = UUID.randomUUID()
            val userName = "fakeUserName"
            every { loggedInUserInstance.get().username } returns userName
            every { brpClientService.retrievePersoon(bsn, zaaktypeUuid, userName) } returns null
            every { identificationService.replaceKeyWithBsn(temporaryPersonId) } returns bsn

            `when`("when the person is retrieved") {
                val exception = shouldThrow<BrpPersonNotFoundException> {
                    klantRestService.readPersoon(temporaryPersonId, zaaktypeUuid)
                }

                then("an exception should be thrown") {
                    exception.message shouldBe "Geen persoon gevonden voor BSN '$bsn'"
                }
            }
        }

        given("A person with a BSN which does not exist in the klanten client nor in the BRP client") {
            val bsn = "123456789"
            val temporaryPersonId = UUID.randomUUID()
            val userName = "fakeUserName"
            every { loggedInUserInstance.get().username } returns userName
            every { brpClientService.retrievePersoon(bsn, null, userName) } returns null
            every { identificationService.replaceKeyWithBsn(temporaryPersonId) } returns bsn

            `when`("when the person is retrieved") {
                val exception = shouldThrow<BrpPersonNotFoundException> {
                    klantRestService.readPersoon(temporaryPersonId)
                }

                then("an exception should be thrown") {
                    exception.message shouldBe "Geen persoon gevonden voor BSN '$bsn'"
                }
            }
        }
    }

    context("Reading a vestigingsprofiel") {
        given("A KVK vestigingsprofiel including werkzame personen, activiteiten and adressen") {
            val vestiging = createVestiging(
                sbiActiviteiten = listOf(
                    createSBIActiviteit(
                        sbiCode = "fakeSbiCode1",
                        sbiOmschrijving = "fakeSbiOmschrijving1",
                        indHoofdactiviteit = "nee"
                    ),
                    createSBIActiviteit(
                        sbiCode = "fakeSbiCode2",
                        sbiOmschrijving = "fakeSbiOmschrijving2",
                        indHoofdactiviteit = "ja"
                    ),
                    createSBIActiviteit(
                        sbiCode = "fakeSbiCode3",
                        sbiOmschrijving = "fakeSbiOmschrijving3",
                        indHoofdactiviteit = "nee"
                    )
                ),
                adressen = listOf(
                    createVestigingsAdres(
                        type = "bezoekadres",
                        indAfgeschermd = "nee",
                        volledigAdres = "fakeVolledigAdres1"
                    ),
                    createVestigingsAdres(
                        type = "correspondentieadres",
                        indAfgeschermd = "ja",
                        volledigAdres = "fakeVolledigAdres2"
                    )
                )
            )
            every { kvkClientService.findVestigingsprofiel(vestiging.vestigingsnummer) } returns vestiging

            `when`("the vestigingsprofiel is requested for a given vestigingsnummer") {
                val vestigingsProfiel = klantRestService.readVestigingsprofiel(vestiging.vestigingsnummer)

                then("the vestigingsprofiel is returned correctly") {
                    with(vestigingsProfiel) {
                        this.vestigingsnummer shouldBe vestiging.vestigingsnummer
                        this.kvkNummer shouldBe vestiging.kvkNummer
                        this.eersteHandelsnaam shouldBe vestiging.eersteHandelsnaam
                        this.rsin shouldBe vestiging.rsin
                        this.totaalWerkzamePersonen shouldBe vestiging.totaalWerkzamePersonen
                        this.deeltijdWerkzamePersonen shouldBe vestiging.deeltijdWerkzamePersonen
                        this.voltijdWerkzamePersonen shouldBe vestiging.voltijdWerkzamePersonen
                        // the SBI activiteiten list is the list of descriptions of the non-hoofd activiteiten
                        this.sbiActiviteiten shouldBe listOf("fakeSbiOmschrijving1", "fakeSbiOmschrijving3")
                        this.sbiHoofdActiviteit shouldBe "fakeSbiOmschrijving2"
                        with(this.adressen!!) {
                            size shouldBe 2
                            with(this[0]) {
                                type shouldBe RestBedrijfAdresType.BEZOEKADRES
                                isAfgeschermd shouldBe false
                                volledigAdres shouldBe "fakeVolledigAdres1"
                            }
                            with(this[1]) {
                                type shouldBe RestBedrijfAdresType.CORRESPONDENTIEADRES
                                isAfgeschermd shouldBe true
                                volledigAdres shouldBe "fakeVolledigAdres2"
                            }
                        }
                    }
                }
            }
        }
    }

    context("Reading a readbasisprofiel") {
        given("A KVK basisprofiel for a rechtspersoon with all fields populated") {
            val kvkNummer = "12345678"
            val basisprofiel = createBasisprofiel(
                kvkNummer = kvkNummer,
                sbiActiviteiten = listOf(
                    createBasisprofielSBIActiviteit(
                        sbiOmschrijving = "fakeHoofdactiviteit",
                        indHoofdactiviteit = "ja"
                    ),
                    createBasisprofielSBIActiviteit(
                        sbiOmschrijving = "fakeNevenactiviteit1",
                        indHoofdactiviteit = "nee"
                    ),
                    createBasisprofielSBIActiviteit(
                        sbiOmschrijving = "fakeNevenactiviteit2",
                        indHoofdactiviteit = "nee"
                    )
                ),
                handelsnamen = listOf(
                    createHandelsnaam(naam = "fakeHandelsnaam1", volgorde = 2),
                    createHandelsnaam(naam = "fakeHandelsnaam2", volgorde = 1)
                ),
                eigenaar = createEigenaar(
                    rsin = "fakeRsin",
                    rechtsvorm = "fakeRechtsvorm",
                    uitgebreideRechtsvorm = "fakeUitgebreideRechtsvorm",
                    adressen = listOf(
                        createBasisprofielAdres(
                            type = "bezoekadres",
                            indAfgeschermd = "nee",
                            volledigAdres = "fakeAdres1"
                        ),
                        createBasisprofielAdres(
                            type = "correspondentieadres",
                            indAfgeschermd = "ja",
                            volledigAdres = "fakeAdres2"
                        )
                    ),
                    websites = listOf("https://fake.nl", "https://other.nl")
                )
            )
            every { kvkClientService.findBasisprofiel(kvkNummer) } returns basisprofiel

            `when`("the basisprofiel is requested for a given KVK nummer") {
                val restBedrijfsprofiel = klantRestService.readBasisprofiel(kvkNummer)

                then("the basisprofiel is returned with all fields mapped correctly") {
                    with(restBedrijfsprofiel) {
                        this.kvkNummer shouldBe kvkNummer
                        this.totaalWerkzamePersonen shouldBe basisprofiel.totaalWerkzamePersonen
                        this.statutaireNaam shouldBe basisprofiel.statutaireNaam
                        this.eersteHandelsnaam shouldBe "fakeHandelsnaam2"
                        this.sbiHoofdActiviteit shouldBe "fakeHoofdactiviteit"
                        this.sbiActiviteiten shouldBe listOf("fakeNevenactiviteit1", "fakeNevenactiviteit2")
                        this.rsin shouldBe "fakeRsin"
                        this.rechtsvorm shouldBe "fakeRechtsvorm"
                        this.uitgebreideRechtsvorm shouldBe "fakeUitgebreideRechtsvorm"
                        this.website shouldBe "https://fake.nl"
                        with(this.adressen!!) {
                            size shouldBe 2
                            with(this[0]) {
                                type shouldBe RestBedrijfAdresType.BEZOEKADRES
                                isAfgeschermd shouldBe false
                                volledigAdres shouldBe "fakeAdres1"
                            }
                            with(this[1]) {
                                type shouldBe RestBedrijfAdresType.CORRESPONDENTIEADRES
                                isAfgeschermd shouldBe true
                                volledigAdres shouldBe "fakeAdres2"
                            }
                        }
                    }
                }
            }
        }

        given("A KVK basisprofiel without an eigenaar") {
            val kvkNummer = "12345678"
            val basisprofiel = createBasisprofiel(kvkNummer = kvkNummer, eigenaar = null)
            every { kvkClientService.findBasisprofiel(kvkNummer) } returns basisprofiel

            `when`("the basisprofiel is requested for a given KVK nummer") {
                val restBedrijfsprofiel = klantRestService.readBasisprofiel(kvkNummer)

                then("the basisprofiel is returned with null eigenaar fields") {
                    with(restBedrijfsprofiel) {
                        this.kvkNummer shouldBe kvkNummer
                        this.rsin shouldBe null
                        this.rechtsvorm shouldBe null
                        this.uitgebreideRechtsvorm shouldBe null
                        this.adressen shouldBe null
                        this.website shouldBe null
                    }
                }
            }
        }

        given("No KVK basisprofiel found for the given KVK nummer") {
            val kvkNummer = "12345678"
            every { kvkClientService.findBasisprofiel(kvkNummer) } returns null

            `when`("the basisprofiel is requested for a given KVK nummer") {
                val exception = shouldThrow<RechtspersoonNotFoundException> {
                    klantRestService.readBasisprofiel(kvkNummer)
                }

                then("a RechtspersoonNotFoundException is thrown") {
                    exception.message shouldBe "Geen basisprofiel gevonden voor KVK nummer '$kvkNummer'"
                }
            }
        }
    }

    context("Finding a vestigingsprofiel") {
        given("A KVK vestigingsprofiel without data about werkzame personen nor about activiteiten") {
            val vestiging = createVestiging(
                voltijdWerkzamePersonen = null,
                deeltijdWerkzamePersonen = null,
                totaalWerkzamePersonen = null,
                sbiActiviteiten = null,
                adressen = null
            )
            every { kvkClientService.findVestigingsprofiel(vestiging.vestigingsnummer) } returns vestiging

            `when`("the vestigingsprofiel is requested for a given vestigingsnummer") {
                val vestigingsProfiel = klantRestService.readVestigingsprofiel(vestiging.vestigingsnummer)

                then("the vestigingsprofiel is returned correctly") {
                    with(vestigingsProfiel) {
                        this.vestigingsnummer shouldBe vestiging.vestigingsnummer
                        this.kvkNummer shouldBe vestiging.kvkNummer
                        this.eersteHandelsnaam shouldBe vestiging.eersteHandelsnaam
                        this.rsin shouldBe vestiging.rsin
                        this.totaalWerkzamePersonen shouldBe vestiging.totaalWerkzamePersonen
                        this.deeltijdWerkzamePersonen shouldBe vestiging.deeltijdWerkzamePersonen
                        this.voltijdWerkzamePersonen shouldBe vestiging.voltijdWerkzamePersonen
                        this.sbiActiviteiten shouldBe null
                        this.sbiHoofdActiviteit shouldBe null
                        this.adressen shouldBe null
                    }
                }
            }
        }
    }

    context("Listing bedrijven") {
        given("A KVK company with a KVK number and a vestigings number") {
            val restListBedrijvenParameters = createRestListBedrijvenParameters()
            val resultaatItem = createResultaatItem(
                naam = "fakeName",
                kvkNummer = "fakeKvkNummer",
                type = "rechtspersoon",
                vestingsnummer = "fakeVestigingsnummer",
                rsin = null
            )
            every { kvkClientService.search(any()).resultaten } returns listOf(resultaatItem)

            `when`("the listBedrijven function is called") {
                val result = klantRestService.listBedrijven(restListBedrijvenParameters)

                then("the result should contain the expected company") {
                    result.results.size shouldBe 1
                    with(result.results.first()) {
                        this.naam shouldBe "fakeName"
                        this.kvkNummer shouldBe "fakeKvkNummer"
                        this.type shouldBe BedrijfType.RECHTSPERSOON
                        this.vestigingsnummer shouldBe "fakeVestigingsnummer"
                    }
                }
            }
        }

        given("A request with just a vestigings number") {
            val restListBedrijvenParameters = createRestListBedrijvenParameters(
                kvkNummer = null
            )
            val resultaatItem = createResultaatItem(
                naam = "fakeName",
                kvkNummer = "fakeKvkNummer",
                type = "rechtspersoon",
                vestingsnummer = "fakeVestigingsnummer",
                rsin = null
            )
            every { kvkClientService.search(any()).resultaten } returns listOf(resultaatItem)

            `when`("the listBedrijven function is called") {
                val result = klantRestService.listBedrijven(restListBedrijvenParameters)

                then("the result should contain the CoC-number") {
                    result.results.size shouldBe 1
                    with(result.results.first()) {
                        this.kvkNummer shouldBe "fakeKvkNummer"
                    }
                }
            }
        }

        given("A KVK company with only a KVK nummer but without a vestigingsnummer and without a RSIN") {
            val resultaatItem = createResultaatItem(
                naam = "fakeName",
                kvkNummer = "fakeKvkNummer",
                rsin = null,
                type = "rechtspersoon",
                vestingsnummer = null
            )
            every { kvkClientService.search(any()).resultaten } returns listOf(resultaatItem)

            `when`("the listBedrijven function is called") {
                val result = klantRestService.listBedrijven(createRestListBedrijvenParameters())

                then(
                    "the result should contain the company since the available company is koppelbaar since it has a KVK number"
                ) {
                    result.results.size shouldBe 1
                }
            }
        }

        given("A KVK company with a KVK nummer and an RSIN but without a vestigingsnummer") {
            val resultaatItem = createResultaatItem(
                naam = "fakeName",
                kvkNummer = "fakeKvkNummer",
                rsin = "fakeRsin",
                type = "rechtspersoon",
                vestingsnummer = null
            )
            every { kvkClientService.search(any()).resultaten } returns listOf(resultaatItem)

            `when`("the listBedrijven function is called") {
                val result = klantRestService.listBedrijven(createRestListBedrijvenParameters())

                then(
                    "the result should contain the company since the available company is koppelbaar since it has a KVK number"
                ) {
                    result.results.size shouldBe 1
                }
            }
        }

        given("A KVK company without a KVK nummer and without a vestigingsnummer but with an RSIN") {
            val resultaatItem = createResultaatItem(
                naam = "fakeName",
                kvkNummer = null,
                rsin = "fakeRsin",
                type = "rechtspersoon",
                vestingsnummer = null
            )
            every { kvkClientService.search(any()).resultaten } returns listOf(resultaatItem)

            `when`("the listBedrijven function is called") {
                val result = klantRestService.listBedrijven(createRestListBedrijvenParameters())

                then(
                    """
                        the result should contain no results since the available company is not koppelbaar since it lacks a KVK number
                         or a vestigingsnummer
                    """.trimIndent()
                ) {
                    result.results.size shouldBe 0
                }
            }
        }
    }

    context("Listing personen") {
        given("A person exists for a given BSN") {
            val bsn = "123456789"
            val userName = "testUser"
            val temporaryPersonId = UUID.randomUUID()
            val person = createPersoon(bsn = bsn)
            val restListPersonenParameters = RestListPersonenParameters(bsn = bsn)

            every { policyService.readBrpRechten(gemeenteCode = null) } returns createBrpRechten()
            every { loggedInUserInstance.get().username } returns userName
            every {
                brpClientService.retrievePersoon(bsn, any(), any())
            } returns person
            every { identificationService.replaceBsnWithKey(bsn) } returns temporaryPersonId

            `when`("listPersonen is called") {
                val result = klantRestService.listPersonen(restListPersonenParameters)

                then("it should return the found person in the result") {
                    verify { brpClientService.retrievePersoon(bsn, any(), any()) }
                    result.results.size shouldBe 1
                }
            }
        }

        given("No person exists for a given BSN") {
            val bsn = "123456789"
            val userName = "testUser"
            val restListPersonenParameters = RestListPersonenParameters(bsn = bsn)

            every { policyService.readBrpRechten(gemeenteCode = null) } returns createBrpRechten()
            every { loggedInUserInstance.get().username } returns userName
            every {
                brpClientService.retrievePersoon(bsn, any(), any())
            } returns null

            `when`("listPersonen is called no persoon is found") {
                val result = klantRestService.listPersonen(restListPersonenParameters)

                then("the result should be empty") {
                    result.results shouldBe emptyList()
                }
            }
        }

        given("The logged-in user does not have the brpZoeken permission") {
            val restListPersonenParameters = RestListPersonenParameters(bsn = "123456789")

            every { policyService.readBrpRechten(gemeenteCode = null) } returns createBrpRechten(zoeken = false)

            `when`("listPersonen is called") {
                val exception = shouldThrow<PolicyException> {
                    klantRestService.listPersonen(restListPersonenParameters)
                }

                then("a PolicyException should be thrown") {
                    exception::class shouldBe PolicyException::class
                }
            }
        }

        given("The logged-in user does not have the brpZoeken permission for the specified gemeenteVanInschrijving") {
            val restListPersonenParameters =
                RestListPersonenParameters(bsn = "123456789", gemeenteVanInschrijving = "12345")

            every {
                policyService.readBrpRechten(gemeenteCode = restListPersonenParameters.gemeenteVanInschrijving)
            } returns createBrpRechten(zoeken = false)

            `when`("listPersonen is called") {
                val exception = shouldThrow<PolicyException> {
                    klantRestService.listPersonen(restListPersonenParameters)
                }

                then("a PolicyException should be thrown") {
                    exception::class shouldBe PolicyException::class
                }
            }
        }

        given("Persons are queried using search parameters (no BSN)") {
            val restListPersonenParameters = RestListPersonenParameters(
                geslachtsnaam = "Jansen",
                geboortedatum = LocalDate.of(1990, 1, 1)
            )
            val bsn = "987654321"
            val userName = "testUser"
            val temporaryPersonId = UUID.randomUUID()
            val person = createPersoonBeperkt(bsn = bsn)
            val personenResponse = createZoekMetGeslachtsnaamEnGeboortedatumResponse(listOf(person))

            every { policyService.readBrpRechten(gemeenteCode = null) } returns createBrpRechten()
            every { loggedInUserInstance.get().username } returns userName
            every {
                brpClientService.queryPersonen(any(), any(), any())
            } returns personenResponse
            every { identificationService.replaceBsnWithKey(bsn) } returns temporaryPersonId

            `when`("listPersonen is called") {
                val result = klantRestService.listPersonen(restListPersonenParameters)

                then("it should return the searched person in the result") {
                    verify {
                        brpClientService.queryPersonen(
                            restListPersonenParameters.toPersonenQuery(),
                            any(),
                            any()
                        )
                    }
                    result.results.size shouldBe 1
                }
                then("retrievePersonen should not be called") {
                    verify(exactly = 0) {
                        brpClientService.retrievePersoon(any(), any(), any())
                    }
                }
            }
        }
    }

    context("Personen parameters") {
        given("A user with the BRP zoeken overall role") {
            val loggedInUser = mockk<LoggedInUser>()
            every { loggedInUserInstance.get() } returns loggedInUser
            every { loggedInUser.overallRoles } returns setOf(ROLE_NAME_BRP_ZOEKEN)

            `when`("personenParameters is called") {
                val result = klantRestService.personenParameters()

                then("it should return valid queries with mustSpecifyGemeente set to false") {
                    result.size shouldBe 5
                    result[0].gemeenteVanInschrijving shouldBe RestPersonenParameters.Cardinaliteit.NON
                }
            }
        }

        given("A user without the BRP zoeken overall role") {
            val loggedInUser = mockk<LoggedInUser>()
            every { loggedInUserInstance.get() } returns loggedInUser
            every { loggedInUser.overallRoles } returns emptySet()

            `when`("personenParameters is called") {
                val result = klantRestService.personenParameters()

                then("it should return valid queries with mustSpecifyGemeente set to true") {
                    result.size shouldBe 5
                    result[0].gemeenteVanInschrijving shouldBe RestPersonenParameters.Cardinaliteit.REQ
                }
            }
        }
    }

    context("Listing BRP gemeenten") {
        given("A user with BRP gemeenten") {
            val loggedInUser = mockk<LoggedInUser>()
            every { loggedInUserInstance.get() } returns loggedInUser
            every { loggedInUser.brpGemeenten } returns mapOf(
                "0344" to "fakeGemeenteNaam1",
                "0599" to "fakeGemeenteNaam2"
            )

            `when`("listAuthorisedBrpGemeenten is called") {
                val result = klantRestService.listAuthorisedBrpGemeenten()

                then("it should return the BRP gemeenten as RestBrpGemeente list") {
                    result.size shouldBe 2
                    result[0].code shouldBe "0344"
                    result[0].naam shouldBe "fakeGemeenteNaam1"
                    result[1].code shouldBe "0599"
                    result[1].naam shouldBe "fakeGemeenteNaam2"
                }
            }
        }

        given("A user without BRP gemeenten") {
            val loggedInUser = mockk<LoggedInUser>()
            every { loggedInUserInstance.get() } returns loggedInUser
            every { loggedInUser.brpGemeenten } returns emptyMap()

            `when`("listAuthorisedBrpGemeenten is called") {
                val result = klantRestService.listAuthorisedBrpGemeenten()

                then("it should return an empty list") {
                    result shouldBe emptyList()
                }
            }
        }
    }
    context("List contactmomenten") {
        given("Parameters without a BSN and without a vestigingsnummer") {
            val parameters = RestListContactmomentenParameters(page = 0)

            `when`("listContactmomenten is called") {
                val exception = shouldThrow<InputValidationFailedException> {
                    klantRestService.listContactmomenten(parameters)
                }

                then("the request is rejected without calling the klanten client") {
                    exception.message shouldBe "Either a BSN or a vestigingsnummer is required to list contactmomenten"
                    verify(exactly = 0) { klantClientService.listExpandBetrokkenen(any(), any()) }
                }
            }
        }
    }
})
