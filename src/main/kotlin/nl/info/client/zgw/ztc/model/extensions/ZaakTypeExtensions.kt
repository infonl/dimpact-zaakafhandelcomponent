/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.ztc.model.extensions

import nl.info.client.zgw.ztc.model.generated.ZaakType
import nl.info.zac.time.ZacTime
import nl.info.zac.time.numberOfDaysFromToday
import java.time.Period

fun ZaakType.isServicenormAvailable(): Boolean = this.servicenorm != null

/**
 * Follows the `datumGeldigheid` filter of the Catalogi API of Open Zaak, which counts the day of the einde geldigheid
 * as valid, so that a zaaktype that Open Zaak lists as valid today is also valid here.
 */
fun ZaakType.isNuGeldig(): Boolean =
    ZacTime.today().let { today ->
        !this.beginGeldigheid.isAfter(today) &&
                this.eindeGeldigheid?.isBefore(today.plusDays(1)) != true
    }

fun ZaakType.extensionPeriodDays(): Int? =
    if (this.verlengingMogelijk == true) {
        this.verlengingstermijn?.takeIf(String::isNotBlank)?.let { Period.parse(it).numberOfDaysFromToday() }
    } else {
        null
    }
