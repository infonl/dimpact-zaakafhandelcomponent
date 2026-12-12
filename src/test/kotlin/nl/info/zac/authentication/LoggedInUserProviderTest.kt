/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.authentication

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import jakarta.enterprise.inject.Instance
import jakarta.servlet.ServletRequestEvent
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpSession
import nl.info.zac.log.LogCapture
import java.util.logging.Level
import kotlin.reflect.KClass

class LoggedInUserProviderTest : BehaviorSpec({
    val httpSession = mockk<HttpSession>()

    afterEach {
        checkUnnecessaryStub()
    }

    context("Get logged-in user") {
        given("a valid session with a logged-in user attribute") {
            val loggedInUser = mockk<LoggedInUser>()
            every { httpSession.getAttribute(LoggedInUserProvider.LOGGED_IN_USER_SESSION_ATTRIBUTE) } returns loggedInUser

            `when`("getLoggedInUser is called") {
                val result = getLoggedInUser(httpSession)

                then("it returns the logged-in user") {
                    result shouldBe loggedInUser
                }
            }
        }

        given("a valid session without a logged-in user attribute") {
            every { httpSession.getAttribute(LoggedInUserProvider.LOGGED_IN_USER_SESSION_ATTRIBUTE) } returns null

            `when`("getLoggedInUser is called") {
                val result = getLoggedInUser(httpSession)

                then("it returns null") {
                    result shouldBe null
                }
            }
        }

        given("a session that has been invalidated (user logged out while request was in-flight)") {
            every {
                httpSession.getAttribute(LoggedInUserProvider.LOGGED_IN_USER_SESSION_ATTRIBUTE)
            } throws IllegalStateException("UT000010: Session is invalid")

            `when`("getLoggedInUser is called") {
                val result = getLoggedInUser(httpSession)

                then("it returns null instead of propagating the IllegalStateException") {
                    result shouldBe null
                }
            }
        }
    }

    context("Producing the logged-in user for the current thread") {
        val httpSessionInstance = mockk<Instance<HttpSession>>()
        val loggedInUserProvider = LoggedInUserProvider(httpSessionInstance)

        given("a user carried into the async context") {
            val loggedInUser = createLoggedInUser()

            `when`("getLoggedInUser is called") {
                LoggedInUserProvider.asyncContextUser.set(loggedInUser)
                val result = try {
                    loggedInUserProvider.getLoggedInUser()
                } finally {
                    LoggedInUserProvider.asyncContextUser.remove()
                }

                then("it returns the user that started the work instead of the functionele gebruiker") {
                    result shouldBe loggedInUser
                }
            }
        }

        given("work run as one user, with part of it run as another user") {
            val outerUser = createLoggedInUser(username = "fakeOuterUsername")
            val innerUser = createLoggedInUser(username = "fakeInnerUsername")
            every { httpSessionInstance.get() } returns null

            `when`("getLoggedInUser is called after the inner part") {
                val userAfterInnerPart = runAsLoggedInUser(outerUser) {
                    runAsLoggedInUser(innerUser) { loggedInUserProvider.getLoggedInUser() }
                    loggedInUserProvider.getLoggedInUser()
                }

                then("the user of the outer work applies again") {
                    userAfterInnerPart shouldBe outerUser
                }
            }
        }

        given("a session user and work explicitly run as another user") {
            val sessionUser = createLoggedInUser(username = "fakeSessionUsername")
            val explicitUser = createLoggedInUser(username = "fakeExplicitUsername")
            every { httpSessionInstance.get() } returns httpSession
            every { httpSession.getAttribute(LoggedInUserProvider.LOGGED_IN_USER_SESSION_ATTRIBUTE) } returns sessionUser

            `when`("getLoggedInUser is called inside and after that work") {
                val userDuringExplicitWork = runAsLoggedInUser(explicitUser) { loggedInUserProvider.getLoggedInUser() }
                val userAfterExplicitWork = loggedInUserProvider.getLoggedInUser()

                then("the explicitly named user wins over the session") {
                    userDuringExplicitWork shouldBe explicitUser
                }

                and("the session user applies again afterwards") {
                    userAfterExplicitWork shouldBe sessionUser
                }
            }
        }

        given("no HTTP session and nothing carried into the async context") {
            every { httpSessionInstance.get() } returns null

            `when`("getLoggedInUser is called") {
                val result = loggedInUserProvider.getLoggedInUser()

                then("it returns the functionele gebruiker") {
                    result shouldBe LoggedInUserProvider.FUNCTIONEEL_GEBRUIKER
                }
            }
        }

        given("an explicitly requested system user and a user carried into the async context") {
            val loggedInUser = createLoggedInUser()

            `when`("getLoggedInUser is called") {
                LoggedInUserProvider.asyncContextUser.set(loggedInUser)
                LoggedInUserProvider.systemUser.set(true)
                val result = try {
                    loggedInUserProvider.getLoggedInUser()
                } finally {
                    LoggedInUserProvider.systemUser.remove()
                    LoggedInUserProvider.asyncContextUser.remove()
                }

                then("the explicitly requested system user wins over the async context") {
                    result shouldBe LoggedInUserProvider.FUNCTIONEEL_GEBRUIKER
                }
            }
        }
    }

    context("Running work as the system user") {
        val httpSessionInstance = mockk<Instance<HttpSession>>()
        val loggedInUserProvider = LoggedInUserProvider(httpSessionInstance)

        given("a logged-in user session") {
            val loggedInUser = createLoggedInUser()
            every { httpSessionInstance.get() } returns httpSession
            every { httpSession.getAttribute(LoggedInUserProvider.LOGGED_IN_USER_SESSION_ATTRIBUTE) } returns loggedInUser

            `when`("work is run as the system user") {
                val userDuringSystemWork = runAsSystemUser { loggedInUserProvider.getLoggedInUser() }
                val userAfterSystemWork = loggedInUserProvider.getLoggedInUser()

                then("that work runs as the functionele gebruiker") {
                    userDuringSystemWork shouldBe LoggedInUserProvider.FUNCTIONEEL_GEBRUIKER
                }

                and("the session user is restored afterwards") {
                    userAfterSystemWork shouldBe loggedInUser
                }
            }
        }

        given("system user work nested inside other system user work") {
            `when`("the nested work has finished") {
                val userAfterNestedWork = runAsSystemUser {
                    runAsSystemUser { }
                    loggedInUserProvider.getLoggedInUser()
                }

                then("the outer work still runs as the system user") {
                    userAfterNestedWork shouldBe LoggedInUserProvider.FUNCTIONEEL_GEBRUIKER
                }

                and("the system user is no longer active once all of it has finished") {
                    LoggedInUserProvider.systemUser.get() shouldBe false
                }
            }
        }

        given("work as the system user that throws") {
            `when`("the exception has propagated") {
                val illegalStateException = shouldThrow<IllegalStateException> {
                    runAsSystemUser { throw IllegalStateException("fakeFailure") }
                }

                then("the exception is propagated and the system user is no longer active") {
                    illegalStateException.message shouldBe "fakeFailure"
                    LoggedInUserProvider.systemUser.get() shouldBe false
                }
            }
        }
    }

    context("Falling back to the functionele gebruiker") {
        val httpSessionInstance = mockk<Instance<HttpSession>>()
        val loggedInUserProvider = LoggedInUserProvider(httpSessionInstance)

        given("no user in scope") {
            every { httpSessionInstance.get() } returns null

            `when`("getLoggedInUser is called twice from the same place") {
                LoggedInUserProvider.loggedFallbackOrigins.clear()
                lateinit var firstResult: LoggedInUser
                lateinit var secondResult: LoggedInUser
                val logRecords = captureLogRecordsOf(LoggedInUserProvider::class) {
                    firstResult = loggedInUserProvider.getLoggedInUser()
                    secondResult = loggedInUserProvider.getLoggedInUser()
                }

                then("it still returns the functionele gebruiker") {
                    firstResult shouldBe LoggedInUserProvider.FUNCTIONEEL_GEBRUIKER
                    secondResult shouldBe LoggedInUserProvider.FUNCTIONEEL_GEBRUIKER
                }

                and("the fallback is reported once, naming where it happened") {
                    val warnings = logRecords.filter { it.level == Level.WARNING }
                    warnings.size shouldBe 1
                    (warnings.first().fields.getValue("origin") as String) shouldContain "LoggedInUserProviderTest"
                }

                and("the warning tells developers how to name the user explicitly") {
                    logRecords.first { it.level == Level.WARNING }.message shouldContain "runAsSystemUser"
                }
            }
        }
    }

    context("The logged-in user in scope, if any") {
        val servletRequestProducingListener = ServletRequestProducingListener()
        val servletRequest = mockk<HttpServletRequest>()
        val servletRequestEvent = mockk<ServletRequestEvent>()

        given("a request without a session") {
            every { servletRequestEvent.servletRequest } returns servletRequest
            every { servletRequest.getSession(false) } returns null

            `when`("loggedInUserInScopeOrNull is called") {
                servletRequestProducingListener.requestInitialized(servletRequestEvent)
                val result = try {
                    loggedInUserInScopeOrNull()
                } finally {
                    servletRequestProducingListener.requestDestroyed(servletRequestEvent)
                }

                then("it returns null without creating a session") {
                    result shouldBe null
                    verify(exactly = 0) { servletRequest.getSession(true) }
                }
            }
        }

        given("a request whose session holds a logged-in user") {
            val loggedInUser = createLoggedInUser(username = "fakeUsername")
            every { servletRequestEvent.servletRequest } returns servletRequest
            every { servletRequest.getSession(false) } returns httpSession
            every { httpSession.getAttribute(LoggedInUserProvider.LOGGED_IN_USER_SESSION_ATTRIBUTE) } returns loggedInUser

            `when`("loggedInUserInScopeOrNull is called") {
                servletRequestProducingListener.requestInitialized(servletRequestEvent)
                val result = try {
                    loggedInUserInScopeOrNull()
                } finally {
                    servletRequestProducingListener.requestDestroyed(servletRequestEvent)
                }

                then("it returns the user of the session") {
                    result shouldBe loggedInUser
                }
            }
        }

        given("system work") {
            `when`("loggedInUserInScopeOrNull is called") {
                val result = runAsSystemUser { loggedInUserInScopeOrNull() }

                then("it returns null instead of the functionele gebruiker") {
                    result shouldBe null
                }
            }
        }

        given("no request and no user carried into the async context") {
            `when`("loggedInUserInScopeOrNull is called") {
                LoggedInUserProvider.loggedFallbackOrigins.clear()
                var result: LoggedInUser? = createLoggedInUser()
                val logRecords = captureLogRecordsOf(LoggedInUserProvider::class) {
                    result = loggedInUserInScopeOrNull()
                }

                then("it returns null and logs no fallback") {
                    result shouldBe null
                    logRecords shouldBe emptyList()
                }
            }
        }
    }
})

private fun captureLogRecordsOf(clazz: KClass<*>, block: () -> Unit) =
    LogCapture(clazz).use { logCapture ->
        block()
        logCapture.records.toList()
    }
