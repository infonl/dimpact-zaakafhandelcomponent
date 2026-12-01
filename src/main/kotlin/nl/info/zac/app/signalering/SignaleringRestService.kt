/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.signalering

import jakarta.enterprise.inject.Instance
import jakarta.inject.Inject
import jakarta.inject.Singleton
import jakarta.validation.Valid
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.GET
import jakarta.ws.rs.PUT
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import nl.info.zac.app.informatieobjecten.model.RestEnkelvoudigInformatieobject
import nl.info.zac.app.shared.RestResultaat
import nl.info.zac.app.signalering.converter.RestSignaleringInstellingenConverter
import nl.info.zac.app.signalering.exception.SignaleringException
import nl.info.zac.app.signalering.model.RestSignaleringInstellingen
import nl.info.zac.app.signalering.model.RestSignaleringPageParameters
import nl.info.zac.app.signalering.model.RestSignaleringTaskSummary
import nl.info.zac.app.zaak.model.RestZaakOverzicht
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.event.EventingService
import nl.info.zac.identity.IdentityLookupContext
import nl.info.zac.identity.IdentityLookupSource
import nl.info.zac.identity.IdentityService
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.assertPolicy
import nl.info.zac.screenevent.event.SIGNALERING_INSTELLINGEN_OF_GROUP
import nl.info.zac.screenevent.event.ScreenEventType
import nl.info.zac.signalering.SignaleringService
import nl.info.zac.signalering.model.SignaleringInstellingen
import nl.info.zac.signalering.model.SignaleringInstellingenZoekParameters
import nl.info.zac.signalering.model.SignaleringType
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.time.ZonedDateTime

@Path("signaleringen")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Singleton
@NoArgConstructor
@AllOpen
@Suppress("LongParameterList", "TooManyFunctions")
class SignaleringRestService @Inject constructor(
    private val signaleringService: SignaleringService,
    private val identityService: IdentityService,
    private val policyService: PolicyService,
    private val restSignaleringInstellingenConverter: RestSignaleringInstellingenConverter,
    private val loggedInUserInstance: Instance<LoggedInUser>,
    private val eventingService: EventingService
) {

    private fun Instance<LoggedInUser>.getSignaleringInstellingenZoekParameters() =
        SignaleringInstellingenZoekParameters(get())

    @GET
    @Path("/latest")
    fun latestSignaleringOccurrence(): ZonedDateTime? =
        signaleringService.latestSignaleringOccurrence(loggedInUserInstance.get())

    /**
     * Lists zaken signaleringen for the given signaleringsType.
     */
    @PUT
    @Path("/zaken/{type}")
    fun listZakenSignaleringen(
        @PathParam("type") signaleringsType: SignaleringType.Type,
        @Valid restSignaleringPageParameters: RestSignaleringPageParameters
    ): RestResultaat<RestZaakOverzicht> {
        val loggedInUser = loggedInUserInstance.get()
        signaleringService.countZakenSignaleringen(signaleringsType).maxPages(restSignaleringPageParameters.rows)
            .let { maxPages ->
                if (restSignaleringPageParameters.page > maxPages) {
                    throw SignaleringException(
                        "Requested page ${restSignaleringPageParameters.page} must be <= $maxPages"
                    )
                }
            }
        val checkedZakenSignaleringen = signaleringService.listCheckedZakenSignaleringenPage(
            signaleringsType = signaleringsType,
            pageParameters = restSignaleringPageParameters,
            loggedInUser = loggedInUser
        )
        signaleringService.deleteInvalidSignaleringen(checkedZakenSignaleringen.invalid)
        return signaleringService.countZakenSignaleringen(signaleringsType)
            .let { RestResultaat(checkedZakenSignaleringen.valid, it) }
    }

    private fun Long.maxPages(pageSize: Int) = (this + pageSize - 1) / pageSize

    @GET
    @Path("/taken/{type}")
    fun listTakenSignaleringen(
        @PathParam("type") signaleringsType: SignaleringType.Type
    ): List<RestSignaleringTaskSummary> =
        signaleringService.listCheckedTakenSignaleringen(signaleringsType)
            .also { signaleringService.deleteInvalidSignaleringen(it.invalid) }
            .valid

    @GET
    @Path("/informatieobjecten/{type}")
    fun listInformatieobjectenSignaleringen(
        @PathParam("type") signaleringsType: SignaleringType.Type
    ): List<RestEnkelvoudigInformatieobject> =
        signaleringService.listInformatieobjectenSignaleringen(signaleringsType)

    @GET
    @Path("/instellingen")
    fun listUserSignaleringInstellingen(): List<RestSignaleringInstellingen> =
        loggedInUserInstance.getSignaleringInstellingenZoekParameters()
            .let(signaleringService::listInstellingen)
            .let(restSignaleringInstellingenConverter::convert)

    @PUT
    @Path("/instellingen")
    fun updateUserSignaleringInstellingen(restInstellingen: RestSignaleringInstellingen) =
        loggedInUserInstance.get()
            .let { restSignaleringInstellingenConverter.convert(restInstellingen, it) }
            .let(signaleringService::createOrUpdateInstellingen)
            .also {
                eventingService.sendAfterCommit(
                    ScreenEventType.SIGNALERING_INSTELLINGEN.updated(loggedInUserInstance.get().username)
                )
            }

    @GET
    @Path("group/{groupId}/instellingen")
    fun listGroupSignaleringInstellingen(
        @PathParam("groupId") groupId: String
    ): List<RestSignaleringInstellingen> {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return SignaleringInstellingenZoekParameters(
            identityService.readGroup(
                groupId = groupId,
                context = IdentityLookupContext(source = IdentityLookupSource.SIGNALERINGINSTELLINGEN)
            )
        )
            .let(signaleringService::listInstellingen)
            .let(restSignaleringInstellingenConverter::convert)
    }

    @PUT
    @Path("group/{groupId}/instellingen")
    fun updateGroupSignaleringInstellingen(
        @PathParam("groupId") groupId: String,
        restInstellingen: RestSignaleringInstellingen
    ): SignaleringInstellingen {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return identityService.readGroup(
            groupId = groupId,
            context = IdentityLookupContext(source = IdentityLookupSource.SIGNALERINGINSTELLINGEN)
        )
            .let { restSignaleringInstellingenConverter.convert(restInstellingen, it) }
            .let(signaleringService::createOrUpdateInstellingen)
            .also {
                eventingService.sendAfterCommit(
                    ScreenEventType.SIGNALERING_INSTELLINGEN.updated(groupId, SIGNALERING_INSTELLINGEN_OF_GROUP)
                )
            }
    }

    @GET
    @Path("/typen/dashboard")
    fun listDashboardSignaleringTypen(): List<SignaleringType.Type> =
        loggedInUserInstance.getSignaleringInstellingenZoekParameters()
            .dashboard()
            .let(signaleringService::listInstellingen)
            .map { it.type.type }
}
