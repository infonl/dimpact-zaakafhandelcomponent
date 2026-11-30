/*
 * SPDX-FileCopyrightText: 2022 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.mailtemplates

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.persistence.EntityManager
import jakarta.transaction.Transactional
import nl.info.zac.admin.MailTemplateKoppelingenService
import nl.info.zac.admin.ZaaktypeConfigurationService
import nl.info.zac.exception.ErrorCode.ERROR_CODE_MAIL_TEMPLATE_CANNOT_BE_CREATED_AS_SYSTEM_MAIL_TEMPLATE
import nl.info.zac.exception.ErrorCode.ERROR_CODE_MAIL_TEMPLATE_IS_IN_USE_BY_ZAAKTYPE_CONFIGURATION
import nl.info.zac.exception.ErrorCode.ERROR_CODE_SYSTEM_MAIL_TEMPLATE_CANNOT_BE_CONVERTED
import nl.info.zac.exception.ErrorCode.ERROR_CODE_SYSTEM_MAIL_TEMPLATE_CANNOT_BE_DELETED
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.mailtemplates.exception.MailTemplateNotConfiguredException
import nl.info.zac.mailtemplates.exception.MailTemplateNotFoundException
import nl.info.zac.mailtemplates.model.Mail
import nl.info.zac.mailtemplates.model.Mail.Companion.LINKABLE_MAILS
import nl.info.zac.mailtemplates.model.MailTemplate
import nl.info.zac.mailtemplates.model.MailTemplate.Companion.MAIL_TEMPLATE_NAME
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.util.validateObject

@ApplicationScoped
@Transactional
@AllOpen
@NoArgConstructor
@Suppress("TooManyFunctions")
class MailTemplateService @Inject constructor(
    private val entityManager: EntityManager,
    private val zaaktypeConfigurationService: ZaaktypeConfigurationService,
    private val mailTemplateKoppelingenService: MailTemplateKoppelingenService
) {
    fun delete(id: Long) {
        findMailtemplate(id)?.let {
            if (it.isDefaultMailtemplate) {
                throw InputValidationFailedException(ERROR_CODE_SYSTEM_MAIL_TEMPLATE_CANNOT_BE_DELETED)
            }
            if (mailTemplateKoppelingenService.listZaaktypeUuidsLinkedTo(id).isNotEmpty()) {
                throw InputValidationFailedException(ERROR_CODE_MAIL_TEMPLATE_IS_IN_USE_BY_ZAAKTYPE_CONFIGURATION)
            }
            entityManager.remove(it)
        }
    }

    fun findDefaultMailtemplate(mail: Mail): MailTemplate? {
        val builder = entityManager.criteriaBuilder
        val query = builder.createQuery(MailTemplate::class.java)
        val root = query.from(MailTemplate::class.java)
        query.select(root).where(
            builder.and(
                builder.equal(root.get<Any>(MailTemplate.MAIL), mail),
                builder.equal(root.get<Any>(MailTemplate.DEFAULT_MAILTEMPLATE), true)
            )
        )
        return entityManager.createQuery(query).resultList.firstOrNull()
    }

    fun findMailtemplateByName(mailTemplateName: String): MailTemplate? {
        val query = entityManager.criteriaBuilder.createQuery(MailTemplate::class.java).apply {
            val root = from(MailTemplate::class.java)
            select(root).where(entityManager.criteriaBuilder.equal(root.get<Any>(MAIL_TEMPLATE_NAME), mailTemplateName))
        }
        return entityManager.createQuery(query).resultList.firstOrNull()
    }

    fun listKoppelbareMailtemplates(): List<MailTemplate> {
        val query = entityManager.criteriaBuilder.createQuery(MailTemplate::class.java).apply {
            val root = from(MailTemplate::class.java)
            where(root.get<Any>(MailTemplate.MAIL).`in`(LINKABLE_MAILS))
        }
        return entityManager.createQuery(query).resultList
    }

    fun listMailtemplates(): List<MailTemplate> {
        val query = entityManager.criteriaBuilder.createQuery(MailTemplate::class.java).apply {
            val root = from(MailTemplate::class.java)
            select(root)
            orderBy(entityManager.criteriaBuilder.asc(root.get<Any>(MAIL_TEMPLATE_NAME)))
        }
        return entityManager.createQuery(query).resultList
    }

    fun readDefaultMailTemplate(mail: Mail): MailTemplate =
        findDefaultMailtemplate(mail) ?: throw MailTemplateNotConfiguredException(mail)

    fun readMailTemplate(id: Long): MailTemplate {
        return entityManager.find(MailTemplate::class.java, id)
            ?: throw MailTemplateNotFoundException(id)
    }

    fun createMailtemplate(mailTemplate: MailTemplate): MailTemplate {
        validateObject(mailTemplate)
        if (mailTemplate.isDefaultMailtemplate) {
            throw InputValidationFailedException(ERROR_CODE_MAIL_TEMPLATE_CANNOT_BE_CREATED_AS_SYSTEM_MAIL_TEMPLATE)
        }
        // Ensure ID is not set for new entities - let database auto-generate
        mailTemplate.id = 0
        entityManager.persist(mailTemplate)
        return mailTemplate
    }

    fun updateMailtemplate(id: Long, mailTemplate: MailTemplate): MailTemplate {
        validateObject(mailTemplate)
        val existingTemplate = readMailTemplate(id)
        if (mailTemplate.isDefaultMailtemplate != existingTemplate.isDefaultMailtemplate ||
            existingTemplate.isDefaultMailtemplate && mailTemplate.mail != existingTemplate.mail
        ) {
            throw InputValidationFailedException(ERROR_CODE_SYSTEM_MAIL_TEMPLATE_CANNOT_BE_CONVERTED)
        }

        existingTemplate.apply {
            this.mailTemplateNaam = mailTemplate.mailTemplateNaam
            this.onderwerp = mailTemplate.onderwerp
            this.body = mailTemplate.body
            this.mail = mailTemplate.mail
            this.isDefaultMailtemplate = mailTemplate.isDefaultMailtemplate
        }

        return entityManager.merge(existingTemplate).also {
            mailTemplateKoppelingenService.listZaaktypeUuidsLinkedTo(id).forEach(zaaktypeConfigurationService::evict)
        }
    }

    fun storeMailtemplate(mailTemplate: MailTemplate): MailTemplate {
        validateObject(mailTemplate)
        return if (mailTemplate.id != 0L && findMailtemplate(mailTemplate.id) != null) {
            updateMailtemplate(mailTemplate.id, mailTemplate)
        } else {
            createMailtemplate(mailTemplate)
        }
    }

    private fun findMailtemplate(id: Long): MailTemplate? = entityManager.find(MailTemplate::class.java, id)
}
