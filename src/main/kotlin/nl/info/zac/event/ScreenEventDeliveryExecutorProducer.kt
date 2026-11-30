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
 * Delivering a screen event reads Open Zaak and asks OPA, which can block. It runs on the default managed executor
 * of the application server, so that it does not hold up the signaleringen and background jobs, which run on the
 * shared executor of asynchronous CDI events.
 *
 * A resource cannot be injected through a constructor, so it is produced here for constructor injection.
 */
@ApplicationScoped
@AllOpen
class ScreenEventDeliveryExecutorProducer {
    @Resource(lookup = "java:comp/DefaultManagedExecutorService")
    private lateinit var managedExecutorService: ManagedExecutorService

    @Produces
    @ScreenEventDeliveryExecutor
    fun screenEventDeliveryExecutor(): Executor = managedExecutorService
}
