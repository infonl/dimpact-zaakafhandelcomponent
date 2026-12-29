/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.client.zgw.model.createZaak
import nl.info.zac.identity.model.createGroup
import nl.info.zac.identity.model.createUser

class ReindexCacheTest : BehaviorSpec({
    given("a user, a group and a zaak that were read before in the same reindex") {
        val reindexCache = ReindexCache()
        val user = createUser()
        val group = createGroup()
        val zaak = createZaak()
        reindexCache.readUser("fakeUserId") { user }
        reindexCache.readGroup("fakeGroupId") { group }
        reindexCache.readZaak(zaak.uuid) { zaak }

        `when`("they are read again") {
            val cachedUser = reindexCache.readUser("fakeUserId") { error("read again") }
            val cachedGroup = reindexCache.readGroup("fakeGroupId") { error("read again") }
            val cachedZaak = reindexCache.readZaak(zaak.uuid) { error("read again") }

            then("they come from the cache") {
                cachedUser shouldBe user
                cachedGroup shouldBe group
                cachedZaak shouldBe zaak
            }
        }
    }

    given("a user whose first read fails") {
        val reindexCache = ReindexCache()
        val user = createUser()
        shouldThrow<IllegalStateException> { reindexCache.readUser("fakeUserId") { error("fake Keycloak failure") } }

        `when`("the user is read again") {
            val readUser = reindexCache.readUser("fakeUserId") { user }

            then("the failure is not cached") {
                readUser shouldBe user
            }
        }
    }
})
