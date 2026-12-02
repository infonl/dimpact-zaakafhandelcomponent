/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.util.log

import nl.info.zac.log.LogEvent

class PolicyModulesMissing(
    val moduleId: String
) : LogEvent("OPA lost the policies of ZAC, for example because it restarted; deploying them again")
