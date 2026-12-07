/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.detekt

import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName

internal val LOG_EVENT_CLASS_ID = ClassId.topLevel(FqName("nl.info.zac.log.LogEvent"))
internal val LOG_FIELD_NAMES_CLASS_ID = ClassId.topLevel(FqName("nl.info.zac.log.LogFieldNames"))
