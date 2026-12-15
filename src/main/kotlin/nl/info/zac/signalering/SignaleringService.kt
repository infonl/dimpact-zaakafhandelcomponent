/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.signalering

import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.inject.Instance
import jakarta.inject.Inject
import jakarta.persistence.EntityManager
import jakarta.persistence.criteria.CriteriaBuilder
import jakarta.persistence.criteria.Predicate
import jakarta.persistence.criteria.Root
import jakarta.transaction.Transactional
import jakarta.transaction.Transactional.TxType.REQUIRED
import jakarta.transaction.Transactional.TxType.SUPPORTS
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.generated.VertrouwelijkheidaanduidingEnum
import nl.info.client.zgw.shared.ZgwApiService
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.zac.app.informatieobjecten.converter.RestInformatieobjectConverter
import nl.info.zac.app.informatieobjecten.model.RestEnkelvoudigInformatieobject
import nl.info.zac.app.shared.RestPageParameters
import nl.info.zac.app.signalering.converter.toRestSignaleringTaakSummary
import nl.info.zac.app.signalering.model.RestSignaleringPageParameters
import nl.info.zac.app.signalering.model.RestSignaleringTaskSummary
import nl.info.zac.app.zaak.converter.RestZaakOverzichtConverter
import nl.info.zac.app.zaak.model.RestZaakOverzicht
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.event.EventingService
import nl.info.zac.exception.ErrorCode
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.flowable.task.readZaakUUID
import nl.info.zac.log.Outcome
import nl.info.zac.log.ZacLogger
import nl.info.zac.mail.MailService
import nl.info.zac.mail.model.Bronnen
import nl.info.zac.mailtemplates.model.MailGegevens
import nl.info.zac.policy.PolicyService
import nl.info.zac.search.SearchService
import nl.info.zac.search.model.SorteerRichting
import nl.info.zac.search.model.SorteerVeld
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.signalering.log.InvalidSignaleringFound
import nl.info.zac.signalering.log.InvalidSignaleringenKept
import nl.info.zac.signalering.log.OldSignaleringenDeletionCompleted
import nl.info.zac.signalering.log.SignaleringTimestampReplaced
import nl.info.zac.signalering.log.SignaleringenListed
import nl.info.zac.signalering.model.CheckedSignaleringen
import nl.info.zac.signalering.model.InvalidSignalering
import nl.info.zac.signalering.model.Signalering
import nl.info.zac.signalering.model.SignaleringInstellingen
import nl.info.zac.signalering.model.SignaleringInstellingenZoekParameters
import nl.info.zac.signalering.model.SignaleringSubject
import nl.info.zac.signalering.model.SignaleringTarget
import nl.info.zac.signalering.model.SignaleringType
import nl.info.zac.signalering.model.SignaleringVerzonden
import nl.info.zac.signalering.model.SignaleringVerzondenZoekParameters
import nl.info.zac.signalering.model.SignaleringZoekParameters
import nl.info.zac.time.ZacTime
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.util.validateObject
import nl.info.zac.websocket.event.ScreenEventType
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import org.flowable.task.api.TaskInfo
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import kotlin.concurrent.withLock

@ApplicationScoped
@Transactional(SUPPORTS)
@Suppress("TooManyFunctions", "LongParameterList")
@NoArgConstructor
@AllOpen
class SignaleringService @Inject constructor(
    private val entityManager: EntityManager,
    private val drcClientService: DrcClientService,
    private val restInformatieobjectConverter: RestInformatieobjectConverter,
    private val eventingService: EventingService,
    private val flowableTaskService: FlowableTaskService,
    private val mailService: MailService,
    private val signaleringenMailHelper: SignaleringMailHelper,
    private val zrcClientService: ZrcClientService,
    private val restZaakOverzichtConverter: RestZaakOverzichtConverter,
    private val loggedInUserInstance: Instance<LoggedInUser>,
    private val searchService: SearchService,
    private val zgwApiService: ZgwApiService,
    private val policyService: PolicyService,
    private val zaakspecifiekeAutorisatieService: ZaakspecifiekeAutorisatieService,
    dispatcher: CoroutineDispatcher
) {
    companion object {
        private val LOG = ZacLogger.getLogger(SignaleringService::class)
        private const val ZRC_FANOUT_PARALLELISM = 8
        private val SUPPORTED_ZAKEN_SORT_FIELDS = setOf(
            SorteerVeld.SIGNALERING_TIJDSTIP,
            SorteerVeld.ZAAK_IDENTIFICATIE,
            SorteerVeld.ZAAK_STARTDATUM,
            SorteerVeld.ZAAK_ZAAKTYPE,
            SorteerVeld.ZAAK_OMSCHRIJVING
        )
    }

    private val zrcFanoutDispatcher = dispatcher.limitedParallelism(ZRC_FANOUT_PARALLELISM)

    /**
     * Factory method for constructing Signalering instances.
     *
     * @param signaleringsType the type of the signalering to construct
     * @return the constructed instance (subject and target are still null, type and tijdstip have been set)
     */
    fun signaleringInstance(signaleringsType: SignaleringType.Type): Signalering =
        Signalering().apply {
            tijdstip = ZacTime.now()
            type = signaleringTypeInstance(signaleringsType)
        }

    /**
     * Factory method for constructing SignaleringInstellingen instances.
     *
     * @param signaleringsType the signalering type of the instellingen to construct
     * @param ownerType        the type of the owner of the instellingen to construct
     * @param ownerId          the id of the owner of the instellingen to construct
     * @return the constructed instance (subject and target are still null, type and tijdstip have been set)
     */
    fun signaleringInstellingenInstance(
        signaleringsType: SignaleringType.Type,
        ownerType: SignaleringTarget,
        ownerId: String
    ) = SignaleringInstellingen(signaleringTypeInstance(signaleringsType), ownerType, ownerId)

    /**
     * Factory method for constructing SignaleringVerzonden instances.
     *
     * @param signalering the signalering that has been sent
     * @return the constructed instance (all members have been set)
     */
    fun signaleringVerzondenInstance(signalering: Signalering) =
        SignaleringVerzonden().apply {
            tijdstip = ZacTime.now()
            type = signaleringTypeInstance(signalering.type.type)
            targettype = signalering.targettype
            target = signalering.target
            subject = signalering.subject
            detail = signalering.detail
        }

    /**
     * Business logic for deciding if signalling is necessary. Groep-targets will always get signalled but user-targets
     * only when they are not themselves the actor that caused the event (or when the actor is unknown).
     *
     * @param signalering the signalering (should have the target set)
     * @param actor       the actor (a gebruikersnaam) or null if unknown
     * @return true if signalling is necessary
     */
    fun isNecessary(signalering: Signalering, actor: String?): Boolean =
        signalering.targettype != SignaleringTarget.USER || signalering.target != actor

    @Transactional(REQUIRED)
    fun storeSignalering(signalering: Signalering): Signalering {
        validateObject(signalering)

        val signaleringToStore = findSignalering(signalering)?.apply {
            LOG.info(
                SignaleringTimestampReplaced(
                    signaleringId = id,
                    signaleringType = type.type,
                    subjecttype = subjecttype,
                    subject = subject,
                    previousTijdstip = tijdstip,
                    tijdstip = signalering.tijdstip
                )
            )
            tijdstip = signalering.tijdstip
        } ?: signalering

        return entityManager.merge(signaleringToStore).also {
            eventingService.sendAfterCommit(ScreenEventType.SIGNALERINGEN.updated(it))
        }
    }

    @Transactional(REQUIRED)
    fun findSignalering(signalering: Signalering): Signalering? {
        val builder = entityManager.criteriaBuilder
        val query = builder.createQuery(Signalering::class.java)
        val root = query.from(Signalering::class.java)
        val signaleringZoekParameters = SignaleringZoekParameters(signalering)
        return entityManager.createQuery(
            query.select(root).where(getSignaleringWhere(signaleringZoekParameters, builder, root))
        ).resultList.firstOrNull()
    }

    /**
     * Deletes all signaleringen older than the specified number of days regardless of the type.
     * Does not send any screen events for these deletions.
     *
     * @return the number of deleted signaleringen
     */
    @Transactional(REQUIRED)
    @Suppress("TooGenericExceptionCaught")
    fun deleteOldSignaleringen(deleteOlderThanDays: Long): Int {
        val builder = entityManager.criteriaBuilder
        val query = builder.createCriteriaDelete(Signalering::class.java)
        val root = query.from(Signalering::class.java)
        query.where(
            builder.lessThan(
                root.get("tijdstip"),
                ZacTime.now().minusDays(deleteOlderThanDays)
            )
        )
        val startTime = System.nanoTime()
        var deletedCount: Int? = null
        var errorType: String? = null
        try {
            return entityManager.createQuery(query).executeUpdate().also { deletedCount = it }
        } catch (runtimeException: RuntimeException) {
            errorType = runtimeException.javaClass.name
            throw runtimeException
        } finally {
            LOG.log(
                if (deletedCount != null) Level.INFO else Level.WARNING,
                OldSignaleringenDeletionCompleted(
                    olderThanDays = deleteOlderThanDays,
                    deletedCount = deletedCount,
                    outcome = if (deletedCount != null) Outcome.SUCCESS else Outcome.FAILURE,
                    durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime),
                    errorType = errorType
                )
            )
        }
    }

    /**
     * Deletes signaleringen based on the given parameters and send screen event for these deletions
     * grouped by signalering target and type.
     */
    @Transactional(REQUIRED)
    fun deleteSignaleringen(parameters: SignaleringZoekParameters) = listSignaleringen(parameters).let(::deleteSignaleringen)

    /**
     * Deletes the user signaleringen of the given types for the given subject, except those of [keptUsername].
     * When [keptUsername] is `null`, all user signaleringen of these types for the subject are deleted.
     */
    @Transactional(REQUIRED)
    @Suppress("SpreadOperator")
    fun deleteUserSignaleringenExceptFor(
        subjecttype: SignaleringSubject,
        subject: String,
        types: Set<SignaleringType.Type>,
        keptUsername: String?
    ) = SignaleringZoekParameters(subjecttype, subject).types(*types.toTypedArray())
        .let(::listSignaleringen)
        .filter { it.targettype == SignaleringTarget.USER && it.target != keptUsername }
        .let(::deleteSignaleringen)

    /**
     * Deletes the user signaleringen of the zaak that belong to a user who is not its current behandelaar.
     */
    @Transactional(REQUIRED)
    fun deleteZaakSignaleringenOfFormerBehandelaren(zaakUuid: UUID) =
        // a reassignment briefly leaves the zaak without behandelaar, so look it up under the lock of the assignment
        zaakspecifiekeAutorisatieService.lockForZaak(zaakUuid).withLock {
            deleteUserSignaleringenExceptFor(
                subjecttype = SignaleringSubject.ZAAK,
                subject = zaakUuid.toString(),
                types = setOf(SignaleringType.Type.ZAAK_OP_NAAM, SignaleringType.Type.ZAAK_DOCUMENT_TOEGEVOEGD),
                keptUsername = zrcClientService.readZaak(zaakUuid)
                    .let(zgwApiService::findBehandelaarMedewerkerRoleForZaak)
                    ?.identificatienummer
            )
        }

    private fun deleteSignaleringen(
        signaleringen: List<Signalering>,
        deletePredicate: (CriteriaBuilder, Root<Signalering>) -> Predicate = { _, root ->
            root.get<Long>("id").`in`(signaleringen.map { it.id })
        }
    ): Int {
        if (signaleringen.isEmpty()) return 0
        val criteriaBuilder = entityManager.criteriaBuilder
        val query = criteriaBuilder.createCriteriaDelete(Signalering::class.java)
        val root = query.from(Signalering::class.java)
        query.where(deletePredicate(criteriaBuilder, root))
        // a bulk delete, because removing the entities one by one fails when a concurrent request already deleted them
        val deletedCount = entityManager.createQuery(query).executeUpdate()
        if (deletedCount > 0) {
            // only send separate screen events when signalering target and/or type differ
            signaleringen.associateBy { it.target + ';' + it.type.type }.values
                .forEach { value ->
                    eventingService.sendAfterCommit(ScreenEventType.SIGNALERINGEN.updated(value))
                }
        }
        return deletedCount
    }

    /**
     * Deletes zaak signaleringen for the given zaak for the logged-in user.
     * Does not send any screen events.
     */
    @Transactional(REQUIRED)
    fun deleteSignaleringenForZaak(zaak: Zaak) =
        deleteSignaleringen(
            SignaleringZoekParameters(loggedInUserInstance.get())
                .types(SignaleringType.Type.ZAAK_OP_NAAM, SignaleringType.Type.ZAAK_DOCUMENT_TOEGEVOEGD)
                .subject(zaak)
        )

    /**
     * Deletes the (first) 'signalering verzonden' record found based on the given parameters, if any.
     * Returns `true` if a record was deleted, `false` otherwise.
     */
    @Transactional(REQUIRED)
    fun deleteSignaleringVerzonden(verzonden: SignaleringVerzondenZoekParameters): Boolean =
        findSignaleringVerzonden(verzonden)?.let {
            entityManager.remove(it)
            true
        } ?: false

    fun listSignaleringen(parameters: SignaleringZoekParameters): List<Signalering> {
        val builder = entityManager.criteriaBuilder
        val query = builder.createQuery(Signalering::class.java)
        val root = query.from(Signalering::class.java)
        return entityManager.createQuery(
            query.select(root)
                .where(getSignaleringWhere(parameters, builder, root))
                .orderBy(builder.desc(root.get<Any>("tijdstip")))
        )
            .resultList
    }

    /**
     * Lists all signaleringen in a page
     *
     * @param signaleringSearchParameters parameters of the signaleringen to list
     * @param pageParameters page parameters
     */
    fun listSignaleringen(
        signaleringSearchParameters: SignaleringZoekParameters,
        pageParameters: RestPageParameters
    ): List<Signalering> {
        val builder = entityManager.criteriaBuilder
        val query = builder.createQuery(
            Signalering::class.java
        )
        val root = query.from(Signalering::class.java)
        return entityManager.createQuery(
            query.select(root)
                .where(getSignaleringWhere(signaleringSearchParameters, builder, root))
                .orderBy(builder.desc(root.get<Any>("tijdstip")))
        )
            .setFirstResult(pageParameters.page * pageParameters.rows)
            .setMaxResults(pageParameters.rows)
            .resultList
    }

    fun latestSignaleringOccurrence(loggedInUser: LoggedInUser): ZonedDateTime? {
        val builder = entityManager.criteriaBuilder
        val query = builder.createQuery(ZonedDateTime::class.java)
        val root = query.from(Signalering::class.java)
        query.select(root.get("tijdstip"))
            .where(getSignaleringWhere(SignaleringZoekParameters(loggedInUser), builder, root))
            .orderBy(builder.desc(root.get<Any>("tijdstip")))
        val resultList = entityManager.createQuery(query).resultList
        return if (resultList?.isNotEmpty() == true) {
            resultList[0]
        } else {
            null
        }
    }

    fun sendSignalering(signalering: Signalering): Boolean {
        validateObject(signalering)
        return signaleringenMailHelper.getTargetMail(signalering)?.let { mail ->
            val mailTemplate = signaleringenMailHelper.getMailTemplate(signalering)
            val bronnenBuilder = Bronnen.Builder()
            when (signalering.subjecttype) {
                SignaleringSubject.ZAAK -> {
                    bronnenBuilder.add(getZaak(signalering.subject))
                    if (signalering.type.type === SignaleringType.Type.ZAAK_DOCUMENT_TOEGEVOEGD) {
                        bronnenBuilder.add(getDocument(checkNotNull(signalering.detail) { "Signalering $signalering has no detail" }))
                    }
                }
                SignaleringSubject.TAAK -> {
                    val taskInfo = getTask(signalering.subject)
                    bronnenBuilder.add(taskInfo)
                    // also need to retrieve the zaak for the task and add it to the mail sources
                    // so that the relevant zaak-specific template variables in the task emails
                    // can be resolved
                    // note that this is currently only required for the 'ZAAK_OMSCHRIJVING' template field
                    // because the other template fields can be retrieved from the Flowable CMMN case
                    // using the TaakVariabelenService
                    bronnenBuilder.add(getZaak(readZaakUUID(taskInfo).toString()))
                }
                SignaleringSubject.DOCUMENT -> bronnenBuilder.add(getDocument(signalering.subject))
                else -> {}
            }
            mailService.sendMail(
                MailGegevens(
                    from = mailService.getGemeenteMailAdres(),
                    to = mail.toMailAdres(),
                    subject = mailTemplate.onderwerp,
                    body = mailTemplate.body,
                    vertrouwelijkheidaanduiding = VertrouwelijkheidaanduidingEnum.OPENBAAR
                ),
                bronnenBuilder.build()
            ) != null
        } ?: true
    }

    @Transactional(REQUIRED)
    fun createOrUpdateInstellingen(instellingen: SignaleringInstellingen): SignaleringInstellingen {
        validateObject(instellingen)
        return entityManager.merge(instellingen)
    }

    fun readInstellingenGroup(type: SignaleringType.Type, target: String) =
        readInstellingen(signaleringInstance(type).apply { setTargetGroup(target) })

    fun readInstellingenUser(type: SignaleringType.Type, target: String) =
        readInstellingen(signaleringInstance(type).apply { setTargetUser(target) })

    fun readInstellingen(signalering: Signalering) =
        listInstellingen(SignaleringInstellingenZoekParameters(signalering)).single()

    /**
     * Lists the instellingen that apply to the owner: the stored ones, and the defaults of the types without them.
     * This is the only place where the defaults of a type are applied.
     */
    fun listInstellingen(parameters: SignaleringInstellingenZoekParameters): List<SignaleringInstellingen> {
        val storedInstellingen = listStoredInstellingen(parameters)
        val storedTypes = storedInstellingen.map { it.type.type }.toSet()
        val defaultInstellingen = (
            parameters.type?.let(::listOf)
                ?: SignaleringType.Type.entries.filter { it.isTarget(parameters.ownertype) }
            )
            .filter { it !in storedTypes }
            .map { type ->
                signaleringInstellingenInstance(type, parameters.ownertype, parameters.owner).apply {
                    isMail = type.isMailDefault
                }
            }
        return (storedInstellingen + defaultInstellingen)
            .filter(parameters::matchesDashboardAndMail)
            .sortedBy { it.type }
    }

    private fun listStoredInstellingen(parameters: SignaleringInstellingenZoekParameters): List<SignaleringInstellingen> {
        val builder = entityManager.criteriaBuilder
        val query = builder.createQuery(SignaleringInstellingen::class.java)
        val root = query.from(SignaleringInstellingen::class.java)
        return entityManager.createQuery(
            query.select(root).where(getSignaleringInstellingenWhere(parameters, builder, root))
        ).resultList
    }

    fun count(): Int = SignaleringType.Type.entries.size

    @Transactional(REQUIRED)
    fun createSignaleringVerzonden(signalering: Signalering): SignaleringVerzonden {
        val signaleringVerzonden = signaleringVerzondenInstance(signalering)
        validateObject(signaleringVerzonden)
        return entityManager.merge(signaleringVerzonden)
    }

    /**
     * Finds the first SignaleringVerzonden record based on the given parameters.
     * Returns null if no matching record is found.
     */
    fun findSignaleringVerzonden(
        parameters: SignaleringVerzondenZoekParameters
    ): SignaleringVerzonden? {
        val builder = entityManager.criteriaBuilder
        val query = builder.createQuery(SignaleringVerzonden::class.java)
        val root = query.from(SignaleringVerzonden::class.java)
        val result = entityManager.createQuery(
            query.select(root).where(getSignaleringVerzondenWhere(parameters, builder, root))
        ).resultList
        return result.firstOrNull()
    }

    /**
     * Lists a page of zaken signaleringen for the given signaleringsType, split into the valid ones and the
     * invalid ones that [deleteInvalidSignaleringen] deletes.
     *
     * sortField = SIGNALERING_TIJDSTIP → JPA paged by tijdstip desc (fast path).
     * Any other sortField sorts a RestZaakOverzicht field in memory after materialising
     * all matches, since the signaleringen table can't express that ordering.
     */
    fun listCheckedZakenSignaleringenPage(
        signaleringsType: SignaleringType.Type,
        pageParameters: RestSignaleringPageParameters,
        loggedInUser: LoggedInUser
    ): CheckedSignaleringen<RestZaakOverzicht> {
        validateZakenSortField(pageParameters.sortField)
        val searchParameters = SignaleringZoekParameters(loggedInUser)
            .types(signaleringsType)
            .subjecttype(SignaleringSubject.ZAAK)
        return if (pageParameters.sortField == SorteerVeld.SIGNALERING_TIJDSTIP) {
            listSignaleringen(searchParameters, pageParameters)
                .toCheckedZaakOverzichten(loggedInUser)
                .toCheckedSignaleringen()
        } else {
            listSignaleringen(searchParameters)
                .toCheckedZaakOverzichten(loggedInUser)
                .toCheckedSignaleringen()
                .mapValid {
                    it.sortedWith(zaakOverzichtComparator(pageParameters.sortField, pageParameters.sortOrder))
                        .slicePage(pageParameters.page, pageParameters.rows)
                }
        }.also {
            LOG.fine (SignaleringenListed(subjecttype = SignaleringSubject.ZAAK, signaleringType = signaleringsType))
        }
    }

    // Parallelise the N readZaak round-trips — sequentially they dominate render time,
    // especially on the sort path. Bounded parallelism caps concurrent ZRC calls; awaitAll
    // preserves order for stable secondary sort.
    private fun List<Signalering>.toCheckedZaakOverzichten(
        loggedInUser: LoggedInUser
    ): List<CheckedSignalering<RestZaakOverzicht>> =
        if (isEmpty()) {
            emptyList()
        } else {
            runBlocking(zrcFanoutDispatcher + ZacLogger.currentUnitOfWorkContext()) {
                map { signalering ->
                    async { checkZaakSignalering(signalering, loggedInUser) }
                }.awaitAll()
            }
        }

    private fun checkZaakSignalering(
        signalering: Signalering,
        loggedInUser: LoggedInUser
    ): CheckedSignalering<RestZaakOverzicht> {
        val zaak = UUID.fromString(signalering.subject).let(zrcClientService::readZaak)
        if (zgwApiService.findBehandelaarMedewerkerRoleForZaak(zaak)?.identificatienummer != loggedInUser.username) {
            return CheckedSignalering(signalering, invalidReason = "the user is not the behandelaar of the zaak")
        }
        return restZaakOverzichtConverter.convertToDashboardZaakOverzichtOrNull(zaak, loggedInUser)
            ?.let { CheckedSignalering(signalering, result = it) }
            ?: CheckedSignalering(signalering, invalidReason = "the user has no read rights on the zaak")
    }

    private fun checkTaakSignalering(signalering: Signalering, loggedInUser: LoggedInUser): CheckedSignalering<TaskInfo> {
        val task = flowableTaskService.readTask(signalering.subject)
        return when {
            task.assignee != loggedInUser.username ->
                CheckedSignalering(signalering, invalidReason = "the user is not the assignee of the taak")
            !policyService.readTaakRechten(task).canLezen ->
                CheckedSignalering(signalering, invalidReason = "the user has no read rights on the taak")
            else -> CheckedSignalering(signalering, result = task)
        }
    }

    /**
     * Deletes signaleringen that a listing found invalid, and logs a warning for each.
     */
    @Transactional(REQUIRED)
    @Suppress("SpreadOperator")
    fun deleteInvalidSignaleringen(invalidSignaleringen: List<InvalidSignalering>): Int {
        invalidSignaleringen.forEach {
            LOG.warning(
                InvalidSignaleringFound(
                    signaleringId = it.signalering.id,
                    signaleringType = it.signalering.type.type,
                    subjecttype = it.signalering.subjecttype,
                    subject = it.signalering.subject,
                    reason = it.reason
                )
            )
        }
        val signaleringen = invalidSignaleringen.map { it.signalering }
        return deleteSignaleringen(signaleringen) { criteriaBuilder, root ->
            signaleringen.map {
                criteriaBuilder.and(
                    criteriaBuilder.equal(root.get<Long>("id"), it.id),
                    criteriaBuilder.equal(root.get<ZonedDateTime>("tijdstip"), it.tijdstip)
                )
            }.let { criteriaBuilder.or(*it.toTypedArray()) }
        }.also { deletedCount ->
            if (deletedCount < signaleringen.size) {
                LOG.info(InvalidSignaleringenKept(keptCount = signaleringen.size - deletedCount))
            }
        }
    }

    private fun <T : Any> List<CheckedSignalering<T>>.toCheckedSignaleringen() =
        CheckedSignaleringen(
            valid = mapNotNull { it.result },
            invalid = mapNotNull { checkedSignalering ->
                checkedSignalering.invalidReason?.let { InvalidSignalering(checkedSignalering.signalering, it) }
            }
        )

    private fun <T : Any, R : Any> CheckedSignaleringen<T>.mapValid(transform: (List<T>) -> List<R>) =
        CheckedSignaleringen(valid = transform(valid), invalid = invalid)

    private fun <T> List<T>.slicePage(page: Int, rows: Int): List<T> {
        val fromIndex = (page * rows).coerceAtMost(size)
        val toIndex = (fromIndex + rows).coerceAtMost(size)
        return subList(fromIndex, toIndex)
    }

    private fun validateZakenSortField(field: SorteerVeld) {
        if (field !in SUPPORTED_ZAKEN_SORT_FIELDS) {
            throw InputValidationFailedException(
                errorCode = ErrorCode.ERROR_CODE_VALIDATION_GENERIC,
                message = "Unsupported sort field for zaken signaleringen: '$field'. " +
                    "Supported: ${SUPPORTED_ZAKEN_SORT_FIELDS.joinToString { it.name }}"
            )
        }
    }

    private fun zaakOverzichtComparator(field: SorteerVeld, order: SorteerRichting): Comparator<RestZaakOverzicht> {
        val ascending: Comparator<RestZaakOverzicht> = when (field) {
            SorteerVeld.ZAAK_IDENTIFICATIE -> compareBy(nullsLast<String>()) { it.identificatie }
            SorteerVeld.ZAAK_STARTDATUM -> compareBy(nullsLast<LocalDate>()) { it.startdatum }
            SorteerVeld.ZAAK_ZAAKTYPE -> compareBy(nullsLast<String>()) { it.zaaktype }
            SorteerVeld.ZAAK_OMSCHRIJVING -> compareBy(nullsLast<String>()) { it.omschrijving }
            else -> error("validateZakenSortField should have rejected '$field' before reaching the comparator")
        }
        return if (order == SorteerRichting.DESC) ascending.reversed() else ascending
    }

    /**
     * Counts the number of zaken signaleringen
     *
     * @param signaleringsType signaleringen type to count
     */
    fun countZakenSignaleringen(signaleringsType: SignaleringType.Type) =
        signaleringenCount(
            SignaleringZoekParameters(loggedInUserInstance.get())
                .types(signaleringsType)
                .subjecttype(SignaleringSubject.ZAAK)
        )

    /**
     * Lists the taken signaleringen for the given signaleringsType, split into the valid ones and the invalid ones
     * that [deleteInvalidSignaleringen] deletes.
     */
    fun listCheckedTakenSignaleringen(
        signaleringsType: SignaleringType.Type
    ): CheckedSignaleringen<RestSignaleringTaskSummary> {
        val loggedInUser = loggedInUserInstance.get()
        return SignaleringZoekParameters(loggedInUser)
            .types(signaleringsType)
            .subjecttype(SignaleringSubject.TAAK)
            .let(::listSignaleringen)
            .map { checkTaakSignalering(it, loggedInUser) }
            .toCheckedSignaleringen()
            .mapValid { taken ->
                val zaakspecifiekGeautoriseerdeTaakIds = searchService.listZaakspecifiekGeautoriseerdeWaarden(
                    waarden = taken.map { it.id },
                    type = ZoekObjectType.TAAK,
                    veld = "id"
                )
                taken.map { it.toRestSignaleringTaakSummary(it.id in zaakspecifiekGeautoriseerdeTaakIds) }
            }
            .also {
                LOG.fine (SignaleringenListed(SignaleringSubject.TAAK, signaleringsType))
            }
    }

    /**
     * Lists a page of information objects signaleringen for the given signaleringsType
     */
    fun listInformatieobjectenSignaleringen(
        signaleringsType: SignaleringType.Type
    ): List<RestEnkelvoudigInformatieobject> =
        SignaleringZoekParameters(loggedInUserInstance.get())
            .types(signaleringsType)
            .subjecttype(SignaleringSubject.DOCUMENT)
            .let(::listSignaleringen)
            .map { drcClientService.readEnkelvoudigInformatieobject(UUID.fromString(it.subject)) }
            .map(restInformatieobjectConverter::convertToRestEnkelvoudigInformatieobject)
            .also {
                LOG.fine (SignaleringenListed(SignaleringSubject.DOCUMENT, signaleringsType))
            }

    private fun getDocument(documentUUID: String) =
        drcClientService.readEnkelvoudigInformatieobject(UUID.fromString(documentUUID))

    private fun getTask(taakID: String) = flowableTaskService.readTask(taakID)

    private fun getZaak(zaakUUID: String): Zaak = zrcClientService.readZaak(UUID.fromString(zaakUUID))

    private fun signaleringenCount(parameters: SignaleringZoekParameters): Long =
        entityManager.criteriaBuilder.let { builder ->
            builder.createQuery(Long::class.java).let { criteriaQuery ->
                criteriaQuery.from(Signalering::class.java).let { root ->
                    entityManager.createQuery(
                        criteriaQuery
                            .select(builder.count(root))
                            .where(getSignaleringWhere(parameters, builder, root))
                    ).resultList.firstOrNull() ?: 0
                }
            }
        }

    private fun signaleringTypeInstance(signaleringsType: SignaleringType.Type): SignaleringType =
        entityManager.find(SignaleringType::class.java, signaleringsType.toString())
}
