/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.util

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.datatest.withData
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import jakarta.validation.ConstraintViolationException
import jakarta.validation.constraints.NotBlank

class ValidationUtilTest : BehaviorSpec({

    afterEach {
        checkUnnecessaryStub()
    }

    data class FakeValidatedObject(
        @field:NotBlank
        val naam: String
    )

    given("an object that satisfies its Jakarta Validation constraints") {
        val fakeValidatedObject = FakeValidatedObject(naam = "fakeNaam")

        `when`("it is validated") {
            validateObject(fakeValidatedObject)

            then("no exception is thrown") {}
        }
    }

    given("an object that violates its Jakarta Validation constraints") {
        val fakeValidatedObject = FakeValidatedObject(naam = "")

        `when`("it is validated") {
            val constraintViolationException = shouldThrow<ConstraintViolationException> {
                validateObject(fakeValidatedObject)
            }

            then("a ConstraintViolationException is thrown listing the violation") {
                constraintViolationException.constraintViolations shouldHaveSize 1
            }
        }
    }

    given("repeated validation calls") {
        val fakeValidatedObject = FakeValidatedObject(naam = "fakeNaam")

        `when`("an object is validated many times in a row") {
            repeat(50) { validateObject(fakeValidatedObject) }

            then("no exception is thrown, since the underlying ValidatorFactory is reused") {}
        }
    }

    given("an email address") {
        data class TestCase(val email: String, val isValidEmailExpected: Boolean)

        withData(
            nameFn = { "email '${it.email}' is valid: ${it.isValidEmailExpected}" },
            listOf(
                TestCase(email = "fake.user@example.com", isValidEmailExpected = true),
                TestCase(email = "fake.user@example", isValidEmailExpected = false),
                TestCase(email = "not-an-email-address", isValidEmailExpected = false)
            )
        ) { (email, isValidEmailExpected) ->
            isValidEmail(email) shouldBe isValidEmailExpected
        }
    }
})
