/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.document.inboxdocument

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.Runs
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObject
import nl.info.client.zgw.model.createZaakInformatieobjectForReads
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.zac.document.detacheddocument.repository.DetachedDocumentRepository
import nl.info.zac.document.detacheddocument.repository.model.createDetachedDocument
import nl.info.zac.document.inboxdocument.repository.InboxDocumentRepository
import nl.info.zac.document.inboxdocument.repository.model.InboxDocument
import nl.info.zac.document.inboxdocument.repository.model.InboxDocumentListParameters
import nl.info.zac.document.inboxdocument.repository.model.createInboxDocument
import nl.info.zac.document.inboxdocument.repository.model.createInboxDocumentListParameters
import nl.info.zac.event.EventingService
import nl.info.zac.time.DateRange
import nl.info.zac.time.ZacTime
import nl.info.zac.websocket.event.ScreenEventType
import java.net.URI
import java.util.UUID

class InboxDocumentServiceTest : BehaviorSpec({
    val inboxDocumentRepository = mockk<InboxDocumentRepository>()
    val detachedDocumentRepository = mockk<DetachedDocumentRepository>()
    val drcClientService = mockk<DrcClientService>()
    val zrcClientService = mockk<ZrcClientService>()

    val eventingService = mockk<EventingService>(relaxed = true)

    val inboxDocumentService = InboxDocumentService(
        inboxDocumentRepository,
        detachedDocumentRepository,
        zrcClientService,
        drcClientService,
        eventingService
    )

    afterEach {
        checkUnnecessaryStub()
    }

    context("Creating an inbox document") {
        given("an EnkelvoudigInformatieObject that is not linked to any zaak") {
            val uuid = UUID.randomUUID()
            val identificatie = "DOC-123"
            val creatiedatum = ZacTime.today()
            val titel = "fakeDocument"
            val bestandsnaam = "document.pdf"
            val inboxDocumentSlot = slot<InboxDocument>()

            val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject().apply {
                setIdentificatie(identificatie)
                setCreatiedatum(creatiedatum)
                setTitel(titel)
                setBestandsnaam(bestandsnaam)
            }

            every { inboxDocumentRepository.find(uuid) } returns null
            every { detachedDocumentRepository.find(uuid) } returns null
            every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
            every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns emptyList()
            every { inboxDocumentRepository.saveIfAbsent(capture(inboxDocumentSlot)) } returns true

            `when`("the Inbox Document Service creates a Document from the EnkelvoudigInformatieObject's UUID") {
                val result = inboxDocumentService.create(uuid)

                then("the repository saves the Inbox Document with the correct properties") {
                    verify(exactly = 1) { inboxDocumentRepository.saveIfAbsent(inboxDocumentSlot.captured) }
                    with(inboxDocumentSlot.captured) {
                        this.enkelvoudiginformatieobjectUUID shouldBe uuid
                        this.enkelvoudiginformatieobjectID shouldBe identificatie
                        this.creatiedatum shouldBe creatiedatum
                        this.titel shouldBe titel
                        this.bestandsnaam shouldBe bestandsnaam
                    }
                }
                and("it returns the expected results") {
                    result.shouldNotBeNull()
                    result.enkelvoudiginformatieobjectUUID shouldBe uuid
                    result.enkelvoudiginformatieobjectID shouldBe identificatie
                    result.creatiedatum shouldBe creatiedatum
                    result.titel shouldBe titel
                    result.bestandsnaam shouldBe bestandsnaam
                }
            }
        }

        given("an EnkelvoudigInformatieObject that is already linked to a zaak") {
            val linkedUuid = UUID.randomUUID()
            val linkedEnkelvoudigInformatieObject = createEnkelvoudigInformatieObject().apply {
                setIdentificatie("DOC-456")
                setTitel("fakeLinkedDocument")
            }

            every { inboxDocumentRepository.find(linkedUuid) } returns null
            every { detachedDocumentRepository.find(linkedUuid) } returns null
            every {
                drcClientService.readEnkelvoudigInformatieobject(linkedUuid)
            } returns linkedEnkelvoudigInformatieObject
            every { zrcClientService.listZaakinformatieobjecten(linkedEnkelvoudigInformatieObject) } returns listOf(
                createZaakInformatieobjectForReads()
            )

            `when`("the Inbox Document Service creates a Document from the EnkelvoudigInformatieObject's UUID") {
                val result = inboxDocumentService.create(linkedUuid)

                then("no inbox document is created so that a linked document never ends up in the inbox") {
                    verify(exactly = 0) {
                        inboxDocumentRepository.saveIfAbsent(any())
                    }
                    result shouldBe null
                }
            }
        }
        given("an informatieobject that already has an inbox document") {
            val uuid = UUID.randomUUID()
            every { inboxDocumentRepository.find(uuid) } returns createInboxDocument()

            `when`("the Inbox Document Service creates a Document from the informatieobject's UUID again") {
                val result = inboxDocumentService.create(uuid)

                then("nothing is read or saved and no screen event is sent, so a second 'document created' is harmless") {
                    result shouldBe null
                    verify(exactly = 0) {
                        drcClientService.readEnkelvoudigInformatieobject(any<UUID>())
                        inboxDocumentRepository.saveIfAbsent(any())
                        eventingService.sendAfterCommit(any())
                    }
                }
            }
        }

        given("an informatieobject that was detached from its zaak before its 'created' notification is handled") {
            val uuid = UUID.randomUUID()
            every { inboxDocumentRepository.find(uuid) } returns null
            every { detachedDocumentRepository.find(uuid) } returns createDetachedDocument()

            `when`("the Inbox Document Service creates a Document from the informatieobject's UUID") {
                val result = inboxDocumentService.create(uuid)

                then("no inbox document is created, so that an ontkoppeld document never also appears in the inbox") {
                    result shouldBe null
                    verify(exactly = 0) { inboxDocumentRepository.saveIfAbsent(any()) }
                }
            }
        }

        given("an inbox document for the informatieobject that another instance inserts at the same moment") {
            val uuid = UUID.randomUUID()
            val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject().apply {
                setIdentificatie("DOC-789")
                setTitel("fakeConcurrentDocument")
            }
            every { inboxDocumentRepository.find(uuid) } returns null
            every { detachedDocumentRepository.find(uuid) } returns null
            every { drcClientService.readEnkelvoudigInformatieobject(uuid) } returns enkelvoudigInformatieObject
            every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject) } returns emptyList()
            every { inboxDocumentRepository.saveIfAbsent(any()) } returns false

            `when`("the Inbox Document Service creates a Document from the informatieobject's UUID") {
                val result = inboxDocumentService.create(uuid)

                then("it reports that it created nothing and sends no screen event, instead of failing") {
                    result shouldBe null
                    verify(exactly = 0) { eventingService.sendAfterCommit(any()) }
                }
            }
        }
    }

    context("Finding an inbox document by Long ID") {
        given("an inbox document exists with a known Long ID") {
            val document = createInboxDocument()
            every { inboxDocumentRepository.find(document.id!!) } returns document

            `when`("find is called with that ID") {
                val result = inboxDocumentService.find(document.id!!)

                then("the document is returned") {
                    result shouldBe document
                }
            }
        }

        given("no inbox document exists for a given Long ID") {
            val id = 999L
            every { inboxDocumentRepository.find(id) } returns null

            `when`("find is called with that ID") {
                val result = inboxDocumentService.find(id)

                then("null is returned") {
                    result shouldBe null
                }
            }
        }
    }

    context("Finding an inbox document by UUID") {
        given("an inbox document exists with a known UUID") {
            val document = createInboxDocument()
            every { inboxDocumentRepository.find(document.enkelvoudiginformatieobjectUUID) } returns document

            `when`("find is called with that UUID") {
                val result = inboxDocumentService.find(document.enkelvoudiginformatieobjectUUID)

                then("the document is returned") {
                    result shouldBe document
                }
            }
        }

        given("no inbox document exists for a given UUID") {
            val unknownUuid = UUID.randomUUID()
            every { inboxDocumentRepository.find(unknownUuid) } returns null

            `when`("find is called with that UUID") {
                val result = inboxDocumentService.find(unknownUuid)

                then("null is returned") {
                    result shouldBe null
                }
            }
        }
    }

    context("Reading an inbox document by UUID") {
        given("an inbox document exists with a known UUID") {
            val document = createInboxDocument()
            every { inboxDocumentRepository.find(document.enkelvoudiginformatieobjectUUID) } returns document

            `when`("read is called with that UUID") {
                val result = inboxDocumentService.read(document.enkelvoudiginformatieobjectUUID)

                then("the document is returned") {
                    result shouldBe document
                }
            }
        }

        given("no inbox document exists for a given UUID") {
            val unknownUuid = UUID.randomUUID()
            every { inboxDocumentRepository.find(unknownUuid) } returns null

            `when`("read is called with that UUID") {
                val thrown = shouldThrow<RuntimeException> { inboxDocumentService.read(unknownUuid) }

                then("a RuntimeException is thrown") {
                    thrown.message shouldBe "InboxDocument with uuid '$unknownUuid' not found."
                }
            }
        }
    }

    context("Counting inbox documents") {
        given("empty list parameters") {
            val listParameters = InboxDocumentListParameters()
            every { inboxDocumentRepository.count(listParameters) } returns 0

            `when`("count is called with empty list parameters") {
                val result = inboxDocumentService.count(listParameters)

                then("zero is returned") {
                    result shouldBe 0
                }
            }
        }
    }

    context("Listing inbox documents") {
        given("inbox documents exist in the database") {
            val document = createInboxDocument()
            every { inboxDocumentRepository.list(any()) } returns listOf(document)

            `when`("list is called with empty list parameters") {
                val result = inboxDocumentService.list(InboxDocumentListParameters())

                then("the list of inbox documents is returned") {
                    result shouldBe listOf(document)
                }
            }

            `when`("list is called with filled inbox document list parameters") {
                val inboxDocumentListParameters = createInboxDocumentListParameters(
                    creationDateRange = DateRange.Between(ZacTime.today(), ZacTime.today().plusDays(1)),
                )
                val result = inboxDocumentService.list(inboxDocumentListParameters)

                then("the list of inbox documents is returned") {
                    result shouldBe listOf(document)
                }
            }
        }
    }

    context("Deleting an inbox document by Long ID") {
        given("an inbox document exists with a known Long ID") {
            val document = createInboxDocument()
            every { inboxDocumentRepository.find(document.id!!) } returns document
            every { inboxDocumentRepository.delete(document) } just Runs

            `when`("deleteIfExists is called with that ID") {
                inboxDocumentService.deleteIfExists(document.id!!)

                then("deletion is delegated to the repository") {
                    verify { inboxDocumentRepository.delete(document) }
                }

                then("the open inbox lists are told after the commit that the list changed") {
                    verify { eventingService.sendAfterCommit(match { it.objectType == ScreenEventType.INBOX_DOCUMENTEN }) }
                }
            }
        }

        given("no inbox document exists for a given Long ID") {
            val id = 999L
            every { inboxDocumentRepository.find(id) } returns null

            `when`("deleteIfExists is called with that ID") {
                inboxDocumentService.deleteIfExists(id)

                then("no document is removed via the repository and no event is sent") {
                    verify(exactly = 0) {
                        inboxDocumentRepository.delete(any())
                        eventingService.sendAfterCommit(any())
                    }
                }
            }
        }
    }

    context("Deleting an inbox document by UUID") {
        given("an inbox document exists with a known UUID") {
            val document = createInboxDocument()
            every { inboxDocumentRepository.find(document.enkelvoudiginformatieobjectUUID) } returns document
            every { inboxDocumentRepository.delete(document) } just Runs

            `when`("deleteIfExists is called with that UUID") {
                inboxDocumentService.deleteIfExists(document.enkelvoudiginformatieobjectUUID)

                then("deletion is delegated to the repository") {
                    verify { inboxDocumentRepository.delete(document) }
                }
            }
        }

        given("no inbox document exists for a given UUID") {
            val unknownUuid = UUID.randomUUID()
            every { inboxDocumentRepository.find(unknownUuid) } returns null

            `when`("deleteIfExists is called with that UUID") {
                inboxDocumentService.deleteIfExists(unknownUuid)

                then("no document is removed via the repository") {
                    verify(exactly = 0) { inboxDocumentRepository.delete(any()) }
                }
            }
        }
    }

    context("Deleting an inbox document by ZaakInformatieobject UUID") {
        given("an inbox document exists linked to a ZaakInformatieobject UUID") {
            val zioUuid = UUID.randomUUID()
            val eioUuid = UUID.randomUUID()
            val document = createInboxDocument(uuid = eioUuid)
            val zaakInformatieobject = createZaakInformatieobjectForReads(
                informatieobject = URI("https://example.com/$eioUuid")
            )
            every { zrcClientService.readZaakinformatieobject(zioUuid) } returns zaakInformatieobject
            every { inboxDocumentRepository.find(eioUuid) } returns document
            every { inboxDocumentRepository.delete(document) } just Runs

            `when`("deleteForZaakinformatieobject is called with the ZaakInformatieobject UUID") {
                inboxDocumentService.deleteForZaakinformatieobject(zioUuid)

                then("deletion is delegated to the repository") {
                    verify { inboxDocumentRepository.delete(document) }
                }
            }
        }

        given("no inbox document exists linked to a ZaakInformatieobject UUID") {
            val zioUuid = UUID.randomUUID()
            val eioUuid = UUID.randomUUID()
            val zaakInformatieobject = createZaakInformatieobjectForReads(
                informatieobject = URI("https://example.com/$eioUuid")
            )
            every { zrcClientService.readZaakinformatieobject(zioUuid) } returns zaakInformatieobject
            every { inboxDocumentRepository.find(eioUuid) } returns null

            `when`("deleteForZaakinformatieobject is called with the ZaakInformatieobject UUID") {
                inboxDocumentService.deleteForZaakinformatieobject(zioUuid)

                then("no document is removed via the repository") {
                    verify(exactly = 0) { inboxDocumentRepository.delete(any()) }
                }
            }
        }
    }
})
