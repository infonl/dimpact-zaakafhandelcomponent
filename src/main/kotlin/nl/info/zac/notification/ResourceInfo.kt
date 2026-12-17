/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import java.net.URI

/**
 * A resource that a change event is about, with the kind of change.
 */
data class ResourceInfo(val type: Resource, val url: URI, val action: Action)
