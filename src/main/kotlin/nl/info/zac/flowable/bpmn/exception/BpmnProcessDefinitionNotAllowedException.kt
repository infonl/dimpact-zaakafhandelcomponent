/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.bpmn.exception

import nl.info.zac.exception.ErrorCode.ERROR_CODE_BPMN_PROCESS_DEFINITION_NOT_ALLOWED
import nl.info.zac.exception.InputValidationFailedException

class BpmnProcessDefinitionNotAllowedException(val violations: List<String>) :
    InputValidationFailedException(
        errorCode = ERROR_CODE_BPMN_PROCESS_DEFINITION_NOT_ALLOWED,
        message = violations.joinToString(separator = "; ")
    )
