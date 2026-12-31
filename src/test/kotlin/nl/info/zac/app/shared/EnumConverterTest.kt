/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.shared

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.datatest.withData
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import nl.info.client.bag.model.generated.StatusNaamgeving
import nl.info.client.bag.model.generated.StatusPand
import nl.info.client.bag.model.generated.StatusPlaats
import nl.info.client.bag.model.generated.StatusVerblijfsobject
import nl.info.client.bag.model.generated.StatusWoonplaats
import nl.info.client.bag.model.generated.TypeAdresseerbaarObject
import nl.info.client.bag.model.generated.TypeOpenbareRuimte
import nl.info.client.zgw.brc.model.generated.VervalredenEnum
import nl.info.client.zgw.drc.model.generated.SoortEnum
import nl.info.client.zgw.drc.model.generated.StatusEnum
import nl.info.client.zgw.zrc.model.generated.BetrokkeneTypeEnum
import nl.info.client.zgw.zrc.model.generated.GeometryTypeEnum
import nl.info.client.zgw.ztc.model.generated.AfleidingswijzeEnum
import nl.info.client.zgw.ztc.model.generated.OmschrijvingGeneriekEnum
import nl.info.zac.app.bag.model.RestAdresseerbaarObjectStatus
import nl.info.zac.app.bag.model.RestAdresseerbaarObjectType
import nl.info.zac.app.bag.model.RestNaamgevingStatus
import nl.info.zac.app.bag.model.RestOpenbareRuimteType
import nl.info.zac.app.bag.model.RestPandStatus
import nl.info.zac.app.bag.model.RestWoonplaatsStatus
import nl.info.zac.app.informatieobjecten.model.RestInformatieobjectStatus
import nl.info.zac.app.informatieobjecten.model.RestOndertekeningSoort
import nl.info.zac.app.klant.model.klant.RestRoltypeOmschrijvingGeneriek
import nl.info.zac.app.zaak.model.RestAfleidingswijze
import nl.info.zac.app.zaak.model.RestArchiefnominatie
import nl.info.zac.app.zaak.model.RestBetrokkeneType
import nl.info.zac.app.zaak.model.RestGeometryType
import nl.info.zac.app.zaak.model.besluit.RestBesluitVervalreden
import nl.info.client.zgw.drc.model.generated.VertrouwelijkheidaanduidingEnum as DrcVertrouwelijkheidaanduidingEnum
import nl.info.client.zgw.zrc.model.generated.ArchiefnominatieEnum as ZrcArchiefnominatieEnum
import nl.info.client.zgw.zrc.model.generated.VertrouwelijkheidaanduidingEnum as ZrcVertrouwelijkheidaanduidingEnum
import nl.info.client.zgw.ztc.model.generated.ArchiefnominatieEnum as ZtcArchiefnominatieEnum
import nl.info.client.zgw.ztc.model.generated.VertrouwelijkheidaanduidingEnum as ZtcVertrouwelijkheidaanduidingEnum

private const val EMPTY = "EMPTY"

class EnumConverterTest : BehaviorSpec({
    context("Converting an enum constant to the constant with the same name in another enum") {
        given("a constant of an API client enum") {
            `when`("it is converted to a REST enum that has a constant with that name") {
                then("the result is that constant, so that the REST API writes its name in upper case") {
                    StatusPand.PAND_IN_GEBRUIK.toEnumWithSameName<RestPandStatus>() shouldBe
                        RestPandStatus.PAND_IN_GEBRUIK
                }
            }

            `when`("it is converted to a REST enum that has no constant with that name") {
                then("the conversion fails, so that an unknown value is never sent as another value") {
                    shouldThrow<IllegalArgumentException> {
                        StatusPand.PAND_IN_GEBRUIK.toEnumWithSameName<RestWoonplaatsStatus>()
                    }
                }
            }
        }

        given("a constant of a REST enum") {
            `when`("it is converted to its API client enum") {
                then("the client writes the value that the external API expects") {
                    RestPandStatus.PAND_IN_GEBRUIK_NIET_INGEMETEN.toEnumWithSameName<StatusPand>().toString() shouldBe
                        "Pand in gebruik (niet ingemeten)"
                }
            }
        }
    }

    context("The REST enums and the API client enums that they replace") {
        withData(
            nameFn = { (restEnum, clientEnum) -> "${restEnum.first().javaClass.simpleName} and ${clientEnum.first().javaClass.name}" },
            RestAdresseerbaarObjectType.entries to TypeAdresseerbaarObject.entries,
            RestNaamgevingStatus.entries to StatusNaamgeving.entries,
            RestOpenbareRuimteType.entries to TypeOpenbareRuimte.entries,
            RestPandStatus.entries to StatusPand.entries,
            RestWoonplaatsStatus.entries to StatusWoonplaats.entries,
            RestInformatieobjectStatus.entries to StatusEnum.entries,
            RestRoltypeOmschrijvingGeneriek.entries to OmschrijvingGeneriekEnum.entries,
            RestAfleidingswijze.entries to AfleidingswijzeEnum.entries,
            RestBesluitVervalreden.entries to VervalredenEnum.entries,
            RestAdresseerbaarObjectStatus.entries to StatusPlaats.entries + StatusVerblijfsobject.entries,
            RestArchiefnominatie.entries to ZrcArchiefnominatieEnum.entries,
            RestArchiefnominatie.entries to ZtcArchiefnominatieEnum.entries,
            RestBetrokkeneType.entries to BetrokkeneTypeEnum.entries,
            RestGeometryType.entries to GeometryTypeEnum.entries,
            RestOndertekeningSoort.entries to SoortEnum.entries,
            RestVertrouwelijkheidaanduiding.entries to DrcVertrouwelijkheidaanduidingEnum.entries,
            RestVertrouwelijkheidaanduiding.entries to ZrcVertrouwelijkheidaanduidingEnum.entries,
            RestVertrouwelijkheidaanduiding.entries to ZtcVertrouwelijkheidaanduidingEnum.entries
        ) { (restEnum, clientEnum) ->
            restEnum.map { it.name } shouldContainExactlyInAnyOrder clientEnum.map { it.name }.minus(EMPTY)
        }
    }

    context("The blank value of an API client enum") {
        given("a document without a status") {
            `when`("the status is converted to the REST enum") {
                then("the result is null, so that the REST API has no blank enum value") {
                    StatusEnum.EMPTY.toNullableEnumWithSameName<RestInformatieobjectStatus>() shouldBe null
                }
            }
        }

        given("a besluit without a vervalreden") {
            `when`("the vervalreden is converted to the REST enum") {
                then("the result is null, so that the REST API has no blank enum value") {
                    VervalredenEnum.EMPTY.toNullableEnumWithSameName<RestBesluitVervalreden>() shouldBe null
                }
            }
        }
    }
})
