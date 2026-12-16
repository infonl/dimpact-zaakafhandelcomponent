/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search.model

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

class SorteerRichtingParamConverterTest : BehaviorSpec({
    val sorteerRichtingParamConverter = SorteerRichtingParamConverter()
    val sorteerRichtingParamConverterProvider = SorteerRichtingParamConverterProvider()

    given("a sort order parameter") {
        `when`("the value is empty") {
            then("the sort order is ascending, as without the parameter") {
                sorteerRichtingParamConverter.fromString("") shouldBe SorteerRichting.ASC
            }
        }

        `when`("the value is the name of a sort order") {
            then("that sort order is returned") {
                sorteerRichtingParamConverter.fromString("ASC") shouldBe SorteerRichting.ASC
                sorteerRichtingParamConverter.fromString("DESC") shouldBe SorteerRichting.DESC
            }
        }

        `when`("the value is not a sort order") {
            then("the conversion fails, so that JAX-RS refuses the request") {
                shouldThrow<IllegalArgumentException> {
                    sorteerRichtingParamConverter.fromString("FOO")
                }
            }
        }

        `when`("a sort order is converted to a string") {
            then("its name is returned") {
                sorteerRichtingParamConverter.toString(SorteerRichting.DESC) shouldBe "DESC"
            }
        }
    }

    given("the provider") {
        `when`("a converter is requested for a SorteerRichting") {
            then("the SorteerRichting converter is returned") {
                sorteerRichtingParamConverterProvider.getConverter(
                    SorteerRichting::class.java,
                    SorteerRichting::class.java,
                    emptyArray()
                ).shouldBeInstanceOf<SorteerRichtingParamConverter>()
            }
        }

        `when`("a converter is requested for another type") {
            then("no converter is returned") {
                sorteerRichtingParamConverterProvider.getConverter(
                    String::class.java,
                    String::class.java,
                    emptyArray()
                ) shouldBe null
            }
        }
    }
})
