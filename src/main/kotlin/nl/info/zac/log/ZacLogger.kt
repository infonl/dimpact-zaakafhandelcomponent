/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.log

import io.opentelemetry.api.trace.Span
import kotlinx.coroutines.asContextElement
import org.jboss.logging.MDC
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.reflect.KClass

private const val HTTP_CLIENT_ERROR = 400
private const val HTTP_SERVER_ERROR = 500

/**
 * Separates the name of an event from the name of its field in the record of a unit of work; the JSON formatter in the
 * `nl.info.zac.logfilter` module uses the same separator.
 */
const val EVENT_FIELD_SEPARATOR = "."

/**
 * The only logger of ZAC. It writes a [LogEvent] as a log record whose message is the description of the event,
 * with every field of the event as a separate MDC entry, which the JSON formatter of WildFly writes as a JSON key.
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
         * work at a level that is enabled for the logger of that event adds its fields to that record, under the name
         * of the event, as `<event name>.<field>`, or `<event name>.<index>.<field>` when the event is logged more than
         * once.
         *
         * The record is written at the highest level of its events, and at least at SEVERE when [block] throws or the
         * HTTP status is a server error. Its exception is the one that [block] throws, or else the exception of the
         * event at the highest level.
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
         * Runs [block] with the Keycloak user ID of the logged-in employee as [LogFieldNames.EMPLOYEE] in the MDC, so
         * that every record written in the block has that field, without an event of its own naming the employee and
         * without a lookup.
         */
        fun <T> withLoggedInEmployee(keycloakUserId: String, block: () -> T): T =
            withMdcEntry(LogFieldNames.EMPLOYEE, keycloakUserId, block)

        /**
         * Runs [block] with [requestId] as [LogFieldNames.REQUEST_ID] in the MDC, so that every record written in the
         * block can be traced back to its request, also when tracing is disabled and no trace ID is written.
         */
        fun <T> withRequestId(requestId: String, block: () -> T): T = withMdcEntry(LogFieldNames.REQUEST_ID, requestId, block)

        private fun <T> withMdcEntry(key: String, value: String, block: () -> T): T {
            val previousValue = MDC.get(key)
            MDC.put(key, value)
            try {
                return block()
            } finally {
                previousValue?.let { MDC.put(key, it) } ?: MDC.remove(key)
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
     * Writes the fields of [logEvent] for this one record to the MDC, the Mapped Diagnostic Context: the map of keys and
     * values per thread that the log manager adds to every record of that thread. The JSON formatter of WildFly writes
     * it as separate keys under `mdc`, so each field becomes a JSON key without a log formatter of our own. The previous
     * MDC is restored afterwards, so that no field leaks to the next record on the thread.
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
        val isFailure = throwable != null || httpStatus >= HTTP_CLIENT_ERROR
        val minimumLevel = if (throwable != null || httpStatus >= HTTP_SERVER_ERROR) Level.SEVERE else Level.INFO
        val level = (loggedEvents.map { it.level } + minimumLevel).maxBy { it.intValue() }
        if (!logger.isLoggable(level)) return
        val recordThrowable = throwable ?: loggedEvents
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
     * The fields of the events as `<event name>.<field>`, or as `<event name>.<index>.<field>` for an event that is
     * logged more than once, which the JSON formatter of ZAC writes as an object, or a list of objects, per event.
     */
    private fun List<LoggedEvent>.toFieldsPerEvent(): Map<String, String> =
        groupBy { it.eventName }.flatMap { (eventName, occurrences) ->
            occurrences.withIndex().flatMap { (index, loggedEvent) ->
                val keyPrefix = if (occurrences.size == 1) eventName else "$eventName$EVENT_FIELD_SEPARATOR$index"
                loggedEvent.fields.map { (name, value) -> "$keyPrefix$EVENT_FIELD_SEPARATOR$name" to value }
            }
        }.toMap()

    private fun write(level: Level, message: String, logRecordFields: Map<String, String>, throwable: Throwable?) {
        val previousMappedDiagnosticContext = MDC.getMap().toMap()
        try {
            logRecordFields.forEach { (key, value) -> MDC.put(key, value) }
            logger.log(level, message, throwable)
        } finally {
            MDC.clear()
            previousMappedDiagnosticContext.forEach { (key, value) -> MDC.put(key, value) }
        }
    }

    private fun LogEvent.toLogRecordFields(throwable: Throwable?): Map<String, String> =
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
