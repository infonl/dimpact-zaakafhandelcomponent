/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.productaanvraag

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import nl.info.client.or.`object`.ObjectsClientService
import nl.info.client.or.`object`.model.createORObject
import nl.info.client.or.`object`.model.createObjectRecord
import nl.info.zac.admin.ZaaktypeConfigurationService
import nl.info.zac.admin.model.createZaaktypeCmmnConfiguration
import nl.info.zac.productaanvraag.model.createBron
import java.util.UUID

class ProductaanvraagServiceClaimTest : BehaviorSpec({
    val objectsClientService = mockk<ObjectsClientService>()
    val zaaktypeConfigurationService = mockk<ZaaktypeConfigurationService>()
    val productaanvraagCmmnService = mockk<ProductaanvraagCmmnService>()
    val productaanvraagClaimRepository = mockk<ProductaanvraagClaimRepository>()
    val productaanvraagService = ProductaanvraagService(
        objectsClientService = objectsClientService,
        zaaktypeConfigurationService = zaaktypeConfigurationService,
        inboxDocumentService = mockk(),
        inboxProductaanvraagService = mockk(),
        productaanvraagCmmnService = productaanvraagCmmnService,
        productaanvraagBpmnService = mockk(),
        productaanvraagClaimRepository = productaanvraagClaimRepository
    )
    val productaanvraagType = "fakeProductaanvraagType"

    afterEach {
        checkUnnecessaryStub()
    }

    given("a productaanvraag whose zaak is created, while marking it as done fails") {
        clearAllMocks()
        val productaanvraagObjectUuid = UUID.randomUUID()
        val productaanvraagObject = createORObject(
            uuid = productaanvraagObjectUuid,
            record = createObjectRecord(
                data = mapOf(
                    "bron" to createBron(),
                    "type" to productaanvraagType,
                    "aanvraaggegevens" to mapOf("fakeFormStep" to mapOf("fakeKey" to "fakeValue"))
                )
            )
        )
        val zaaktypeCmmnConfiguration = createZaaktypeCmmnConfiguration()
        every {
            productaanvraagClaimRepository.claim(productaanvraagObjectUuid)
        } returns ProductaanvraagClaimResult.claimed(ProductaanvraagClaimToken(productaanvraagObjectUuid, "fakeClaimedAt"))
        every { objectsClientService.readObject(productaanvraagObjectUuid) } returns productaanvraagObject
        every {
            zaaktypeConfigurationService.listCurrentConfigurationsByProductaanvraagtype(productaanvraagType)
        } returns listOf(zaaktypeCmmnConfiguration)
        every {
            productaanvraagCmmnService.createAndStartZaak(
                zaaktypeConfiguration = zaaktypeCmmnConfiguration,
                productaanvraagDimpact = any(),
                productaanvraagObject = productaanvraagObject
            )
        } throws ProductaanvraagNotMarkedDoneException(productaanvraagObjectUuid, IllegalStateException())

        `when`("the productaanvraag is handled") {
            shouldThrow<ProductaanvraagNotMarkedDoneException> {
                productaanvraagService.handleProductaanvraag(productaanvraagObjectUuid)
            }

            then("the claim is not released, so that the next try does not create a second zaak") {
                verify(exactly = 0) { productaanvraagClaimRepository.release(any()) }
            }
        }
    }

    given("a productaanvraag whose handling fails with an error before its zaak is created") {
        clearAllMocks()
        val productaanvraagObjectUuid = UUID.randomUUID()
        val claimToken = ProductaanvraagClaimToken(productaanvraagObjectUuid, "fakeClaimedAt")
        every {
            productaanvraagClaimRepository.claim(productaanvraagObjectUuid)
        } returns ProductaanvraagClaimResult.claimed(claimToken)
        every { productaanvraagClaimRepository.release(claimToken) } just runs
        every { objectsClientService.readObject(productaanvraagObjectUuid) } throws NotImplementedError("fakeErrorMessage")

        `when`("the productaanvraag is handled") {
            val notImplementedError = shouldThrow<NotImplementedError> {
                productaanvraagService.handleProductaanvraag(productaanvraagObjectUuid)
            }

            then("the error reaches the caller and the claim is released, so that the next try can claim it") {
                notImplementedError.message shouldBe "fakeErrorMessage"
                verify(exactly = 1) { productaanvraagClaimRepository.release(claimToken) }
            }
        }
    }
})
