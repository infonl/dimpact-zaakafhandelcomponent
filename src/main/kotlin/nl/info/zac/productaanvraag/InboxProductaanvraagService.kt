/*
 * SPDX-FileCopyrightText: 2022 Atos, 2025 INFO.nl, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.productaanvraag

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.persistence.EntityManager
import jakarta.persistence.criteria.Predicate
import jakarta.persistence.criteria.Root
import jakarta.transaction.Transactional
import nl.info.zac.event.EventingService
import nl.info.zac.productaanvraag.model.InboxProductaanvraag
import nl.info.zac.productaanvraag.model.InboxProductaanvraagListParameters
import nl.info.zac.productaanvraag.model.InboxProductaanvraagResultaat
import nl.info.zac.shared.model.SorteerRichting
import nl.info.zac.time.toDatePredicates
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.websocket.event.FixedScreenEventResourceId
import nl.info.zac.websocket.event.ScreenEventType
import java.util.Locale
import java.util.UUID

@ApplicationScoped
@Transactional
@AllOpen
@NoArgConstructor
class InboxProductaanvraagService @Inject constructor(
    private val entityManager: EntityManager,
    private val eventingService: EventingService
) {
    companion object {
        private const val LIKE = "%%%s%%"
    }

    fun create(inboxProductaanvraag: InboxProductaanvraag) {
        entityManager.persist(inboxProductaanvraag)
        inboxProductaanvragenChanged()
    }

    fun list(listParameters: InboxProductaanvraagListParameters): InboxProductaanvraagResultaat =
        InboxProductaanvraagResultaat(query(listParameters), count(listParameters), listTypes(listParameters))

    fun delete(id: Long) {
        find(id)?.let {
            entityManager.remove(it)
            inboxProductaanvragenChanged()
        }
    }

    fun find(id: Long): InboxProductaanvraag? =
        entityManager.find(InboxProductaanvraag::class.java, id)

    fun findByProductaanvraagObjectUuid(productaanvraagObjectUuid: UUID): InboxProductaanvraag? =
        entityManager.criteriaBuilder.let { criteriaBuilder ->
            criteriaBuilder.createQuery(InboxProductaanvraag::class.java).let { query ->
                query.from(InboxProductaanvraag::class.java).let { root ->
                    query.select(root).where(
                        criteriaBuilder.equal(root.get<UUID>("productaanvraagObjectUUID"), productaanvraagObjectUuid)
                    )
                }
                entityManager.createQuery(query).resultList
            }
        }.firstOrNull()

    private fun query(listParameters: InboxProductaanvraagListParameters): List<InboxProductaanvraag> {
        val builder = entityManager.criteriaBuilder
        val query = builder.createQuery(InboxProductaanvraag::class.java)
        val root = query.from(InboxProductaanvraag::class.java)
        listParameters.sorting?.let { sorting ->
            if (sorting.direction == SorteerRichting.ASCENDING) {
                query.orderBy(builder.asc(root.get<Any>(sorting.field)))
            } else {
                query.orderBy(builder.desc(root.get<Any>(sorting.field)))
            }
        }
        query.where(getWhere(listParameters, root))
        val emQuery = entityManager.createQuery(query)
        listParameters.paging?.let { paging ->
            emQuery.firstResult = paging.getFirstResult()
            emQuery.maxResults = paging.maxResults
        }
        return emQuery.resultList
    }

    private fun count(listParameters: InboxProductaanvraagListParameters): Long {
        val builder = entityManager.criteriaBuilder
        val query = builder.createQuery(Long::class.javaObjectType)
        val root = query.from(InboxProductaanvraag::class.java)
        query.select(builder.count(root))
        query.where(getWhere(listParameters, root))
        return entityManager.createQuery(query).singleResult ?: 0L
    }

    private fun listTypes(listParameters: InboxProductaanvraagListParameters): List<String> {
        val builder = entityManager.criteriaBuilder
        val query = builder.createQuery(String::class.java)
        val root = query.from(InboxProductaanvraag::class.java)
        query.select(root.get<String>(InboxProductaanvraag.TYPE)).distinct(true)
        query.where(getWhere(listParameters, root))
        return entityManager.createQuery(query).resultList
    }

    private fun getWhere(
        listParameters: InboxProductaanvraagListParameters,
        root: Root<InboxProductaanvraag>
    ): Predicate {
        val builder = entityManager.criteriaBuilder
        val predicates = mutableListOf<Predicate>()
        listParameters.initiatorID?.takeIf { it.isNotBlank() }?.let {
            predicates.add(builder.like(root.get(InboxProductaanvraag.INITIATOR), LIKE.format(Locale.ROOT, it)))
        }
        listParameters.type?.takeIf { it.isNotBlank() }?.let {
            predicates.add(builder.equal(root.get<String>(InboxProductaanvraag.TYPE), it))
        }
        listParameters.ontvangstdatum?.let {
            predicates.addAll(it.toDatePredicates(builder, root.get(InboxProductaanvraag.ONTVANGSTDATUM)))
        }
        @Suppress("SpreadOperator")
        return builder.and(*predicates.toTypedArray())
    }

    private fun inboxProductaanvragenChanged() =
        eventingService.sendAfterCommit(
            ScreenEventType.INBOX_PRODUCTAANVRAGEN.updated(FixedScreenEventResourceId.INBOX_PRODUCTAANVRAGEN)
        )
}
