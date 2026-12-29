/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import io.mockk.every
import io.mockk.mockk
import jakarta.enterprise.inject.Instance
import kotlinx.coroutines.Dispatchers
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.search.converter.ZoekObjectConverter
import nl.info.zac.search.model.zoekobject.ZoekObject
import nl.info.zac.solr.SolrClientFactory
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import org.apache.solr.client.solrj.jetty.HttpJettySolrClient

internal data class ReindexSupportServiceTestContext(
    val solrClient: HttpJettySolrClient,
    val converterInstances: Instance<ZoekObjectConverter<out ZoekObject>>,
    val converterInstancesIterator: MutableIterator<ZoekObjectConverter<out ZoekObject>>,
    val zrcClientService: ZrcClientService,
    val drcClientService: DrcClientService,
    val flowableTaskService: FlowableTaskService,
    val zaakspecifiekeAutorisatieService: ZaakspecifiekeAutorisatieService,
    val reindexSupportService: ReindexSupportService
)

internal fun setupReindexSupportServiceTestContext(): ReindexSupportServiceTestContext {
    val solrClient = mockk<HttpJettySolrClient>()
    val solrClientFactory = mockk<SolrClientFactory> {
        every { createSolrClient(any()) } returns solrClient
    }

    val converterInstances = mockk<Instance<ZoekObjectConverter<out ZoekObject>>>()
    val converterInstancesIterator = mockk<MutableIterator<ZoekObjectConverter<out ZoekObject>>>()
    val zrcClientService = mockk<ZrcClientService>()
    val drcClientService = mockk<DrcClientService>()
    val flowableTaskService = mockk<FlowableTaskService>()
    val zaakspecifiekeAutorisatieService = mockk<ZaakspecifiekeAutorisatieService>()

    val reindexSupportService = ReindexSupportService(
        converterInstances = converterInstances,
        zrcClientService = zrcClientService,
        drcClientService = drcClientService,
        flowableTaskService = flowableTaskService,
        zaakspecifiekeAutorisatieService = zaakspecifiekeAutorisatieService,
        solrClientFactory = solrClientFactory,
        dispatcher = Dispatchers.IO
    )

    return ReindexSupportServiceTestContext(
        solrClient,
        converterInstances,
        converterInstancesIterator,
        zrcClientService,
        drcClientService,
        flowableTaskService,
        zaakspecifiekeAutorisatieService,
        reindexSupportService
    )
}
