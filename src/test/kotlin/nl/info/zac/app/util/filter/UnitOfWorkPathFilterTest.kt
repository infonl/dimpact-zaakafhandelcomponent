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
import jakarta.ws.rs.core.MultivaluedHashMap
import jakarta.ws.rs.core.UriInfo
import nl.info.zac.log.UnitOfWorkType
import nl.info.zac.log.ZacLogger

class UnitOfWorkPathFilterTest : BehaviorSpec({
    val unitOfWorkPathFilter = UnitOfWorkPathFilter()

    given("a REST request with a BSN and a UUID as path parameters during a unit of work") {
        val containerRequestContext = mockk<ContainerRequestContext>()
        val uriInfo = mockk<UriInfo>()
        every { containerRequestContext.uriInfo } returns uriInfo
        every { uriInfo.path } returns "/klanten/persoon/123456789/zaak/fakeZaakUuid"
        every { uriInfo.pathParameters } returns MultivaluedHashMap<String, String>().apply {
            add("bsn", "123456789")
            add("uuid", "fakeZaakUuid")
        }

        `when`("the request is filtered") {
            val path = ZacLogger.withUnitOfWork(UnitOfWorkType.REST_REQUEST) { unitOfWork ->
                unitOfWorkPathFilter.filter(containerRequestContext)
                unitOfWork.path
            }

            then("the unit of work has the path template, without the values of the path parameters") {
                path shouldBe "/rest/klanten/persoon/{bsn}/zaak/{uuid}"
            }
        }
    }
})
