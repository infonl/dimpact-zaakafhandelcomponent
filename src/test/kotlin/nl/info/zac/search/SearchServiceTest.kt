/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.search

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldInclude
import io.kotest.matchers.string.shouldNotInclude
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkObject
import jakarta.enterprise.inject.Instance
import nl.info.client.pabc.ROLE_NAME_ZAAKSPECIFIEK_GEAUTORISEERD
import nl.info.zac.app.search.model.createZoekParameters
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.policy.PolicyService
import nl.info.zac.search.model.DatumVeld
import nl.info.zac.search.model.FilterParameters
import nl.info.zac.search.model.FilterVeld
import nl.info.zac.search.model.SorteerVeld
import nl.info.zac.search.model.ZoekVeld
import nl.info.zac.search.model.zoekobject.DocumentZoekObject
import nl.info.zac.search.model.zoekobject.TaakZoekObject
import nl.info.zac.search.model.zoekobject.ZaakZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.shared.model.SorteerRichting
import nl.info.zac.solr.SolrClientFactory
import nl.info.zac.time.DateRange
import org.apache.solr.client.solrj.SolrRequest
import org.apache.solr.client.solrj.beans.DocumentObjectBinder
import org.apache.solr.client.solrj.jetty.HttpJettySolrClient
import org.apache.solr.client.solrj.response.QueryResponse
import org.apache.solr.common.SolrDocument
import org.apache.solr.common.SolrDocumentList
import org.apache.solr.common.params.SolrParams
import java.time.LocalDate
import java.util.EnumMap

@Suppress("LargeClass")
class SearchServiceTest : BehaviorSpec({
    val solrClient = mockk<HttpJettySolrClient>()
    val solrClientFactory = mockk<SolrClientFactory> {
        every { createSolrClient(any()) } returns solrClient
    }
    val loggedInUserInstance = mockk<Instance<LoggedInUser>>()
    val policyService = mockk<PolicyService>()
    val leesrollen = setOf("raadpleger", "behandelaar", "coordinator", "recordmanager", "beheerder")
    val zoekService = SearchService(
        loggedInUserInstance = loggedInUserInstance,
        policyService = policyService,
        solrClientFactory = solrClientFactory
    )

    beforeSpec {
        mockkObject(DocumentObjectBinder.INSTANCE)
    }

    afterSpec {
        unmockkObject(DocumentObjectBinder.INSTANCE)
    }

    afterEach {
        checkUnnecessaryStub()
    }

    given("A logged-in user authorised for all zaaktypes and two objects of type ZAAK in the search index") {
        val zaakDescriptionSearchField = "fakeZaak-Description"
        val behandelaarFilterValue1 = "fakeBehandelaarFilterValue1"
        val behandelaarFilterValue2 = "fakeBehandelaarFilterValue2"
        val zaakType1 = "fakeZaaktype1"
        val zaakType2 = "fakeZaaktype2"
        val queryResponse = mockk<QueryResponse>()
        val solrDocumentList = mockk<SolrDocumentList>()
        val solrDocument1 = mockk<SolrDocument>()
        val solrDocument2 = mockk<SolrDocument>()
        val zaakZoekObject1 = mockk<ZaakZoekObject>()
        val zaakZoekObject2 = mockk<ZaakZoekObject>()
        val solrParamsSlot = slot<SolrParams>()
        val loggedInUser = createLoggedInUser(
            applicationRolesPerZaaktype = mapOf(
                zaakType1 to setOf("behandelaar"),
                zaakType2 to setOf("raadpleger")
            )
        )

        every { loggedInUserInstance.get() } returns loggedInUser
        every { policyService.readLeesrollen() } returns leesrollen
        every { solrClient.query(capture(solrParamsSlot), SolrRequest.METHOD.POST) } returns queryResponse
        every { queryResponse.results } returns solrDocumentList
        every { solrDocumentList.size } returns 2
        every { solrDocumentList.iterator() } returns listOf(
            solrDocument1,
            solrDocument2
        ).iterator() as MutableIterator<SolrDocument>
        every { solrDocument1["type"] } returns "ZAAK"
        every { solrDocument2["type"] } returns "ZAAK"
        every { DocumentObjectBinder.INSTANCE.getBean(ZaakZoekObject::class.java, solrDocument1) } returns zaakZoekObject1
        every { DocumentObjectBinder.INSTANCE.getBean(ZaakZoekObject::class.java, solrDocument2) } returns zaakZoekObject2
        every { solrDocumentList.numFound } returns 2
        every { queryResponse.facetFields } returns emptyList()

        `when`("searching for all documents of type ZAAK for a specific behandelaar and zaaktypen") {
            val zaakSearchStartDate = LocalDate.of(2000, 1, 1)
            val zaakSearchEndDate = LocalDate.of(2000, 2, 1)
            val zaakSearchDateRange = DateRange.Between(zaakSearchStartDate, zaakSearchEndDate)
            val zoekResultaat = zoekService.search(
                createZoekParameters(
                    zoekObjectType = ZoekObjectType.ZAAK,
                    datums = EnumMap<DatumVeld, DateRange>(DatumVeld::class.java).apply {
                        put(DatumVeld.STARTDATUM, zaakSearchDateRange)
                    }
                ).apply {
                    addFilter(
                        FilterVeld.BEHANDELAAR,
                        FilterParameters(listOf(behandelaarFilterValue1, behandelaarFilterValue2), false)
                    )
                    addFilter(FilterVeld.ZAAKTYPE, FilterParameters(listOf(zaakType1, zaakType2), false))
                    addZoekVeld(ZoekVeld.ZAAK_OMSCHRIJVING, zaakDescriptionSearchField)
                }
            )

            then("it should return a zoekresultaat containing the two zaak zoek objecten") {
                with(zoekResultaat) {
                    count shouldBe 2
                    with(items) {
                        size shouldBe 2
                        items[0] shouldBe zaakZoekObject1
                        items[1] shouldBe zaakZoekObject2
                    }
                }
                with(solrParamsSlot.captured) {
                    get("q") shouldBe "*:*"
                    getParams("fq") shouldBe arrayOf(
                        "{!terms f=zaaktypeOmschrijving separator='\n'}$zaakType1\n$zaakType2",
                        "-({!terms f=zaaktypeOmschrijving separator='\n' v=\$zaaktypenZonderZaakspecifiekGeautoriseerd} " +
                            "AND zaakspecifiekGeautoriseerd:true AND -zaakGeautoriseerdeMedewerkers:\"fakeUsername\")",
                        "type:ZAAK",
                        "(zaak_omschrijving:(fakeZaak\\-Description) OR (" +
                            "(zaak_omschrijving:fakezaak OR zaak_omschrijving_rev:*fakezaak*) AND " +
                            "(zaak_omschrijving:description OR zaak_omschrijving_rev:*description*)))",
                        "startdatum:[1999-12-31T23:00:00Z TO 2000-02-01T23:00:00Z}",
                        """{!tag=ZAAKTYPE}zaaktypeOmschrijving:("$zaakType1" OR "$zaakType2")""",
                        """{!tag=BEHANDELAAR}behandelaarNaam:("$behandelaarFilterValue1" OR "$behandelaarFilterValue2")"""
                    )
                    get("zaaktypenZonderZaakspecifiekGeautoriseerd") shouldBe "$zaakType1\n$zaakType2"
                    get("facet") shouldBe "true"
                    get("facet.mincount") shouldBe "1"
                    get("facet.missing") shouldBe "true"
                    getParams("facet.field") shouldBe arrayOf(
                        "{!ex=ZAAKTYPE}zaaktypeOmschrijving",
                        "{!ex=BEHANDELAAR}behandelaarNaam",
                        "{!ex=GROEP}groepNaam",
                        "{!ex=ZAAK_STATUS}zaak_statustypeOmschrijving",
                        "{!ex=ZAAK_RESULTAAT}zaak_resultaattypeOmschrijving",
                        "{!ex=ZAAK_INDICATIES}zaak_indicaties",
                        "{!ex=ZAAK_COMMUNICATIEKANAAL}zaak_communicatiekanaal",
                        "{!ex=ZAAK_VERTROUWELIJKHEIDAANDUIDING}zaak_vertrouwelijkheidaanduiding",
                        "{!ex=ZAAK_ARCHIEF_NOMINATIE}zaak_archiefNominatie"
                    )
                    get("q.op") shouldBe "AND"
                    get("rows") shouldBe "0"
                    get("start") shouldBe "0"
                    get("sort") shouldBe "created asc,zaak_identificatie desc,id desc"
                }
            }
        }
    }

    given("A logged-in user authorised for a zaaktype and one object of type TAAK in the search index") {
        val zaakType1 = "fakeZaaktype1"
        val queryResponse = mockk<QueryResponse>()
        val solrDocumentList = mockk<SolrDocumentList>()
        val solrDocument1 = mockk<SolrDocument>()
        val taakZoekObject1 = mockk<TaakZoekObject>()
        val solrParamsSlot = slot<SolrParams>()
        val loggedInUser = createLoggedInUser(
            applicationRolesPerZaaktype = mapOf(
                zaakType1 to setOf("behandelaar")
            )
        )

        every { loggedInUserInstance.get() } returns loggedInUser
        every { policyService.readLeesrollen() } returns leesrollen
        every { solrClient.query(capture(solrParamsSlot), SolrRequest.METHOD.POST) } returns queryResponse
        every { queryResponse.results } returns solrDocumentList
        every { solrDocumentList.size } returns 1
        every {
            solrDocumentList.iterator()
        } returns listOf(solrDocument1).iterator() as MutableIterator<SolrDocument>
        every { solrDocument1["type"] } returns "TAAK"
        every { DocumentObjectBinder.INSTANCE.getBean(TaakZoekObject::class.java, solrDocument1) } returns taakZoekObject1
        every { solrDocumentList.numFound } returns 1
        every { queryResponse.facetFields } returns emptyList()

        `when`("searching for all documents of type TAAK with a specific filter") {
            val zaakSearchStartDate = LocalDate.of(2000, 1, 1)
            val zaakSearchEndDate = LocalDate.of(2000, 2, 1)
            val zaakSearchDateRange = DateRange.Between(zaakSearchStartDate, zaakSearchEndDate)
            val zoekResultaat = zoekService.search(
                createZoekParameters(
                    zoekObjectType = ZoekObjectType.TAAK,
                    datums = EnumMap<DatumVeld, DateRange>(DatumVeld::class.java).apply {
                        put(DatumVeld.STARTDATUM, zaakSearchDateRange)
                    }
                ).apply {
                    addDatum(DatumVeld.STARTDATUM, zaakSearchDateRange)
                    addFilter(FilterVeld.ZAAKTYPE, FilterParameters(listOf(zaakType1), false))
                }
            )

            then("it should return a zoekresultaat containing a taak zoek object") {
                with(zoekResultaat) {
                    count shouldBe 1
                    with(items) {
                        size shouldBe 1
                        items[0] shouldBe taakZoekObject1
                    }
                }
                with(solrParamsSlot.captured) {
                    get("q") shouldBe "*:*"
                    getParams("fq") shouldBe arrayOf(
                        "{!terms f=zaaktypeOmschrijving separator='\n'}$zaakType1",
                        "-({!terms f=zaaktypeOmschrijving separator='\n' v=\$zaaktypenZonderZaakspecifiekGeautoriseerd} " +
                            "AND zaakspecifiekGeautoriseerd:true AND -zaakGeautoriseerdeMedewerkers:\"fakeUsername\")",
                        "type:TAAK",
                        "startdatum:[1999-12-31T23:00:00Z TO 2000-02-01T23:00:00Z}",
                        """{!tag=ZAAKTYPE}zaaktypeOmschrijving:("$zaakType1")"""
                    )
                    get("zaaktypenZonderZaakspecifiekGeautoriseerd") shouldBe "$zaakType1"
                    get("facet") shouldBe "true"
                    get("facet.mincount") shouldBe "1"
                    get("facet.missing") shouldBe "true"
                    getParams("facet.field") shouldBe arrayOf(
                        "{!ex=ZAAKTYPE}zaaktypeOmschrijving",
                        "{!ex=BEHANDELAAR}behandelaarNaam",
                        "{!ex=GROEP}groepNaam",
                        "{!ex=TAAK_NAAM}taak_naam",
                        "{!ex=TAAK_STATUS}taak_status"
                    )
                    get("q.op") shouldBe "AND"
                    get("rows") shouldBe "0"
                    get("start") shouldBe "0"
                    get("sort") shouldBe "created asc,zaak_identificatie desc,id desc"
                }
            }
        }
    }

    given("A logged-in user authorised for a zaaktype and one object of type DOCUMENT in the search index") {
        val zaakType1 = "fakeZaaktype1"
        val queryResponse = mockk<QueryResponse>()
        val solrDocumentList = mockk<SolrDocumentList>()
        val solrDocument1 = mockk<SolrDocument>()
        val documentZoekObject1 = mockk<DocumentZoekObject>()
        val solrParamsSlot = slot<SolrParams>()
        val loggedInUser = createLoggedInUser(
            applicationRolesPerZaaktype = mapOf(
                zaakType1 to setOf("behandelaar")
            )
        )
        every { loggedInUserInstance.get() } returns loggedInUser
        every { policyService.readLeesrollen() } returns leesrollen
        every { solrClient.query(capture(solrParamsSlot), SolrRequest.METHOD.POST) } returns queryResponse
        every { queryResponse.results } returns solrDocumentList
        every { solrDocumentList.size } returns 1
        every {
            solrDocumentList.iterator()
        } returns listOf(solrDocument1).iterator() as MutableIterator<SolrDocument>
        every { solrDocument1["type"] } returns "DOCUMENT"
        every { DocumentObjectBinder.INSTANCE.getBean(DocumentZoekObject::class.java, solrDocument1) } returns documentZoekObject1
        every { solrDocumentList.numFound } returns 1
        every { queryResponse.facetFields } returns emptyList()

        `when`("searching for all documents of type DOCUMENT with a sort field and sort direction") {
            val zoekResultaat = zoekService.search(
                createZoekParameters(
                    zoekObjectType = ZoekObjectType.DOCUMENT,
                    sorteerVeld = SorteerVeld.INFORMATIEOBJECT_TITEL,
                    sorteerRichting = SorteerRichting.DESCENDING
                )
            )

            then("it should return a zoekresultaat containing a document zoek object with the correct sorting") {
                with(zoekResultaat) {
                    count shouldBe 1
                    with(items) {
                        size shouldBe 1
                        items[0] shouldBe documentZoekObject1
                    }
                }
                with(solrParamsSlot.captured) {
                    get("q") shouldBe "*:*"
                    getParams("fq") shouldBe arrayOf(
                        "{!terms f=zaaktypeOmschrijving separator='\n'}$zaakType1",
                        "-({!terms f=zaaktypeOmschrijving separator='\n' v=\$zaaktypenZonderZaakspecifiekGeautoriseerd} " +
                            "AND zaakspecifiekGeautoriseerd:true AND -zaakGeautoriseerdeMedewerkers:\"fakeUsername\")",
                        "type:DOCUMENT"
                    )
                    get("zaaktypenZonderZaakspecifiekGeautoriseerd") shouldBe "$zaakType1"
                    get("facet") shouldBe "true"
                    get("facet.mincount") shouldBe "1"
                    get("facet.missing") shouldBe "true"
                    getParams("facet.field") shouldBe arrayOf(
                        "{!ex=ZAAKTYPE}zaaktypeOmschrijving",
                        "{!ex=DOCUMENT_STATUS}informatieobject_status",
                        "{!ex=DOCUMENT_TYPE}informatieobject_documentType",
                        "{!ex=DOCUMENT_VERGRENDELD_DOOR}informatieobject_vergrendeldDoorNaam",
                        "{!ex=DOCUMENT_INDICATIES}informatieobject_indicaties"
                    )
                    get("q.op") shouldBe "AND"
                    get("rows") shouldBe "0"
                    get("start") shouldBe "0"
                    get("sort") shouldBe "informatieobject_titel_sort desc,created desc,zaak_identificatie desc,id desc"
                }
            }
        }
    }

    given("A PABC-enabled user with per-zaaktype roles and one object of type TAAK in the search index") {
        val zaakType1 = "fakeZaaktype1"
        val queryResponse = mockk<QueryResponse>()
        val solrDocumentList = mockk<SolrDocumentList>()
        val solrDocument1 = mockk<SolrDocument>()
        val taakZoekObject1 = mockk<TaakZoekObject>()
        val solrParamsSlot = slot<SolrParams>()
        val loggedInUser = createLoggedInUser(
            applicationRolesPerZaaktype = mapOf(
                zaakType1 to setOf("behandelaar", "raadpleger")
            )
        )

        every { loggedInUserInstance.get() } returns loggedInUser
        every { policyService.readLeesrollen() } returns leesrollen

        every { solrClient.query(capture(solrParamsSlot), SolrRequest.METHOD.POST) } returns queryResponse
        every { queryResponse.results } returns solrDocumentList
        every { solrDocumentList.size } returns 1
        every { solrDocumentList.iterator() } returns
            listOf(solrDocument1).iterator() as MutableIterator<SolrDocument>
        every { solrDocument1["type"] } returns "TAAK"
        every { DocumentObjectBinder.INSTANCE.getBean(TaakZoekObject::class.java, solrDocument1) } returns taakZoekObject1
        every { solrDocumentList.numFound } returns 1
        every { queryResponse.facetFields } returns emptyList()

        `when`("searching for all documents of type TAAK with a specific filter") {
            val zaakSearchStartDate = LocalDate.of(2000, 1, 1)
            val zaakSearchEndDate = LocalDate.of(2000, 2, 1)
            val zaakSearchDateRange = DateRange.Between(zaakSearchStartDate, zaakSearchEndDate)
            val zoekResultaat = zoekService.search(
                createZoekParameters(
                    zoekObjectType = ZoekObjectType.TAAK,
                    datums = EnumMap<DatumVeld, DateRange>(DatumVeld::class.java).apply {
                        put(DatumVeld.STARTDATUM, zaakSearchDateRange)
                    }
                ).apply {
                    addDatum(DatumVeld.STARTDATUM, zaakSearchDateRange)
                    addFilter(FilterVeld.ZAAKTYPE, FilterParameters(listOf(zaakType1), false))
                }
            )

            then("it should return a zoekresultaat containing a taak zoek object and filter using zaaktypen") {
                with(zoekResultaat) {
                    count shouldBe 1
                    with(items) {
                        size shouldBe 1
                        items[0] shouldBe taakZoekObject1
                    }
                }


                with(solrParamsSlot.captured) {
                    get("q") shouldBe "*:*"
                    getParams("fq") shouldBe arrayOf(
                        "{!terms f=zaaktypeOmschrijving separator='\n'}$zaakType1",
                        "-({!terms f=zaaktypeOmschrijving separator='\n' v=\$zaaktypenZonderZaakspecifiekGeautoriseerd} " +
                            "AND zaakspecifiekGeautoriseerd:true AND -zaakGeautoriseerdeMedewerkers:\"fakeUsername\")",
                        "type:TAAK",
                        "startdatum:[1999-12-31T23:00:00Z TO 2000-02-01T23:00:00Z}",
                        """{!tag=ZAAKTYPE}zaaktypeOmschrijving:("$zaakType1")"""
                    )
                    get("zaaktypenZonderZaakspecifiekGeautoriseerd") shouldBe "$zaakType1"
                    get("facet") shouldBe "true"
                    get("facet.mincount") shouldBe "1"
                    get("facet.missing") shouldBe "true"
                    getParams("facet.field") shouldBe arrayOf(
                        "{!ex=ZAAKTYPE}zaaktypeOmschrijving",
                        "{!ex=BEHANDELAAR}behandelaarNaam",
                        "{!ex=GROEP}groepNaam",
                        "{!ex=TAAK_NAAM}taak_naam",
                        "{!ex=TAAK_STATUS}taak_status"
                    )
                    get("q.op") shouldBe "AND"
                    get("rows") shouldBe "0"
                    get("start") shouldBe "0"
                    get("sort") shouldBe "created asc,zaak_identificatie desc,id desc"
                }
            }
        }
    }

    given("A users sorts") {
        val queryResponse = mockk<QueryResponse>()
        val solrDocumentList = mockk<SolrDocumentList>()
        val solrDocument1 = mockk<SolrDocument>()
        val solrDocument2 = mockk<SolrDocument>()
        val zaakZoekObject1 = mockk<ZaakZoekObject>()
        val zaakZoekObject2 = mockk<ZaakZoekObject>()
        val solrParamsSlot = slot<SolrParams>()
        val loggedInUser = createLoggedInUser()

        every { loggedInUserInstance.get() } returns loggedInUser
        every { policyService.readLeesrollen() } returns leesrollen
        every { solrClient.query(capture(solrParamsSlot), SolrRequest.METHOD.POST) } returns queryResponse
        every { queryResponse.results } returns solrDocumentList
        every { solrDocumentList.size } returns 2
        every { solrDocumentList.iterator() } returns listOf(
            solrDocument1,
            solrDocument2
        ).iterator() as MutableIterator<SolrDocument>
        every { solrDocument1["type"] } returns "ZAAK"
        every { solrDocument2["type"] } returns "ZAAK"
        every { DocumentObjectBinder.INSTANCE.getBean(ZaakZoekObject::class.java, solrDocument1) } returns zaakZoekObject1
        every { DocumentObjectBinder.INSTANCE.getBean(ZaakZoekObject::class.java, solrDocument2) } returns zaakZoekObject2
        every { solrDocumentList.numFound } returns 2
        every { queryResponse.facetFields } returns emptyList()

        `when`("searching ${SorteerRichting.ASCENDING.value}") {
            zoekService.search(
                createZoekParameters(
                    zoekObjectType = ZoekObjectType.ZAAK,
                    sorteerRichting = SorteerRichting.ASCENDING,
                    sorteerVeld = SorteerVeld.ZAAK_STATUS
                )
            )

            then("it should add the correct sort to the query") {
                with(solrParamsSlot.captured) {
                    get("sort") shouldInclude "zaak_statustypeOmschrijving asc"
                }
            }
        }

        `when`("searching ${SorteerRichting.DESCENDING.value}") {
            zoekService.search(
                createZoekParameters(
                    zoekObjectType = ZoekObjectType.ZAAK,
                    sorteerRichting = SorteerRichting.DESCENDING,
                    sorteerVeld = SorteerVeld.ZAAK_STATUS
                )
            )

            then("it should add the correct sort to the query") {
                with(solrParamsSlot.captured) {
                    get("sort") shouldInclude "zaak_statustypeOmschrijving desc"
                }
            }
        }

        `when`("searching ${SorteerRichting.NONE.value}") {
            zoekService.search(
                createZoekParameters(
                    zoekObjectType = ZoekObjectType.ZAAK,
                    sorteerRichting = SorteerRichting.NONE,
                    sorteerVeld = SorteerVeld.ZAAK_STATUS
                )
            )

            then("it should not add a sort to the query") {
                with(solrParamsSlot.captured) {
                    get("sort") shouldNotInclude "zaak_statustypeOmschrijving"
                }
            }
        }

        `when`("searching ${SorteerRichting.NONE.value} on ${SorteerVeld.ZAAK_IDENTIFICATIE}") {
            zoekService.search(
                createZoekParameters(
                    zoekObjectType = ZoekObjectType.ZAAK,
                    sorteerRichting = SorteerRichting.NONE,
                    sorteerVeld = SorteerVeld.ZAAK_IDENTIFICATIE
                )
            )

            then("it should sort in the default order, including the zaak identificatie") {
                with(solrParamsSlot.captured) {
                    get("sort") shouldBe "created desc,zaak_identificatie desc,id desc"
                }
            }
        }

        `when`("searching ${SorteerRichting.NONE.value} on ${SorteerVeld.CREATED}") {
            zoekService.search(
                createZoekParameters(
                    zoekObjectType = ZoekObjectType.ZAAK,
                    sorteerRichting = SorteerRichting.NONE,
                    sorteerVeld = SorteerVeld.CREATED
                )
            )

            then("it should sort in the default order, including the creation date") {
                with(solrParamsSlot.captured) {
                    get("sort") shouldBe "created desc,zaak_identificatie desc,id desc"
                }
            }
        }
    }

    given("A user searches a text in a search field") {
        val queryResponse = mockk<QueryResponse>()
        val solrDocumentList = mockk<SolrDocumentList>()
        val solrParamsSlot = slot<SolrParams>()

        every { loggedInUserInstance.get() } returns createLoggedInUser()
        every { policyService.readLeesrollen() } returns leesrollen
        every { solrClient.query(capture(solrParamsSlot), SolrRequest.METHOD.POST) } returns queryResponse
        every { queryResponse.results } returns solrDocumentList
        every { solrDocumentList.size } returns 0
        every { solrDocumentList.iterator() } returns mutableListOf<SolrDocument>().iterator()
        every { solrDocumentList.numFound } returns 0
        every { queryResponse.facetFields } returns emptyList()

        `when`("the field is the free-text field that holds all text") {
            zoekService.search(
                createZoekParameters(zoekObjectType = ZoekObjectType.ZAAK).apply {
                    addZoekVeld(ZoekVeld.ALLE, "Regressie")
                }
            )

            then("each word also matches as part of a word in the unstemmed copy of all text") {
                solrParamsSlot.captured.getParams("fq").toList() shouldContain
                    "(text:(Regressie) OR ((text:regressie OR text_rev:*regressie*)))"
            }
        }

        `when`("the field holds whole values, such as the identificatie of an initiator") {
            zoekService.search(
                createZoekParameters(zoekObjectType = ZoekObjectType.ZAAK).apply {
                    addZoekVeld(ZoekVeld.ZAAK_INITIATOR, "fakeInitiator")
                }
            )

            then("only the whole value matches") {
                solrParamsSlot.captured.getParams("fq").toList() shouldContain
                    "zaak_initiatorIdentificatie:(fakeInitiator)"
            }
        }

        `when`("the text of a free-text field holds no letters or digits") {
            zoekService.search(
                createZoekParameters(zoekObjectType = ZoekObjectType.ZAAK).apply {
                    addZoekVeld(ZoekVeld.ZAAK_OMSCHRIJVING, "-")
                }
            )

            then("only whole words match, because there is no word to match as part of a word") {
                solrParamsSlot.captured.getParams("fq").toList() shouldContain "zaak_omschrijving:(\\-)"
            }
        }
    }

    given("A logged-in user who holds the zaakspecifiek_geautoriseerd role for one zaaktype but not another") {
        val zaaktypeWithFlag = "fakeZaaktypeWithFlag"
        val zaaktypeWithoutFlag = "fakeZaaktypeWithoutFlag"
        val queryResponse = mockk<QueryResponse>()
        val solrDocumentList = mockk<SolrDocumentList>()
        val solrParamsSlot = slot<SolrParams>()
        val loggedInUser = createLoggedInUser(
            applicationRolesPerZaaktype = mapOf(
                zaaktypeWithFlag to setOf("behandelaar", ROLE_NAME_ZAAKSPECIFIEK_GEAUTORISEERD),
                zaaktypeWithoutFlag to setOf("behandelaar")
            )
        )

        every { loggedInUserInstance.get() } returns loggedInUser
        every { policyService.readLeesrollen() } returns leesrollen
        every { solrClient.query(capture(solrParamsSlot), SolrRequest.METHOD.POST) } returns queryResponse
        every { queryResponse.results } returns solrDocumentList
        every { solrDocumentList.size } returns 0
        every { solrDocumentList.size } returns 0
        every { solrDocumentList.iterator() } returns mutableListOf<SolrDocument>().iterator()
        every { solrDocumentList.numFound } returns 0
        every { queryResponse.facetFields } returns emptyList()

        `when`("searching for all documents of type ZAAK") {
            zoekService.search(createZoekParameters(zoekObjectType = ZoekObjectType.ZAAK))

            then("only the zaaktype without the flag is excluded from zaakspecifiek geautoriseerde results") {
                with(solrParamsSlot.captured) {
                    getParams("fq") shouldBe arrayOf(
                        "{!terms f=zaaktypeOmschrijving separator='\n'}$zaaktypeWithFlag\n$zaaktypeWithoutFlag",
                        "-({!terms f=zaaktypeOmschrijving separator='\n' v=\$zaaktypenZonderZaakspecifiekGeautoriseerd} " +
                            "AND zaakspecifiekGeautoriseerd:true AND -zaakGeautoriseerdeMedewerkers:\"fakeUsername\")",
                        "type:ZAAK"
                    )
                    get("zaaktypenZonderZaakspecifiekGeautoriseerd") shouldBe "$zaaktypeWithoutFlag"
                }
            }
        }
    }

    given("A logged-in user who holds the zaakspecifiek_geautoriseerd role for every allowed zaaktype") {
        val zaaktype1 = "fakeZaaktype1"
        val zaaktype2 = "fakeZaaktype2"
        val queryResponse = mockk<QueryResponse>()
        val solrDocumentList = mockk<SolrDocumentList>()
        val solrParamsSlot = slot<SolrParams>()
        val loggedInUser = createLoggedInUser(
            applicationRolesPerZaaktype = mapOf(
                zaaktype1 to setOf("behandelaar", ROLE_NAME_ZAAKSPECIFIEK_GEAUTORISEERD),
                zaaktype2 to setOf("behandelaar", ROLE_NAME_ZAAKSPECIFIEK_GEAUTORISEERD)
            )
        )

        every { loggedInUserInstance.get() } returns loggedInUser
        every { policyService.readLeesrollen() } returns leesrollen
        every { solrClient.query(capture(solrParamsSlot), SolrRequest.METHOD.POST) } returns queryResponse
        every { queryResponse.results } returns solrDocumentList
        every { solrDocumentList.size } returns 0
        every { solrDocumentList.size } returns 0
        every { solrDocumentList.iterator() } returns mutableListOf<SolrDocument>().iterator()
        every { solrDocumentList.numFound } returns 0
        every { queryResponse.facetFields } returns emptyList()

        `when`("searching for all documents of type ZAAK") {
            zoekService.search(createZoekParameters(zoekObjectType = ZoekObjectType.ZAAK))

            then("no zaakspecifiek geautoriseerd exclusion filter is added") {
                with(solrParamsSlot.captured) {
                    getParams("fq") shouldBe arrayOf(
                        "{!terms f=zaaktypeOmschrijving separator='\n'}$zaaktype1\n$zaaktype2",
                        "type:ZAAK"
                    )
                }
            }
        }
    }

    given("A logged-in user who holds the zaakspecifiek_geautoriseerd role as an overall role") {
        val zaaktypeWithoutFlag = "fakeZaaktypeWithoutFlag"
        val queryResponse = mockk<QueryResponse>()
        val solrDocumentList = mockk<SolrDocumentList>()
        val solrParamsSlot = slot<SolrParams>()
        val loggedInUser = createLoggedInUser(
            applicationRolesPerZaaktype = mapOf(
                zaaktypeWithoutFlag to setOf("behandelaar")
            ),
            overallRoles = setOf(ROLE_NAME_ZAAKSPECIFIEK_GEAUTORISEERD)
        )

        every { loggedInUserInstance.get() } returns loggedInUser
        every { policyService.readLeesrollen() } returns leesrollen
        every { solrClient.query(capture(solrParamsSlot), SolrRequest.METHOD.POST) } returns queryResponse
        every { queryResponse.results } returns solrDocumentList
        every { solrDocumentList.size } returns 0
        every { solrDocumentList.size } returns 0
        every { solrDocumentList.iterator() } returns mutableListOf<SolrDocument>().iterator()
        every { solrDocumentList.numFound } returns 0
        every { queryResponse.facetFields } returns emptyList()

        `when`("searching for all documents of type ZAAK") {
            zoekService.search(createZoekParameters(zoekObjectType = ZoekObjectType.ZAAK))

            then("no zaakspecifiek geautoriseerd exclusion filter is added, consistent with OPA granting the flag for every zaaktype") {
                with(solrParamsSlot.captured) {
                    getParams("fq") shouldBe arrayOf(
                        "{!terms f=zaaktypeOmschrijving separator='\n'}$zaaktypeWithoutFlag",
                        "type:ZAAK"
                    )
                }
            }
        }
    }

    given("A logged-in user who holds no zaakspecifiek_geautoriseerd role for the zaaktype they may see") {
        val zaaktypeWithoutFlag = "fakeZaaktypeWithoutFlag"
        val queryResponse = mockk<QueryResponse>()
        val solrDocumentList = mockk<SolrDocumentList>()
        val solrParamsSlot = slot<SolrParams>()
        val loggedInUser = createLoggedInUser(
            username = "fakeBehandelaarId",
            applicationRolesPerZaaktype = mapOf(zaaktypeWithoutFlag to setOf("behandelaar"))
        )

        every { loggedInUserInstance.get() } returns loggedInUser
        every { policyService.readLeesrollen() } returns leesrollen
        every { solrClient.query(capture(solrParamsSlot), SolrRequest.METHOD.POST) } returns queryResponse
        every { queryResponse.results } returns solrDocumentList
        every { solrDocumentList.size } returns 0
        every { solrDocumentList.size } returns 0
        every { solrDocumentList.iterator() } returns mutableListOf<SolrDocument>().iterator()
        every { solrDocumentList.numFound } returns 0
        every { queryResponse.facetFields } returns emptyList()

        `when`("searching for all documents of type ZAAK") {
            zoekService.search(createZoekParameters(zoekObjectType = ZoekObjectType.ZAAK))

            then("rows of which that user is the zaak behandelaar are exempted from the exclusion") {
                with(solrParamsSlot.captured) {
                    getParams("fq") shouldBe arrayOf(
                        "{!terms f=zaaktypeOmschrijving separator='\n'}$zaaktypeWithoutFlag",
                        "-({!terms f=zaaktypeOmschrijving separator='\n' v=\$zaaktypenZonderZaakspecifiekGeautoriseerd} " +
                            "AND zaakspecifiekGeautoriseerd:true AND -zaakGeautoriseerdeMedewerkers:\"fakeBehandelaarId\")",
                        "type:ZAAK"
                    )
                    get("zaaktypenZonderZaakspecifiekGeautoriseerd") shouldBe "$zaaktypeWithoutFlag"
                }
            }
        }
    }
})
