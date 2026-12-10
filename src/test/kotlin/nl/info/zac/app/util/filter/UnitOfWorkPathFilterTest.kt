/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.util.filter

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import jakarta.ws.rs.container.ContainerRequestContext
import jakarta.ws.rs.core.UriInfo
import nl.info.zac.log.UnitOfWorkType
import nl.info.zac.log.ZacLogger

class UnitOfWorkPathFilterTest : BehaviorSpec({
    val unitOfWorkPathFilter = UnitOfWorkPathFilter()

    given("a REST request with a BSN as path parameter and a name as matrix parameter during a unit of work") {
        val containerRequestContext = mockk<ContainerRequestContext>()
        val uriInfo = mockk<UriInfo>()
        every { containerRequestContext.uriInfo } returns uriInfo
        every { uriInfo.path } returns "/klanten/persoon/123456789;note=Jan%20Jansen/zaak/fakeZaakUuid"
        every { uriInfo.matchedResourceTemplate } returns "/rest/klanten/persoon/{bsn}/zaak/{uuid}"

        `when`("the request is filtered") {
            val path = ZacLogger.withUnitOfWork(UnitOfWorkType.REST_REQUEST) { unitOfWork ->
                unitOfWorkPathFilter.filter(containerRequestContext)
                unitOfWork.path
            }

            then("the unit of work has the template of the matched resource method, without any value of the request") {
                path shouldBe "/rest/klanten/persoon/{bsn}/zaak/{uuid}"
            }
        }
    }
})
