/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import jakarta.json.bind.JsonbBuilder
import jakarta.ws.rs.core.Response
import nl.info.client.notificaties.model.generated.FieldValidationError
import nl.info.client.notificaties.model.generated.Fout
import nl.info.client.notificaties.model.generated.ValidatieFout
import java.util.UUID

const val PROBLEM_JSON = "application/problem+json"
const val NON_FIELD_ERRORS = "nonFieldErrors"

/**
 * The codes of an entry in `invalid-params`, as Open Notificaties and the other ZGW APIs use them.
 */
enum class InvalidParamCode(val code: String) {
    REQUIRED("required"),
    INVALID("invalid"),
    PARSE_ERROR("parse_error")
}

data class InvalidParam(val name: String, val code: InvalidParamCode, val reason: String)

/**
 * Builds the error responses of the consumer OAS of the Notificaties API: a `Fout`, or for a `400` a
 * `ValidatieFout`, as `application/problem+json`. A body never holds an exception message or the content of the
 * notification.
 */
object NotificationProblems {
    private val JSONB = JsonbBuilder.create()

    fun invalid(invalidParams: List<InvalidParam>): Response = ValidatieFout()
        .code("invalid")
        .title("Invalid input.")
        .status(Response.Status.BAD_REQUEST.statusCode)
        .detail("The notification is not valid.")
        .instance(newInstance())
        .invalidParams(
            invalidParams.map {
                FieldValidationError().name(it.name).code(it.code.code).reason(it.reason)
            }
        )
        .let { response(Response.Status.BAD_REQUEST, JSONB.toJson(it)) }

    fun forbidden(): Response = fout(
        status = Response.Status.FORBIDDEN,
        code = "permission_denied",
        title = "You do not have permission to perform this action.",
        detail = "The Authorization header is missing or not valid."
    )

    fun unsupportedMediaType(): Response = fout(
        status = Response.Status.UNSUPPORTED_MEDIA_TYPE,
        code = "unsupported_media_type",
        title = "Unsupported media type in request.",
        detail = "Send a notification as application/json or as a CloudEvent."
    )

    fun serverError(): Response = fout(
        status = Response.Status.INTERNAL_SERVER_ERROR,
        code = "error",
        title = "A server error occurred.",
        detail = "The notification was not stored. Deliver it again later."
    )

    private fun fout(status: Response.Status, code: String, title: String, detail: String): Response =
        Fout()
            .code(code)
            .title(title)
            .status(status.statusCode)
            .detail(detail)
            .instance(newInstance())
            .let { response(status, JSONB.toJson(it)) }

    private fun response(status: Response.Status, body: String): Response =
        Response.status(status).type(PROBLEM_JSON).entity(body).build()

    private fun newInstance() = "urn:uuid:${UUID.randomUUID()}"
}
