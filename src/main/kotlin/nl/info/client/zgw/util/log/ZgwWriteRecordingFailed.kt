/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.util.log

import nl.info.zac.log.LogEvent
import nl.info.zac.notification.Action
import java.net.URI

class ZgwWriteRecordingFailed(
    val action: Action,
    val resourceUrl: URI
) : LogEvent("Could not record the write to a ZGW API for its notification")
