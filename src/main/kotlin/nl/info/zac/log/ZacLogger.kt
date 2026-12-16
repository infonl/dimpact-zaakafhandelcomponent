/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.log

import io.opentelemetry.api.trace.Span
import kotlinx.coroutines.asContextElement
import nl.info.zac.logfilter.ZacLogRecord
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.reflect.KClass

private const val HTTP_CLIENT_ERROR = 400
private const val HTTP_SERVER_ERROR = 500

/**
 * The only logger of ZAC. It writes a [LogEvent] as a [ZacLogRecord] whose message is the description of the event,
 * with every field of the event as a field of the record, which the JSON formatter of ZAC writes at the top of the JSON
 * line. ZAC does not use the MDC.
 *
 * It keeps the name of the class that logs as logger name, so the log categories of WildFly keep working.
 */
class ZacLogger private constructor(private val logger: Logger) {
    companion object {
        /**
         * The fields of a log event that the [UnitOfWorkCompleted] record does not repeat in the fields of that event:
         * its name is the key of those fields, and the record has a trace of its own.
         */
        private val FIELDS_NOT_KEPT_PER_EVENT = setOf(
            LogFieldNames.EVENT,
            LogFieldNames.TRACE_ID,
            LogFieldNames.SPAN_ID
        )

        private val currentUnitOfWork = ThreadLocal<UnitOfWork?>()

        /**
         * The fields that every record written on this thread has, such as the request ID, set by [withRequestId] and
         * [withLoggedInEmployee].
         */
        private val contextFields = ThreadLocal.withInitial<Map<String, String>> { emptyMap() }

        private val UNIT_OF_WORK_LOG = ZacLogger(Logger.getLogger(UnitOfWork::class.java.name))

        fun getLogger(clazz: KClass<*>) = ZacLogger(Logger.getLogger(clazz.java.name))

        /**
         * The unit of work that runs on this thread, if any, so that the code of that unit of work can describe it,
         * such as the path template of a REST request.
         */
        fun currentUnitOfWork(): UnitOfWork? = currentUnitOfWork.get()

        /**
         * Runs [block] as one unit of work, such as a REST request, and writes one [UnitOfWorkCompleted] record when it
         * ends, also when it fails, instead of a record per log event. Every event that is logged during the unit of
         * work at a level that is enabled for the logger of that event adds its fields to that record, as an object
         * named after the event, or as a list of such objects when the event is logged more than once.
         *
         * The record is written at the highest level of its events, and at least at SEVERE when [block] throws or the
         * HTTP status is a server error. Its exception is the one that [block] throws, or else the
         * [UnitOfWork.caughtFailure], or else the exception of the event at the highest level.
         */
        @Suppress("TooGenericExceptionCaught")
        fun <T> withUnitOfWork(unitOfWorkType: UnitOfWorkType, block: (UnitOfWork) -> T): T {
            val unitOfWork = startUnitOfWork(unitOfWorkType)
            var throwable: Throwable? = null
            try {
                return block(unitOfWork)
            } catch (blockThrowable: Throwable) {
                throwable = blockThrowable
                throw blockThrowable
            } finally {
                completeUnitOfWork(unitOfWork, throwable)
            }
        }

        /**
         * Starts a unit of work on this thread, for code that cannot run it as a block with [withUnitOfWork], such as
         * a Flowable job, whose start and end are separate calls. Complete it on the same thread with
         * [completeUnitOfWork].
         */
        fun startUnitOfWork(unitOfWorkType: UnitOfWorkType) =
            UnitOfWork(
                unitOfWorkType = unitOfWorkType,
                previousUnitOfWork = currentUnitOfWork.get(),
                startTime = System.nanoTime()
            ).also(currentUnitOfWork::set)

        /**
         * Ends [unitOfWork], which [startUnitOfWork] started on this thread, and writes its [UnitOfWorkCompleted]
         * record, with [throwable] when the unit of work failed.
         */
        fun completeUnitOfWork(unitOfWork: UnitOfWork, throwable: Throwable? = null) {
            currentUnitOfWork.set(unitOfWork.previousUnitOfWork)
            UNIT_OF_WORK_LOG.logUnitOfWorkCompleted(
                unitOfWork = unitOfWork,
                durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - unitOfWork.startTime),
                throwable = throwable
            )
        }

        /**
         * The unit of work of this thread as coroutine context, so that the events of a coroutine that runs on
         * another thread for this unit of work, such as calls that run in parallel, are part of it.
         */
        fun currentUnitOfWorkContext() = currentUnitOfWork.asContextElement(currentUnitOfWork.get())

        /**
         * Registers the Keycloak user ID of an employee who logs in, so that no lookup is needed for that employee.
         */
        fun registerEmployee(username: String, keycloakUserId: String) =
            EmployeeKeycloakUserIds.register(username, keycloakUserId)

        /**
         * Sets the lookup of the Keycloak user ID of an employee who has not logged in on this ZAC instance.
         */
        fun useEmployeeLookup(lookup: (username: String) -> String?) = EmployeeKeycloakUserIds.useEmployeeLookup(lookup)

        /**
         * Runs [block] with the Keycloak user ID of the logged-in employee as [LogFieldNames.EMPLOYEE], so that every
         * record written in the block on this thread has that field, without an event of its own naming the employee
         * and without a lookup.
         */
        fun <T> withLoggedInEmployee(keycloakUserId: String, block: () -> T): T =
            withContextField(LogFieldNames.EMPLOYEE, keycloakUserId, block)

        /**
         * Runs [block] with [requestId] as [LogFieldNames.REQUEST_ID], so that every record written in the block on this
         * thread can be traced back to its request, also when tracing is disabled and no trace ID is written.
         */
        fun <T> withRequestId(requestId: String, block: () -> T): T =
            withContextField(LogFieldNames.REQUEST_ID, requestId, block)

        private fun <T> withContextField(name: String, value: String, block: () -> T): T {
            val previousContextFields = contextFields.get()
            contextFields.set(previousContextFields + (name to value))
            try {
                return block()
            } finally {
                contextFields.set(previousContextFields)
            }
        }
    }

    fun severe(logEvent: LogEvent, throwable: Throwable? = null) = log(Level.SEVERE, logEvent, throwable)

    fun warning(logEvent: LogEvent, throwable: Throwable? = null) = log(Level.WARNING, logEvent, throwable)

    fun info(logEvent: LogEvent, throwable: Throwable? = null) = log(Level.INFO, logEvent, throwable)

    fun fine(logEvent: LogEvent, throwable: Throwable? = null) = log(Level.FINE, logEvent, throwable)

    /**
     * Free text for debugging on a developer's own machine only; detekt fails on every call, so that it never reaches
     * a ZAC environment (ADR-0026).
     */
    fun debug(message: String) = logger.log(Level.FINE, message)

    fun isLoggable(level: Level): Boolean = logger.isLoggable(level)

    /**
     * Adds [logEvent] to the unit of work of this thread, or, without one, writes it as a record of its own.
     */
    fun log(level: Level, logEvent: LogEvent, throwable: Throwable? = null) {
        if (!logger.isLoggable(level)) return
        // Render first: resolving an employee can log a record of its own, which must not see these fields.
        val logRecordFields = logEvent.toLogRecordFields(throwable)
        currentUnitOfWork.get()?.let { unitOfWork ->
            unitOfWork.addLoggedEvent(
                LoggedEvent(
                    eventName = logEvent.javaClass.simpleName,
                    level = level,
                    fields = logRecordFields - FIELDS_NOT_KEPT_PER_EVENT,
                    throwable = throwable
                )
            )
            return
        }
        write(level = level, message = logEvent.description, logRecordFields = logRecordFields, throwable = throwable)
    }

    private fun logUnitOfWorkCompleted(unitOfWork: UnitOfWork, durationMs: Long, throwable: Throwable?) {
        val loggedEvents = unitOfWork.loggedEvents()
        val httpStatus = unitOfWork.httpStatus ?: 0
        val isFailure = throwable != null || unitOfWork.caughtFailure != null || httpStatus >= HTTP_CLIENT_ERROR
        if (!isFailure && loggedEvents.isEmpty() && unitOfWork.unitOfWorkType == UnitOfWorkType.COROUTINE) return
        val minimumLevel = if (throwable != null || httpStatus >= HTTP_SERVER_ERROR) Level.SEVERE else Level.INFO
        val level = (loggedEvents.map { it.level } + minimumLevel).maxBy { it.intValue() }
        if (!logger.isLoggable(level)) return
        val recordThrowable = throwable ?: unitOfWork.caughtFailure ?: loggedEvents
            .filter { it.throwable != null }
            .maxByOrNull { it.level.intValue() }
            ?.throwable
        val unitOfWorkCompleted = UnitOfWorkCompleted(
            unitOfWorkType = unitOfWork.unitOfWorkType,
            outcome = if (isFailure) Outcome.FAILURE else Outcome.SUCCESS,
            durationMs = durationMs,
            zacVersion = unitOfWork.zacVersion,
            httpMethod = unitOfWork.httpMethod,
            path = unitOfWork.path,
            httpStatus = unitOfWork.httpStatus,
            jobHandlerType = unitOfWork.jobHandlerType,
            cdiEventType = unitOfWork.cdiEventType,
            events = loggedEvents.map { it.eventName }
        )
        write(
            level = level,
            message = unitOfWorkCompleted.description,
            logRecordFields = unitOfWorkCompleted.toLogRecordFields(recordThrowable) + loggedEvents.toFieldsPerEvent(),
            throwable = recordThrowable
        )
    }

    /**
     * The fields of the events as an object per event name, or as a list of objects for an event that is logged more
     * than once, in the order in which they were logged.
     */
    private fun List<LoggedEvent>.toFieldsPerEvent(): Map<String, Any?> =
        groupBy { it.eventName }.mapValues { (_, occurrences) ->
            occurrences.singleOrNull()?.fields ?: occurrences.map { it.fields }
        }

    private fun write(level: Level, message: String, logRecordFields: Map<String, Any?>, throwable: Throwable?) =
        logger.log(
            ZacLogRecord(
                level = level,
                message = message,
                loggerName = logger.name,
                fields = contextFields.get() + logRecordFields
            ).apply { thrown = throwable }
        )

    private fun LogEvent.toLogRecordFields(throwable: Throwable?): Map<String, Any?> =
        buildMap {
            put(LogFieldNames.EVENT, this@toLogRecordFields.javaClass.simpleName)
            putAll(LogEventRenderer.fields(this@toLogRecordFields, EmployeeKeycloakUserIds::resolve))
            throwable?.let { put(LogFieldNames.ERROR_TYPE, it.javaClass.name) }
            Span.current().spanContext.takeIf { it.isValid }?.let {
                put(LogFieldNames.TRACE_ID, it.traceId)
                put(LogFieldNames.SPAN_ID, it.spanId)
            }
        }
}
