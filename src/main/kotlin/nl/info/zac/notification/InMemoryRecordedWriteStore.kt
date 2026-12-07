/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.zac.log.Employee
import nl.info.zac.log.ZacLogger
import nl.info.zac.notification.log.NotificationEchoEvicted
import nl.info.zac.notification.log.NotificationEchoExpired
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.time.Duration
import java.time.Instant

/**
 * Keeps the recorded writes in the memory of this ZAC instance, for [recordLifetimeSeconds] and up to
 * [MAX_RECORDED_WRITES]. Every call first removes the writes that are too old.
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class InMemoryRecordedWriteStore @Inject constructor(
    @ConfigProperty(name = RECORD_LIFETIME_SECONDS_PROPERTY, defaultValue = DEFAULT_RECORD_LIFETIME_SECONDS)
    private val recordLifetimeSeconds: Long
) : RecordedWriteStore {
    companion object {
        private val LOG = ZacLogger.getLogger(InMemoryRecordedWriteStore::class)
        const val RECORD_LIFETIME_SECONDS_PROPERTY = "NOTIFICATION_ECHO_RECORD_LIFETIME_SECONDS"
        const val DEFAULT_RECORD_LIFETIME_SECONDS = "600"
        const val MAX_RECORDED_WRITES = 10_000
    }

    private val writesInOrder = LinkedHashSet<RecordedWrite>()
    private val writesByResource = HashMap<Pair<String, Action>, MutableList<RecordedWrite>>()

    @Synchronized
    override fun add(write: RecordedWrite, now: Instant) {
        removeExpired(now)
        writesInOrder.add(write)
        writesByResource.getOrPut(write.resourceKey) { mutableListOf() }.add(write)
        while (writesInOrder.size > MAX_RECORDED_WRITES) {
            writesInOrder.first().let {
                remove(it)
                LOG.info(
                    NotificationEchoEvicted(
                        actor = Employee(it.actorUsername),
                        action = it.resourceKey.second,
                        resource = it.resourceKey.first,
                        ageMs = Duration.between(it.at, now).toMillis()
                    )
                )
            }
        }
    }

    @Synchronized
    override fun find(resourceKey: Pair<String, Action>, now: Instant): List<RecordedWrite> {
        removeExpired(now)
        return writesByResource[resourceKey]?.toList().orEmpty()
    }

    @Synchronized
    override fun remove(write: RecordedWrite): Boolean {
        writesByResource.computeIfPresent(write.resourceKey) { _, writes ->
            writes.apply { remove(write) }.takeIf { it.isNotEmpty() }
        }
        return writesInOrder.remove(write)
    }

    private fun removeExpired(now: Instant) {
        val recordLifetime = Duration.ofSeconds(recordLifetimeSeconds)
        while (writesInOrder.firstOrNull()?.let { Duration.between(it.at, now) > recordLifetime } == true) {
            writesInOrder.first().let {
                remove(it)
                LOG.info(
                    NotificationEchoExpired(
                        actor = Employee(it.actorUsername),
                        action = it.resourceKey.second,
                        resource = it.resourceKey.first,
                        ageMs = Duration.between(it.at, now).toMillis()
                    )
                )
            }
        }
    }
}
