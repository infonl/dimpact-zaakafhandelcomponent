/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.shared

interface RestPageParameters {
    /**
     * The search result page requested, starting at 0.
     */
    var page: Int

    /**
     * The number of search result rows requested.
     */
    var rows: Int
}

/**
 * The index of the first row of the page, capped at [Int.MAX_VALUE] instead of overflowing.
 */
fun RestPageParameters.offset(): Int = (page.toLong() * rows).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

fun <T> List<T>.takePage(restPageParameters: RestPageParameters): List<T> =
    drop(restPageParameters.offset()).take(restPageParameters.rows)
