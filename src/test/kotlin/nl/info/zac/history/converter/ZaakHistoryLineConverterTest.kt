/*
 * SPDX-FileCopyrightText: 2024 Dimpact, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.history.converter

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import nl.info.client.zgw.brc.model.createBesluit
import nl.info.client.zgw.brc.model.generated.createBesluitInformatieObject
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObject
import nl.info.client.zgw.shared.model.Bron
import nl.info.client.zgw.shared.model.audit.AuditTrailRegel
import nl.info.client.zgw.shared.model.audit.besluiten.BesluitInformatieobjectWijziging
import nl.info.client.zgw.shared.model.audit.besluiten.BesluitWijziging
import nl.info.client.zgw.shared.model.audit.createAuditTrailRegel
import nl.info.client.zgw.shared.model.audit.documenten.createEnkelvoudigInformatieobjectWijziging
import nl.info.zac.history.converter.documenten.AuditBesluitInformatieobjectConverter
import nl.info.zac.history.converter.documenten.AuditEnkelvoudigInformatieobjectConverter
import nl.info.zac.history.model.HistoryAction
import nl.info.zac.history.model.HistoryLine
import nl.info.zac.time.ZacTime
import java.net.URI
import java.time.ZoneOffset
import java.time.ZonedDateTime

class ZaakHistoryLineConverterTest : BehaviorSpec({
    val auditEnkelvoudigInformatieobjectConverter = mockk<AuditEnkelvoudigInformatieobjectConverter>()
    val auditBesluitInformatieobjectConverter = mockk<AuditBesluitInformatieobjectConverter>()
    val zaakHistoryLineConverter = ZaakHistoryLineConverter(
        auditEnkelvoudigInformatieobjectConverter,
        auditBesluitInformatieobjectConverter
    )

    afterEach { checkUnnecessaryStub() }

    context("convert") {
        given("an audit trail regel that changed an enkelvoudig informatieobject") {
            val enkelvoudigInformatieobjectWijziging = createEnkelvoudigInformatieobjectWijziging(
                oud = createEnkelvoudigInformatieObject(),
                nieuw = createEnkelvoudigInformatieObject()
            )
            val aanmaakdatum = ZonedDateTime.of(2024, 10, 30, 0, 0, 0, 0, ZoneOffset.UTC)
            val auditTrailRegel = createAuditTrailRegel(
                bron = Bron.DOCUMENTEN_API,
                applicatieWeergave = "fakeApplicatieWeergave",
                gebruikersWeergave = "fakeGebruikersWeergave",
                actie = "partial_update",
                actieWeergave = "Object deels bijgewerkt",
                resultaat = 200,
                hoofdObject = URI("https://example.com/hoofd"),
                resource = "enkelvoudiginformatieobject",
                resourceUrl = URI("https://example.com/informatieobject"),
                toelichting = "fakeToelichting",
                aanmaakdatum = aanmaakdatum,
                wijzigingen = enkelvoudigInformatieobjectWijziging
            )
            every {
                auditEnkelvoudigInformatieobjectConverter.convert(enkelvoudigInformatieobjectWijziging)
            } returns listOf(HistoryLine("titel", "fakeOudeTitel", "fakeNieuweTitel"))

            `when`("it is converted to history lines") {
                val historyLines = zaakHistoryLineConverter.convert(listOf(auditTrailRegel))

                then("the enkelvoudig informatieobject converter converts the wijziging") {
                    verify(exactly = 1) {
                        auditEnkelvoudigInformatieobjectConverter.convert(enkelvoudigInformatieobjectWijziging)
                    }
                    verify(exactly = 0) { auditBesluitInformatieobjectConverter.convert(any()) }
                }

                and("the line gets the action and the details of the audit trail regel") {
                    historyLines.size shouldBe 1
                    with(historyLines.first()) {
                        attributeLabel shouldBe "titel"
                        oldValue shouldBe "fakeOudeTitel"
                        newValue shouldBe "fakeNieuweTitel"
                        action shouldBe HistoryAction.GEWIJZIGD
                        application shouldBe "fakeApplicatieWeergave"
                        zonedDateTime shouldBe aanmaakdatum
                        by shouldBe "fakeGebruikersWeergave"
                        explanation shouldBe "fakeToelichting"
                    }
                }
            }
        }

        given("an audit trail regel that unlinked an informatieobject from a besluit") {
            val besluitInformatieobjectWijziging = BesluitInformatieobjectWijziging().apply {
                oud = createBesluitInformatieObject()
            }
            val auditTrailRegel = createAuditTrailRegel(
                bron = Bron.BESLUITEN_API,
                actie = "destroy",
                actieWeergave = "Object verwijderd",
                resultaat = 204,
                hoofdObject = URI("https://example.com/hoofd"),
                resource = "besluitinformatieobject",
                resourceUrl = URI("https://example.com/besluitinformatieobject"),
                toelichting = "fakeToelichting",
                wijzigingen = besluitInformatieobjectWijziging
            )
            every {
                auditBesluitInformatieobjectConverter.convert(besluitInformatieobjectWijziging)
            } returns listOf(HistoryLine("informatieobject", "fakeBesluitIdentificatie", null))

            `when`("it is converted to history lines") {
                val historyLines = zaakHistoryLineConverter.convert(listOf(auditTrailRegel))

                then("the besluit informatieobject converter converts the wijziging") {
                    verify(exactly = 1) {
                        auditBesluitInformatieobjectConverter.convert(besluitInformatieobjectWijziging)
                    }
                    verify(exactly = 0) { auditEnkelvoudigInformatieobjectConverter.convert(any()) }
                }

                and("the line gets the action of the audit trail regel") {
                    historyLines.size shouldBe 1
                    with(historyLines.first()) {
                        attributeLabel shouldBe "informatieobject"
                        oldValue shouldBe "fakeBesluitIdentificatie"
                        newValue shouldBe null
                        action shouldBe HistoryAction.ONTKOPPELD
                        by shouldBe "Test User"
                        application shouldBe "ZAC"
                        explanation shouldBe "fakeToelichting"
                    }
                }
            }
        }

        given("an audit trail with a created besluit and a later linked besluit informatieobject") {
            val besluitWijziging = BesluitWijziging().apply {
                nieuw = createBesluit(identificatie = "fakeBesluitIdentificatie")
            }
            val besluitInformatieobjectWijziging = BesluitInformatieobjectWijziging().apply {
                nieuw = createBesluitInformatieObject()
            }
            val besluitAuditTrailRegel = createAuditTrailRegel(
                bron = Bron.BESLUITEN_API,
                actie = "create",
                actieWeergave = "Object aangemaakt",
                resultaat = 201,
                hoofdObject = URI("https://example.com/hoofd"),
                resource = "besluit",
                resourceUrl = URI("https://example.com/besluit"),
                toelichting = "fakeBesluitToelichting",
                aanmaakdatum = ZonedDateTime.of(2024, 10, 30, 0, 0, 0, 0, ZoneOffset.UTC),
                wijzigingen = besluitWijziging
            )
            val besluitInformatieobjectAuditTrailRegel = createAuditTrailRegel(
                bron = Bron.BESLUITEN_API,
                actie = "create",
                actieWeergave = "Object aangemaakt",
                resultaat = 201,
                hoofdObject = URI("https://example.com/hoofd"),
                resource = "besluitinformatieobject",
                resourceUrl = URI("https://example.com/besluitinformatieobject"),
                toelichting = "fakeBesluitInformatieobjectToelichting",
                aanmaakdatum = ZonedDateTime.of(2024, 10, 31, 0, 0, 0, 0, ZoneOffset.UTC),
                wijzigingen = besluitInformatieobjectWijziging
            )
            every {
                auditBesluitInformatieobjectConverter.convert(besluitInformatieobjectWijziging)
            } returns listOf(HistoryLine("informatieobject", null, "fakeBesluitIdentificatie"))

            `when`("it is converted to history lines") {
                val historyLines = zaakHistoryLineConverter.convert(
                    listOf(besluitAuditTrailRegel, besluitInformatieobjectAuditTrailRegel)
                )

                then("it returns the lines with the latest audit trail regel first") {
                    historyLines.size shouldBe 2
                    with(historyLines[0]) {
                        attributeLabel shouldBe "informatieobject"
                        oldValue shouldBe null
                        newValue shouldBe "fakeBesluitIdentificatie"
                        action shouldBe HistoryAction.GEKOPPELD
                        explanation shouldBe "fakeBesluitInformatieobjectToelichting"
                    }
                    with(historyLines[1]) {
                        attributeLabel shouldBe "Besluit"
                        oldValue shouldBe null
                        newValue shouldBe "fakeBesluitIdentificatie"
                        action shouldBe HistoryAction.GEKOPPELD
                        by shouldBe "Test User"
                        application shouldBe "ZAC"
                        explanation shouldBe "fakeBesluitToelichting"
                    }
                }
            }
        }

        given("a legacy audit trail regel with no wijzigingen") {
            val auditTrailRegel = AuditTrailRegel(
                bron = Bron.DOCUMENTEN_API,
                actie = "create",
                resultaat = 201,
                hoofdObject = URI("https://example.com/hoofd"),
                resource = "enkelvoudiginformatieobject",
                resourceUrl = URI("https://example.com/informatieobject"),
                resourceWeergave = "123443210 - ZAAK-2024-0000000003",
                aanmaakdatum = ZacTime.now(),
                wijzigingen = null
            )

            `when`("it is converted to history lines") {
                val historyLines = zaakHistoryLineConverter.convert(listOf(auditTrailRegel))

                then("it is skipped instead of failing") {
                    historyLines.shouldBeEmpty()
                }
            }
        }
    }
})
