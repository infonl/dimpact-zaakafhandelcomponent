/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import java.util.Optional

const val ZGW_API_BASE_URL = "https://openzaak.example.com/"
const val OBJECTS_API_BASE_URL = "https://objecten.example.com"

fun createCloudEventReader() = CloudEventReader(
    zgwApiBaseUrl = ZGW_API_BASE_URL,
    objectsApiBaseUrl = Optional.of(OBJECTS_API_BASE_URL)
)
