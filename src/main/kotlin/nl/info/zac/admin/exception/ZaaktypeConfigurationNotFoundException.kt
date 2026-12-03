/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.admin.exception

import nl.info.zac.exception.ErrorCode
import nl.info.zac.exception.ZacSetupException

class ZaaktypeConfigurationNotFoundException(override val message: String) : ZacSetupException(
    message,
    ErrorCode.ERROR_CODE_ZAAKTYPE_OF_ZAAK_NOT_SET_UP
)
