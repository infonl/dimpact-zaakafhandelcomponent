/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

class TabIdTest : BehaviorSpec({
    given("a UUID in upper case") {
        `when`("it is parsed as a tab id") {
            then("the tab id is the UUID in its canonical form") {
                parseTabId("6A7D5C7E-2F43-4F8E-9D0A-3C1B2E4F5A6B") shouldBe "6a7d5c7e-2f43-4f8e-9d0a-3c1b2e4f5a6b"
            }
        }
    }

    given("a value that is not a UUID") {
        `when`("it is parsed as a tab id") {
            then("there is no tab id") {
                parseTabId("<script>").shouldBeNull()
            }
        }
    }

    given("no value") {
        `when`("it is parsed as a tab id") {
            then("there is no tab id") {
                parseTabId(null).shouldBeNull()
            }
        }
    }
})
