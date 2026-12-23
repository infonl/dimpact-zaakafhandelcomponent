/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import nl.info.client.zgw.drc.model.generated.EnkelvoudigInformatieObject
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.zac.identity.model.Group
import nl.info.zac.identity.model.User
import java.time.Duration
import java.util.UUID

/**
 * Data that many zoekobjecten of one reindex share. It lives as long as that reindex, so that nothing has to be
 * invalidated and other code never reads from it. A zaak or document is only kept shortly, because it can change
 * during a reindex that takes hours.
 */
class ReindexCache {
    companion object {
        private const val MAX_IDENTITIES = 10_000L
        private const val MAX_ZAKEN = 1_000L
        private const val MAX_DOCUMENTS = 2_000L
        private val ZGW_RETENTION = Duration.ofMinutes(1)
    }

    private val users: Cache<String, User> = Caffeine.newBuilder().maximumSize(MAX_IDENTITIES).build()
    private val groups: Cache<String, Group> = Caffeine.newBuilder().maximumSize(MAX_IDENTITIES).build()
    private val zaken: Cache<UUID, Zaak> =
        Caffeine.newBuilder().maximumSize(MAX_ZAKEN).expireAfterWrite(ZGW_RETENTION).build()
    private val documents: Cache<UUID, EnkelvoudigInformatieObject> =
        Caffeine.newBuilder().maximumSize(MAX_DOCUMENTS).expireAfterWrite(ZGW_RETENTION).build()

    fun readUser(username: String, read: () -> User): User = users.get(username) { read() }

    fun readGroup(groupId: String, read: () -> Group): Group = groups.get(groupId) { read() }

    fun readZaak(zaakUUID: UUID, read: () -> Zaak): Zaak = zaken.get(zaakUUID) { read() }

    fun putZaak(zaak: Zaak) = zaken.put(zaak.uuid, zaak)

    fun readDocument(documentUUID: UUID, read: () -> EnkelvoudigInformatieObject): EnkelvoudigInformatieObject =
        documents.get(documentUUID) { read() }

    fun putDocument(document: EnkelvoudigInformatieObject) = documents.put(document.url.extractUuid(), document)
}
