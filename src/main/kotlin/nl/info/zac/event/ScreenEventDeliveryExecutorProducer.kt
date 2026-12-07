/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.event

import jakarta.annotation.Resource
import jakarta.enterprise.concurrent.ManagedExecutorService
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.inject.Produces
import nl.info.zac.util.AllOpen
import java.util.concurrent.Executor

/**
 * Delivering a screen event reads Open Zaak and asks OPA, which can block. It runs on a managed executor of its own,
 * configured in `configure-wildfly.cli` with a bounded queue, so that it does not hold up the signaleringen and
 * background jobs, which run on the shared executor of asynchronous CDI events, and so that a slow Open Zaak or OPA
 * cannot fill the heap with waiting events.
 *
 * A resource cannot be injected through a constructor, so it is produced here for constructor injection.
 */
@ApplicationScoped
@AllOpen
class ScreenEventDeliveryExecutorProducer {
    companion object {
        const val SCREEN_EVENT_DELIVERY_EXECUTOR_JNDI_NAME = "java:jboss/ee/concurrency/executor/screen-events"
    }

    @Resource(lookup = SCREEN_EVENT_DELIVERY_EXECUTOR_JNDI_NAME)
    private lateinit var managedExecutorService: ManagedExecutorService

    @Produces
    @ScreenEventDeliveryExecutor
    fun screenEventDeliveryExecutor(): Executor = managedExecutorService
}
