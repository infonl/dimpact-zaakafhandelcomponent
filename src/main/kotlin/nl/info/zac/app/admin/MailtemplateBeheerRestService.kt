/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.app.admin

import jakarta.inject.Inject
import jakarta.inject.Singleton
import jakarta.validation.Valid
import jakarta.validation.constraints.Positive
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.DELETE
import jakarta.ws.rs.GET
import jakarta.ws.rs.POST
import jakarta.ws.rs.PUT
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import nl.info.zac.app.admin.model.RestMailtemplate
import nl.info.zac.app.admin.model.toMailTemplate
import nl.info.zac.app.admin.model.toRestMailtemplate
import nl.info.zac.event.EventingService
import nl.info.zac.mailtemplates.MailTemplateService
import nl.info.zac.mailtemplates.model.Mail
import nl.info.zac.mailtemplates.model.MailTemplate
import nl.info.zac.mailtemplates.model.MailTemplateVariables
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.assertPolicy
import nl.info.zac.screenevent.event.FixedScreenEventResourceId
import nl.info.zac.screenevent.event.ScreenEventType
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

@NoArgConstructor
@AllOpen
@Singleton
@Path("beheer/mailtemplates")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
class MailtemplateBeheerRestService @Inject constructor(
    private val mailTemplateService: MailTemplateService,
    private val policyService: PolicyService,
    private val eventingService: EventingService
) {

    @GET
    @Path("{id}")
    fun readMailtemplate(@PathParam("id") @Positive id: Long): RestMailtemplate {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return mailTemplateService.readMailTemplate(id).toRestMailtemplate()
    }

    @GET
    fun listMailtemplates(): List<RestMailtemplate> {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        val mailTemplates = mailTemplateService.listMailtemplates()
        return mailTemplates.map(MailTemplate::toRestMailtemplate)
    }

    @GET
    @Path("/koppelbaar")
    fun listkoppelbareMailtemplates(): List<RestMailtemplate> {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        val mailTemplates = mailTemplateService.listKoppelbareMailtemplates()
        return mailTemplates.map(MailTemplate::toRestMailtemplate)
    }

    @DELETE
    @Path("{id}")
    fun deleteMailtemplate(@PathParam("id") @Positive id: Long) {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        mailTemplateService.delete(id)
        mailTemplatesChanged()
    }

    @POST
    @Path("")
    fun createMailtemplate(@Valid mailtemplate: RestMailtemplate): Response {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        if (mailtemplate.id != null) {
            mailtemplate.id = null // Ignore provided ID
        }
        val createdTemplate = mailTemplateService.createMailtemplate(
            mailtemplate.toMailTemplate()
        )
        mailTemplatesChanged()
        val response = createdTemplate.toRestMailtemplate()
        return Response.status(Response.Status.CREATED).entity(response).build()
    }

    @PUT
    @Path("{id}")
    fun updateMailtemplate(
        @PathParam("id") @Positive id: Long,
        @Valid mailtemplate: RestMailtemplate
    ): RestMailtemplate {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        val updatedTemplate = mailTemplateService.updateMailtemplate(
            id,
            mailtemplate.toMailTemplate()
        )
        mailTemplatesChanged()
        return updatedTemplate.toRestMailtemplate()
    }

    @GET
    @Path("variabelen/{mail}")
    fun getMailTemplateVariables(@PathParam("mail") mail: Mail): Set<MailTemplateVariables> = mail.mailTemplateVariables

    private fun mailTemplatesChanged() =
        eventingService.sendAfterCommit(ScreenEventType.MAIL_TEMPLATES.updated(FixedScreenEventResourceId.MAIL_TEMPLATES))
}
