/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.exception

import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.json.bind.JsonbException
import jakarta.persistence.OptimisticLockException
import jakarta.ws.rs.ProcessingException
import jakarta.ws.rs.WebApplicationException
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import jakarta.ws.rs.ext.ExceptionMapper
import jakarta.ws.rs.ext.Provider
import nl.info.client.bag.BagClientService
import nl.info.client.brp.BrpClientService
import nl.info.client.brp.exception.BrpTemporaryPersonIdNotCachedException
import nl.info.client.klant.KlantClientService
import nl.info.client.or.`object`.ObjectsClientService
import nl.info.client.zgw.brc.BrcClientService
import nl.info.client.zgw.brc.exception.BrcRuntimeException
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.exception.DrcRuntimeException
import nl.info.client.zgw.shared.exception.ZgwRuntimeException
import nl.info.client.zgw.shared.exception.ZgwValidationErrorException
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.exception.ZaakGeometrieNotSupportedException
import nl.info.client.zgw.zrc.exception.ZrcRuntimeException
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.exception.ZtcRuntimeException
import nl.info.zac.admin.exception.RequestedZaaktypeConfigurationNotFoundException
import nl.info.zac.admin.model.ZaaktypeConfiguration.Companion.ZAAKTYPE_UUID_UNIQUE_CONSTRAINT_NAME
import nl.info.zac.app.exception.log.ExceptionMappedToResponse
import nl.info.zac.app.exception.log.ExceptionResponseConversionFailed
import nl.info.zac.app.exception.log.ZgwValidationFailed
import nl.info.zac.configuration.exception.FileSizeException
import nl.info.zac.exception.ErrorCode
import nl.info.zac.exception.ErrorCode.ERROR_CODE_BAG_CLIENT
import nl.info.zac.exception.ErrorCode.ERROR_CODE_BETROKKENE_WAS_ALREADY_ADDED_TO_ZAAK
import nl.info.zac.exception.ErrorCode.ERROR_CODE_BRC_CLIENT
import nl.info.zac.exception.ErrorCode.ERROR_CODE_BRP_CLIENT
import nl.info.zac.exception.ErrorCode.ERROR_CODE_BRP_TEMPORARY_PERSON_ID_EXPIRED
import nl.info.zac.exception.ErrorCode.ERROR_CODE_CONCURRENT_UPDATE
import nl.info.zac.exception.ErrorCode.ERROR_CODE_DRC_CLIENT
import nl.info.zac.exception.ErrorCode.ERROR_CODE_FORBIDDEN
import nl.info.zac.exception.ErrorCode.ERROR_CODE_KLANTINTERACTIES_CLIENT
import nl.info.zac.exception.ErrorCode.ERROR_CODE_OBJECTS_CLIENT
import nl.info.zac.exception.ErrorCode.ERROR_CODE_SERVER_GENERIC
import nl.info.zac.exception.ErrorCode.ERROR_CODE_ZAAKTYPE_CONFIGURATION_NOT_FOUND
import nl.info.zac.exception.ErrorCode.ERROR_CODE_ZAAK_GEOMETRIE_NOT_SUPPORTED
import nl.info.zac.exception.ErrorCode.ERROR_CODE_ZRC_CLIENT
import nl.info.zac.exception.ErrorCode.ERROR_CODE_ZTC_CLIENT
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.exception.NotSupportedException
import nl.info.zac.exception.ServerErrorException
import nl.info.zac.exception.ZacSetupException
import nl.info.zac.flowable.bpmn.exception.BpmnProcessDefinitionNotAllowedException
import nl.info.zac.flowable.cmmn.exception.FlowableZgwValidationErrorException
import nl.info.zac.log.ZacLogger
import nl.info.zac.policy.exception.PolicyException
import nl.info.zac.zaak.exception.BetrokkeneIsAlreadyAddedToZaakException
import nl.info.zac.zaak.exception.ZaakCannotBeSuspendedAgainException
import nl.info.zac.zaak.exception.ZaakWithABesluitCannotBeTerminatedException
import java.lang.reflect.InvocationTargetException
import java.net.ConnectException
import java.net.UnknownHostException
import java.sql.SQLException
import java.util.concurrent.ExecutionException
import java.util.logging.Level

private const val SQL_STATE_UNIQUE_VIOLATION = "23505"

/**
 * Maps exceptions to JAX-RS responses for use in REST responses.
 */
@Provider
class RestExceptionMapper : ExceptionMapper<Exception> {
    companion object {
        private val LOG = ZacLogger.getLogger(RestExceptionMapper::class)
        const val JSON_CONVERSION_ERROR_MESSAGE = "Failed to convert exception to JSON"
    }

    /**
     * Converts an exception to a JAX-RS response based on the exception type.
     * <p>
     * The output response format for most exceptions follows this structure:
     * <pre>
     * {"message": errorCode}
     * </pre>
     * Example:
     * <pre>
     * {"message": "msg.error.case.has.open.subcases"}
     * </pre>
     *
     * @param exception The exception to be converted into a response.
     * @return A JAX-RS Response object containing the appropriate error message.
     */
    @Suppress("CyclomaticComplexMethod", "LongMethod")
    override fun toResponse(exception: Exception): Response =
        when (exception) {
            is BrpTemporaryPersonIdNotCachedException -> generateResponse(
                responseStatus = Response.Status.GONE,
                errorCode = ERROR_CODE_BRP_TEMPORARY_PERSON_ID_EXPIRED,
                exception = exception,
                logLevel = Level.FINE
            )
            is WebApplicationException if
            Response.Status.Family.familyOf(exception.response.status) != Response.Status.Family.SERVER_ERROR -> {
                createResponse(exception)
            }
            // handle execution exceptions thrown from asynchronous Java concurrent methods
            is ExecutionException if (exception.cause is WebApplicationException) &&
                Response.Status.Family.familyOf(
                    (
                        exception.cause as WebApplicationException
                        ).response.status
                ) != Response.Status.Family.SERVER_ERROR -> {
                createResponse(exception.cause as WebApplicationException)
            }
            is ZaakGeometrieNotSupportedException -> generateResponse(
                responseStatus = Response.Status.BAD_REQUEST,
                errorCode = ERROR_CODE_ZAAK_GEOMETRIE_NOT_SUPPORTED,
                exception = exception,
                logLevel = Level.WARNING
            )
            is ZgwRuntimeException -> handleZgwRuntimeException(exception)
            is ZgwValidationErrorException -> handleZgwValidationErrorException(exception)
            is FlowableZgwValidationErrorException -> handleZgwValidationErrorException(exception.cause)
            is ProcessingException if (exception.cause is ConnectException || exception.cause is UnknownHostException) -> {
                handleProcessingException(exception)
            }
            is PolicyException -> generateResponse(
                responseStatus = Response.Status.FORBIDDEN,
                errorCode = ERROR_CODE_FORBIDDEN,
                exception = exception,
                logLevel = Level.FINE
            )
            is BetrokkeneIsAlreadyAddedToZaakException -> generateResponse(
                responseStatus = Response.Status.CONFLICT,
                errorCode = ERROR_CODE_BETROKKENE_WAS_ALREADY_ADDED_TO_ZAAK,
                exception = exception,
                logLevel = Level.FINE
            )
            is FileSizeException -> generateResponse(
                responseStatus = Response.Status.REQUEST_ENTITY_TOO_LARGE,
                errorCode = exception.errorCode,
                exception = exception,
                logLevel = Level.FINE
            )
            is BpmnProcessDefinitionNotAllowedException -> generateResponse(
                responseStatus = Response.Status.BAD_REQUEST,
                errorCode = exception.errorCode,
                exception = exception,
                exceptionMessage = exception.message,
                logLevel = Level.FINE
            )
            is InputValidationFailedException -> generateResponse(
                responseStatus = Response.Status.BAD_REQUEST,
                errorCode = exception.errorCode ?: ERROR_CODE_SERVER_GENERIC,
                exception = exception,
                logLevel = Level.FINE
            )
            is ServerErrorException -> generateResponse(
                responseStatus = Response.Status.INTERNAL_SERVER_ERROR,
                errorCode = exception.errorCode,
                exception = exception,
                logLevel = Level.SEVERE
            )
            is ZaakWithABesluitCannotBeTerminatedException -> generateResponse(
                responseStatus = Response.Status.BAD_REQUEST,
                errorCode = ErrorCode.ERROR_CODE_ZAAK_WITH_BESLUIT_CANNOT_BE_TERMINATED,
                exception = exception,
                logLevel = Level.FINE
            )
            is ZaakCannotBeSuspendedAgainException -> generateResponse(
                responseStatus = Response.Status.CONFLICT,
                errorCode = ErrorCode.ERROR_CODE_ZAAK_CANNOT_BE_SUSPENDED_AGAIN,
                exception = exception,
                logLevel = Level.FINE
            )
            is RequestedZaaktypeConfigurationNotFoundException -> generateResponse(
                responseStatus = Response.Status.NOT_FOUND,
                errorCode = ERROR_CODE_ZAAKTYPE_CONFIGURATION_NOT_FOUND,
                exception = exception,
                logLevel = Level.FINE
            )
            is ZacSetupException -> generateResponse(
                responseStatus = Response.Status.CONFLICT,
                errorCode = exception.errorCode,
                exception = exception,
                exceptionMessage = exception.message,
                logLevel = Level.WARNING
            )
            is NotSupportedException -> generateResponse(
                responseStatus = Response.Status.BAD_REQUEST,
                errorCode = exception.errorCode ?: ERROR_CODE_SERVER_GENERIC,
                exception = exception,
                logLevel = Level.FINE
            )
            is Exception if exception.isOrIsCausedBy<OptimisticLockException>() ||
                exception.isOrIsCausedByUniqueViolationOf(ZAAKTYPE_UUID_UNIQUE_CONSTRAINT_NAME) -> generateResponse(
                responseStatus = Response.Status.CONFLICT,
                errorCode = ERROR_CODE_CONCURRENT_UPDATE,
                exception = exception,
                logLevel = Level.FINE
            )
            else -> inspectCause(exception = exception)
        }

    private fun inspectCause(exception: Exception): Response =
        when (exception.cause) {
            is InvocationTargetException -> {
                handleInvocationTargetException(exception.cause as InvocationTargetException)
            }
            // fall back to generic server error
            else -> generateServerErrorResponse(exception = exception, exceptionMessage = exception.message)
        }

    private fun handleInvocationTargetException(exception: InvocationTargetException): Response =
        when (exception.cause) {
            is ServerErrorException -> {
                with(exception.cause as ServerErrorException) {
                    generateServerErrorResponse(
                        exception = this,
                        errorCode = this.errorCode,
                        exceptionMessage = this.message
                    )
                }
            }
            else -> generateServerErrorResponse(exception = exception, exceptionMessage = exception.message)
        }

    private fun handleZgwRuntimeException(exception: ZgwRuntimeException): Response =
        when (exception) {
            is BrcRuntimeException -> generateServerErrorResponse(
                exception = exception,
                errorCode = ERROR_CODE_BRC_CLIENT
            )
            is DrcRuntimeException -> generateServerErrorResponse(
                exception = exception,
                errorCode = ERROR_CODE_DRC_CLIENT
            )
            is ZrcRuntimeException -> generateServerErrorResponse(
                exception = exception,
                errorCode = ERROR_CODE_ZRC_CLIENT
            )
            is ZtcRuntimeException -> generateServerErrorResponse(
                exception = exception,
                errorCode = ERROR_CODE_ZTC_CLIENT
            )
            // fall back to generic server error
            else -> generateServerErrorResponse(exception = exception, exceptionMessage = exception.message)
        }

    private fun handleZgwValidationErrorException(exception: ZgwValidationErrorException): Response =
        Response.status(Response.Status.BAD_REQUEST)
            .type(MediaType.APPLICATION_JSON)
            .entity(
                getJSONMessage(
                    errorMessage = ErrorCode.ERROR_CODE_VALIDATION_ZGW.value,
                    // we only want to set the 'reason' field for the invalid parameters in the response
                    exceptionMessage = exception.validatieFout.invalidParams.joinToString(separator = ", ") { it.reason }
                )
            )
            .build().also {
                LOG.fine(
                    ZgwValidationFailed(
                        errorCode = exception.validatieFout.code,
                        invalidParams = exception.validatieFout.invalidParams.map { param -> "${param.name}:${param.code}" }
                    )
                )
            }

    /**
     * Handle JAX-RS processing exceptions which can be thrown by the various
     * ZAC REST clients, typically when the underlying REST client cannot connect
     * to the external service, by checking if the exception's stacktrace
     * contains the name of the ZAC REST client service class.
     * If so we generate a response with a specific error code, and we
     * log the exception.
     * Note that unfortunately, we cannot map on the actual ZAC REST client class itself
     * since that class is proxied by the Eclipse Microprofile framework and is therefore not
     * shown in the stacktrace.
     */
    private fun handleProcessingException(exception: Exception): Response =
        exception.stackTraceToString().let {
            when {
                it.contains(BagClientService::class.java.simpleName) ->
                    generateServerErrorResponse(exception = exception, errorCode = ERROR_CODE_BAG_CLIENT)
                it.contains(BrcClientService::class.java.simpleName) ->
                    generateServerErrorResponse(exception = exception, errorCode = ERROR_CODE_BRC_CLIENT)
                it.contains(BrpClientService::class.java.simpleName) ->
                    generateServerErrorResponse(exception = exception, errorCode = ERROR_CODE_BRP_CLIENT)
                it.contains(DrcClientService::class.java.simpleName) ->
                    generateServerErrorResponse(exception = exception, errorCode = ERROR_CODE_DRC_CLIENT)
                it.contains(ObjectsClientService::class.java.simpleName) ->
                    generateServerErrorResponse(exception = exception, errorCode = ERROR_CODE_OBJECTS_CLIENT)
                it.contains(KlantClientService::class.java.simpleName) ->
                    generateServerErrorResponse(exception = exception, errorCode = ERROR_CODE_KLANTINTERACTIES_CLIENT)
                it.contains(ZrcClientService::class.java.simpleName) ->
                    generateServerErrorResponse(exception = exception, errorCode = ERROR_CODE_ZRC_CLIENT)
                it.contains(ZtcClientService::class.java.simpleName) ->
                    generateServerErrorResponse(exception = exception, errorCode = ERROR_CODE_ZTC_CLIENT)
                else -> generateServerErrorResponse(exception)
            }
        }

    private fun createResponse(exception: WebApplicationException): Response {
        val jsonErrorMessage = if (exception.cause is IllegalArgumentException) {
            getJSONMessage(
                errorMessage = "msg.error.invalid.argument",
                exceptionMessage = exception.cause?.message
            )
        } else {
            getJSONMessage(errorMessage = exception.message ?: ERROR_CODE_SERVER_GENERIC.value)
        }
        return Response.status(exception.response.status)
            .type(MediaType.APPLICATION_JSON)
            .entity(jsonErrorMessage)
            .build().also {
                logMappedException(level = Level.FINE, httpStatus = exception.response.status, errorCode = null, exception = exception)
            }
    }

    private fun generateResponse(
        responseStatus: Response.Status,
        errorCode: ErrorCode? = null,
        exception: Exception,
        exceptionMessage: String? = null,
        logLevel: Level
    ): Response = Response.status(responseStatus)
        .type(MediaType.APPLICATION_JSON)
        .entity(
            getJSONMessage(
                errorMessage = errorCode?.value.orEmpty(),
                exceptionMessage = exceptionMessage
            )
        )
        .build().also {
            logMappedException(
                level = logLevel,
                httpStatus = responseStatus.statusCode,
                errorCode = errorCode?.value,
                exception = exception
            )
        }

    /**
     * Logs a client error (4xx) without its exception, only with its class name as `errorType`, because the message
     * of such an exception can hold the personal data of the request, such as a KVK number. A server error (5xx) is
     * logged with its exception, for the stack trace, unless JSON-B could not read a JSON body: its exception names
     * the value that it could not read, which is data of the request or of the response of another system.
     */
    private fun logMappedException(level: Level, httpStatus: Int, errorCode: String?, exception: Exception) {
        val isServerError = Response.Status.Family.familyOf(httpStatus) == Response.Status.Family.SERVER_ERROR
        val isLoggedWithException = isServerError && !exception.isOrIsCausedBy<JsonbException>()
        LOG.log(
            level,
            ExceptionMappedToResponse(
                httpStatus = httpStatus,
                errorCode = errorCode,
                errorType = exception.javaClass.name.takeUnless { isLoggedWithException }
            ),
            exception.takeIf { isLoggedWithException }
        )
    }

    private fun generateServerErrorResponse(
        exception: Exception,
        errorCode: ErrorCode? = null,
        exceptionMessage: String? = null
    ) = generateResponse(
        responseStatus = Response.Status.INTERNAL_SERVER_ERROR,
        errorCode = errorCode ?: ERROR_CODE_SERVER_GENERIC,
        exception = exception,
        exceptionMessage = exceptionMessage,
        logLevel = Level.SEVERE
    )

    private fun getJSONMessage(errorMessage: String, exceptionMessage: String? = null) =
        try {
            val errorJsonHashMap = mutableMapOf("message" to errorMessage)
            exceptionMessage?.let { errorJsonHashMap["exception"] = it }
            ObjectMapper().writeValueAsString(errorJsonHashMap)
        } catch (jsonProcessingException: JsonProcessingException) {
            LOG.severe(ExceptionResponseConversionFailed, jsonProcessingException)
            JSON_CONVERSION_ERROR_MESSAGE
        }
}

private fun Throwable.withCauses(): Sequence<Throwable> {
    val visited = mutableSetOf<Throwable>()
    return generateSequence(this) { it.cause }.takeWhile(visited::add)
}

private inline fun <reified T : Throwable> Throwable.isOrIsCausedBy() = withCauses().any { it is T }

/**
 * PostgreSQL names the violated constraint in double quotes on the first line of its message, also when it translates
 * the rest of it. The lines after it can hold the duplicate key value, which is user data.
 */
private fun Throwable.isOrIsCausedByUniqueViolationOf(constraintName: String) =
    withCauses().filterIsInstance<SQLException>().any {
        it.sqlState == SQL_STATE_UNIQUE_VIOLATION &&
            it.message.orEmpty().lineSequence().first().contains("\"$constraintName\"", ignoreCase = true)
    }
