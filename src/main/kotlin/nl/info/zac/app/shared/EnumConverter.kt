/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.shared

/**
 * The enums of the generated API clients write the value that the external API expects, in any case.
 * The ZAC REST API has its own enums, which always write the name of the constant, in upper case.
 */
inline fun <reified TARGET : Enum<TARGET>> Enum<*>.toEnumWithSameName(): TARGET = enumValueOf<TARGET>(name)

/**
 * The blank value of a ZGW enum (`""`) has the constant name `EMPTY`. A REST enum has no such constant.
 */
inline fun <reified TARGET : Enum<TARGET>> Enum<*>.toNullableEnumWithSameName(): TARGET? =
    takeUnless { it.name == "EMPTY" }?.toEnumWithSameName<TARGET>()
