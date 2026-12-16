/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.document.detacheddocument

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.Runs
import io.mockk.checkUnnecessaryStub
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import jakarta.enterprise.inject.Instance
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObject
import nl.info.client.zgw.model.createZaak
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.document.detacheddocument.DetachedDocumentNotFoundException
import nl.info.zac.document.detacheddocument.repository.DetachedDocumentRepository
import nl.info.zac.document.detacheddocument.repository.model.DetachedDocument
import nl.info.zac.document.detacheddocument.repository.model.DetachedDocumentListParameters
import nl.info.zac.document.detacheddocument.repository.model.createDetachedDocument
import nl.info.zac.event.EventingService
import nl.info.zac.time.ZacTime
import java.util.UUID

class DetachedDocumentServiceTest : BehaviorSpec({
    val detachedDocumentRepository = mockk<DetachedDocumentRepository>()
    val loggedInUserInstance = mockk<Instance<LoggedInUser>>()
    val eventingService = mockk<EventingService>(relaxed = true)
    val detachedDocumentService = DetachedDocumentService(
        detachedDocumentRepository = detachedDocumentRepository,
        loggedInUserInstance = loggedInUserInstance,
        eventingService = eventingService
    )

    afterEach {
        checkUnnecessaryStub()
    }

    context("Creating a detached document") {
        given("a valid EnkelvoudigInformatieObject for a given Zaak") {
            val documentUuid = UUID.randomUUID()
            val identificatie = "DOC-456"
            val creatiedatum = ZacTime.today()
            val titel = "Ontkoppeld Document"
            val bestandsnaam = "ontkoppeld.pdf"
            val reden = "Test reden"
            val loggedInUsername = "fakeUsername"
            val zaak = createZaak(identificatie = "ZAAK-789")
            val informatieobject = createEnkelvoudigInformatieObject(uuid = documentUuid).apply {
                setIdentificatie(identificatie)
                setCreatiedatum(creatiedatum)
                setTitel(titel)
                setBestandsnaam(bestandsnaam)
            }
            val detachedDocumentSlot = slot<DetachedDocument>()

            every { loggedInUserInstance.get() } returns mockk<LoggedInUser> {
                every { username } returns loggedInUsername
            }
            every { detachedDocumentRepository.save(capture(detachedDocumentSlot)) } just Runs

            `when`("create is invoked") {
                detachedDocumentService.create(informatieobject, zaak, reden)

                then("a detached document is built from the domain objects and saved via the repository") {
                    verify(exactly = 1) { detachedDocumentRepository.save(detachedDocumentSlot.captured) }
                    with(detachedDocumentSlot.captured) {
                        this.documentUUID shouldBe documentUuid
                        this.documentID shouldBe identificatie
                        this.creatiedatum shouldBe creatiedatum
                        this.titel shouldBe titel
                        this.bestandsnaam shouldBe bestandsnaam
                        this.ontkoppeldDoor shouldBe loggedInUsername
                        this.zaakID shouldBe zaak.identificatie
                        this.reden shouldBe reden
                        this.ontkoppeldOp shouldNotBe null
                    }
                }
            }
        }
    }

    context("Reading a detached document by UUID") {
        given("an existing detached document with a known UUID") {
            val targetUuid = UUID.randomUUID()
            val detachedDocument = createDetachedDocument(uuid = targetUuid)

            every { detachedDocumentRepository.find(targetUuid) } returns detachedDocument

            `when`("read is called with that UUID") {
                val result = detachedDocumentService.read(targetUuid)

                then("the document with that UUID is returned") {
                    result.documentUUID shouldBe targetUuid
                }
            }
        }

        given("no detached document for a certain UUID") {
            val targetUuid = UUID.randomUUID()

            every { detachedDocumentRepository.find(targetUuid) } returns null

            `when`("read is called with that UUID") {
                val detachedDocumentNotFoundException = shouldThrow<DetachedDocumentNotFoundException> {
                    detachedDocumentService.read(targetUuid)
                }

                then("a DetachedDocumentNotFoundException is thrown") {
                    detachedDocumentNotFoundException.message shouldBe
                        "No detached document found for enkelvoudiginformatieobject UUID: '$targetUuid'"
                }
            }
        }
    }

    context("Getting a result set of detached documents") {
        given("empty list parameters") {
            val listParameters = DetachedDocumentListParameters()

            every { detachedDocumentRepository.list(listParameters) } returns emptyList()
            every { detachedDocumentRepository.count(listParameters) } returns 0
            every { detachedDocumentRepository.getOntkoppeldDoor(listParameters) } returns emptyList()

            `when`("getDetachedDocumentResult is called") {
                val result = detachedDocumentService.getDetachedDocumentResult(listParameters)

                then("an empty result set is assembled from repository calls") {
                    result.items shouldBe emptyList()
                    result.count shouldBe 0L
                    result.detachedByFilter shouldBe emptyList()
                }
            }
        }
    }

    context("Finding a detached document by Long ID") {
        given("an existing detached document with a known Long ID") {
            val document = createDetachedDocument()

            every { detachedDocumentRepository.find(document.id!!) } returns document

            `when`("find is called with that ID") {
                val result = detachedDocumentService.find(document.id!!)

                then("the document is returned") {
                    result shouldBe document
                }
            }
        }

        given("no document exists for a given Long ID") {
            val id = 999L
            every { detachedDocumentRepository.find(id) } returns null

            `when`("find is called with that ID") {
                val result = detachedDocumentService.find(id)

                then("null is returned") {
                    result shouldBe null
                }
            }
        }
    }

    context("Deleting a detached document by ID") {
        given("a Long ID") {
            val document = createDetachedDocument()

            every { detachedDocumentRepository.find(document.id!!) } returns document
            every { detachedDocumentRepository.delete(document) } returns Unit

            `when`("delete is called with that ID") {
                detachedDocumentService.deleteIfExists(document.id!!)

                then("deletion is delegated to the repository") {
                    verify { detachedDocumentRepository.delete(document) }
                }
            }
        }
    }

    context("Deleting a detached document by UUID") {
        given("A detached document with a UUID") {
            val targetUuid = UUID.randomUUID()
            val detachedDocument = createDetachedDocument(uuid = targetUuid)

            every { detachedDocumentRepository.find(targetUuid) } returns detachedDocument
            every { detachedDocumentRepository.delete(detachedDocument) } just Runs

            `when`("delete is called with that UUID") {
                detachedDocumentService.deleteIfExists(targetUuid)

                then("deletion is delegated to the repository") {
                    verify { detachedDocumentRepository.delete(detachedDocument) }
                }
            }
        }

        given("A detached document with a UUID") {
            val targetUuid = UUID.randomUUID()
            val detachedDocument = createDetachedDocument(uuid = targetUuid)

            every { detachedDocumentRepository.find(targetUuid) } returns detachedDocument
            every { detachedDocumentRepository.delete(detachedDocument) } just Runs

            `when`(
                "delete is called with that UUID and with the option to also delete the related EnkelvoudigInformatieObject"
            ) {
                detachedDocumentService.deleteIfExists(targetUuid)

                then("deletion is delegated to the repository") {
                    verify { detachedDocumentRepository.delete(detachedDocument) }
                }
            }
        }
    }

    context("Deleting a detached document by UUID twice") {
        given("a detached document that the first deletion removes") {
            clearMocks(detachedDocumentRepository, eventingService)
            val detachedDocumentUuid = UUID.randomUUID()
            val detachedDocument = createDetachedDocument(uuid = detachedDocumentUuid)
            every { detachedDocumentRepository.find(detachedDocumentUuid) } returnsMany listOf(detachedDocument, null)
            every { detachedDocumentRepository.delete(detachedDocument) } just Runs

            `when`("deleteIfExists is called twice with its UUID") {
                detachedDocumentService.deleteIfExists(detachedDocumentUuid)
                detachedDocumentService.deleteIfExists(detachedDocumentUuid)

                then("the second call finds nothing, so that the document is deleted and the screens are told only once") {
                    verify(exactly = 1) {
                        detachedDocumentRepository.delete(detachedDocument)
                        eventingService.sendAfterCommit(any())
                    }
                }
            }
        }
    }

    context("Finding a detached document by UUID") {
        given("a UUID for an existing document") {
            val targetUuid = UUID.randomUUID()
            val document = createDetachedDocument(uuid = targetUuid)

            every { detachedDocumentRepository.find(targetUuid) } returns document

            `when`("find is called with that UUID") {
                val result = detachedDocumentService.find(targetUuid)

                then("the document is returned") {
                    result shouldBe document
                }
            }
        }

        given("a UUID for a non-existent document") {
            val targetUuid = UUID.randomUUID()

            every { detachedDocumentRepository.find(targetUuid) } returns null

            `when`("find is called with that UUID") {
                val result = detachedDocumentService.find(targetUuid)

                then("null is returned") {
                    result shouldBe null
                }
            }
        }
    }
})
