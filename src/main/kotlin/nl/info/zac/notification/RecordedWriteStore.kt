/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import java.time.Instant

/**
 * Keeps the writes of [NotificationEchoCorrelation] for a limited time and up to a limited number. [now] is the time
 * by which an implementation removes the writes that are too old.
 */
interface RecordedWriteStore {
    fun add(write: RecordedWrite, now: Instant)

    /**
     * The writes to the resource with [resourceKey] that are still kept.
     */
    fun find(resourceKey: Pair<String, Action>, now: Instant): List<RecordedWrite>

    /**
     * Removes [write], so that it matches one notification only.
     *
     * @return false when it was no longer kept, for example because another notification already matched it
     */
    fun remove(write: RecordedWrite): Boolean
}
