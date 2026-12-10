/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.cache

import jakarta.annotation.PreDestroy
import jakarta.annotation.Priority
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.context.Initialized
import jakarta.enterprise.event.Observes
import jakarta.inject.Inject
import jakarta.interceptor.Interceptor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.zac.authentication.runAsSystemUser
import nl.info.zac.cache.log.ZtcCacheRefresherFailedUnexpectedly
import nl.info.zac.cache.log.ZtcCachesRefreshCompleted
import nl.info.zac.configuration.ConfigurationService
import nl.info.zac.log.Outcome
import nl.info.zac.log.UnitOfWorkType
import nl.info.zac.log.ZacLogger
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import org.eclipse.microprofile.config.inject.ConfigProperty
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

@ApplicationScoped
@AllOpen
@NoArgConstructor
class ZtcCacheRefresher @Inject constructor(
    private val ztcClientService: ZtcClientService,
    private val configurationService: ConfigurationService,

    @ConfigProperty(name = ENV_VAR_ZTC_CACHE_REFRESH_INTERVAL_SECONDS, defaultValue = DEFAULT_REFRESH_INTERVAL_SECONDS)
    private val refreshIntervalSeconds: Long,

    /**
     * Declare a Kotlin coroutine dispatcher here so that it can be overridden in unit tests with a test dispatcher
     * while in normal operation it will be injected using [nl.info.zac.util.CoroutineDispatcherProducer].
     */
    dispatcher: CoroutineDispatcher
) {
    companion object {
        const val ENV_VAR_ZTC_CACHE_REFRESH_INTERVAL_SECONDS = "ZTC_CACHE_REFRESH_INTERVAL_SECONDS"
        const val DEFAULT_REFRESH_INTERVAL_SECONDS = "3600"

        /**
         * Later than the default observer priority of [ConfigurationService.onStartup], which reads the default
         * catalogus that the refresh needs.
         */
        private const val STARTUP_OBSERVER_PRIORITY = Interceptor.Priority.APPLICATION + 600

        private val LOG = ZacLogger.getLogger(ZtcCacheRefresher::class)
    }

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        LOG.severe(ZtcCacheRefresherFailedUnexpectedly, throwable)
    }
    private val coroutineScope = CoroutineScope(SupervisorJob() + dispatcher + exceptionHandler)
    private val refreshRequests = Channel<Unit>(Channel.CONFLATED)

    fun onStartup(
        @Observes @Initialized(ApplicationScoped::class) @Priority(STARTUP_OBSERVER_PRIORITY)
        @Suppress("UNUSED_PARAMETER")
        event: Any
    ) {
        coroutineScope.launch {
            refreshRequests.consumeEach { ZacLogger.withUnitOfWork(UnitOfWorkType.COROUTINE) { refreshCaches() } }
        }
        refreshInBackground()
        if (refreshIntervalSeconds > 0) {
            coroutineScope.launch {
                while (isActive) {
                    delay(refreshIntervalSeconds.seconds)
                    refreshInBackground()
                }
            }
        }
    }

    /**
     * Requests that arrive while a refresh runs are combined into one refresh after it, because the running
     * refresh may have read the ZTC before the change that caused the request.
     */
    fun refreshInBackground() {
        refreshRequests.trySend(Unit)
    }

    @PreDestroy
    fun shutdown() = coroutineScope.cancel()

    /**
     * Catches every [Throwable], also an [Error] or a checked exception, because a throwable that escapes would stop
     * the consumer of [refreshRequests] for good, and no refresh would run anymore until ZAC restarts.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun refreshCaches() {
        val startTime = TimeSource.Monotonic.markNow()
        try {
            runAsSystemUser { ztcClientService.refreshCaches(configurationService.readDefaultCatalogusURI()) }
            LOG.info(
                ZtcCachesRefreshCompleted(outcome = Outcome.SUCCESS, durationMs = startTime.elapsedNow().inWholeMilliseconds)
            )
        } catch (throwable: Throwable) {
            ZacLogger.currentUnitOfWork()?.caughtFailure = throwable
            LOG.warning(
                ZtcCachesRefreshCompleted(outcome = Outcome.FAILURE, durationMs = startTime.elapsedNow().inWholeMilliseconds),
                throwable
            )
        }
    }
}
