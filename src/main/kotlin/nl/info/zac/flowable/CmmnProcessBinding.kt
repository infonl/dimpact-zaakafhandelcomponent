/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.generated.ZaakType
import nl.info.zac.admin.ZaaktypeConfigurationService
import nl.info.zac.admin.model.ProcessEngine
import nl.info.zac.flowable.cmmn.CmmnService
import nl.info.zac.healthcheck.HealthCheckService
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.net.URI
import java.util.UUID

@ApplicationScoped
@NoArgConstructor
@AllOpen
class CmmnProcessBinding @Inject constructor(
    private val cmmnService: CmmnService,
    private val healthCheckService: HealthCheckService,
    private val ztcClientService: ZtcClientService,
    private val zaaktypeConfigurationService: ZaaktypeConfigurationService
) : ProcessBinding {
    override val processEngine = ProcessEngine.CMMN

    override fun start(zaak: Zaak, zaaktype: ZaakType, definitionKey: String, processStartData: ProcessStartData) =
        cmmnService.startCase(
            zaak = zaak,
            zaaktype = zaaktype,
            caseDefinitionKey = definitionKey,
            zaakData = processStartData.zaakData.takeIf { it.isNotEmpty() }
        )

    /**
     * The zaaktype check calls Open Zaak several times, so callers only ask for it after the ZAC configuration of
     * the zaaktype has proven to be valid, and it runs after the lookup of the case definition.
     */
    override fun isZaaktypeReady(zaaktypeUri: URI, definitionKey: String) =
        cmmnService.findCaseDefinition(definitionKey) != null &&
            healthCheckService.controleerZaaktype(
            zaaktype = ztcClientService.readZaaktype(zaaktypeUri),
            zaaktypeConfiguration = zaaktypeConfigurationService.findConfiguration(zaaktypeUri.extractUuid())
        ).isValide

    override fun terminate(zaakUuid: UUID) {
        cmmnService.terminateCase(zaakUuid)
    }

    override fun hasActiveProcess(zaakUuid: UUID) = cmmnService.isZaakCaseDriven(zaakUuid)

    /**
     * A CMMN case reads the groep and behandelaar from the rollen of the zaak in Open Zaak.
     */
    override fun updateAssignment(zaakUuid: UUID, groupId: String?, behandelaarId: String?) = Unit

    override fun updateCommunicatiekanaal(zaakUuid: UUID, communicatiekanaal: String) = Unit

    override fun delete(zaakUuid: UUID) = cmmnService.deleteCase(zaakUuid)
}
