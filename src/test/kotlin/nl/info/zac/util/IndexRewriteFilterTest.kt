/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.util

import io.kotest.core.spec.style.BehaviorSpec
import io.mockk.Runs
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import jakarta.servlet.FilterChain
import jakarta.servlet.RequestDispatcher
import jakarta.servlet.ServletRequest
import jakarta.servlet.ServletResponse
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import jakarta.servlet.http.HttpSession
import nl.info.zac.screenevent.ScreenEventConnectionRegistry

class IndexRewriteFilterTest : BehaviorSpec({
    val screenEventConnectionRegistry = mockk<ScreenEventConnectionRegistry>()
    val indexRewriteFilter = IndexRewriteFilter(screenEventConnectionRegistry)

    afterEach {
        checkUnnecessaryStub()
    }

    listOf("/rest/zaken", "/assets/logo.svg", "/static/file", "/webdav/document", "/main.js", "/main.js.map", "/styles.css")
        .forEach { path ->
            given("a request for resource path '$path'") {
                val httpServletRequest = mockk<HttpServletRequest>()
                val httpServletResponse = mockk<HttpServletResponse>()
                val filterChain = mockk<FilterChain>()
                every { httpServletRequest.servletPath } returns path
                every { filterChain.doFilter(httpServletRequest, httpServletResponse) } just Runs

                `when`("the filter is applied") {
                    indexRewriteFilter.doFilter(httpServletRequest, httpServletResponse, filterChain)

                    then("the request is passed on to the filter chain") {
                        verify(exactly = 1) { filterChain.doFilter(httpServletRequest, httpServletResponse) }
                    }
                }
            }
        }

    given("a request for the sign-out path, where the logout ends the HTTP session as the OIDC logout does") {
        val httpServletRequest = mockk<HttpServletRequest>()
        val httpServletResponse = mockk<HttpServletResponse>()
        val filterChain = mockk<FilterChain>()
        val httpSession = mockk<HttpSession>()
        var isSessionEnded = false
        every { httpServletRequest.servletPath } returns "/sign-out"
        every { httpServletRequest.logout() } answers { isSessionEnded = true }
        every { httpServletRequest.getSession(false) } answers { if (isSessionEnded) null else httpSession }
        every { httpSession.id } returns "fakeHttpSessionId"
        every { screenEventConnectionRegistry.closeForSignOut("fakeHttpSessionId") } returns 2
        every { httpServletResponse.sendRedirect("/") } just Runs

        `when`("the filter is applied") {
            indexRewriteFilter.doFilter(httpServletRequest, httpServletResponse, filterChain)

            then("the user is logged out and redirected to the root path") {
                verify(exactly = 1) {
                    httpServletRequest.logout()
                    httpServletResponse.sendRedirect("/")
                }
                verify(exactly = 0) { filterChain.doFilter(any(), any()) }
            }

            then(
                "the screen event streams of the HTTP session are closed before the logout ends it, " +
                    "so that no tab keeps a stream after its user signed out"
            ) {
                verifyOrder {
                    screenEventConnectionRegistry.closeForSignOut("fakeHttpSessionId")
                    httpServletRequest.logout()
                }
            }
        }
    }

    given("a request for the sign-out path, where the HTTP session outlives the logout") {
        val httpServletRequest = mockk<HttpServletRequest>()
        val httpServletResponse = mockk<HttpServletResponse>()
        val httpSession = mockk<HttpSession>()
        every { httpServletRequest.servletPath } returns "/sign-out"
        every { httpServletRequest.logout() } just Runs
        every { httpServletRequest.getSession(false) } returns httpSession
        every { httpSession.id } returns "fakeHttpSessionId"
        every { httpSession.invalidate() } just Runs
        every { screenEventConnectionRegistry.closeForSignOut("fakeHttpSessionId") } returns 1
        every { httpServletResponse.sendRedirect("/") } just Runs

        `when`("the filter is applied") {
            indexRewriteFilter.doFilter(httpServletRequest, httpServletResponse, mockk<FilterChain>())

            then("the HTTP session is invalidated after the logout") {
                verifyOrder {
                    screenEventConnectionRegistry.closeForSignOut("fakeHttpSessionId")
                    httpServletRequest.logout()
                    httpSession.invalidate()
                }
            }
        }
    }

    given("a request for the sign-out path without an HTTP session") {
        val httpServletRequest = mockk<HttpServletRequest>()
        val httpServletResponse = mockk<HttpServletResponse>()
        every { httpServletRequest.servletPath } returns "/sign-out"
        every { httpServletRequest.logout() } just Runs
        every { httpServletRequest.getSession(false) } returns null
        every { httpServletResponse.sendRedirect("/") } just Runs

        `when`("the filter is applied") {
            indexRewriteFilter.doFilter(httpServletRequest, httpServletResponse, mockk<FilterChain>())

            then("the user is redirected to the root path without a new session being created") {
                verify(exactly = 1) { httpServletResponse.sendRedirect("/") }
                verify(exactly = 0) { httpServletRequest.getSession(true) }
                verify(exactly = 0) { screenEventConnectionRegistry.closeForSignOut(any()) }
            }
        }
    }

    given("a request for an application route that is not a resource") {
        val httpServletRequest = mockk<HttpServletRequest>()
        val httpServletResponse = mockk<HttpServletResponse>()
        val filterChain = mockk<FilterChain>()
        val requestDispatcher = mockk<RequestDispatcher>()
        every { httpServletRequest.servletPath } returns "/zaken/ZAAK-2026-0000000001"
        every { httpServletRequest.getRequestDispatcher("/index.html") } returns requestDispatcher
        every { requestDispatcher.forward(httpServletRequest, httpServletResponse) } just Runs

        `when`("the filter is applied") {
            indexRewriteFilter.doFilter(httpServletRequest, httpServletResponse, filterChain)

            then("the request is forwarded to index.html") {
                verify(exactly = 1) { requestDispatcher.forward(httpServletRequest, httpServletResponse) }
                verify(exactly = 0) { filterChain.doFilter(any(), any()) }
            }
        }
    }

    given("a request that is not an HTTP request") {
        val servletRequest = mockk<ServletRequest>()
        val servletResponse = mockk<ServletResponse>()
        val filterChain = mockk<FilterChain>()

        `when`("the filter is applied") {
            indexRewriteFilter.doFilter(servletRequest, servletResponse, filterChain)

            then("nothing is done with the request") {
                verify(exactly = 0) { filterChain.doFilter(any(), any()) }
            }
        }
    }
})
