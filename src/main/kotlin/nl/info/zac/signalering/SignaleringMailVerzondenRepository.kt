/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.signalering

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.persistence.EntityManager
import jakarta.transaction.Transactional
import jakarta.transaction.Transactional.TxType.REQUIRED
import jakarta.transaction.Transactional.TxType.REQUIRES_NEW
import jakarta.transaction.Transactional.TxType.SUPPORTS
import nl.info.zac.database.flyway.FlywayIntegrator.Companion.SCHEMA
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.security.MessageDigest
import java.time.Duration
import java.util.HexFormat

/**
 * Records the signalering e-mails that a change in another system caused, so that the same change sends its e-mail
 * once, also when ZAC handles its notification more than once.
 */
@ApplicationScoped
@Transactional(SUPPORTS)
@NoArgConstructor
@AllOpen
class SignaleringMailVerzondenRepository @Inject constructor(
    private val entityManager: EntityManager
) {
    companion object {
        private const val TABLE = "$SCHEMA.signalering_mail_verzonden"

        fun key(vararg parts: String?): String =
            HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(parts.joinToString("\u0000") { it.orEmpty() }.toByteArray())
            )
    }

    /**
     * Commits in its own transaction, so that a concurrent handling of the same change sees the record at once.
     *
     * @return `true` if the e-mail was not recorded yet and the caller must send it
     */
    @Transactional(REQUIRES_NEW)
    fun recordIfAbsent(key: String): Boolean =
        entityManager.createNativeQuery("INSERT INTO $TABLE (sleutel) VALUES (:key) ON CONFLICT (sleutel) DO NOTHING")
            .setParameter("key", key)
            .executeUpdate() > 0

    @Transactional(REQUIRES_NEW)
    fun remove(key: String) {
        entityManager.createNativeQuery("DELETE FROM $TABLE WHERE sleutel = :key")
            .setParameter("key", key)
            .executeUpdate()
    }

    @Transactional(REQUIRED)
    fun removeOlderThan(age: Duration): Int =
        entityManager.createNativeQuery(
            "DELETE FROM $TABLE WHERE verzonden_op < now() - make_interval(secs => :seconds)"
        )
            .setParameter("seconds", age.seconds.toDouble())
            .executeUpdate()
}
