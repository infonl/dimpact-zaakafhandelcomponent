/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search.converter

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import jakarta.ws.rs.NotFoundException
import nl.info.client.zgw.brc.BrcClientService
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObject
import nl.info.client.zgw.drc.model.createOndertekening
import nl.info.client.zgw.drc.model.generated.EnkelvoudigInformatieObject
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.model.createZaakInformatieobjectForReads
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.createInformatieObjectType
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.zac.enkelvoudiginformatieobject.EnkelvoudigInformatieObjectLockService
import nl.info.zac.enkelvoudiginformatieobject.model.createEnkelvoudigInformatieObjectLock
import nl.info.zac.identity.IdentityService
import nl.info.zac.identity.model.createUser
import nl.info.zac.search.ReindexSupportService
import nl.info.zac.search.model.DocumentIndicatie
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.search.model.createZaakAutorisatieGegevens
import nl.info.zac.time.ZacTime
import java.net.URI
import java.time.LocalDate
import java.util.Date
import java.util.UUID

class DocumentZoekObjectConverterTest : BehaviorSpec({
    val identityService = mockk<IdentityService>()
    val brcClientService = mockk<BrcClientService>()
    val ztcClientService = mockk<ZtcClientService>()
    val drcClientService = mockk<DrcClientService>()
    val zrcClientService = mockk<ZrcClientService>()
    val enkelvoudigInformatieObjectLockService = mockk<EnkelvoudigInformatieObjectLockService>()
    val reindexSupportService = mockk<ReindexSupportService>()
    val documentZoekObjectConverter = DocumentZoekObjectConverter(
        identityService = identityService,
        brcClientService = brcClientService,
        ztcClientService = ztcClientService,
        drcClientService = drcClientService,
        zrcClientService = zrcClientService,
        enkelvoudigInformatieObjectLockService = enkelvoudigInformatieObjectLockService,
        reindexSupportService = reindexSupportService
    )

    afterEach {
        checkUnnecessaryStub()
    }

    given(
        """
            An enkelvoudig informatieobject with no indicatiegebruiksrecht
            and a related zaakinformatieobject for a zaak without an einddatum
        """
    ) {
        val documentUUID = UUID.randomUUID()
        val zaaktypeUUID = UUID.randomUUID()
        val informatieObjectType = createInformatieObjectType()
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(
            uuid = documentUUID,
            indicatieGebruiksrecht = null
        )
        val zaakInformatieobject = createZaakInformatieobjectForReads(informatieobject = URI("https://example.com/$documentUUID"))
        val zaakType = createZaakType(uri = URI("https://example.com/zaaktypes/$zaaktypeUUID"))
        val zaak = createZaak(
            zaaktypeUri = zaakType.url,
            archiefnominatie = null
        )

        every { drcClientService.readEnkelvoudigInformatieobject(documentUUID) } returns enkelvoudigInformatieObject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns listOf(zaakInformatieobject)
        every { zrcClientService.readZaak(any<UUID>()) } returns zaak
        every { ztcClientService.readZaaktype(any<URI>()) } returns zaakType
        every { ztcClientService.readInformatieobjecttype(any<URI>()) } returns informatieObjectType
        every { brcClientService.isInformatieObjectGekoppeldAanBesluit(any()) } returns false
        every { reindexSupportService.zaakAutorisatieGegevens(zaak.uuid) } returns createZaakAutorisatieGegevens(
            isZaakspecifiekGeautoriseerd = true,
            geautoriseerdeMedewerkers = listOf(
                "fakeZaakBehandelaarId",
                "fakeZaakspecifiekGeautoriseerdeMedewerkerId"
            )
        )

        `when`("convert is called on the UUID of the enkelvoudig informatieobject") {
            val documentZoekObject = documentZoekObjectConverter.convert(documentUUID.toString())

            then("it should return the expected DocumentZoekObject without any indicaties") {
                with(documentZoekObject!!) {
                    identificatie shouldBe enkelvoudigInformatieObject.identificatie
                    titel shouldBe enkelvoudigInformatieObject.titel
                    beschrijving shouldBe enkelvoudigInformatieObject.beschrijving
                    zaaktypeOmschrijving shouldBe zaakType.omschrijving
                    zaaktypeUuid shouldBe zaaktypeUUID.toString()
                    zaaktypeIdentificatie shouldBe zaakType.identificatie
                    zaakIdentificatie shouldBe zaak.identificatie
                    zaakUuid shouldBe zaak.uuid.toString()
                    isZaakAfgehandeld shouldBe false
                    isZaakspecifiekGeautoriseerd shouldBe true
                    getDocumentIndicaties().size shouldBe 0
                }
            }

            then(
                "every geautoriseerde medewerker of the zaak is indexed, so that a medewerker holding only " +
                    "the 'Zaakspecifiek geautoriseerde medewerker' rol can find the document"
            ) {
                documentZoekObject!!.zaakGeautoriseerdeMedewerkers shouldBe listOf(
                    "fakeZaakBehandelaarId",
                    "fakeZaakspecifiekGeautoriseerdeMedewerkerId"
                )
            }
        }
    }

    given(
        """
            An enkelvoudig informatieobject with an 'indicatie gebruiksrecht'
            and a related zaakinformatieobject for a zaak with an einddatum
            """
    ) {
        val documentUUID = UUID.randomUUID()
        val zaaktypeUUID = UUID.randomUUID()
        val informatieObjectType = createInformatieObjectType()
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(
            uuid = documentUUID,
            indicatieGebruiksrecht = true
        )
        val zaakInformatieobject = createZaakInformatieobjectForReads(informatieobject = URI("https://example.com/$documentUUID"))
        val zaakType = createZaakType(uri = URI("https://example.com/zaaktypes/$zaaktypeUUID"))
        val zaak = createZaak(
            zaaktypeUri = zaakType.url,
            endDate = ZacTime.today()
        )

        every { drcClientService.readEnkelvoudigInformatieobject(documentUUID) } returns enkelvoudigInformatieObject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns listOf(zaakInformatieobject)
        every { zrcClientService.readZaak(any<UUID>()) } returns zaak
        every { ztcClientService.readZaaktype(any<URI>()) } returns zaakType
        every { ztcClientService.readInformatieobjecttype(any<URI>()) } returns informatieObjectType
        every { brcClientService.isInformatieObjectGekoppeldAanBesluit(any()) } returns false
        every { reindexSupportService.zaakAutorisatieGegevens(zaak.uuid) } returns ZaakAutorisatieGegevens(
            isZaakspecifiekGeautoriseerd = false
        ) {
            error("the geautoriseerde medewerkers of a zaak that is not zaakspecifiek geautoriseerd are never resolved")
        }

        `when`("convert is called on the UUID of the enkelvoudig informatieobject") {
            val documentZoekObject = documentZoekObjectConverter.convert(documentUUID.toString())

            then("it should return the expected DocumentZoekObject with an 'indicatie gebruiksrecht'") {
                with(documentZoekObject!!) {
                    identificatie shouldBe enkelvoudigInformatieObject.identificatie
                    titel shouldBe enkelvoudigInformatieObject.titel
                    beschrijving shouldBe enkelvoudigInformatieObject.beschrijving
                    zaaktypeOmschrijving shouldBe zaakType.omschrijving
                    zaaktypeUuid shouldBe zaaktypeUUID.toString()
                    zaaktypeIdentificatie shouldBe zaakType.identificatie
                    zaakIdentificatie shouldBe zaak.identificatie
                    zaakUuid shouldBe zaak.uuid.toString()
                    isZaakAfgehandeld shouldBe true
                    isZaakspecifiekGeautoriseerd shouldBe false
                    zaakGeautoriseerdeMedewerkers shouldBe emptyList()
                    with(getDocumentIndicaties()) {
                        size shouldBe 1
                        first() shouldBe DocumentIndicatie.GEBRUIKSRECHT
                    }
                }
            }
        }
    }

    given(
        """
            An enkelvoudig informatieobject with a null 'bestandsomvang'
            and a related zaakinformatieobject for a zaak
        """
    ) {
        val documentUUID = UUID.randomUUID()
        val zaaktypeUUID = UUID.randomUUID()
        val informatieObjectType = createInformatieObjectType()
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(
            uuid = documentUUID,
            indicatieGebruiksrecht = null,
            bestandsomvang = null
        )
        val zaakInformatieobject = createZaakInformatieobjectForReads(informatieobject = URI("https://example.com/$documentUUID"))
        val zaakType = createZaakType(uri = URI("https://example.com/zaaktypes/$zaaktypeUUID"))
        val zaak = createZaak(
            zaaktypeUri = zaakType.url,
            archiefnominatie = null
        )

        every { drcClientService.readEnkelvoudigInformatieobject(documentUUID) } returns enkelvoudigInformatieObject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns listOf(zaakInformatieobject)
        every { zrcClientService.readZaak(any<UUID>()) } returns zaak
        every { ztcClientService.readZaaktype(any<URI>()) } returns zaakType
        every { ztcClientService.readInformatieobjecttype(any<URI>()) } returns informatieObjectType
        every { brcClientService.isInformatieObjectGekoppeldAanBesluit(any()) } returns false
        every { reindexSupportService.zaakAutorisatieGegevens(zaak.uuid) } returns createZaakAutorisatieGegevens()

        `when`("convert is called on the UUID of the enkelvoudig informatieobject") {
            val documentZoekObject = documentZoekObjectConverter.convert(documentUUID.toString())

            then("it should return the expected DocumentZoekObject with a 'bestandsomvang' of 0") {
                documentZoekObject!!.bestandsomvang shouldBe 0
            }
        }
    }

    given("an already-retrieved zaak and zaakinformatieobject, converted via the zaak-driven combined reindex entry point") {
        val documentUUID = UUID.randomUUID()
        val zaaktypeUUID = UUID.randomUUID()
        val informatieObjectType = createInformatieObjectType()
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(
            uuid = documentUUID,
            indicatieGebruiksrecht = null
        )
        val zaakInformatieobject = createZaakInformatieobjectForReads(informatieobject = URI("https://example.com/$documentUUID"))
        val zaakType = createZaakType(uri = URI("https://example.com/zaaktypes/$zaaktypeUUID"))
        val zaak = createZaak(zaaktypeUri = zaakType.url, archiefnominatie = null)

        every { drcClientService.readEnkelvoudigInformatieobject(documentUUID) } returns enkelvoudigInformatieObject
        every { ztcClientService.readZaaktype(any<URI>()) } returns zaakType
        every { ztcClientService.readInformatieobjecttype(any<URI>()) } returns informatieObjectType
        every { brcClientService.isInformatieObjectGekoppeldAanBesluit(any()) } returns false

        `when`("convert is called with the zaak and zaakinformatieobject supplied directly") {
            val documentZoekObject = documentZoekObjectConverter.convert(
                zaakInformatieobject = zaakInformatieobject,
                zaak = zaak,
                zaakAutorisatieGegevens = { createZaakAutorisatieGegevens(isZaakspecifiekGeautoriseerd = true) }
            )

            then("the document zoek object resolves its zaak fields from the supplied zaak") {
                documentZoekObject.zaakUuid shouldBe zaak.uuid.toString()
                documentZoekObject.isZaakspecifiekGeautoriseerd shouldBe true
            }

            then(
                "neither the zaak nor the document's own zaak link is looked up again, " +
                    "since both were already supplied"
            ) {
                verify(exactly = 0) {
                    zrcClientService.readZaak(any<UUID>())
                    zrcClientService.listZaakinformatieobjecten(any<EnkelvoudigInformatieObject>())
                }
            }
        }
    }

    given("A locked enkelvoudig informatieobject with a related zaakinformatieobject for a zaak") {
        val documentUUID = UUID.randomUUID()
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(uuid = documentUUID, locked = true)
        val zaakInformatieobject = createZaakInformatieobjectForReads(informatieobject = URI("https://example.com/$documentUUID"))
        val zaakType = createZaakType()
        val zaak = createZaak(zaaktypeUri = zaakType.url)

        every { drcClientService.readEnkelvoudigInformatieobject(documentUUID) } returns enkelvoudigInformatieObject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns listOf(zaakInformatieobject)
        every { zrcClientService.readZaak(any<UUID>()) } returns zaak
        every { ztcClientService.readZaaktype(any<URI>()) } returns zaakType
        every { ztcClientService.readInformatieobjecttype(any<URI>()) } returns createInformatieObjectType()
        every { brcClientService.isInformatieObjectGekoppeldAanBesluit(any()) } returns false
        every { reindexSupportService.zaakAutorisatieGegevens(zaak.uuid) } returns createZaakAutorisatieGegevens()
        every {
            enkelvoudigInformatieObjectLockService.readLock(documentUUID)
        } returns createEnkelvoudigInformatieObjectLock(username = "fakeUsername")
        every {
            identityService.readUser(username = "fakeUsername", context = any())
        } returns createUser(username = "fakeUsername", fullName = "fakeFullName")

        `when`("convert is called on the UUID of the enkelvoudig informatieobject") {
            val documentZoekObject = documentZoekObjectConverter.convert(documentUUID.toString())

            then("the document is indexed as locked by the username and the full name of the user that locked it") {
                with(documentZoekObject!!) {
                    getDocumentIndicaties() shouldContain DocumentIndicatie.VERGRENDELD
                    vergrendeldDoorGebruikersnaam shouldBe "fakeUsername"
                    vergrendeldDoorNaam shouldBe "fakeFullName"
                }
            }
        }
    }

    given("An unsigned enkelvoudig informatieobject with an ontvangstdatum and a related zaakinformatieobject for a zaak") {
        val documentUUID = UUID.randomUUID()
        val ontvangstdatum = LocalDate.of(2026, 3, 10)
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(
            uuid = documentUUID,
            ontvangstdatum = ontvangstdatum,
            ondertekening = null
        )
        val zaakInformatieobject = createZaakInformatieobjectForReads(informatieobject = URI("https://example.com/$documentUUID"))
        val zaakType = createZaakType()
        val zaak = createZaak(zaaktypeUri = zaakType.url)

        every { drcClientService.readEnkelvoudigInformatieobject(documentUUID) } returns enkelvoudigInformatieObject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns listOf(zaakInformatieobject)
        every { zrcClientService.readZaak(any<UUID>()) } returns zaak
        every { ztcClientService.readZaaktype(any<URI>()) } returns zaakType
        every { ztcClientService.readInformatieobjecttype(any<URI>()) } returns createInformatieObjectType()
        every { brcClientService.isInformatieObjectGekoppeldAanBesluit(any()) } returns false
        every { reindexSupportService.zaakAutorisatieGegevens(zaak.uuid) } returns createZaakAutorisatieGegevens()

        `when`("convert is called on the UUID of the enkelvoudig informatieobject") {
            val documentZoekObject = documentZoekObjectConverter.convert(documentUUID.toString())

            then("the ontvangstdatum is indexed, but no ondertekening datum, because the document is not signed") {
                with(documentZoekObject!!) {
                    this.ontvangstdatum shouldBe Date.from(ontvangstdatum.atStartOfDay(ZacTime.ZONE).toInstant())
                    ondertekeningDatum.shouldBeNull()
                    getDocumentIndicaties() shouldNotContain DocumentIndicatie.ONDERTEKEND
                }
            }
        }
    }

    given("A signed enkelvoudig informatieobject with an ontvangstdatum and a related zaakinformatieobject for a zaak") {
        val documentUUID = UUID.randomUUID()
        val ontvangstdatum = LocalDate.of(2026, 3, 10)
        val ondertekeningDatum = LocalDate.of(2026, 4, 20)
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(
            uuid = documentUUID,
            ontvangstdatum = ontvangstdatum,
            ondertekening = createOndertekening(date = ondertekeningDatum)
        )
        val zaakInformatieobject = createZaakInformatieobjectForReads(informatieobject = URI("https://example.com/$documentUUID"))
        val zaakType = createZaakType()
        val zaak = createZaak(zaaktypeUri = zaakType.url)

        every { drcClientService.readEnkelvoudigInformatieobject(documentUUID) } returns enkelvoudigInformatieObject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns listOf(zaakInformatieobject)
        every { zrcClientService.readZaak(any<UUID>()) } returns zaak
        every { ztcClientService.readZaaktype(any<URI>()) } returns zaakType
        every { ztcClientService.readInformatieobjecttype(any<URI>()) } returns createInformatieObjectType()
        every { brcClientService.isInformatieObjectGekoppeldAanBesluit(any()) } returns false
        every { reindexSupportService.zaakAutorisatieGegevens(zaak.uuid) } returns createZaakAutorisatieGegevens()

        `when`("convert is called on the UUID of the enkelvoudig informatieobject") {
            val documentZoekObject = documentZoekObjectConverter.convert(documentUUID.toString())

            then("the ondertekening datum is indexed from the ondertekening and not from the ontvangstdatum") {
                with(documentZoekObject!!) {
                    this.ondertekeningDatum shouldBe Date.from(
                        ondertekeningDatum.atStartOfDay(ZacTime.ZONE).toInstant()
                    )
                    getDocumentIndicaties() shouldContain DocumentIndicatie.ONDERTEKEND
                }
            }
        }
    }

    given("An enkelvoudig informatieobject that no longer exists") {
        val documentUUID = UUID.randomUUID()
        every { drcClientService.readEnkelvoudigInformatieobject(documentUUID) } throws NotFoundException()

        `when`("convertUnlessDeleted is called on its UUID") {
            val documentZoekObject = documentZoekObjectConverter.convertUnlessDeleted(documentUUID.toString())

            then("it returns null, so that the document is removed from the index") {
                documentZoekObject shouldBe null
            }
        }
    }

    given("An enkelvoudig informatieobject whose zaak cannot be found") {
        val documentUUID = UUID.randomUUID()
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(uuid = documentUUID)
        val zaakInformatieobject = createZaakInformatieobjectForReads(informatieobject = URI("https://example.com/$documentUUID"))
        every { drcClientService.readEnkelvoudigInformatieobject(documentUUID) } returns enkelvoudigInformatieObject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns listOf(zaakInformatieobject)
        every { zrcClientService.readZaak(any<UUID>()) } throws NotFoundException("fakeZaakNotFoundMessage")

        `when`("convertUnlessDeleted is called on its UUID") {
            val notFoundException = shouldThrow<NotFoundException> {
                documentZoekObjectConverter.convertUnlessDeleted(documentUUID.toString())
            }

            then("it throws the not found of the zaak, so that a document that still exists is not removed from the index") {
                notFoundException.message shouldBe "fakeZaakNotFoundMessage"
            }
        }
    }
})
