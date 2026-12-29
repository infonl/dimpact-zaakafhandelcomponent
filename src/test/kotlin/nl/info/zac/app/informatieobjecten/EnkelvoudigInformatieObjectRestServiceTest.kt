/*
 * SPDX-FileCopyrightText: 2023 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.informatieobjecten

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.datatest.withData
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import jakarta.enterprise.inject.Instance
import jakarta.ws.rs.core.HttpHeaders
import jakarta.ws.rs.core.StreamingOutput
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObject
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObjectCreateLockRequest
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObjectWithLockRequest
import nl.info.client.zgw.drc.model.generated.StatusEnum
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.model.createZaakInformatieobjectForReads
import nl.info.client.zgw.shared.ZgwApiService
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.generated.GerelateerdeZaak
import nl.info.client.zgw.zrc.model.generated.ZaakInformatieObject
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.createBesluitType
import nl.info.client.zgw.ztc.model.createInformatieObjectType
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.client.zgw.ztc.model.generated.VertrouwelijkheidaanduidingEnum
import nl.info.zac.app.exception.RestExceptionMapper
import nl.info.zac.app.identity.model.RestUser
import nl.info.zac.app.informatieobjecten.converter.RestInformatieobjectConverter
import nl.info.zac.app.informatieobjecten.converter.RestInformatieobjecttypeConverter
import nl.info.zac.app.informatieobjecten.exception.EnkelvoudigInformatieObjectConversionException
import nl.info.zac.app.informatieobjecten.model.RestDocumentVerplaatsGegevens
import nl.info.zac.app.informatieobjecten.model.RestDocumentVerwijderenGegevens
import nl.info.zac.app.informatieobjecten.model.RestGekoppeldeZaakEnkelvoudigInformatieObject
import nl.info.zac.app.informatieobjecten.model.RestInformatieobjectZoekParameters
import nl.info.zac.app.informatieobjecten.model.RestOndertekening
import nl.info.zac.app.informatieobjecten.model.RestOndertekeningSoort
import nl.info.zac.app.informatieobjecten.model.createRestDocumentVerzendGegevens
import nl.info.zac.app.informatieobjecten.model.createRestEnkelvoudigInformatieObjectVersieGegevens
import nl.info.zac.app.informatieobjecten.model.createRestEnkelvoudigInformatieobject
import nl.info.zac.app.informatieobjecten.model.createRestFileUpload
import nl.info.zac.app.informatieobjecten.model.createRestInformatieobjectZoekParameters
import nl.info.zac.app.informatieobjecten.model.createRestInformatieobjecttype
import nl.info.zac.app.shared.RestVertrouwelijkheidaanduiding
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.configuration.FileSizeConfiguration
import nl.info.zac.document.content.DocumentContentReader
import nl.info.zac.document.detacheddocument.DetachedDocumentNotFoundException
import nl.info.zac.document.detacheddocument.DetachedDocumentService
import nl.info.zac.document.detacheddocument.repository.model.DetachedDocument
import nl.info.zac.document.inboxdocument.InboxDocumentService
import nl.info.zac.document.inboxdocument.repository.model.InboxDocument
import nl.info.zac.enkelvoudiginformatieobject.EnkelvoudigInformatieObjectLockService
import nl.info.zac.enkelvoudiginformatieobject.EnkelvoudigInformatieObjectUpdateService
import nl.info.zac.event.EventingService
import nl.info.zac.event.RequestOrigin
import nl.info.zac.exception.ErrorCode.ERROR_CODE_DOCUMENT_UPLOAD_INVALID
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.history.converter.ZaakHistoryLineConverter
import nl.info.zac.history.model.HistoryLine
import nl.info.zac.notification.Action
import nl.info.zac.notification.InMemoryRecordedWriteStore
import nl.info.zac.notification.NotificationEchoCorrelation
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.exception.PolicyException
import nl.info.zac.policy.output.createDocumentRechten
import nl.info.zac.policy.output.createDocumentRechtenAllDeny
import nl.info.zac.policy.output.createZaakRechten
import nl.info.zac.policy.output.createZaakRechtenAllDeny
import nl.info.zac.search.model.DocumentIndicatie
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.time.ZacTime
import nl.info.zac.webdav.WebdavHelper
import nl.info.zac.websocket.event.ScreenEvent
import nl.info.zac.websocket.event.ScreenEventType
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import nl.info.zac.zaak.model.RelatieType
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.time.LocalDate
import java.util.UUID

@Suppress("LargeClass")
class EnkelvoudigInformatieObjectRestServiceTest : BehaviorSpec({
    val drcClientService = mockk<DrcClientService>()
    val enkelvoudigInformatieObjectDownloadService = mockk<EnkelvoudigInformatieObjectDownloadService>()
    val enkelvoudigInformatieObjectLockService = mockk<EnkelvoudigInformatieObjectLockService>()
    val enkelvoudigInformatieObjectUpdateService = mockk<EnkelvoudigInformatieObjectUpdateService>()
    val enkelvoudigInformatieObjectConvertService = mockk<EnkelvoudigInformatieObjectConvertService>()
    val eventingService = mockk<EventingService>()
    val inboxDocumentService = mockk<InboxDocumentService>()
    val loggedInUserInstance = mockk<Instance<LoggedInUser>>()
    val detachedDocumentService = mockk<DetachedDocumentService>()
    val policyService = mockk<PolicyService>()
    val zaakspecifiekeAutorisatieService = mockk<ZaakspecifiekeAutorisatieService>()
    val zaakHistoryLineConverter = mockk<ZaakHistoryLineConverter>()
    val restInformatieobjectConverter = mockk<RestInformatieobjectConverter>()
    val restInformatieobjecttypeConverter = mockk<RestInformatieobjecttypeConverter>()
    val webdavHelper = mockk<WebdavHelper>()
    val zgwApiService = mockk<ZgwApiService>()
    val zrcClientService = mockk<ZrcClientService>()
    val ztcClientService = mockk<ZtcClientService>()
    val notificationEchoCorrelation = NotificationEchoCorrelation(
        eventingService = eventingService,
        requestOrigin = RequestOrigin(),
        recordedWriteStore = InMemoryRecordedWriteStore(recordLifetimeSeconds = 600)
    )
    val enkelvoudigInformatieObjectRestService = EnkelvoudigInformatieObjectRestService(
        drcClientService = drcClientService,
        ztcClientService = ztcClientService,
        zrcClientService = zrcClientService,
        zgwApiService = zgwApiService,
        detachedDocumentService = detachedDocumentService,
        inboxDocumentService = inboxDocumentService,
        enkelvoudigInformatieObjectLockService = enkelvoudigInformatieObjectLockService,
        eventingService = eventingService,
        restInformatieobjectConverter = restInformatieobjectConverter,
        restInformatieobjecttypeConverter = restInformatieobjecttypeConverter,
        zaakHistoryLineConverter = zaakHistoryLineConverter,
        loggedInUserInstance = loggedInUserInstance,
        webdavHelper = webdavHelper,
        policyService = policyService,
        enkelvoudigInformatieObjectDownloadService = enkelvoudigInformatieObjectDownloadService,
        enkelvoudigInformatieObjectUpdateService = enkelvoudigInformatieObjectUpdateService,
        enkelvoudigInformatieObjectConvertService = enkelvoudigInformatieObjectConvertService,
        documentContentReader = DocumentContentReader(
            FileSizeConfiguration(maxFileSizeMB = 80L, maxInMemoryFileSizeMB = 80L)
        ),
        zaakspecifiekeAutorisatieService = zaakspecifiekeAutorisatieService,
        notificationEchoCorrelation = notificationEchoCorrelation
    )

    isolationMode = IsolationMode.InstancePerTest

    given("an enkelvoudig informatieobject has been uploaded, and the zaak is open") {
        val zaak = createZaak()
        val documentReferentieId = "fakeDocumentReferentieId"
        val restEnkelvoudigInformatieobject = createRestEnkelvoudigInformatieobject()
        val responseRestEnkelvoudigInformatieobject = createRestEnkelvoudigInformatieobject()
        val restFileUpload = createRestFileUpload()
        val enkelvoudigInformatieObjectData = createEnkelvoudigInformatieObjectCreateLockRequest()
        val zaakInformatieobject = createZaakInformatieobjectForReads()
        val loggedInUser = createLoggedInUser()

        every { zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { loggedInUserInstance.get() } returns loggedInUser

        `when`(
            "the enkelvoudig informatieobject update is done by a role that is allowed to change the zaak"
        ) {
            every { policyService.readZaakRechten(zaak, loggedInUser) } returns createZaakRechtenAllDeny(
                toevoegenDocument = true
            )
            every {
                restInformatieobjectConverter.convertEnkelvoudigInformatieObject(restEnkelvoudigInformatieobject)
            } returns enkelvoudigInformatieObjectData
            every {
                restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(zaakInformatieobject)
            } returns responseRestEnkelvoudigInformatieobject
            every {
                enkelvoudigInformatieObjectUpdateService.createZaakInformatieobjectForZaak(
                    zaak = zaak,
                    enkelvoudigInformatieObjectCreateLockRequest = enkelvoudigInformatieObjectData,
                    taskId = null,
                    content = any()
                )
            } answers {
                notificationEchoCorrelation.recordWrite(zaakInformatieobject.url, Action.CREATE, "fakeUsername")
                zaakInformatieobject
            }
            val sentScreenEvent = slot<ScreenEvent>()
            every { eventingService.sendAfterCommit(capture(sentScreenEvent)) } just Runs

            val returnedRESTEnkelvoudigInformatieobject =
                enkelvoudigInformatieObjectRestService.createEnkelvoudigInformatieobjectAndUploadFile(
                    zaakUuid = zaak.uuid,
                    documentReferenceId = documentReferentieId,
                    isTaakObject = false,
                    restEnkelvoudigInformatieobject = restEnkelvoudigInformatieobject
                )

            then(
                "the screens of the zaak are told about the new document at once, not by the notifications, " +
                    "with the zaakinformatieobject as detail so that other users get the document toast"
            ) {
                verify(exactly = 1) { eventingService.sendAfterCommit(any()) }
                with(sentScreenEvent.captured) {
                    objectType shouldBe ScreenEventType.ZAAK_INFORMATIEOBJECTEN
                    objectId.resource shouldBe zaak.uuid.toString()
                    objectId.detail shouldBe zaakInformatieobject.url.extractUuid().toString()
                }
            }

            then("the enkelvoudig informatieobject is added to the zaak") {
                returnedRESTEnkelvoudigInformatieobject shouldBe responseRestEnkelvoudigInformatieobject
                verify(exactly = 1) {
                    enkelvoudigInformatieObjectUpdateService.createZaakInformatieobjectForZaak(
                        zaak = zaak,
                        enkelvoudigInformatieObjectCreateLockRequest = enkelvoudigInformatieObjectData,
                        taskId = null,
                        content = any()
                    )
                }
            }
        }

        `when`(
            "the enkelvoudig informatieobject update is triggered but the ZGW client service throws an exception"
        ) {
            every { policyService.readZaakRechten(zaak, loggedInUser) } returns createZaakRechtenAllDeny(
                toevoegenDocument = true
            )
            every {
                restInformatieobjectConverter.convertEnkelvoudigInformatieObject(restEnkelvoudigInformatieobject)
            } returns enkelvoudigInformatieObjectData
            every {
                enkelvoudigInformatieObjectUpdateService.createZaakInformatieobjectForZaak(
                    zaak = zaak,
                    enkelvoudigInformatieObjectCreateLockRequest = enkelvoudigInformatieObjectData,
                    taskId = null,
                    content = any()
                )
            } throws RuntimeException("fake exception")

            shouldThrow<RuntimeException> {
                enkelvoudigInformatieObjectRestService.createEnkelvoudigInformatieobjectAndUploadFile(
                    zaakUuid = zaak.uuid,
                    documentReferenceId = documentReferentieId,
                    isTaakObject = false,
                    restEnkelvoudigInformatieobject = restEnkelvoudigInformatieobject
                )
            }

            then("the enkelvoudig informatieobject is not added to the zaak but is removed from the HTTP session") {
                verify(exactly = 1) {
                    enkelvoudigInformatieObjectUpdateService.createZaakInformatieobjectForZaak(
                        zaak = zaak,
                        enkelvoudigInformatieObjectCreateLockRequest = enkelvoudigInformatieObjectData,
                        taskId = null,
                        content = any()
                    )
                }
            }
        }

        `when`("the enkelvoudig informatieobject is updated") {
            every { policyService.readZaakRechten(zaak, loggedInUser) } returns createZaakRechtenAllDeny(
                toevoegenDocument = true
            )
            every {
                restInformatieobjectConverter.convertEnkelvoudigInformatieObject(restEnkelvoudigInformatieobject)
            } returns enkelvoudigInformatieObjectData
            every {
                restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(zaakInformatieobject)
            } returns responseRestEnkelvoudigInformatieobject
            every {
                enkelvoudigInformatieObjectUpdateService.createZaakInformatieobjectForZaak(
                    zaak = zaak,
                    enkelvoudigInformatieObjectCreateLockRequest = enkelvoudigInformatieObjectData,
                    taskId = null,
                    content = any()
                )
            } returns zaakInformatieobject
            restEnkelvoudigInformatieobject.file = restFileUpload.file!!.inputStream()
            restEnkelvoudigInformatieobject.formaat = restFileUpload.type

            val returnedRESTEnkelvoudigInformatieobject =
                enkelvoudigInformatieObjectRestService.createEnkelvoudigInformatieobjectAndUploadFile(
                    zaakUuid = zaak.uuid,
                    documentReferenceId = documentReferentieId,
                    isTaakObject = false,
                    restEnkelvoudigInformatieobject = restEnkelvoudigInformatieobject,
                )

            then("the enkelvoudig informatieobject is added to the zaak") {
                returnedRESTEnkelvoudigInformatieobject shouldBe responseRestEnkelvoudigInformatieobject
                verify(exactly = 1) {
                    enkelvoudigInformatieObjectUpdateService.createZaakInformatieobjectForZaak(
                        zaak = zaak,
                        enkelvoudigInformatieObjectCreateLockRequest = enkelvoudigInformatieObjectData,
                        taskId = null,
                        content = any()
                    )
                }
            }
        }

        `when`("enkelvoudig informatieobject is updated by a user that has no access") {
            every { policyService.readZaakRechten(zaak, loggedInUser) } returns createZaakRechtenAllDeny()

            val exception = shouldThrow<PolicyException> {
                enkelvoudigInformatieObjectRestService.createEnkelvoudigInformatieobjectAndUploadFile(
                    zaakUuid = zaak.uuid,
                    documentReferenceId = documentReferentieId,
                    isTaakObject = false,
                    restEnkelvoudigInformatieobject = restEnkelvoudigInformatieobject,
                )
            }

            then("it throws exception with no message") {
                exception.message shouldBe null
            }
        }
    }

    given("a document to be added to an open zaak, submitted without a file") {
        val zaak = createZaak()
        val restEnkelvoudigInformatieobject = createRestEnkelvoudigInformatieobject(file = null)
        val loggedInUser = createLoggedInUser()
        every { zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { loggedInUserInstance.get() } returns loggedInUser
        every { policyService.readZaakRechten(zaak, loggedInUser) } returns createZaakRechtenAllDeny(
            toevoegenDocument = true
        )
        every {
            restInformatieobjectConverter.convertEnkelvoudigInformatieObject(restEnkelvoudigInformatieobject)
        } returns createEnkelvoudigInformatieObjectCreateLockRequest()

        `when`("the document is added") {
            val inputValidationFailedException = shouldThrow<InputValidationFailedException> {
                enkelvoudigInformatieObjectRestService.createEnkelvoudigInformatieobjectAndUploadFile(
                    zaakUuid = zaak.uuid,
                    documentReferenceId = "fakeDocumentReferentieId",
                    isTaakObject = false,
                    restEnkelvoudigInformatieobject = restEnkelvoudigInformatieobject
                )
            }

            then("the upload is refused as invalid and no document is created") {
                inputValidationFailedException.errorCode shouldBe ERROR_CODE_DOCUMENT_UPLOAD_INVALID
                verify(exactly = 0) {
                    enkelvoudigInformatieObjectUpdateService.createZaakInformatieobjectForZaak(
                        zaak = any(),
                        enkelvoudigInformatieObjectCreateLockRequest = any(),
                        taskId = any(),
                        content = any()
                    )
                }
            }
        }
    }

    given("an enkelvoudig informatieobject has been uploaded, and the zaak is closed") {
        val closedZaak = createZaak(
            endDate = ZacTime.today()
        )
        val documentReferentieId = "fakeDocumentReferentieId"
        val restEnkelvoudigInformatieobject = createRestEnkelvoudigInformatieobject()
        val responseRestEnkelvoudigInformatieobject =
            createRestEnkelvoudigInformatieobject()
        val enkelvoudigInformatieObjectData = createEnkelvoudigInformatieObjectCreateLockRequest()
        val zaakInformatieobject = createZaakInformatieobjectForReads()
        val loggedInUser = createLoggedInUser()

        every { zrcClientService.readZaak(closedZaak.uuid) } returns closedZaak
        every {
            restInformatieobjectConverter.convertEnkelvoudigInformatieObject(restEnkelvoudigInformatieobject)
        } returns enkelvoudigInformatieObjectData
        every {
            enkelvoudigInformatieObjectUpdateService.createZaakInformatieobjectForZaak(
                zaak = closedZaak,
                enkelvoudigInformatieObjectCreateLockRequest = enkelvoudigInformatieObjectData,
                taskId = null,
                content = any()
            )
        } returns zaakInformatieobject
        every {
            restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(zaakInformatieobject)
        } returns responseRestEnkelvoudigInformatieobject
        every { loggedInUserInstance.get() } returns loggedInUser

        `when`(
            "the enkelvoudig informatieobject is updated by a role that is allowed to change the zaak"
        ) {
            every { policyService.readZaakRechten(closedZaak, loggedInUser) } returns createZaakRechtenAllDeny(
                toevoegenDocument = true
            )

            val returnedRESTEnkelvoudigInformatieobject =
                enkelvoudigInformatieObjectRestService.createEnkelvoudigInformatieobjectAndUploadFile(
                    zaakUuid = closedZaak.uuid,
                    documentReferenceId = documentReferentieId,
                    isTaakObject = false,
                    restEnkelvoudigInformatieobject = restEnkelvoudigInformatieobject
                )

            then("the enkelvoudig informatieobject is added to the zaak") {
                returnedRESTEnkelvoudigInformatieobject shouldBe responseRestEnkelvoudigInformatieobject
                verify(exactly = 1) {
                    enkelvoudigInformatieObjectUpdateService.createZaakInformatieobjectForZaak(
                        zaak = closedZaak,
                        enkelvoudigInformatieObjectCreateLockRequest = enkelvoudigInformatieObjectData,
                        taskId = null,
                        content = any()
                    )
                }
            }
        }
    }

    given("enkelvoudig informatieobject has been uploaded, and the zaak is open") {
        val zaak = createZaak()
        val restEnkelvoudigInformatieobject = createRestEnkelvoudigInformatieobject()
        val enkelvoudigInformatieObjectWithLockData = createEnkelvoudigInformatieObjectWithLockRequest()
        val restEnkelvoudigInformatieObjectVersieGegevens = createRestEnkelvoudigInformatieObjectVersieGegevens()
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()
        val enkelvoudigInformatieObjectUuid = enkelvoudigInformatieObject.url.extractUuid()

        every {
            drcClientService.readEnkelvoudigInformatieobject(enkelvoudigInformatieObjectUuid)
        } returns enkelvoudigInformatieObject
        every { zrcClientService.readZaak(zaak.uuid) } returns zaak

        `when`("the enkelvoudig informatieobject is updated from user with access") {
            every {
                policyService.readDocumentRechten(enkelvoudigInformatieObject, zaak)
            } returns createDocumentRechtenAllDeny(toevoegenNieuweVersie = true)
            every {
                restInformatieobjectConverter.convert(restEnkelvoudigInformatieObjectVersieGegevens)
            } returns enkelvoudigInformatieObjectWithLockData
            every {
                enkelvoudigInformatieObjectUpdateService.updateEnkelvoudigInformatieObjectWithLockData(
                    enkelvoudigInformatieObjectUUID = enkelvoudigInformatieObject.url.extractUuid(),
                    enkelvoudigInformatieObjectWithLockRequest = enkelvoudigInformatieObjectWithLockData,
                    toelichting = null,
                    content = any()
                )
            } answers {
                notificationEchoCorrelation.recordWrite(enkelvoudigInformatieObject.url, Action.UPDATE, "fakeUsername")
                enkelvoudigInformatieObject
            }
            every {
                restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(enkelvoudigInformatieObject)
            } returns restEnkelvoudigInformatieobject
            every {
                eventingService.sendAfterCommit(
                    ScreenEventType.ENKELVOUDIG_INFORMATIEOBJECT.updated(enkelvoudigInformatieObjectUuid)
                )
            } just Runs

            val returnedRESTEnkelvoudigInformatieobject =
                enkelvoudigInformatieObjectRestService.updateEnkelvoudigInformatieobjectAndUploadFile(
                    uuid = enkelvoudigInformatieObjectUuid,
                    zaakUuid = zaak.uuid,
                    enkelvoudigInformatieObjectVersieGegevens = restEnkelvoudigInformatieObjectVersieGegevens
                )

            then("the screens of the document are told about the new version at once, not by the notification") {
                verify(exactly = 1) {
                    eventingService.sendAfterCommit(
                        ScreenEventType.ENKELVOUDIG_INFORMATIEOBJECT.updated(enkelvoudigInformatieObjectUuid)
                    )
                }
            }

            then("the changes are stored in the backing services") {
                returnedRESTEnkelvoudigInformatieobject shouldBe restEnkelvoudigInformatieobject
                verify(exactly = 1) {
                    drcClientService.readEnkelvoudigInformatieobject(enkelvoudigInformatieObjectUuid)
                    enkelvoudigInformatieObjectUpdateService.updateEnkelvoudigInformatieObjectWithLockData(
                        enkelvoudigInformatieObjectUUID = enkelvoudigInformatieObjectUuid,
                        enkelvoudigInformatieObjectWithLockRequest = enkelvoudigInformatieObjectWithLockData,
                        toelichting = null,
                        content = any()
                    )
                }
            }
        }

        `when`("the enkelvoudig informatieobject is updated by a user that has no access") {
            every {
                policyService.readDocumentRechten(enkelvoudigInformatieObject, zaak)
            } returns createDocumentRechtenAllDeny()

            val exception = shouldThrow<PolicyException> {
                enkelvoudigInformatieObjectRestService.updateEnkelvoudigInformatieobjectAndUploadFile(
                    uuid = enkelvoudigInformatieObjectUuid,
                    zaakUuid = zaak.uuid,
                    enkelvoudigInformatieObjectVersieGegevens = restEnkelvoudigInformatieObjectVersieGegevens
                )
            }

            then("it throws exception with no message") {
                exception.message shouldBe null
            }
        }
    }

    given("an enkelvoudig informatieobject in an open zaak, and a new version that changes only its metadata") {
        val zaak = createZaak()
        val restEnkelvoudigInformatieobject = createRestEnkelvoudigInformatieobject()
        val enkelvoudigInformatieObjectWithLockData = createEnkelvoudigInformatieObjectWithLockRequest()
        val restEnkelvoudigInformatieObjectVersieGegevens = createRestEnkelvoudigInformatieObjectVersieGegevens(
            file = null
        ).apply { toelichting = "fakeToelichting" }
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()
        val enkelvoudigInformatieObjectUuid = enkelvoudigInformatieObject.url.extractUuid()

        every {
            drcClientService.readEnkelvoudigInformatieobject(enkelvoudigInformatieObjectUuid)
        } returns enkelvoudigInformatieObject
        every { zrcClientService.readZaak(zaak.uuid) } returns zaak
        every {
            policyService.readDocumentRechten(enkelvoudigInformatieObject, zaak)
        } returns createDocumentRechtenAllDeny(toevoegenNieuweVersie = true)
        every {
            restInformatieobjectConverter.convert(restEnkelvoudigInformatieObjectVersieGegevens)
        } returns enkelvoudigInformatieObjectWithLockData
        every {
            enkelvoudigInformatieObjectUpdateService.updateEnkelvoudigInformatieObjectWithLockData(
                enkelvoudigInformatieObjectUUID = enkelvoudigInformatieObjectUuid,
                enkelvoudigInformatieObjectWithLockRequest = enkelvoudigInformatieObjectWithLockData,
                toelichting = "fakeToelichting",
                content = null
            )
        } returns enkelvoudigInformatieObject
        every {
            restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(enkelvoudigInformatieObject)
        } returns restEnkelvoudigInformatieobject

        `when`("the new version is submitted") {
            val returnedRestEnkelvoudigInformatieobject =
                enkelvoudigInformatieObjectRestService.updateEnkelvoudigInformatieobjectAndUploadFile(
                    uuid = enkelvoudigInformatieObjectUuid,
                    zaakUuid = zaak.uuid,
                    enkelvoudigInformatieObjectVersieGegevens = restEnkelvoudigInformatieObjectVersieGegevens
                )

            then("the metadata is stored without any document content") {
                returnedRestEnkelvoudigInformatieobject shouldBe restEnkelvoudigInformatieobject
                verify(exactly = 1) {
                    enkelvoudigInformatieObjectUpdateService.updateEnkelvoudigInformatieObjectWithLockData(
                        enkelvoudigInformatieObjectUUID = enkelvoudigInformatieObjectUuid,
                        enkelvoudigInformatieObjectWithLockRequest = enkelvoudigInformatieObjectWithLockData,
                        toelichting = "fakeToelichting",
                        content = null
                    )
                }
            }
        }
    }

    given(
        """
            REST informatieobject zoek parameters with an enkelvoudig informatieobject 
            containing informatie object uuids
            """
    ) {
        val zaakUuid = UUID.randomUUID()
        val informatieobjectUUIDs = listOf(UUID.randomUUID(), UUID.randomUUID())
        val restInformatieobjectZoekParameters = createRestInformatieobjectZoekParameters(
            informatieobjectUUIDs = informatieobjectUUIDs,
            zaakUuid = zaakUuid
        )
        val zaak = createZaak()
        val restEnkelvoudigInformatieobjecten = listOf(
            createRestEnkelvoudigInformatieobject(),
            createRestEnkelvoudigInformatieobject()
        )

        every { zrcClientService.readZaak(zaakUuid) } returns zaak
        every {
            restInformatieobjectConverter.convertUUIDsToREST(informatieobjectUUIDs, zaak)
        } returns restEnkelvoudigInformatieobjecten

        `when`("the list of enkelvoudig informatieobject is requested") {
            val returnedRestEnkelvoudigInformatieobjecten =
                enkelvoudigInformatieObjectRestService.listEnkelvoudigInformatieobjecten(
                    restInformatieobjectZoekParameters
                )

            then("the returned enkelvoudige informatie objecten are as expected") {
                with(returnedRestEnkelvoudigInformatieobjecten) {
                    size shouldBe 2
                    this[0] shouldBe restEnkelvoudigInformatieobjecten[0]
                    this[1] shouldBe restEnkelvoudigInformatieobjecten[1]
                }
            }
        }
    }

    given(
        """
            REST informatieobject zoek parameters with an enkelvoudig informatieobject 
            not containing informatie object uuids, and creating a deel with a deelzaak
            """
    ) {
        val zaakUuid = UUID.randomUUID()
        val besluittypeUuid = UUID.randomUUID()
        val informatieobjectUUID = UUID.randomUUID()
        val restInformatieobjectZoekParameters = createRestInformatieobjectZoekParameters(
            besluittypeUuid = besluittypeUuid,
            gekoppeldeZaakDocumenten = true,
            informatieobjectUUIDs = null,
            zaakUuid = zaakUuid
        )
        val deelzaak = createZaak()
        val zaak = createZaak(
            deelzaken = listOf(deelzaak.url)
        )
        val restEnkelvoudigInformatieobjecten = listOf(
            createRestEnkelvoudigInformatieobject(
                informatieobjectTypeUUID = informatieobjectUUID
            )
        )
        val zaakInformatieobjecten = listOf(
            createZaakInformatieobjectForReads()
        )
        val besluitType = createBesluitType(
            url = URI("https://example.com/$besluittypeUuid"),
            informatieobjecttypen = listOf(
                URI("https://example.com/$informatieobjectUUID"),
            )
        )
        val loggedInUser = createLoggedInUser()

        every { zrcClientService.readZaak(zaakUuid) } returns zaak
        every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns emptyList()
        every {
            policyService.readZaakRechten(
                zaak = zaak,
                loggedInUser = loggedInUser,
                zaakAutorisatieGegevens = any()
            )
        } returns createZaakRechten()
        every { zrcClientService.listZaakinformatieobjecten(zaak) } returns zaakInformatieobjecten
        every {
            restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(zaakInformatieobjecten[0], zaak, any())
        } returns restEnkelvoudigInformatieobjecten[0]
        every { zrcClientService.readZaak(deelzaak.url) } returns deelzaak
        every { zrcClientService.listZaakinformatieobjecten(deelzaak) } returns emptyList()
        every {
            ztcClientService.readBesluittype(restInformatieobjectZoekParameters.besluittypeUUID!!)
        } returns besluitType
        every { loggedInUserInstance.get() } returns loggedInUser

        `when`("the list of enkelvoudig informatieobject is requested") {
            val returnedRestEnkelvoudigInformatieobjecten =
                enkelvoudigInformatieObjectRestService.listEnkelvoudigInformatieobjecten(
                    restInformatieobjectZoekParameters
                )

            then("the returned enkelvoudige informatie objecten are as expected") {
                with(returnedRestEnkelvoudigInformatieobjecten) {
                    size shouldBe 1
                    this[0] shouldBe restEnkelvoudigInformatieobjecten[0]
                }
            }
        }
    }

    given("a zaak with two documenten") {
        val zaak = createZaak()
        val restInformatieobjectZoekParameters = RestInformatieobjectZoekParameters(zaakUUID = zaak.uuid)
        val zaakInformatieobjecten = listOf(
            createZaakInformatieobjectForReads(),
            createZaakInformatieobjectForReads()
        )
        val loggedInUser = createLoggedInUser()
        val zaakAutorisatieGegevensForPolicy = slot<ZaakAutorisatieGegevens>()
        val zaakAutorisatieGegevensForConverter = mutableListOf<ZaakAutorisatieGegevens>()
        every { zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns emptyList()
        every {
            policyService.readZaakRechten(
                zaak = zaak,
                loggedInUser = loggedInUser,
                zaakAutorisatieGegevens = capture(zaakAutorisatieGegevensForPolicy)
            )
        } returns createZaakRechten()
        every { zrcClientService.listZaakinformatieobjecten(zaak) } returns zaakInformatieobjecten
        every {
            restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(
                any<ZaakInformatieObject>(),
                zaak,
                capture(zaakAutorisatieGegevensForConverter)
            )
        } returns createRestEnkelvoudigInformatieobject()
        every { loggedInUserInstance.get() } returns loggedInUser

        `when`("the documenten of the zaak are listed") {
            enkelvoudigInformatieObjectRestService.listEnkelvoudigInformatieobjecten(restInformatieobjectZoekParameters)

            then("Open Zaak is asked only once whether the zaak is zaakspecifiek geautoriseerd") {
                verify(exactly = 1) { zrcClientService.listZaakeigenschappen(zaak.uuid) }
            }

            and("the policy check and the conversion of every document use the same zaakspecifieke autorisatie data") {
                zaakAutorisatieGegevensForConverter.size shouldBe 2
                zaakAutorisatieGegevensForConverter.forEach {
                    it shouldBeSameInstanceAs zaakAutorisatieGegevensForPolicy.captured
                }
            }
        }
    }

    given(
        """
            REST informatieobject zoek parameters with an enkelvoudig informatieobject
            not containing informatie object uuids, and the zaak has a gerelateerde zaak
            """
    ) {
        val zaakUuid = UUID.randomUUID()
        val gerelateerdeZaakUri = URI("https://example.com/zaak/${UUID.randomUUID()}")
        val gerelateerdeZaak = createZaak()
        val restInformatieobjectZoekParameters = RestInformatieobjectZoekParameters(
            zaakUUID = zaakUuid,
            shouldIncludeGekoppeldeZaakDocumenten = true,
            informatieobjectUUIDs = null
        )
        val zaak = createZaak().apply {
            gerelateerdeZaken = mutableListOf(GerelateerdeZaak().url(gerelateerdeZaakUri))
        }
        val restEnkelvoudigInformatieobjectVoorZaak = createRestEnkelvoudigInformatieobject()
        val restGekoppeldeZaakEnkelvoudigInformatieObject = RestGekoppeldeZaakEnkelvoudigInformatieObject(uuid = UUID.randomUUID())
        val zaakInformatieobjecten = listOf(
            createZaakInformatieobjectForReads()
        )
        val gerelateerdeZaakInformatieobjecten = listOf(
            createZaakInformatieobjectForReads()
        )
        val loggedInUser = createLoggedInUser()

        every { zrcClientService.readZaak(zaakUuid) } returns zaak
        every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns emptyList()
        every {
            policyService.readZaakRechten(
                zaak = zaak,
                loggedInUser = loggedInUser,
                zaakAutorisatieGegevens = any()
            )
        } returns createZaakRechten()
        every { zrcClientService.listZaakinformatieobjecten(zaak) } returns zaakInformatieobjecten
        every {
            restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(zaakInformatieobjecten[0], zaak, any())
        } returns restEnkelvoudigInformatieobjectVoorZaak
        every { zrcClientService.readZaak(gerelateerdeZaakUri) } returns gerelateerdeZaak
        every { zrcClientService.listZaakinformatieobjecten(gerelateerdeZaak) } returns gerelateerdeZaakInformatieobjecten
        every { zrcClientService.listZaakeigenschappen(gerelateerdeZaak.uuid) } returns emptyList()
        every {
            restInformatieobjectConverter.convertToREST(
                zaakInformatieObject = gerelateerdeZaakInformatieobjecten[0],
                relatieType = RelatieType.GERELATEERD,
                zaak = gerelateerdeZaak,
                zaakAutorisatieGegevens = match { !it.isZaakspecifiekGeautoriseerd }
            )
        } returns restGekoppeldeZaakEnkelvoudigInformatieObject
        every { loggedInUserInstance.get() } returns loggedInUser

        `when`("the list of enkelvoudig informatieobject is requested") {
            val returnedRestEnkelvoudigInformatieobjecten =
                enkelvoudigInformatieObjectRestService.listEnkelvoudigInformatieobjecten(
                    restInformatieobjectZoekParameters
                )

            then("the returned enkelvoudige informatie objecten include the gerelateerde zaak documents") {
                with(returnedRestEnkelvoudigInformatieobjecten) {
                    size shouldBe 2
                    this[0] shouldBe restEnkelvoudigInformatieobjectVoorZaak
                    this[1] shouldBe restGekoppeldeZaakEnkelvoudigInformatieObject
                }
            }
        }
    }

    given("An enkelvoudig informatieobject") {
        val informatieobjectUUID = UUID.randomUUID()
        val zaak = createZaak()
        val enkelvoudiginformatieobject = createEnkelvoudigInformatieObject()
        val restEnkelvoudigInformatieObjectVersieGegevens =
            createRestEnkelvoudigInformatieObjectVersieGegevens(uuid = informatieobjectUUID)
        every {
            drcClientService.readEnkelvoudigInformatieobject(informatieobjectUUID)
        } returns enkelvoudiginformatieobject

        `when`("the current version of the enkelvoudig informatieobject is requested") {
            every { zrcClientService.listZaakinformatieobjecten(enkelvoudiginformatieobject) } returns emptyList()
            every { policyService.readDocumentRechten(enkelvoudiginformatieobject, null) } returns createDocumentRechten()
            every {
                restInformatieobjectConverter.convertToRestEnkelvoudigInformatieObjectVersieGegevens(
                    enkelvoudiginformatieobject
                )
            } returns restEnkelvoudigInformatieObjectVersieGegevens

            val returnedEnkelvoudigInformatieObjectVersieGegevens =
                enkelvoudigInformatieObjectRestService.readHuidigeVersieInformatieObject(informatieobjectUUID)

            then("the current version of the enkelvoudig informatieobject is returned") {
                returnedEnkelvoudigInformatieObjectVersieGegevens shouldBe restEnkelvoudigInformatieObjectVersieGegevens
            }
        }
        `when`("the enkelvoudig informatieobject is converted") {
            every { zrcClientService.readZaak(zaak.uuid) } returns zaak
            every { policyService.readDocumentRechten(enkelvoudiginformatieobject, zaak) } returns createDocumentRechten()
            every {
                enkelvoudigInformatieObjectConvertService.convertEnkelvoudigInformatieObjectToPDF(
                    any(), any()
                )
            } just Runs

            val response = enkelvoudigInformatieObjectRestService.convertInformatieObjectToPDF(
                informatieobjectUUID,
                zaak.uuid
            )

            then("the response should be no content") {
                response.status shouldBe 204
                verify(exactly = 1) {
                    enkelvoudigInformatieObjectConvertService.convertEnkelvoudigInformatieObjectToPDF(
                        enkelvoudiginformatieobject,
                        informatieobjectUUID
                    )
                }
            }
        }
        `when`("the enkelvoudig informatieobject is converted but an exception was thrown") {
            every { zrcClientService.readZaak(zaak.uuid) } returns zaak
            every { policyService.readDocumentRechten(enkelvoudiginformatieobject, zaak) } returns createDocumentRechten()
            every {
                enkelvoudigInformatieObjectConvertService.convertEnkelvoudigInformatieObjectToPDF(
                    any(),
                    any()
                )
            } throws EnkelvoudigInformatieObjectConversionException()

            val exception = shouldThrow<EnkelvoudigInformatieObjectConversionException> {
                enkelvoudigInformatieObjectRestService.convertInformatieObjectToPDF(
                    informatieobjectUUID,
                    zaak.uuid
                )
            }

            then("the response should be an error message") {
                val response = RestExceptionMapper().toResponse(exception)
                response.status shouldBe 400
                val entity = response.entity as String
                entity shouldContain """"message":"msg.error.enkelvoudiginformatieobject.conversion.failed""""
            }
        }
    }
    given("A zaak with two informatieobjecttypes") {
        val zaak = createZaak()
        val informatieObjectTypeUUID1 = UUID.randomUUID()
        val informatieObjectTypeUUID2 = UUID.randomUUID()
        val informatieObjectTypes = listOf(
            createInformatieObjectType(
                uri = URI("https://example.com/catalogus/$informatieObjectTypeUUID1"),
                omschrijving = "fakeOmschrijving1",
                vertrouwelijkheidaanduiding = VertrouwelijkheidaanduidingEnum.OPENBAAR,
                concept = true
            ),
            createInformatieObjectType(
                uri = URI("https://example.com/catalogus/$informatieObjectTypeUUID2"),
                omschrijving = "fakeOmschrijving2",
                vertrouwelijkheidaanduiding = VertrouwelijkheidaanduidingEnum.BEPERKT_OPENBAAR,
                concept = false
            )
        )
        every { zrcClientService.readZaak(zaak.uuid) } returns zaak
        with(ztcClientService) {
            every { readZaaktype(zaak.zaaktype).informatieobjecttypen } returns informatieObjectTypes.map { it.url }
            informatieObjectTypes.forEachIndexed { index, informatieObjectType, ->
                every { readInformatieobjecttype(informatieObjectType.url) } returns informatieObjectTypes[index]
            }
        }

        `when`("the informatieobjecttypes for the zaak are requested") {
            val returnedRestInformatieobjecttypes = enkelvoudigInformatieObjectRestService.listInformatieobjecttypesForZaak(
                zaak.uuid
            )

            then("the information object types are returned") {
                returnedRestInformatieobjecttypes.size shouldBe 2
                with(returnedRestInformatieobjecttypes) {
                    with(this[0]) {
                        uuid shouldBe informatieObjectTypeUUID1
                        omschrijving shouldBe "fakeOmschrijving1"
                        vertrouwelijkheidaanduiding shouldBe RestVertrouwelijkheidaanduiding.OPENBAAR
                        isConcept shouldBe true
                    }
                    with(this[1]) {
                        uuid shouldBe informatieObjectTypeUUID2
                        omschrijving shouldBe "fakeOmschrijving2"
                        vertrouwelijkheidaanduiding shouldBe RestVertrouwelijkheidaanduiding.BEPERKT_OPENBAAR
                        isConcept shouldBe false
                    }
                }
            }
        }
    }

    given(
        """
            Valid REST document verzend gegevens with multiple informatieobjecten each with
            a status 'DEFINITIEF' and a vertrouwelijkheidaanduiding not equal to 'CONFIDENTIEEL', 
            'GEHEIM' or 'ZEER_GEHEIM' and without an ontvangstdatum and with formaat PDF           
        """
    ) {
        val zaakUuid = UUID.randomUUID()
        val zaak = createZaak(uuid = zaakUuid)
        val enkelvoudigInformatieObjectUuids = listOf(UUID.randomUUID(), UUID.randomUUID())
        val restDocumentVerzendGegevens = createRestDocumentVerzendGegevens(
            zaakUuid = zaakUuid,
            informatieobjecten = enkelvoudigInformatieObjectUuids
        )
        val enkelvoudigeInformatieobjecten = listOf(
            createEnkelvoudigInformatieObject(
                status = StatusEnum.DEFINITIEF,
                vertrouwelijkheidaanduiding = nl.info.client.zgw.drc.model.generated.VertrouwelijkheidaanduidingEnum.OPENBAAR,
                ontvangstdatum = null,
                formaat = "application/pdf"
            ),
            createEnkelvoudigInformatieObject(
                status = StatusEnum.DEFINITIEF,
                vertrouwelijkheidaanduiding = nl.info.client.zgw.drc.model.generated.VertrouwelijkheidaanduidingEnum.ZAAKVERTROUWELIJK,
                ontvangstdatum = null,
                formaat = "application/pdf"
            )
        )
        val loggedInUser = createLoggedInUser()

        enkelvoudigInformatieObjectUuids.forEachIndexed { index, informatieObjectUuid ->
            every {
                drcClientService.readEnkelvoudigInformatieobject(informatieObjectUuid)
            } returns enkelvoudigeInformatieobjecten[index]
        }
        every { zrcClientService.readZaak(zaakUuid) } returns zaak
        every { policyService.readZaakRechten(zaak, loggedInUser).canWijzigen } returns true
        every {
            enkelvoudigInformatieObjectUpdateService.verzendEnkelvoudigInformatieObject(any(), any(), any())
        } just Runs
        every { loggedInUserInstance.get() } returns loggedInUser

        `when`("sendDocument is called") {
            enkelvoudigInformatieObjectRestService.sendDocument(restDocumentVerzendGegevens)

            then("all informatieobjecten are sent") {
                verify(exactly = 2) {
                    enkelvoudigInformatieObjectUpdateService.verzendEnkelvoudigInformatieObject(any(), any(), any())
                }
            }
        }
    }

    given("Valid gegevens with an informatieobject that cannot be sent") {
        val zaakUuid = UUID.randomUUID()
        val zaak = createZaak(uuid = zaakUuid)
        val enkelvoudigInformatieObjectUuids = listOf(UUID.randomUUID())
        val restDocumentVerzendGegevens = createRestDocumentVerzendGegevens(
            zaakUuid = zaakUuid,
            informatieobjecten = enkelvoudigInformatieObjectUuids
        )
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()
        val loggedInUser = createLoggedInUser()
        every {
            drcClientService.readEnkelvoudigInformatieobject(enkelvoudigInformatieObjectUuids[0])
        } returns enkelvoudigInformatieObject
        every { zrcClientService.readZaak(zaakUuid) } returns zaak
        every { policyService.readZaakRechten(zaak, loggedInUser).canWijzigen } returns false
        every { loggedInUserInstance.get() } returns loggedInUser

        `when`("sendDocument is called") {
            then("an exception is thrown") {
                shouldThrow<PolicyException> {
                    enkelvoudigInformatieObjectRestService.sendDocument(restDocumentVerzendGegevens)
                }
            }
        }
    }

    given("An existing document and the user has permission to download the document") {
        val uuid = UUID.randomUUID()
        val byteArrayInputStream = ByteArrayInputStream(byteArrayOf(1, 2, 3))
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns emptyList()
        every { policyService.readDocumentRechten(enkelvoudigInformatieObject, null).canDownloaden } returns true
        every { drcClientService.downloadEnkelvoudigInformatieobject(uuid) } returns byteArrayInputStream

        `when`("readFile is called") {
            val response = enkelvoudigInformatieObjectRestService.readFile(uuid)

            then("the document content is streamed to the client") {
                with(response) {
                    status shouldBe 200
                    headers["Content-Disposition"]!!.first() shouldBe
                        """attachment; filename="${enkelvoudigInformatieObject.bestandsnaam}""""
                    writeStreamingOutput(entity) shouldBe byteArrayOf(1, 2, 3)
                }
            }
        }
    }

    given("The user does not have permission to download the document") {
        val uuid = UUID.randomUUID()
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns emptyList()
        every { policyService.readDocumentRechten(enkelvoudigInformatieObject, null).canDownloaden } returns false

        `when`("readFile is called") {
            val exception = shouldThrow<PolicyException> {
                enkelvoudigInformatieObjectRestService.readFile(uuid)
            }

            then("it should throw a PolicyException") {
                exception shouldNotBe null
            }
        }
    }

    given("An enkelvoudig informatieobject linked to a zaak that the user may not download from") {
        val uuid = UUID.randomUUID()
        val zaak = createZaak()
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()
        val zaakInformatieobject = createZaakInformatieobjectForReads(
            informatieobject = enkelvoudigInformatieObject.url,
            zaak = zaak.url
        )

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every {
            zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject)
        } returns listOf(zaakInformatieobject)
        every { zrcClientService.readZaak(zaak.uuid) } returns zaak
        every {
            policyService.readDocumentRechten(enkelvoudigInformatieObject, zaak)
        } returns createDocumentRechtenAllDeny()

        `when`("readFile is called") {
            shouldThrow<PolicyException> {
                enkelvoudigInformatieObjectRestService.readFile(uuid)
            }

            then("the document content is not retrieved") {
                verify(exactly = 0) { drcClientService.downloadEnkelvoudigInformatieobject(any()) }
            }
        }

        `when`("readFileWithVersion is called") {
            shouldThrow<PolicyException> {
                enkelvoudigInformatieObjectRestService.readFileWithVersion(uuid, 1)
            }

            then("the requested version is not retrieved") {
                verify(exactly = 0) { drcClientService.downloadEnkelvoudigInformatieobjectVersie(any(), any()) }
            }
        }

        `when`("preview is called") {
            shouldThrow<PolicyException> {
                enkelvoudigInformatieObjectRestService.preview(uuid, null)
            }

            then("the document content is not retrieved") {
                verify(exactly = 0) { drcClientService.downloadEnkelvoudigInformatieobject(any()) }
            }
        }

        `when`("readFilesAsZip is called") {
            shouldThrow<PolicyException> {
                enkelvoudigInformatieObjectRestService.readFilesAsZip(listOf(uuid.toString()))
            }

            then("no zip stream is produced") {
                verify(exactly = 0) { enkelvoudigInformatieObjectDownloadService.getZipStreamOutput(any()) }
            }
        }
    }

    given("An IOException occurs while retrieving the document content") {
        val uuid = UUID.randomUUID()
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns emptyList()
        every { policyService.readDocumentRechten(enkelvoudigInformatieObject, null).canDownloaden } returns true
        every { drcClientService.downloadEnkelvoudigInformatieobject(uuid) } throws IOException("Failed to retrieve content")

        `when`("the response of readFile is written") {
            val ioException = shouldThrow<IOException> {
                writeStreamingOutput(enkelvoudigInformatieObjectRestService.readFile(uuid).entity)
            }

            then("the failure surfaces while streaming") {
                ioException.message shouldBe "Failed to retrieve content"
            }
        }
    }

    given("An enkelvoudig informatieobject linked to exactly one zaak") {
        val uuid = UUID.randomUUID()
        val zaakUUID = UUID.randomUUID()
        val zaak = createZaak(uuid = zaakUUID)
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()
        val zaakInformatieobject = createZaakInformatieobjectForReads(
            informatieobject = enkelvoudigInformatieObject.url,
            zaak = zaak.url
        )
        val restEnkelvoudigInformatieobject = createRestEnkelvoudigInformatieobject()

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every {
            zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject)
        } returns listOf(zaakInformatieobject)
        every { zrcClientService.readZaak(zaakUUID) } returns zaak
        val documentRechten = createDocumentRechten()
        every {
            policyService.readDocumentRechten(enkelvoudigInformatieObject, zaak)
        } returns documentRechten
        every {
            restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(enkelvoudigInformatieObject, zaak, documentRechten)
        } returns restEnkelvoudigInformatieobject

        `when`("readEnkelvoudigInformatieobject is called") {
            val result = enkelvoudigInformatieObjectRestService.readEnkelvoudigInformatieobject(uuid)

            then("the REST representation is returned with the linked zaak's context") {
                result shouldBe restEnkelvoudigInformatieobject
            }
        }
    }

    given("An enkelvoudig informatieobject not linked to any zaak") {
        val uuid = UUID.randomUUID()
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()
        val restEnkelvoudigInformatieobject = createRestEnkelvoudigInformatieobject()

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every {
            zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject)
        } returns emptyList()
        val documentRechten = createDocumentRechten()
        every {
            policyService.readDocumentRechten(enkelvoudigInformatieObject, null)
        } returns documentRechten
        every {
            restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(enkelvoudigInformatieObject, null, documentRechten)
        } returns restEnkelvoudigInformatieobject

        `when`("readEnkelvoudigInformatieobject is called") {
            val result = enkelvoudigInformatieObjectRestService.readEnkelvoudigInformatieobject(uuid)

            then("the REST representation is returned without zaak context") {
                result shouldBe restEnkelvoudigInformatieobject
            }
        }
    }

    given("An enkelvoudig informatieobject linked to multiple zaken") {
        val uuid = UUID.randomUUID()
        val firstZaakUUID = UUID.randomUUID()
        val secondZaakUUID = UUID.randomUUID()
        val firstZaak = createZaak(uuid = firstZaakUUID)
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()
        val firstZaakInformatieobject = createZaakInformatieobjectForReads(
            informatieobject = enkelvoudigInformatieObject.url,
            zaak = firstZaak.url
        )
        val secondZaakInformatieobject = createZaakInformatieobjectForReads(
            informatieobject = enkelvoudigInformatieObject.url,
            zaak = createZaak(uuid = secondZaakUUID).url
        )
        val restEnkelvoudigInformatieobject = createRestEnkelvoudigInformatieobject()

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every {
            zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject)
        } returns listOf(firstZaakInformatieobject, secondZaakInformatieobject)
        every { zrcClientService.readZaak(firstZaakUUID) } returns firstZaak
        val documentRechten = createDocumentRechten()
        every {
            policyService.readDocumentRechten(enkelvoudigInformatieObject, firstZaak)
        } returns documentRechten
        every {
            restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(enkelvoudigInformatieObject, firstZaak, documentRechten)
        } returns restEnkelvoudigInformatieobject

        `when`("readEnkelvoudigInformatieobject is called") {
            val result = enkelvoudigInformatieObjectRestService.readEnkelvoudigInformatieobject(uuid)

            then("the REST representation is returned using the first linked zaak's context") {
                result shouldBe restEnkelvoudigInformatieobject
            }
        }
    }

    given("An enkelvoudig informatieobject on which the user does not have the lezen right") {
        val uuid = UUID.randomUUID()
        val zaakUUID = UUID.randomUUID()
        val zaak = createZaak(uuid = zaakUUID)
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(uuid = uuid)
        val zaakInformatieobject = createZaakInformatieobjectForReads(
            informatieobject = enkelvoudigInformatieObject.url,
            zaak = zaak.url
        )

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every {
            zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject)
        } returns listOf(zaakInformatieobject)
        every { zrcClientService.readZaak(zaakUUID) } returns zaak
        every {
            policyService.readDocumentRechten(enkelvoudigInformatieObject, zaak)
        } returns createDocumentRechtenAllDeny()

        `when`("readEnkelvoudigInformatieobject is called") {
            shouldThrow<PolicyException> {
                enkelvoudigInformatieObjectRestService.readEnkelvoudigInformatieobject(uuid)
            }

            then("no REST representation of the document is built") {
                verify(exactly = 0) {
                    restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(enkelvoudigInformatieObject, zaak, any())
                }
            }
        }

        `when`("readEnkelvoudigInformatieobjectVersion is called") {
            shouldThrow<PolicyException> {
                enkelvoudigInformatieObjectRestService.readEnkelvoudigInformatieobjectVersion(uuid, 1)
            }

            then("neither the requested version nor its REST representation is fetched") {
                verify(exactly = 0) { drcClientService.readEnkelvoudigInformatieobjectVersie(any(), any()) }
                verify(exactly = 0) {
                    restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(enkelvoudigInformatieObject, zaak, any())
                }
            }
        }
    }

    given("An enkelvoudig informatieobject at current version 1234 and a requested older version 1") {
        val uuid = UUID.randomUUID()
        val currentVersionEnkelvoudigInformatieObject = createEnkelvoudigInformatieObject(uuid = uuid)
        val olderVersionEnkelvoudigInformatieObject = createEnkelvoudigInformatieObject(uuid = uuid)
        val restOlderEnkelvoudigInformatieobject = createRestEnkelvoudigInformatieobject()

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns currentVersionEnkelvoudigInformatieObject
        every {
            drcClientService.readEnkelvoudigInformatieobjectVersie(uuid, 1)
        } returns olderVersionEnkelvoudigInformatieObject
        every {
            zrcClientService.listZaakinformatieobjecten(currentVersionEnkelvoudigInformatieObject)
        } returns emptyList()
        every {
            policyService.readDocumentRechten(currentVersionEnkelvoudigInformatieObject, null)
        } returns createDocumentRechten()
        every {
            restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(olderVersionEnkelvoudigInformatieObject, null)
        } returns restOlderEnkelvoudigInformatieobject

        `when`("readEnkelvoudigInformatieobjectVersion is called with an older version") {
            val result = enkelvoudigInformatieObjectRestService.readEnkelvoudigInformatieobjectVersion(uuid, 1)

            then("the older version is fetched and returned") {
                result shouldBe restOlderEnkelvoudigInformatieobject
                verify(exactly = 1) { drcClientService.readEnkelvoudigInformatieobjectVersie(uuid, 1) }
            }
        }
    }

    given("An enkelvoudig informatieobject at current version 1234 and a requested version 1234") {
        val uuid = UUID.randomUUID()
        val currentVersionEnkelvoudigInformatieObject = createEnkelvoudigInformatieObject(uuid = uuid)
        val restEnkelvoudigInformatieobject = createRestEnkelvoudigInformatieobject()

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns currentVersionEnkelvoudigInformatieObject
        every {
            zrcClientService.listZaakinformatieobjecten(currentVersionEnkelvoudigInformatieObject)
        } returns emptyList()
        val documentRechten = createDocumentRechten()
        every {
            policyService.readDocumentRechten(currentVersionEnkelvoudigInformatieObject, null)
        } returns documentRechten
        every {
            restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(
                currentVersionEnkelvoudigInformatieObject,
                null,
                documentRechten
            )
        } returns restEnkelvoudigInformatieobject

        `when`("readEnkelvoudigInformatieobjectVersion is called with the current version") {
            val result = enkelvoudigInformatieObjectRestService.readEnkelvoudigInformatieobjectVersion(uuid, 1234)

            then("the current version is returned directly without fetching an older version") {
                result shouldBe restEnkelvoudigInformatieobject
                verify(exactly = 0) { drcClientService.readEnkelvoudigInformatieobjectVersie(any(), any()) }
            }
        }
    }

    given("A zaak with a DEFINITIEF informatieobject eligible for verzending") {
        val zaakUuid = UUID.randomUUID()
        val zaak = createZaak(uuid = zaakUuid)
        val enkelvoudigInformatieObjectUuid = UUID.randomUUID()
        val enkelvoudigInformatieObjectUri = URI("https://example.com/$enkelvoudigInformatieObjectUuid")
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(
            uuid = enkelvoudigInformatieObjectUuid,
            status = StatusEnum.DEFINITIEF,
            vertrouwelijkheidaanduiding = nl.info.client.zgw.drc.model.generated.VertrouwelijkheidaanduidingEnum.OPENBAAR,
            ontvangstdatum = null,
            formaat = "application/pdf"
        )
        val zaakInformatieobjectList = listOf(
            createZaakInformatieobjectForReads(informatieobject = enkelvoudigInformatieObjectUri)
        )
        val restEnkelvoudigInformatieobject = createRestEnkelvoudigInformatieobject()
        val loggedInUser = createLoggedInUser()

        every { zrcClientService.readZaak(zaakUuid) } returns zaak
        every { policyService.readZaakRechten(zaak, loggedInUser) } returns createZaakRechten()
        every { zrcClientService.listZaakinformatieobjecten(zaak) } returns zaakInformatieobjectList
        every {
            drcClientService.readEnkelvoudigInformatieobject(enkelvoudigInformatieObjectUri)
        } returns enkelvoudigInformatieObject
        every {
            restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(enkelvoudigInformatieObject, zaak)
        } returns restEnkelvoudigInformatieobject
        every { loggedInUserInstance.get() } returns loggedInUser

        `when`("listEnkelvoudigInformatieobjectenVoorVerzenden is called") {
            val result = enkelvoudigInformatieObjectRestService.listEnkelvoudigInformatieobjectenVoorVerzenden(zaakUuid)

            then("the eligible informatieobjecten are returned") {
                result shouldBe listOf(restEnkelvoudigInformatieobject)
            }
        }
    }

    given("A zaaktype with informatieobjecttypen") {
        val zaakTypeUuid = UUID.randomUUID()
        val informatieobjecttypeUri = URI("https://example.com/informatieobjecttype/${UUID.randomUUID()}")
        val zaakType = createZaakType(informatieObjectTypen = listOf(informatieobjecttypeUri))
        val restInformatieobjecttype = createRestInformatieobjecttype()

        every { ztcClientService.readZaaktype(zaakTypeUuid) } returns zaakType
        every {
            restInformatieobjecttypeConverter.convertFromUris(listOf(informatieobjecttypeUri))
        } returns listOf(restInformatieobjecttype)

        `when`("listInformatieobjecttypes is called") {
            val result = enkelvoudigInformatieObjectRestService.listInformatieobjecttypes(zaakTypeUuid)

            then("the informatieobjecttypen are returned") {
                result shouldBe listOf(restInformatieobjecttype)
            }
        }
    }

    given("A zaak informatieobject UUID linking to an enkelvoudig informatieobject") {
        val zaakInformatieobjectUUID = UUID.randomUUID()
        val enkelvoudigInformatieObjectUuid = UUID.randomUUID()
        val enkelvoudigInformatieObjectUri = URI("https://example.com/$enkelvoudigInformatieObjectUuid")
        val zaakInformatieobject =
            createZaakInformatieobjectForReads(informatieobject = enkelvoudigInformatieObjectUri)
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()
        val restEnkelvoudigInformatieobject = createRestEnkelvoudigInformatieobject()

        every { zrcClientService.readZaakinformatieobject(zaakInformatieobjectUUID) } returns zaakInformatieobject
        every {
            drcClientService.readEnkelvoudigInformatieobject(enkelvoudigInformatieObjectUri)
        } returns enkelvoudigInformatieObject
        every {
            restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(enkelvoudigInformatieObject)
        } returns restEnkelvoudigInformatieobject

        `when`("readEnkelvoudigInformatieobjectByZaakInformatieobjectUUID is called") {
            val result = enkelvoudigInformatieObjectRestService.readEnkelvoudigInformatieobjectByZaakInformatieobjectUUID(
                zaakInformatieobjectUUID
            )

            then("the enkelvoudig informatieobject is returned") {
                result shouldBe restEnkelvoudigInformatieobject
            }
        }
    }

    given("An enkelvoudig informatieobject linked to a zaak, and the user has permission to delete it") {
        val uuid = UUID.randomUUID()
        val zaakUuid = UUID.randomUUID()
        val zaak = createZaak(uuid = zaakUuid)
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()
        val reden = "fakeReden"

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every { zrcClientService.readZaak(zaakUuid) } returns zaak
        every { policyService.readDocumentRechten(enkelvoudigInformatieObject, zaak) } returns createDocumentRechten()
        every {
            zgwApiService.removeEnkelvoudigInformatieObjectFromZaak(enkelvoudigInformatieObject, zaakUuid, reden)
        } just Runs

        `when`("deleteEnkelvoudigInformatieObject is called with a zaak UUID") {
            enkelvoudigInformatieObjectRestService.deleteEnkelvoudigInformatieObject(
                uuid,
                RestDocumentVerwijderenGegevens(zaakUuid = zaakUuid, reden = reden)
            )

            then("the informatieobject is removed from the zaak via the API") {
                verify(exactly = 1) {
                    zgwApiService.removeEnkelvoudigInformatieObjectFromZaak(
                        enkelvoudigInformatieObject,
                        zaakUuid,
                        reden
                    )
                }
            }
        }
    }

    given("An enkelvoudig informatieobject not linked to a zaak, and the user has permission to delete it") {
        val enkelvoudigInformatieobjectUUID = UUID.randomUUID()
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(
            uuid = enkelvoudigInformatieobjectUUID
        )

        every {
            drcClientService.readEnkelvoudigInformatieobject(enkelvoudigInformatieobjectUUID)
        } returns enkelvoudigInformatieObject
        every { policyService.readDocumentRechten(enkelvoudigInformatieObject, null) } returns createDocumentRechten()
        every { detachedDocumentService.deleteIfExists(enkelvoudigInformatieobjectUUID) } just Runs
        every { inboxDocumentService.deleteIfExists(enkelvoudigInformatieobjectUUID) } just Runs
        every {
            drcClientService.deleteEnkelvoudigInformatieobject(enkelvoudigInformatieobjectUUID)
        } just Runs

        `when`("deleteEnkelvoudigInformatieObject is called without a zaak UUID") {
            enkelvoudigInformatieObjectRestService.deleteEnkelvoudigInformatieObject(
                enkelvoudigInformatieobjectUUID,
                RestDocumentVerwijderenGegevens(zaakUuid = null, reden = null)
            )

            then("the related ontkoppeld document is deleted if it exists") {
                verify(exactly = 1) { detachedDocumentService.deleteIfExists(enkelvoudigInformatieobjectUUID) }
            }

            and("the related inbox document is deleted if it exists") {
                verify(exactly = 1) { inboxDocumentService.deleteIfExists(enkelvoudigInformatieobjectUUID) }
            }

            and("the enkelvoudig informatieobject is deleted") {
                verify(exactly = 1) {
                    drcClientService.deleteEnkelvoudigInformatieobject(enkelvoudigInformatieobjectUUID)
                }
            }
        }
    }

    given("An enkelvoudig informatieobject that the user can download, with a specific version") {
        val uuid = UUID.randomUUID()
        val version = 2
        val byteArrayInputStream = ByteArrayInputStream(byteArrayOf(1, 2, 3))
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(
            bestandsnaam = "fakeCurrentVersionFileName",
            bestandsomvang = 9999
        )
        val requestedVersion = createEnkelvoudigInformatieObject(
            bestandsnaam = "fakeRequestedVersionFileName",
            bestandsomvang = 3
        )

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every { drcClientService.readEnkelvoudigInformatieobjectVersie(uuid, version) } returns requestedVersion
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns emptyList()
        every { policyService.readDocumentRechten(enkelvoudigInformatieObject, null).canDownloaden } returns true
        every { drcClientService.downloadEnkelvoudigInformatieobjectVersie(uuid, version) } returns byteArrayInputStream

        `when`("readFileWithVersion is called") {
            val response = enkelvoudigInformatieObjectRestService.readFileWithVersion(uuid, version)

            then("the specific version is streamed to the client") {
                response.status shouldBe 200
                writeStreamingOutput(response.entity) shouldBe byteArrayOf(1, 2, 3)
            }

            and("the response is described by that version and not by the current one") {
                response.headers["Content-Disposition"]!!.first() shouldBe
                    """attachment; filename="fakeRequestedVersionFileName""""
                response.headers[HttpHeaders.CONTENT_LENGTH]!!.first() shouldBe 3
            }
        }
    }

    given("An enkelvoudig informatieobject that the user can preview with a specific version") {
        val uuid = UUID.randomUUID()
        val version = 3
        val byteArrayInputStream = ByteArrayInputStream(byteArrayOf(1, 2, 3))
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(
            bestandsnaam = "fakeCurrentVersionFileName",
            bestandsomvang = 9999
        )
        val requestedVersion = createEnkelvoudigInformatieObject(
            bestandsnaam = "fakeRequestedVersionFileName",
            formaat = "fakeRequestedVersionFormaat",
            bestandsomvang = 3
        )

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every { drcClientService.readEnkelvoudigInformatieobjectVersie(uuid, version) } returns requestedVersion
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns emptyList()
        every { policyService.readDocumentRechten(enkelvoudigInformatieObject, null) } returns createDocumentRechten()
        every { drcClientService.downloadEnkelvoudigInformatieobjectVersie(uuid, version) } returns byteArrayInputStream

        `when`("preview is called with a version") {
            val response = enkelvoudigInformatieObjectRestService.preview(uuid, version)

            then("the specific version is streamed inline") {
                response.status shouldBe 200
                writeStreamingOutput(response.entity) shouldBe byteArrayOf(1, 2, 3)
                verify(exactly = 1) { drcClientService.downloadEnkelvoudigInformatieobjectVersie(uuid, version) }
            }

            and("the response is described by that version and not by the current one") {
                response.headers["Content-Disposition"]!!.first() shouldBe
                    """inline; filename="fakeRequestedVersionFileName""""
                response.headers["Content-Type"]!!.first() shouldBe "fakeRequestedVersionFormaat"
                response.headers[HttpHeaders.CONTENT_LENGTH]!!.first() shouldBe 3
            }
        }
    }

    given("An enkelvoudig informatieobject that the user can preview without a version") {
        val uuid = UUID.randomUUID()
        val byteArrayInputStream = ByteArrayInputStream(byteArrayOf(1, 2, 3))
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns emptyList()
        every { policyService.readDocumentRechten(enkelvoudigInformatieObject, null) } returns createDocumentRechten()
        every { drcClientService.downloadEnkelvoudigInformatieobject(uuid) } returns byteArrayInputStream

        `when`("preview is called without a version") {
            val response = enkelvoudigInformatieObjectRestService.preview(uuid, null)

            then("the current version is streamed inline") {
                response.status shouldBe 200
                writeStreamingOutput(response.entity) shouldBe byteArrayOf(1, 2, 3)
                verify(exactly = 0) { drcClientService.downloadEnkelvoudigInformatieobjectVersie(any(), any()) }
            }
        }
    }

    given("Multiple enkelvoudig informatieobjecten that the user can download as a zip") {
        val firstEnkelvoudigInformatieObjectUuid = UUID.randomUUID()
        val secondEnkelvoudigInformatieObjectUuid = UUID.randomUUID()
        val firstEnkelvoudigInformatieObject =
            createEnkelvoudigInformatieObject(uuid = firstEnkelvoudigInformatieObjectUuid)
        val secondEnkelvoudigInformatieObject =
            createEnkelvoudigInformatieObject(uuid = secondEnkelvoudigInformatieObjectUuid)
        val streamingOutput = mockk<StreamingOutput>()

        every {
            drcClientService.readEnkelvoudigInformatieobject(firstEnkelvoudigInformatieObjectUuid)
        } returns firstEnkelvoudigInformatieObject
        every {
            drcClientService.readEnkelvoudigInformatieobject(secondEnkelvoudigInformatieObjectUuid)
        } returns secondEnkelvoudigInformatieObject
        every { zrcClientService.listZaakinformatieobjecten(firstEnkelvoudigInformatieObject) } returns emptyList()
        every { zrcClientService.listZaakinformatieobjecten(secondEnkelvoudigInformatieObject) } returns emptyList()
        every { policyService.readDocumentRechten(firstEnkelvoudigInformatieObject, null) } returns createDocumentRechten()
        every { policyService.readDocumentRechten(secondEnkelvoudigInformatieObject, null) } returns createDocumentRechten()
        every {
            enkelvoudigInformatieObjectDownloadService.getZipStreamOutput(
                listOf(firstEnkelvoudigInformatieObject, secondEnkelvoudigInformatieObject)
            )
        } returns streamingOutput

        `when`("readFilesAsZip is called") {
            val response = enkelvoudigInformatieObjectRestService.readFilesAsZip(
                listOf(
                    firstEnkelvoudigInformatieObjectUuid.toString(),
                    secondEnkelvoudigInformatieObjectUuid.toString()
                )
            )

            then("a zip response is returned") {
                response.status shouldBe 200
                response.entity shouldBe streamingOutput
            }
        }
    }

    given("An unlocked enkelvoudig informatieobject and the user has permission to lock it") {
        val uuid = UUID.randomUUID()
        val zaakUUID = UUID.randomUUID()
        val zaak = createZaak(uuid = zaakUUID)
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(locked = false)
        val loggedInUser = createLoggedInUser()

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every { zrcClientService.readZaak(zaakUUID) } returns zaak
        every {
            policyService.readDocumentRechten(enkelvoudigInformatieObject, zaak)
        } returns createDocumentRechten(vergrendelen = true)
        every { loggedInUserInstance.get() } returns loggedInUser
        every { enkelvoudigInformatieObjectLockService.createLock(uuid, loggedInUser.username) } returns mockk()
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("lockDocument is called") {
            val response = enkelvoudigInformatieObjectRestService.lockDocument(uuid, zaakUUID)

            then("the document is locked and a 200 response is returned") {
                response.status shouldBe 200
                verify(exactly = 1) { enkelvoudigInformatieObjectLockService.createLock(uuid, loggedInUser.username) }
            }
        }
    }

    given("A locked enkelvoudig informatieobject and the user has permission to unlock it") {
        val uuid = UUID.randomUUID()
        val zaakUUID = UUID.randomUUID()
        val zaak = createZaak(uuid = zaakUUID)
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(locked = true)

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every { zrcClientService.readZaak(zaakUUID) } returns zaak
        every {
            policyService.readDocumentRechten(enkelvoudigInformatieObject, zaak)
        } returns createDocumentRechten(ontgrendelen = true)
        every { enkelvoudigInformatieObjectLockService.deleteLock(uuid) } returns Unit
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("unlockDocument is called") {
            val response = enkelvoudigInformatieObjectRestService.unlockDocument(uuid, zaakUUID)

            then("the document is unlocked and a 200 response is returned") {
                response.status shouldBe 200
                verify(exactly = 1) { enkelvoudigInformatieObjectLockService.deleteLock(uuid) }
            }
        }
    }

    given("An enkelvoudig informatieobject that the user can view its history") {
        val uuid = UUID.randomUUID()
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()
        val historyLines = emptyList<HistoryLine>()

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns emptyList()
        every { policyService.readDocumentRechten(enkelvoudigInformatieObject, null) } returns createDocumentRechten()
        every { drcClientService.listAuditTrail(uuid) } returns emptyList()
        every { zaakHistoryLineConverter.convert(any()) } returns historyLines

        `when`("listInformatieobjectHistory is called") {
            val result = enkelvoudigInformatieObjectRestService.listInformatieobjectHistory(uuid)

            then("the audit trail is converted and returned") {
                result shouldBe historyLines
                verify(exactly = 1) { drcClientService.listAuditTrail(uuid) }
            }
        }
    }

    given("An enkelvoudig informatieobject linked to a zaak") {
        val informatieobjectUuid = UUID.randomUUID()
        val zaak = createZaak(identificatie = "ZAAK-2024-999")
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()
        val zaakInformatieobject = createZaakInformatieobjectForReads(zaak = zaak.url)

        every { drcClientService.readEnkelvoudigInformatieobject(informatieobjectUuid) } returns enkelvoudigInformatieObject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns listOf(zaakInformatieobject)
        every { zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { zrcClientService.readZaak(zaak.url) } returns zaak
        every { policyService.readDocumentRechten(enkelvoudigInformatieObject, zaak) } returns createDocumentRechten()

        `when`("listZaakIdentificatiesForInformatieobject is called") {
            val result = enkelvoudigInformatieObjectRestService.listZaakIdentificatiesForInformatieobject(
                informatieobjectUuid
            )

            then("the zaak identificaties are returned") {
                result shouldBe listOf("ZAAK-2024-999")
            }
        }
    }

    given("A document in ontkoppelde-documenten and the user has permission to move it") {
        val documentUUID = UUID.randomUUID()
        val nieuweZaakID = "ZAAK-TARGET-001"
        val informatieobject = createEnkelvoudigInformatieObject()
        val targetZaak = createZaak(identificatie = nieuweZaakID)
        val ontkoppeldDoc = mockk<DetachedDocument>()
        val loggedInUser = createLoggedInUser()

        every { drcClientService.readEnkelvoudigInformatieobject(documentUUID) } returns informatieobject
        every { zrcClientService.readZaakByID(nieuweZaakID) } returns targetZaak
        every {
            policyService.readDocumentRechten(informatieobject, targetZaak)
        } returns createDocumentRechten(verplaatsen = true)
        every { loggedInUserInstance.get() } returns loggedInUser
        every {
            policyService.readZaakRechten(targetZaak, loggedInUser)
        } returns createZaakRechten(wijzigen = true)
        every { detachedDocumentService.read(documentUUID) } returns ontkoppeldDoc
        val expectedToelichting = "Verplaatst: ${RestDocumentVerplaatsGegevens.ONTKOPPELDE_DOCUMENTEN} -> $nieuweZaakID"
        every { zrcClientService.koppelInformatieobject(informatieobject, targetZaak, expectedToelichting) } just Runs
        every { detachedDocumentService.deleteIfExists(documentUUID) } just Runs

        `when`("verplaatsEnkelvoudigInformatieobject is called with bron ontkoppelde-documenten") {
            enkelvoudigInformatieObjectRestService.verplaatsEnkelvoudigInformatieobject(
                RestDocumentVerplaatsGegevens(
                    documentUUID = documentUUID,
                    bron = RestDocumentVerplaatsGegevens.ONTKOPPELDE_DOCUMENTEN,
                    nieuweZaakID = nieuweZaakID
                )
            )

            then("the document is linked to the target zaak and removed from ontkoppelde-documenten") {
                verify(exactly = 1) {
                    zrcClientService.koppelInformatieobject(informatieobject, targetZaak, expectedToelichting)
                }
                verify(exactly = 1) { detachedDocumentService.deleteIfExists(documentUUID) }
            }
        }
    }

    given("The detached document service throws an exception when retrieving a detached document") {
        val documentUUID = UUID.randomUUID()
        val nieuweZaakID = "ZAAK-TARGET-001"
        val informatieobject = createEnkelvoudigInformatieObject()
        val targetZaak = createZaak(identificatie = nieuweZaakID)
        val loggedInUser = createLoggedInUser()

        every { drcClientService.readEnkelvoudigInformatieobject(documentUUID) } returns informatieobject
        every { zrcClientService.readZaakByID(nieuweZaakID) } returns targetZaak
        every {
            policyService.readDocumentRechten(informatieobject, targetZaak)
        } returns createDocumentRechten(verplaatsen = true)
        every { loggedInUserInstance.get() } returns loggedInUser
        every {
            policyService.readZaakRechten(targetZaak, loggedInUser)
        } returns createZaakRechten(wijzigen = true)
        val detachedDocumentNotFoundException = DetachedDocumentNotFoundException("fakeExceptionMessage")
        every { detachedDocumentService.read(documentUUID) } throws
            detachedDocumentNotFoundException
        val expectedToelichting = "Verplaatst: ${RestDocumentVerplaatsGegevens.ONTKOPPELDE_DOCUMENTEN} -> $nieuweZaakID"

        `when`("verplaatsEnkelvoudigInformatieobject is called for the detached document") {
            val passedOnDetachedDocumentNotFoundException = shouldThrow<DetachedDocumentNotFoundException> {
                enkelvoudigInformatieObjectRestService.verplaatsEnkelvoudigInformatieobject(
                    RestDocumentVerplaatsGegevens(
                        documentUUID = documentUUID,
                        bron = RestDocumentVerplaatsGegevens.ONTKOPPELDE_DOCUMENTEN,
                        nieuweZaakID = nieuweZaakID
                    )
                )
            }

            then("the exception should be passed on") {
                passedOnDetachedDocumentNotFoundException shouldBe detachedDocumentNotFoundException
            }

            and("the document should not be moved") {
                verify(exactly = 0) {
                    zrcClientService.koppelInformatieobject(informatieobject, targetZaak, expectedToelichting)
                    detachedDocumentService.deleteIfExists(any<UUID>())
                }
            }
        }
    }

    given("A document in inbox-documenten and the user has permission to move it") {
        val documentUUID = UUID.randomUUID()
        val nieuweZaakID = "ZAAK-TARGET-002"
        val informatieobject = createEnkelvoudigInformatieObject()
        val targetZaak = createZaak(identificatie = nieuweZaakID)
        val inboxDoc = mockk<InboxDocument>()
        val loggedInUser = createLoggedInUser()

        every { drcClientService.readEnkelvoudigInformatieobject(documentUUID) } returns informatieobject
        every { zrcClientService.readZaakByID(nieuweZaakID) } returns targetZaak
        every {
            policyService.readDocumentRechten(informatieobject, targetZaak)
        } returns createDocumentRechten(verplaatsen = true)
        every { loggedInUserInstance.get() } returns loggedInUser
        every {
            policyService.readZaakRechten(targetZaak, loggedInUser)
        } returns createZaakRechten(wijzigen = true)
        every { inboxDoc.id } returns 99L
        every { inboxDocumentService.read(documentUUID) } returns inboxDoc
        val expectedToelichting = "Verplaatst: ${RestDocumentVerplaatsGegevens.INBOX_DOCUMENTEN} -> $nieuweZaakID"
        every { zrcClientService.koppelInformatieobject(informatieobject, targetZaak, expectedToelichting) } just Runs
        every { inboxDocumentService.deleteIfExists(99L) } just Runs

        `when`("verplaatsEnkelvoudigInformatieobject is called with bron inbox-documenten") {
            enkelvoudigInformatieObjectRestService.verplaatsEnkelvoudigInformatieobject(
                RestDocumentVerplaatsGegevens(
                    documentUUID = documentUUID,
                    bron = RestDocumentVerplaatsGegevens.INBOX_DOCUMENTEN,
                    nieuweZaakID = nieuweZaakID
                )
            )

            then("the document is linked to the target zaak and removed from inbox-documenten") {
                verify(exactly = 1) {
                    zrcClientService.koppelInformatieobject(informatieobject, targetZaak, expectedToelichting)
                }
                verify(exactly = 1) { inboxDocumentService.deleteIfExists(99L) }
            }
        }
    }

    given("A document linked to a source zaak and the user has permission to move it to another zaak") {
        val documentUUID = UUID.randomUUID()
        val sourceZaakID = "fakeSourceZaakID"
        val targetZaakID = "fakeTargetZaakID"
        val informatieobject = createEnkelvoudigInformatieObject()
        val sourceZaak = createZaak(identificatie = sourceZaakID)
        val targetZaak = createZaak(identificatie = targetZaakID)
        val loggedInUser = createLoggedInUser()

        every { drcClientService.readEnkelvoudigInformatieobject(documentUUID) } returns informatieobject
        every { zrcClientService.readZaakByID(targetZaakID) } returns targetZaak
        every {
            policyService.readDocumentRechten(informatieobject, targetZaak)
        } returns createDocumentRechten(verplaatsen = true)
        every { loggedInUserInstance.get() } returns loggedInUser
        every {
            policyService.readZaakRechten(targetZaak, loggedInUser)
        } returns createZaakRechten(wijzigen = true)
        every { zrcClientService.readZaakByID(sourceZaakID) } returns sourceZaak
        every { zrcClientService.verplaatsInformatieobject(informatieobject, sourceZaak, targetZaak) } just Runs

        `when`("verplaatsEnkelvoudigInformatieobject is called with bron being a zaak ID") {
            enkelvoudigInformatieObjectRestService.verplaatsEnkelvoudigInformatieobject(
                RestDocumentVerplaatsGegevens(
                    documentUUID = documentUUID,
                    bron = sourceZaakID,
                    nieuweZaakID = targetZaakID
                )
            )

            then("the document is moved from the source zaak to the target zaak") {
                verify(exactly = 1) {
                    zrcClientService.verplaatsInformatieobject(informatieobject, sourceZaak, targetZaak)
                }
            }
        }
    }

    given("An enkelvoudig informatieobject linked to a zaak where the user has read access") {
        val uuid = UUID.randomUUID()
        val zaakTypeUri = URI("https://example.com/zaaktype/${UUID.randomUUID()}")
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()
        val startDate = LocalDate.of(2024, 1, 1)
        val plannedEndDate = LocalDate.of(2024, 12, 31)
        val zaak = createZaak(
            zaaktypeUri = zaakTypeUri,
            startDate = startDate,
            einddatumGepland = plannedEndDate,
            identificatie = "faakZaakID"
        )
        val zaakInformatieobject = createZaakInformatieobjectForReads(zaak = zaak.url)
        val zaakType = createZaakType()
        val loggedInUser = createLoggedInUser()

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns listOf(zaakInformatieobject)
        every { zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { zrcClientService.readZaak(zaak.url) } returns zaak
        every { policyService.readDocumentRechten(enkelvoudigInformatieObject, zaak) } returns createDocumentRechten()
        every { ztcClientService.readZaaktype(zaakTypeUri) } returns zaakType
        every { loggedInUserInstance.get() } returns loggedInUser
        every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns emptyList()
        every {
            policyService.readZaakRechten(
                zaak = zaak,
                zaaktype = zaakType,
                loggedInUser = loggedInUser,
                zaakAutorisatieGegevens = any()
            )
        } returns createZaakRechten(lezen = true)

        `when`("listZaakInformatieobjecten is called") {
            val restZaakInformatieobjects = enkelvoudigInformatieObjectRestService.listZaakInformatieobjecten(uuid)

            then("the result contains enriched zaak data because the user can read the zaak") {
                restZaakInformatieobjects shouldHaveSize 1
                with(restZaakInformatieobjects.first()) {
                    zaakIdentificatie shouldBe "faakZaakID"
                    zaakStartDatum shouldBe startDate
                    zaakEinddatumGepland shouldBe plannedEndDate
                    zaaktypeOmschrijving shouldBe zaakType.getOmschrijving()
                    zaakRechten.canLezen shouldBe true
                    zaakStatus shouldBe null // createZaak() has no status by default
                }
            }
        }
    }

    given("An enkelvoudig informatieobject linked to a zaak where the user does not have read access") {
        val uuid = UUID.randomUUID()
        val zaakTypeUri = URI("https://example.com/zaaktype/${UUID.randomUUID()}")
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()
        val zaak = createZaak(
            zaaktypeUri = zaakTypeUri,
            startDate = LocalDate.of(2024, 6, 1),
            identificatie = "ZAAK-2024-NOACCESS"
        )
        val zaakInformatieobject = createZaakInformatieobjectForReads(zaak = zaak.url)
        val zaakType = createZaakType()
        val loggedInUser = createLoggedInUser()

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns listOf(zaakInformatieobject)
        every { zrcClientService.readZaak(zaak.uuid) } returns zaak
        every { zrcClientService.readZaak(zaak.url) } returns zaak
        every { policyService.readDocumentRechten(enkelvoudigInformatieObject, zaak) } returns createDocumentRechten()
        every { ztcClientService.readZaaktype(zaakTypeUri) } returns zaakType
        every { loggedInUserInstance.get() } returns loggedInUser
        every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns emptyList()
        every {
            policyService.readZaakRechten(
                zaak = zaak,
                zaaktype = zaakType,
                loggedInUser = loggedInUser,
                zaakAutorisatieGegevens = any()
            )
        } returns createZaakRechtenAllDeny()

        `when`("listZaakInformatieobjecten is called") {
            val restZaakInformatieobjects = enkelvoudigInformatieObjectRestService.listZaakInformatieobjecten(uuid)

            then("sensitive zaak fields are null because the user cannot read the zaak") {
                restZaakInformatieobjects shouldHaveSize 1
                with(restZaakInformatieobjects.first()) {
                    zaakIdentificatie shouldBe "ZAAK-2024-NOACCESS"
                    zaakStartDatum shouldBe null
                    zaakEinddatumGepland shouldBe null
                    zaaktypeOmschrijving shouldBe null
                    zaakRechten.canLezen shouldBe false
                    zaakStatus shouldBe null
                }
            }
        }
    }

    given("An unsigned enkelvoudig informatieobject and the user has permission to sign it") {
        val uuid = UUID.randomUUID()
        val zaakUUID = UUID.randomUUID()
        val zaak = createZaak(uuid = zaakUUID)
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every { zrcClientService.readZaak(zaakUUID) } returns zaak
        every {
            policyService.readDocumentRechten(enkelvoudigInformatieObject, zaak)
        } returns createDocumentRechten(ondertekenen = true)
        every { enkelvoudigInformatieObjectUpdateService.ondertekenEnkelvoudigInformatieObject(uuid) } just Runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("ondertekenInformatieObject is called") {
            val response = enkelvoudigInformatieObjectRestService.ondertekenInformatieObject(uuid, zaakUUID)

            then("the document is signed and a 200 response is returned") {
                response.status shouldBe 200
                verify(exactly = 1) {
                    enkelvoudigInformatieObjectUpdateService.ondertekenEnkelvoudigInformatieObject(uuid)
                }
            }
        }
    }

    given("A zaak with one currently valid and one expired informatieobjecttype") {
        val zaakUUID = UUID.randomUUID()
        val zaakTypeUri = URI("https://example.com/zaaktype/${UUID.randomUUID()}")
        val validTypeUri = URI("https://example.com/informatieobjecttype/${UUID.randomUUID()}")
        val invalidTypeUri = URI("https://example.com/informatieobjecttype/${UUID.randomUUID()}")
        val zaak = createZaak(zaaktypeUri = zaakTypeUri)
        val zaakType = createZaakType(informatieObjectTypen = listOf(validTypeUri, invalidTypeUri))
        val validType = createInformatieObjectType(uri = validTypeUri, omschrijving = "validType")
        val invalidType = createInformatieObjectType(uri = invalidTypeUri, omschrijving = "invalidType")
            .apply { this.eindeGeldigheid = ZacTime.today().minusDays(1) }

        every { zrcClientService.readZaak(zaakUUID) } returns zaak
        every { ztcClientService.readZaaktype(zaakTypeUri) } returns zaakType
        every { ztcClientService.readInformatieobjecttype(validTypeUri) } returns validType
        every { ztcClientService.readInformatieobjecttype(invalidTypeUri) } returns invalidType

        `when`("listInformatieobjecttypesForZaak is called") {
            val restInformatieobjecttypes = enkelvoudigInformatieObjectRestService.listInformatieobjecttypesForZaak(
                zaakUUID
            )

            then("only the currently valid informatieobjecttype is returned") {
                restInformatieobjecttypes shouldHaveSize 1
                restInformatieobjecttypes.first().omschrijving shouldBe "validType"
            }
        }
    }

    given("A zaak with no informatieobjecttypen") {
        val zaakUUID = UUID.randomUUID()
        val zaakTypeUri = URI("https://example.com/zaaktype/${UUID.randomUUID()}")
        val zaak = createZaak(zaaktypeUri = zaakTypeUri)
        val zaakType = createZaakType(informatieObjectTypen = emptyList())

        every { zrcClientService.readZaak(zaakUUID) } returns zaak
        every { ztcClientService.readZaaktype(zaakTypeUri) } returns zaakType

        `when`("listInformatieobjecttypesForZaak is called") {
            val restInformatieobjecttypes = enkelvoudigInformatieObjectRestService.listInformatieobjecttypesForZaak(
                zaakUUID
            )

            then("an empty list is returned") {
                restInformatieobjecttypes shouldBe emptyList()
            }
        }
    }

    given("An enkelvoudig informatieobject returned by readEnkelvoudigInformatieobject with various indicator flags") {
        data class TestCase(
            val gelockedDoor: RestUser? = null,
            val ondertekening: RestOndertekening? = null,
            val hasGebruiksrecht: Boolean = false,
            val isBesluitDocument: Boolean = false,
            val verzenddatum: LocalDate? = null,
            val expectedIndicaties: Set<DocumentIndicatie>
        )

        val uuid = UUID.randomUUID()
        val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject()

        every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
        every {
            zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject)
        } returns emptyList()
        val documentRechten = createDocumentRechten()
        every {
            policyService.readDocumentRechten(enkelvoudigInformatieObject, null)
        } returns documentRechten

        withData(
            nameFn = { "expected indicaties: ${it.expectedIndicaties}" },
            listOf(
                TestCase(
                    expectedIndicaties = emptySet()
                ),
                TestCase(
                    gelockedDoor = RestUser(username = "fakeId", naam = "fakeName"),
                    expectedIndicaties = setOf(DocumentIndicatie.VERGRENDELD)
                ),
                TestCase(
                    ondertekening = RestOndertekening(soort = RestOndertekeningSoort.DIGITAAL, datum = LocalDate.of(2026, 1, 1)),
                    expectedIndicaties = setOf(DocumentIndicatie.ONDERTEKEND)
                ),
                TestCase(
                    hasGebruiksrecht = true,
                    expectedIndicaties = setOf(DocumentIndicatie.GEBRUIKSRECHT)
                ),
                TestCase(
                    isBesluitDocument = true,
                    expectedIndicaties = setOf(DocumentIndicatie.BESLUIT)
                ),
                TestCase(
                    verzenddatum = LocalDate.of(2026, 1, 1),
                    expectedIndicaties = setOf(DocumentIndicatie.VERZONDEN)
                ),
                TestCase(
                    gelockedDoor = RestUser(username = "fakeId", naam = "fakeName"),
                    ondertekening = RestOndertekening(soort = RestOndertekeningSoort.DIGITAAL, datum = LocalDate.of(2026, 1, 1)),
                    hasGebruiksrecht = true,
                    isBesluitDocument = true,
                    verzenddatum = LocalDate.of(2026, 1, 1),
                    expectedIndicaties = setOf(
                        DocumentIndicatie.VERGRENDELD,
                        DocumentIndicatie.ONDERTEKEND,
                        DocumentIndicatie.GEBRUIKSRECHT,
                        DocumentIndicatie.BESLUIT,
                        DocumentIndicatie.VERZONDEN
                    )
                )
            )
        ) { testCase ->
            // Each test case re-stubs the converter with a real RestEnkelvoudigInformatieobject
            // built from the fixture, so getIndicaties() executes against real field values.
            val restEnkelvoudigInformatieobject = createRestEnkelvoudigInformatieobject(
                gelockedDoor = testCase.gelockedDoor,
                ondertekening = testCase.ondertekening,
                hasGebruiksrecht = testCase.hasGebruiksrecht,
                isBesluitDocument = testCase.isBesluitDocument,
                verzenddatum = testCase.verzenddatum
            )
            every {
                restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(enkelvoudigInformatieObject, null, documentRechten)
            } returns restEnkelvoudigInformatieobject

            `when`("readEnkelvoudigInformatieobject is called") {
                val enkelvoudigInformatieobject = enkelvoudigInformatieObjectRestService.readEnkelvoudigInformatieobject(
                    uuid
                )

                then("getIndicaties() reflects the document's indicator flags") {
                    enkelvoudigInformatieobject.getIndicaties().toSet() shouldBe testCase.expectedIndicaties
                }
            }
        }
    }
})

private fun writeStreamingOutput(entity: Any?) =
    ByteArrayOutputStream().also { (entity as StreamingOutput).write(it) }.toByteArray()
