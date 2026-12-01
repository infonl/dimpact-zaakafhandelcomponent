/*
* SPDX-FileCopyrightText: 2024 INFO.nl
* SPDX-License-Identifier: EUPL-1.2+
*/
package nl.info.zac.zaak

import io.opentelemetry.instrumentation.annotations.SpanAttribute
import io.opentelemetry.instrumentation.annotations.WithSpan
import jakarta.enterprise.event.Event
import jakarta.inject.Inject
import nl.info.client.pabc.PabcClientService
import nl.info.client.zgw.shared.ZgwApiService
import nl.info.client.zgw.shared.exception.MultipleBehandelaarRolesException
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.Rol
import nl.info.client.zgw.zrc.model.RolMedewerker
import nl.info.client.zgw.zrc.model.RolNatuurlijkPersoon
import nl.info.client.zgw.zrc.model.RolNietNatuurlijkPersoon
import nl.info.client.zgw.zrc.model.RolOrganisatorischeEenheid
import nl.info.client.zgw.zrc.model.generated.MedewerkerIdentificatie
import nl.info.client.zgw.zrc.model.generated.NatuurlijkPersoonIdentificatie
import nl.info.client.zgw.zrc.model.generated.NietNatuurlijkPersoonIdentificatie
import nl.info.client.zgw.zrc.model.generated.OrganisatorischeEenheidIdentificatie
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.util.ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD
import nl.info.client.zgw.zrc.util.isHeropend
import nl.info.client.zgw.zrc.util.isOpen
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.generated.AfleidingswijzeEnum
import nl.info.client.zgw.ztc.model.generated.OmschrijvingGeneriekEnum
import nl.info.client.zgw.ztc.model.generated.RolType
import nl.info.client.zgw.ztc.model.generated.ZaakType
import nl.info.zac.app.zaak.ZaakRestService.Companion.VESTIGING_IDENTIFICATIE_DELIMITER
import nl.info.zac.event.EventingService
import nl.info.zac.flowable.ZaakProcessService
import nl.info.zac.flowable.ZaakVariabelenService
import nl.info.zac.identification.IdentificatieType
import nl.info.zac.identity.IdentityLookupContext
import nl.info.zac.identity.IdentityLookupSource
import nl.info.zac.identity.IdentityService
import nl.info.zac.identity.model.Group
import nl.info.zac.identity.model.User
import nl.info.zac.identity.model.ZacApplicationRole
import nl.info.zac.identity.model.ZacApplicationRole.BEHANDELAAR
import nl.info.zac.log.Employee
import nl.info.zac.log.Outcome
import nl.info.zac.log.ZacLogger
import nl.info.zac.notification.NotificationEchoCorrelation
import nl.info.zac.screenevent.audience.ZaakReadershipChanged
import nl.info.zac.screenevent.event.ScreenEventType
import nl.info.zac.search.IndexingService
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.util.AllOpen
import nl.info.zac.zaak.exception.BetrokkeneIsAlreadyAddedToZaakException
import nl.info.zac.zaak.exception.ZaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException
import nl.info.zac.zaak.exception.ZaakspecifiekGeautoriseerdeZaakCannotBeReleasedException
import nl.info.zac.zaak.log.EmployeeNotInGroup
import nl.info.zac.zaak.log.ZaakBatchOperation
import nl.info.zac.zaak.log.ZaakSkipReason
import nl.info.zac.zaak.log.ZaakSkipped
import nl.info.zac.zaak.log.ZakenBatchCompleted
import nl.info.zac.zaak.model.Betrokkenen.BETROKKENEN_ENUMSET
import nl.info.zac.zaak.model.ZaakAssignment
import nl.info.zac.zaak.model.ZaakToewijzing
import nl.info.zac.zaak.model.ZaaktypeResultaattype
import java.net.URI
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import kotlin.concurrent.withLock

private val LOG = ZacLogger.getLogger(ZaakService::class)

@AllOpen
@Suppress("TooManyFunctions", "LongParameterList")
class ZaakService @Inject constructor(
    private val zrcClientService: ZrcClientService,
    private val ztcClientService: ZtcClientService,
    private val zgwApiService: ZgwApiService,
    private var eventingService: EventingService,
    private var zaakVariabelenService: ZaakVariabelenService,
    private val identityService: IdentityService,
    private val indexingService: IndexingService,
    private val zaakProcessService: ZaakProcessService,
    private val pabcClientService: PabcClientService,
    private val zaakspecifiekeAutorisatieService: ZaakspecifiekeAutorisatieService,
    private val notificationEchoCorrelation: NotificationEchoCorrelation,
    private val zaakReadershipChangedEvent: Event<ZaakReadershipChanged>
) {
    fun addBetrokkeneToZaak(
        roleTypeUUID: UUID,
        identificationType: IdentificatieType,
        identification: String,
        zaak: Zaak,
        explanation: String
    ) {
        val roleType = ztcClientService.readRoltype(roleTypeUUID)
        if (listBetrokkenenforZaak(zaak).any {
                it.identificatienummer == identification && it.roltype == roleType.url
            }
        ) {
            throw BetrokkeneIsAlreadyAddedToZaakException(
                "Betrokkene with type '$identificationType' and identification '$identification' " +
                    "was already added to the zaak with UUID '${zaak.uuid}'. Ignoring."
            )
        }
        addRoleToZaak(
            roleType = roleType,
            identificationType = identificationType,
            identification = identification,
            zaak = zaak,
            explanation = explanation
        )
    }

    fun addInitiatorToZaak(
        identificationType: IdentificatieType,
        identification: String,
        zaak: Zaak,
        explanation: String
    ) {
        addRoleToZaak(
            roleType = ztcClientService.readRoltype(zaak.zaaktype, OmschrijvingGeneriekEnum.INITIATOR),
            identificationType = identificationType,
            identification = identification,
            zaak = zaak,
            explanation = explanation
        )
    }

    /**
     * Assigns a list of zaken to a group and/or user and updates the search index on the fly.
     * This can be a long-running operation.
     *
     * Every zaak is reported with its own [ScreenEventType.ZAKEN_VERDELEN] event, and the batch with one final
     * event that holds the number of zaken that failed.
     */
    @WithSpan
    @Suppress("LongParameterList")
    fun assignZaken(
        @SpanAttribute("zaakUUIDs") zaakUUIDs: List<UUID>,
        groupId: String,
        userName: String? = null,
        explanation: String? = null,
        screenEventResourceId: String? = null,
    ) = runZakenBatch(
        screenEventType = ScreenEventType.ZAKEN_VERDELEN,
        batchOperation = ZaakBatchOperation.ASSIGN,
        zaakUUIDs = zaakUUIDs,
        screenEventResourceId = screenEventResourceId
    ) { handleZaak ->
        val identityLookupContext = IdentityLookupContext(source = IdentityLookupSource.WERKLIJST_ASSIGNMENT)
        val group = identityService.readGroup(groupId = groupId, context = identityLookupContext)
        val user = userName?.let { identityService.readUser(username = it, context = identityLookupContext) }
        if (!isUserInGroup(user, group, zaakUUIDs, screenEventResourceId)) {
            zaakUUIDs.forEach { eventingService.send(ScreenEventType.ZAKEN_VERDELEN.skipped(it)) }
            return@runZakenBatch zaakUUIDs.size
        }
        val zakenBatchRights = ZakenBatchRights(group)
        zaakUUIDs.count { zaakUUID ->
            handleZaak(zaakUUID) { zaak ->
                assignZaakFromBatch(
                    zaak = zaak,
                    zaakAssignment = ZaakAssignment(group = group, user = user),
                    explanation = explanation,
                    zakenBatchRights = zakenBatchRights
                )
            }
        }
    }

    /**
     * Assign a single zaak to a group and/or user.
     *
     * @param zaak The zaak to assign.
     * @param groupId The ID of the group to assign the zaak to. If null, the group of the zaak is left as it is.
     * @param userName The username of the user to assign the zaak to. If null, the user will be removed from the zaak.
     * @param reason The reason for the assignment.
     * @throws nl.info.zac.identity.exception.UserNotInGroupException when the user is not a member of the group,
     * before anything of the zaak is changed
     */
    fun assignZaak(zaak: Zaak, groupId: String?, userName: String?, reason: String?) =
        assignZaak(zaak = zaak, zaakAssignment = readZaakAssignment(groupId, userName), reason = reason)

    /**
     * Validates that the user is a member of the group and reads both, without changing any zaak.
     *
     * @param groupId The ID of the group. If null, the group of the zaak will be left as it is.
     * @param userName The username of the user. If null or empty, the user will be removed from the zaak.
     * @throws nl.info.zac.identity.exception.UserNotInGroupException when the user is not a member of the group
     */
    fun readZaakAssignment(groupId: String?, userName: String?): ZaakAssignment {
        val user = userName?.takeIf { it.isNotEmpty() }?.let { userNameToAssign ->
            groupId?.let { identityService.validateIfUserIsInGroup(userNameToAssign, it) }
            identityService.readUser(
                username = userNameToAssign,
                context = IdentityLookupContext(source = IdentityLookupSource.ZAAK_ASSIGNMENT)
            )
        }
        return ZaakAssignment(
            group = groupId?.let { identityService.readGroup(
                    groupId = it,
                    context = IdentityLookupContext(source = IdentityLookupSource.ZAAK_ASSIGNMENT)
                ) },
            user = user
        )
    }

    /**
     * Assign a single zaak to a validated [ZaakAssignment]. This is the only place where the groep and behandelaar
     * rollen of a zaak are written.
     *
     * When the zaak is zaakspecifiek geautoriseerd, the behandelaar that is replaced keeps access to the zaak
     * as a zaakspecifiek geautoriseerde medewerker.
     *
     * The screens of the zaak learn about the changed rollen at once, and not from the notifications about them.
     */
    fun assignZaak(
        zaak: Zaak,
        zaakAssignment: ZaakAssignment,
        reason: String?,
        isZaakspecifiekGeautoriseerd: Boolean? = null
    ) = notificationEchoCorrelation.sendScreenEventsDirectly(setOf(ScreenEventType.ZAAK_ROLLEN.updated(zaak.uuid))) {
        changeAssignment(zaak, zaakAssignment, reason, isZaakspecifiekGeautoriseerd)
    }

    private fun changeAssignment(
        zaak: Zaak,
        zaakAssignment: ZaakAssignment,
        reason: String?,
        isZaakspecifiekGeautoriseerd: Boolean?
    ) {
        val (group, user) = zaakAssignment
        // lock for the given zaak so that it is impossible to assign the zaak to multiple users on quick subsequent calls
        zaakspecifiekeAutorisatieService.lockForZaak(zaak.uuid).withLock {
            val zaakToewijzing = zaakspecifiekeAutorisatieService.readZaakToewijzing(
                zaak = zaak,
                isZaakspecifiekGeautoriseerd = isZaakspecifiekGeautoriseerd
            )
            zaakspecifiekeAutorisatieService.assertBehandelaarMayChange(zaakToewijzing, user?.username)

            val isBehandelaarChanged = changeBehandelaar(zaak, zaakToewijzing, user, reason)
            val isGroupAssigned = group != null && assignGroup(zaak, zaakToewijzing, group, reason)

            changeZaakDataAssignment(zaak.uuid, group, user)

            if (isBehandelaarChanged || isGroupAssigned) {
                zaakReadershipChangedEvent.fire(ZaakReadershipChanged(zaak.uuid))
                indexingService.indexeerDirect(zaak.uuid.toString(), ZoekObjectType.ZAAK, false)
                if (isBehandelaarChanged) {
                    zaakspecifiekeAutorisatieService.reindexZaakspecifiekeAutorisatieDependents(
                        zaak = zaak,
                        isZaakspecifiekGeautoriseerd = zaakToewijzing.isZaakspecifiekGeautoriseerd
                    )
                }
            }
        }
    }

    fun readZaakAndZaakTypeByZaakID(zaakID: String): Pair<Zaak, ZaakType> =
        zrcClientService.readZaakByID(zaakID).let { zaak ->
            zaak to readZaakTypeByZaak(zaak)
        }

    fun readZaakAndZaakTypeByZaakURI(zaakURI: URI): Pair<Zaak, ZaakType> =
        zrcClientService.readZaak(zaakURI).let { zaak ->
            zaak to readZaakTypeByZaak(zaak)
        }

    fun readZaakAndZaakTypeByZaakUUID(zaakUUID: UUID): Pair<Zaak, ZaakType> =
        zrcClientService.readZaak(zaakUUID).let { zaak ->
            zaak to readZaakTypeByZaak(zaak)
        }

    fun readZaakTypeByZaak(zaak: Zaak): ZaakType = ztcClientService.readZaaktype(zaak.zaaktype)

    fun readZaakTypeByUUID(zaakTypeUUID: UUID): ZaakType = ztcClientService.readZaaktype(zaakTypeUUID)

    fun bepaalRolGroep(group: Group, zaak: Zaak) =
        RolOrganisatorischeEenheid(
            zaak = zaak.url,
            roltype = zgwApiService.readBehandelaarRoltype(zaak.zaaktype),
            roltoelichting = "Behandelend groep van de zaak",
            organisatorischeEenheid = OrganisatorischeEenheidIdentificatie().apply {
                identificatie = group.name
                naam = group.description
            }
        )

    fun bepaalRolMedewerker(user: User, zaak: Zaak) =
        RolMedewerker(
            zaak = zaak.url,
            roltype = zgwApiService.readBehandelaarRoltype(zaak.zaaktype),
            roltoelichting = "Behandelaar van de zaak",
            medewerkerIdentificatie = MedewerkerIdentificatie().apply {
                identificatie = user.username
                voorletters = user.firstName
                achternaam = user.lastName
            }
        )

    fun listBetrokkenenforZaak(zaak: Zaak): List<Rol<*>> =
        zrcClientService.listRollen(zaak)
            // filter out the roles that are not 'betrokkenen'
            .filter {
                BETROKKENEN_ENUMSET.contains(
                    OmschrijvingGeneriekEnum.valueOf(it.omschrijvingGeneriek.uppercase(Locale.getDefault()))
                )
            }

    /**
     * Releases a list of zaken from a user and updates the search index on the fly.
     * This can be a long-running operation.
     *
     * Every zaak is reported with its own [ScreenEventType.ZAKEN_VRIJGEVEN] event, and the batch with one final
     * event that holds the number of zaken that failed.
     */
    @WithSpan
    fun releaseZaken(
        @SpanAttribute("zaakUUIDs") zaakUUIDs: List<UUID>,
        explanation: String? = null,
        screenEventResourceId: String? = null
    ) = runZakenBatch(
        screenEventType = ScreenEventType.ZAKEN_VRIJGEVEN,
        batchOperation = ZaakBatchOperation.RELEASE,
        zaakUUIDs = zaakUUIDs,
        screenEventResourceId = screenEventResourceId
    ) { handleZaak ->
        val zakenBatchRights = ZakenBatchRights(group = null)
        zaakUUIDs.count { zaakUUID ->
            handleZaak(zaakUUID) { zaak -> releaseZaakFromBatch(zaak, explanation, zakenBatchRights) }
        }
    }

    fun setOntvangstbevestigingVerstuurdIfNotHeropend(zaak: Zaak) {
        val statusType = zaak.status?.let { statusUuid ->
            val status = zrcClientService.readStatus(statusUuid)
            ztcClientService.readStatustype(status.statustype)
        }
        if (!statusType.isHeropend()) {
            zaakVariabelenService.setOntvangstbevestigingVerstuurd(zaak.uuid, true)
            eventingService.send(ScreenEventType.ZAAK.updated(zaak.uuid))
        }
    }

    private fun addRoleToZaak(
        roleType: RolType,
        identificationType: IdentificatieType,
        identification: String,
        zaak: Zaak,
        explanation: String
    ) {
        val role = when (identificationType) {
            IdentificatieType.BSN ->
                RolNatuurlijkPersoon(
                    zaak = zaak.url,
                    roltype = roleType,
                    roltoelichting = explanation,
                    betrokkeneIdentificatie = NatuurlijkPersoonIdentificatie().apply { inpBsn = identification }
                )

            IdentificatieType.VN -> {
                val (kvkNummer, vestigingsnummer) = identification.split(VESTIGING_IDENTIFICATIE_DELIMITER)
                RolNietNatuurlijkPersoon(
                    zaak = zaak.url,
                    roltype = roleType,
                    roltoelichting = explanation,
                    betrokkeneIdentificatie = NietNatuurlijkPersoonIdentificatie().apply {
                        this.kvkNummer = kvkNummer
                        this.vestigingsNummer = vestigingsnummer
                    }
                )
            }

            IdentificatieType.RSIN ->
                RolNietNatuurlijkPersoon(
                    zaak = zaak.url,
                    roltype = roleType,
                    roltoelichting = explanation,
                    betrokkeneIdentificatie = NietNatuurlijkPersoonIdentificatie().apply { this.kvkNummer = identification }
                )
        }
        zrcClientService.createRol(role, explanation)
    }

    /**
     * Runs a batch of zaken and always sends the final [screenEventType] event, also when [processZaken] fails.
     * [processZaken] returns the number of zaken that got their own screen event; every other zaak of the batch
     * counts as failed.
     *
     * A failure of [processZaken] is logged here and not rethrown: the batch runs in a coroutine without an
     * exception handler, and the final event already reports the outcome to the employee.
     */
    @Suppress("TooGenericExceptionCaught", "LongParameterList")
    private fun runZakenBatch(
        screenEventType: ScreenEventType,
        batchOperation: ZaakBatchOperation,
        zaakUUIDs: List<UUID>,
        screenEventResourceId: String?,
        processZaken: (handleZaak: (UUID, (Zaak) -> Unit) -> Boolean) -> Int
    ) {
        val startTime = System.nanoTime()
        var numberOfReportedZaken = 0
        var batchException: Exception? = null
        try {
            numberOfReportedZaken = processZaken { zaakUUID, handleZaak ->
                handleZaakFromBatch(batchOperation, zaakUUID, handleZaak)
            }
        } catch (exception: Exception) {
            batchException = exception
        } finally {
            val numberOfFailedZaken = zaakUUIDs.size - numberOfReportedZaken
            LOG.log(
                if (batchException == null) Level.FINE else Level.SEVERE,
                ZakenBatchCompleted(
                    batchOperation = batchOperation,
                    zaakCount = zaakUUIDs.size,
                    failedCount = numberOfFailedZaken,
                    screenEventResourceId = screenEventResourceId,
                    outcome = if (batchException == null) Outcome.SUCCESS else Outcome.FAILURE,
                    durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime)
                ),
                batchException
            )
            screenEventResourceId?.let {
                eventingService.send(screenEventType.updated(it, numberOfFailedZaken.toString()))
            }
        }
    }

    /**
     * Reads the zaak and handles it. Any failure is logged, so that one zaak cannot stop the rest of the batch.
     *
     * @return true when the zaak was handled, false when it failed
     */
    @Suppress("TooGenericExceptionCaught")
    private fun handleZaakFromBatch(batchOperation: ZaakBatchOperation, zaakUUID: UUID, handleZaak: (Zaak) -> Unit) =
        try {
            handleZaak(zrcClientService.readZaak(zaakUUID))
            true
        } catch (exception: Exception) {
            LOG.severe(ZaakSkipped(zaakUUID, batchOperation, ZaakSkipReason.FAILED), exception)
            false
        }

    private fun assignZaakFromBatch(
        zaak: Zaak,
        zaakAssignment: ZaakAssignment,
        explanation: String?,
        zakenBatchRights: ZakenBatchRights
    ) {
        if (!isZaakOpen(zaak) || !zakenBatchRights.isGroupBehandelaarForZaaktype(zaak)) {
            eventingService.send(ScreenEventType.ZAKEN_VERDELEN.skipped(zaak.uuid))
            return
        }
        try {
            assignZaak(
                zaak = zaak,
                zaakAssignment = zaakAssignment,
                reason = explanation,
                isZaakspecifiekGeautoriseerd = zakenBatchRights.knownZaakspecifiekGeautoriseerd(zaak)
            )
            eventingService.send(ScreenEventType.ZAKEN_VERDELEN.updated(zaak.uuid))
        } catch (
            zaakspecifiekGeautoriseerdeZaakCannotBeReleasedException: ZaakspecifiekGeautoriseerdeZaakCannotBeReleasedException
        ) {
            LOG.fine(
                ZaakSkipped(zaak.uuid, ZaakBatchOperation.ASSIGN, ZaakSkipReason.ZAAKSPECIFIEK_GEAUTORISEERD_WITHOUT_BEHANDELAAR),
                zaakspecifiekGeautoriseerdeZaakCannotBeReleasedException
            )
            eventingService.send(ScreenEventType.ZAKEN_VERDELEN.skipped(zaak.uuid))
        } catch (
            zaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException: ZaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException
        ) {
            LOG.warning(
                ZaakSkipped(zaak.uuid, ZaakBatchOperation.ASSIGN, ZaakSkipReason.ZAAKSPECIFIEK_MEDEWERKER_ROLTYPE_NOT_FOUND),
                zaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException
            )
            eventingService.send(ScreenEventType.ZAKEN_VERDELEN.skipped(zaak.uuid))
        } catch (multipleBehandelaarRolesException: MultipleBehandelaarRolesException) {
            LOG.warning(
                ZaakSkipped(zaak.uuid, ZaakBatchOperation.ASSIGN, ZaakSkipReason.MULTIPLE_BEHANDELAAR_ROLES),
                multipleBehandelaarRolesException
            )
            eventingService.send(ScreenEventType.ZAKEN_VERDELEN.skipped(zaak.uuid))
        }
    }

    private fun releaseZaakFromBatch(zaak: Zaak, explanation: String?, zakenBatchRights: ZakenBatchRights) {
        if (!zaak.isOpen()) {
            LOG.fine(ZaakSkipped(zaak.uuid, ZaakBatchOperation.RELEASE, ZaakSkipReason.NOT_OPEN))
            eventingService.send(ScreenEventType.ZAKEN_VRIJGEVEN.skipped(zaak.uuid))
            return
        }
        try {
            assignZaak(
                zaak = zaak,
                zaakAssignment = ZaakAssignment(group = null, user = null),
                reason = explanation,
                isZaakspecifiekGeautoriseerd = zakenBatchRights.knownZaakspecifiekGeautoriseerd(zaak)
            )
            eventingService.send(ScreenEventType.ZAKEN_VRIJGEVEN.updated(zaak.uuid))
        } catch (
            zaakspecifiekGeautoriseerdeZaakCannotBeReleasedException: ZaakspecifiekGeautoriseerdeZaakCannotBeReleasedException
        ) {
            LOG.fine(
                ZaakSkipped(zaak.uuid, ZaakBatchOperation.RELEASE, ZaakSkipReason.ZAAKSPECIFIEK_GEAUTORISEERD_WITHOUT_BEHANDELAAR),
                zaakspecifiekGeautoriseerdeZaakCannotBeReleasedException
            )
            eventingService.send(ScreenEventType.ZAKEN_VRIJGEVEN.skipped(zaak.uuid))
        } catch (multipleBehandelaarRolesException: MultipleBehandelaarRolesException) {
            LOG.warning(
                ZaakSkipped(zaak.uuid, ZaakBatchOperation.RELEASE, ZaakSkipReason.MULTIPLE_BEHANDELAAR_ROLES),
                multipleBehandelaarRolesException
            )
            eventingService.send(ScreenEventType.ZAKEN_VRIJGEVEN.skipped(zaak.uuid))
        }
    }

    /**
     * The rights within one batch, determined at most once per zaaktype.
     * Not cached beyond the batch, so that a change in the PABC applies at once to everything else.
     */
    private inner class ZakenBatchRights(private val group: Group?) {
        private val isGroupBehandelaarPerZaaktype = mutableMapOf<URI, Boolean>()
        private val definesZaakGeautoriseerdEigenschapPerZaaktype = mutableMapOf<URI, Boolean>()

        fun isGroupBehandelaarForZaaktype(zaak: Zaak) =
            isGroupBehandelaarPerZaaktype.getOrPut(zaak.zaaktype) {
                // you are only allowed to assign zaken to 'behandelaren'
                group?.isAuthorisedForApplicationRoleAndZaaktype(
                    zacApplicationRole = BEHANDELAAR,
                    zaaktypeUuid = zaak.zaaktype.extractUuid()
                ) ?: false
            }

        /**
         * A zaak whose zaaktype does not define the eigenschap cannot be zaakspecifiek geautoriseerd.
         *
         * @return false for such a zaak, and null when the marking of the zaak still has to be read
         */
        fun knownZaakspecifiekGeautoriseerd(zaak: Zaak): Boolean? =
            if (definesZaakGeautoriseerdEigenschapPerZaaktype.getOrPut(zaak.zaaktype) {
                    ztcClientService.findEigenschap(zaak.zaaktype, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD) != null
                }
            ) {
                null
            } else {
                false
            }
    }

    private fun assignGroup(
        zaak: Zaak,
        zaakToewijzing: ZaakToewijzing,
        group: Group,
        reason: String?
    ) =
        if (zaakToewijzing.groepId != group.name) {
            // if the zaak is not already assigned to the requested group, assign it to this group
            zrcClientService.updateRol(zaak, bepaalRolGroep(group, zaak), reason)
            true
        } else {
            false
        }

    /**
     * Replaces the behandelaar rol(len) of the zaak with [user], or removes them when [user] is null.
     * A replaced behandelaar of a zaakspecifiek geautoriseerde zaak is granted an individual authorisation
     * first, so that they never lose access to the zaak. A medewerker holds at most one of both rollen, so a new
     * behandelaar gives up their individual authorisation once their behandelaar rol exists.
     *
     * @return true when the behandelaar of the zaak changed
     */
    private fun changeBehandelaar(
        zaak: Zaak,
        zaakToewijzing: ZaakToewijzing,
        user: User?,
        reason: String?
    ): Boolean {
        val behandelaarRollen = zaakToewijzing.behandelaarRollen
        val isBehandelaarUnchanged = if (user == null) {
            behandelaarRollen.isEmpty()
        } else {
            behandelaarRollen.size == 1 && zaakToewijzing.behandelaarId == user.username
        }
        if (isBehandelaarUnchanged) return false

        if (zaakToewijzing.isZaakspecifiekGeautoriseerd) {
            behandelaarRollen
                .mapNotNull { it.betrokkeneIdentificatie }
                .distinctBy { it.identificatie }
                .filter { it.identificatie != user?.username }
                .forEach {
                    zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatie(
                        zaak = zaak,
                        medewerker = it,
                        reason = reason,
                        zaakspecifiekGeautoriseerdeMedewerkers = zaakToewijzing.zaakspecifiekGeautoriseerdeMedewerkers
                    )
                }
        }
        behandelaarRollen.forEach { zrcClientService.deleteRol(it, reason) }
        user?.let { newBehandelaar ->
            zrcClientService.createRol(bepaalRolMedewerker(newBehandelaar, zaak), reason)
            zaakToewijzing.zaakspecifiekGeautoriseerdeMedewerkers
                .filter { it.identificatienummer == newBehandelaar.username }
                .forEach { zrcClientService.deleteRol(it, reason) }
        }
        return true
    }

    private fun changeZaakDataAssignment(zaakUuid: UUID, group: Group?, user: User?) =
        zaakProcessService.updateAssignment(zaakUuid, groupId = group?.name, behandelaarId = user?.username)

    fun listStatusTypes(zaaktypeUUID: UUID) =
        ztcClientService.readStatustypen(
            ztcClientService.readZaaktype(zaaktypeUUID).url
        )

    fun listResultTypes(zaaktypeUUID: UUID): List<ZaaktypeResultaattype> {
        val zaaktype = ztcClientService.readZaaktype(zaaktypeUUID)
        val eigenschappen = ztcClientService.readEigenschappen(zaaktype.url)
        return ztcClientService.readResultaattypen(zaaktype.url).map { resultaatType ->
            val brondatumArchiefprocedure = resultaatType.brondatumArchiefprocedure
            ZaaktypeResultaattype(
                resultaatType = resultaatType,
                datumKenmerkOmschrijving = brondatumArchiefprocedure
                    ?.takeIf { it.afleidingswijze == AfleidingswijzeEnum.EIGENSCHAP }
                    ?.let { procedure -> eigenschappen.find { it.naam == procedure.datumkenmerk } }
                    ?.definitie
                    ?.takeIf { it.isNotBlank() }
            )
        }
    }

    private fun isUserInGroup(
        user: User?,
        group: Group,
        zaakUUIDs: List<UUID>,
        screenEventResourceId: String?
    ) =
        user?.let {
            val isInGroup = identityService.isUserInGroup(user.username, group.name)
            if (!isInGroup) {
                LOG.warning(
                    EmployeeNotInGroup(
                        assignee = Employee(user.username),
                        groupId = group.name,
                        zaakCount = zaakUUIDs.size,
                        screenEventResourceId = screenEventResourceId
                    )
                )
            }
            isInGroup
        } ?: true

    private fun isZaakOpen(zaak: Zaak) =
        zaak.let {
            if (!it.isOpen()) {
                LOG.fine (ZaakSkipped(zaak.uuid, ZaakBatchOperation.ASSIGN, ZaakSkipReason.NOT_OPEN))
            }
            it.isOpen()
        }

    /**
     * Checks if the group is authorised for the specified zaaktype and the specified ZAC application role.
     *
     * @param zaaktypeUuid The zaaktype UUID to check domain access for
     * @return true if the group is authorised for the specified zaaktype, false otherwise
     */
    private fun Group.isAuthorisedForApplicationRoleAndZaaktype(
        zacApplicationRole: ZacApplicationRole,
        zaaktypeUuid: UUID
    ): Boolean {
        val zaaktype = ztcClientService.readZaaktype(zaaktypeUuid)
        return pabcClientService.getGroupsByApplicationRoleAndZaaktype(
            applicationRole = zacApplicationRole.value,
            // we use the zaaktype description as the unique identifier for zaaktypes in ZAC
            zaaktypeDescription = zaaktype.omschrijving
        ).map { it.name }.contains(this.name)
    }

    fun setIsZaakdataGearchiveerd(zaak: Zaak) = !zaakProcessService.hasActiveProcess(zaak.uuid)
}
