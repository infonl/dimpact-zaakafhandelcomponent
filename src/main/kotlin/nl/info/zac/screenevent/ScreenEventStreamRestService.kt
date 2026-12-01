/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

import jakarta.inject.Inject
import jakarta.inject.Singleton
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.QueryParam
import jakarta.ws.rs.core.Context
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.sse.Sse
import jakarta.ws.rs.sse.SseEventSink
import nl.info.zac.authentication.getLoggedInUser
import nl.info.zac.log.Employee
import nl.info.zac.log.ZacLogger
import nl.info.zac.screenevent.log.ScreenEventStreamDenied
import nl.info.zac.screenevent.log.ScreenEventStreamOpened
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import org.eclipse.microprofile.openapi.annotations.Operation
import java.util.UUID

/**
 * The stream of screen events of one browser tab. `RequestAuthorizationFilter` lets only a logged-in user with a
 * read role through; the stream is not part of the OpenAPI spec, because no generated client reads it.
 */
@Path(ScreenEventStreamRestService.PATH)
@Singleton
@NoArgConstructor
@AllOpen
class ScreenEventStreamRestService @Inject constructor(
    private val screenEventConnectionRegistry: ScreenEventConnectionRegistry
) {
    companion object {
        private val LOG = ZacLogger.getLogger(ScreenEventStreamRestService::class)
        const val PATH = "screen-events"
        const val TAB_ID_PARAMETER = "tabId"
    }

    @GET
    @Produces(MediaType.SERVER_SENT_EVENTS)
    @Operation(hidden = true)
    fun open(
        @QueryParam(TAB_ID_PARAMETER) tabIdParameter: String?,
        @Context sink: SseEventSink,
        @Context sse: Sse,
        @Context request: HttpServletRequest,
        @Context response: HttpServletResponse
    ) {
        // nginx would otherwise buffer the stream
        response.setHeader("X-Accel-Buffering", "no")
        val tabId = parseTabId(tabIdParameter) ?: UUID.randomUUID().toString()
        val httpSession = request.getSession(false)
        val loggedInUser = httpSession?.let(::getLoggedInUser)
        if (httpSession == null || loggedInUser == null) {
            // the session ended after RequestAuthorizationFilter let the request through
            LOG.fine(ScreenEventStreamDenied(tabId = tabId))
            sink.send(SseScreenEventConnection.signedOutEvent(sse))
                .whenComplete { _, _ -> sink.close() }
            return
        }
        val employee = Employee(loggedInUser.username)
        val connection = SseScreenEventConnection(
            sink = sink,
            sse = sse,
            httpSession = httpSession,
            tabId = tabId,
            employee = employee,
            onClosed = screenEventConnectionRegistry::unregister
        )
        screenEventConnectionRegistry.register(connection, httpSession.id)
        // flushes the response headers, so that the client knows the stream is open
        connection.sendHeartbeat()
        LOG.fine(ScreenEventStreamOpened(employee = employee, tabId = tabId))
    }
}
