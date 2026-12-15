/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.signalering

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import jakarta.ws.rs.NotFoundException
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.zac.admin.ZaaktypeConfigurationService
import nl.info.zac.admin.model.createZaaktypeCmmnConfiguration
import nl.info.zac.admin.model.createZaaktypeConfigurationsUnderTest
import nl.info.zac.app.search.model.createZoekResultaatForZaakZoekObjecten
import nl.info.zac.authentication.LoggedInUserProvider
import nl.info.zac.configuration.ConfigurationService
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.log.LogCapture
import nl.info.zac.search.SearchService
import nl.info.zac.search.model.createZaakZoekObject
import nl.info.zac.signalering.model.SignaleringSubject
import nl.info.zac.signalering.model.SignaleringTarget
import nl.info.zac.signalering.model.SignaleringType
import nl.info.zac.signalering.model.createSignalering
import nl.info.zac.signalering.model.createSignaleringInstellingen
import org.flowable.task.api.Task
import java.net.URI
import java.util.UUID
import java.util.logging.Level

class ZaakTaskDueDateEmailNotificationServiceTest : BehaviorSpec({
    val signaleringService = mockk<SignaleringService>()
    val configurationService = mockk<ConfigurationService>()
    val ztcClientService = mockk<ZtcClientService>()
    val zaaktypeConfigurationService = mockk<ZaaktypeConfigurationService>()
    val searchService = mockk<SearchService>()
    val flowableTaskService = mockk<FlowableTaskService>()

    val zaakTaskDueDateEmailNotificationService = ZaakTaskDueDateEmailNotificationService(
        signaleringService,
        configurationService,
        ztcClientService,
        zaaktypeConfigurationService,
        searchService,
        flowableTaskService
    )

    afterEach {
        checkUnnecessaryStub()
    }

    createZaaktypeConfigurationsUnderTest().forEach { (configurationType, createZaaktypeConfiguration) ->
        given(
            "An open zaak of a $configurationType zaaktype which is approaching its target date and for which " +
                "a signalering was not yet sent"
        ) {
            val defaultCatalogusURI = URI("https://example.com/dummeCatalogusURI")
            val zaakTypeUUID1 = UUID.randomUUID()
            val zaakTypeUUID2 = UUID.randomUUID()
            val zaakType1 = createZaakType(
                uri = URI("https://example.com/zaaktypes/$zaakTypeUUID1"),
                omschrijving = "fakeZaakTypeOmschrijving1"
            )
            val zaakType2 = createZaakType(
                uri = URI("https://example.com/zaaktypes/$zaakTypeUUID2"),
                omschrijving = "fakeZaakTypeOmschrijving2"
            )
            val zaakTypen = listOf(zaakType1, zaakType2)
            val zaaktypeConfiguration1 = createZaaktypeConfiguration("fakeNietOntvankelijkResultaattype").apply {
                zaaktypeUuid = zaakTypeUUID1
                einddatumGeplandWaarschuwing = 1
            }
            val zaaktypeConfiguration2 = createZaaktypeConfiguration("fakeNietOntvankelijkResultaattype").apply {
                zaaktypeUuid = zaakTypeUUID2
            }
            val assigneeName = "fakeAssignee"
            val zaakVerlopendSignaleringType = SignaleringType().apply {
                type = SignaleringType.Type.ZAAK_VERLOPEND
                subjecttype = SignaleringSubject.ZAAK
            }
            val signaleringInstellingen = createSignaleringInstellingen(
                type = zaakVerlopendSignaleringType,
                ownerType = SignaleringTarget.USER,
                ownerId = assigneeName
            )
            val zaakVerlopendSignalering = createSignalering(
                type = zaakVerlopendSignaleringType,
                zaak = createZaak()
            )
            val zoekResultaat = createZoekResultaatForZaakZoekObjecten(
                items = listOf(createZaakZoekObject(behandelaarGebruikersnaam = assigneeName))
            )

            every { configurationService.readDefaultCatalogusURI() } returns defaultCatalogusURI
            every { ztcClientService.listZaaktypen(defaultCatalogusURI) } returns zaakTypen
            every {
                zaaktypeConfigurationService.findConfiguration(zaakTypeUUID1)
            } returns zaaktypeConfiguration1
            every {
                zaaktypeConfigurationService.findConfiguration(zaakTypeUUID2)
            } returns zaaktypeConfiguration2
            every { flowableTaskService.listOpenTasksDueNow() } returns emptyList()
            every {
                signaleringService.readInstellingenUser(SignaleringType.Type.ZAAK_VERLOPEND, assigneeName)
            } returns signaleringInstellingen
            // no signalering was sent yet
            every { signaleringService.findSignaleringVerzonden(any()) } returns null
            every { signaleringService.signaleringInstance(any<SignaleringType.Type>()) } returns zaakVerlopendSignalering
            every { signaleringService.sendSignalering(zaakVerlopendSignalering) } returns true
            every { signaleringService.createSignaleringVerzonden(zaakVerlopendSignalering) } returns mockk()
            every { flowableTaskService.listOpenTasksDueLater() } returns emptyList()
            var isSystemUserDuringCronWork: Boolean? = null
            every { searchService.search(any()) } answers {
                isSystemUserDuringCronWork = LoggedInUserProvider.systemUser.get()
                zoekResultaat
            }
            every { signaleringService.deleteSignaleringVerzonden(any()) } returns true

            `when`("the send due date email notifications method is called") {
                zaakTaskDueDateEmailNotificationService.sendDueDateEmailNotifications()
                val wasSystemUserAfterCronWork = LoggedInUserProvider.systemUser.get()

                then("one zaak due date email notifications should be sent") {
                    verify(exactly = 1) {
                        signaleringService.sendSignalering(zaakVerlopendSignalering)
                        signaleringService.createSignaleringVerzonden(zaakVerlopendSignalering)
                        signaleringService.deleteSignaleringVerzonden(any())
                    }
                }

                and("the cron work runs as the system user, and no longer does once it has finished") {
                    isSystemUserDuringCronWork shouldBe true
                    wasSystemUserAfterCronWork shouldBe false
                }
            }
        }
    }

    given("A zaaktype without a zaaktype configuration and no open tasks") {
        val defaultCatalogusURI = URI("https://example.com/fakeCatalogusURI")
        val zaakTypeUUID = UUID.randomUUID()
        val zaakType = createZaakType(uri = URI("https://example.com/zaaktypes/$zaakTypeUUID"))
        every { configurationService.readDefaultCatalogusURI() } returns defaultCatalogusURI
        every { ztcClientService.listZaaktypen(defaultCatalogusURI) } returns listOf(zaakType)
        every { zaaktypeConfigurationService.findConfiguration(zaakTypeUUID) } returns null
        every { flowableTaskService.listOpenTasksDueNow() } returns emptyList()
        every { flowableTaskService.listOpenTasksDueLater() } returns emptyList()

        `when`("the send due date email notifications method is called") {
            zaakTaskDueDateEmailNotificationService.sendDueDateEmailNotifications()

            then("no zaken are searched for and no signalering is sent") {
                verify(exactly = 0) {
                    searchService.search(any())
                    signaleringService.sendSignalering(any())
                }
            }
        }
    }

    given("An open task which is due now and for which a signalering was not yet sent") {
        val defaultCatalogusURI = URI("https://example.com/dummeCatalogusURI")
        val zaakTypeUUID1 = UUID.randomUUID()
        val zaakTypeUUID2 = UUID.randomUUID()
        val zaakType1 = createZaakType(
            uri = URI("https://example.com/zaaktypes/$zaakTypeUUID1"),
            omschrijving = "fakeZaakTypeOmschrijving1"
        )
        val zaakType2 = createZaakType(
            uri = URI("https://example.com/zaaktypes/$zaakTypeUUID2"),
            omschrijving = "fakeZaakTypeOmschrijving2"
        )
        val zaakTypen = listOf(zaakType1, zaakType2)
        val zaaktypeCmmnConfiguration1 = createZaaktypeCmmnConfiguration(zaaktypeUUID = zaakTypeUUID1)
        val zaaktypeCmmnConfiguration2 = createZaaktypeCmmnConfiguration(zaaktypeUUID = zaakTypeUUID2)
        val assigneeName = "fakeAssignee"
        val openTask = mockk<Task>()
        every { openTask.assignee } returns assigneeName
        every { openTask.id } returns "fakeTaskId"
        val taakVerlopenSignaleringType = SignaleringType().apply {
            type = SignaleringType.Type.TAAK_VERLOPEN
            subjecttype = SignaleringSubject.TAAK
        }
        val signaleringInstellingen = createSignaleringInstellingen(
            type = taakVerlopenSignaleringType,
            ownerType = SignaleringTarget.USER,
            ownerId = assigneeName
        )
        val taakOpNaamVerlopenSignalering1 = createSignalering(
            type = taakVerlopenSignaleringType,
            zaak = null,
            taskInfo = openTask
        )
        every { configurationService.readDefaultCatalogusURI() } returns defaultCatalogusURI
        every { ztcClientService.listZaaktypen(defaultCatalogusURI) } returns zaakTypen
        every {
            zaaktypeConfigurationService.findConfiguration(zaakTypeUUID1)
        } returns zaaktypeCmmnConfiguration1
        every {
            zaaktypeConfigurationService.findConfiguration(zaakTypeUUID2)
        } returns zaaktypeCmmnConfiguration2
        every { flowableTaskService.listOpenTasksDueNow() } returns listOf(openTask)
        every {
            signaleringService.readInstellingenUser(any<SignaleringType.Type>(), assigneeName)
        } returns signaleringInstellingen
        // signalering was not yet sent
        every { signaleringService.findSignaleringVerzonden(any()) } returns null
        every { signaleringService.signaleringInstance(any<SignaleringType.Type>()) } returns taakOpNaamVerlopenSignalering1
        every { signaleringService.sendSignalering(taakOpNaamVerlopenSignalering1) } returns true
        every { signaleringService.createSignaleringVerzonden(taakOpNaamVerlopenSignalering1) } returns mockk()
        every { flowableTaskService.listOpenTasksDueLater() } returns emptyList()

        `when`("the send due date email notifications method is called") {
            zaakTaskDueDateEmailNotificationService.sendDueDateEmailNotifications()

            then("one task due date email notifications should be sent") {
                verify(exactly = 1) {
                    signaleringService.sendSignalering(taakOpNaamVerlopenSignalering1)
                    signaleringService.createSignaleringVerzonden(taakOpNaamVerlopenSignalering1)
                }
            }
        }
    }

    given("a catalogus whose zaaktypen cannot be listed") {
        val defaultCatalogusURI = URI("https://example.com/catalogi/fakeCatalogus")
        val runtimeException = RuntimeException("fakeMessage")
        every { configurationService.readDefaultCatalogusURI() } returns defaultCatalogusURI
        every { ztcClientService.listZaaktypen(defaultCatalogusURI) } throws runtimeException

        `when`("the send due date email notifications method is called") {
            val records = LogCapture(ZaakTaskDueDateEmailNotificationService::class).use { logCapture ->
                shouldThrow<RuntimeException> { zaakTaskDueDateEmailNotificationService.sendDueDateEmailNotifications() }
                logCapture.records
            }

            then("the zaak notifications are logged as a warning with outcome FAILURE and the error type") {
                with(records.single { it.fields["event"] == "DueDateEmailNotificationsCompleted" }) {
                    level shouldBe Level.WARNING
                    fields["subjecttype"] shouldBe "ZAAK"
                    fields["outcome"] shouldBe "FAILURE"
                    fields["errorType"] shouldBe RuntimeException::class.java.name
                    fields["durationMs"].shouldNotBeNull()
                }
            }
        }
    }

    given("two open zaken approaching their target date, of which the first was deleted but is still in the search index") {
        val defaultCatalogusURI = URI("https://example.com/catalogi/fakeCatalogus")
        val zaaktypeUuid = UUID.randomUUID()
        val zaaktype = createZaakType(uri = URI("https://example.com/zaaktypes/$zaaktypeUuid"))
        val deletedZaakUuid = UUID.randomUUID()
        val existingZaakUuid = UUID.randomUUID()
        val zaakVerlopendSignaleringType = SignaleringType().apply {
            type = SignaleringType.Type.ZAAK_VERLOPEND
            subjecttype = SignaleringSubject.ZAAK
        }
        val deletedZaakSignalering = createSignalering(type = zaakVerlopendSignaleringType, zaak = createZaak())
        val existingZaakSignalering = createSignalering(type = zaakVerlopendSignaleringType, zaak = createZaak())
        every { configurationService.readDefaultCatalogusURI() } returns defaultCatalogusURI
        every { ztcClientService.listZaaktypen(defaultCatalogusURI) } returns listOf(zaaktype)
        every {
            zaaktypeConfigurationService.findConfiguration(zaaktypeUuid)
        } returns createZaaktypeCmmnConfiguration(zaaktypeUUID = zaaktypeUuid, einddatumGeplandWaarschuwing = 1)
        every { searchService.search(any()) } returns createZoekResultaatForZaakZoekObjecten(
            items = listOf(deletedZaakUuid, existingZaakUuid).map {
                createZaakZoekObject(uuidAsString = it.toString(), behandelaarGebruikersnaam = "fakeBehandelaar")
            }
        )
        every {
            signaleringService.readInstellingenUser(SignaleringType.Type.ZAAK_VERLOPEND, "fakeBehandelaar")
        } returns createSignaleringInstellingen(
            type = zaakVerlopendSignaleringType,
            ownerType = SignaleringTarget.USER,
            ownerId = "fakeBehandelaar"
        )
        every { signaleringService.findSignaleringVerzonden(any()) } returns null
        every {
            signaleringService.signaleringInstance(SignaleringType.Type.ZAAK_VERLOPEND)
        } returnsMany listOf(deletedZaakSignalering, existingZaakSignalering)
        every { signaleringService.sendSignalering(deletedZaakSignalering) } throws NotFoundException()
        every { signaleringService.sendSignalering(existingZaakSignalering) } returns true
        every { signaleringService.createSignaleringVerzonden(existingZaakSignalering) } returns mockk()
        every { signaleringService.deleteSignaleringVerzonden(any()) } returns true
        every { flowableTaskService.listOpenTasksDueNow() } returns emptyList()
        every { flowableTaskService.listOpenTasksDueLater() } returns emptyList()

        `when`("the send due date email notifications method is called") {
            val records = LogCapture(ZaakTaskDueDateEmailNotificationService::class).use { logCapture ->
                zaakTaskDueDateEmailNotificationService.sendDueDateEmailNotifications()
                logCapture.records
            }

            then("the deleted zaak is skipped and the job still sends and records the e-mail of the other zaak") {
                verify(exactly = 1) {
                    signaleringService.sendSignalering(existingZaakSignalering)
                    signaleringService.createSignaleringVerzonden(existingZaakSignalering)
                }
                verify(exactly = 0) {
                    signaleringService.createSignaleringVerzonden(deletedZaakSignalering)
                }
            }

            and("the deleted zaak is reported as skipped and the run succeeds with one e-mail and one skipped zaak") {
                records.single { it.fields["event"] == "DueDateEmailNotificationSkipped" }
                    .fields["subjectId"] shouldBe deletedZaakUuid.toString()
                with(
                    records.single {
                        it.fields["event"] == "DueDateEmailNotificationsCompleted" && it.fields["subjecttype"] == "ZAAK"
                    }
                ) {
                    level shouldBe Level.INFO
                    fields["outcome"] shouldBe "SUCCESS"
                    fields["streefdatumWarningCount"] shouldBe 1
                    fields["skippedCount"] shouldBe 1
                    fields["failedCount"] shouldBe 0
                }
            }
        }
    }

    given("three open tasks that are due now, of which the zaak of the second was deleted and the mail of the third fails") {
        val defaultCatalogusURI = URI("https://example.com/catalogi/fakeCatalogus")
        val tasks = listOf("fakeFirstTaskId", "fakeSecondTaskId", "fakeThirdTaskId").map { taskId ->
            mockk<Task>().also {
                every { it.assignee } returns "fakeAssignee"
                every { it.id } returns taskId
            }
        }
        val taakVerlopenSignaleringType = SignaleringType().apply {
            type = SignaleringType.Type.TAAK_VERLOPEN
            subjecttype = SignaleringSubject.TAAK
        }
        val (firstSignalering, secondSignalering, thirdSignalering) = tasks.map {
            createSignalering(type = taakVerlopenSignaleringType, zaak = null, taskInfo = it)
        }
        every { configurationService.readDefaultCatalogusURI() } returns defaultCatalogusURI
        every { ztcClientService.listZaaktypen(defaultCatalogusURI) } returns emptyList()
        every { flowableTaskService.listOpenTasksDueNow() } returns tasks
        every { flowableTaskService.listOpenTasksDueLater() } returns emptyList()
        every {
            signaleringService.readInstellingenUser(SignaleringType.Type.TAAK_VERLOPEN, "fakeAssignee")
        } returns createSignaleringInstellingen(
            type = taakVerlopenSignaleringType,
            ownerType = SignaleringTarget.USER,
            ownerId = "fakeAssignee"
        )
        every { signaleringService.findSignaleringVerzonden(any()) } returns null
        every {
            signaleringService.signaleringInstance(SignaleringType.Type.TAAK_VERLOPEN)
        } returnsMany listOf(firstSignalering, secondSignalering, thirdSignalering)
        every { signaleringService.sendSignalering(firstSignalering) } returns true
        every { signaleringService.createSignaleringVerzonden(firstSignalering) } returns mockk()
        every { signaleringService.sendSignalering(secondSignalering) } throws NotFoundException()
        every { signaleringService.sendSignalering(thirdSignalering) } throws RuntimeException("fakeMessage")

        `when`("the send due date email notifications method is called") {
            val records = LogCapture(ZaakTaskDueDateEmailNotificationService::class).use { logCapture ->
                zaakTaskDueDateEmailNotificationService.sendDueDateEmailNotifications()
                logCapture.records
            }

            then("the job goes on after each failing task and records the e-mail that it did send") {
                verify(exactly = 1) {
                    signaleringService.sendSignalering(thirdSignalering)
                    signaleringService.createSignaleringVerzonden(firstSignalering)
                }
                verify(exactly = 0) {
                    signaleringService.createSignaleringVerzonden(secondSignalering)
                    signaleringService.createSignaleringVerzonden(thirdSignalering)
                }
            }

            and("the stale task is reported as skipped and the failing one as failed, with the counts of the run") {
                records.single { it.fields["event"] == "DueDateEmailNotificationSkipped" }
                    .fields["subjectId"] shouldBe "fakeSecondTaskId"
                records.single { it.fields["event"] == "DueDateEmailNotificationFailed" }
                    .fields["subjectId"] shouldBe "fakeThirdTaskId"
                with(
                    records.single {
                        it.fields["event"] == "DueDateEmailNotificationsCompleted" && it.fields["subjecttype"] == "TAAK"
                    }
                ) {
                    fields["outcome"] shouldBe "FAILURE"
                    fields["fataledatumWarningCount"] shouldBe 1
                    fields["skippedCount"] shouldBe 1
                    fields["failedCount"] shouldBe 1
                }
            }
        }
    }

    given("an open task that is due now, whose e-mail the mail server refuses") {
        val defaultCatalogusURI = URI("https://example.com/catalogi/fakeCatalogus")
        val task = mockk<Task>().also {
            every { it.assignee } returns "fakeAssignee"
            every { it.id } returns "fakeTaskId"
        }
        val taakVerlopenSignaleringType = SignaleringType().apply {
            type = SignaleringType.Type.TAAK_VERLOPEN
            subjecttype = SignaleringSubject.TAAK
        }
        val signalering = createSignalering(type = taakVerlopenSignaleringType, zaak = null, taskInfo = task)
        every { configurationService.readDefaultCatalogusURI() } returns defaultCatalogusURI
        every { ztcClientService.listZaaktypen(defaultCatalogusURI) } returns emptyList()
        every { flowableTaskService.listOpenTasksDueNow() } returns listOf(task)
        every { flowableTaskService.listOpenTasksDueLater() } returns emptyList()
        every {
            signaleringService.readInstellingenUser(SignaleringType.Type.TAAK_VERLOPEN, "fakeAssignee")
        } returns createSignaleringInstellingen(
            type = taakVerlopenSignaleringType,
            ownerType = SignaleringTarget.USER,
            ownerId = "fakeAssignee"
        )
        every { signaleringService.findSignaleringVerzonden(any()) } returns null
        every { signaleringService.signaleringInstance(SignaleringType.Type.TAAK_VERLOPEN) } returns signalering
        every { signaleringService.sendSignalering(signalering) } returns false

        `when`("the send due date email notifications method is called") {
            val records = LogCapture(ZaakTaskDueDateEmailNotificationService::class).use { logCapture ->
                zaakTaskDueDateEmailNotificationService.sendDueDateEmailNotifications()
                logCapture.records
            }

            then("no 'signalering verzonden' is recorded, so that the next run sends the e-mail again") {
                verify(exactly = 0) {
                    signaleringService.createSignaleringVerzonden(any())
                }
            }

            and("the task is reported as failed and not counted as sent") {
                records.single { it.fields["event"] == "DueDateEmailNotificationFailed" }
                    .fields["subjectId"] shouldBe "fakeTaskId"
                with(
                    records.single {
                        it.fields["event"] == "DueDateEmailNotificationsCompleted" && it.fields["subjecttype"] == "TAAK"
                    }
                ) {
                    fields["outcome"] shouldBe "FAILURE"
                    fields["fataledatumWarningCount"] shouldBe 0
                    fields["failedCount"] shouldBe 1
                }
            }
        }
    }
})
