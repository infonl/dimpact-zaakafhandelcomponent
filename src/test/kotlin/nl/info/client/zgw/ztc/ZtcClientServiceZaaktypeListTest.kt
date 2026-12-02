/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.ztc

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import nl.info.client.zgw.shared.model.Results
import nl.info.client.zgw.ztc.model.ObjectStatusFilter
import nl.info.client.zgw.ztc.model.ZaaktypeListParameters
import nl.info.client.zgw.ztc.model.createStatusType
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.client.zgw.ztc.model.generated.ZaakType
import nl.info.zac.time.ZacTime
import java.net.URI
import java.time.LocalDate
import java.util.UUID

class ZtcClientServiceZaaktypeListTest : BehaviorSpec({
    fun createZtcClientService(ztcClient: ZtcClient) = ZtcClientService(
        ztcClient = ztcClient,
        cacheMaxSize = 100L,
        cacheExpirationSeconds = 86_400L
    )

    afterEach {
        checkUnnecessaryStub()
    }

    afterSpec {
        unmockkObject(ZacTime)
    }

    val fakeToday = LocalDate.of(2026, 3, 10)
    val fakeTomorrow = fakeToday.plusDays(1)

    fun ZtcClient.stubZaaktypeList(datumGeldigheid: LocalDate?, zaakTypes: List<ZaakType>) =
        every {
            zaaktypeList(match<ZaaktypeListParameters> { it.getDatumGeldigheid() == datumGeldigheid })
        } returns Results(zaakTypes, zaakTypes.size)

    given("a catalogus with a version of a zaaktype that is valid today and an expired version") {
        val listingZtcClient = mockk<ZtcClient>()
        val listingZtcClientService = createZtcClientService(listingZtcClient)
        val catalogusUri = URI("https://example.com/catalogussen/${UUID.randomUUID()}")
        val validZaakType = createZaakType()
        val expiredZaakType = createZaakType()
        listingZtcClient.stubZaaktypeList(fakeToday, listOf(validZaakType))
        listingZtcClient.stubZaaktypeList(null, listOf(validZaakType, expiredZaakType))

        `when`("the zaaktypes valid today and all versions are listed") {
            val zaakTypesValidToday = listingZtcClientService.listZaaktypen(catalogusUri, fakeToday)
            val allZaakTypes = listingZtcClientService.listZaaktypen(catalogusUri)

            then("each list is requested with status definitief and its own datumGeldigheid") {
                zaakTypesValidToday shouldBe listOf(validZaakType)
                allZaakTypes shouldBe listOf(validZaakType, expiredZaakType)
                verify(exactly = 1) {
                    listingZtcClient.zaaktypeList(
                        match<ZaaktypeListParameters> {
                            it.getCatalogus() == catalogusUri &&
                                it.getStatus() == ObjectStatusFilter.DEFINITIEF.toValue() &&
                                it.getDatumGeldigheid() == fakeToday
                        }
                    )
                    listingZtcClient.zaaktypeList(
                        match<ZaaktypeListParameters> {
                            it.getCatalogus() == catalogusUri &&
                                it.getStatus() == ObjectStatusFilter.DEFINITIEF.toValue() &&
                                it.getDatumGeldigheid() == null
                        }
                    )
                }
            }
        }
    }

    given("only the list of zaaktypes valid today is cached") {
        val listingZtcClient = mockk<ZtcClient>()
        val listingZtcClientService = createZtcClientService(listingZtcClient)
        val catalogusUri = URI("https://example.com/catalogussen/${UUID.randomUUID()}")
        val validZaakType = createZaakType()
        val expiredZaakType = createZaakType()
        listingZtcClient.stubZaaktypeList(fakeToday, listOf(validZaakType))
        listingZtcClientService.listZaaktypen(catalogusUri, fakeToday)

        `when`("the zaaktypes valid today are listed again on the same day") {
            val zaakTypes = listingZtcClientService.listZaaktypen(catalogusUri, fakeToday)

            then("the list is answered from the cache, without a second request") {
                zaakTypes shouldBe listOf(validZaakType)
                verify(exactly = 1) { listingZtcClient.zaaktypeList(any()) }
            }
        }

        `when`("all versions are listed") {
            listingZtcClient.stubZaaktypeList(null, listOf(validZaakType, expiredZaakType))
            val zaakTypes = listingZtcClientService.listZaaktypen(catalogusUri)

            then("the list of all versions is requested, because the list of today does not answer it") {
                zaakTypes shouldBe listOf(validZaakType, expiredZaakType)
                verify(exactly = 1) {
                    listingZtcClient.zaaktypeList(match<ZaaktypeListParameters> { it.getDatumGeldigheid() == null })
                }
            }
        }
    }

    given("the list of zaaktypes valid yesterday is cached, and a version whose einde geldigheid was yesterday") {
        val listingZtcClient = mockk<ZtcClient>()
        val listingZtcClientService = createZtcClientService(listingZtcClient)
        val catalogusUri = URI("https://example.com/catalogussen/${UUID.randomUUID()}")
        val newZaakType = createZaakType()
        val zaakTypeEndingOnFirstDay = createZaakType().apply { eindeGeldigheid = fakeToday }
        listingZtcClient.stubZaaktypeList(fakeToday, listOf(zaakTypeEndingOnFirstDay))
        listingZtcClient.stubZaaktypeList(fakeTomorrow, listOf(newZaakType))
        mockkObject(ZacTime)
        every { ZacTime.today(any()) } returns fakeToday
        listingZtcClientService.listZaaktypen(catalogusUri, ZacTime.today())

        `when`("the zaaktypes valid today are listed on the next day") {
            every { ZacTime.today(any()) } returns fakeTomorrow
            val zaakTypes = listingZtcClientService.listZaaktypen(catalogusUri, ZacTime.today())

            then("the list of the new day is requested, without the version that ended the day before") {
                zaakTypes shouldBe listOf(newZaakType)
                verify(exactly = 1) {
                    listingZtcClient.zaaktypeList(match<ZaaktypeListParameters> { it.getDatumGeldigheid() == fakeToday })
                    listingZtcClient.zaaktypeList(
                        match<ZaaktypeListParameters> { it.getDatumGeldigheid() == fakeTomorrow }
                    )
                }
            }
        }
    }

    given("zaaktypen valid today that fail to load") {
        val refreshedZtcClient = mockk<ZtcClient>()
        val refreshedZtcClientService = createZtcClientService(refreshedZtcClient)
        val catalogusUri = URI("https://example.com/catalogussen/${UUID.randomUUID()}")
        val zaakType = createZaakType()
        val statusType = createStatusType().apply { zaaktype = zaakType.url }
        every {
            refreshedZtcClient.zaaktypeList(match<ZaaktypeListParameters> { it.getDatumGeldigheid() == null })
        } returns Results(listOf(zaakType), 1)
        every {
            refreshedZtcClient.zaaktypeList(match<ZaaktypeListParameters> { it.getDatumGeldigheid() != null })
        } throws RuntimeException("fakeExceptionMessage")
        every { refreshedZtcClient.statustypeList(any()) } returns Results(listOf(statusType), 1)
        every { refreshedZtcClient.resultaattypeList(any()) } returns Results(emptyList(), 0)
        every { refreshedZtcClient.besluittypeList(any()) } returns Results(emptyList(), 0)
        every { refreshedZtcClient.informatieobjecttypeList(any()) } returns Results(emptyList(), 0)
        every { refreshedZtcClient.zaaktypeinformatieobjecttypeList(any()) } returns Results(emptyList(), 0)
        every { refreshedZtcClient.eigenschapList(any()) } returns Results(emptyList(), 0)
        every { refreshedZtcClient.roltypeList(any()) } returns Results(emptyList(), 0)

        `when`("the caches are refreshed") {
            refreshedZtcClientService.refreshCaches(catalogusUri)

            then("only the list of all versions is cached, and the related types are still refreshed") {
                with(refreshedZtcClientService.estimatedCacheSizes()) {
                    this["ZTC URI -> List<ZaakType>"] shouldBe 1
                    this["ZTC URI -> List<StatusType>"] shouldBe 1
                    this["ZTC URI -> List<RolType>"] shouldBe 1
                }
                refreshedZtcClientService.listZaaktypen(catalogusUri) shouldBe listOf(zaakType)
                verify(exactly = 1) {
                    refreshedZtcClient.zaaktypeList(match<ZaaktypeListParameters> { it.getDatumGeldigheid() == null })
                }
            }
        }
    }
})
