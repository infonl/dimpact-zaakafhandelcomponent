/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.util.log

import nl.info.zac.log.LogEvent

data object PolicyRedeploymentFailed : LogEvent("Deploying the policies to OPA again failed; the next check tries again")
