/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.zaak

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.generated.ZaakType
import nl.info.zac.admin.ZaaktypeConfigurationService
import nl.info.zac.configuration.ConfigurationService
import nl.info.zac.flowable.ZaakProcessService
import nl.info.zac.time.ZacTime
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

/**
 * Decides which zaaktypes ZAC offers for zaak creation, both on the create-zaak screen and when a zaak is created.
 */
@ApplicationScoped
@NoArgConstructor
@AllOpen
class ZaaktypeCreationService @Inject constructor(
    private val configurationService: ConfigurationService,
    private val zaaktypeConfigurationService: ZaaktypeConfigurationService,
    private val zaakProcessService: ZaakProcessService,
    private val ztcClientService: ZtcClientService
) {
    /**
     * For a zaaktype that a caller names by its UUID, which can be any version in any catalogus. The ZTC decides on
     * publicatiestatus and geldigheid, as in the list of zaaktypes of the create-zaak screen.
     */
    fun isOfferedForZaakCreation(zaaktype: ZaakType) =
        ztcClientService.listZaaktypen(configurationService.readDefaultCatalogusURI(), ZacTime.today())
            .any { it.url.extractUuid() == zaaktype.url.extractUuid() } &&
            isSetUpForZaakCreation(zaaktype)

    /**
     * The engine check of the zaaktype can call Open Zaak several times, so it only runs when the ZAC configuration
     * of the zaaktype is valid.
     */
    fun isSetUpForZaakCreation(zaaktype: ZaakType) =
        zaaktypeConfigurationService.findConfiguration(zaaktype.url.extractUuid())?.let {
            it.isValidForZaakCreation() && zaakProcessService.isZaaktypeReady(it, zaaktype.url)
        } ?: false
}
