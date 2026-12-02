/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.zaak

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import jakarta.enterprise.event.Event
import nl.info.client.pabc.ROLE_NAME_ZAAKSPECIFIEK_GEAUTORISEERD
import nl.info.client.zgw.model.createMedewerkerIdentificatie
import nl.info.client.zgw.model.createRolMedewerker
import nl.info.client.zgw.model.createRolOrganisatorischeEenheid
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.model.createZaakEigenschap
import nl.info.client.zgw.shared.ZgwApiService
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.Rol
import nl.info.client.zgw.zrc.model.generated.BetrokkeneTypeEnum
import nl.info.client.zgw.zrc.model.generated.MedewerkerIdentificatie
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.model.generated.ZaakEigenschap
import nl.info.client.zgw.zrc.util.ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.createEigenschap
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.client.zgw.ztc.model.createZaakspecifiekGeautoriseerdeMedewerkerRolType
import nl.info.test.org.flowable.task.api.createTestTask
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.exception.ErrorCode
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.identity.IdentityService
import nl.info.zac.identity.exception.UserNotInGroupException
import nl.info.zac.identity.model.createGroup
import nl.info.zac.identity.model.createUser
import nl.info.zac.screenevent.audience.ZaakReadershipChanged
import nl.info.zac.search.IndexingService
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.task.TaskHistoryService
import nl.info.zac.zaak.exception.GroupNotBehandelaarForZaaktypeException
import nl.info.zac.zaak.exception.MedewerkerAlreadyZaakspecifiekGeautoriseerdException
import nl.info.zac.zaak.exception.MedewerkerCannotBeDetachedException
import nl.info.zac.zaak.exception.MedewerkerNotZaakspecifiekGeautoriseerdException
import nl.info.zac.zaak.exception.ZaakNotZaakspecifiekGeautoriseerdException
import nl.info.zac.zaak.exception.ZaakWithoutBehandelaarCannotBeMarkedException
import nl.info.zac.zaak.exception.ZaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException
import nl.info.zac.zaak.exception.ZaakspecifiekGeautoriseerdeZaakCannotBeReleasedException
import nl.info.zac.zaak.exception.ZaakspecifiekeAutorisatieNotAllowedException
import nl.info.zac.zaak.exception.ZaaktypeNotZaakspecifiekAutoriseerbaarException
import nl.info.zac.zaak.model.createZaakToewijzing

@Suppress("LargeClass")
class ZaakspecifiekeAutorisatieServiceTest : BehaviorSpec({
    val zrcClientService = mockk<ZrcClientService>()
    val ztcClientService = mockk<ZtcClientService>()
    val zgwApiService = mockk<ZgwApiService>()
    val indexingService = mockk<IndexingService>()
    val identityService = mockk<IdentityService>()
    val flowableTaskService = mockk<FlowableTaskService>()
    val taskHistoryService = mockk<TaskHistoryService>()
    val zaakReadershipChanged = mockk<Event<ZaakReadershipChanged>>(relaxed = true)
    val zaakspecifiekeAutorisatieService = ZaakspecifiekeAutorisatieService(
        zrcClientService = zrcClientService,
        ztcClientService = ztcClientService,
        zgwApiService = zgwApiService,
        indexingService = indexingService,
        identityService = identityService,
        flowableTaskService = flowableTaskService,
        taskHistoryService = taskHistoryService,
        zaakReadershipChanged = zaakReadershipChanged
    )
    val geautoriseerdZaakEigenschap = createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, waarde = "true")
    val geautoriseerdeZaakAutorisatieGegevens = ZaakAutorisatieGegevens(isZaakspecifiekGeautoriseerd = true) { emptyList() }

    afterEach {
        checkUnnecessaryStub()
    }

    context("Deciding whether a zaaktype can be zaakspecifiek geautoriseerd at all") {
        given("a zaaktype with both the marking eigenschap and the geautoriseerde medewerker roltype") {
            val zaakType = createZaakType()
            every {
                ztcClientService.findEigenschap(zaakType.url, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
            } returns createEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
            every {
                zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaakType.url)
            } returns createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaakType.url)

            `when`("the zaaktype is checked") {
                val isZaakspecifiekAutoriseerbaar =
                    zaakspecifiekeAutorisatieService.isZaakspecifiekAutoriseerbaar(zaakType)

                then("it is zaakspecifiek autoriseerbaar") {
                    isZaakspecifiekAutoriseerbaar shouldBe true
                }
            }
        }

        given("a zaaktype with the marking eigenschap but without the geautoriseerde medewerker roltype") {
            val zaakType = createZaakType()
            every {
                ztcClientService.findEigenschap(zaakType.url, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
            } returns createEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
            every { zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaakType.url) } returns null

            `when`("the zaaktype is checked") {
                val isZaakspecifiekAutoriseerbaar =
                    zaakspecifiekeAutorisatieService.isZaakspecifiekAutoriseerbaar(zaakType)

                then("it is not zaakspecifiek autoriseerbaar, because a replaced behandelaar could not keep access") {
                    isZaakspecifiekAutoriseerbaar shouldBe false
                }
            }
        }

        given("a zaaktype with the geautoriseerde medewerker roltype but without the marking eigenschap") {
            val zaakType = createZaakType()
            every { ztcClientService.findEigenschap(zaakType.url, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD) } returns null

            `when`("the zaaktype is checked") {
                val isZaakspecifiekAutoriseerbaar =
                    zaakspecifiekeAutorisatieService.isZaakspecifiekAutoriseerbaar(zaakType)

                then("it is not zaakspecifiek autoriseerbaar and the roltype is not looked up") {
                    isZaakspecifiekAutoriseerbaar shouldBe false
                    verify(exactly = 0) {
                        zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaakType.url)
                    }
                }
            }
        }
    }

    context("Deciding whether an update marks a zaak as zaakspecifiek geautoriseerd") {
        given("an update that does not mention the marking at all") {
            val zaakType = createZaakType()

            `when`("the decision is made for an unmarked zaak") {
                val shouldMark = zaakspecifiekeAutorisatieService.shouldMarkZaakspecifiekGeautoriseerd(
                    zaakType = zaakType,
                    requestedMarking = null,
                    isAlreadyZaakspecifiekGeautoriseerd = false,
                    currentAndRequestedBehandelaarIds = setOf("fakeBehandelaarId"),
                    loggedInUser = createLoggedInUser(username = "fakeBehandelaarId")
                )

                then("the zaak is not marked and no zaaktype lookup is needed") {
                    shouldMark shouldBe false
                    verify(exactly = 0) { ztcClientService.findEigenschap(any(), any()) }
                }
            }
        }

        given("an unmarked zaak of a zaakspecifiek autoriseerbaar zaaktype with the logged-in user as behandelaar") {
            val zaakType = createZaakType()
            every {
                ztcClientService.findEigenschap(zaakType.url, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
            } returns createEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
            every {
                zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaakType.url)
            } returns createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaakType.url)

            `when`("the behandelaar asks for the marking") {
                val shouldMark = zaakspecifiekeAutorisatieService.shouldMarkZaakspecifiekGeautoriseerd(
                    zaakType = zaakType,
                    requestedMarking = true,
                    isAlreadyZaakspecifiekGeautoriseerd = false,
                    currentAndRequestedBehandelaarIds = setOf("fakeBehandelaarId"),
                    loggedInUser = createLoggedInUser(username = "fakeBehandelaarId")
                )

                then("the zaak is marked") {
                    shouldMark shouldBe true
                }
            }

            `when`("the behandelaar explicitly asks not to mark the zaak") {
                val shouldMark = zaakspecifiekeAutorisatieService.shouldMarkZaakspecifiekGeautoriseerd(
                    zaakType = zaakType,
                    requestedMarking = false,
                    isAlreadyZaakspecifiekGeautoriseerd = false,
                    currentAndRequestedBehandelaarIds = setOf("fakeBehandelaarId"),
                    loggedInUser = createLoggedInUser(username = "fakeBehandelaarId")
                )

                then("the zaak stays unmarked") {
                    shouldMark shouldBe false
                }
            }
        }

        given("an unmarked zaak of a zaaktype without the marking eigenschap") {
            val zaakType = createZaakType()
            every { ztcClientService.findEigenschap(zaakType.url, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD) } returns null

            `when`("the behandelaar asks for the marking") {
                val zaaktypeNotZaakspecifiekAutoriseerbaarException =
                    shouldThrow<ZaaktypeNotZaakspecifiekAutoriseerbaarException> {
                        zaakspecifiekeAutorisatieService.shouldMarkZaakspecifiekGeautoriseerd(
                            zaakType = zaakType,
                            requestedMarking = true,
                            isAlreadyZaakspecifiekGeautoriseerd = false,
                            currentAndRequestedBehandelaarIds = setOf("fakeBehandelaarId"),
                            loggedInUser = createLoggedInUser(username = "fakeBehandelaarId")
                        )
                    }

                then("the request is refused with its own error code") {
                    zaaktypeNotZaakspecifiekAutoriseerbaarException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_ZAAKTYPE_NOT_ZAAKSPECIFIEK_AUTORISEERBAAR
                }
            }
        }

        given("an unmarked zaak of a zaaktype without the geautoriseerde medewerker roltype") {
            val zaakType = createZaakType()
            every {
                ztcClientService.findEigenschap(zaakType.url, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
            } returns createEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
            every { zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaakType.url) } returns null

            `when`("the behandelaar asks for the marking") {
                val zaaktypeNotZaakspecifiekAutoriseerbaarException =
                    shouldThrow<ZaaktypeNotZaakspecifiekAutoriseerbaarException> {
                        zaakspecifiekeAutorisatieService.shouldMarkZaakspecifiekGeautoriseerd(
                            zaakType = zaakType,
                            requestedMarking = true,
                            isAlreadyZaakspecifiekGeautoriseerd = false,
                            currentAndRequestedBehandelaarIds = setOf("fakeBehandelaarId"),
                            loggedInUser = createLoggedInUser(username = "fakeBehandelaarId")
                        )
                    }

                then("the request is refused with its own error code") {
                    zaaktypeNotZaakspecifiekAutoriseerbaarException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_ZAAKTYPE_NOT_ZAAKSPECIFIEK_AUTORISEERBAAR
                }
            }
        }

        given("an unmarked zaak of a zaakspecifiek autoriseerbaar zaaktype without a behandelaar") {
            val zaakType = createZaakType()
            every {
                ztcClientService.findEigenschap(zaakType.url, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
            } returns createEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
            every {
                zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaakType.url)
            } returns createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaakType.url)

            `when`("an employee asks for the marking") {
                val zaakWithoutBehandelaarCannotBeMarkedException =
                    shouldThrow<ZaakWithoutBehandelaarCannotBeMarkedException> {
                        zaakspecifiekeAutorisatieService.shouldMarkZaakspecifiekGeautoriseerd(
                            zaakType = zaakType,
                            requestedMarking = true,
                            isAlreadyZaakspecifiekGeautoriseerd = false,
                            currentAndRequestedBehandelaarIds = emptySet(),
                            loggedInUser = createLoggedInUser()
                        )
                    }

                then("the request is refused with its own error code") {
                    zaakWithoutBehandelaarCannotBeMarkedException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_ZAAK_WITHOUT_BEHANDELAAR_CANNOT_BE_MARKED
                }
            }
        }

        given("an unmarked zaak whose behandelaar is someone else than the logged-in user") {
            val zaakType = createZaakType(omschrijving = "fakeZaaktypeOmschrijving")
            every {
                ztcClientService.findEigenschap(zaakType.url, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
            } returns createEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
            every {
                zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaakType.url)
            } returns createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaakType.url)

            `when`("a user who does not hold the zaakspecifiek_geautoriseerd role asks for the marking") {
                val zaakspecifiekeAutorisatieNotAllowedException =
                    shouldThrow<ZaakspecifiekeAutorisatieNotAllowedException> {
                        zaakspecifiekeAutorisatieService.shouldMarkZaakspecifiekGeautoriseerd(
                            zaakType = zaakType,
                            requestedMarking = true,
                            isAlreadyZaakspecifiekGeautoriseerd = false,
                            currentAndRequestedBehandelaarIds = setOf("fakeBehandelaarId"),
                            loggedInUser = createLoggedInUser(username = "fakeOtherUsername")
                        )
                    }

                then("the request is refused with its own error code") {
                    zaakspecifiekeAutorisatieNotAllowedException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_ZAAKSPECIFIEKE_AUTORISATIE_NOT_ALLOWED
                }
            }

            `when`("a user who does not hold the zaakspecifiek_geautoriseerd role takes the zaak over and marks it in one update") {
                val shouldMark = zaakspecifiekeAutorisatieService.shouldMarkZaakspecifiekGeautoriseerd(
                    zaakType = zaakType,
                    requestedMarking = true,
                    isAlreadyZaakspecifiekGeautoriseerd = false,
                    currentAndRequestedBehandelaarIds = setOf("fakeBehandelaarId", "fakeOtherUsername"),
                    loggedInUser = createLoggedInUser(username = "fakeOtherUsername")
                )

                then("the zaak is marked, because the user becomes its behandelaar") {
                    shouldMark shouldBe true
                }
            }

            `when`("a user who holds the zaakspecifiek_geautoriseerd role for the zaaktype asks for the marking") {
                val shouldMark = zaakspecifiekeAutorisatieService.shouldMarkZaakspecifiekGeautoriseerd(
                    zaakType = zaakType,
                    requestedMarking = true,
                    isAlreadyZaakspecifiekGeautoriseerd = false,
                    currentAndRequestedBehandelaarIds = setOf("fakeBehandelaarId"),
                    loggedInUser = createLoggedInUser(
                        username = "fakeOtherUsername",
                        applicationRolesPerZaaktype = mapOf(
                            "fakeZaaktypeOmschrijving" to setOf(ROLE_NAME_ZAAKSPECIFIEK_GEAUTORISEERD)
                        )
                    )
                )

                then("the zaak is marked") {
                    shouldMark shouldBe true
                }
            }

            `when`("a user who holds the zaakspecifiek_geautoriseerd role for every zaaktype asks for the marking") {
                val shouldMark = zaakspecifiekeAutorisatieService.shouldMarkZaakspecifiekGeautoriseerd(
                    zaakType = zaakType,
                    requestedMarking = true,
                    isAlreadyZaakspecifiekGeautoriseerd = false,
                    currentAndRequestedBehandelaarIds = setOf("fakeBehandelaarId"),
                    loggedInUser = createLoggedInUser(
                        username = "fakeOtherUsername",
                        overallRoles = setOf(ROLE_NAME_ZAAKSPECIFIEK_GEAUTORISEERD)
                    )
                )

                then("the zaak is marked") {
                    shouldMark shouldBe true
                }
            }
        }

        given("a zaak that is already marked as zaakspecifiek geautoriseerd") {
            val zaakType = createZaakType()

            `when`("the marking is requested again") {
                val shouldMark = zaakspecifiekeAutorisatieService.shouldMarkZaakspecifiekGeautoriseerd(
                    zaakType = zaakType,
                    requestedMarking = true,
                    isAlreadyZaakspecifiekGeautoriseerd = true,
                    currentAndRequestedBehandelaarIds = setOf("fakeBehandelaarId"),
                    loggedInUser = createLoggedInUser(username = "fakeBehandelaarId")
                )

                then("no second marking is recorded and no zaaktype lookup is needed") {
                    shouldMark shouldBe false
                    verify(exactly = 0) { ztcClientService.findEigenschap(any(), any()) }
                }
            }

            `when`("the marking is to be removed") {
                val shouldMark = zaakspecifiekeAutorisatieService.shouldMarkZaakspecifiekGeautoriseerd(
                    zaakType = zaakType,
                    requestedMarking = false,
                    isAlreadyZaakspecifiekGeautoriseerd = true,
                    currentAndRequestedBehandelaarIds = setOf("fakeBehandelaarId"),
                    loggedInUser = createLoggedInUser(username = "fakeBehandelaarId")
                )

                then("the zaak is not marked") {
                    shouldMark shouldBe false
                }
            }
        }
    }

    context("Reading who a zaak is assigned to and who is individually authorised for it") {
        given("a marked zaak with a groep, a behandelaar and an individually authorised medewerker") {
            val zaak = createZaak()
            val groepRol = createRolOrganisatorischeEenheid(zaakURI = zaak.url)
            val behandelaarRol = createRolMedewerker(
                zaakURI = zaak.url,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeBehandelaarId")
            )
            val geautoriseerdeMedewerkerRol = createRolMedewerker(
                zaakURI = zaak.url,
                medewerkerIdentificatie = createMedewerkerIdentificatie(
                    identificatie = "fakeGeautoriseerdeMedewerkerId"
                )
            )
            val rollen = listOf<Rol<*>>(groepRol, behandelaarRol, geautoriseerdeMedewerkerRol)
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(geautoriseerdZaakEigenschap)
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns groepRol
            every {
                zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen)
            } returns listOf(behandelaarRol)
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns listOf(geautoriseerdeMedewerkerRol)

            `when`("the toewijzing is read from those pre-fetched rollen") {
                val zaakToewijzing = zaakspecifiekeAutorisatieService.readZaakToewijzing(zaak, rollen)

                then("the groep, the behandelaar and the individually authorised medewerker are all resolved") {
                    zaakToewijzing.groepId shouldBe groepRol.identificatienummer
                    zaakToewijzing.behandelaarId shouldBe "fakeBehandelaarId"
                    zaakToewijzing.isZaakspecifiekGeautoriseerd shouldBe true
                }

                and("the behandelaar and the individually authorised medewerker may both see the zaak") {
                    zaakToewijzing.geautoriseerdeMedewerkerIds shouldBe
                        setOf("fakeBehandelaarId", "fakeGeautoriseerdeMedewerkerId")
                    zaakToewijzing.isGeautoriseerdeMedewerker("fakeGeautoriseerdeMedewerkerId") shouldBe true
                    zaakToewijzing.isGeautoriseerdeMedewerker("fakeOtherMedewerkerId") shouldBe false
                }

                and("the rollen of the zaak are not fetched again") {
                    verify(exactly = 0) { zrcClientService.listRollen(zaak) }
                }
            }
        }

        given("an ordinary zaak with only a behandelaar whose rollen are not pre-fetched") {
            val zaak = createZaak()
            val behandelaarRol = createRolMedewerker(zaakURI = zaak.url)
            val rollen = listOf<Rol<*>>(behandelaarRol)
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns emptyList()
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every {
                zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen)
            } returns listOf(behandelaarRol)
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns emptyList()

            `when`("the toewijzing is read") {
                val zaakToewijzing = zaakspecifiekeAutorisatieService.readZaakToewijzing(zaak)

                then("the rollen are fetched once and shared by every lookup") {
                    verify(exactly = 1) { zrcClientService.listRollen(zaak) }
                }

                and("the zaak has a behandelaar, no groep and no individual authorisations") {
                    zaakToewijzing.behandelaar shouldBe behandelaarRol
                    zaakToewijzing.groepId shouldBe null
                    zaakToewijzing.isZaakspecifiekGeautoriseerd shouldBe false
                    zaakToewijzing.zaakspecifiekGeautoriseerdeMedewerkers.shouldBeEmpty()
                }
            }
        }

        given("a zaak whose marking the caller already determined") {
            val zaak = createZaak()
            val rollen = emptyList<Rol<*>>()
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns emptyList()
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns emptyList()

            `when`("the toewijzing is read with that marking") {
                val zaakToewijzing = zaakspecifiekeAutorisatieService.readZaakToewijzing(
                    zaak = zaak,
                    rollen = rollen,
                    isZaakspecifiekGeautoriseerd = true
                )

                then("the marking is taken from the caller instead of from the zaakeigenschappen") {
                    zaakToewijzing.isZaakspecifiekGeautoriseerd shouldBe true
                    verify(exactly = 0) { zrcClientService.listZaakeigenschappen(zaak.uuid) }
                }
            }
        }

        given("a zaak that was given two behandelaar rollen outside ZAC") {
            val zaak = createZaak()
            val firstBehandelaarRol = createRolMedewerker(
                zaakURI = zaak.url,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeBehandelaarId1")
            )
            val secondBehandelaarRol = createRolMedewerker(
                zaakURI = zaak.url,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeBehandelaarId2")
            )
            val rollen = listOf<Rol<*>>(firstBehandelaarRol, secondBehandelaarRol)
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(geautoriseerdZaakEigenschap)
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every {
                zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen)
            } returns listOf(firstBehandelaarRol, secondBehandelaarRol)
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns emptyList()

            `when`("the toewijzing is read") {
                val zaakToewijzing = zaakspecifiekeAutorisatieService.readZaakToewijzing(zaak, rollen)

                then("both rollen are kept so that they can all be replaced on the next assignment") {
                    zaakToewijzing.behandelaarRollen shouldContainExactly
                        listOf(firstBehandelaarRol, secondBehandelaarRol)
                }

                and("no single behandelaar can be named, while both medewerkers may still see the zaak") {
                    zaakToewijzing.behandelaar shouldBe null
                    zaakToewijzing.behandelaarId shouldBe null
                    zaakToewijzing.geautoriseerdeMedewerkerIds shouldBe
                        setOf("fakeBehandelaarId1", "fakeBehandelaarId2")
                }
            }
        }
    }

    context("Guarding the behandelaar of a zaak in the shared assignment flow") {
        given("a zaakspecifiek geautoriseerde zaak with a behandelaar") {
            val zaakToewijzing = createZaakToewijzing(
                behandelaarRollen = listOf(
                    createRolMedewerker(
                        medewerkerIdentificatie = createMedewerkerIdentificatie(
                            identificatie = "fakeCurrentBehandelaarId"
                        )
                    )
                ),
                isZaakspecifiekGeautoriseerd = true
            )

            `when`("it is released") {
                val zaakspecifiekGeautoriseerdeZaakCannotBeReleasedException =
                    shouldThrow<ZaakspecifiekGeautoriseerdeZaakCannotBeReleasedException> {
                        zaakspecifiekeAutorisatieService.assertBehandelaarMayChange(
                            zaakToewijzing = zaakToewijzing,
                            requestedBehandelaarId = null
                        )
                    }

                then("the release is refused with its own error code") {
                    zaakspecifiekGeautoriseerdeZaakCannotBeReleasedException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_ZAAKSPECIFIEK_GEAUTORISEERDE_ZAAK_CANNOT_BE_RELEASED
                }
            }

            `when`("it is assigned to a group without naming a behandelaar") {
                val zaakspecifiekGeautoriseerdeZaakCannotBeReleasedException =
                    shouldThrow<ZaakspecifiekGeautoriseerdeZaakCannotBeReleasedException> {
                        zaakspecifiekeAutorisatieService.assertBehandelaarMayChange(
                            zaakToewijzing = zaakToewijzing,
                            requestedBehandelaarId = ""
                        )
                    }

                then("the assignment is refused, because it would leave the zaak without a behandelaar") {
                    zaakspecifiekGeautoriseerdeZaakCannotBeReleasedException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_ZAAKSPECIFIEK_GEAUTORISEERDE_ZAAK_CANNOT_BE_RELEASED
                }
            }

            `when`("it is handed over to another behandelaar") {
                zaakspecifiekeAutorisatieService.assertBehandelaarMayChange(
                    zaakToewijzing = zaakToewijzing,
                    requestedBehandelaarId = "fakeOtherBehandelaarId"
                )

                then("the hand-over is allowed") {}
            }

            `when`("it is assigned to the behandelaar it already has") {
                zaakspecifiekeAutorisatieService.assertBehandelaarMayChange(
                    zaakToewijzing = zaakToewijzing,
                    requestedBehandelaarId = "fakeCurrentBehandelaarId"
                )

                then("the assignment is allowed") {}
            }
        }

        given("a zaakspecifiek geautoriseerde zaak whose behandelaar was removed outside ZAC") {
            val zaakToewijzing = createZaakToewijzing(isZaakspecifiekGeautoriseerd = true)

            `when`("it is assigned to a new behandelaar") {
                zaakspecifiekeAutorisatieService.assertBehandelaarMayChange(
                    zaakToewijzing = zaakToewijzing,
                    requestedBehandelaarId = "fakeNewBehandelaarId"
                )

                then("the assignment is allowed, so that the zaak does not stay without a behandelaar") {}
            }

            `when`("it is released") {
                zaakspecifiekeAutorisatieService.assertBehandelaarMayChange(
                    zaakToewijzing = zaakToewijzing,
                    requestedBehandelaarId = null
                )

                then("the release is allowed, because there is no behandelaar to lose") {}
            }
        }

        given("an ordinary zaak with a behandelaar") {
            val zaakToewijzing = createZaakToewijzing(
                behandelaarRollen = listOf(
                    createRolMedewerker(
                        medewerkerIdentificatie = createMedewerkerIdentificatie(
                            identificatie = "fakeCurrentBehandelaarId"
                        )
                    )
                )
            )

            `when`("it is released") {
                zaakspecifiekeAutorisatieService.assertBehandelaarMayChange(
                    zaakToewijzing = zaakToewijzing,
                    requestedBehandelaarId = null
                )

                then("the release is allowed") {}
            }
        }
    }

    context("Checking whether the behandelaar of a zaak can be handed over before anything is written") {
        given("a zaakspecifiek geautoriseerde zaak whose zaaktype does not define the zaakspecifiek geautoriseerde medewerker roltype") {
            val zaak = createZaak()
            every { zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaak.zaaktype) } returns null

            `when`("its behandelaar is handed over to another behandelaar") {
                val zaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException =
                    shouldThrow<ZaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException> {
                        zaakspecifiekeAutorisatieService.assertBehandelaarCanBeHandedOver(
                            zaak = zaak,
                            isZaakspecifiekGeautoriseerd = true,
                            currentBehandelaarId = "fakeBehandelaarId",
                            requestedBehandelaarId = "fakeOtherBehandelaarId"
                        )
                    }

                then("the handover is refused, because the previous behandelaar could not keep access") {
                    zaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_ZAAKSPECIFIEK_GEAUTORISEERDE_MEDEWERKER_ROLTYPE_NOT_FOUND
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak whose zaaktype defines the zaakspecifiek geautoriseerde medewerker roltype") {
            val zaak = createZaak()
            every {
                zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaak.zaaktype)
            } returns createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaak.zaaktype)

            `when`("its behandelaar is handed over to another behandelaar") {
                zaakspecifiekeAutorisatieService.assertBehandelaarCanBeHandedOver(
                    zaak = zaak,
                    isZaakspecifiekGeautoriseerd = true,
                    currentBehandelaarId = "fakeBehandelaarId",
                    requestedBehandelaarId = "fakeOtherBehandelaarId"
                )

                then("the handover is allowed") {
                    verify(exactly = 1) { zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaak.zaaktype) }
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak with a behandelaar") {
            val zaak = createZaak()

            `when`("it is assigned to the behandelaar it already has") {
                zaakspecifiekeAutorisatieService.assertBehandelaarCanBeHandedOver(
                    zaak = zaak,
                    isZaakspecifiekGeautoriseerd = true,
                    currentBehandelaarId = "fakeBehandelaarId",
                    requestedBehandelaarId = "fakeBehandelaarId"
                )

                then("the zaaktype is not consulted, because nobody loses access") {
                    verify(exactly = 0) { zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(any()) }
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak without a behandelaar") {
            val zaak = createZaak()

            `when`("it is assigned to a behandelaar") {
                zaakspecifiekeAutorisatieService.assertBehandelaarCanBeHandedOver(
                    zaak = zaak,
                    isZaakspecifiekGeautoriseerd = true,
                    currentBehandelaarId = null,
                    requestedBehandelaarId = "fakeBehandelaarId"
                )

                then("the zaaktype is not consulted, because there is no previous behandelaar to keep authorised") {
                    verify(exactly = 0) { zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(any()) }
                }
            }
        }

        given("a zaak that is not zaakspecifiek geautoriseerd") {
            val zaak = createZaak()

            `when`("its behandelaar is handed over to another behandelaar") {
                zaakspecifiekeAutorisatieService.assertBehandelaarCanBeHandedOver(
                    zaak = zaak,
                    isZaakspecifiekGeautoriseerd = false,
                    currentBehandelaarId = "fakeBehandelaarId",
                    requestedBehandelaarId = "fakeOtherBehandelaarId"
                )

                then("the zaaktype is not consulted, because the previous behandelaar is not kept authorised") {
                    verify(exactly = 0) { zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(any()) }
                }
            }
        }
    }

    context("Granting a medewerker individual access to a zaak") {
        given("a zaak whose zaaktype defines the zaakspecifiek geautoriseerde medewerker roltype") {
            val zaak = createZaak()
            val zaakspecifiekGeautoriseerdeMedewerkerRolType =
                createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaak.zaaktype)
            val medewerkerIdentificatie = createMedewerkerIdentificatie(
                identificatie = "fakePreviousBehandelaarId",
                voorletters = "fakeVoorletters",
                voorvoegselAchternaam = "fakeVoorvoegselAchternaam",
                achternaam = "fakeAchternaam"
            )
            val rolSlot = slot<Rol<*>>()
            every {
                zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaak.zaaktype)
            } returns zaakspecifiekGeautoriseerdeMedewerkerRolType
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak)
            } returns emptyList()
            every { zrcClientService.createRol(capture(rolSlot), "fakeReason") } returns createRolMedewerker()

            `when`("a medewerker that does not hold an individual authorisation yet is granted access") {
                val isGranted = zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatie(
                    zaak = zaak,
                    medewerker = medewerkerIdentificatie,
                    reason = "fakeReason"
                )

                then("a zaakspecifiek geautoriseerde medewerker rol is created for them") {
                    isGranted shouldBe true
                    with(rolSlot.captured) {
                        this.zaak shouldBe zaak.url
                        this.roltype shouldBe zaakspecifiekGeautoriseerdeMedewerkerRolType.url
                        betrokkeneType shouldBe BetrokkeneTypeEnum.MEDEWERKER
                        roltoelichting shouldBe "Zaakspecifiek geautoriseerde medewerker van de zaak"
                    }
                }

                and("the rol carries the name of the medewerker, so that it reads as a person in the zaak") {
                    with(rolSlot.captured.betrokkeneIdentificatie as MedewerkerIdentificatie) {
                        identificatie shouldBe "fakePreviousBehandelaarId"
                        voorletters shouldBe "fakeVoorletters"
                        voorvoegselAchternaam shouldBe "fakeVoorvoegselAchternaam"
                        achternaam shouldBe "fakeAchternaam"
                    }
                }
            }
        }

        given("a zaak on which the medewerker already holds an individual authorisation") {
            val zaak = createZaak()
            val medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeMedewerkerId")
            every {
                zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaak.zaaktype)
            } returns createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaak.zaaktype)
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak)
            } returns listOf(createRolMedewerker(medewerkerIdentificatie = medewerkerIdentificatie))

            `when`("the same medewerker is granted access again") {
                val isGranted = zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatie(
                    zaak = zaak,
                    medewerker = medewerkerIdentificatie,
                    reason = "fakeReason"
                )

                then("no second rol is created") {
                    isGranted shouldBe false
                    verify(exactly = 0) { zrcClientService.createRol(any(), any()) }
                }
            }
        }

        given("a zaak whose zaaktype does not define the zaakspecifiek geautoriseerde medewerker roltype") {
            val zaak = createZaak()
            every { zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaak.zaaktype) } returns null

            `when`("a medewerker is granted access") {
                val zaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException =
                    shouldThrow<ZaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException> {
                        zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatie(
                            zaak = zaak,
                            medewerker = createMedewerkerIdentificatie(identificatie = "fakeMedewerkerId"),
                            reason = "fakeReason"
                        )
                    }

                then("the caller is told which roltype the zaaktype is missing") {
                    zaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException.message shouldBe
                        "Roltype 'Zaakspecifiek geautoriseerde medewerker' not found for zaaktype " +
                        "'${zaak.zaaktype}' of zaak with UUID '${zaak.uuid}'"
                }

                and("the failure carries its own error code") {
                    zaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_ZAAKSPECIFIEK_GEAUTORISEERDE_MEDEWERKER_ROLTYPE_NOT_FOUND
                }
            }
        }

        given("a behandelaar whose medewerker identificatie carries no identificatie") {
            val zaak = createZaak()

            `when`("that behandelaar is granted access") {
                val isGranted = zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatie(
                    zaak = zaak,
                    medewerker = MedewerkerIdentificatie(),
                    reason = "fakeReason"
                )

                then("nothing is granted and the zaaktype is not consulted") {
                    isGranted shouldBe false
                    verify(exactly = 0) {
                        zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(any())
                        zrcClientService.createRol(any(), any())
                    }
                }
            }
        }
    }

    context("Granting a taakbehandelaar individual access to the zaak of their taak") {
        given("a zaak that is not zaakspecifiek geautoriseerd") {
            val zaak = createZaak()
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns emptyList()

            `when`("a taakbehandelaar is granted access") {
                val isGranted = zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatieToTaakbehandelaar(
                    zaak = zaak,
                    medewerkerId = "fakeTaakbehandelaarId"
                )

                then("nothing is granted and the rollen of the zaak are not read") {
                    isGranted shouldBe false
                    verify(exactly = 0) {
                        zrcClientService.listRollen(any<Zaak>())
                        zrcClientService.createRol(any(), any())
                    }
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak whose zaakbehandelaar is the taakbehandelaar") {
            val zaak = createZaak()
            val behandelaarRol = createRolMedewerker(
                zaakURI = zaak.url,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeZaakbehandelaarId")
            )
            val rollen = listOf<Rol<*>>(behandelaarRol)
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(geautoriseerdZaakEigenschap)
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns listOf(behandelaarRol)
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns emptyList()

            `when`("the zaakbehandelaar is granted access as taakbehandelaar") {
                val isGranted = zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatieToTaakbehandelaar(
                    zaak = zaak,
                    medewerkerId = "fakeZaakbehandelaarId"
                )

                then("no rol is added, since the behandelaar rol already gives access") {
                    isGranted shouldBe false
                    verify(exactly = 0) { zrcClientService.createRol(any(), any()) }
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak on which the taakbehandelaar already holds an individual authorisation") {
            val zaak = createZaak()
            val geautoriseerdeMedewerkerRol = createRolMedewerker(
                zaakURI = zaak.url,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeTaakbehandelaarId")
            )
            val rollen = listOf<Rol<*>>(geautoriseerdeMedewerkerRol)
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(geautoriseerdZaakEigenschap)
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns emptyList()
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns listOf(geautoriseerdeMedewerkerRol)
            every { identityService.readUser("fakeTaakbehandelaarId", any()) } returns createUser(username = "fakeTaakbehandelaarId")
            every {
                zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaak.zaaktype)
            } returns createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaak.zaaktype)

            `when`("the taakbehandelaar is granted access") {
                val isGranted = zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatieToTaakbehandelaar(
                    zaak = zaak,
                    medewerkerId = "fakeTaakbehandelaarId"
                )

                then("no second rol is added and nothing is reindexed") {
                    isGranted shouldBe false
                    verify(exactly = 0) {
                        zrcClientService.createRol(any(), any())
                        indexingService.addOrUpdateZaakWithTakenAndInformatieobjecten(any())
                    }
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak on which the taakbehandelaar has no access yet") {
            val zaak = createZaak(identificatie = "fakeZaakIdentificatie")
            val rollen = emptyList<Rol<*>>()
            val zaakspecifiekGeautoriseerdeMedewerkerRolType =
                createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaak.zaaktype)
            val rolSlot = slot<Rol<*>>()
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(geautoriseerdZaakEigenschap)
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns emptyList()
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns emptyList()
            every { identityService.readUser("fakeTaakbehandelaarId", any()) } returns createUser(
                username = "fakeTaakbehandelaarId",
                firstName = "fakeFirstName",
                lastName = "fakeLastName"
            )
            every {
                zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaak.zaaktype)
            } returns zaakspecifiekGeautoriseerdeMedewerkerRolType
            every {
                zrcClientService.createRol(
                    capture(rolSlot),
                    "Zaakspecifiek geautoriseerde medewerker van de zaak"
                )
            } returns createRolMedewerker()
            every { indexingService.addOrUpdateZaakWithTakenAndInformatieobjecten(zaak.uuid) } just runs

            `when`("the taakbehandelaar is granted access") {
                val isGranted = zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatieToTaakbehandelaar(
                    zaak = zaak,
                    medewerkerId = "fakeTaakbehandelaarId"
                )

                then("a zaakspecifiek geautoriseerde medewerker rol is added with the taakbehandelaar's name from Keycloak") {
                    isGranted shouldBe true
                    with(rolSlot.captured) {
                        roltype shouldBe zaakspecifiekGeautoriseerdeMedewerkerRolType.url
                        roltoelichting shouldBe "Zaakspecifiek geautoriseerde medewerker van de zaak"
                        with(betrokkeneIdentificatie as MedewerkerIdentificatie) {
                            identificatie shouldBe "fakeTaakbehandelaarId"
                            voorletters shouldBe "fakeFirstName"
                            achternaam shouldBe "fakeLastName"
                        }
                    }
                }

                and("the zaak, its taken and its documenten are reindexed, so the taakbehandelaar finds them") {
                    verifyOrder {
                        zrcClientService.createRol(any(), any())
                        indexingService.addOrUpdateZaakWithTakenAndInformatieobjecten(zaak.uuid)
                    }
                }

                and("the screen events of the zaak reach the taakbehandelaar right after the rol is added") {
                    verifyOrder {
                        zrcClientService.createRol(any(), any())
                        zaakReadershipChanged.fire(ZaakReadershipChanged(zaak.uuid))
                    }
                }
            }
        }

        given("a taak of a zaakspecifiek geautoriseerde zaak on which its taakbehandelaar has no access yet") {
            val zaak = createZaak()
            val rollen = emptyList<Rol<*>>()
            val task = createTestTask(id = "fakeTaskId", assignee = "fakeTaakbehandelaarId")
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(geautoriseerdZaakEigenschap)
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns emptyList()
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns emptyList()
            every { identityService.readUser("fakeTaakbehandelaarId", any()) } returns createUser(username = "fakeTaakbehandelaarId")
            every {
                zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaak.zaaktype)
            } returns createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaak.zaaktype)
            every { zrcClientService.createRol(any(), any()) } returns createRolMedewerker()
            every { indexingService.addOrUpdateZaakWithTakenAndInformatieobjecten(zaak.uuid) } just runs
            every {
                taskHistoryService.addZaakspecifiekGeautoriseerdeMedewerkerAddedEntry(task, "fakeTaakbehandelaarId")
            } just runs

            `when`("the taakbehandelaar is granted access for that taak") {
                val isGranted = zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatieToTaakbehandelaar(
                    zaak = zaak,
                    medewerkerId = "fakeTaakbehandelaarId",
                    task = task
                )

                then("the added rol is recorded in the taakhistorie of that taak") {
                    isGranted shouldBe true
                    verifyOrder {
                        zrcClientService.createRol(any(), any())
                        taskHistoryService.addZaakspecifiekGeautoriseerdeMedewerkerAddedEntry(task, "fakeTaakbehandelaarId")
                    }
                }
            }
        }

        given("a taak of a zaakspecifiek geautoriseerde zaak on which its taakbehandelaar already holds an individual authorisation") {
            val zaak = createZaak()
            val geautoriseerdeMedewerkerRol = createRolMedewerker(
                zaakURI = zaak.url,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeTaakbehandelaarId")
            )
            val rollen = listOf<Rol<*>>(geautoriseerdeMedewerkerRol)
            val task = createTestTask(id = "fakeTaskId", assignee = "fakeTaakbehandelaarId")
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(geautoriseerdZaakEigenschap)
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns emptyList()
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns listOf(geautoriseerdeMedewerkerRol)
            every { identityService.readUser("fakeTaakbehandelaarId", any()) } returns createUser(username = "fakeTaakbehandelaarId")
            every {
                zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaak.zaaktype)
            } returns createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaak.zaaktype)

            `when`("the taakbehandelaar is granted access for that taak") {
                val isGranted = zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatieToTaakbehandelaar(
                    zaak = zaak,
                    medewerkerId = "fakeTaakbehandelaarId",
                    task = task
                )

                then("nothing is recorded in the taakhistorie, since no rol was added") {
                    isGranted shouldBe false
                    verify(exactly = 0) {
                        taskHistoryService.addZaakspecifiekGeautoriseerdeMedewerkerAddedEntry(any(), any())
                    }
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak whose zaaktype does not define the zaakspecifiek geautoriseerde medewerker roltype") {
            val zaak = createZaak()
            val rollen = emptyList<Rol<*>>()
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(geautoriseerdZaakEigenschap)
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns emptyList()
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns emptyList()
            every { identityService.readUser("fakeTaakbehandelaarId", any()) } returns createUser(username = "fakeTaakbehandelaarId")
            every { zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaak.zaaktype) } returns null

            `when`("a taakbehandelaar is granted access") {
                val zaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException =
                    shouldThrow<ZaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException> {
                        zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatieToTaakbehandelaar(
                            zaak = zaak,
                            medewerkerId = "fakeTaakbehandelaarId"
                        )
                    }

                then("the grant is refused with the error code that the frontend translates") {
                    zaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_ZAAKSPECIFIEK_GEAUTORISEERDE_MEDEWERKER_ROLTYPE_NOT_FOUND
                    verify(exactly = 0) { zrcClientService.createRol(any(), any()) }
                }
            }
        }
        given("a zaak whose marking is removed before the taakbehandelaar is granted access under the lock") {
            val zaak = createZaak()
            val rollen = emptyList<Rol<*>>()
            every {
                zrcClientService.listZaakeigenschappen(zaak.uuid)
            } returnsMany listOf(listOf(geautoriseerdZaakEigenschap), emptyList())
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns emptyList()
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns emptyList()

            `when`("the taakbehandelaar is granted access") {
                val isGranted = zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatieToTaakbehandelaar(
                    zaak,
                    "fakeTaakbehandelaarId"
                )

                then("no rol is added that would return when the zaak is marked again, and nothing is reindexed") {
                    isGranted shouldBe false
                    verify(exactly = 0) {
                        zrcClientService.createRol(any(), any())
                        indexingService.addOrUpdateZaak(any(), any())
                    }
                }
            }
        }
    }

    context("Listing the medewerkers who are individually authorised for a zaakspecifiek geautoriseerde zaak") {
        given("a zaak that is not zaakspecifiek geautoriseerd") {
            val zaak = createZaak()

            `when`("the geautoriseerde medewerkers are listed") {
                val zaakNotZaakspecifiekGeautoriseerdException = shouldThrow<ZaakNotZaakspecifiekGeautoriseerdException> {
                    zaakspecifiekeAutorisatieService.listGeautoriseerdeMedewerkerRollen(
                        zaak = zaak,
                        zaakAutorisatieGegevens = ZaakAutorisatieGegevens(isZaakspecifiekGeautoriseerd = false) { emptyList() }
                    )
                }

                then("the request is refused with the error code that the frontend translates") {
                    zaakNotZaakspecifiekGeautoriseerdException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_ZAAK_NOT_ZAAKSPECIFIEK_GEAUTORISEERD
                }

                and("the rollen of the zaak are not read") {
                    verify(exactly = 0) { zrcClientService.listRollen(any<Zaak>()) }
                }
            }
        }

        given(
            "a zaakspecifiek geautoriseerde zaak with a behandelaar, an individually authorised taakbehandelaar of an " +
                "open taak and an individually authorised medewerker"
        ) {
            val zaak = createZaak()
            val behandelaarRol = createRolMedewerker(
                zaakURI = zaak.url,
                medewerkerIdentificatie = createMedewerkerIdentificatie(
                    identificatie = "fakeZaakbehandelaarId",
                    voorletters = "Mila",
                    achternaam = "Visser"
                )
            )
            val geautoriseerdeMedewerkerRolType = createZaakspecifiekGeautoriseerdeMedewerkerRolType()
            val taakbehandelaarRol = createRolMedewerker(
                zaakURI = zaak.url,
                rolType = geautoriseerdeMedewerkerRolType,
                medewerkerIdentificatie = createMedewerkerIdentificatie(
                    identificatie = "fakeTaakbehandelaarId",
                    voorletters = "Zoe",
                    achternaam = "Bakker"
                )
            )
            val geautoriseerdeMedewerkerRol = createRolMedewerker(
                zaakURI = zaak.url,
                rolType = geautoriseerdeMedewerkerRolType,
                medewerkerIdentificatie = createMedewerkerIdentificatie(
                    identificatie = "fakeMedewerkerId",
                    voorletters = "anna",
                    achternaam = "Smit"
                )
            )
            val rollen = listOf<Rol<*>>(behandelaarRol, taakbehandelaarRol, geautoriseerdeMedewerkerRol)
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns listOf(behandelaarRol)
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns listOf(taakbehandelaarRol, geautoriseerdeMedewerkerRol)
            every { flowableTaskService.listOpenTasksForZaak(zaak.uuid) } returns listOf(
                createTestTask(assignee = "fakeTaakbehandelaarId"),
                createTestTask(assignee = null)
            )

            `when`("the geautoriseerde medewerkers are listed") {
                val geautoriseerdeMedewerkerRollen = zaakspecifiekeAutorisatieService.listGeautoriseerdeMedewerkerRollen(
                    zaak = zaak,
                    zaakAutorisatieGegevens = geautoriseerdeZaakAutorisatieGegevens
                )

                then("the behandelaar and the individually authorised medewerkers are returned, sorted by name regardless of case") {
                    geautoriseerdeMedewerkerRollen.map { it.rol } shouldContainExactly
                        listOf(geautoriseerdeMedewerkerRol, behandelaarRol, taakbehandelaarRol)
                }

                and("only the medewerker who is neither zaak- nor taakbehandelaar can be detached") {
                    geautoriseerdeMedewerkerRollen.map { it.isDetachable } shouldContainExactly
                        listOf(true, false, false)
                }

                and("whether the zaak is zaakspecifiek geautoriseerd is not read again") {
                    verify(exactly = 0) { zrcClientService.listZaakeigenschappen(any()) }
                }
            }
        }
    }

    context("Listing a medewerker who holds two zaakspecifiek geautoriseerde medewerker rollen") {
        given("a zaakspecifiek geautoriseerde zaak on which two pods each added the same medewerker") {
            val zaak = createZaak()
            val geautoriseerdeMedewerkerRolType = createZaakspecifiekGeautoriseerdeMedewerkerRolType()
            val geautoriseerdeMedewerkerRol = createRolMedewerker(
                zaakURI = zaak.url,
                rolType = geautoriseerdeMedewerkerRolType,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeMedewerkerId")
            )
            val duplicateGeautoriseerdeMedewerkerRol = createRolMedewerker(
                zaakURI = zaak.url,
                rolType = geautoriseerdeMedewerkerRolType,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeMedewerkerId")
            )
            val rollen = listOf<Rol<*>>(geautoriseerdeMedewerkerRol, duplicateGeautoriseerdeMedewerkerRol)
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns emptyList()
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns listOf(geautoriseerdeMedewerkerRol, duplicateGeautoriseerdeMedewerkerRol)
            every { flowableTaskService.listOpenTasksForZaak(zaak.uuid) } returns emptyList()

            `when`("the geautoriseerde medewerkers are listed") {
                val geautoriseerdeMedewerkerRollen = zaakspecifiekeAutorisatieService.listGeautoriseerdeMedewerkerRollen(
                    zaak = zaak,
                    zaakAutorisatieGegevens = geautoriseerdeZaakAutorisatieGegevens
                )

                then("the medewerker is listed once, since detaching removes both rollen together") {
                    geautoriseerdeMedewerkerRollen.map { it.rol.identificatienummer } shouldContainExactly
                        listOf("fakeMedewerkerId")
                }
            }
        }
    }

    context("Listing a zaakspecifiek geautoriseerde medewerker rol that identifies no medewerker") {
        given("a zaakspecifiek geautoriseerde zaak with such a rol, created outside ZAC") {
            val zaak = createZaak()
            val rolWithoutMedewerker = createRolMedewerker(
                zaakURI = zaak.url,
                rolType = createZaakspecifiekGeautoriseerdeMedewerkerRolType(),
                medewerkerIdentificatie = null
            )
            val rollen = listOf<Rol<*>>(rolWithoutMedewerker)
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns emptyList()
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns listOf(rolWithoutMedewerker)
            every { flowableTaskService.listOpenTasksForZaak(zaak.uuid) } returns emptyList()

            `when`("the geautoriseerde medewerkers are listed") {
                val geautoriseerdeMedewerkerRollen = zaakspecifiekeAutorisatieService.listGeautoriseerdeMedewerkerRollen(
                    zaak = zaak,
                    zaakAutorisatieGegevens = geautoriseerdeZaakAutorisatieGegevens
                )

                then("the rol is left out, since every listed medewerker needs an id") {
                    geautoriseerdeMedewerkerRollen.shouldBeEmpty()
                }
            }
        }
    }

    context("Listing the medewerkers of a groep who can be added to a zaakspecifiek geautoriseerde zaak") {
        given("a zaak that is not zaakspecifiek geautoriseerd") {

            `when`("the kandidaten are listed") {
                val zaakNotZaakspecifiekGeautoriseerdException = shouldThrow<ZaakNotZaakspecifiekGeautoriseerdException> {
                    zaakspecifiekeAutorisatieService.listZaakspecifiekGeautoriseerdeMedewerkerKandidaten(
                        zaakAutorisatieGegevens = ZaakAutorisatieGegevens(isZaakspecifiekGeautoriseerd = false) { emptyList() },
                        zaakType = createZaakType(),
                        groepId = "fakeGroepId"
                    )
                }

                then("the request is refused with the error code that the frontend translates") {
                    zaakNotZaakspecifiekGeautoriseerdException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_ZAAK_NOT_ZAAKSPECIFIEK_GEAUTORISEERD
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak and a groep without the behandelaar role for the zaaktype") {
            val zaakType = createZaakType(omschrijving = "fakeZaaktypeOmschrijving")
            every {
                identityService.listActiveGroupsForBehandelaarRoleAndZaaktype("fakeZaaktypeOmschrijving")
            } returns listOf(createGroup(id = "fakeOtherGroepId"))

            `when`("the kandidaten of that groep are listed") {
                val groupNotBehandelaarForZaaktypeException = shouldThrow<GroupNotBehandelaarForZaaktypeException> {
                    zaakspecifiekeAutorisatieService.listZaakspecifiekGeautoriseerdeMedewerkerKandidaten(
                        zaakAutorisatieGegevens = ZaakAutorisatieGegevens(isZaakspecifiekGeautoriseerd = true) { emptyList() },
                        zaakType = zaakType,
                        groepId = "fakeGroepId"
                    )
                }

                then("the request is refused with the error code that the frontend translates") {
                    groupNotBehandelaarForZaaktypeException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_GROUP_NOT_BEHANDELAAR_FOR_ZAAKTYPE
                }
            }
        }

        given(
            """a zaakspecifiek geautoriseerde zaak and a behandelaar groep with the zaakbehandelaar, a holder of the
            |zaakspecifiek geautoriseerde medewerker rol, a medewerker with access through IAM and one without access
            """.trimMargin()
        ) {
            val zaakType = createZaakType(omschrijving = "fakeZaaktypeOmschrijving")
            val medewerkerWithoutAccess = createUser(username = "fakeMedewerkerWithoutAccessId")
            every {
                identityService.listActiveGroupsForBehandelaarRoleAndZaaktype("fakeZaaktypeOmschrijving")
            } returns listOf(createGroup(id = "fakeGroepId"))
            every {
                identityService.listUsernamesForApplicationRoleAndZaaktype(
                    ROLE_NAME_ZAAKSPECIFIEK_GEAUTORISEERD,
                    "fakeZaaktypeOmschrijving"
                )
            } returns setOf("fakeIamMedewerkerId")
            every { identityService.listUsersInGroup("fakeGroepId") } returns listOf(
                createUser(username = "fakeZaakbehandelaarId"),
                createUser(username = "fakeGeautoriseerdeMedewerkerId"),
                createUser(username = "fakeIamMedewerkerId"),
                medewerkerWithoutAccess
            )

            `when`("the kandidaten of that groep are listed") {
                val kandidaten = zaakspecifiekeAutorisatieService.listZaakspecifiekGeautoriseerdeMedewerkerKandidaten(
                    zaakAutorisatieGegevens = ZaakAutorisatieGegevens(isZaakspecifiekGeautoriseerd = true) {
                        listOf("fakeZaakbehandelaarId", "fakeGeautoriseerdeMedewerkerId")
                    },
                    zaakType = zaakType,
                    groepId = "fakeGroepId"
                )

                then("only the medewerker without access is returned") {
                    kandidaten shouldContainExactly listOf(medewerkerWithoutAccess)
                }
            }
        }
    }

    context("Adding a medewerker to a zaakspecifiek geautoriseerde zaak") {
        given("a zaak that is not zaakspecifiek geautoriseerd") {
            val zaak = createZaak()

            `when`("a medewerker is added") {
                val zaakNotZaakspecifiekGeautoriseerdException = shouldThrow<ZaakNotZaakspecifiekGeautoriseerdException> {
                    zaakspecifiekeAutorisatieService.addZaakspecifiekGeautoriseerdeMedewerker(
                        zaak = zaak,
                        zaakType = createZaakType(),
                        zaakAutorisatieGegevens = ZaakAutorisatieGegevens(isZaakspecifiekGeautoriseerd = false) { emptyList() },
                        groepId = "fakeGroepId",
                        medewerkerId = "fakeMedewerkerId"
                    )
                }

                then("the request is refused and no rol is added") {
                    zaakNotZaakspecifiekGeautoriseerdException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_ZAAK_NOT_ZAAKSPECIFIEK_GEAUTORISEERD
                    verify(exactly = 0) { zrcClientService.createRol(any(), any()) }
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak and a medewerker who is not in the chosen behandelaar groep") {
            val zaak = createZaak()
            val zaakType = createZaakType(omschrijving = "fakeZaaktypeOmschrijving")
            every {
                identityService.listActiveGroupsForBehandelaarRoleAndZaaktype("fakeZaaktypeOmschrijving")
            } returns listOf(createGroup(id = "fakeGroepId"))
            every {
                identityService.validateIfUserIsInGroup("fakeMedewerkerId", "fakeGroepId")
            } throws UserNotInGroupException()

            `when`("the medewerker is added") {
                shouldThrow<UserNotInGroupException> {
                    zaakspecifiekeAutorisatieService.addZaakspecifiekGeautoriseerdeMedewerker(
                        zaak = zaak,
                        zaakType = zaakType,
                        zaakAutorisatieGegevens = geautoriseerdeZaakAutorisatieGegevens,
                        groepId = "fakeGroepId",
                        medewerkerId = "fakeMedewerkerId"
                    )
                }

                then("no rol is added") {
                    verify(exactly = 0) { zrcClientService.createRol(any(), any()) }
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak and a medewerker with access through IAM") {
            val zaak = createZaak()
            val zaakType = createZaakType(omschrijving = "fakeZaaktypeOmschrijving")
            every {
                identityService.listActiveGroupsForBehandelaarRoleAndZaaktype("fakeZaaktypeOmschrijving")
            } returns listOf(createGroup(id = "fakeGroepId"))
            every { identityService.validateIfUserIsInGroup("fakeIamMedewerkerId", "fakeGroepId") } just runs
            every {
                identityService.listUsernamesForApplicationRoleAndZaaktype(
                    ROLE_NAME_ZAAKSPECIFIEK_GEAUTORISEERD,
                    "fakeZaaktypeOmschrijving"
                )
            } returns setOf("fakeIamMedewerkerId")

            `when`("the medewerker is added") {
                val medewerkerAlreadyZaakspecifiekGeautoriseerdException =
                    shouldThrow<MedewerkerAlreadyZaakspecifiekGeautoriseerdException> {
                        zaakspecifiekeAutorisatieService.addZaakspecifiekGeautoriseerdeMedewerker(
                            zaak = zaak,
                            zaakType = zaakType,
                            zaakAutorisatieGegevens = geautoriseerdeZaakAutorisatieGegevens,
                            groepId = "fakeGroepId",
                            medewerkerId = "fakeIamMedewerkerId"
                        )
                    }

                then("the request is refused and no rol is added") {
                    medewerkerAlreadyZaakspecifiekGeautoriseerdException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_MEDEWERKER_ALREADY_ZAAKSPECIFIEK_GEAUTORISEERD
                    verify(exactly = 0) { zrcClientService.createRol(any(), any()) }
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak and the medewerker who is its zaakbehandelaar") {
            val zaak = createZaak()
            val zaakType = createZaakType(omschrijving = "fakeZaaktypeOmschrijving")
            val behandelaarRol = createRolMedewerker(
                zaakURI = zaak.url,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeZaakbehandelaarId")
            )
            val rollen = listOf<Rol<*>>(behandelaarRol)
            every {
                identityService.listActiveGroupsForBehandelaarRoleAndZaaktype("fakeZaaktypeOmschrijving")
            } returns listOf(createGroup(id = "fakeGroepId"))
            every { identityService.validateIfUserIsInGroup("fakeZaakbehandelaarId", "fakeGroepId") } just runs
            every {
                identityService.listUsernamesForApplicationRoleAndZaaktype(
                    ROLE_NAME_ZAAKSPECIFIEK_GEAUTORISEERD,
                    "fakeZaaktypeOmschrijving"
                )
            } returns emptySet()
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(geautoriseerdZaakEigenschap)
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns listOf(behandelaarRol)
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns emptyList()

            `when`("the zaakbehandelaar is added") {
                val medewerkerAlreadyZaakspecifiekGeautoriseerdException =
                    shouldThrow<MedewerkerAlreadyZaakspecifiekGeautoriseerdException> {
                        zaakspecifiekeAutorisatieService.addZaakspecifiekGeautoriseerdeMedewerker(
                            zaak = zaak,
                            zaakType = zaakType,
                            zaakAutorisatieGegevens = geautoriseerdeZaakAutorisatieGegevens,
                            groepId = "fakeGroepId",
                            medewerkerId = "fakeZaakbehandelaarId"
                        )
                    }

                then("the request is refused and no rol is added") {
                    medewerkerAlreadyZaakspecifiekGeautoriseerdException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_MEDEWERKER_ALREADY_ZAAKSPECIFIEK_GEAUTORISEERD
                    verify(exactly = 0) { zrcClientService.createRol(any(), any()) }
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak and a medewerker who already holds the zaakspecifiek geautoriseerde medewerker rol") {
            val zaak = createZaak()
            val zaakType = createZaakType(omschrijving = "fakeZaaktypeOmschrijving")
            val geautoriseerdeMedewerkerRol = createRolMedewerker(
                zaakURI = zaak.url,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeMedewerkerId")
            )
            val rollen = listOf<Rol<*>>(geautoriseerdeMedewerkerRol)
            every {
                identityService.listActiveGroupsForBehandelaarRoleAndZaaktype("fakeZaaktypeOmschrijving")
            } returns listOf(createGroup(id = "fakeGroepId"))
            every { identityService.validateIfUserIsInGroup("fakeMedewerkerId", "fakeGroepId") } just runs
            every {
                identityService.listUsernamesForApplicationRoleAndZaaktype(
                    ROLE_NAME_ZAAKSPECIFIEK_GEAUTORISEERD,
                    "fakeZaaktypeOmschrijving"
                )
            } returns emptySet()
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(geautoriseerdZaakEigenschap)
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns emptyList()
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns listOf(geautoriseerdeMedewerkerRol)

            `when`("the medewerker is added again") {
                val medewerkerAlreadyZaakspecifiekGeautoriseerdException =
                    shouldThrow<MedewerkerAlreadyZaakspecifiekGeautoriseerdException> {
                        zaakspecifiekeAutorisatieService.addZaakspecifiekGeautoriseerdeMedewerker(
                            zaak = zaak,
                            zaakType = zaakType,
                            zaakAutorisatieGegevens = geautoriseerdeZaakAutorisatieGegevens,
                            groepId = "fakeGroepId",
                            medewerkerId = "fakeMedewerkerId"
                        )
                    }

                then("the request is refused and no second rol is added") {
                    medewerkerAlreadyZaakspecifiekGeautoriseerdException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_MEDEWERKER_ALREADY_ZAAKSPECIFIEK_GEAUTORISEERD
                    verify(exactly = 0) { zrcClientService.createRol(any(), any()) }
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak whose zaaktype lacks the zaakspecifiek geautoriseerde medewerker roltype") {
            val zaak = createZaak()
            val zaakType = createZaakType(omschrijving = "fakeZaaktypeOmschrijving")
            val rollen = emptyList<Rol<*>>()
            every {
                identityService.listActiveGroupsForBehandelaarRoleAndZaaktype("fakeZaaktypeOmschrijving")
            } returns listOf(createGroup(id = "fakeGroepId"))
            every { identityService.validateIfUserIsInGroup("fakeMedewerkerId", "fakeGroepId") } just runs
            every {
                identityService.listUsernamesForApplicationRoleAndZaaktype(
                    ROLE_NAME_ZAAKSPECIFIEK_GEAUTORISEERD,
                    "fakeZaaktypeOmschrijving"
                )
            } returns emptySet()
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(geautoriseerdZaakEigenschap)
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns emptyList()
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns emptyList()
            every { identityService.readUser("fakeMedewerkerId", any()) } returns createUser(username = "fakeMedewerkerId")
            every { zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaak.zaaktype) } returns null

            `when`("a medewerker is added") {
                val zaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException =
                    shouldThrow<ZaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException> {
                        zaakspecifiekeAutorisatieService.addZaakspecifiekGeautoriseerdeMedewerker(
                            zaak = zaak,
                            zaakType = zaakType,
                            zaakAutorisatieGegevens = geautoriseerdeZaakAutorisatieGegevens,
                            groepId = "fakeGroepId",
                            medewerkerId = "fakeMedewerkerId"
                        )
                    }

                then("the request is refused with the error code that the frontend translates and nothing is reindexed") {
                    zaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_ZAAKSPECIFIEK_GEAUTORISEERDE_MEDEWERKER_ROLTYPE_NOT_FOUND
                    verify(exactly = 0) {
                        zrcClientService.createRol(any(), any())
                        indexingService.addOrUpdateZaakWithTakenAndInformatieobjecten(any())
                    }
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak and a medewerker of a behandelaar groep without access") {
            val zaak = createZaak(identificatie = "fakeZaakIdentificatie")
            val zaakType = createZaakType(omschrijving = "fakeZaaktypeOmschrijving")
            val rollen = emptyList<Rol<*>>()
            val zaakspecifiekGeautoriseerdeMedewerkerRolType =
                createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaak.zaaktype)
            val rolSlot = slot<Rol<*>>()
            every {
                identityService.listActiveGroupsForBehandelaarRoleAndZaaktype("fakeZaaktypeOmschrijving")
            } returns listOf(createGroup(id = "fakeGroepId"))
            every { identityService.validateIfUserIsInGroup("fakeMedewerkerId", "fakeGroepId") } just runs
            every {
                identityService.listUsernamesForApplicationRoleAndZaaktype(
                    ROLE_NAME_ZAAKSPECIFIEK_GEAUTORISEERD,
                    "fakeZaaktypeOmschrijving"
                )
            } returns emptySet()
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns listOf(geautoriseerdZaakEigenschap)
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns emptyList()
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns emptyList()
            every { identityService.readUser("fakeMedewerkerId", any()) } returns createUser(
                username = "fakeMedewerkerId",
                firstName = "fakeFirstName",
                lastName = "fakeLastName"
            )
            every {
                zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaak.zaaktype)
            } returns zaakspecifiekGeautoriseerdeMedewerkerRolType
            every {
                zrcClientService.createRol(
                    capture(rolSlot),
                    "Zaakspecifiek geautoriseerde medewerker van de zaak"
                )
            } returns createRolMedewerker()
                        var isZaakLockHeldWhileReindexing = false
            every { indexingService.addOrUpdateZaakWithTakenAndInformatieobjecten(zaak.uuid) } answers {
                isZaakLockHeldWhileReindexing = zaakspecifiekeAutorisatieService.lockForZaak(zaak.uuid).isHeldByCurrentThread
            }

            `when`("the medewerker is added") {
                val addedMedewerker = zaakspecifiekeAutorisatieService.addZaakspecifiekGeautoriseerdeMedewerker(
                    zaak = zaak,
                    zaakType = zaakType,
                    zaakAutorisatieGegevens = geautoriseerdeZaakAutorisatieGegevens,
                    groepId = "fakeGroepId",
                    medewerkerId = "fakeMedewerkerId"
                )

                then("a zaakspecifiek geautoriseerde medewerker rol is added with the medewerker's name from Keycloak") {
                    addedMedewerker.username shouldBe "fakeMedewerkerId"
                    with(rolSlot.captured) {
                        roltype shouldBe zaakspecifiekGeautoriseerdeMedewerkerRolType.url
                        roltoelichting shouldBe "Zaakspecifiek geautoriseerde medewerker van de zaak"
                        with(betrokkeneIdentificatie as MedewerkerIdentificatie) {
                            identificatie shouldBe "fakeMedewerkerId"
                            voorletters shouldBe "fakeFirstName"
                            achternaam shouldBe "fakeLastName"
                        }
                    }
                }

                and("the zaak, its taken and its documenten are reindexed, so the medewerker finds them") {
                    verifyOrder {
                        zrcClientService.createRol(any(), any())
                        indexingService.addOrUpdateZaakWithTakenAndInformatieobjecten(zaak.uuid)
                    }
                }

                and("the index is updated under the lock of the zaak, so a concurrent detachment cannot be undone") {
                    isZaakLockHeldWhileReindexing shouldBe true
                }

                and("the screen events of the zaak are routed with its new readers, so the medewerker gets them at once") {
                    verifyOrder {
                        zrcClientService.createRol(any(), any())
                        zaakReadershipChanged.fire(match { it.zaakUuid == zaak.uuid })
                    }
                }
            }
        }
    }

    context("Detaching a medewerker from a zaakspecifiek geautoriseerde zaak") {
        val zaak = createZaak()
        val behandelaarRol = createRolMedewerker(
            zaakURI = zaak.url,
            medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeZaakbehandelaarId")
        )
        val geautoriseerdeMedewerkerRolType = createZaakspecifiekGeautoriseerdeMedewerkerRolType()
        val taakbehandelaarRol = createRolMedewerker(
            zaakURI = zaak.url,
            rolType = geautoriseerdeMedewerkerRolType,
            medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeTaakbehandelaarId")
        )
        val geautoriseerdeMedewerkerRol = createRolMedewerker(
            zaakURI = zaak.url,
            rolType = geautoriseerdeMedewerkerRolType,
            medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeMedewerkerId")
        )
        val duplicateGeautoriseerdeMedewerkerRol = createRolMedewerker(
            zaakURI = zaak.url,
            rolType = geautoriseerdeMedewerkerRolType,
            medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeMedewerkerId")
        )
        val rollen = listOf<Rol<*>>(
            behandelaarRol,
            taakbehandelaarRol,
            geautoriseerdeMedewerkerRol,
            duplicateGeautoriseerdeMedewerkerRol
        )

        fun stubZaakToewijzingAndOpenTaken() {
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns listOf(behandelaarRol)
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns listOf(taakbehandelaarRol, geautoriseerdeMedewerkerRol, duplicateGeautoriseerdeMedewerkerRol)
            every {
                flowableTaskService.listOpenTasksForZaak(zaak.uuid)
            } returns listOf(createTestTask(assignee = "fakeTaakbehandelaarId"))
        }

        given("a zaak that is not zaakspecifiek geautoriseerd") {
            `when`("a medewerker is detached") {
                val zaakNotZaakspecifiekGeautoriseerdException = shouldThrow<ZaakNotZaakspecifiekGeautoriseerdException> {
                    zaakspecifiekeAutorisatieService.removeZaakspecifiekGeautoriseerdeMedewerker(
                        zaak = zaak,
                        zaakAutorisatieGegevens = ZaakAutorisatieGegevens(isZaakspecifiekGeautoriseerd = false) { emptyList() },
                        medewerkerId = "fakeMedewerkerId",
                        reden = "fakeReden"
                    )
                }

                then("the request is refused with the error code that the frontend translates") {
                    zaakNotZaakspecifiekGeautoriseerdException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_ZAAK_NOT_ZAAKSPECIFIEK_GEAUTORISEERD
                }

                and("no rol is deleted") {
                    verify(exactly = 0) { zrcClientService.deleteRol(any(), any()) }
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak and its zaakbehandelaar") {
            stubZaakToewijzingAndOpenTaken()

            `when`("the zaakbehandelaar is detached") {
                val medewerkerCannotBeDetachedException = shouldThrow<MedewerkerCannotBeDetachedException> {
                    zaakspecifiekeAutorisatieService.removeZaakspecifiekGeautoriseerdeMedewerker(
                        zaak = zaak,
                        zaakAutorisatieGegevens = geautoriseerdeZaakAutorisatieGegevens,
                        medewerkerId = "fakeZaakbehandelaarId",
                        reden = "fakeReden"
                    )
                }

                then("the request is refused with the error code that the frontend translates") {
                    medewerkerCannotBeDetachedException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_MEDEWERKER_CANNOT_BE_DETACHED
                }

                and("no rol is deleted") {
                    verify(exactly = 0) { zrcClientService.deleteRol(any(), any()) }
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak and the individually authorised behandelaar of one of its open taken") {
            stubZaakToewijzingAndOpenTaken()

            `when`("the taakbehandelaar is detached") {
                val medewerkerCannotBeDetachedException = shouldThrow<MedewerkerCannotBeDetachedException> {
                    zaakspecifiekeAutorisatieService.removeZaakspecifiekGeautoriseerdeMedewerker(
                        zaak = zaak,
                        zaakAutorisatieGegevens = geautoriseerdeZaakAutorisatieGegevens,
                        medewerkerId = "fakeTaakbehandelaarId",
                        reden = "fakeReden"
                    )
                }

                then("the request is refused, so the taakbehandelaar keeps access to the zaak of their taak") {
                    medewerkerCannotBeDetachedException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_MEDEWERKER_CANNOT_BE_DETACHED
                    verify(exactly = 0) { zrcClientService.deleteRol(any(), any()) }
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak and a medewerker without a zaakspecifiek geautoriseerde medewerker rol") {
            stubZaakToewijzingAndOpenTaken()

            `when`("the medewerker is detached") {
                val medewerkerNotZaakspecifiekGeautoriseerdException =
                    shouldThrow<MedewerkerNotZaakspecifiekGeautoriseerdException> {
                        zaakspecifiekeAutorisatieService.removeZaakspecifiekGeautoriseerdeMedewerker(
                            zaak = zaak,
                            zaakAutorisatieGegevens = geautoriseerdeZaakAutorisatieGegevens,
                            medewerkerId = "fakeOtherMedewerkerId",
                            reden = "fakeReden"
                        )
                    }

                then("the request is refused with the error code that the frontend translates") {
                    medewerkerNotZaakspecifiekGeautoriseerdException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_MEDEWERKER_NOT_ZAAKSPECIFIEK_GEAUTORISEERD
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak and a medewerker who holds two zaakspecifiek geautoriseerde medewerker rollen") {
            stubZaakToewijzingAndOpenTaken()
            every { zrcClientService.deleteRol(any(), "fakeReden") } just runs
            every { indexingService.addOrUpdateZaakWithTakenAndInformatieobjecten(zaak.uuid) } just runs
            var isZaakLockHeldWhileCommitting = false
            every { indexingService.commit() } answers {
                isZaakLockHeldWhileCommitting = zaakspecifiekeAutorisatieService.lockForZaak(zaak.uuid).isHeldByCurrentThread
            }

            `when`("the medewerker is detached") {
                zaakspecifiekeAutorisatieService.removeZaakspecifiekGeautoriseerdeMedewerker(
                    zaak = zaak,
                    zaakAutorisatieGegevens = geautoriseerdeZaakAutorisatieGegevens,
                    medewerkerId = "fakeMedewerkerId",
                    reden = "fakeReden"
                )

                then("both rollen of the medewerker are deleted with the reden as audit toelichting, and no other rol") {
                    verify(exactly = 2) {
                        zrcClientService.deleteRol(match { it.identificatienummer == "fakeMedewerkerId" }, "fakeReden")
                    }
                    verify(exactly = 2) { zrcClientService.deleteRol(any(), any()) }
                }

                and("the zaak, its taken and its documenten are reindexed and committed, so the medewerker no longer finds them") {
                    verifyOrder {
                        zrcClientService.deleteRol(any(), any())
                        indexingService.addOrUpdateZaakWithTakenAndInformatieobjecten(zaak.uuid)
                        indexingService.commit()
                    }
                }

                and(
                    "the index is updated under the lock of the zaak, so a concurrent taak assignment cannot " +
                        "overwrite it with older rollen"
                ) {
                    isZaakLockHeldWhileCommitting shouldBe true
                }

                and(
                    "the readers of the zaak are noted before the rollen are deleted, so the event of the change " +
                        "still reaches the medewerker, and screen events after it no longer do"
                ) {
                    verifyOrder {
                        zaakReadershipChanged.fire(ZaakReadershipChanged(zaak.uuid, isAboutToChange = true))
                        zrcClientService.deleteRol(any(), any())
                        zaakReadershipChanged.fire(ZaakReadershipChanged(zaak.uuid))
                    }
                }
            }
        }
        given("a zaak whose marking was removed after the request read it") {
            val zaak = createZaak()
            val zaakType = createZaakType(omschrijving = "fakeZaaktypeOmschrijving")
            val rollen = emptyList<Rol<*>>()
            every {
                identityService.listActiveGroupsForBehandelaarRoleAndZaaktype("fakeZaaktypeOmschrijving")
            } returns listOf(createGroup(id = "fakeGroepId"))
            every { identityService.validateIfUserIsInGroup("fakeMedewerkerId", "fakeGroepId") } just runs
            every {
                identityService.listUsernamesForApplicationRoleAndZaaktype(
                    ROLE_NAME_ZAAKSPECIFIEK_GEAUTORISEERD,
                    "fakeZaaktypeOmschrijving"
                )
            } returns emptySet()
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns emptyList()
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns emptyList()
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns emptyList()

            `when`("a medewerker is added") {
                val zaakNotZaakspecifiekGeautoriseerdException = shouldThrow<ZaakNotZaakspecifiekGeautoriseerdException> {
                    zaakspecifiekeAutorisatieService.addZaakspecifiekGeautoriseerdeMedewerker(
                        zaak = zaak,
                        zaakType = zaakType,
                        zaakAutorisatieGegevens = geautoriseerdeZaakAutorisatieGegevens,
                        groepId = "fakeGroepId",
                        medewerkerId = "fakeMedewerkerId"
                    )
                }

                then("the request is refused and no rol is added that would return when the zaak is marked again") {
                    zaakNotZaakspecifiekGeautoriseerdException.errorCode shouldBe
                        ErrorCode.ERROR_CODE_ZAAK_NOT_ZAAKSPECIFIEK_GEAUTORISEERD
                    verify(exactly = 0) { zrcClientService.createRol(any(), any()) }
                }
            }
        }
    }

    context("Marking a zaak as zaakspecifiek geautoriseerd") {
        given("an unmarked zaak") {
            val zaak = createZaak()
            val eigenschap = createEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
            val zaakEigenschapSlot = slot<ZaakEigenschap>()
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns emptyList()
            every { ztcClientService.readEigenschap(zaak.zaaktype, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD) } returns eigenschap
            every { zrcClientService.createEigenschap(zaak.uuid, capture(zaakEigenschapSlot), "fakeReden") } returns createZaakEigenschap()
            every { flowableTaskService.listOpenTasksForZaak(zaak.uuid) } returns emptyList()
            every { indexingService.addOrUpdateZaakWithTakenAndInformatieobjecten(zaak.uuid) } just runs

            `when`("the zaak is marked") {
                zaakspecifiekeAutorisatieService.markZaakspecifiekGeautoriseerd(zaak, "fakeReden")

                then("the marking is recorded in the zaakregister, with the reden as audit explanation") {
                    with(zaakEigenschapSlot.captured) {
                        this.eigenschap shouldBe eigenschap.url
                        this.zaak shouldBe zaak.url
                        waarde shouldBe "true"
                    }
                }

                and("the zaak, its taken and its documenten are reindexed right away, in that order") {
                    verifyOrder {
                        zrcClientService.createEigenschap(zaak.uuid, any(), "fakeReden")
                        indexingService.addOrUpdateZaakWithTakenAndInformatieobjecten(zaak.uuid)
                    }
                }
            }
        }

        given("an unmarked zaak with open taken assigned to a taakbehandelaar, to the zaakbehandelaar and to a groep only") {
            val zaak = createZaak(identificatie = "fakeZaakIdentificatie")
            val behandelaarRol = createRolMedewerker(
                zaakURI = zaak.url,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeZaakbehandelaarId")
            )
            val rollen = listOf<Rol<*>>(behandelaarRol)
            val firstTaskOfTaakbehandelaar = createTestTask(id = "fakeTaskId1", assignee = "fakeTaakbehandelaarId")
            val secondTaskOfTaakbehandelaar = createTestTask(id = "fakeTaskId2", assignee = "fakeTaakbehandelaarId")
            val taskOfZaakbehandelaar = createTestTask(id = "fakeTaskId3", assignee = "fakeZaakbehandelaarId")
            val taskOfGroepOnly = createTestTask(id = "fakeTaskId4", assignee = null)
            every {
                zrcClientService.listZaakeigenschappen(zaak.uuid)
            } returnsMany listOf(emptyList(), listOf(geautoriseerdZaakEigenschap))
            every {
                ztcClientService.readEigenschap(zaak.zaaktype, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
            } returns createEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
            every { zrcClientService.createEigenschap(zaak.uuid, any(), "fakeReden") } returns createZaakEigenschap()
            every { flowableTaskService.listOpenTasksForZaak(zaak.uuid) } returns listOf(
                firstTaskOfTaakbehandelaar,
                secondTaskOfTaakbehandelaar,
                taskOfZaakbehandelaar,
                taskOfGroepOnly
            )
            every { zrcClientService.listRollen(zaak) } returns rollen
            every { zgwApiService.findGroepForZaak(zaak, rollen) } returns null
            every { zgwApiService.listBehandelaarMedewerkerRolesForZaak(zaak, rollen) } returns listOf(behandelaarRol)
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak, rollen)
            } returns emptyList()
            every { identityService.readUser("fakeTaakbehandelaarId", any()) } returns createUser(username = "fakeTaakbehandelaarId")
            every {
                zgwApiService.findZaakspecifiekGeautoriseerdeMedewerkerRoltype(zaak.zaaktype)
            } returns createZaakspecifiekGeautoriseerdeMedewerkerRolType(zaakTypeUri = zaak.zaaktype)
            every { zrcClientService.createRol(any(), any()) } returns createRolMedewerker()
            every {
                taskHistoryService.addZaakspecifiekGeautoriseerdeMedewerkerAddedEntry(
                    firstTaskOfTaakbehandelaar,
                    "fakeTaakbehandelaarId"
                )
            } just runs
            every { indexingService.addOrUpdateZaakWithTakenAndInformatieobjecten(zaak.uuid) } just runs

            `when`("the zaak is marked") {
                zaakspecifiekeAutorisatieService.markZaakspecifiekGeautoriseerd(zaak, "fakeReden")

                then("only the taakbehandelaar gets a zaakspecifiek geautoriseerde medewerker rol, and only once") {
                    verify(exactly = 1) {
                        zrcClientService.createRol(
                            any(),
                            "Zaakspecifiek geautoriseerde medewerker van de zaak"
                        )
                    }
                }

                and("the addition is recorded in the history of the first taak of that taakbehandelaar only") {
                    verify(exactly = 1) {
                        taskHistoryService.addZaakspecifiekGeautoriseerdeMedewerkerAddedEntry(any(), any())
                    }
                }

                and(
                    "the readers of the zaak are noted before the marking and forgotten right after it, so that " +
                        "the screen events during the rest of the change no longer reach the readers who lost access"
                ) {
                    verifyOrder {
                        zaakReadershipChanged.fire(ZaakReadershipChanged(zaak.uuid, isAboutToChange = true))
                        zrcClientService.createEigenschap(zaak.uuid, any(), "fakeReden")
                        zaakReadershipChanged.fire(ZaakReadershipChanged(zaak.uuid))
                        zrcClientService.createRol(any(), any())
                    }
                }
            }
        }
    }

    context("Removing the zaakspecifieke autorisatie of a zaak") {
        given("a marked zaak with two zaakspecifiek geautoriseerde medewerkers") {
            val zaak = createZaak()
            val firstGeautoriseerdeMedewerkerRol = createRolMedewerker(
                zaakURI = zaak.url,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeMedewerkerId1")
            )
            val secondGeautoriseerdeMedewerkerRol = createRolMedewerker(
                zaakURI = zaak.url,
                medewerkerIdentificatie = createMedewerkerIdentificatie(identificatie = "fakeMedewerkerId2")
            )
            val otherZaakEigenschap = createZaakEigenschap(naam = "fakeOtherEigenschapNaam")
            var isLockHeldDuringCommit = false
            every {
                zgwApiService.listZaakspecifiekGeautoriseerdeMedewerkerRolesForZaak(zaak)
            } returns listOf(firstGeautoriseerdeMedewerkerRol, secondGeautoriseerdeMedewerkerRol)
            every { zrcClientService.deleteRol(any(), "fakeReden") } just runs
            every {
                zrcClientService.listZaakeigenschappen(zaak.uuid)
            } returns listOf(geautoriseerdZaakEigenschap, otherZaakEigenschap)
            every {
                zrcClientService.deleteZaakeigenschap(zaak.uuid, geautoriseerdZaakEigenschap.uuid, "fakeReden")
            } just runs
            every { indexingService.addOrUpdateZaakWithTakenAndInformatieobjecten(zaak.uuid) } just runs
            every { indexingService.commit() } answers {
                isLockHeldDuringCommit = zaakspecifiekeAutorisatieService.lockForZaak(zaak.uuid).isHeldByCurrentThread
            }

            `when`("the zaakspecifieke autorisatie is removed") {
                zaakspecifiekeAutorisatieService.removeZaakspecifiekeAutorisatie(zaak, "fakeReden")

                then("every zaakspecifiek geautoriseerde medewerker rol is deleted before the marking, with the reden") {
                    verifyOrder {
                        zrcClientService.deleteRol(firstGeautoriseerdeMedewerkerRol, "fakeReden")
                        zrcClientService.deleteRol(secondGeautoriseerdeMedewerkerRol, "fakeReden")
                        zrcClientService.deleteZaakeigenschap(zaak.uuid, geautoriseerdZaakEigenschap.uuid, "fakeReden")
                    }
                }

                and(
                    "the readers of the zaak are noted before the change and forgotten after it, so the event of " +
                        "the change reaches the medewerkers who lose access"
                ) {
                    verifyOrder {
                        zaakReadershipChanged.fire(ZaakReadershipChanged(zaak.uuid, isAboutToChange = true))
                        zrcClientService.deleteRol(firstGeautoriseerdeMedewerkerRol, "fakeReden")
                        zrcClientService.deleteZaakeigenschap(zaak.uuid, geautoriseerdZaakEigenschap.uuid, "fakeReden")
                        zaakReadershipChanged.fire(ZaakReadershipChanged(zaak.uuid))
                    }
                }

                and("other zaakeigenschappen are kept") {
                    verify(exactly = 0) {
                        zrcClientService.deleteZaakeigenschap(zaak.uuid, otherZaakEigenschap.uuid, any())
                    }
                }

                and("the zaak, its taken and its documenten are reindexed and committed under the lock") {
                    verifyOrder {
                        zrcClientService.deleteZaakeigenschap(any(), any(), any())
                        indexingService.addOrUpdateZaakWithTakenAndInformatieobjecten(zaak.uuid)
                        indexingService.commit()
                    }
                    isLockHeldDuringCommit shouldBe true
                }
            }
        }
    }

    context("Reindexing the taken and documenten of a zaak after its behandelaar changed") {
        given("a zaakspecifiek geautoriseerde zaak") {
            val markedZaak = createZaak()
            every { indexingService.addOrUpdateTakenAndInformatieobjectenForZaak(markedZaak.uuid) } just runs

            `when`("its dependents are reindexed") {
                zaakspecifiekeAutorisatieService.reindexZaakspecifiekeAutorisatieDependents(
                    zaak = markedZaak,
                    isZaakspecifiekGeautoriseerd = true
                )

                then("its taken and documenten are reindexed so their authorisation data is not stale") {
                    verify(exactly = 1) {
                        indexingService.addOrUpdateTakenAndInformatieobjectenForZaak(markedZaak.uuid)
                    }
                }
            }
        }

        given("an ordinary zaak") {
            val zaak = createZaak()

            `when`("its dependents are reindexed") {
                zaakspecifiekeAutorisatieService.reindexZaakspecifiekeAutorisatieDependents(
                    zaak = zaak,
                    isZaakspecifiekGeautoriseerd = false
                )

                then("nothing is reindexed, because its taken and documenten carry no authorisation data") {
                    verify(exactly = 0) {
                        indexingService.addOrUpdateTakenAndInformatieobjectenForZaak(any())
                    }
                }
            }
        }
    }
})
