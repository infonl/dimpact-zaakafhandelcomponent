/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.admin.notification

import jakarta.inject.Inject
import jakarta.inject.Singleton
import jakarta.validation.Valid
import jakarta.ws.rs.BeanParam
import jakarta.ws.rs.GET
import jakarta.ws.rs.POST
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import nl.info.zac.app.admin.notification.model.RestMisluktNotificatie
import nl.info.zac.app.admin.notification.model.RestMisluktNotificatieListParameters
import nl.info.zac.app.admin.notification.model.RestNotificatiesOpnieuwVerwerkt
import nl.info.zac.app.admin.notification.model.toRestMisluktNotificatie
import nl.info.zac.app.shared.RestResultaat
import nl.info.zac.notification.inbox.NotificationProcessor
import nl.info.zac.notification.inbox.ReceivedNotificationRepository
import nl.info.zac.notification.inbox.ScheduleAgainOutcome
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.assertPolicy
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

/**
 * Lets a beheerder see the received notifications that failed for good and have them handled again. Only the
 * handlers that failed run again. A notification that never reached ZAC is offered again from the admin of
 * Open Notificaties instead.
 */
@Singleton
@Path("admin/notificaties")
@Produces(MediaType.APPLICATION_JSON)
@AllOpen
@NoArgConstructor
class NotificatieAdminRestService @Inject constructor(
    private val receivedNotificationRepository: ReceivedNotificationRepository,
    private val notificationProcessor: NotificationProcessor,
    private val policyService: PolicyService
) {
    @GET
    @Path("mislukt")
    fun listFailed(
        @Valid @BeanParam parameters: RestMisluktNotificatieListParameters
    ): RestResultaat<RestMisluktNotificatie> {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return RestResultaat(
            results = receivedNotificationRepository.listFailed(
                offset = (parameters.page.toLong() * parameters.rows).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                limit = parameters.rows
            ).map { it.toRestMisluktNotificatie() },
            resultCount = receivedNotificationRepository.countFailed()
        )
    }

    @POST
    @Path("{id}/opnieuw-verwerken")
    fun handleFailedAgain(@PathParam("id") id: Long): Response {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return when (receivedNotificationRepository.scheduleFailedAgain(id)) {
            ScheduleAgainOutcome.SCHEDULED_AGAIN -> Response.noContent().build().also { notificationProcessor.wakeUp() }
            ScheduleAgainOutcome.NOT_FOUND -> Response.status(Response.Status.NOT_FOUND).build()
            ScheduleAgainOutcome.NOT_FAILED, ScheduleAgainOutcome.UNREADABLE -> Response.status(Response.Status.CONFLICT).build()
        }
    }

    @POST
    @Path("mislukt/opnieuw-verwerken")
    fun handleAllFailedAgain(): RestNotificatiesOpnieuwVerwerkt {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return RestNotificatiesOpnieuwVerwerkt(aantal = receivedNotificationRepository.scheduleAllFailedAgain())
            .also { if (it.aantal > 0) notificationProcessor.wakeUp() }
    }
}
