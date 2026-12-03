/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.log

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.maps.shouldContainAll
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.opentelemetry.api.trace.Span
import io.opentelemetry.api.trace.SpanContext
import io.opentelemetry.api.trace.TraceFlags
import io.opentelemetry.api.trace.TraceState
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import org.jboss.logging.MDC
import java.util.UUID
import java.util.concurrent.Executors
import java.util.logging.Level

class ZacLoggerTest : BehaviorSpec({
    val zacLogger = ZacLogger.getLogger(ZacLoggerTest::class)
    val zaakUuid = UUID.fromString("5f0c8f8e-6f0d-4c63-9d0e-2b8a1c3e4d5f")

    beforeEach {
        EmployeeKeycloakUserIds.reset()
        MDC.clear()
    }

    context("Logging an event") {
        given("an event with a zaak and a group") {
            `when`("it is logged at INFO") {
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    zacLogger.info(FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "test-group"))
                    logCapture.records
                }

                then("one record is written with the description as message and each field as an MDC entry") {
                    records shouldHaveSize 1
                    with(records.single()) {
                        level shouldBe Level.INFO
                        message shouldBe "Zaak assigned"
                        mdc shouldBe mapOf(
                            "event" to "FakeZaakAssigned",
                            "zaakIdentificatie" to "ZAAK-2026-0000000001",
                            "groupId" to "test-group"
                        )
                    }
                }
            }
        }

        given("an event with a redacted recipient") {
            `when`("it is logged") {
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    zacLogger.fine(
                        FakeMailSendCompleted(
                            zaakUuid = zaakUuid,
                            recipient = "burger@example.com",
                            outcome = Outcome.SUCCESS,
                            durationMs = 120
                        )
                    )
                    logCapture.records
                }

                then("the recipient is masked and its value is nowhere in the record") {
                    with(records.single()) {
                        message shouldBe "Mail send completed"
                        mdc shouldContainAll mapOf(
                            "recipient" to REDACTED_VALUE,
                            "outcome" to "SUCCESS",
                            "durationMs" to "120"
                        )
                        containsAnywhere("burger@example.com") shouldBe false
                    }
                }
            }
        }

        given("an event with a null redacted field") {
            `when`("it is logged") {
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    zacLogger.info(
                        FakeMailSendCompleted(zaakUuid = zaakUuid, recipient = null, outcome = Outcome.FAILURE, durationMs = 0)
                    )
                    logCapture.records
                }

                then("the redacted field is written as null") {
                    records.single().mdc["recipient"] shouldBe "null"
                }
            }
        }

        given("an exception") {
            val illegalStateException = IllegalStateException("fakeExceptionMessage")

            `when`("an event is logged at SEVERE with the exception") {
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    zacLogger.severe(
                        FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "test-group"),
                        illegalStateException
                    )
                    logCapture.records
                }

                then("the record has the event, its fields, the exception and its class name as error type") {
                    with(records.single()) {
                        level shouldBe Level.SEVERE
                        thrown shouldBe illegalStateException
                        mdc shouldContainAll mapOf(
                            "zaakIdentificatie" to "ZAAK-2026-0000000001",
                            "errorType" to "java.lang.IllegalStateException"
                        )
                    }
                }
            }
        }

        given("a logger for which FINE is disabled") {
            var isEmployeeLookedUp = false
            ZacLogger.useEmployeeLookup {
                isEmployeeLookedUp = true
                "fakeKeycloakUserId"
            }

            `when`("an event is logged at FINE") {
                val records = LogCapture(ZacLoggerTest::class, Level.INFO).use { logCapture ->
                    zacLogger.fine(FakeEmployeeAction(zaakUuid = zaakUuid, employee = Employee("fakeUsername")))
                    logCapture.records
                }

                then("no record is written and the employee is not looked up") {
                    records.shouldBeEmpty()
                    isEmployeeLookedUp shouldBe false
                }
            }
        }

        given("an active span") {
            val spanContext = SpanContext.create(
                "0af7651916cd43dd8448eb211c80319c",
                "b7ad6b7169203331",
                TraceFlags.getSampled(),
                TraceState.getDefault()
            )

            `when`("an event is logged inside the span") {
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    Span.wrap(spanContext).makeCurrent().use {
                        zacLogger.info(FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "test-group"))
                    }
                    logCapture.records
                }

                then("the record has the trace ID and the span ID of the span") {
                    records.single().mdc shouldContainAll mapOf(
                        "traceId" to "0af7651916cd43dd8448eb211c80319c",
                        "spanId" to "b7ad6b7169203331"
                    )
                }
            }
        }

        given("no active span") {
            `when`("an event is logged") {
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    zacLogger.info(FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "test-group"))
                    logCapture.records
                }

                then("the record has neither a trace ID nor a span ID") {
                    with(records.single().mdc) {
                        this shouldNotContainKey "traceId"
                        this shouldNotContainKey "spanId"
                    }
                }
            }
        }

        given("an MDC entry of the caller") {
            `when`("an event is logged, and then another event without that event's fields") {
                MDC.put("fakeCallerKey", "fakeCallerValue")
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    zacLogger.info(FakeEmployeeAction(zaakUuid = zaakUuid, employee = Employee("fakeUsername")))
                    zacLogger.info(FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "test-group"))
                    logCapture.records
                }
                val mdcAfterLogging = MDC.getMap().toMap()

                then("the second record has no field of the first, and the MDC of the caller is restored") {
                    records[1].mdc shouldNotContainKey "zaakUuid"
                    mdcAfterLogging shouldBe mapOf("fakeCallerKey" to "fakeCallerValue")
                }
            }

            `when`("writing the record throws") {
                MDC.put("fakeCallerKey", "fakeCallerValue")
                val illegalStateException = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    logCapture.onPublish = { throw IllegalStateException("fakeHandlerError") }
                    shouldThrow<IllegalStateException> {
                        zacLogger.info(FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "test-group"))
                    }
                }
                val mdcAfterLogging = MDC.getMap().toMap()

                then("the MDC of the caller is still restored") {
                    illegalStateException.message shouldBe "fakeHandlerError"
                    mdcAfterLogging shouldBe mapOf("fakeCallerKey" to "fakeCallerValue")
                }
            }
        }
    }

    context("Naming a log event") {
        given("an event that is a subclass of a sealed class of events with the same fields") {
            `when`("it is logged") {
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    zacLogger.info(FakeZaakEvent.FakeZaakReopened(zaakUuid = zaakUuid))
                    logCapture.records
                }

                then(
                    "the event is named after its subclass and has the fields of the sealed class, " +
                        "so that one field identifies every event"
                ) {
                    records.single().mdc shouldBe mapOf(
                        "event" to "FakeZaakReopened",
                        "zaakUuid" to zaakUuid.toString()
                    )
                }
            }
        }
    }

    context("Logging an event with an employee") {
        given("an employee who logged in on this ZAC instance") {
            var lookupCount = 0
            ZacLogger.useEmployeeLookup {
                lookupCount++
                "fakeOtherKeycloakUserId"
            }
            ZacLogger.registerEmployee("fakeUsername", "fakeKeycloakUserId")

            `when`("an event with that employee is logged") {
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    zacLogger.info(FakeEmployeeAction(zaakUuid = zaakUuid, employee = Employee("fakeUsername")))
                    logCapture.records
                }

                then("the record has the registered Keycloak user ID, without a lookup and without the username") {
                    with(records.single()) {
                        mdc["employee"] shouldBe "fakeKeycloakUserId"
                        containsAnywhere("fakeUsername") shouldBe false
                    }
                    lookupCount shouldBe 0
                }
            }
        }

        given("an employee lookup that logs an event of its own") {
            val lookupLogger = ZacLogger.getLogger(FakeGroupLookup::class)
            ZacLogger.useEmployeeLookup {
                lookupLogger.info(FakeGroupLookup(groupId = "fakeGroupId"))
                "fakeKeycloakUserId"
            }

            `when`("an event with a zaak UUID and an employee is logged") {
                val (outerRecords, innerRecords) = LogCapture(ZacLoggerTest::class).use { outerCapture ->
                    LogCapture(FakeGroupLookup::class).use { innerCapture ->
                        zacLogger.info(FakeEmployeeAction(zaakUuid = zaakUuid, employee = Employee("fakeUsername")))
                        outerCapture.records to innerCapture.records
                    }
                }

                then("neither record has a field of the other") {
                    innerRecords.single().mdc shouldNotContainKey "zaakUuid"
                    innerRecords.single().mdc shouldNotContainKey "employee"
                    innerRecords.single().mdc shouldContainAll mapOf("groupId" to "fakeGroupId")
                    outerRecords.single().mdc shouldNotContainKey "groupId"
                    outerRecords.single().mdc shouldContainAll mapOf(
                        "zaakUuid" to zaakUuid.toString(),
                        "employee" to "fakeKeycloakUserId"
                    )
                }
            }
        }
    }

    context("Logging in a block of a request") {
        given("the ID of a request") {
            `when`("an event is logged in the block") {
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    ZacLogger.withRequestId("fakeRequestId") {
                        zacLogger.info(FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "test-group"))
                    }
                    logCapture.records
                }
                val mdcAfterBlock = MDC.getMap().toMap()

                then("the record has the request ID, so that it can be traced back to its request without tracing") {
                    records.single().mdc["requestId"] shouldBe "fakeRequestId"
                }

                and("the request ID is removed from the MDC after the block") {
                    mdcAfterBlock shouldNotContainKey "requestId"
                }
            }
        }
    }

    context("Logging in a block of a logged-in employee") {
        given("the Keycloak user ID of the logged-in employee") {
            `when`("an event without an employee is logged in the block") {
                lateinit var blockResult: String
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    blockResult = ZacLogger.withLoggedInEmployee("fakeKeycloakUserId") {
                        zacLogger.info(FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "test-group"))
                        "fakeBlockResult"
                    }
                    logCapture.records
                }
                val mdcAfterBlock = MDC.getMap().toMap()

                then("the record has the Keycloak user ID as employee and the block returns its result") {
                    records.single().mdc shouldContainAll mapOf(
                        "employee" to "fakeKeycloakUserId",
                        "zaakIdentificatie" to "ZAAK-2026-0000000001"
                    )
                    blockResult shouldBe "fakeBlockResult"
                }

                and("the employee is removed from the MDC after the block") {
                    mdcAfterBlock shouldNotContainKey "employee"
                }
            }

            `when`("an event with an employee of its own is logged in the block, and then an event without one") {
                ZacLogger.registerEmployee("fakeUsername", "fakeOtherKeycloakUserId")
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    ZacLogger.withLoggedInEmployee("fakeKeycloakUserId") {
                        zacLogger.info(FakeEmployeeAction(zaakUuid = zaakUuid, employee = Employee("fakeUsername")))
                        zacLogger.info(FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "test-group"))
                    }
                    logCapture.records
                }

                then("the first record has the employee of the event and the second the logged-in employee") {
                    records[0].mdc["employee"] shouldBe "fakeOtherKeycloakUserId"
                    records[1].mdc["employee"] shouldBe "fakeKeycloakUserId"
                }
            }

            `when`("the block throws") {
                val illegalStateException = shouldThrow<IllegalStateException> {
                    ZacLogger.withLoggedInEmployee("fakeKeycloakUserId") {
                        throw IllegalStateException("fakeBlockError")
                    }
                }
                val mdcAfterBlock = MDC.getMap().toMap()

                then("the exception reaches the caller and the employee is removed from the MDC") {
                    illegalStateException.message shouldBe "fakeBlockError"
                    mdcAfterBlock shouldNotContainKey "employee"
                }
            }
        }

        given("an employee in the MDC before the block") {
            `when`("an event is logged in a nested block of another logged-in employee") {
                lateinit var employeeAfterInnerBlock: String
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    ZacLogger.withLoggedInEmployee("fakeOuterKeycloakUserId") {
                        ZacLogger.withLoggedInEmployee("fakeInnerKeycloakUserId") {
                            zacLogger.info(FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "test-group"))
                        }
                        employeeAfterInnerBlock = MDC.get("employee") as String
                    }
                    logCapture.records
                }
                val mdcAfterOuterBlock = MDC.getMap().toMap()

                then("the record has the inner employee and the previous employee is restored after the inner block") {
                    records.single().mdc["employee"] shouldBe "fakeInnerKeycloakUserId"
                    employeeAfterInnerBlock shouldBe "fakeOuterKeycloakUserId"
                    mdcAfterOuterBlock shouldNotContainKey "employee"
                }
            }
        }
    }

    context("Logging a debug message") {
        given("free text with a value") {
            `when`("it is logged with debug") {
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    @Suppress("ForbiddenMethodCall")
                    zacLogger.debug("fakeDebugMessage for zaak $zaakUuid")
                    logCapture.records
                }

                then("one record is written at FINE with the text as message") {
                    records shouldHaveSize 1
                    with(records.single()) {
                        level shouldBe Level.FINE
                        message shouldBe "fakeDebugMessage for zaak $zaakUuid"
                    }
                }
            }
        }
    }

    context("Running a unit of work") {
        given("INFO logging for the logger of the events") {
            `when`("an event at INFO and an event at FINE are logged during the unit of work") {
                lateinit var eventRecords: List<CapturedLogRecord>
                val unitOfWorkRecords = LogCapture(UnitOfWork::class).use { unitOfWorkLogCapture ->
                    LogCapture(ZacLoggerTest::class, Level.INFO).use { eventLogCapture ->
                        ZacLogger.withUnitOfWork(UnitOfWorkType.COROUTINE) {
                            zacLogger.info(FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "fakeGroupId"))
                            zacLogger.fine(
                                FakeMailSendCompleted(
                                    zaakUuid = zaakUuid,
                                    recipient = "fakeRecipient",
                                    outcome = Outcome.SUCCESS,
                                    durationMs = 84
                                )
                            )
                        }
                        eventRecords = eventLogCapture.records
                    }
                    unitOfWorkLogCapture.records
                }

                then(
                    """the events write no record of their own, and one record is written at INFO with the fields of
                        the INFO event under its name, as only that event is logged"""
                ) {
                    eventRecords.shouldBeEmpty()
                    with(unitOfWorkRecords.single()) {
                        level shouldBe Level.INFO
                        message shouldBe "Unit of work completed"
                        mdc shouldContainAll mapOf(
                            "event" to "UnitOfWorkCompleted",
                            "unitOfWorkType" to "COROUTINE",
                            "outcome" to "SUCCESS",
                            "events" to "[FakeZaakAssigned]",
                            "FakeZaakAssigned.zaakIdentificatie" to "ZAAK-2026-0000000001",
                            "FakeZaakAssigned.groupId" to "fakeGroupId"
                        )
                        mdc.keys.filter { it.startsWith("FakeMailSendCompleted") }.shouldBeEmpty()
                    }
                }
            }
        }

        given("an event with the same field names as the unit of work") {
            `when`("it is logged during the unit of work") {
                val unitOfWorkRecords = LogCapture(UnitOfWork::class).use { unitOfWorkLogCapture ->
                    LogCapture(ZacLoggerTest::class).use {
                        ZacLogger.withUnitOfWork(UnitOfWorkType.COROUTINE) {
                            zacLogger.info(
                                FakeMailSendCompleted(
                                    zaakUuid = zaakUuid,
                                    recipient = "fakeRecipient",
                                    outcome = Outcome.FAILURE,
                                    durationMs = 9_999
                                )
                            )
                        }
                    }
                    unitOfWorkLogCapture.records
                }

                then(
                    """the unit of work keeps its own outcome, and the fields of the event keep their values under the
                        name of the event, with the redacted field still redacted"""
                ) {
                    with(unitOfWorkRecords.single().mdc) {
                        this["outcome"] shouldBe "SUCCESS"
                        this["durationMs"] shouldNotBe "9999"
                        this["FakeMailSendCompleted.outcome"] shouldBe "FAILURE"
                        this["FakeMailSendCompleted.durationMs"] shouldBe "9999"
                        this["FakeMailSendCompleted.recipient"] shouldBe REDACTED_VALUE
                        this["FakeMailSendCompleted.zaakUuid"] shouldBe zaakUuid.toString()
                    }
                }
            }
        }

        given("an event that is logged twice during the unit of work") {
            `when`("the unit of work ends") {
                val unitOfWorkRecords = LogCapture(UnitOfWork::class).use { unitOfWorkLogCapture ->
                    LogCapture(ZacLoggerTest::class).use {
                        ZacLogger.withUnitOfWork(UnitOfWorkType.COROUTINE) {
                            zacLogger.info(FakeGroupLookup(groupId = "fakeGroupId1"))
                            zacLogger.info(FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "fakeGroupId"))
                            zacLogger.info(FakeGroupLookup(groupId = "fakeGroupId2"))
                        }
                    }
                    unitOfWorkLogCapture.records
                }

                then("the fields of each occurrence are kept with its index, in the order in which they were logged") {
                    with(unitOfWorkRecords.single().mdc) {
                        this["events"] shouldBe "[FakeGroupLookup, FakeZaakAssigned, FakeGroupLookup]"
                        this["FakeGroupLookup.0.groupId"] shouldBe "fakeGroupId1"
                        this["FakeGroupLookup.1.groupId"] shouldBe "fakeGroupId2"
                        this["FakeZaakAssigned.groupId"] shouldBe "fakeGroupId"
                        this shouldNotContainKey "FakeGroupLookup.groupId"
                    }
                }
            }
        }

        given("a unit of work that succeeds with an event at WARNING") {
            `when`("the unit of work ends") {
                val unitOfWorkRecords = LogCapture(UnitOfWork::class).use { unitOfWorkLogCapture ->
                    LogCapture(ZacLoggerTest::class).use {
                        ZacLogger.withUnitOfWork(UnitOfWorkType.COROUTINE) {
                            zacLogger.info(FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "fakeGroupId"))
                            zacLogger.warning(FakeGroupLookup(groupId = "fakeGroupId"))
                        }
                    }
                    unitOfWorkLogCapture.records
                }

                then("its record is written at WARNING, the highest level of its events, with outcome SUCCESS") {
                    with(unitOfWorkRecords.single()) {
                        level shouldBe Level.WARNING
                        mdc["outcome"] shouldBe "SUCCESS"
                    }
                }
            }
        }

        given("a unit of work that succeeds with an event that is logged with an exception") {
            val illegalArgumentException = IllegalArgumentException("fakeMessage")

            `when`("the unit of work ends") {
                val unitOfWorkRecords = LogCapture(UnitOfWork::class).use { unitOfWorkLogCapture ->
                    LogCapture(ZacLoggerTest::class).use {
                        ZacLogger.withUnitOfWork(UnitOfWorkType.COROUTINE) {
                            zacLogger.severe(FakeGroupLookup(groupId = "fakeGroupId"), illegalArgumentException)
                        }
                    }
                    unitOfWorkLogCapture.records
                }

                then("its record is written at SEVERE with the exception of the event and its error type") {
                    with(unitOfWorkRecords.single()) {
                        level shouldBe Level.SEVERE
                        thrown shouldBe illegalArgumentException
                        mdc["outcome"] shouldBe "SUCCESS"
                        mdc["errorType"] shouldBe IllegalArgumentException::class.java.name
                        mdc["FakeGroupLookup.errorType"] shouldBe IllegalArgumentException::class.java.name
                    }
                }
            }
        }

        given("a unit of work that fails after an event that is logged with another exception") {
            val illegalArgumentException = IllegalArgumentException("fakeMessage1")
            val illegalStateException = IllegalStateException("fakeMessage2")

            `when`("it runs") {
                lateinit var unitOfWorkRecords: List<CapturedLogRecord>
                val thrownException = LogCapture(UnitOfWork::class).use { unitOfWorkLogCapture ->
                    LogCapture(ZacLoggerTest::class).use {
                        shouldThrow<IllegalStateException> {
                            ZacLogger.withUnitOfWork(UnitOfWorkType.COROUTINE) {
                                zacLogger.warning(FakeGroupLookup(groupId = "fakeGroupId"), illegalArgumentException)
                                throw illegalStateException
                            }
                        }
                    }.also { unitOfWorkRecords = unitOfWorkLogCapture.records }
                }

                then(
                    """the failure is thrown again and logged once at SEVERE with outcome FAILURE and its exception,
                        and the exception of the event only as the error type of the event"""
                ) {
                    thrownException shouldBe illegalStateException
                    with(unitOfWorkRecords.single()) {
                        level shouldBe Level.SEVERE
                        thrown shouldBe illegalStateException
                        mdc["outcome"] shouldBe "FAILURE"
                        mdc["errorType"] shouldBe IllegalStateException::class.java.name
                        mdc["FakeGroupLookup.errorType"] shouldBe IllegalArgumentException::class.java.name
                    }
                }
            }
        }

        given("no unit of work") {
            `when`("an event is logged") {
                lateinit var eventRecords: List<CapturedLogRecord>
                val unitOfWorkRecords = LogCapture(UnitOfWork::class).use { unitOfWorkLogCapture ->
                    LogCapture(ZacLoggerTest::class).use { eventLogCapture ->
                        zacLogger.info(FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "fakeGroupId"))
                        eventRecords = eventLogCapture.records
                    }
                    unitOfWorkLogCapture.records
                }

                then("the event writes a record of its own, and no record of a unit of work is written") {
                    eventRecords.single().mdc["event"] shouldBe "FakeZaakAssigned"
                    unitOfWorkRecords.shouldBeEmpty()
                }
            }
        }
    }

    context("Starting and completing a unit of work separately") {
        given("a unit of work that is started, logs an event and is completed with an exception") {
            val illegalStateException = IllegalStateException("fakeMessage")

            `when`("it is completed") {
                val unitOfWorkRecords = captureUnitOfWorkRecords(ZacLoggerTest::class) {
                    val unitOfWork = ZacLogger.startUnitOfWork(UnitOfWorkType.FLOWABLE_JOB)
                    unitOfWork.jobHandlerType = "fakeJobHandlerType"
                    zacLogger.info(FakeGroupLookup(groupId = "fakeGroupId"))
                    ZacLogger.completeUnitOfWork(unitOfWork = unitOfWork, throwable = illegalStateException)
                }

                then("one record of the failed unit of work is written, with the event and the job handler type") {
                    with(unitOfWorkRecords.single()) {
                        level shouldBe Level.SEVERE
                        thrown shouldBe illegalStateException
                        mdc["unitOfWorkType"] shouldBe "FLOWABLE_JOB"
                        mdc["jobHandlerType"] shouldBe "fakeJobHandlerType"
                        mdc["outcome"] shouldBe "FAILURE"
                        eventFields("FakeGroupLookup")["groupId"] shouldBe "fakeGroupId"
                    }
                }

                then("no unit of work runs on the thread any more") {
                    ZacLogger.currentUnitOfWork() shouldBe null
                }
            }
        }
    }

    context("Running a coroutine on another thread for a unit of work") {
        given("a unit of work that runs a coroutine on another thread with the context of the unit of work") {
            `when`("the coroutine logs an event") {
                val unitOfWorkRecords = captureUnitOfWorkRecords(ZacLoggerTest::class) {
                    Executors.newSingleThreadExecutor().asCoroutineDispatcher().use { otherThreadDispatcher ->
                        ZacLogger.withUnitOfWork(UnitOfWorkType.REST_REQUEST) {
                            runBlocking(otherThreadDispatcher + ZacLogger.currentUnitOfWorkContext()) {
                                zacLogger.info(FakeGroupLookup(groupId = "fakeGroupId"))
                            }
                        }
                    }
                }

                then("the event is part of the record of the unit of work") {
                    unitOfWorkRecords.single().eventFields("FakeGroupLookup")["groupId"] shouldBe "fakeGroupId"
                }
            }
        }
    }
})
