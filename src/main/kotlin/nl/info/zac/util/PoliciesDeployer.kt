/*
 * SPDX-FileCopyrightText: 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.util

import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.context.Initialized
import jakarta.enterprise.event.Observes
import jakarta.inject.Inject
import jakarta.ws.rs.WebApplicationException
import jakarta.ws.rs.core.Response
import nl.info.client.opa.OpaAdminClient
import nl.info.zac.log.ZacLogger
import nl.info.zac.util.log.PolicyModuleDeploymentStarted
import nl.info.zac.util.log.PolicyModulesMissing
import nl.info.zac.util.log.PolicyRedeploymentFailed
import org.eclipse.microprofile.rest.client.inject.RestClient
import java.time.Duration
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Deploys the policies to OPA when ZAC starts, and again when OPA lost them, for example because its container
 * restarted: every [CHECK_INTERVAL] and at once when an OPA call reports a rule that is not configured.
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class PoliciesDeployer @Inject constructor(
    @RestClient private val opaAdminClient: OpaAdminClient
) {
    companion object {
        private const val POLICIES_FOLDER_NAME = "policies"
        private const val POLICIES_FILE_NAME = "policies"
        private const val POLICIES_FILE_EXTENSION = ".rego"
        private val LOG = ZacLogger.getLogger(PoliciesDeployer::class)

        /**
         * The module that ZAC deploys last, so when it is present, every module is.
         */
        const val LAST_MODULE_ID = "screen-event-ontvangers"
        val CHECK_INTERVAL: Duration = Duration.ofSeconds(30)
        val MIN_REDEPLOY_INTERVAL: Duration = Duration.ofSeconds(10)
    }

    sealed interface PoliciesStatus {
        data object NotChecked : PoliciesStatus
        data object Deployed : PoliciesStatus
        data object Missing : PoliciesStatus
        data class Unreachable(val error: String?) : PoliciesStatus
    }

    @Volatile
    private var policiesStatus: PoliciesStatus = PoliciesStatus.NotChecked

    private lateinit var executor: ScheduledExecutorService
    private val isRedeployRequested = AtomicBoolean(false)
    private val lastRedeployNanos = AtomicLong(Long.MIN_VALUE)
    internal var nanoTime: () -> Long = System::nanoTime

    fun onStartup(@Observes @Initialized(ApplicationScoped::class) @Suppress("UNUSED_PARAMETER") event: Any) =
        deployPolicies()

    @PostConstruct
    fun start() {
        executor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "policies-deployer").apply { isDaemon = true }
        }
        executor.scheduleWithFixedDelay(
            ::redeployWhenMissing,
            CHECK_INTERVAL.toSeconds(),
            CHECK_INTERVAL.toSeconds(),
            TimeUnit.SECONDS
        )
    }

    @PreDestroy
    fun stop() {
        if (this::executor.isInitialized) {
            executor.shutdownNow()
        }
    }

    /**
     * @return the outcome of the last deployment or periodic check, so that a caller never waits for an OPA that hangs
     */
    fun policiesStatus(): PoliciesStatus = policiesStatus

    /**
     * @return whether OPA has the policies of ZAC; throws when OPA cannot be reached
     */
    fun arePoliciesDeployed(): Boolean =
        try {
            opaAdminClient.policyRead(LAST_MODULE_ID).use { it.status == Response.Status.OK.statusCode }
        } catch (webApplicationException: WebApplicationException) {
            if (webApplicationException.response.status == Response.Status.NOT_FOUND.statusCode) {
                false
            } else {
                throw webApplicationException
            }
        }

    /**
     * Redeploys the policies in the background, at most once per [MIN_REDEPLOY_INTERVAL], so that the requests
     * that find a rule missing do not each deploy them again.
     */
    fun requestRedeploy() {
        val now = nanoTime()
        val lastRedeploy = lastRedeployNanos.get()
        val isTooSoon = lastRedeploy != Long.MIN_VALUE && now - lastRedeploy < MIN_REDEPLOY_INTERVAL.toNanos()
        if (isTooSoon || !isRedeployRequested.compareAndSet(false, true)) return
        lastRedeployNanos.set(now)
        try {
            executor.execute {
                try {
                    redeploy()
                } finally {
                    isRedeployRequested.set(false)
                }
            }
        } catch (rejectedExecutionException: RejectedExecutionException) {
            isRedeployRequested.set(false)
            LOG.fine(PolicyRedeploymentFailed, rejectedExecutionException)
        }
    }

    /**
     * Runs on the scheduler thread, where an exception that escapes would cancel all later checks.
     */
    @Suppress("TooGenericExceptionCaught")
    internal fun redeployWhenMissing() {
        try {
            if (arePoliciesDeployed()) {
                policiesStatus = PoliciesStatus.Deployed
            } else {
                policiesStatus = PoliciesStatus.Missing
                LOG.warning(PolicyModulesMissing(moduleId = LAST_MODULE_ID))
                deployPolicies()
            }
        } catch (runtimeException: RuntimeException) {
            policiesStatus = PoliciesStatus.Unreachable(runtimeException.message)
            LOG.warning(PolicyRedeploymentFailed, runtimeException)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun redeploy() {
        try {
            deployPolicies()
        } catch (runtimeException: RuntimeException) {
            policiesStatus = PoliciesStatus.Unreachable(runtimeException.message)
            LOG.warning(PolicyRedeploymentFailed, runtimeException)
        }
    }

    private fun deployPolicies() {
        javaClass.classLoader.readNonBlankResourceLines("$POLICIES_FOLDER_NAME/$POLICIES_FILE_NAME")
            .forEach(::deployPolicy)
        policiesStatus = PoliciesStatus.Deployed
    }

    private fun deployPolicy(policyFileName: String) {
        val policy = javaClass.classLoader.readResourceBytes("$POLICIES_FOLDER_NAME/$policyFileName").decodeToString()
        val moduleId = policyFileName.substringBefore(POLICIES_FILE_EXTENSION)
        LOG.info(PolicyModuleDeploymentStarted(moduleId = moduleId))
        opaAdminClient.policyUpdate(moduleId, policy).use { }
    }
}
