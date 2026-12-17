/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.json.Json
import jakarta.json.JsonString
import jakarta.persistence.EntityManager
import jakarta.persistence.Tuple
import jakarta.transaction.Transactional
import jakarta.transaction.Transactional.TxType.REQUIRED
import jakarta.transaction.Transactional.TxType.REQUIRES_NEW
import jakarta.transaction.Transactional.TxType.SUPPORTS
import nl.info.zac.database.flyway.FlywayIntegrator.Companion.SCHEMA
import nl.info.zac.notification.Action
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.handler.ChangeEventHandlerName
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.io.StringReader
import java.net.URI
import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.UUID

/**
 * Stores the received notifications and the state of their handlers. Every statement is a native one, because each
 * step is an insert or update that must be atomic among ZAC instances, which JPA cannot express. Each write commits
 * in its own transaction, so that a failing handler never rolls back the record of another step.
 */
@ApplicationScoped
@Transactional(SUPPORTS)
@NoArgConstructor
@AllOpen
@Suppress("TooManyFunctions")
class ReceivedNotificationRepository @Inject constructor(
    private val entityManager: EntityManager
) {
    companion object {
        private const val TABLE = "$SCHEMA.ontvangen_notificatie"
        private const val HANDLER_TABLE = "$SCHEMA.ontvangen_notificatie_handler"
        private const val LAST_ERROR_MAX_LENGTH = 1000

        /**
         * Keeps the number of bind parameters of one statement far below the PostgreSQL limit of 32767.
         */
        private const val RESET_FAILED_HANDLERS_CHUNK_SIZE = 1000

        /**
         * The columns of a notification that make it due at once, with a fresh number of attempts.
         */
        private const val SCHEDULE_AGAIN =
            "status = 'TE_VERWERKEN', pogingen = 0, volgende_poging_op = now(), vergrendeld_tot = NULL, " +
                "vergrendeld_door = NULL"

        /**
         * Inserts a new delivery, or schedules again one that failed for good; a delivery that is handled or that
         * will be is left as it is, and then the statement returns no row. `xmax = 0` holds for an inserted row.
         * A delivery that is scheduled again counts as received now, so that the retention of a handled notification
         * runs from its latest delivery.
         */
        private const val STORE_QUERY = """
            INSERT INTO $TABLE (bron, bericht_id, vorm, wijzigingssleutel, kanaal, hoofd_object, resource, resource_url,
                                actie, aanmaakdatum, kenmerken, status)
            VALUES (:source, :messageId, :form, :changeKey, :channel, :mainResourceUrl, :resource, :resourceUrl,
                    :action, :creationDateTime, CAST(:properties AS JSONB), :status)
            ON CONFLICT (bron, bericht_id) DO UPDATE
            SET $SCHEDULE_AGAIN, ontvangen_op = now()
            WHERE ontvangen_notificatie.status = 'MISLUKT'
            RETURNING id_ontvangen_notificatie, xmax = 0
        """

        /**
         * Serialises the deliveries of one change among ZAC instances until the transaction ends, so that a classic
         * notification and its CloudEvent twin that arrive at the same time are paired instead of both handled.
         */
        private const val LOCK_CHANGE_KEY_QUERY = """
            SELECT count(*) FROM (SELECT pg_advisory_xact_lock(hashtextextended(:changeKey, 0))) AS change_key_lock
        """

        /**
         * The oldest delivery of the same change in the other form that is not paired yet: not a twin itself and no
         * twin of another delivery. Pairing one to one keeps two changes in the same second apart. A twin whose
         * original was removed has no `tweeling_van` any more, so its status excludes it.
         */
        private const val FIND_TWIN_QUERY = """
            SELECT candidate.id_ontvangen_notificatie FROM $TABLE candidate
            WHERE candidate.wijzigingssleutel = :changeKey
              AND candidate.vorm <> :form
              AND candidate.id_ontvangen_notificatie <> :id
              AND candidate.tweeling_van IS NULL
              AND candidate.status <> 'TWEELING'
              AND NOT EXISTS (
                  SELECT 1 FROM $TABLE twin WHERE twin.tweeling_van = candidate.id_ontvangen_notificatie
              )
            ORDER BY candidate.id_ontvangen_notificatie
            LIMIT 1
        """

        private const val SELECT_NOTIFICATION = """
            SELECT id_ontvangen_notificatie, kanaal, hoofd_object, resource, resource_url, actie, aanmaakdatum,
                   CAST(kenmerken AS TEXT) AS kenmerken, vorm, status, pogingen, ontvangen_op, laatste_poging_op
            FROM $TABLE
        """

        private const val CLAIM_QUERY = """
            UPDATE $TABLE
            SET vergrendeld_tot = now() + make_interval(secs => :leaseSeconds), vergrendeld_door = CAST(:token AS UUID)
            WHERE id_ontvangen_notificatie IN (
                SELECT id_ontvangen_notificatie FROM $TABLE
                WHERE status = 'TE_VERWERKEN' AND volgende_poging_op <= now()
                  AND (vergrendeld_tot IS NULL OR vergrendeld_tot < now())
                ORDER BY id_ontvangen_notificatie
                LIMIT 1
                FOR UPDATE SKIP LOCKED
            )
            RETURNING id_ontvangen_notificatie
        """

        /**
         * Holds when the notification is still claimed with the lease token. `FOR SHARE` makes a claim by another
         * instance wait until the write that checks it is done.
         */
        private const val CLAIMED_WITH_TOKEN = """
            EXISTS (
                SELECT 1 FROM $TABLE
                WHERE id_ontvangen_notificatie = :id AND vergrendeld_door = CAST(:token AS UUID)
                FOR SHARE
            )
        """
    }

    @Transactional(REQUIRES_NEW)
    fun store(
        identity: DeliveryIdentity,
        changeEvent: ChangeEvent,
        changeKey: String,
        handlers: List<ChangeEventHandlerName>
    ): StoreOutcome {
        entityManager.createNativeQuery(LOCK_CHANGE_KEY_QUERY).setParameter("changeKey", changeKey).singleResult
        val row = insertOrScheduleAgain(identity, changeEvent, changeKey, handlers)
            ?: return scheduleOriginalAgainWhenTwin(identity)
        val id = (row[0] as Number).toLong()
        val isInserted = row[1] as Boolean
        val twinOf = if (isInserted) findUnpairedTwin(id, changeKey, identity.form) else null
        return when {
            !isInserted -> {
                resetFailedHandlers(id)
                StoreOutcome.SCHEDULED_AGAIN
            }
            twinOf != null -> {
                markAsTwin(id, twinOf)
                if (scheduleAgainWhenFailed(twinOf)) StoreOutcome.SCHEDULED_AGAIN else StoreOutcome.TWIN
            }
            handlers.isEmpty() -> StoreOutcome.STORED_WITHOUT_HANDLERS
            else -> {
                handlers.forEach { insertHandler(id, it) }
                StoreOutcome.STORED
            }
        }
    }

    private fun insertOrScheduleAgain(
        identity: DeliveryIdentity,
        changeEvent: ChangeEvent,
        changeKey: String,
        handlers: List<ChangeEventHandlerName>
    ): Array<*>? = entityManager.createNativeQuery(STORE_QUERY)
        .setParameter("source", identity.source)
        .setParameter("messageId", identity.messageId)
        .setParameter("form", identity.form.name)
        .setParameter("changeKey", changeKey)
        .setParameter("channel", changeEvent.channel.name)
        .setParameter("mainResourceUrl", changeEvent.mainResourceUrl.toString())
        .setParameter("resource", changeEvent.resource.name)
        .setParameter("resourceUrl", changeEvent.resourceUrl.toString())
        .setParameter("action", changeEvent.action.name)
        .setParameter("creationDateTime", changeEvent.creationDateTime.toOffsetDateTime())
        .setParameter("properties", changeEvent.properties.toJson())
        .setParameter(
            "status",
            if (handlers.isEmpty()) ReceivedNotificationStatus.VERWERKT.name else ReceivedNotificationStatus.TE_VERWERKEN.name
        )
        .resultList
        .singleOrNull() as Array<*>?

    private fun findUnpairedTwin(id: Long, changeKey: String, form: NotificationForm): Long? =
        entityManager.createNativeQuery(FIND_TWIN_QUERY)
            .setParameter("changeKey", changeKey)
            .setParameter("form", form.name)
            .setParameter("id", id)
            .resultList
            .singleOrNull()
            ?.let { (it as Number).toLong() }

    private fun markAsTwin(id: Long, twinOf: Long) {
        entityManager.createNativeQuery(
            "UPDATE $TABLE SET status = 'TWEELING', tweeling_van = :twinOf WHERE id_ontvangen_notificatie = :id"
        )
            .setParameter("twinOf", twinOf)
            .setParameter("id", id)
            .executeUpdate()
    }

    /**
     * A delivery that was received before and stored as a twin is, like the twin itself, a new delivery of the change
     * of its original.
     */
    private fun scheduleOriginalAgainWhenTwin(identity: DeliveryIdentity): StoreOutcome {
        val twinOf = entityManager.createNativeQuery(
            "SELECT tweeling_van FROM $TABLE WHERE bron = :source AND bericht_id = :messageId AND status = 'TWEELING'"
        )
            .setParameter("source", identity.source)
            .setParameter("messageId", identity.messageId)
            .resultList
            .singleOrNull()
            ?.let { (it as Number).toLong() }
        return if (twinOf != null && scheduleAgainWhenFailed(twinOf)) {
            StoreOutcome.SCHEDULED_AGAIN
        } else {
            StoreOutcome.ALREADY_RECEIVED
        }
    }

    /**
     * A twin of a notification that failed for good is a new delivery of the same change, so it schedules that
     * notification again, as a delivery of the notification itself does.
     */
    private fun scheduleAgainWhenFailed(id: Long): Boolean {
        val isScheduledAgain = entityManager.createNativeQuery(
            "UPDATE $TABLE SET $SCHEDULE_AGAIN WHERE id_ontvangen_notificatie = :id AND status = 'MISLUKT'"
        )
            .setParameter("id", id)
            .executeUpdate() == 1
        if (isScheduledAgain) {
            resetFailedHandlers(id)
        }
        return isScheduledAgain
    }

    /**
     * Claims the first notification that is due, with a lease, so that no other ZAC instance handles it while this one
     * does. The lease expires when this instance stops before it finishes it.
     *
     * @return the claimed notification, or `null` when none is due
     */
    @Transactional(REQUIRES_NEW)
    fun claimNext(lease: Duration): NotificationClaim? {
        val token = UUID.randomUUID()
        return entityManager.createNativeQuery(CLAIM_QUERY)
            .setParameter("leaseSeconds", lease.seconds.toDouble())
            .setParameter("token", token.toString())
            .resultList
            .singleOrNull()
            ?.let { NotificationClaim(id = (it as Number).toLong(), token = token) }
    }

    /**
     * Extends the lease of [claim] by [lease] from now.
     *
     * @return `false` when another instance claimed the notification after the lease of [claim] expired
     */
    @Transactional(REQUIRES_NEW)
    fun renewLease(claim: NotificationClaim, lease: Duration): Boolean =
        entityManager.createNativeQuery(
            """
            UPDATE $TABLE SET vergrendeld_tot = now() + make_interval(secs => :leaseSeconds)
            WHERE id_ontvangen_notificatie = :id AND vergrendeld_door = CAST(:token AS UUID)
            """
        )
            .setParameter("leaseSeconds", lease.seconds.toDouble())
            .setParameter("id", claim.id)
            .setParameter("token", claim.token.toString())
            .executeUpdate() == 1

    /**
     * @throws UnreadableReceivedNotificationException when the stored notification holds a value that cannot be mapped
     */
    fun find(id: Long): ReceivedNotification? =
        entityManager.createNativeQuery(
            "$SELECT_NOTIFICATION WHERE id_ontvangen_notificatie = :id",
            Tuple::class.java
        )
            .setParameter("id", id)
            .resultList
            .singleOrNull()
            ?.let { toReceivedNotification(it as Tuple, listHandlers(id)) }

    /**
     * The notifications that failed for good, the last attempt first. A notification that cannot be mapped is listed
     * with its values as stored instead of failing the whole list.
     */
    fun listFailed(offset: Int, limit: Int): List<FailedNotification> =
        entityManager.createNativeQuery(
            """
            $SELECT_NOTIFICATION WHERE status = 'MISLUKT'
            ORDER BY laatste_poging_op DESC NULLS LAST, id_ontvangen_notificatie DESC
            OFFSET :offset LIMIT :limit
            """,
            Tuple::class.java
        )
            .setParameter("offset", offset)
            .setParameter("limit", limit)
            .resultList
            .map { it as Tuple }
            .let { rows ->
                val storedHandlersById = listStoredHandlers(rows.map { it.id() })
                rows.map { toFailedNotification(it, storedHandlersById[it.id()].orEmpty()) }
            }

    private fun toFailedNotification(
        row: Tuple,
        storedHandlers: List<FailedNotification.StoredHandler>
    ): FailedNotification {
        val id = row.id()
        return try {
            FailedNotification.Readable(toReceivedNotification(row, toHandlerStates(id, storedHandlers)))
        } catch (_: UnreadableReceivedNotificationException) {
            FailedNotification.Unreadable(
                id = id,
                form = row["vorm"] as String,
                channel = row["kanaal"] as String,
                resource = row["resource"] as String,
                action = row["actie"] as String,
                mainResourceUrl = row["hoofd_object"] as String,
                resourceUrl = row["resource_url"] as String,
                creationDateTime = row["aanmaakdatum"].toZonedDateTime(),
                receivedAt = row["ontvangen_op"].toZonedDateTime(),
                lastAttemptAt = row["laatste_poging_op"]?.toZonedDateTime(),
                attempts = (row["pogingen"] as Number).toInt(),
                handlers = storedHandlers
            )
        }
    }

    /**
     * The handlers of the notifications with [ids] as stored, in one query for all of them.
     */
    private fun listStoredHandlers(ids: List<Long>): Map<Long, List<FailedNotification.StoredHandler>> =
        if (ids.isEmpty()) {
            emptyMap()
        } else {
            entityManager.createNativeQuery(
                """
                SELECT id_ontvangen_notificatie, handler, status, pogingen, laatste_fout FROM $HANDLER_TABLE
                WHERE id_ontvangen_notificatie IN (:ids) ORDER BY id_ontvangen_notificatie, handler
                """
            )
                .setParameter("ids", ids)
                .resultList
                .map { it as Array<*> }
                .groupBy(
                    keySelector = { (it[0] as Number).toLong() },
                    valueTransform = {
                        FailedNotification.StoredHandler(
                            code = it[1] as String,
                            status = it[2] as String,
                            attempts = (it[3] as Number).toInt(),
                            lastError = it[4] as String?
                        )
                    }
                )
        }

    fun countFailed(): Long =
        (entityManager.createNativeQuery("SELECT count(*) FROM $TABLE WHERE status = 'MISLUKT'").singleResult as Number)
            .toLong()

    /**
     * Schedules a notification that failed for good again, with a fresh number of attempts; only its failed handlers
     * run again. A notification that cannot be mapped is not scheduled, because it would fail again at once.
     */
    @Transactional(REQUIRES_NEW)
    fun scheduleFailedAgain(id: Long): ScheduleAgainOutcome {
        val notification = try {
            find(id)
        } catch (_: UnreadableReceivedNotificationException) {
            return ScheduleAgainOutcome.UNREADABLE
        }
        return when {
            notification == null -> ScheduleAgainOutcome.NOT_FOUND
            scheduleAgainWhenFailed(id) -> ScheduleAgainOutcome.SCHEDULED_AGAIN
            else -> ScheduleAgainOutcome.NOT_FAILED
        }
    }

    /**
     * Schedules every notification that failed for good again, as [scheduleFailedAgain] does for one. A notification
     * that cannot be read is scheduled too and fails again at once, so its handlers keep their stored status.
     */
    @Transactional(REQUIRES_NEW)
    fun scheduleAllFailedAgain(): Int {
        val scheduledIds = entityManager.createNativeQuery(
            "UPDATE $TABLE SET $SCHEDULE_AGAIN WHERE status = 'MISLUKT' RETURNING id_ontvangen_notificatie"
        )
            .resultList
            .map { (it as Number).toLong() }
        scheduledIds.chunked(RESET_FAILED_HANDLERS_CHUNK_SIZE).forEach { ids -> resetFailedHandlers(readableIds(ids)) }
        return scheduledIds.size
    }

    private fun readableIds(ids: List<Long>): List<Long> {
        val storedHandlersById = listStoredHandlers(ids)
        return entityManager.createNativeQuery(
            "$SELECT_NOTIFICATION WHERE id_ontvangen_notificatie IN (:ids)",
            Tuple::class.java
        )
            .setParameter("ids", ids)
            .resultList
            .map { it as Tuple }
            .filter { toFailedNotification(it, storedHandlersById[it.id()].orEmpty()) is FailedNotification.Readable }
            .map { it.id() }
    }

    /**
     * @return `false` when another instance claimed the notification after the lease of [claim] expired
     */
    @Transactional(REQUIRES_NEW)
    fun recordHandlerResult(claim: NotificationClaim, handler: ChangeEventHandlerName, error: Throwable?): Boolean =
        entityManager.createNativeQuery(
            """
            UPDATE $HANDLER_TABLE
            SET status = :status, pogingen = pogingen + 1, laatste_poging_op = now(), laatste_fout = :lastError
            WHERE id_ontvangen_notificatie = :id AND handler = :handler AND $CLAIMED_WITH_TOKEN
            """
        )
            .setParameter("status", if (error == null) HandlerStatus.GESLAAGD.name else HandlerStatus.MISLUKT.name)
            .setParameter("lastError", error?.let { it::class.qualifiedName?.take(LAST_ERROR_MAX_LENGTH) })
            .setParameter("id", claim.id)
            .setParameter("token", claim.token.toString())
            .setParameter("handler", handler.code)
            .executeUpdate() == 1

    /**
     * Ends an attempt: sets the [status] of the notification, counts the attempt, releases the lease and, for a
     * notification that is still to be handled, schedules the next attempt after [retryDelay].
     *
     * @return `false` when another instance claimed the notification after the lease of [claim] expired
     */
    @Transactional(REQUIRES_NEW)
    fun finishAttempt(
        claim: NotificationClaim,
        status: ReceivedNotificationStatus,
        retryDelay: Duration = Duration.ZERO
    ): Boolean =
        entityManager.createNativeQuery(
            """
            UPDATE $TABLE
            SET status = :status, pogingen = pogingen + 1, laatste_poging_op = now(),
                volgende_poging_op = now() + make_interval(secs => :retryDelaySeconds), vergrendeld_tot = NULL,
                vergrendeld_door = NULL
            WHERE id_ontvangen_notificatie = :id AND vergrendeld_door = CAST(:token AS UUID)
            """
        )
            .setParameter("status", status.name)
            .setParameter("retryDelaySeconds", retryDelay.seconds.toDouble())
            .setParameter("id", claim.id)
            .setParameter("token", claim.token.toString())
            .executeUpdate() == 1

    /**
     * Marks a notification that cannot be read as failed for good and releases its lease. It keeps the time of its
     * first failure as its last attempt, so that handling it again, which fails at once, does not extend its retention.
     */
    @Transactional(REQUIRES_NEW)
    fun failUnreadable(claim: NotificationClaim) {
        entityManager.createNativeQuery(
            """
            UPDATE $TABLE
            SET status = 'MISLUKT', pogingen = pogingen + 1, laatste_poging_op = COALESCE(laatste_poging_op, now()),
                vergrendeld_tot = NULL, vergrendeld_door = NULL
            WHERE id_ontvangen_notificatie = :id AND vergrendeld_door = CAST(:token AS UUID)
            """
        )
            .setParameter("id", claim.id)
            .setParameter("token", claim.token.toString())
            .executeUpdate()
    }

    /**
     * Removes the notifications that were received longer than [handledRetention] ago and are no longer to be
     * handled, except the failed ones, which stay for [failedRetention] after their last attempt so that a beheerder
     * can have them handled again.
     */
    @Transactional(REQUIRED)
    fun removeExpired(handledRetention: Duration, failedRetention: Duration): Int =
        entityManager.createNativeQuery(
            """
            DELETE FROM $TABLE
            WHERE (status IN ('VERWERKT', 'TWEELING') AND ontvangen_op < now() - make_interval(secs => :handledSeconds))
               OR (status = 'MISLUKT' AND laatste_poging_op < now() - make_interval(secs => :failedSeconds))
            """
        )
            .setParameter("handledSeconds", handledRetention.seconds.toDouble())
            .setParameter("failedSeconds", failedRetention.seconds.toDouble())
            .executeUpdate()

    private fun insertHandler(id: Long, handler: ChangeEventHandlerName) {
        entityManager.createNativeQuery(
            "INSERT INTO $HANDLER_TABLE (id_ontvangen_notificatie, handler, status) VALUES (:id, :handler, 'TE_VERWERKEN')"
        )
            .setParameter("id", id)
            .setParameter("handler", handler.code)
            .executeUpdate()
    }

    private fun resetFailedHandlers(id: Long) = resetFailedHandlers(listOf(id))

    private fun resetFailedHandlers(ids: List<Long>) {
        if (ids.isEmpty()) return
        entityManager.createNativeQuery(
            """
            UPDATE $HANDLER_TABLE SET status = 'TE_VERWERKEN', pogingen = 0
            WHERE id_ontvangen_notificatie IN (:ids) AND status = 'MISLUKT'
            """
        )
            .setParameter("ids", ids)
            .executeUpdate()
    }

    private fun listHandlers(id: Long): List<HandlerState> =
        toHandlerStates(id, listStoredHandlers(listOf(id))[id].orEmpty())

    private fun toHandlerStates(id: Long, storedHandlers: List<FailedNotification.StoredHandler>): List<HandlerState> =
        mappedOrUnreadable(id) {
            storedHandlers.map {
                HandlerState(
                    name = ChangeEventHandlerName.fromCode(it.code),
                    status = HandlerStatus.valueOf(it.status),
                    attempts = it.attempts,
                    lastError = it.lastError
                )
            }
        }

    private fun toReceivedNotification(row: Tuple, handlers: List<HandlerState>): ReceivedNotification {
        val id = (row["id_ontvangen_notificatie"] as Number).toLong()
        return mappedOrUnreadable(id) {
            ReceivedNotification(
                id = id,
                changeEvent = ChangeEvent(
                    channel = Channel.valueOf(row["kanaal"] as String),
                    mainResourceUrl = URI(row["hoofd_object"] as String),
                    resource = Resource.valueOf(row["resource"] as String),
                    resourceUrl = URI(row["resource_url"] as String),
                    action = Action.valueOf(row["actie"] as String),
                    creationDateTime = row["aanmaakdatum"].toZonedDateTime(),
                    properties = (row["kenmerken"] as String).toProperties()
                ),
                form = NotificationForm.valueOf(row["vorm"] as String),
                status = ReceivedNotificationStatus.valueOf(row["status"] as String),
                attempts = (row["pogingen"] as Number).toInt(),
                receivedAt = row["ontvangen_op"].toZonedDateTime(),
                lastAttemptAt = row["laatste_poging_op"]?.toZonedDateTime(),
                handlers = handlers
            )
        }
    }
}

private fun Tuple.id() = (this["id_ontvangen_notificatie"] as Number).toLong()

/**
 * Maps a stored value with [mapping]. [ChangeEventHandlerName.fromCode] throws a [NoSuchElementException] and an enum
 * `valueOf` an [IllegalArgumentException] for a value that this version of ZAC does not know.
 */
private fun <T> mappedOrUnreadable(id: Long, mapping: () -> T): T =
    try {
        mapping()
    } catch (noSuchElementException: NoSuchElementException) {
        throw UnreadableReceivedNotificationException(id, noSuchElementException)
    } catch (illegalArgumentException: IllegalArgumentException) {
        throw UnreadableReceivedNotificationException(id, illegalArgumentException)
    }

private fun Map<String, String>.toJson() =
    Json.createObjectBuilder().apply { forEach { (key, value) -> add(key, value) } }.build().toString()

private fun String.toProperties(): Map<String, String> =
    Json.createReader(StringReader(this)).use { reader ->
        reader.readObject().mapNotNull { (key, value) -> (value as? JsonString)?.let { key to it.string } }.toMap()
    }

/**
 * Hibernate gives a `TIMESTAMP WITH TIME ZONE` of a native query as an [java.time.Instant] or an [OffsetDateTime],
 * depending on its configuration.
 */
private fun Any?.toZonedDateTime(): ZonedDateTime =
    when (this) {
        is OffsetDateTime -> toZonedDateTime()
        is java.time.Instant -> atZone(ZoneOffset.UTC)
        is java.sql.Timestamp -> toInstant().atZone(ZoneOffset.UTC)
        is ZonedDateTime -> this
        else -> error("Unexpected timestamp type ${this?.let { it::class.qualifiedName }}")
    }
