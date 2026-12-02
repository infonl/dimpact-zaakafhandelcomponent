/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.context.Initialized
import jakarta.enterprise.event.Observes
import jakarta.inject.Inject
import nl.info.zac.log.ZacLogger
import nl.info.zac.screenevent.log.ScreenEventHeartbeatSchedulerStarted
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Periodically sends a heartbeat to every open screen event stream, so that a proxy or load balancer between the
 * client and this server keeps seeing traffic on an otherwise idle stream and does not close it because of its own
 * idle timeout, so that the client can tell a silently dead stream from a quiet one, and so that this server
 * notices a client that went away.
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class ScreenEventHeartbeatScheduler @Inject constructor(
    private val screenEventConnectionRegistry: ScreenEventConnectionRegistry
) {
    companion object {
        private val LOG = ZacLogger.getLogger(ScreenEventHeartbeatScheduler::class)
        private const val HEARTBEAT_INTERVAL_SECONDS = 30L
    }

    private lateinit var executor: ScheduledExecutorService

    // Nothing else in the application injects this bean, so without observing this event CDI would never have
    // a reason to create it and @PostConstruct would never run.
    fun onStartup(@Observes @Initialized(ApplicationScoped::class) @Suppress("UNUSED_PARAMETER") event: Any) {
        LOG.info(ScreenEventHeartbeatSchedulerStarted)
    }

    @PostConstruct
    fun start() {
        executor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "screen-event-heartbeat").apply { isDaemon = true }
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
        screenEventConnectionRegistry.openConnections().forEach(SseScreenEventConnection::sendHeartbeat)
    }
}
