/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.signalering.event

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.maps.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import nl.info.client.zgw.model.createMedewerkerIdentificatie
import nl.info.client.zgw.model.createOrganisatorischeEenheidIdentificatie
import nl.info.client.zgw.model.createRolMedewerker
import nl.info.client.zgw.model.createRolNatuurlijkPersoon
import nl.info.client.zgw.model.createRolOrganisatorischeEenheid
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.model.createZaakInformatieobjectForReads
import nl.info.client.zgw.shared.ZgwApiService
import nl.info.client.zgw.shared.model.Results
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.Rol
import nl.info.client.zgw.zrc.model.RolListParameters
import nl.info.client.zgw.ztc.model.createBehandelaarRolType
import nl.info.client.zgw.ztc.model.createRolType
import nl.info.client.zgw.ztc.model.createZaakspecifiekGeautoriseerdeMedewerkerRolType
import nl.info.client.zgw.ztc.model.generated.OmschrijvingGeneriekEnum
import nl.info.test.org.flowable.task.api.createTestTask
import nl.info.zac.authentication.LoggedInUserProvider
import nl.info.zac.flowable.ZaakVariabelenService.Companion.VAR_ZAAK_UUID
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.identity.IdentityService
import nl.info.zac.identity.model.createGroup
import nl.info.zac.identity.model.createUser
import nl.info.zac.log.captureUnitOfWorkRecords
import nl.info.zac.log.eventFields
import nl.info.zac.signalering.SignaleringMailVerzondenRepository
import nl.info.zac.signalering.SignaleringService
import nl.info.zac.signalering.model.Signalering
import nl.info.zac.signalering.model.SignaleringSubject
import nl.info.zac.signalering.model.SignaleringTarget
import nl.info.zac.signalering.model.SignaleringType
import nl.info.zac.signalering.model.createSignalering
import nl.info.zac.signalering.model.createSignaleringInstellingen
import nl.info.zac.signalering.model.createSignaleringType
import java.net.URI
import java.util.UUID

class SignaleringEventObserverTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val zgwApiService = mockk<ZgwApiService>()
    val zrcClientService = mockk<ZrcClientService>()
    val flowableTaskService = mockk<FlowableTaskService>()
    val identityService = mockk<IdentityService>()
    val signaleringService = mockk<SignaleringService>()
    val signaleringMailVerzondenRepository = mockk<SignaleringMailVerzondenRepository>()
    val signaleringEventObserver = SignaleringEventObserver(
        zgwApiService,
        zrcClientService,
        flowableTaskService,
        identityService,
        signaleringService,
        signaleringMailVerzondenRepository
    )

    context("Receiving a zaak op naam event for a newly created rol") {
        val zaak = createZaak()
        val rolUri = URI("https://example.com/rol/fakeRolUuid")
        val signaleringEvent = SignaleringEvent(
            SignaleringType.Type.ZAAK_OP_NAAM,
            SignaleringEventId(rolUri, null),
            null
        )

        fun stubBehandelaarRolOfMedewerkerWhoWantsToBeMailed(): MutableSet<String> {
            val user = createUser(username = "fakeBehandelaarId")
            val rolMedewerker = createRolMedewerker(
                zaakURI = zaak.url,
                rolType = createBehandelaarRolType(zaakTypeUri = zaak.zaaktype),
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = user.username)
            )
            every { zrcClientService.readRol(rolUri) } returns rolMedewerker
            every { zrcClientService.readZaak(zaak.url) } returns zaak
            every {
                signaleringService.signaleringInstance(SignaleringType.Type.ZAAK_OP_NAAM)
            } answers { createSignalering(zaak = null) }
            every { identityService.readUser(user.username, any()) } returns user
            every { signaleringService.isNecessary(any(), null) } returns true
            every { signaleringService.readInstellingen(any()) } returns createSignaleringInstellingen(
                isDashboard = false,
                isMail = true
            )
            val recordedKeys = mutableSetOf<String>()
            every { signaleringMailVerzondenRepository.recordIfAbsent(any()) } answers { recordedKeys.add(firstArg()) }
            return recordedKeys
        }

        given("a behandelaar rol for a medewerker") {
            val user = createUser(username = "fakeBehandelaarId")
            val rolMedewerker = createRolMedewerker(
                zaakURI = zaak.url,
                rolType = createBehandelaarRolType(zaakTypeUri = zaak.zaaktype),
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = user.username)
            )
            val storedSignalering = slot<Signalering>()
            every { zrcClientService.readRol(rolUri) } returns rolMedewerker
            every { zrcClientService.readZaak(zaak.url) } returns zaak
            every {
                signaleringService.signaleringInstance(SignaleringType.Type.ZAAK_OP_NAAM)
            } returns createSignalering(zaak = null)
            every { identityService.readUser(user.username, any()) } returns user
            every { signaleringService.isNecessary(any(), null) } returns true
            every { signaleringService.readInstellingen(any()) } returns createSignaleringInstellingen(
                isDashboard = true,
                isMail = false
            )
            var isSystemUserWhileStoring: Boolean? = null
            every { signaleringService.storeSignalering(capture(storedSignalering)) } answers {
                isSystemUserWhileStoring = LoggedInUserProvider.systemUser.get()
                firstArg()
            }

            `when`("the event is handled") {
                val records = captureUnitOfWorkRecords(SignaleringEventObserver::class) {
                    signaleringEventObserver.onFire(signaleringEvent)
                }

                then("the handling is logged once the subscriptions are applied, with the zaak and without the medewerker") {
                    with(records.single()) {
                        eventFields("SignaleringEventHandled").shouldNotBeEmpty()
                        eventFields("SignaleringEventHandled")["result"] shouldBe "SUBSCRIPTIONS_APPLIED"
                        eventFields("SignaleringEventHandled")["subjecttype"] shouldBe "ZAAK"
                        eventFields("SignaleringEventHandled")["subject"] shouldBe zaak.uuid.toString()
                        eventFields("SignaleringEventHandled")["isDashboard"] shouldBe true
                        eventFields("SignaleringEventHandled")["isMailSent"] shouldBe false
                        containsAnywhere(user.username) shouldBe false
                    }
                }

                then("the medewerker is signalled that the zaak is on their name") {
                    with(storedSignalering.captured) {
                        targettype shouldBe SignaleringTarget.USER
                        target shouldBe user.username
                        subject shouldBe zaak.uuid.toString()
                    }
                }

                and("it is stored as the system user, which is no longer set once the event has been handled") {
                    isSystemUserWhileStoring shouldBe true
                    LoggedInUserProvider.systemUser.get() shouldBe false
                }
            }
        }

        given("a behandelaar rol for an organisatorische eenheid, on a zaak without a behandelaar medewerker") {
            val behandelaarRolType = createBehandelaarRolType(zaakTypeUri = zaak.zaaktype)
            val group = createGroup(id = "fakeGroupId")
            val rolOrganisatorischeEenheid = createRolOrganisatorischeEenheid(
                zaakURI = zaak.url,
                rolType = behandelaarRolType,
                organisatorischeEenheidIdentificatie = createOrganisatorischeEenheidIdentificatie(
                    identificatie = group.name
                )
            )
            val storedSignalering = slot<Signalering>()
            every { zrcClientService.readRol(rolUri) } returns rolOrganisatorischeEenheid
            every { zrcClientService.readZaak(zaak.url) } returns zaak
            every { zgwApiService.readBehandelaarRoltype(zaak.zaaktype) } returns behandelaarRolType
            every { zrcClientService.listRollen(any<RolListParameters>()) } returns Results(emptyList<Rol<*>>(), 0)
            every {
                signaleringService.signaleringInstance(SignaleringType.Type.ZAAK_OP_NAAM)
            } returns createSignalering(zaak = null)
            every { identityService.readGroup(group.name, any()) } returns group
            every { signaleringService.isNecessary(any(), null) } returns true
            every { signaleringService.readInstellingen(any()) } returns createSignaleringInstellingen(
                isDashboard = true,
                isMail = false
            )
            every { signaleringService.storeSignalering(capture(storedSignalering)) } answers { firstArg() }

            `when`("the event is handled") {
                signaleringEventObserver.onFire(signaleringEvent)

                then("the group is signalled that the zaak is on its name") {
                    with(storedSignalering.captured) {
                        targettype shouldBe SignaleringTarget.GROUP
                        target shouldBe group.name
                        subject shouldBe zaak.uuid.toString()
                    }
                }
            }
        }

        given("a behandelaar rol for an organisatorische eenheid, on a zaak that also has a behandelaar medewerker") {
            val behandelaarRolType = createBehandelaarRolType(zaakTypeUri = zaak.zaaktype)
            val rolOrganisatorischeEenheid = createRolOrganisatorischeEenheid(
                zaakURI = zaak.url,
                rolType = behandelaarRolType
            )
            val rolMedewerker = createRolMedewerker(zaakURI = zaak.url, rolType = behandelaarRolType)
            every { zrcClientService.readRol(rolUri) } returns rolOrganisatorischeEenheid
            every { zrcClientService.readZaak(zaak.url) } returns zaak
            every { zgwApiService.readBehandelaarRoltype(zaak.zaaktype) } returns behandelaarRolType
            every {
                zrcClientService.listRollen(any<RolListParameters>())
            } returns Results(listOf<Rol<*>>(rolMedewerker), 1)

            `when`("the event is handled") {
                signaleringEventObserver.onFire(signaleringEvent)

                then("no signalering is created, because the zaak is on the name of the medewerker") {
                    verify(exactly = 0) {
                        signaleringService.signaleringInstance(any())
                        signaleringService.storeSignalering(any())
                        signaleringService.sendSignalering(any())
                    }
                }
            }
        }

        given("a zaakspecifiek geautoriseerde medewerker rol, whose omschrijving generiek is also behandelaar") {
            val rolMedewerker = createRolMedewerker(
                zaakURI = zaak.url,
                rolType = createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaak.zaaktype)
            )
            every { zrcClientService.readRol(rolUri) } returns rolMedewerker

            `when`("the event is handled") {
                signaleringEventObserver.onFire(signaleringEvent)

                then("no signalering is created, so the previous behandelaar is not told the zaak is on their name") {
                    verify(exactly = 0) {
                        zrcClientService.readZaak(any<URI>())
                        signaleringService.signaleringInstance(any())
                        signaleringService.storeSignalering(any())
                        signaleringService.sendSignalering(any())
                    }
                }
            }
        }

        given("a behandelaar rol for a medewerker who wants to be mailed") {
            stubBehandelaarRolOfMedewerkerWhoWantsToBeMailed()
            every { signaleringService.sendSignalering(any()) } returns true

            `when`("the event of the same rol is handled twice") {
                val records = List(2) {
                    captureUnitOfWorkRecords(SignaleringEventObserver::class) {
                        signaleringEventObserver.onFire(signaleringEvent)
                    }
                }

                then("the medewerker gets one e-mail, because both events are about the same change") {
                    verify(exactly = 1) { signaleringService.sendSignalering(any()) }
                }

                and("the handling logs that only the first event sent an e-mail") {
                    records.map { it.single().eventFields("SignaleringEventHandled")["isMailSent"] } shouldBe
                        listOf(true, false)
                }
            }

            `when`("the event of another rol for the same medewerker and zaak is handled after it") {
                signaleringEventObserver.onFire(signaleringEvent)
                val secondRolUri = URI("https://example.com/rol/fakeSecondRolUuid")
                every { zrcClientService.readRol(secondRolUri) } answers { zrcClientService.readRol(rolUri) }
                signaleringEventObserver.onFire(
                    SignaleringEvent(SignaleringType.Type.ZAAK_OP_NAAM, SignaleringEventId(secondRolUri, null), null)
                )

                then("the medewerker gets an e-mail for each, because a new rol is a new assignment") {
                    verify(exactly = 2) { signaleringService.sendSignalering(any()) }
                }
            }
        }

        given("a behandelaar rol for a medewerker who wants to be mailed, while sending the e-mail fails") {
            val recordedKeys = stubBehandelaarRolOfMedewerkerWhoWantsToBeMailed()
            every { signaleringMailVerzondenRepository.remove(any()) } answers { recordedKeys.remove(firstArg<String>()) }
            every { signaleringService.sendSignalering(any()) } throws RuntimeException("fakeMailFailure") andThen true

            `when`("the event is handled, and handled again after the failure") {
                val exception = shouldThrow<RuntimeException> { signaleringEventObserver.onFire(signaleringEvent) }
                signaleringEventObserver.onFire(signaleringEvent)

                then("the e-mail is sent the second time, because a failed e-mail is not recorded as sent") {
                    exception.message shouldBe "fakeMailFailure"
                    verify(exactly = 2) { signaleringService.sendSignalering(any()) }
                    recordedKeys.size shouldBe 1
                }
            }
        }

        given("a behandelaar rol for a medewerker who wants to be mailed, while the mail server refuses the e-mail") {
            val recordedKeys = stubBehandelaarRolOfMedewerkerWhoWantsToBeMailed()
            every { signaleringMailVerzondenRepository.remove(any()) } answers { recordedKeys.remove(firstArg<String>()) }
            every { signaleringService.sendSignalering(any()) } returns false andThen true

            `when`("the event is handled, and handled again after the refusal") {
                signaleringEventObserver.onFire(signaleringEvent)
                signaleringEventObserver.onFire(signaleringEvent)

                then("the e-mail is sent the second time, because a refused e-mail is not recorded as sent") {
                    verify(exactly = 2) { signaleringService.sendSignalering(any()) }
                    verify(exactly = 1) { signaleringMailVerzondenRepository.remove(any()) }
                    recordedKeys.size shouldBe 1
                }
            }
        }

        given("an initiator rol") {
            val rolMedewerker = createRolMedewerker(
                zaakURI = zaak.url,
                rolType = createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.INITIATOR)
            )
            every { zrcClientService.readRol(rolUri) } returns rolMedewerker

            `when`("the event is handled") {
                val records = captureUnitOfWorkRecords(SignaleringEventObserver::class) {
                    signaleringEventObserver.onFire(signaleringEvent)
                }

                then("the handling is logged without a signalering") {
                    with(records.single()) {
                        eventFields("SignaleringEventHandled")["result"] shouldBe "NO_SIGNALERING"
                        eventFields("SignaleringEventHandled")["subject"] shouldBe null
                    }
                }

                then("no signalering is created, because only a behandelaar gets a zaak on their name") {
                    verify(exactly = 0) {
                        zrcClientService.readZaak(any<URI>())
                        signaleringService.signaleringInstance(any())
                        signaleringService.storeSignalering(any())
                        signaleringService.sendSignalering(any())
                    }
                }
            }
        }

        given("a behandelaar rol for a medewerker who caused the event themselves") {
            val user = createUser(username = "fakeBehandelaarId")
            val rolMedewerker = createRolMedewerker(
                zaakURI = zaak.url,
                rolType = createBehandelaarRolType(zaakTypeUri = zaak.zaaktype),
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = user.username)
            )
            val signaleringEventByBehandelaar = SignaleringEvent(
                SignaleringType.Type.ZAAK_OP_NAAM,
                SignaleringEventId(rolUri, null),
                user.username
            )
            every { zrcClientService.readRol(rolUri) } returns rolMedewerker
            every { zrcClientService.readZaak(zaak.url) } returns zaak
            every {
                signaleringService.signaleringInstance(SignaleringType.Type.ZAAK_OP_NAAM)
            } returns createSignalering(zaak = null)
            every { identityService.readUser(user.username, any()) } returns user
            every { signaleringService.isNecessary(any(), user.username) } returns false

            `when`("the event is handled") {
                val records = captureUnitOfWorkRecords(SignaleringEventObserver::class) {
                    signaleringEventObserver.onFire(signaleringEventByBehandelaar)
                }

                then("the handling is logged as unnecessary, with the zaak and without the medewerker who caused it") {
                    with(records.single()) {
                        eventFields("SignaleringEventHandled")["result"] shouldBe "UNNECESSARY"
                        eventFields("SignaleringEventHandled")["subject"] shouldBe zaak.uuid.toString()
                        containsAnywhere(user.username) shouldBe false
                    }
                }

                then("no signalering is stored or sent, because it is not necessary") {
                    verify(exactly = 0) {
                        signaleringService.readInstellingen(any())
                        signaleringService.storeSignalering(any())
                        signaleringService.sendSignalering(any())
                    }
                }
            }
        }

        given("a behandelaar rol for a natuurlijk persoon") {
            val rolNatuurlijkPersoon = createRolNatuurlijkPersoon(
                zaakURI = zaak.url,
                rolType = createBehandelaarRolType(zaakTypeUri = zaak.zaaktype)
            )
            every { zrcClientService.readRol(rolUri) } returns rolNatuurlijkPersoon
            every { zrcClientService.readZaak(zaak.url) } returns zaak

            `when`("the event is handled") {
                signaleringEventObserver.onFire(signaleringEvent)

                then("no signalering is created, because only a medewerker or a group can be signalled") {
                    verify(exactly = 0) {
                        signaleringService.signaleringInstance(any())
                        signaleringService.storeSignalering(any())
                        signaleringService.sendSignalering(any())
                    }
                }
            }
        }

        given("reading the rol fails with an error") {
            every { zrcClientService.readRol(rolUri) } throws NotImplementedError("fakeError")

            `when`("the event is handled") {
                val notImplementedError = shouldThrow<NotImplementedError> {
                    signaleringEventObserver.onFire(signaleringEvent)
                }

                then("the error is passed on to the caller, so that the failure of the async event is logged") {
                    notImplementedError.message shouldBe "fakeError"
                }
            }
        }
    }

    context("Receiving a zaak verlopend event") {
        given("an event for a zaak") {
            val signaleringEvent = SignaleringEvent(
                SignaleringType.Type.ZAAK_VERLOPEND,
                SignaleringEventId(createZaak().url, null),
                null
            )

            `when`("the event is handled") {
                signaleringEventObserver.onFire(signaleringEvent)

                then("it is ignored, because verlopen signaleringen are created by a scheduled job instead") {
                    verify(exactly = 0) {
                        signaleringService.signaleringInstance(any())
                        signaleringService.storeSignalering(any())
                        signaleringService.sendSignalering(any())
                    }
                }
            }
        }
    }

    context("Receiving a zaak document toegevoegd event") {
        val zaak = createZaak()
        val informatieobjectUuid = UUID.randomUUID()
        val zaakInformatieobject = createZaakInformatieobjectForReads(
            informatieobject = URI("https://example.com/enkelvoudiginformatieobjecten/$informatieobjectUuid")
        )
        val zaakInformatieobjectUUID = UUID.randomUUID()
        val signaleringEvent = SignaleringEvent(
            SignaleringType.Type.ZAAK_DOCUMENT_TOEGEVOEGD,
            SignaleringEventId(zaak.url, URI("https://example.com/zaakinformatieobjecten/$zaakInformatieobjectUUID")),
            null
        )
        val behandelaarRolType = createBehandelaarRolType(zaakTypeUri = zaak.zaaktype)

        given("a zaak with a behandelaar medewerker") {
            val user = createUser(username = "fakeBehandelaarId")
            val rolMedewerker = createRolMedewerker(
                zaakURI = zaak.url,
                rolType = behandelaarRolType,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = user.username)
            )
            val storedSignalering = slot<Signalering>()
            every { zrcClientService.readZaak(zaak.url) } returns zaak
            every { zrcClientService.readZaakinformatieobject(zaakInformatieobjectUUID) } returns zaakInformatieobject
            every { zgwApiService.readBehandelaarRoltype(zaak.zaaktype) } returns behandelaarRolType
            every {
                zrcClientService.listRollen(any<RolListParameters>())
            } returns Results(listOf<Rol<*>>(rolMedewerker), 1)
            every {
                signaleringService.signaleringInstance(SignaleringType.Type.ZAAK_DOCUMENT_TOEGEVOEGD)
            } returns createSignalering(
                type = createSignaleringType(
                    type = SignaleringType.Type.ZAAK_DOCUMENT_TOEGEVOEGD,
                    subjecttype = SignaleringSubject.ZAAK
                ),
                zaak = null
            )
            every { identityService.readUser(user.username, any()) } returns user
            every { signaleringService.isNecessary(any(), null) } returns true
            every { signaleringService.readInstellingen(any()) } returns createSignaleringInstellingen(
                isDashboard = true,
                isMail = false
            )
            every { signaleringService.storeSignalering(capture(storedSignalering)) } answers { firstArg() }

            `when`("the event is handled") {
                signaleringEventObserver.onFire(signaleringEvent)

                then("the behandelaar is signalled about the added document") {
                    with(storedSignalering.captured) {
                        targettype shouldBe SignaleringTarget.USER
                        target shouldBe user.username
                        subject shouldBe zaak.uuid.toString()
                        detail shouldBe informatieobjectUuid.toString()
                    }
                }
            }
        }

        given("a zaak without a behandelaar medewerker") {
            every { zrcClientService.readZaak(zaak.url) } returns zaak
            every { zrcClientService.readZaakinformatieobject(zaakInformatieobjectUUID) } returns zaakInformatieobject
            every { zgwApiService.readBehandelaarRoltype(zaak.zaaktype) } returns behandelaarRolType
            every { zrcClientService.listRollen(any<RolListParameters>()) } returns Results(emptyList<Rol<*>>(), 0)

            `when`("the event is handled") {
                signaleringEventObserver.onFire(signaleringEvent)

                then("no signalering is created") {
                    verify(exactly = 0) {
                        signaleringService.signaleringInstance(any())
                        signaleringService.storeSignalering(any())
                        signaleringService.sendSignalering(any())
                    }
                }
            }
        }
    }

    context("Receiving a taak op naam event") {
        given("an event without an actor, for a task with an owner and an assignee") {
            val owner = createUser(username = "fakeOwnerId")
            val assignee = createUser(username = "fakeAssigneeId")
            val task = createTestTask(id = "fakeTaskId", owner = owner.username, assignee = assignee.username)
            val signaleringEvent = SignaleringEvent(
                SignaleringType.Type.TAAK_OP_NAAM,
                SignaleringEventId(task.id, null),
                null
            )
            val sentSignalering = slot<Signalering>()
            every { flowableTaskService.readOpenTask(task.id) } returns task
            every { identityService.readUser(owner.username, any()) } returns owner
            every { identityService.readUser(assignee.username, any()) } returns assignee
            every {
                signaleringService.signaleringInstance(SignaleringType.Type.TAAK_OP_NAAM)
            } returns createSignalering(
                type = createSignaleringType(
                    type = SignaleringType.Type.TAAK_OP_NAAM,
                    subjecttype = SignaleringSubject.TAAK
                ),
                zaak = null
            )
            every { signaleringService.isNecessary(any(), null) } returns true
            every { signaleringService.readInstellingen(any()) } returns createSignaleringInstellingen(
                isDashboard = false,
                isMail = true
            )
            every { signaleringService.sendSignalering(capture(sentSignalering)) } returns true

            `when`("the event is handled") {
                signaleringEventObserver.onFire(signaleringEvent)

                then("the assignee is mailed") {
                    with(sentSignalering.captured) {
                        targettype shouldBe SignaleringTarget.USER
                        target shouldBe assignee.username
                        subject shouldBe task.id
                    }
                }
            }
        }

        given("an event without an actor, for a task without an owner") {
            val assignee = createUser(username = "fakeAssigneeId")
            val task = createTestTask(id = "fakeTaskId", owner = null, assignee = assignee.username)
            val signaleringEvent = SignaleringEvent(
                SignaleringType.Type.TAAK_OP_NAAM,
                SignaleringEventId(task.id, null),
                null
            )
            val sentSignalering = slot<Signalering>()
            every { flowableTaskService.readOpenTask(task.id) } returns task
            every { identityService.readUser(assignee.username, any()) } returns assignee
            every {
                signaleringService.signaleringInstance(SignaleringType.Type.TAAK_OP_NAAM)
            } returns createSignalering(
                type = createSignaleringType(
                    type = SignaleringType.Type.TAAK_OP_NAAM,
                    subjecttype = SignaleringSubject.TAAK
                ),
                zaak = null
            )
            every { signaleringService.isNecessary(any(), null) } returns true
            every { signaleringService.readInstellingen(any()) } returns createSignaleringInstellingen(
                isDashboard = false,
                isMail = true
            )
            every { signaleringService.sendSignalering(capture(sentSignalering)) } returns true

            `when`("the event is handled") {
                signaleringEventObserver.onFire(signaleringEvent)

                then("the assignee is mailed") {
                    sentSignalering.captured.target shouldBe assignee.username
                }
            }
        }

        given("a task without an assignee") {
            val task = createTestTask(id = "fakeTaskId", assignee = null)
            val signaleringEvent = SignaleringEvent(
                SignaleringType.Type.TAAK_OP_NAAM,
                SignaleringEventId(task.id, null),
                createUser().username
            )
            every { flowableTaskService.readOpenTask(task.id) } returns task

            `when`("the event is handled") {
                signaleringEventObserver.onFire(signaleringEvent)

                then("no signalering is created") {
                    verify(exactly = 0) {
                        signaleringService.signaleringInstance(any())
                        signaleringService.storeSignalering(any())
                        signaleringService.sendSignalering(any())
                    }
                }
            }
        }
    }

    context("Receiving a taak afgerond event") {
        val zaak = createZaak()
        val completer = createUser(username = "fakeCompleterId")
        val task = createTestTask(id = "fakeTaskId", caseVariables = mapOf(VAR_ZAAK_UUID to zaak.uuid))
        val signaleringEvent = SignaleringEvent(
            SignaleringType.Type.TAAK_AFGEROND,
            SignaleringEventId(task.id, null),
            completer.username
        )
        val behandelaarRolType = createBehandelaarRolType(zaakTypeUri = zaak.zaaktype)

        given("a completed task on a zaak with a behandelaar medewerker who wants to be mailed") {
            every { flowableTaskService.readTask(task.id) } returns task
            every { zrcClientService.readZaak(zaak.uuid) } returns zaak
            every { zgwApiService.readBehandelaarRoltype(zaak.zaaktype) } returns behandelaarRolType
            val behandelaar = createUser(username = "fakeBehandelaarId")
            val rolMedewerker = createRolMedewerker(
                zaakURI = zaak.url,
                rolType = behandelaarRolType,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = behandelaar.username)
            )
            val sentSignalering = slot<Signalering>()
            every {
                zrcClientService.listRollen(any<RolListParameters>())
            } returns Results(listOf<Rol<*>>(rolMedewerker), 1)
            every {
                signaleringService.signaleringInstance(SignaleringType.Type.TAAK_AFGEROND)
            } returns createSignalering(
                type = createSignaleringType(
                    type = SignaleringType.Type.TAAK_AFGEROND,
                    subjecttype = SignaleringSubject.TAAK
                ),
                zaak = null
            )
            every { identityService.readUser(behandelaar.username, any()) } returns behandelaar
            every { signaleringService.isNecessary(any(), completer.username) } returns true
            every { signaleringService.readInstellingen(any()) } returns createSignaleringInstellingen(
                isDashboard = false,
                isMail = true
            )
            every { signaleringService.sendSignalering(capture(sentSignalering)) } returns true

            `when`("the event is handled") {
                signaleringEventObserver.onFire(signaleringEvent)

                then("the behandelaar of the zaak is mailed about the task, not the one who completed it") {
                    with(sentSignalering.captured) {
                        targettype shouldBe SignaleringTarget.USER
                        target shouldBe behandelaar.username
                        subject shouldBe task.id
                    }
                }
            }
        }

        given("a completed task on a zaak without a behandelaar medewerker") {
            every { flowableTaskService.readTask(task.id) } returns task
            every { zrcClientService.readZaak(zaak.uuid) } returns zaak
            every { zgwApiService.readBehandelaarRoltype(zaak.zaaktype) } returns behandelaarRolType
            every { zrcClientService.listRollen(any<RolListParameters>()) } returns Results(emptyList<Rol<*>>(), 0)

            `when`("the event is handled") {
                signaleringEventObserver.onFire(signaleringEvent)

                then("no signalering is created") {
                    verify(exactly = 0) {
                        signaleringService.signaleringInstance(any())
                        signaleringService.storeSignalering(any())
                        signaleringService.sendSignalering(any())
                    }
                }
            }
        }
    }
})
