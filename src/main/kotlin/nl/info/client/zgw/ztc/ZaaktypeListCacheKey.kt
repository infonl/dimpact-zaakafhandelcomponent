/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.ztc

import java.net.URI
import java.time.LocalDate

/**
 * A [datumGeldigheid] of `null` stands for the list of all versions.
 */
data class ZaaktypeListCacheKey(val catalogusURI: URI, val datumGeldigheid: LocalDate?)
