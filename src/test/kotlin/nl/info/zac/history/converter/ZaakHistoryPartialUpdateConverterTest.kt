/*
 * SPDX-FileCopyrightText: 2024 Dimpact, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.history.converter

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import jakarta.json.bind.JsonbException
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.shared.exception.ZgwValidationErrorException
import nl.info.client.zgw.shared.model.Bron
import nl.info.client.zgw.shared.model.audit.createZrcAuditTrailRegel
import nl.info.client.zgw.shared.model.createValidationZgwError
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.exception.ZrcRuntimeException
import nl.info.client.zgw.zrc.model.generated.Wijzigingen
import nl.info.zac.history.model.HistoryAction
import java.math.BigDecimal
import java.net.URI
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.UUID

@Suppress("LargeClass")
class ZaakHistoryPartialUpdateConverterTest : BehaviorSpec({
    val zrcClientService = mockk<ZrcClientService>()
    val userName = "fakeUserName"
    val description = "description"
    val zaakHistoryPartialUpdateConverter = ZaakHistoryPartialUpdateConverter(zrcClientService)

    afterEach {
        checkUnnecessaryStub()
    }

    given(
        """
           An audit trail with action 'create' and new values for various resources
        """.trimIndent()
    ) {
        val rolTypeUri = "https://example.com/roltype/${UUID.randomUUID()}"
        val creationDate = ZonedDateTime.of(2024, 10, 30, 0, 0, 0, 0, ZoneOffset.UTC)
        val zrcAuditTrailRegel = createZrcAuditTrailRegel(
            aanmaakdatum = creationDate,
            gebruikersWeergave = userName,
            bron = Bron.ZAKEN_API,
            actie = "create",
            actieWeergave = "Object aangemaakt",
            resultaat = 201,
            hoofdObject = URI("https://example.com/somePath"),
            resource = "zaak",
            resourceUrl = URI("https://example.com/somePath"),
            toelichting = description,
            wijzigingen = Wijzigingen().apply {
                nieuw = mapOf(
                    "roltype" to rolTypeUri,
                    "roltoelichting" to "",
                    "omschrijving" to "fakeOmschrijving",
                    "betrokkeneIdentificatie" to mapOf(
                        "achternaam" to "fakeAchternaam",
                        "identificatie" to "fakeIdentificatie",
                        "voorletters" to "fakeVoorletters"
                    ),
                    "betrokkeneType" to "medewerker",
                    "zaak" to "https://example.com/zaak",
                    "identificatienummer" to "fakeIdentificatie",
                    "naam" to "fakeVoorletters fakeAchternaam",
                    "omschrijvingGeneriek" to "initiator"
                )
            }
        )
        val newValues = mapOf(
            "startdatum" to "2024-10-30",
            "uiterlijkeEinddatumAfdoening" to "2024-11-30",
            "einddatumGepland" to "2024-12-30",
            "zaakgeometrie" to mapOf(
                "type" to "Point",
                "coordinates" to listOf(
                    BigDecimal("53.602182801494195"),
                    BigDecimal("5.363728969647492")
                )
            ),
            "fakeKey" to "fakeValue"
        )

        `when`("history is requested") {
            val history = zaakHistoryPartialUpdateConverter.convertPartialUpdate(
                auditTrailLine = zrcAuditTrailRegel,
                historyAction = HistoryAction.AANGEMAAKT,
                oldValues = emptyMap<String, String>(),
                newValues = newValues
            )

            then("it is converted correctly") {
                history.size shouldBe 5
                with(history[0]) {
                    zonedDateTime shouldBe creationDate
                    by shouldBe userName
                    explanation shouldBe description
                    attributeLabel shouldBe "startdatum"
                    oldValue shouldBe null
                    newValue shouldBe "30-10-2024"
                }
                with(history[1]) {
                    zonedDateTime shouldBe creationDate
                    by shouldBe userName
                    explanation shouldBe description
                    attributeLabel shouldBe "uiterlijkeEinddatumAfdoening"
                    oldValue shouldBe null
                    newValue shouldBe "30-11-2024"
                }
                with(history[2]) {
                    zonedDateTime shouldBe creationDate
                    by shouldBe userName
                    explanation shouldBe description
                    attributeLabel shouldBe "einddatumGepland"
                    oldValue shouldBe null
                    newValue shouldBe "30-12-2024"
                }
                with(history[3]) {
                    zonedDateTime shouldBe creationDate
                    by shouldBe userName
                    explanation shouldBe description
                    attributeLabel shouldBe "zaakgeometrie"
                    oldValue shouldBe null
                    newValue shouldBe "POINT(53.602182801494195 5.363728969647492)"
                }
                with(history[4]) {
                    zonedDateTime shouldBe creationDate
                    by shouldBe userName
                    explanation shouldBe description
                    attributeLabel shouldBe "fakeKey"
                    oldValue shouldBe null
                    newValue shouldBe "fakeValue"
                }
            }
        }
    }

    given("Audit trail has resource zaakgeometrie with action partial_update") {
        val zrcAuditTrailRegel = createZrcAuditTrailRegel(
            bron = Bron.AUTORISATIES_API,
            actie = "partial_update",
            actieWeergave = "Almost updated",
            resultaat = 201,
            hoofdObject = URI("https://example.com/somePath"),
            resource = "zaakgeometrie",
            resourceUrl = URI("https://example.com/somePath"),
            toelichting = "xyz",
            wijzigingen = Wijzigingen()
        )
        val oldValues = mapOf(
            "zaakgeometrie" to mapOf(
                "type" to "Point",
                "coordinates" to listOf(
                    BigDecimal("52.602182801494195"),
                    BigDecimal("4.363728969647492")
                )
            )
        )
        val newValues = mapOf(
            "zaakgeometrie" to mapOf(
                "type" to "Point",
                "coordinates" to listOf(
                    BigDecimal("53.602182801494195"),
                    BigDecimal("5.363728969647492")
                )
            )
        )

        `when`("converted to REST historie regel") {
            val historyLines = zaakHistoryPartialUpdateConverter.convertPartialUpdate(
                auditTrailLine = zrcAuditTrailRegel,
                historyAction = HistoryAction.GEWIJZIGD,
                oldValues = oldValues,
                newValues = newValues
            )

            then("it should return correct data") {
                historyLines.size shouldBe 1
                with(historyLines.first()) {
                    attributeLabel shouldBe "zaakgeometrie"
                    oldValue shouldBe "POINT(52.602182801494195 4.363728969647492)"
                    newValue shouldBe "POINT(53.602182801494195 5.363728969647492)"
                    zonedDateTime shouldBe zrcAuditTrailRegel.aanmaakdatum
                    by shouldBe "Test User"
                    explanation shouldBe "xyz"
                    action shouldBe HistoryAction.GEWIJZIGD
                }
            }
        }
    }

    given("Audit trail has a partial_update where the zaakgeometrie changed from a Polygon to a Point") {
        val zrcAuditTrailRegel = createZrcAuditTrailRegel(
            bron = Bron.ZAKEN_API,
            actie = "partial_update",
            actieWeergave = "Almost updated",
            resultaat = 200,
            hoofdObject = URI("https://example.com/somePath"),
            resource = "zaak",
            resourceUrl = URI("https://example.com/somePath"),
            toelichting = "",
            wijzigingen = Wijzigingen()
        )
        val oldValues = mapOf(
            "zaakgeometrie" to mapOf(
                "type" to "Polygon",
                "coordinates" to listOf(
                    listOf(
                        listOf(BigDecimal("5.1"), BigDecimal("52.1")),
                        listOf(BigDecimal("5.2"), BigDecimal("52.1")),
                        listOf(BigDecimal("5.2"), BigDecimal("52.2")),
                        listOf(BigDecimal("5.1"), BigDecimal("52.1"))
                    )
                )
            )
        )
        val newValues = mapOf(
            "zaakgeometrie" to mapOf(
                "type" to "Point",
                "coordinates" to listOf(BigDecimal("5.1"), BigDecimal("52.1"))
            )
        )

        `when`("converted to REST historie regel") {
            val jsonbException = shouldThrow<JsonbException> {
                zaakHistoryPartialUpdateConverter.convertPartialUpdate(
                    auditTrailLine = zrcAuditTrailRegel,
                    historyAction = HistoryAction.GEWIJZIGD,
                    oldValues = oldValues,
                    newValues = newValues
                )
            }

            then("it fails because the nested Polygon coordinates cannot be read as a Point geometry") {
                jsonbException.message shouldContain "Incorrect position for processing type: class java.math.BigDecimal"
            }
        }
    }

    given("Audit trail has a partial_update where the zaakgeometrie changed from a GeometryCollection to a Point") {
        val zrcAuditTrailRegel = createZrcAuditTrailRegel(
            bron = Bron.ZAKEN_API,
            actie = "partial_update",
            actieWeergave = "Almost updated",
            resultaat = 200,
            hoofdObject = URI("https://example.com/somePath"),
            resource = "zaak",
            resourceUrl = URI("https://example.com/somePath"),
            toelichting = "",
            wijzigingen = Wijzigingen()
        )
        val oldValues = mapOf(
            "zaakgeometrie" to mapOf(
                "type" to "GeometryCollection",
                "geometries" to listOf(
                    mapOf(
                        "type" to "Point",
                        "coordinates" to listOf(BigDecimal("5.1"), BigDecimal("52.1"))
                    )
                )
            )
        )
        val newValues = mapOf(
            "zaakgeometrie" to mapOf(
                "type" to "Point",
                "coordinates" to listOf(BigDecimal("5.1"), BigDecimal("52.1"))
            )
        )

        `when`("converted to REST historie regel") {
            val illegalArgumentException = shouldThrow<IllegalArgumentException> {
                zaakHistoryPartialUpdateConverter.convertPartialUpdate(
                    auditTrailLine = zrcAuditTrailRegel,
                    historyAction = HistoryAction.GEWIJZIGD,
                    oldValues = oldValues,
                    newValues = newValues
                )
            }

            then("it fails because only a Point geometry is supported") {
                illegalArgumentException.message shouldBe "Geometry type 'GeometryCollection' is currently not supported."
            }
        }
    }

    given("Audit trail has resource communicatiekanaal with action partial_update") {
        val zrcAuditTrailRegel = createZrcAuditTrailRegel(
            bron = Bron.AUTORISATIES_API,
            actie = "partial_update",
            actieWeergave = "Almost updated",
            resultaat = 201,
            hoofdObject = URI("https://example.com/somePath"),
            resource = "communicatiekanaal",
            resourceUrl = URI("https://example.com/somePath"),
            toelichting = "hologram",
            wijzigingen = Wijzigingen()
        )
        val oldValues = mapOf("communicatiekanaal" to "old")
        val newValues = mapOf("communicatiekanaal" to "new")

        `when`("converted to REST historie regel") {
            val historyLines = zaakHistoryPartialUpdateConverter.convertPartialUpdate(
                auditTrailLine = zrcAuditTrailRegel,
                historyAction = HistoryAction.GEWIJZIGD,
                oldValues = oldValues,
                newValues = newValues
            )

            then("it should return correct data") {
                historyLines.size shouldBe 1
                with(historyLines.first()) {
                    attributeLabel shouldBe "communicatiekanaal"
                    oldValue shouldBe "old"
                    newValue shouldBe "new"
                    zonedDateTime shouldBe zrcAuditTrailRegel.aanmaakdatum
                    by shouldBe zrcAuditTrailRegel.gebruikersWeergave
                    explanation shouldBe "hologram"
                    action shouldBe HistoryAction.GEWIJZIGD
                }
            }
        }
    }

    given("A partial update with a list that has gotten smaller") {
        val zrcAuditTrailRegel = createZrcAuditTrailRegel(
            bron = Bron.AUTORISATIES_API,
            actie = "partial_update",
            actieWeergave = "Almost updated",
            resultaat = 201,
            hoofdObject = URI("https://example.com/somePath"),
            resource = "communicatiekanaal",
            resourceUrl = URI("https://example.com/somePath"),
            toelichting = "hologram",
            wijzigingen = Wijzigingen()
        )
        val oldValues = mapOf("my_list" to listOf(1, 2))
        val newValues = mapOf("my_list" to listOf(1))

        `when`("converted to REST historie regel") {
            val historyLines = zaakHistoryPartialUpdateConverter.convertPartialUpdate(
                auditTrailLine = zrcAuditTrailRegel,
                historyAction = HistoryAction.GEWIJZIGD,
                oldValues = oldValues,
                newValues = newValues
            )

            then("it should not throw an exception") {
                historyLines.size shouldBe 1
            }
        }
    }

    given("A partial update with a list that stays the same size but values change") {
        val zrcAuditTrailRegel = createZrcAuditTrailRegel(
            bron = Bron.AUTORISATIES_API,
            actie = "partial_update",
            actieWeergave = "Almost updated",
            resultaat = 201,
            hoofdObject = URI("https://example.com/somePath"),
            resource = "communicatiekanaal",
            resourceUrl = URI("https://example.com/somePath"),
            toelichting = "hologram",
            wijzigingen = Wijzigingen()
        )
        val oldValues = mapOf("my_list" to listOf(1, 2))
        val newValues = mapOf("my_list" to listOf(1, 3))

        `when`("converted to REST historie regel") {
            val historyLines = zaakHistoryPartialUpdateConverter.convertPartialUpdate(
                auditTrailLine = zrcAuditTrailRegel,
                historyAction = HistoryAction.GEWIJZIGD,
                oldValues = oldValues,
                newValues = newValues
            )

            then("it should not throw an exception") {
                historyLines.size shouldBe 1
            }
        }
    }

    given("A partial update with a list that stays exactly the same") {
        val zrcAuditTrailRegel = createZrcAuditTrailRegel(
            bron = Bron.AUTORISATIES_API,
            actie = "partial_update",
            actieWeergave = "Almost updated",
            resultaat = 201,
            hoofdObject = URI("https://example.com/somePath"),
            resource = "communicatiekanaal",
            resourceUrl = URI("https://example.com/somePath"),
            toelichting = "hologram",
            wijzigingen = Wijzigingen()
        )
        val oldValues = mapOf("my_list" to listOf(1, 2))
        val newValues = mapOf("my_list" to listOf(1, 2))

        `when`("converted to REST historie regel") {
            val historyLines = zaakHistoryPartialUpdateConverter.convertPartialUpdate(
                auditTrailLine = zrcAuditTrailRegel,
                historyAction = HistoryAction.GEWIJZIGD,
                oldValues = oldValues,
                newValues = newValues
            )

            then("it should not contain lines") {
                historyLines.size shouldBe 0
            }
        }
    }

    given("A partial update with a map with a value that changes") {
        val zrcAuditTrailRegel = createZrcAuditTrailRegel(
            bron = Bron.AUTORISATIES_API,
            actie = "partial_update",
            actieWeergave = "Almost updated",
            resultaat = 201,
            hoofdObject = URI("https://example.com/somePath"),
            resource = "communicatiekanaal",
            resourceUrl = URI("https://example.com/somePath"),
            toelichting = "hologram",
            wijzigingen = Wijzigingen()
        )
        val oldValues = mapOf("my_map" to mapOf("my_key" to "my_value"))
        val newValues = mapOf("my_list" to mapOf("my_key" to "my_changed_value"))

        `when`("converted to REST historie regel") {
            val historyLines = zaakHistoryPartialUpdateConverter.convertPartialUpdate(
                auditTrailLine = zrcAuditTrailRegel,
                historyAction = HistoryAction.GEWIJZIGD,
                oldValues = oldValues,
                newValues = newValues
            )

            then("it should contain a line") {
                historyLines.size shouldBe 1
            }
        }
    }

    given("Audit trail has a partial_update where gerelateerdeZaken was linked for the first time") {
        val gerelateerdeZaak = createZaak(identificatie = "fakeGerelateerdeZaakIdentificatie1")
        every { zrcClientService.readZaak(gerelateerdeZaak.url) } returns gerelateerdeZaak
        val zrcAuditTrailRegel = createZrcAuditTrailRegel(
            bron = Bron.ZAKEN_API,
            actie = "partial_update",
            actieWeergave = "Almost updated",
            resultaat = 200,
            hoofdObject = URI("https://example.com/somePath"),
            resource = "zaak",
            resourceUrl = URI("https://example.com/somePath"),
            toelichting = "",
            wijzigingen = Wijzigingen()
        )
        val oldValues = mapOf("gerelateerdeZaken" to emptyList<Any>())
        val newValues = mapOf("gerelateerdeZaken" to listOf(mapOf("url" to gerelateerdeZaak.url.toString())))

        `when`("converted to REST historie regel") {
            val historyLines = zaakHistoryPartialUpdateConverter.convertPartialUpdate(
                auditTrailLine = zrcAuditTrailRegel,
                historyAction = HistoryAction.GEWIJZIGD,
                oldValues = oldValues,
                newValues = newValues
            )

            then("it should return null for oldValue and the zaak identificatie for newValue") {
                historyLines.size shouldBe 1
                with(historyLines.first()) {
                    attributeLabel shouldBe "gerelateerdeZaken"
                    oldValue shouldBe null
                    newValue shouldBe gerelateerdeZaak.identificatie
                    zonedDateTime shouldBe zrcAuditTrailRegel.aanmaakdatum
                    by shouldBe zrcAuditTrailRegel.gebruikersWeergave
                    explanation shouldBe ""
                    action shouldBe HistoryAction.GEWIJZIGD
                }
            }
        }
    }

    given("Audit trail has a partial_update where multiple gerelateerde zaken were linked") {
        val gerelateerdeZaak1 = createZaak(identificatie = "fakeGerelateerdeZaakIdentificatie1")
        val gerelateerdeZaak2 = createZaak(identificatie = "fakeGerelateerdeZaakIdentificatie2")
        every { zrcClientService.readZaak(gerelateerdeZaak1.url) } returns gerelateerdeZaak1
        every { zrcClientService.readZaak(gerelateerdeZaak2.url) } returns gerelateerdeZaak2
        val zrcAuditTrailRegel = createZrcAuditTrailRegel(
            bron = Bron.ZAKEN_API,
            actie = "partial_update",
            actieWeergave = "Almost updated",
            resultaat = 200,
            hoofdObject = URI("https://example.com/somePath"),
            resource = "zaak",
            resourceUrl = URI("https://example.com/somePath"),
            toelichting = "",
            wijzigingen = Wijzigingen()
        )
        val oldValues = mapOf("gerelateerdeZaken" to emptyList<Any>())
        val newValues = mapOf(
            "gerelateerdeZaken" to listOf(
                mapOf("url" to gerelateerdeZaak1.url.toString()),
                mapOf("url" to gerelateerdeZaak2.url.toString())
            )
        )

        `when`("converted to REST historie regel") {
            val historyLines = zaakHistoryPartialUpdateConverter.convertPartialUpdate(
                auditTrailLine = zrcAuditTrailRegel,
                historyAction = HistoryAction.GEWIJZIGD,
                oldValues = oldValues,
                newValues = newValues
            )

            then("it should return the zaak identificaties joined by a comma") {
                historyLines.size shouldBe 1
                with(historyLines.first()) {
                    attributeLabel shouldBe "gerelateerdeZaken"
                    oldValue shouldBe null
                    newValue shouldBe "${gerelateerdeZaak1.identificatie}, ${gerelateerdeZaak2.identificatie}"
                }
            }
        }
    }

    given("Audit trail has a partial_update where gerelateerdeZaken contains a duplicate url") {
        val gerelateerdeZaak = createZaak(identificatie = "fakeGerelateerdeZaakIdentificatie1")
        every { zrcClientService.readZaak(gerelateerdeZaak.url) } returns gerelateerdeZaak
        val zrcAuditTrailRegel = createZrcAuditTrailRegel(
            bron = Bron.ZAKEN_API,
            actie = "partial_update",
            actieWeergave = "Almost updated",
            resultaat = 200,
            hoofdObject = URI("https://example.com/somePath"),
            resource = "zaak",
            resourceUrl = URI("https://example.com/somePath"),
            toelichting = "",
            wijzigingen = Wijzigingen()
        )
        val oldValues = mapOf("gerelateerdeZaken" to emptyList<Any>())
        val newValues = mapOf(
            "gerelateerdeZaken" to listOf(
                mapOf("url" to gerelateerdeZaak.url.toString()),
                mapOf("url" to gerelateerdeZaak.url.toString())
            )
        )

        `when`("converted to REST historie regel") {
            val historyLines = zaakHistoryPartialUpdateConverter.convertPartialUpdate(
                auditTrailLine = zrcAuditTrailRegel,
                historyAction = HistoryAction.GEWIJZIGD,
                oldValues = oldValues,
                newValues = newValues
            )

            then("it should return the zaak identificatie only once") {
                historyLines.size shouldBe 1
                with(historyLines.first()) {
                    attributeLabel shouldBe "gerelateerdeZaken"
                    newValue shouldBe gerelateerdeZaak.identificatie
                }
            }
        }
    }

    given("Audit trail has a partial_update where a gerelateerde zaak can no longer be resolved") {
        val gerelateerdeZaakUri = URI("https://example.com/zaken/${UUID.randomUUID()}")
        every { zrcClientService.readZaak(gerelateerdeZaakUri) } throws ZrcRuntimeException("fakeException")
        val zrcAuditTrailRegel = createZrcAuditTrailRegel(
            bron = Bron.ZAKEN_API,
            actie = "partial_update",
            actieWeergave = "Almost updated",
            resultaat = 200,
            hoofdObject = URI("https://example.com/somePath"),
            resource = "zaak",
            resourceUrl = URI("https://example.com/somePath"),
            toelichting = "",
            wijzigingen = Wijzigingen()
        )
        val oldValues = mapOf("gerelateerdeZaken" to emptyList<Any>())
        val newValues = mapOf("gerelateerdeZaken" to listOf(mapOf("url" to gerelateerdeZaakUri.toString())))

        `when`("converted to REST historie regel") {
            val historyLines = zaakHistoryPartialUpdateConverter.convertPartialUpdate(
                auditTrailLine = zrcAuditTrailRegel,
                historyAction = HistoryAction.GEWIJZIGD,
                oldValues = oldValues,
                newValues = newValues
            )

            then("it should fall back to the zaak url") {
                historyLines.size shouldBe 1
                with(historyLines.first()) {
                    attributeLabel shouldBe "gerelateerdeZaken"
                    newValue shouldBe gerelateerdeZaakUri.toString()
                }
            }
        }
    }

    given(
        """
           Audit trail has a partial_update where gerelateerdeZaken contains a url outside the ZGW API,
           a url without a UUID and a url that the ZGW API rejects as invalid
        """.trimIndent()
    ) {
        val foreignZaakUri = URI("https://foreign.example.com/zaken/${UUID.randomUUID()}")
        val zaakUriWithoutUuid = URI("https://example.com/zaken/notAUuid")
        val rejectedZaakUri = URI("https://example.com/zaken/${UUID.randomUUID()}")
        every { zrcClientService.readZaak(foreignZaakUri) } throws IllegalStateException("fakeException")
        every { zrcClientService.readZaak(zaakUriWithoutUuid) } throws IllegalArgumentException("fakeException")
        every {
            zrcClientService.readZaak(rejectedZaakUri)
        } throws ZgwValidationErrorException(createValidationZgwError())
        val zrcAuditTrailRegel = createZrcAuditTrailRegel(
            bron = Bron.ZAKEN_API,
            actie = "partial_update",
            actieWeergave = "Almost updated",
            resultaat = 200,
            hoofdObject = URI("https://example.com/somePath"),
            resource = "zaak",
            resourceUrl = URI("https://example.com/somePath"),
            toelichting = "",
            wijzigingen = Wijzigingen()
        )
        val oldValues = mapOf("gerelateerdeZaken" to emptyList<Any>())
        val newValues = mapOf(
            "gerelateerdeZaken" to listOf(foreignZaakUri, zaakUriWithoutUuid, rejectedZaakUri)
                .map { mapOf("url" to it.toString()) }
        )

        `when`("converted to REST historie regel") {
            val historyLines = zaakHistoryPartialUpdateConverter.convertPartialUpdate(
                auditTrailLine = zrcAuditTrailRegel,
                historyAction = HistoryAction.GEWIJZIGD,
                oldValues = oldValues,
                newValues = newValues
            )

            then("it should fall back to the zaak urls") {
                historyLines.size shouldBe 1
                with(historyLines.first()) {
                    attributeLabel shouldBe "gerelateerdeZaken"
                    newValue shouldBe "$foreignZaakUri, $zaakUriWithoutUuid, $rejectedZaakUri"
                }
            }
        }
    }

    given(
        """
           Audit trail has a partial_update where gerelateerdeZaken contains an invalid url,
           a non-map entry and a map without a url
        """.trimIndent()
    ) {
        val zrcAuditTrailRegel = createZrcAuditTrailRegel(
            bron = Bron.ZAKEN_API,
            actie = "partial_update",
            actieWeergave = "Almost updated",
            resultaat = 200,
            hoofdObject = URI("https://example.com/somePath"),
            resource = "zaak",
            resourceUrl = URI("https://example.com/somePath"),
            toelichting = "",
            wijzigingen = Wijzigingen()
        )
        val oldValues = mapOf("gerelateerdeZaken" to emptyList<Any>())
        val newValues = mapOf(
            "gerelateerdeZaken" to listOf(
                mapOf("url" to "https://exam ple.com/invalidUrl"),
                "notAMap",
                mapOf("noUrlKey" to "fakeValue")
            )
        )

        `when`("converted to REST historie regel") {
            val historyLines = zaakHistoryPartialUpdateConverter.convertPartialUpdate(
                auditTrailLine = zrcAuditTrailRegel,
                historyAction = HistoryAction.GEWIJZIGD,
                oldValues = oldValues,
                newValues = newValues
            )

            then("it should return null for newValue") {
                historyLines.size shouldBe 1
                with(historyLines.first()) {
                    attributeLabel shouldBe "gerelateerdeZaken"
                    newValue shouldBe null
                }
            }
        }
    }

    given("Audit trail has resource hoofdzaak with action partial_update") {
        val zaak1 = createZaak(identificatie = "identificatie1")
        val zaak2 = createZaak(identificatie = "identificatie2")
        every { zrcClientService.readZaak(zaak1.url) } returns zaak1
        every { zrcClientService.readZaak(zaak2.url) } returns zaak2
        val zrcAuditTrailRegel = createZrcAuditTrailRegel(
            bron = Bron.AUTORISATIES_API,
            actie = "partial_update",
            actieWeergave = "Almost updated",
            resultaat = 201,
            hoofdObject = URI("https://example.com/somePath"),
            resource = "zaak",
            resourceUrl = URI("https://example.com/somePath"),
            toelichting = "xyz",
            wijzigingen = Wijzigingen()
        )
        val oldValues = mapOf("hoofdzaak" to zaak1.url.toString())
        val newValues = mapOf("hoofdzaak" to zaak2.url.toString())

        `when`("converted to REST historie regel") {
            val historyLines = zaakHistoryPartialUpdateConverter.convertPartialUpdate(
                auditTrailLine = zrcAuditTrailRegel,
                historyAction = HistoryAction.GEWIJZIGD,
                oldValues = oldValues,
                newValues = newValues
            )

            then("it should return correct data") {
                historyLines.size shouldBe 1
                with(historyLines.first()) {
                    attributeLabel shouldBe "hoofdzaak"
                    oldValue shouldBe zaak1.identificatie
                    newValue shouldBe zaak2.identificatie
                    zonedDateTime shouldBe zrcAuditTrailRegel.aanmaakdatum
                    by shouldBe "Test User"
                    explanation shouldBe "xyz"
                    action shouldBe HistoryAction.GEWIJZIGD
                }
            }
        }
    }
})
