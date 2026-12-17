/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.client.zgw.util.extractUuid
import nl.info.zac.notification.Action
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.Resource
import nl.info.zac.productaanvraag.ProductaanvraagService
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

/**
 * Creates a zaak for a new object in the Objects API that has an objecttype, when it is a productaanvraag.
 */
@ApplicationScoped
@NoArgConstructor
@AllOpen
class ProductaanvraagChangeEventHandler @Inject constructor(
    private val productaanvraagService: ProductaanvraagService
) : ChangeEventHandler {
    companion object {
        private const val OBJECTTYPE_KENMERK = "objectType"
    }

    override val name = ChangeEventHandlerName.PRODUCTAANVRAAG

    override fun appliesTo(changeEvent: ChangeEvent) =
        changeEvent.resource == Resource.OBJECT &&
            changeEvent.action == Action.CREATE &&
            changeEvent.properties[OBJECTTYPE_KENMERK]?.isNotEmpty() == true

    override fun handle(changeEvent: ChangeEvent) =
        productaanvraagService.handleProductaanvraag(changeEvent.resourceUrl.extractUuid())
}
