/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.signalering

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.date.shouldBeAfter
import io.kotest.matchers.date.shouldBeBefore
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.spyk
import io.mockk.verify
import jakarta.enterprise.inject.Instance
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceException
import jakarta.persistence.Query
import jakarta.persistence.TypedQuery
import jakarta.persistence.criteria.CriteriaBuilder
import jakarta.persistence.criteria.CriteriaDelete
import jakarta.persistence.criteria.CriteriaQuery
import jakarta.persistence.criteria.Order
import jakarta.persistence.criteria.Path
import jakarta.persistence.criteria.Predicate
import jakarta.persistence.criteria.Root
import kotlinx.coroutines.Dispatchers
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.generated.VertrouwelijkheidaanduidingEnum
import nl.info.client.zgw.model.createMedewerkerIdentificatie
import nl.info.client.zgw.model.createRolMedewerker
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.shared.ZgwApiService
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.test.org.flowable.task.api.createTestTask
import nl.info.zac.app.informatieobjecten.converter.RestInformatieobjectConverter
import nl.info.zac.app.signalering.model.RestSignaleringPageParameters
import nl.info.zac.app.zaak.converter.RestZaakOverzichtConverter
import nl.info.zac.app.zaak.model.createRESTZaakOverzicht
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.event.EventingService
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.identity.model.createGroup
import nl.info.zac.identity.model.createUser
import nl.info.zac.log.CapturedLogText
import nl.info.zac.log.LogCapture
import nl.info.zac.log.toCapturedLogText
import nl.info.zac.mail.MailService
import nl.info.zac.mail.model.createMailAdres
import nl.info.zac.mailtemplates.model.MailGegevens
import nl.info.zac.mailtemplates.model.createMailTemplate
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.output.createTaakRechten
import nl.info.zac.search.SearchService
import nl.info.zac.search.model.SorteerRichting
import nl.info.zac.search.model.SorteerVeld
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.signalering.model.InvalidSignalering
import nl.info.zac.signalering.model.Signalering
import nl.info.zac.signalering.model.SignaleringInstellingen
import nl.info.zac.signalering.model.SignaleringInstellingenZoekParameters
import nl.info.zac.signalering.model.SignaleringSubject
import nl.info.zac.signalering.model.SignaleringTarget
import nl.info.zac.signalering.model.SignaleringType
import nl.info.zac.signalering.model.SignaleringZoekParameters
import nl.info.zac.signalering.model.createSignalering
import nl.info.zac.signalering.model.createSignaleringInstellingen
import nl.info.zac.signalering.model.createSignaleringType
import nl.info.zac.signalering.model.createSignaleringZoekParameters
import nl.info.zac.time.ZacTime
import nl.info.zac.websocket.event.ScreenEvent
import nl.info.zac.websocket.event.ScreenEventType
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import org.flowable.task.api.TaskInfo
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID
import java.util.concurrent.locks.ReentrantLock
import java.util.logging.Handler
import java.util.logging.Level
import java.util.logging.LogRecord
import java.util.logging.Logger

@Suppress("LargeClass")
class SignaleringServiceTest : BehaviorSpec({
    val drcClientService = mockk<DrcClientService>()
    val eventingService = mockk<EventingService>()
    val flowableTaskService = mockk<FlowableTaskService>()
    val mailService = mockk<MailService>()
    val signaleringenMailHelper = mockk<SignaleringMailHelper>()
    val zrcClientService = mockk<ZrcClientService>()
    val restZaakOverzichtConverter = mockk<RestZaakOverzichtConverter>()
    val restInformatieobjectConverter = mockk<RestInformatieobjectConverter>()
    val entityManager = mockk<EntityManager>()
    val criteriaBuilder = mockk<CriteriaBuilder>()
    val criteriaDeleteSignalering = mockk<CriteriaDelete<Signalering>>()
    val rootSignalering = mockk<Root<Signalering>>()
    val pathTijdstip = mockk<Path<Long>>()
    val pathSignaleringTijdstip = mockk<Path<ZonedDateTime>>()
    val pathTarget = mockk<Path<Any>>()
    val query = mockk<Query>()
    val loggedInUserInstance = mockk<Instance<LoggedInUser>>()
    val criteriaQuery = mockk<CriteriaQuery<Signalering>>()
    val predicate = mockk<Predicate>()
    val order = mockk<Order>()
    val typedQuery = mockk<TypedQuery<Signalering>>()
    val searchService = mockk<SearchService>()
    val zgwApiService = mockk<ZgwApiService>()
    val policyService = mockk<PolicyService>()
    val zaakspecifiekeAutorisatieService = mockk<ZaakspecifiekeAutorisatieService>()
    val signaleringService = SignaleringService(
        entityManager = entityManager,
        drcClientService = drcClientService,
        eventingService = eventingService,
        flowableTaskService = flowableTaskService,
        mailService = mailService,
        signaleringenMailHelper = signaleringenMailHelper,
        zrcClientService = zrcClientService,
        restZaakOverzichtConverter = restZaakOverzichtConverter,
        restInformatieobjectConverter = restInformatieobjectConverter,
        loggedInUserInstance = loggedInUserInstance,
        searchService = searchService,
        zgwApiService = zgwApiService,
        policyService = policyService,
        zaakspecifiekeAutorisatieService = zaakspecifiekeAutorisatieService,
        dispatcher = Dispatchers.IO
    )

    afterEach {
        checkUnnecessaryStub()
    }

    given("signaleringen older than two days") {
        val now = ZacTime.now()
        val deleteOlderThanDays = 2L
        val zoneDateTimeSlot = slot<ZonedDateTime>()
        every { entityManager.criteriaBuilder } returns criteriaBuilder
        every { criteriaBuilder.createCriteriaDelete(Signalering::class.java) } returns criteriaDeleteSignalering
        every { criteriaDeleteSignalering.from(Signalering::class.java) } returns rootSignalering
        every { rootSignalering.get<Long>("tijdstip") } returns pathTijdstip
        every { criteriaBuilder.lessThan(any(), capture(zoneDateTimeSlot)) } returns mockk<Predicate>()
        every { criteriaDeleteSignalering.where(any<Predicate>()) } returns criteriaDeleteSignalering
        every { entityManager.createQuery(criteriaDeleteSignalering) } returns query
        every { query.executeUpdate() } returns 2

        `when`("signaleringen older than two days are deleted") {
            val (deletedCount, records) = LogCapture(SignaleringService::class).use { logCapture ->
                signaleringService.deleteOldSignaleringen(deleteOlderThanDays) to logCapture.records
            }

            then("the deletion is logged with its count, outcome SUCCESS and its duration") {
                with(records.single { it.fields["event"] == "OldSignaleringenDeletionCompleted" }) {
                    level shouldBe Level.INFO
                    fields["olderThanDays"] shouldBe 2L
                    fields["deletedCount"] shouldBe 2
                    fields["outcome"] shouldBe "SUCCESS"
                    fields["durationMs"].shouldNotBeNull()
                }
            }

            then("old signaleringen have been deleted") {
                deletedCount shouldBe 2
                with(zoneDateTimeSlot.captured) {
                    this shouldBeAfter now.minusDays(deleteOlderThanDays)
                    // allow for some seconds difference for slow running tests
                    this shouldBeBefore now.minusDays(deleteOlderThanDays).plusSeconds(10)
                }
            }
        }
    }

    given("signaleringen older than two days whose deletion fails in the database") {
        val persistenceException = PersistenceException("fakeMessage")
        every { entityManager.criteriaBuilder } returns criteriaBuilder
        every { criteriaBuilder.createCriteriaDelete(Signalering::class.java) } returns criteriaDeleteSignalering
        every { criteriaDeleteSignalering.from(Signalering::class.java) } returns rootSignalering
        every { rootSignalering.get<Long>("tijdstip") } returns pathTijdstip
        every { criteriaBuilder.lessThan(any(), any<ZonedDateTime>()) } returns mockk<Predicate>()
        every { criteriaDeleteSignalering.where(any<Predicate>()) } returns criteriaDeleteSignalering
        every { entityManager.createQuery(criteriaDeleteSignalering) } returns query
        every { query.executeUpdate() } throws persistenceException

        `when`("signaleringen older than two days are deleted") {
            val records = LogCapture(SignaleringService::class).use { logCapture ->
                shouldThrow<PersistenceException> { signaleringService.deleteOldSignaleringen(2L) }
                logCapture.records
            }

            then("the failure is logged as a warning with outcome FAILURE and the error type, and is thrown again") {
                with(records.single { it.fields["event"] == "OldSignaleringenDeletionCompleted" }) {
                    level shouldBe Level.WARNING
                    fields["deletedCount"] shouldBe null
                    fields["outcome"] shouldBe "FAILURE"
                    fields["errorType"] shouldBe PersistenceException::class.java.name
                }
            }
        }
    }

    given("A task signalering of type 'task expired'") {
        val zaak = createZaak()
        val task = createTestTask(
            scopeType = "cmmn",
            caseVariables = mapOf(
                "zaakUUID" to zaak.uuid
            )
        )
        val signalering = createSignalering(
            taskInfo = task,
            targetUser = createUser(),
            type = createSignaleringType(
                type = SignaleringType.Type.TAAK_VERLOPEN,
                subjecttype = SignaleringSubject.TAAK
            ),
            zaak = null
        )
        val gemeenteMailAdres = createMailAdres("fake-gemeente@example.com")
        val signaleringMail = SignaleringTarget.Mail("testName", "test@example.com")
        val mailTemplate = createMailTemplate()
        val mailBody = "fakeMailBody"
        val mailGegevensSlot = slot<MailGegevens>()
        every { signaleringenMailHelper.getTargetMail(signalering) } returns signaleringMail
        every { mailService.getGemeenteMailAdres() } returns gemeenteMailAdres
        every { signaleringenMailHelper.getMailTemplate(signalering) } returns mailTemplate
        every { flowableTaskService.readTask(task.id) } returns task
        every { zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { mailService.sendMail(capture(mailGegevensSlot), any()) } returns mailBody

        `when`("the signalering email is sent") {
            val isSent = signaleringService.sendSignalering(signalering)

            then("it reports that the mail server accepted the e-mail") {
                isSent shouldBe true
            }

            and("the signalering is sent to the correct service") {
                verify(exactly = 1) {
                    mailService.sendMail(any(), any())
                }
                with(mailGegevensSlot.captured) {
                    from shouldBe gemeenteMailAdres
                    to.email shouldBe signaleringMail.emailadres
                    to.name shouldBe signaleringMail.naam
                    replyTo shouldBe null
                    subject shouldBe mailTemplate.onderwerp
                    body shouldBe mailTemplate.body
                    vertrouwelijkheidaanduiding shouldBe VertrouwelijkheidaanduidingEnum.OPENBAAR
                }
            }
        }
    }

    given("A task signalering of type 'task expired' whose e-mail the mail server refuses") {
        val zaak = createZaak()
        val task = createTestTask(
            scopeType = "cmmn",
            caseVariables = mapOf(
                "zaakUUID" to zaak.uuid
            )
        )
        val signalering = createSignalering(
            taskInfo = task,
            targetUser = createUser(),
            type = createSignaleringType(
                type = SignaleringType.Type.TAAK_VERLOPEN,
                subjecttype = SignaleringSubject.TAAK
            ),
            zaak = null
        )
        every {
            signaleringenMailHelper.getTargetMail(signalering)
        } returns SignaleringTarget.Mail("testName", "test@example.com")
        every { mailService.getGemeenteMailAdres() } returns createMailAdres("fake-gemeente@example.com")
        every { signaleringenMailHelper.getMailTemplate(signalering) } returns createMailTemplate()
        every { flowableTaskService.readTask(task.id) } returns task
        every { zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { mailService.sendMail(any(), any()) } returns null

        `when`("the signalering email is sent") {
            val isSent = signaleringService.sendSignalering(signalering)

            then("it reports that the e-mail was not sent, so that the caller does not record it as sent") {
                isSent shouldBe false
            }
        }
    }

    given("A zaken signalering of type ZAAK_OP_NAAM sorted by SIGNALERING_TIJDSTIP DESC (the default)") {
        val signalering = createSignalering()
        val zaak = createZaak()
        val restZaakOverzicht = createRESTZaakOverzicht()
        val pageNumber = 0
        val pageSize = 5
        val restPageParameters = RestSignaleringPageParameters(
            page = pageNumber,
            rows = pageSize,
            sortField = SorteerVeld.SIGNALERING_TIJDSTIP,
            sortOrder = SorteerRichting.DESC
        )
        val loggedInUser = createLoggedInUser()

        every { entityManager.criteriaBuilder } returns criteriaBuilder
        every { entityManager.createQuery(criteriaQuery) } returns typedQuery

        every { criteriaBuilder.createQuery(Signalering::class.java) } returns criteriaQuery
        every { criteriaBuilder.equal(pathTarget, SignaleringTarget.USER) } returns predicate
        every { criteriaBuilder.equal(pathTarget, loggedInUser.username) } returns predicate
        every { criteriaBuilder.equal(pathTarget, SignaleringSubject.ZAAK) } returns predicate
        every { criteriaBuilder.and(*anyVararg<Predicate>()) } returns predicate
        every { criteriaBuilder.desc(pathTijdstip) } returns order

        every { criteriaQuery.from(Signalering::class.java) } returns rootSignalering
        every { criteriaQuery.select(rootSignalering) } returns criteriaQuery
        every { criteriaQuery.where(any<Predicate>()) } returns criteriaQuery
        every { criteriaQuery.orderBy(order) } returns criteriaQuery

        every { rootSignalering.get<Any>("targettype") } returns pathTarget
        every { rootSignalering.get<Any>("target") } returns pathTarget
        every { rootSignalering.get<Any>("type") } returns pathTarget
        every { rootSignalering.get<Long>("tijdstip") } returns pathTijdstip

        every { pathTarget.get<Any>("id") } returns pathTarget
        every { pathTarget.`in`(listOf("ZAAK_OP_NAAM")) } returns predicate
        every { pathTarget.get<Any>("subjecttype") } returns pathTarget

        every { typedQuery.setFirstResult(pageNumber) } returns typedQuery
        every { typedQuery.setMaxResults(pageSize) } returns typedQuery
        every { typedQuery.resultList } returns listOf(signalering)

        every { zrcClientService.readZaak(UUID.fromString(signalering.subject)) } returns zaak
        every { zgwApiService.findBehandelaarMedewerkerRoleForZaak(any()) } returns createRolMedewerker(
            medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = loggedInUser.username)
        )
        every { restZaakOverzichtConverter.convertToDashboardZaakOverzichtOrNull(zaak, loggedInUser) } returns restZaakOverzicht

        `when`("listing first page of zaken signaleringen") {
            val result = signaleringService.listCheckedZakenSignaleringenPage(
                SignaleringType.Type.ZAAK_OP_NAAM,
                restPageParameters,
                loggedInUser
            ).valid

            then("paging is used to return the signalering") {
                result.size shouldBe 1
                verify(exactly = 1) {
                    typedQuery.firstResult = pageNumber
                    typedQuery.maxResults = pageSize
                    typedQuery.resultList
                }
            }
        }
    }

    given("Three zaak signaleringen and a request to sort by identificatie ascending") {
        val signaleringA = createSignalering()
        val signaleringB = createSignalering()
        val signaleringC = createSignalering()
        val zaakA = createZaak()
        val zaakB = createZaak()
        val zaakC = createZaak()
        val overzichtCharlie = createRESTZaakOverzicht().apply { identificatie = "ZAAK-C" }
        val overzichtAlpha = createRESTZaakOverzicht().apply { identificatie = "ZAAK-A" }
        val overzichtBravo = createRESTZaakOverzicht().apply { identificatie = "ZAAK-B" }
        val pageParameters = RestSignaleringPageParameters(
            page = 0,
            rows = 2,
            sortField = SorteerVeld.ZAAK_IDENTIFICATIE,
            sortOrder = SorteerRichting.ASC
        )
        val loggedInUser = createLoggedInUser()

        every { entityManager.criteriaBuilder } returns criteriaBuilder
        every { entityManager.createQuery(criteriaQuery) } returns typedQuery
        every { criteriaBuilder.createQuery(Signalering::class.java) } returns criteriaQuery
        every { criteriaBuilder.equal(pathTarget, SignaleringTarget.USER) } returns predicate
        every { criteriaBuilder.equal(pathTarget, loggedInUser.username) } returns predicate
        every { criteriaBuilder.equal(pathTarget, SignaleringSubject.ZAAK) } returns predicate
        every { criteriaBuilder.and(*anyVararg<Predicate>()) } returns predicate
        every { criteriaBuilder.desc(pathTijdstip) } returns order
        every { criteriaQuery.from(Signalering::class.java) } returns rootSignalering
        every { criteriaQuery.select(rootSignalering) } returns criteriaQuery
        every { criteriaQuery.where(any<Predicate>()) } returns criteriaQuery
        every { criteriaQuery.orderBy(order) } returns criteriaQuery
        every { rootSignalering.get<Any>("targettype") } returns pathTarget
        every { rootSignalering.get<Any>("target") } returns pathTarget
        every { rootSignalering.get<Any>("type") } returns pathTarget
        every { rootSignalering.get<Long>("tijdstip") } returns pathTijdstip
        every { pathTarget.get<Any>("id") } returns pathTarget
        every { pathTarget.`in`(listOf("ZAAK_OP_NAAM")) } returns predicate
        every { pathTarget.get<Any>("subjecttype") } returns pathTarget
        every { typedQuery.resultList } returns listOf(signaleringA, signaleringB, signaleringC)

        every { zrcClientService.readZaak(UUID.fromString(signaleringA.subject)) } returns zaakA
        every { zrcClientService.readZaak(UUID.fromString(signaleringB.subject)) } returns zaakB
        every { zrcClientService.readZaak(UUID.fromString(signaleringC.subject)) } returns zaakC
        every { zgwApiService.findBehandelaarMedewerkerRoleForZaak(any()) } returns createRolMedewerker(
            medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = loggedInUser.username)
        )
        every { restZaakOverzichtConverter.convertToDashboardZaakOverzichtOrNull(zaakA, loggedInUser) } returns overzichtCharlie
        every { restZaakOverzichtConverter.convertToDashboardZaakOverzichtOrNull(zaakB, loggedInUser) } returns overzichtAlpha
        every { restZaakOverzichtConverter.convertToDashboardZaakOverzichtOrNull(zaakC, loggedInUser) } returns overzichtBravo

        `when`("listing the first page") {
            val result = signaleringService.listCheckedZakenSignaleringenPage(
                SignaleringType.Type.ZAAK_OP_NAAM,
                pageParameters,
                loggedInUser
            ).valid

            then("results are sorted by identificatie ascending and sliced to the page size") {
                result shouldBe listOf(overzichtAlpha, overzichtBravo)
            }
            then("the JPA query is run without firstResult / maxResults — paging is applied in memory") {
                verify(exactly = 0) {
                    typedQuery.firstResult = any()
                    typedQuery.maxResults = any()
                }
            }
        }
    }

    given("A request to sort zaken signaleringen by a SorteerVeld this endpoint does not support") {
        val pageParameters = RestSignaleringPageParameters(
            page = 0,
            rows = 5,
            sortField = SorteerVeld.TAAK_NAAM,
            sortOrder = SorteerRichting.ASC
        )
        val loggedInUser = createLoggedInUser()

        `when`("listCheckedZakenSignaleringenPage is called") {
            val exception = shouldThrow<InputValidationFailedException> {
                signaleringService.listCheckedZakenSignaleringenPage(
                    SignaleringType.Type.ZAAK_OP_NAAM,
                    pageParameters,
                    loggedInUser
                )
            }

            then("validation fails before the JPA query runs and the message lists supported fields") {
                exception.message!! shouldContain "TAAK_NAAM"
                exception.message!! shouldContain "ZAAK_IDENTIFICATIE"
                exception.message!! shouldContain "ZAAK_STARTDATUM"
            }
        }
    }

    given("Three zaak signaleringen and a request to sort by startdatum descending on page 1 with two rows per page") {
        val signaleringA = createSignalering()
        val signaleringB = createSignalering()
        val signaleringC = createSignalering()
        val zaakA = createZaak()
        val zaakB = createZaak()
        val zaakC = createZaak()
        val overzichtOld = createRESTZaakOverzicht().apply { startdatum = LocalDate.of(2024, 1, 1) }
        val overzichtMid = createRESTZaakOverzicht().apply { startdatum = LocalDate.of(2025, 1, 1) }
        val overzichtNew = createRESTZaakOverzicht().apply { startdatum = LocalDate.of(2026, 1, 1) }
        val pageParameters = RestSignaleringPageParameters(
            page = 1,
            rows = 2,
            sortField = SorteerVeld.ZAAK_STARTDATUM,
            sortOrder = SorteerRichting.DESC
        )
        val loggedInUser = createLoggedInUser()

        every { entityManager.criteriaBuilder } returns criteriaBuilder
        every { entityManager.createQuery(criteriaQuery) } returns typedQuery
        every { criteriaBuilder.createQuery(Signalering::class.java) } returns criteriaQuery
        every { criteriaBuilder.equal(pathTarget, SignaleringTarget.USER) } returns predicate
        every { criteriaBuilder.equal(pathTarget, loggedInUser.username) } returns predicate
        every { criteriaBuilder.equal(pathTarget, SignaleringSubject.ZAAK) } returns predicate
        every { criteriaBuilder.and(*anyVararg<Predicate>()) } returns predicate
        every { criteriaBuilder.desc(pathTijdstip) } returns order
        every { criteriaQuery.from(Signalering::class.java) } returns rootSignalering
        every { criteriaQuery.select(rootSignalering) } returns criteriaQuery
        every { criteriaQuery.where(any<Predicate>()) } returns criteriaQuery
        every { criteriaQuery.orderBy(order) } returns criteriaQuery
        every { rootSignalering.get<Any>("targettype") } returns pathTarget
        every { rootSignalering.get<Any>("target") } returns pathTarget
        every { rootSignalering.get<Any>("type") } returns pathTarget
        every { rootSignalering.get<Long>("tijdstip") } returns pathTijdstip
        every { pathTarget.get<Any>("id") } returns pathTarget
        every { pathTarget.`in`(listOf("ZAAK_OP_NAAM")) } returns predicate
        every { pathTarget.get<Any>("subjecttype") } returns pathTarget
        every { typedQuery.resultList } returns listOf(signaleringA, signaleringB, signaleringC)

        every { zrcClientService.readZaak(UUID.fromString(signaleringA.subject)) } returns zaakA
        every { zrcClientService.readZaak(UUID.fromString(signaleringB.subject)) } returns zaakB
        every { zrcClientService.readZaak(UUID.fromString(signaleringC.subject)) } returns zaakC
        every { zgwApiService.findBehandelaarMedewerkerRoleForZaak(any()) } returns createRolMedewerker(
            medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = loggedInUser.username)
        )
        every { restZaakOverzichtConverter.convertToDashboardZaakOverzichtOrNull(zaakA, loggedInUser) } returns overzichtMid
        every { restZaakOverzichtConverter.convertToDashboardZaakOverzichtOrNull(zaakB, loggedInUser) } returns overzichtNew
        every { restZaakOverzichtConverter.convertToDashboardZaakOverzichtOrNull(zaakC, loggedInUser) } returns overzichtOld

        `when`("listing the second page") {
            val result = signaleringService.listCheckedZakenSignaleringenPage(
                SignaleringType.Type.ZAAK_OP_NAAM,
                pageParameters,
                loggedInUser
            ).valid

            then("results are sorted by startdatum descending and the second page is returned") {
                result shouldBe listOf(overzichtOld)
            }
        }
    }

    given("Three zaak signaleringen with distinct zaaktype and omschrijving values") {
        val signaleringA = createSignalering()
        val signaleringB = createSignalering()
        val signaleringC = createSignalering()
        val zaakA = createZaak()
        val zaakB = createZaak()
        val zaakC = createZaak()
        val overzichtZonnepanelen = createRESTZaakOverzicht().apply {
            zaaktype = "Zonnepanelen"
            omschrijving = "Bravo"
        }
        val overzichtAanvraag = createRESTZaakOverzicht().apply {
            zaaktype = "Aanvraag"
            omschrijving = "Charlie"
        }
        val overzichtMelding = createRESTZaakOverzicht().apply {
            zaaktype = "Melding"
            omschrijving = "Alpha"
        }
        val loggedInUser = createLoggedInUser()

        every { entityManager.criteriaBuilder } returns criteriaBuilder
        every { entityManager.createQuery(criteriaQuery) } returns typedQuery
        every { criteriaBuilder.createQuery(Signalering::class.java) } returns criteriaQuery
        every { criteriaBuilder.equal(pathTarget, SignaleringTarget.USER) } returns predicate
        every { criteriaBuilder.equal(pathTarget, loggedInUser.username) } returns predicate
        every { criteriaBuilder.equal(pathTarget, SignaleringSubject.ZAAK) } returns predicate
        every { criteriaBuilder.and(*anyVararg<Predicate>()) } returns predicate
        every { criteriaBuilder.desc(pathTijdstip) } returns order
        every { criteriaQuery.from(Signalering::class.java) } returns rootSignalering
        every { criteriaQuery.select(rootSignalering) } returns criteriaQuery
        every { criteriaQuery.where(any<Predicate>()) } returns criteriaQuery
        every { criteriaQuery.orderBy(order) } returns criteriaQuery
        every { rootSignalering.get<Any>("targettype") } returns pathTarget
        every { rootSignalering.get<Any>("target") } returns pathTarget
        every { rootSignalering.get<Any>("type") } returns pathTarget
        every { rootSignalering.get<Long>("tijdstip") } returns pathTijdstip
        every { pathTarget.get<Any>("id") } returns pathTarget
        every { pathTarget.`in`(listOf("ZAAK_OP_NAAM")) } returns predicate
        every { pathTarget.get<Any>("subjecttype") } returns pathTarget
        every { typedQuery.resultList } returns listOf(signaleringA, signaleringB, signaleringC)

        every { zrcClientService.readZaak(UUID.fromString(signaleringA.subject)) } returns zaakA
        every { zrcClientService.readZaak(UUID.fromString(signaleringB.subject)) } returns zaakB
        every { zrcClientService.readZaak(UUID.fromString(signaleringC.subject)) } returns zaakC
        every { zgwApiService.findBehandelaarMedewerkerRoleForZaak(any()) } returns createRolMedewerker(
            medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = loggedInUser.username)
        )
        every { restZaakOverzichtConverter.convertToDashboardZaakOverzichtOrNull(zaakA, loggedInUser) } returns overzichtZonnepanelen
        every { restZaakOverzichtConverter.convertToDashboardZaakOverzichtOrNull(zaakB, loggedInUser) } returns overzichtAanvraag
        every { restZaakOverzichtConverter.convertToDashboardZaakOverzichtOrNull(zaakC, loggedInUser) } returns overzichtMelding

        `when`("sorting by ZAAK_ZAAKTYPE ascending") {
            val result = signaleringService.listCheckedZakenSignaleringenPage(
                SignaleringType.Type.ZAAK_OP_NAAM,
                RestSignaleringPageParameters(
                    page = 0,
                    rows = 5,
                    sortField = SorteerVeld.ZAAK_ZAAKTYPE,
                    sortOrder = SorteerRichting.ASC
                ),
                loggedInUser
            ).valid

            then("rows are returned in zaaktype-ascending order") {
                result shouldBe listOf(overzichtAanvraag, overzichtMelding, overzichtZonnepanelen)
            }
        }

        `when`("sorting by ZAAK_OMSCHRIJVING ascending") {
            val result = signaleringService.listCheckedZakenSignaleringenPage(
                SignaleringType.Type.ZAAK_OP_NAAM,
                RestSignaleringPageParameters(
                    page = 0,
                    rows = 5,
                    sortField = SorteerVeld.ZAAK_OMSCHRIJVING,
                    sortOrder = SorteerRichting.ASC
                ),
                loggedInUser
            ).valid

            then("rows are returned in omschrijving-ascending order") {
                result shouldBe listOf(overzichtMelding, overzichtZonnepanelen, overzichtAanvraag)
            }
        }
    }

    given("No zaak signaleringen exist for the user and a sort is requested") {
        val loggedInUser = createLoggedInUser()
        val pageParameters = RestSignaleringPageParameters(
            page = 0,
            rows = 5,
            sortField = SorteerVeld.ZAAK_IDENTIFICATIE,
            sortOrder = SorteerRichting.ASC
        )

        every { entityManager.criteriaBuilder } returns criteriaBuilder
        every { entityManager.createQuery(criteriaQuery) } returns typedQuery
        every { criteriaBuilder.createQuery(Signalering::class.java) } returns criteriaQuery
        every { criteriaBuilder.equal(pathTarget, SignaleringTarget.USER) } returns predicate
        every { criteriaBuilder.equal(pathTarget, loggedInUser.username) } returns predicate
        every { criteriaBuilder.equal(pathTarget, SignaleringSubject.ZAAK) } returns predicate
        every { criteriaBuilder.and(*anyVararg<Predicate>()) } returns predicate
        every { criteriaBuilder.desc(pathTijdstip) } returns order
        every { criteriaQuery.from(Signalering::class.java) } returns rootSignalering
        every { criteriaQuery.select(rootSignalering) } returns criteriaQuery
        every { criteriaQuery.where(any<Predicate>()) } returns criteriaQuery
        every { criteriaQuery.orderBy(order) } returns criteriaQuery
        every { rootSignalering.get<Any>("targettype") } returns pathTarget
        every { rootSignalering.get<Any>("target") } returns pathTarget
        every { rootSignalering.get<Any>("type") } returns pathTarget
        every { rootSignalering.get<Long>("tijdstip") } returns pathTijdstip
        every { pathTarget.get<Any>("id") } returns pathTarget
        every { pathTarget.`in`(listOf("ZAAK_OP_NAAM")) } returns predicate
        every { pathTarget.get<Any>("subjecttype") } returns pathTarget
        every { typedQuery.resultList } returns emptyList()

        `when`("listing the page") {
            val result = signaleringService.listCheckedZakenSignaleringenPage(
                SignaleringType.Type.ZAAK_OP_NAAM,
                pageParameters,
                loggedInUser
            ).valid

            then("an empty list is returned without invoking the ZRC client") {
                result shouldBe emptyList()
                verify(exactly = 0) { zrcClientService.readZaak(any<UUID>()) }
            }
        }
    }

    val pathId = mockk<Path<Long>>()

    fun stubListSignaleringen(
        signaleringenZoekParameters: SignaleringZoekParameters,
        listedSignaleringen: List<Signalering>
    ) {
        every { entityManager.criteriaBuilder } returns criteriaBuilder
        every { criteriaBuilder.createQuery(Signalering::class.java) } returns criteriaQuery
        every { criteriaQuery.from(Signalering::class.java) } returns rootSignalering
        every { criteriaQuery.select(rootSignalering) } returns criteriaQuery
        every { rootSignalering.get<Any>("type") } returns pathTarget
        every { rootSignalering.get<Any>("subject") } returns pathTarget
        every { pathTarget.get<Any>("subjecttype") } returns pathTarget
        every { rootSignalering.get<Any>("tijdstip") } returns pathTarget
        every { criteriaBuilder.equal(pathTarget, signaleringenZoekParameters.subjecttype) } returns predicate
        every { criteriaBuilder.equal(pathTarget, signaleringenZoekParameters.subject) } returns predicate
        every { criteriaBuilder.and(*anyVararg<Predicate>()) } returns predicate
        every { criteriaQuery.where(any<Predicate>()) } returns criteriaQuery
        every { criteriaQuery.orderBy(any<Order>()) } returns criteriaQuery
        every { criteriaBuilder.desc(pathTarget) } returns order
        every { entityManager.createQuery(any<CriteriaQuery<Signalering>>()).resultList } returns listedSignaleringen
    }

    fun stubDeleteSignaleringenWithIds(signaleringIds: List<Long>, deletedCount: Int) {
        every { criteriaBuilder.createCriteriaDelete(Signalering::class.java) } returns criteriaDeleteSignalering
        every { criteriaDeleteSignalering.from(Signalering::class.java) } returns rootSignalering
        every { rootSignalering.get<Long>("id") } returns pathId
        every { pathId.`in`(signaleringIds) } returns predicate
        every { criteriaDeleteSignalering.where(predicate) } returns criteriaDeleteSignalering
        every { entityManager.createQuery(criteriaDeleteSignalering) } returns query
        every { query.executeUpdate() } returns deletedCount
    }

    fun createSignaleringWithId(signaleringId: Long) =
        spyk(createSignalering(targetUser = createUser(username = "fakeId1"))) { every { id } returns signaleringId }

    given("No zaak signaleringen for the given signalering zoek parameters with a subject type and subject") {
        val signaleringenZoekParameters = createSignaleringZoekParameters()
        stubListSignaleringen(signaleringenZoekParameters = signaleringenZoekParameters, listedSignaleringen = emptyList())

        `when`("signaleringen are requested to be deleted") {
            val deletedCount = signaleringService.deleteSignaleringen(signaleringenZoekParameters)

            then("nothing is deleted, no delete query is run and no screen event is sent") {
                deletedCount shouldBe 0
                verify(exactly = 0) { pathId.`in`(any<Collection<*>>()) }
                verify(exactly = 0) { eventingService.sendAfterCommit(any<ScreenEvent>()) }
            }
        }
    }

    given(
        """
        A zaak signalering that a concurrent request deleted after it was listed,
        and corresponding signalering zoek parameters with a subject type and subject
        """
    ) {
        val signaleringenZoekParameters = createSignaleringZoekParameters()
        stubListSignaleringen(
            signaleringenZoekParameters = signaleringenZoekParameters,
            listedSignaleringen = listOf(createSignaleringWithId(1L))
        )
        stubDeleteSignaleringenWithIds(signaleringIds = listOf(1L), deletedCount = 0)

        `when`("signaleringen are requested to be deleted") {
            val deletedCount = signaleringService.deleteSignaleringen(signaleringenZoekParameters)

            then("no signalering is deleted, without an error, and no screen event is sent") {
                deletedCount shouldBe 0
                verify(exactly = 0) { eventingService.sendAfterCommit(any<ScreenEvent>()) }
            }
        }
    }

    given(
        """
        Two zaak signaleringen each with the same target and corresponding signalering zoek parameters with a subject type and subject
        """
    ) {
        val signaleringenZoekParameters = createSignaleringZoekParameters()
        stubListSignaleringen(
            signaleringenZoekParameters = signaleringenZoekParameters,
            listedSignaleringen = listOf(createSignaleringWithId(1L), createSignaleringWithId(2L))
        )
        stubDeleteSignaleringenWithIds(signaleringIds = listOf(1L, 2L), deletedCount = 2)
        every { eventingService.sendAfterCommit(any<ScreenEvent>()) } returns Unit

        `when`("signaleringen are requested to be deleted") {
            val deletedCount = signaleringService.deleteSignaleringen(signaleringenZoekParameters)

            then(
                """
                only the two listed signaleringen are deleted in one bulk delete, so a signalering that is created
                after the listing is not deleted
                """
            ) {
                deletedCount shouldBe 2
                verify(exactly = 1) { pathId.`in`(listOf(1L, 2L)) }
            }
            and("only one screen event is sent, because both signaleringen have the same target and type") {
                verify(exactly = 1) { eventingService.sendAfterCommit(any<ScreenEvent>()) }
            }
        }
    }

    given(
        """
        Two taken signaleringen of type TAAK_OP_NAAM of which only the taak of the first belongs to a zaakspecifiek
        geautoriseerde zaak
        """
    ) {
        val loggedInUser = createLoggedInUser()
        val taakSignaleringType = createSignaleringType(
            type = SignaleringType.Type.TAAK_OP_NAAM,
            subjecttype = SignaleringSubject.TAAK
        )
        val zaakspecifiekGeautoriseerdeTaak = createTestTask(
            id = "fakeTaakId1",
            assignee = loggedInUser.username,
            caseVariables = mapOf(
                "zaakIdentificatie" to "fakeZaakIdentificatie1",
                "zaaktypeOmschrijving" to "fakeZaaktypeOmschrijving"
            )
        )
        val otherTaak = createTestTask(
            id = "fakeTaakId2",
            assignee = loggedInUser.username,
            caseVariables = mapOf(
                "zaakIdentificatie" to "fakeZaakIdentificatie2",
                "zaaktypeOmschrijving" to "fakeZaaktypeOmschrijving"
            )
        )
        every { loggedInUserInstance.get() } returns loggedInUser
        every { entityManager.criteriaBuilder } returns criteriaBuilder
        every { entityManager.createQuery(criteriaQuery) } returns typedQuery
        every { criteriaBuilder.createQuery(Signalering::class.java) } returns criteriaQuery
        every { criteriaBuilder.equal(pathTarget, SignaleringTarget.USER) } returns predicate
        every { criteriaBuilder.equal(pathTarget, loggedInUser.username) } returns predicate
        every { criteriaBuilder.equal(pathTarget, SignaleringSubject.TAAK) } returns predicate
        every { criteriaBuilder.and(*anyVararg<Predicate>()) } returns predicate
        every { criteriaBuilder.desc(pathTijdstip) } returns order
        every { criteriaQuery.from(Signalering::class.java) } returns rootSignalering
        every { criteriaQuery.select(rootSignalering) } returns criteriaQuery
        every { criteriaQuery.where(any<Predicate>()) } returns criteriaQuery
        every { criteriaQuery.orderBy(order) } returns criteriaQuery
        every { rootSignalering.get<Any>("targettype") } returns pathTarget
        every { rootSignalering.get<Any>("target") } returns pathTarget
        every { rootSignalering.get<Any>("type") } returns pathTarget
        every { rootSignalering.get<Long>("tijdstip") } returns pathTijdstip
        every { pathTarget.get<Any>("id") } returns pathTarget
        every { pathTarget.`in`(listOf("TAAK_OP_NAAM")) } returns predicate
        every { pathTarget.get<Any>("subjecttype") } returns pathTarget
        every { typedQuery.resultList } returns listOf(
            createSignalering(type = taakSignaleringType, zaak = null, taskInfo = zaakspecifiekGeautoriseerdeTaak),
            createSignalering(type = taakSignaleringType, zaak = null, taskInfo = otherTaak)
        )
        every { flowableTaskService.readTask("fakeTaakId1") } returns zaakspecifiekGeautoriseerdeTaak
        every { flowableTaskService.readTask("fakeTaakId2") } returns otherTaak
        every { policyService.readTaakRechten(any<TaskInfo>()) } returns createTaakRechten()
        every {
            searchService.listZaakspecifiekGeautoriseerdeWaarden(
                waarden = listOf("fakeTaakId1", "fakeTaakId2"),
                type = ZoekObjectType.TAAK,
                veld = "id"
            )
        } returns setOf("fakeTaakId1")

        `when`("the taken signaleringen are listed") {
            val restSignaleringTaskSummaries = signaleringService.listCheckedTakenSignaleringen(
                SignaleringType.Type.TAAK_OP_NAAM
            ).valid

            then("only the taak of the zaakspecifiek geautoriseerde zaak is marked as such") {
                restSignaleringTaskSummaries.map { it.id to it.isZaakspecifiekGeautoriseerd } shouldBe listOf(
                    "fakeTaakId1" to true,
                    "fakeTaakId2" to false
                )
            }
        }
    }

    fun stubUserSignaleringenQuery(loggedInUser: LoggedInUser, type: SignaleringType.Type, subjecttype: SignaleringSubject) {
        every { entityManager.criteriaBuilder } returns criteriaBuilder
        every { entityManager.createQuery(criteriaQuery) } returns typedQuery
        every { criteriaBuilder.createQuery(Signalering::class.java) } returns criteriaQuery
        every { criteriaBuilder.equal(pathTarget, SignaleringTarget.USER) } returns predicate
        every { criteriaBuilder.equal(pathTarget, loggedInUser.username) } returns predicate
        every { criteriaBuilder.equal(pathTarget, subjecttype) } returns predicate
        every { criteriaBuilder.and(*anyVararg<Predicate>()) } returns predicate
        every { criteriaBuilder.desc(pathTijdstip) } returns order
        every { criteriaQuery.from(Signalering::class.java) } returns rootSignalering
        every { criteriaQuery.select(rootSignalering) } returns criteriaQuery
        every { criteriaQuery.where(any<Predicate>()) } returns criteriaQuery
        every { criteriaQuery.orderBy(order) } returns criteriaQuery
        every { rootSignalering.get<Any>("targettype") } returns pathTarget
        every { rootSignalering.get<Any>("target") } returns pathTarget
        every { rootSignalering.get<Any>("type") } returns pathTarget
        every { rootSignalering.get<Long>("tijdstip") } returns pathTijdstip
        every { pathTarget.get<Any>("id") } returns pathTarget
        every { pathTarget.`in`(listOf(type.toString())) } returns predicate
        every { pathTarget.get<Any>("subjecttype") } returns pathTarget
    }

    fun createZaakSignalering(zaak: Zaak, targetUsername: String = "fakeLoggedInUserName") =
        createSignalering(zaak = zaak, targetUser = createUser(username = targetUsername))

    fun createZaakSignaleringWithId(signaleringId: Long, zaak: Zaak, targetUsername: String = "fakeLoggedInUserName") =
        spyk(createZaakSignalering(zaak = zaak, targetUsername = targetUsername)) { every { id } returns signaleringId }

    fun createBehandelaarRol(username: String) =
        createRolMedewerker(medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = username))

    fun captureSignaleringServiceWarnings(): MutableList<CapturedLogText> {
        val logRecords = mutableListOf<CapturedLogText>()
        Logger.getLogger(SignaleringService::class.java.name).addHandler(object : Handler() {
            override fun publish(logRecord: LogRecord) {
                if (logRecord.level == Level.WARNING) logRecords.add(logRecord.toCapturedLogText())
            }
            override fun flush() = Unit
            override fun close() = Unit
        })
        return logRecords
    }

    context("Deleting the zaak signaleringen of former behandelaren") {
        given("a zaak with behandelaar B and user signaleringen of B and of the previous behandelaar A") {
            val zaak = createZaak()
            stubListSignaleringen(
                signaleringenZoekParameters = SignaleringZoekParameters(SignaleringSubject.ZAAK, zaak.uuid.toString()),
                listedSignaleringen = listOf(
                    createZaakSignaleringWithId(signaleringId = 1L, zaak = zaak, targetUsername = "fakeUserA"),
                    createZaakSignalering(zaak = zaak, targetUsername = "fakeUserB")
                )
            )
            every { pathTarget.get<Any>("id") } returns pathTarget
            every { pathTarget.`in`(any<Collection<*>>()) } returns predicate
            every { zrcClientService.readZaak(zaak.uuid) } returns zaak
            val zaakLock = ReentrantLock()
            var isZaakLockHeldWhileReadingBehandelaar = false
            var isZaakLockHeldWhileDeleting = false
            every { zaakspecifiekeAutorisatieService.lockForZaak(zaak.uuid) } returns zaakLock
            every { zgwApiService.findBehandelaarMedewerkerRoleForZaak(zaak) } answers {
                isZaakLockHeldWhileReadingBehandelaar = zaakLock.isHeldByCurrentThread
                createBehandelaarRol("fakeUserB")
            }
            stubDeleteSignaleringenWithIds(signaleringIds = listOf(1L), deletedCount = 1)
            every { query.executeUpdate() } answers {
                isZaakLockHeldWhileDeleting = zaakLock.isHeldByCurrentThread
                1
            }
            every { eventingService.sendAfterCommit(any<ScreenEvent>()) } returns Unit

            `when`("the zaak signaleringen of former behandelaren are deleted") {
                val deletedCount = signaleringService.deleteZaakSignaleringenOfFormerBehandelaren(zaak.uuid)

                then("only the signalering of A is deleted") {
                    deletedCount shouldBe 1
                    verify(exactly = 1) { pathId.`in`(listOf(1L)) }
                }
                and(
                    """
                    the behandelaar is read and the signaleringen are deleted under the zaak lock that assigning
                    the zaak takes, so the lookup never sees the zaak between removing A and adding B as behandelaar
                    """
                ) {
                    isZaakLockHeldWhileReadingBehandelaar shouldBe true
                    isZaakLockHeldWhileDeleting shouldBe true
                    zaakLock.isLocked shouldBe false
                }
            }
        }

        given("a zaak without behandelaar and a user and a group signalering for it") {
            val zaak = createZaak()
            stubListSignaleringen(
                signaleringenZoekParameters = SignaleringZoekParameters(SignaleringSubject.ZAAK, zaak.uuid.toString()),
                listedSignaleringen = listOf(
                    createZaakSignaleringWithId(signaleringId = 1L, zaak = zaak, targetUsername = "fakeUserA"),
                    createSignalering(zaak = zaak, targetGroup = createGroup())
                )
            )
            every { pathTarget.get<Any>("id") } returns pathTarget
            every { pathTarget.`in`(any<Collection<*>>()) } returns predicate
            every { zrcClientService.readZaak(zaak.uuid) } returns zaak
            every { zaakspecifiekeAutorisatieService.lockForZaak(zaak.uuid) } returns ReentrantLock()
            every { zgwApiService.findBehandelaarMedewerkerRoleForZaak(zaak) } returns null
            stubDeleteSignaleringenWithIds(signaleringIds = listOf(1L), deletedCount = 1)
            every { eventingService.sendAfterCommit(any<ScreenEvent>()) } returns Unit

            `when`("the zaak signaleringen of former behandelaren are deleted") {
                val deletedCount = signaleringService.deleteZaakSignaleringenOfFormerBehandelaren(zaak.uuid)

                then("the user signalering is deleted and the group signalering is kept") {
                    deletedCount shouldBe 1
                    verify(exactly = 1) { pathId.`in`(listOf(1L)) }
                }
            }
        }
    }

    context("Listing zaken signaleringen that are no longer valid") {
        given("a page with a signalering of a zaak that now has another behandelaar and one of a valid zaak") {
            val loggedInUser = createLoggedInUser(username = "fakeLoggedInUserName")
            val reassignedZaak = createZaak()
            val zaak = createZaak()
            val overzicht = createRESTZaakOverzicht()
            val staleSignalering = createZaakSignalering(zaak = reassignedZaak)
            stubUserSignaleringenQuery(loggedInUser, SignaleringType.Type.ZAAK_OP_NAAM, SignaleringSubject.ZAAK)
            every { typedQuery.setFirstResult(0) } returns typedQuery
            every { typedQuery.setMaxResults(2) } returns typedQuery
            every { typedQuery.resultList } returns listOf(staleSignalering, createZaakSignalering(zaak = zaak))
            every { zrcClientService.readZaak(reassignedZaak.uuid) } returns reassignedZaak
            every { zrcClientService.readZaak(zaak.uuid) } returns zaak
            every {
                zgwApiService.findBehandelaarMedewerkerRoleForZaak(reassignedZaak)
            } returns createBehandelaarRol("fakeOtherUserName")
            every { zgwApiService.findBehandelaarMedewerkerRoleForZaak(zaak) } returns createBehandelaarRol(loggedInUser.username)
            every { restZaakOverzichtConverter.convertToDashboardZaakOverzichtOrNull(zaak, loggedInUser) } returns overzicht

            `when`("the first page of two zaken is listed") {
                val checkedZakenSignaleringen = signaleringService.listCheckedZakenSignaleringenPage(
                    SignaleringType.Type.ZAAK_OP_NAAM,
                    RestSignaleringPageParameters(
                        page = 0,
                        rows = 2,
                        sortField = SorteerVeld.SIGNALERING_TIJDSTIP,
                        sortOrder = SorteerRichting.DESC
                    ),
                    loggedInUser
                )

                then("only the valid zaak is returned as valid") {
                    checkedZakenSignaleringen.valid shouldBe listOf(overzicht)
                }
                and("the stale signalering is returned as invalid with its reason, without deleting it") {
                    checkedZakenSignaleringen.invalid.map { it.signalering to it.reason } shouldBe listOf(
                        staleSignalering to "the user is not the behandelaar of the zaak"
                    )
                    verify(exactly = 0) { criteriaBuilder.createCriteriaDelete(Signalering::class.java) }
                }
            }
        }

        given("a signalering of a zaak the user is behandelaar of but cannot read, and one of a valid zaak") {
            val loggedInUser = createLoggedInUser(username = "fakeLoggedInUserName")
            val unreadableZaak = createZaak()
            val zaak = createZaak()
            val overzicht = createRESTZaakOverzicht()
            val unreadableSignalering = createZaakSignalering(zaak = unreadableZaak)
            stubUserSignaleringenQuery(loggedInUser, SignaleringType.Type.ZAAK_OP_NAAM, SignaleringSubject.ZAAK)
            every { typedQuery.resultList } returns listOf(unreadableSignalering, createZaakSignalering(zaak = zaak))
            every { zrcClientService.readZaak(unreadableZaak.uuid) } returns unreadableZaak
            every { zrcClientService.readZaak(zaak.uuid) } returns zaak
            every { zgwApiService.findBehandelaarMedewerkerRoleForZaak(any()) } returns createBehandelaarRol(loggedInUser.username)
            every { restZaakOverzichtConverter.convertToDashboardZaakOverzichtOrNull(unreadableZaak, loggedInUser) } returns null
            every { restZaakOverzichtConverter.convertToDashboardZaakOverzichtOrNull(zaak, loggedInUser) } returns overzicht

            `when`("the zaken signaleringen are listed sorted by identificatie") {
                val checkedZakenSignaleringen = signaleringService.listCheckedZakenSignaleringenPage(
                    SignaleringType.Type.ZAAK_OP_NAAM,
                    RestSignaleringPageParameters(
                        page = 0,
                        rows = 5,
                        sortField = SorteerVeld.ZAAK_IDENTIFICATIE,
                        sortOrder = SorteerRichting.ASC
                    ),
                    loggedInUser
                )

                then("only the readable zaak is valid and the other signalering is invalid because of the read rights") {
                    checkedZakenSignaleringen.valid shouldBe listOf(overzicht)
                    checkedZakenSignaleringen.invalid.map { it.signalering to it.reason } shouldBe listOf(
                        unreadableSignalering to "the user has no read rights on the zaak"
                    )
                }
            }
        }
    }

    given(
        """
        taken signaleringen of a taak assigned to another user, an unassigned taak, a taak the user cannot read
        and a valid taak
        """
    ) {
        val loggedInUser = createLoggedInUser(username = "fakeLoggedInUserName")
        val taakSignaleringType = createSignaleringType(
            type = SignaleringType.Type.TAAK_OP_NAAM,
            subjecttype = SignaleringSubject.TAAK
        )
        val caseVariables = mapOf(
            "zaakIdentificatie" to "fakeZaakIdentificatie",
            "zaaktypeOmschrijving" to "fakeZaaktypeOmschrijving"
        )
        val reassignedTaak = createTestTask(id = "fakeTaakId1", assignee = "fakeOtherUserName", caseVariables = caseVariables)
        val unassignedTaak = createTestTask(id = "fakeTaakId2", caseVariables = caseVariables)
        val unreadableTaak = createTestTask(id = "fakeTaakId3", assignee = loggedInUser.username, caseVariables = caseVariables)
        val taak = createTestTask(id = "fakeTaakId4", assignee = loggedInUser.username, caseVariables = caseVariables)
        val taken = listOf(reassignedTaak, unassignedTaak, unreadableTaak, taak)
        val signaleringen = taken.map { createSignalering(type = taakSignaleringType, zaak = null, taskInfo = it) }
        every { loggedInUserInstance.get() } returns loggedInUser
        stubUserSignaleringenQuery(loggedInUser, SignaleringType.Type.TAAK_OP_NAAM, SignaleringSubject.TAAK)
        every { typedQuery.resultList } returns signaleringen
        taken.forEach { every { flowableTaskService.readTask(it.id) } returns it }
        every { policyService.readTaakRechten(unreadableTaak) } returns createTaakRechten(lezen = false)
        every { policyService.readTaakRechten(taak) } returns createTaakRechten()
        every {
            searchService.listZaakspecifiekGeautoriseerdeWaarden(
                waarden = listOf("fakeTaakId4"),
                type = ZoekObjectType.TAAK,
                veld = "id"
            )
        } returns emptySet()

        `when`("the taken signaleringen are listed") {
            val checkedTakenSignaleringen = signaleringService.listCheckedTakenSignaleringen(
                SignaleringType.Type.TAAK_OP_NAAM
            )

            then("only the valid taak is returned as valid") {
                checkedTakenSignaleringen.valid.map { it.id } shouldBe listOf("fakeTaakId4")
            }
            and("the other signaleringen are returned as invalid with their reasons") {
                checkedTakenSignaleringen.invalid.map { it.signalering to it.reason } shouldBe listOf(
                    signaleringen[0] to "the user is not the assignee of the taak",
                    signaleringen[1] to "the user is not the assignee of the taak",
                    signaleringen[2] to "the user has no read rights on the taak"
                )
            }
        }
    }

    fun stubDeleteUnchangedSignaleringen(signaleringen: List<Signalering>, deletedCount: Int) {
        every { entityManager.criteriaBuilder } returns criteriaBuilder
        every { criteriaBuilder.createCriteriaDelete(Signalering::class.java) } returns criteriaDeleteSignalering
        every { criteriaDeleteSignalering.from(Signalering::class.java) } returns rootSignalering
        every { rootSignalering.get<Long>("id") } returns pathId
        every { rootSignalering.get<ZonedDateTime>("tijdstip") } returns pathSignaleringTijdstip
        signaleringen.map { it.id to it.tijdstip }.forEach { (signaleringId, tijdstip) ->
            every { criteriaBuilder.equal(pathId, signaleringId) } returns predicate
            every { criteriaBuilder.equal(pathSignaleringTijdstip, tijdstip) } returns predicate
        }
        every { criteriaBuilder.and(predicate, predicate) } returns predicate
        every { criteriaBuilder.or(*anyVararg<Predicate>()) } returns predicate
        every { criteriaDeleteSignalering.where(predicate) } returns criteriaDeleteSignalering
        every { entityManager.createQuery(criteriaDeleteSignalering) } returns query
        every { query.executeUpdate() } returns deletedCount
    }

    given("two invalid signaleringen with the same target and type") {
        val zaak = createZaak()
        val warnings = captureSignaleringServiceWarnings()
        val screenEvents = mutableListOf<ScreenEvent>()
        val signaleringen = listOf(
            createZaakSignaleringWithId(signaleringId = 1L, zaak = zaak),
            createZaakSignaleringWithId(signaleringId = 2L, zaak = zaak)
        )
        stubDeleteUnchangedSignaleringen(signaleringen = signaleringen, deletedCount = 2)
        every { eventingService.sendAfterCommit(capture(screenEvents)) } returns Unit

        `when`("the invalid signaleringen are deleted") {
            val deletedCount = signaleringService.deleteInvalidSignaleringen(
                listOf(
                    InvalidSignalering(
                        signalering = signaleringen[0],
                        reason = "the user is not the behandelaar of the zaak"
                    ),
                    InvalidSignalering(
                        signalering = signaleringen[1],
                        reason = "the user has no read rights on the zaak"
                    )
                )
            )

            then("both are deleted in one bulk delete, each only when it still has the tijdstip it was checked with") {
                deletedCount shouldBe 2
                signaleringen.map { it.id to it.tijdstip }.forEach { (signaleringId, tijdstip) ->
                    verify(exactly = 1) {
                        criteriaBuilder.equal(pathId, signaleringId)
                        criteriaBuilder.equal(pathSignaleringTijdstip, tijdstip)
                    }
                }
                verify(exactly = 1) { criteriaDeleteSignalering.where(predicate) }
            }
            and("a SIGNALERINGEN screen event is sent after the commit, so the dashboard card loads the page again") {
                screenEvents.map { it.objectType } shouldBe listOf(ScreenEventType.SIGNALERINGEN)
            }
            and("a warning per signalering names the signalering and the reason, but not the user") {
                warnings.map { it.message } shouldBe listOf(
                    "Invalid signalering found; deleting it [reason=the user is not the behandelaar of the zaak, signaleringId=1, " +
                        "signaleringType=ZAAK_OP_NAAM, subject=${zaak.uuid}, subjecttype=ZAAK]",
                    "Invalid signalering found; deleting it [reason=the user has no read rights on the zaak, signaleringId=2, " +
                        "signaleringType=ZAAK_OP_NAAM, subject=${zaak.uuid}, subjecttype=ZAAK]"
                )
            }
        }
    }

    given(
        """
        an invalid signalering that was stored again with a new tijdstip after the listing checked it,
        because the taak was assigned back to the user
        """
    ) {
        val checkedTijdstip = ZacTime.now().minusMinutes(5)
        val checkedSignalering = spyk(
            createSignalering(targetUser = createUser(username = "fakeUserA"), tijdstip = checkedTijdstip)
        ) { every { id } returns 1L }
        stubDeleteUnchangedSignaleringen(signaleringen = listOf(checkedSignalering), deletedCount = 0)

        `when`("the invalid signalering is deleted") {
            val deletedCount = signaleringService.deleteInvalidSignaleringen(
                listOf(
                    InvalidSignalering(
                        signalering = checkedSignalering,
                        reason = "the user is not the assignee of the taak"
                    )
                )
            )

            then("the delete only matches the tijdstip that was checked, so the stored-again signalering is kept") {
                deletedCount shouldBe 0
                verify(exactly = 1) { criteriaBuilder.equal(pathSignaleringTijdstip, checkedTijdstip) }
            }
            and("no screen event is sent, because nothing was deleted") {
                verify(exactly = 0) { eventingService.sendAfterCommit(any<ScreenEvent>()) }
            }
        }
    }

    context("Listing the signalering instellingen that apply to an owner") {
        val instellingenCriteriaQuery = mockk<CriteriaQuery<SignaleringInstellingen>>()
        val instellingenRoot = mockk<Root<SignaleringInstellingen>>()
        val ownerPath = mockk<Path<Any>>()
        val ownerPredicate = mockk<Predicate>()
        val instellingenTypedQuery = mockk<TypedQuery<SignaleringInstellingen>>()

        fun stubStoredInstellingen(
            ownerColumn: String,
            owner: String,
            storedInstellingen: List<SignaleringInstellingen>,
            wherePredicate: Predicate = ownerPredicate
        ) {
            every { entityManager.criteriaBuilder } returns criteriaBuilder
            every { criteriaBuilder.createQuery(SignaleringInstellingen::class.java) } returns instellingenCriteriaQuery
            every { instellingenCriteriaQuery.from(SignaleringInstellingen::class.java) } returns instellingenRoot
            every { instellingenRoot.get<Any>(ownerColumn) } returns ownerPath
            every { criteriaBuilder.equal(ownerPath, owner) } returns ownerPredicate
            every { instellingenCriteriaQuery.select(instellingenRoot) } returns instellingenCriteriaQuery
            every { instellingenCriteriaQuery.where(wherePredicate) } returns instellingenCriteriaQuery
            every { entityManager.createQuery(instellingenCriteriaQuery) } returns instellingenTypedQuery
            every { instellingenTypedQuery.resultList } returns storedInstellingen
        }

        fun stubSignaleringTypes(vararg types: SignaleringType.Type) =
            types.forEach { type ->
                every { entityManager.find(SignaleringType::class.java, type.toString()) } returns createSignaleringType(
                    type = type,
                    subjecttype = SignaleringSubject.valueOf(type.name.substringBefore("_"))
                )
            }

        given("a user without stored instellingen") {
            stubStoredInstellingen(ownerColumn = "medewerker", owner = "fakeUsername", storedInstellingen = emptyList())
            stubSignaleringTypes(*SignaleringType.Type.entries.toTypedArray())

            `when`("the instellingen of the user are listed") {
                val instellingen = signaleringService.listInstellingen(
                    SignaleringInstellingenZoekParameters(SignaleringTarget.USER, "fakeUsername")
                )

                then("the defaults of every type are returned, with only the taak afgerond signalering mailed") {
                    instellingen.map { it.type.type } shouldContainExactlyInAnyOrder SignaleringType.Type.entries
                    instellingen.forEach {
                        it.medewerker shouldBe "fakeUsername"
                        it.isDashboard shouldBe false
                        it.isMail shouldBe (it.type.type == SignaleringType.Type.TAAK_AFGEROND)
                    }
                }
            }

            `when`("the instellingen of the user that are mailed are listed") {
                val instellingen = signaleringService.listInstellingen(
                    SignaleringInstellingenZoekParameters(SignaleringTarget.USER, "fakeUsername").mail()
                )

                then("the default of the taak afgerond signalering is found") {
                    instellingen.map { it.type.type } shouldBe listOf(SignaleringType.Type.TAAK_AFGEROND)
                }
            }
        }

        given("a user who turned the mail of the taak afgerond signalering off") {
            val storedInstellingen = createSignaleringInstellingen(
                type = createSignaleringType(type = SignaleringType.Type.TAAK_AFGEROND, subjecttype = SignaleringSubject.TAAK),
                ownerId = "fakeUsername",
                isDashboard = false,
                isMail = false
            )
            val typePath = mockk<Path<Any>>()
            val typeIdPath = mockk<Path<Any>>()
            val typePredicate = mockk<Predicate>()
            val ownerAndTypePredicate = mockk<Predicate>()
            every { instellingenRoot.get<Any>("type") } returns typePath
            every { typePath.get<Any>("id") } returns typeIdPath
            every { criteriaBuilder.equal(typeIdPath, "TAAK_AFGEROND") } returns typePredicate
            every { criteriaBuilder.and(ownerPredicate, typePredicate) } returns ownerAndTypePredicate
            stubStoredInstellingen(
                ownerColumn = "medewerker",
                owner = "fakeUsername",
                storedInstellingen = listOf(storedInstellingen),
                wherePredicate = ownerAndTypePredicate
            )
            stubSignaleringTypes(SignaleringType.Type.TAAK_AFGEROND)

            `when`("the taak afgerond instellingen of the user are read") {
                val instellingen = signaleringService.readInstellingenUser(SignaleringType.Type.TAAK_AFGEROND, "fakeUsername")

                then("the stored instellingen are returned instead of the default") {
                    instellingen shouldBeSameInstanceAs storedInstellingen
                    instellingen.isMail shouldBe false
                }
            }
        }

        given("a group without stored instellingen") {
            stubStoredInstellingen(ownerColumn = "groep", owner = "fakeGroupId", storedInstellingen = emptyList())
            stubSignaleringTypes(SignaleringType.Type.ZAAK_OP_NAAM)

            `when`("the instellingen of the group are listed") {
                val instellingen = signaleringService.listInstellingen(
                    SignaleringInstellingenZoekParameters(SignaleringTarget.GROUP, "fakeGroupId")
                )

                then("only the default of the type that targets groups is returned, without mail") {
                    instellingen.single().run {
                        type.type shouldBe SignaleringType.Type.ZAAK_OP_NAAM
                        groep shouldBe "fakeGroupId"
                        isMail shouldBe false
                    }
                }
            }
        }
    }
})
