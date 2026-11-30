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
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Periodically sends a WebSocket ping frame to every open connection, so that a proxy or load balancer between
 * the client and this server keeps seeing traffic on an otherwise idle connection and does not close it because
 * of its own idle timeout.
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
    }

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
        screenEventConnectionRegistry.listSessions().forEach(::sendPing)
    }

    private fun sendPing(session: Session) {
        try {
            if (session.isOpen) {
                session.basicRemote.sendPing(ByteBuffer.allocate(0))
            }
        } catch (ioException: IOException) {
            LOG.fine(WebSocketHeartbeatFailed(sessionId = session.id), ioException)
        }
    }
}
