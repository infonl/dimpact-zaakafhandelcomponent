/*
 * SPDX-FileCopyrightText: 2025, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.client.zgw.ztc.model.extensions

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.zac.time.ZacTime
import java.time.LocalDate

class ZaakTypeExtensionsTest : BehaviorSpec({
    afterSpec {
        unmockkObject(ZacTime)
    }

    context("Service norm") {
        given("servicenorm was never set") {
            val zaakType = createZaakType(servicenorm = null)

            `when`("calling isServicenormAvailable") {
                val isServicenormAvailable = zaakType.isServicenormAvailable()

                then("it should return false") {
                    isServicenormAvailable shouldBe false
                }
            }
        }

        given("servicenorm is set") {
            val zaakType = createZaakType(servicenorm = "P0Y0M0W30D")

            `when`("calling isServicenormAvailable") {
                val isServicenormAvailable = zaakType.isServicenormAvailable()

                then("it should return true") {
                    isServicenormAvailable shouldBe true
                }
            }
        }
    }

    context("Geldigheid today, where the day of the einde geldigheid no longer counts") {
        val fakeToday = LocalDate.of(2026, 3, 10)
        val fakeYesterday = fakeToday.minusDays(1)
        val fakeTomorrow = fakeToday.plusDays(1)
        val lastWeek = fakeToday.minusDays(7)


        listOf(
            Triple("that begins today, without einde", createZaakType(beginGeldigheid = fakeToday), true),
            Triple("that begins tomorrow", createZaakType(beginGeldigheid = fakeTomorrow), false),
            Triple(
                "whose einde was yesterday",
                createZaakType(beginGeldigheid = lastWeek, eindeGeldigheid = fakeYesterday),
                false
            ),
            Triple("whose einde is today", createZaakType(beginGeldigheid = lastWeek, eindeGeldigheid = fakeToday), false),
            Triple(
                "whose einde is tomorrow",
                createZaakType(beginGeldigheid = lastWeek, eindeGeldigheid = fakeTomorrow),
                true
            ),
            Triple("that began last week, without einde", createZaakType(beginGeldigheid = lastWeek), true)
        ).forEach { (description, zaakType, isValidToday) ->
            given("a zaaktype $description") {
                mockkObject(ZacTime)
                every { ZacTime.today(any()) } returns fakeToday

                `when`("calling isNuGeldig") {
                    val isNuGeldig = zaakType.isNuGeldig()

                    then("it returns $isValidToday") {
                        isNuGeldig shouldBe isValidToday
                    }
                }
            }
        }
    }

    context("Extension period") {
        given("zaaktype with no extension allowed") {
            val zaakType = createZaakType()

            `when`("extension term days are calculated") {
                val result = zaakType.extensionPeriodDays()

                then("it should be null") {
                    result shouldBe null
                }
            }
        }

        given("zaaktype has extension allowed, but no extension period set") {
            val zaakType = createZaakType(verlengingMogelijk = true)
            `when`("extension term days are calculated") {
                val result = zaakType.extensionPeriodDays()

                then("it should be null") {
                    result shouldBe null
                }
            }
        }

        given("zaaktype has extension allowed, and extension period set") {
            val zaakType = createZaakType(verlengingMogelijk = true, verlengingstermijn = "P10D")
            `when`("extension term days are calculated") {
                val result = zaakType.extensionPeriodDays()

                then("it should be calculated correctly") {
                    result shouldBe 10
                }
            }
        }

        given("zaaktype has extension allowed, and extension period set blank") {
            val zaakType = createZaakType(verlengingMogelijk = true, verlengingstermijn = "  ")
            `when`("extension term days are calculated") {
                val result = zaakType.extensionPeriodDays()

                then("it should be calculated as null") {
                    result shouldBe null
                }
            }
        }
    }
})

