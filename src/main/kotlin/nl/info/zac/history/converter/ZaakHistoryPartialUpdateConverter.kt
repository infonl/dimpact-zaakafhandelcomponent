/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.history.converter

import jakarta.inject.Inject
import jakarta.ws.rs.ProcessingException
import nl.info.client.zgw.shared.exception.ZgwErrorException
import nl.info.client.zgw.shared.exception.ZgwRuntimeException
import nl.info.client.zgw.shared.exception.ZgwValidationErrorException
import nl.info.client.zgw.shared.model.audit.ZrcAuditTrailRegel
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.generated.GeoJSONGeometry
import nl.info.client.zgw.zrc.model.generated.GeometryTypeEnum
import nl.info.zac.history.converter.log.GerelateerdeZaakUnreadable
import nl.info.zac.history.converter.log.InvalidGerelateerdeZaakUrl
import nl.info.zac.history.model.HistoryAction
import nl.info.zac.history.model.HistoryLine
import nl.info.zac.log.ZacLogger
import nl.info.zac.time.toFormattedDate
import nl.info.zac.util.asMapWithKeyOfString
import nl.info.zac.util.diff
import nl.info.zac.util.getTypedValue
import java.net.URI
import java.time.ZonedDateTime

internal const val RESOURCE_GERELATEERDE_ZAKEN = "gerelateerdeZaken"
private const val RESOURCE_COMMUNICATION_CHANNEL = "communicatiekanaal"
private const val RESOURCE_EINDDATUM = "einddatum"
private const val RESOURCE_EINDDATUM_GEPLAND = "einddatumGepland"
internal const val RESOURCE_HOOFDZAAK = "hoofdzaak"
private const val RESOURCE_STARTDATUM = "startdatum"
private const val RESOURCE_UITERLIJKE_EINDDATUM_AFDOENING = "uiterlijkeEinddatumAfdoening"
private const val RESOURCE_EXTENSION = "verlenging"
private const val RESOURCE_ZAAKGEOMETRIE = "zaakgeometrie"

class ZaakHistoryPartialUpdateConverter @Inject constructor(
    private val zrcClientService: ZrcClientService
) {
    companion object {
        private val LOG = ZacLogger.getLogger(ZaakHistoryPartialUpdateConverter::class)
    }

    fun convertPartialUpdate(
        auditTrailLine: ZrcAuditTrailRegel,
        historyAction: HistoryAction?,
        oldValues: Map<String, *>,
        newValues: Map<String, *>
    ) = oldValues.diff(newValues).map {
        convertLine(
            aanmaakdatum = auditTrailLine.aanmaakdatum,
            gebruikersWeergave = auditTrailLine.gebruikersWeergave,
            toelichting = auditTrailLine.toelichting,
            actie = historyAction,
            change = it
        )
    }

    private fun convertLine(
        aanmaakdatum: ZonedDateTime,
        gebruikersWeergave: String?,
        toelichting: String?,
        actie: HistoryAction?,
        change: Map.Entry<String, Pair<*, *>>
    ) = HistoryLine(
        attributeLabel = change.key,
        oldValue = change.value.first?.let { convertValue(change.key, it) },
        newValue = change.value.second?.let { convertValue(change.key, it) },
    ).apply {
        zonedDateTime = aanmaakdatum
        by = gebruikersWeergave
        this.explanation = toelichting
        this.action = actie
    }

    @Suppress("CyclomaticComplexMethod")
    private fun convertValue(resource: String, item: Any): String? =
        when (resource) {
            RESOURCE_GERELATEERDE_ZAKEN if item is List<*> -> item.asSequence()
                .filterIsInstance<Map<*, *>>()
                .mapNotNull { it["url"] as? String }
                .mapNotNull(::toUriOrNull)
                .distinct()
                .map { uri -> readZaakIdentificatieOrNull(uri) ?: uri.toString() }
                .toList()
                .takeIf { it.isNotEmpty() }
                ?.joinToString(", ")
            RESOURCE_COMMUNICATION_CHANNEL if item is String -> item
            RESOURCE_EINDDATUM -> (item as? String)?.toFormattedDate()
            RESOURCE_EINDDATUM_GEPLAND -> (item as? String)?.toFormattedDate()
            RESOURCE_HOOFDZAAK if item is String ->
                item.let(URI::create)
                    .let(zrcClientService::readZaak).identificatie
            RESOURCE_STARTDATUM -> (item as? String)?.toFormattedDate()
            RESOURCE_UITERLIJKE_EINDDATUM_AFDOENING -> (item as? String)?.toFormattedDate()
            RESOURCE_ZAAKGEOMETRIE if item is Map<*, *> ->
                item.asMapWithKeyOfString().getTypedValue(GeoJSONGeometry::class.java)?.toHistoryLineString()
            RESOURCE_EXTENSION -> null
            else -> item.toString()
        }

    private fun toUriOrNull(uri: String): URI? =
        try {
            URI.create(uri)
        } catch (illegalArgumentException: IllegalArgumentException) {
            LOG.fine(InvalidGerelateerdeZaakUrl(errorType = illegalArgumentException.javaClass.name))
            null
        }

    private fun readZaakIdentificatieOrNull(zaakUri: URI): String? =
        try {
            zrcClientService.readZaak(zaakUri).identificatie
        } catch (zgwRuntimeException: ZgwRuntimeException) {
            logUnreadableZaak(zaakUri, zgwRuntimeException)
        } catch (zgwErrorException: ZgwErrorException) {
            logUnreadableZaak(zaakUri, zgwErrorException)
        } catch (zgwValidationErrorException: ZgwValidationErrorException) {
            logUnreadableZaak(zaakUri, zgwValidationErrorException)
        } catch (processingException: ProcessingException) {
            logUnreadableZaak(zaakUri, processingException)
        } catch (illegalStateException: IllegalStateException) {
            // a stored URL outside the configured ZGW API is refused before any request is sent
            logUnreadableZaak(zaakUri, illegalStateException)
        } catch (illegalArgumentException: IllegalArgumentException) {
            // a stored URL that does not end in a UUID cannot identify a zaak
            logUnreadableZaak(zaakUri, illegalArgumentException)
        }

    private fun logUnreadableZaak(zaakUri: URI, exception: RuntimeException): String? {
        LOG.fine(GerelateerdeZaakUnreadable(zaakUri = zaakUri, errorType = exception.javaClass.name))
        return null
    }
}

fun GeoJSONGeometry.toHistoryLineString() = when {
    this.type == GeometryTypeEnum.POINT -> "POINT(${this.coordinates[0]} ${this.coordinates[1]})"
    else -> throw IllegalArgumentException(
        "Geometry type '${this.type}' is currently not supported."
    )
}
