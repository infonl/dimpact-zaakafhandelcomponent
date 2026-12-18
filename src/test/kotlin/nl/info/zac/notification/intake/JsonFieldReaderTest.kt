/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.datatest.withData
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import jakarta.json.Json
import jakarta.json.JsonObject
import java.io.StringReader

private const val NUL = "\\u0000"
private const val UNPAIRED_HIGH_SURROGATE = "\\ud800"
private const val UNPAIRED_LOW_SURROGATE = "\\udc00"
private const val FOUR_BYTE_CHARACTER = "\uD83D\uDE00"

class JsonFieldReaderTest : BehaviorSpec({
    fun json(text: String): JsonObject = Json.createReader(StringReader(text)).use { it.readObject() }

    fun JsonFieldReader.invalidParamNamesAndCodes() = invalidParams.map { it.name to it.code }

    context("a string that PostgreSQL cannot store as it is is invalid") {
        withData(
            nameFn = { it.first },
            "a NUL character" to "fake${NUL}Value",
            "an unpaired high surrogate" to "fake${UNPAIRED_HIGH_SURROGATE}Value",
            "an unpaired low surrogate" to "fake${UNPAIRED_LOW_SURROGATE}Value",
            "a high surrogate at the end" to "fakeValue$UNPAIRED_HIGH_SURROGATE"
        ) { (_, escapedValue) ->
            val fieldReader = JsonFieldReader(json("""{ "fakeField": "$escapedValue" }"""))

            fieldReader.requiredString("fakeField") shouldBe null
            fieldReader.invalidParamNamesAndCodes() shouldBe listOf("fakeField" to InvalidParamCode.INVALID)
        }
    }

    given("a string with a surrogate pair, which is one character outside the Basic Multilingual Plane") {
        val fieldReader = JsonFieldReader(json("""{ "fakeField": "fake\ud83d\ude00Value" }"""))

        `when`("it is read") {
            val value = fieldReader.requiredString("fakeField")

            then("it is valid") {
                value shouldBe "fake${FOUR_BYTE_CHARACTER}Value"
                fieldReader.invalidParams.shouldBeEmpty()
            }
        }
    }

    given("a URL with an unpaired surrogate, which the URI parser accepts") {
        val fieldReader = JsonFieldReader(json("""{ "fakeUrl": "https://example.com/$UNPAIRED_HIGH_SURROGATE" }"""))

        `when`("it is read") {
            val url = fieldReader.requiredUri("fakeUrl")

            then("it is invalid, because it would be stored with a ? in place of the surrogate") {
                url shouldBe null
                fieldReader.invalidParamNamesAndCodes() shouldBe listOf("fakeUrl" to InvalidParamCode.INVALID)
            }
        }
    }

    given("a string with a maximum length in bytes") {
        `when`("it has as many bytes in UTF-8, in characters of four bytes") {
            val fieldReader = JsonFieldReader(json("""{ "fakeField": "${FOUR_BYTE_CHARACTER.repeat(250)}" }"""))
            val value = fieldReader.requiredString("fakeField", maxBytes = 1000)

            then("it is valid") {
                value shouldNotBe null
                fieldReader.invalidParams.shouldBeEmpty()
            }
        }

        `when`("it has fewer characters than that, but more bytes in UTF-8") {
            val fieldReader = JsonFieldReader(json("""{ "fakeField": "${FOUR_BYTE_CHARACTER.repeat(251)}" }"""))
            val value = fieldReader.requiredString("fakeField", maxBytes = 1000)

            then("it is invalid, so that it is refused instead of failing to fit in a database index") {
                value shouldBe null
                fieldReader.invalidParamNamesAndCodes() shouldBe listOf("fakeField" to InvalidParamCode.INVALID)
            }
        }
    }

    context("a date-time in a year that has four digits is valid") {
        withData("0001-01-01T00:00:00+14:00", "9999-12-31T23:59:59.999999999-14:00") { dateTime ->
            val fieldReader = JsonFieldReader(json("""{ "fakeDateTime": "$dateTime" }"""))

            fieldReader.requiredDateTime("fakeDateTime") shouldNotBe null
            fieldReader.invalidParams.shouldBeEmpty()
        }
    }

    context("a date-time outside the years 1 to 9999 is invalid, so that it is refused instead of failing to be stored") {
        withData(
            "0000-12-31T23:59:59Z",
            "-5000-01-01T00:00:00Z",
            "+10000-01-01T00:00:00Z",
            "+999999999-01-01T00:00:00Z"
        ) { dateTime ->
            val fieldReader = JsonFieldReader(json("""{ "fakeDateTime": "$dateTime" }"""))

            fieldReader.optionalDateTime("fakeDateTime") shouldBe null
            fieldReader.invalidParamNamesAndCodes() shouldBe listOf("fakeDateTime" to InvalidParamCode.INVALID)
        }
    }

    context("a dictionary with a key or a value that PostgreSQL cannot store in JSONB is invalid") {
        withData(
            nameFn = { it.first },
            "a key with a NUL character" to """{ "fake${NUL}Key": "fakeValue" }""",
            "a value with a NUL character" to """{ "fakeKey": "fake${NUL}Value" }""",
            "a key with an unpaired surrogate" to """{ "fake${UNPAIRED_HIGH_SURROGATE}Key": "fakeValue" }""",
            "a value with an unpaired surrogate" to """{ "fakeKey": "fake${UNPAIRED_LOW_SURROGATE}Value" }"""
        ) { (_, dictionary) ->
            val fieldReader = JsonFieldReader(json("""{ "fakeDictionary": $dictionary }"""))

            fieldReader.stringMap("fakeDictionary")
            fieldReader.invalidParamNamesAndCodes() shouldBe listOf("fakeDictionary" to InvalidParamCode.INVALID)
        }
    }
})
