/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.util

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.servlet.Filter
import jakarta.servlet.FilterChain
import jakarta.servlet.ServletRequest
import jakarta.servlet.ServletResponse
import jakarta.servlet.annotation.WebFilter
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import nl.info.zac.screenevent.ScreenEventConnectionRegistry

/**
 * If the requested resource doesn't exist, use index.html
 * more information at <a href="https://angular.io/guide/deployment#server-configuration">server configuration</a>
 */
@ApplicationScoped
// async, because the screen event stream behind it is
@WebFilter(filterName = "indexRewriteFilter", asyncSupported = true)
@AllOpen
@NoArgConstructor
class IndexRewriteFilter @Inject constructor(
    private val screenEventConnectionRegistry: ScreenEventConnectionRegistry
) : Filter {
    companion object {
        private val RESOURCE_PATHS = listOf("/assets", "/static", "/rest", "/webdav")
        private val REGEX_RESOURCES = Regex(
            "\\.(js(on|\\.map)?|css|txt|jpe?g|png|gif|svg|ico|webmanifest|eot|ttf|woff2?)$"
        )
    }

    override fun doFilter(request: ServletRequest, response: ServletResponse, chain: FilterChain) {
        if (request is HttpServletRequest) {
            val path = request.servletPath
            when {
                isResourcePath(path) || isResource(path) -> chain.doFilter(request, response)
                path == "/sign-out" -> logout(request, response as HttpServletResponse)
                else -> request.getRequestDispatcher("/index.html").forward(request, response)
            }
        }
    }

    private fun logout(request: HttpServletRequest, response: HttpServletResponse) {
        // read before logout(), because the OIDC logout already ends the HTTP session
        val httpSession = request.getSession(false)
        httpSession?.id?.let(screenEventConnectionRegistry::closeForSignOut)
        request.logout()
        request.getSession(false)?.invalidate()
        response.sendRedirect("/")
    }

    private fun isResourcePath(path: String) = RESOURCE_PATHS.any { path.startsWith(it) }

    private fun isResource(path: String) = REGEX_RESOURCES.containsMatchIn(path)
}
