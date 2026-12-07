/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.history.converter.documenten

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import nl.info.client.zgw.brc.BrcClientService
import nl.info.client.zgw.brc.model.createBesluit
import nl.info.client.zgw.brc.model.generated.createBesluitInformatieObject
import nl.info.client.zgw.shared.model.audit.besluiten.BesluitInformatieobjectWijziging
import java.net.URI
import java.util.UUID

class AuditBesluitInformatieobjectConverterTest : BehaviorSpec({
    val brcClientService = mockk<BrcClientService>()
    val converter = AuditBesluitInformatieobjectConverter(brcClientService)

    afterEach { checkUnnecessaryStub() }

    context("convert") {
        given("A wijziging with only an oud besluit informatieobject") {
            val oudBesluitUuid = UUID.randomUUID()
            val wijziging = BesluitInformatieobjectWijziging().apply {
                oud = createBesluitInformatieObject(besluit = URI("https://example.com/besluit/$oudBesluitUuid"))
            }
            every {
                brcClientService.readBesluit(oudBesluitUuid)
            } returns createBesluit(identificatie = "fakeOudBesluitIdentificatie")

            `when`("convert is called") {
                val result = converter.convert(wijziging)

                then("a single 'informatieobject' HistoryLine with the identificatie of the oud besluit is returned") {
                    result.size shouldBe 1
                    with(result.first()) {
                        attributeLabel shouldBe "informatieobject"
                        oldValue shouldBe "fakeOudBesluitIdentificatie"
                        newValue shouldBe null
                    }
                }
            }
        }

        given("A wijziging with only a nieuw besluit informatieobject") {
            val nieuwBesluitUuid = UUID.randomUUID()
            val wijziging = BesluitInformatieobjectWijziging().apply {
                nieuw = createBesluitInformatieObject(besluit = URI("https://example.com/besluit/$nieuwBesluitUuid"))
            }
            every {
                brcClientService.readBesluit(nieuwBesluitUuid)
            } returns createBesluit(identificatie = "fakeNieuwBesluitIdentificatie")

            `when`("convert is called") {
                val result = converter.convert(wijziging)

                then("a single 'informatieobject' HistoryLine with the identificatie of the nieuw besluit is returned") {
                    result.size shouldBe 1
                    with(result.first()) {
                        attributeLabel shouldBe "informatieobject"
                        oldValue shouldBe null
                        newValue shouldBe "fakeNieuwBesluitIdentificatie"
                    }
                }
            }
        }

        given("A wijziging with both an oud and a nieuw besluit informatieobject") {
            val oudBesluitUuid = UUID.randomUUID()
            val nieuwBesluitUuid = UUID.randomUUID()
            val wijziging = BesluitInformatieobjectWijziging().apply {
                oud = createBesluitInformatieObject(besluit = URI("https://example.com/besluit/$oudBesluitUuid"))
                nieuw = createBesluitInformatieObject(besluit = URI("https://example.com/besluit/$nieuwBesluitUuid"))
            }
            every {
                brcClientService.readBesluit(oudBesluitUuid)
            } returns createBesluit(identificatie = "fakeOudBesluitIdentificatie")
            every {
                brcClientService.readBesluit(nieuwBesluitUuid)
            } returns createBesluit(identificatie = "fakeNieuwBesluitIdentificatie")

            `when`("convert is called") {
                val result = converter.convert(wijziging)

                then("a single 'informatieobject' HistoryLine with the identificaties of both besluiten is returned") {
                    result.size shouldBe 1
                    with(result.first()) {
                        attributeLabel shouldBe "informatieobject"
                        oldValue shouldBe "fakeOudBesluitIdentificatie"
                        newValue shouldBe "fakeNieuwBesluitIdentificatie"
                    }
                }
            }
        }
    }
})
