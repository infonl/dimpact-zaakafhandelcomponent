/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket

import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.context.Initialized
import jakarta.enterprise.event.Observes
import jakarta.inject.Inject
import jakarta.websocket.Session
import nl.info.zac.log.ZacLogger
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.websocket.log.WebSocketHeartbeatFailed
import nl.info.zac.websocket.log.WebSocketHeartbeatSchedulerStarted
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Periodically sends the text frame [HEARTBEAT_MESSAGE] to every open connection, so that a proxy or load balancer
 * between the client and this server keeps seeing traffic on an otherwise idle connection and does not close it
 * because of its own idle timeout, and so that the client can tell a silently dead connection from a quiet one.
 *
 * It is a text frame and not a ping, because the container sends a ping with a blocking write, so that one client
 * that stops reading would delay the heartbeat of every other connection. A connection whose previous heartbeat
 * is still not delivered has not read for a whole interval and is closed.
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class WebSocketHeartbeatScheduler @Inject constructor(
    private val screenEventConnectionRegistry: ScreenEventConnectionRegistry
) {
    companion object {
        private val LOG = ZacLogger.getLogger(WebSocketHeartbeatScheduler::class)
        private const val HEARTBEAT_INTERVAL_SECONDS = 30L

        /** The frontend recognises this frame and does not handle it as a screen event. */
        const val HEARTBEAT_MESSAGE = """{"heartbeat":true}"""
        internal const val HEARTBEAT_NOT_DELIVERED_REASON = "previous heartbeat not delivered"
        internal const val HEARTBEAT_FAILED_REASON = "heartbeat not delivered"
    }

    private val undeliveredHeartbeats: MutableSet<Session> = ConcurrentHashMap.newKeySet()

    private lateinit var executor: ScheduledExecutorService

    // Nothing else in the application injects this bean, so without observing this event CDI would never have
    // a reason to create it and @PostConstruct would never run.
    fun onStartup(@Observes @Initialized(ApplicationScoped::class) @Suppress("UNUSED_PARAMETER") event: Any) {
        LOG.info(WebSocketHeartbeatSchedulerStarted)
    }

    @PostConstruct
    fun start() {
        executor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "websocket-heartbeat").apply { isDaemon = true }
        }
        executor.scheduleAtFixedRate(
            ::sendHeartbeats,
            HEARTBEAT_INTERVAL_SECONDS,
            HEARTBEAT_INTERVAL_SECONDS,
            TimeUnit.SECONDS
        )
    }

    @PreDestroy
    fun stop() {
        if (this::executor.isInitialized) {
            executor.shutdownNow()
        }
    }

    internal fun sendHeartbeats() {
        val sessions = screenEventConnectionRegistry.listSessions()
        undeliveredHeartbeats.retainAll(sessions)
        sessions.filter { it.isOpen }.forEach(::sendHeartbeat)
    }

    private fun sendHeartbeat(session: Session) {
        if (!undeliveredHeartbeats.add(session)) {
            LOG.info(session.closeAfterFailedSend(HEARTBEAT_NOT_DELIVERED_REASON))
            return
        }
        try {
            session.asyncRemote.sendText(HEARTBEAT_MESSAGE) { result ->
                if (result.isOK) {
                    undeliveredHeartbeats.remove(session)
                } else {
                    LOG.info(session.closeAfterFailedSend(HEARTBEAT_FAILED_REASON), result.exception)
                }
            }
        } catch (illegalStateException: IllegalStateException) {
            LOG.fine(WebSocketHeartbeatFailed(sessionId = session.id), illegalStateException)
        }
    }
}
