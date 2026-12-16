/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

import io.mockk.mockk
import jakarta.persistence.PersistenceException
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.handler.ChangeEventHandlerName
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

/**
 * Keeps the received notifications in memory, with the semantics of [ReceivedNotificationRepository] apart from the
 * pairing of twins, for unit tests that run [NotificationProcessor] without a database. Time stands still unless a test
 * moves [now].
 */
class InMemoryReceivedNotificationRepository : ReceivedNotificationRepository(mockk()) {
    private data class Row(
        val identity: DeliveryIdentity,
        var notification: ReceivedNotification,
        var nextAttemptAt: Instant,
        var leaseUntil: Instant? = null,
        var leaseToken: UUID? = null
    )

    var now: Instant = Instant.parse("2026-01-01T12:00:00Z")
    private val rows = mutableListOf<Row>()

    val notifications: List<ReceivedNotification> get() = rows.map { it.notification }

    /**
     * The ids of the notifications whose row cannot be read, as when it holds a code that ZAC no longer knows.
     */
    val unreadableIds = mutableSetOf<Long>()

    /**
     * The ids of the notifications whose next read fails in the database.
     */
    val databaseFailureIds = mutableSetOf<Long>()

    /**
     * The number of next attempts whose end fails in the database, as when ZAC stops before it ends an attempt.
     */
    var finishAttemptFailuresLeft = 0

    private fun claimedRow(claim: NotificationClaim) =
        rows.singleOrNull { it.notification.id == claim.id && it.leaseToken == claim.token }

    fun nextAttemptAt(id: Long) = rows.single { it.notification.id == id }.nextAttemptAt

    override fun store(
        identity: DeliveryIdentity,
        changeEvent: ChangeEvent,
        changeKey: String,
        handlers: List<ChangeEventHandlerName>
    ): StoreOutcome {
        val existing = rows.singleOrNull { it.identity == identity }
        return when {
            existing == null -> insert(identity, changeEvent, handlers)
            existing.notification.status == ReceivedNotificationStatus.MISLUKT -> {
                existing.notification = existing.notification.copy(receivedAt = now.atZone(ZoneOffset.UTC))
                scheduleAgain(existing)
            }
            else -> StoreOutcome.ALREADY_RECEIVED
        }
    }

    private fun insert(
        identity: DeliveryIdentity,
        changeEvent: ChangeEvent,
        handlers: List<ChangeEventHandlerName>
    ): StoreOutcome {
        val status = when {
            handlers.isEmpty() -> ReceivedNotificationStatus.VERWERKT
            else -> ReceivedNotificationStatus.TE_VERWERKEN
        }
        rows += Row(
            identity = identity,
            notification = ReceivedNotification(
                id = rows.size + 1L,
                changeEvent = changeEvent,
                form = identity.form,
                status = status,
                attempts = 0,
                receivedAt = now.atZone(ZoneOffset.UTC),
                lastAttemptAt = null,
                handlers = handlers.map { HandlerState(it, HandlerStatus.TE_VERWERKEN, 0) }
            ),
            nextAttemptAt = now
        )
        return when (status) {
            ReceivedNotificationStatus.VERWERKT -> StoreOutcome.STORED_WITHOUT_HANDLERS
            else -> StoreOutcome.STORED
        }
    }

    private fun scheduleAgain(row: Row): StoreOutcome {
        row.notification = row.notification.copy(
            status = ReceivedNotificationStatus.TE_VERWERKEN,
            attempts = 0,
            handlers = row.notification.handlers.map {
                if (it.status == HandlerStatus.MISLUKT) it.copy(status = HandlerStatus.TE_VERWERKEN, attempts = 0) else it
            }
        )
        row.nextAttemptAt = now
        row.leaseUntil = null
        row.leaseToken = null
        return StoreOutcome.SCHEDULED_AGAIN
    }

    override fun claimNext(lease: Duration): NotificationClaim? =
        rows.firstOrNull {
            it.notification.status == ReceivedNotificationStatus.TE_VERWERKEN &&
                !it.nextAttemptAt.isAfter(now) &&
                (it.leaseUntil == null || it.leaseUntil!!.isBefore(now))
        }?.let { row ->
            row.leaseUntil = now.plus(lease)
            row.leaseToken = UUID.randomUUID()
            NotificationClaim(row.notification.id, row.leaseToken!!)
        }

    override fun renewLease(claim: NotificationClaim, lease: Duration): Boolean {
        val row = claimedRow(claim) ?: return false
        row.leaseUntil = now.plus(lease)
        return true
    }

    override fun find(id: Long): ReceivedNotification? {
        if (databaseFailureIds.remove(id)) throw PersistenceException("fakeDatabaseFailure")
        if (id in unreadableIds) {
            throw UnreadableReceivedNotificationException(id, IllegalArgumentException("fakeUnknownEnumConstant"))
        }
        return rows.singleOrNull { it.notification.id == id }?.notification
    }

    override fun recordHandlerResult(
        claim: NotificationClaim,
        handler: ChangeEventHandlerName,
        error: Throwable?
    ): Boolean {
        val row = claimedRow(claim) ?: return false
        row.notification = row.notification.copy(
            handlers = row.notification.handlers.map {
                if (it.name == handler) {
                    it.copy(
                        status = if (error == null) HandlerStatus.GESLAAGD else HandlerStatus.MISLUKT,
                        attempts = it.attempts + 1,
                        lastError = error?.let { exception -> exception::class.qualifiedName }
                    )
                } else {
                    it
                }
            }
        )
        return true
    }

    override fun finishAttempt(claim: NotificationClaim, status: ReceivedNotificationStatus, retryDelay: Duration): Boolean {
        if (finishAttemptFailuresLeft > 0) {
            finishAttemptFailuresLeft--
            throw PersistenceException("fakeDatabaseFailure")
        }
        val row = claimedRow(claim) ?: return false
        row.notification = row.notification.copy(
            status = status,
            attempts = row.notification.attempts + 1,
            lastAttemptAt = now.atZone(ZoneOffset.UTC)
        )
        row.nextAttemptAt = now.plus(retryDelay)
        row.leaseUntil = null
        row.leaseToken = null
        return true
    }

    override fun failUnreadable(claim: NotificationClaim) {
        val row = claimedRow(claim) ?: return
        row.notification = row.notification.copy(
            status = ReceivedNotificationStatus.MISLUKT,
            attempts = row.notification.attempts + 1,
            lastAttemptAt = row.notification.lastAttemptAt ?: now.atZone(ZoneOffset.UTC)
        )
        row.leaseUntil = null
        row.leaseToken = null
    }

    override fun removeExpired(handledRetention: Duration, failedRetention: Duration): Int {
        val expired = rows.filter {
            val age = Duration.between(it.notification.receivedAt.toInstant(), now)
            when (it.notification.status) {
                ReceivedNotificationStatus.VERWERKT, ReceivedNotificationStatus.TWEELING -> age > handledRetention
                ReceivedNotificationStatus.MISLUKT -> it.notification.lastAttemptAt
                    ?.let { lastAttemptAt -> Duration.between(lastAttemptAt.toInstant(), now) > failedRetention }
                    ?: false
                ReceivedNotificationStatus.TE_VERWERKEN -> false
            }
        }
        rows.removeAll(expired)
        return expired.size
    }
}
