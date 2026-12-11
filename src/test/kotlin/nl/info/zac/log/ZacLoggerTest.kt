/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.log

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.maps.shouldContainAll
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.opentelemetry.api.trace.Span
import io.opentelemetry.api.trace.SpanContext
import io.opentelemetry.api.trace.TraceFlags
import io.opentelemetry.api.trace.TraceState
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import java.util.UUID
import java.util.concurrent.Executors
import java.util.logging.Level

class ZacLoggerTest : BehaviorSpec({
    val zacLogger = ZacLogger.getLogger(ZacLoggerTest::class)
    val zaakUuid = UUID.fromString("5f0c8f8e-6f0d-4c63-9d0e-2b8a1c3e4d5f")

    beforeEach {
        EmployeeKeycloakUserIds.reset()
    }

    context("Logging an event") {
        given("an event with a zaak and a group") {
            `when`("it is logged at INFO") {
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    zacLogger.info(FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "test-group"))
                    logCapture.records
                }

                then("one record is written with the description as message and each field as a field of the record") {
                    records shouldHaveSize 1
                    with(records.single()) {
                        level shouldBe Level.INFO
                        message shouldBe "Zaak assigned"
                        fields shouldBe mapOf(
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
                        fields shouldContainAll mapOf(
                            "recipient" to REDACTED_VALUE,
                            "outcome" to "SUCCESS",
                            "durationMs" to 120L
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
                    records.single().fields["recipient"] shouldBe null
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
                        fields shouldContainAll mapOf(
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
                    records.single().fields shouldContainAll mapOf(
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
                    with(records.single().fields) {
                        this.keys shouldNotContain "traceId"
                        this.keys shouldNotContain "spanId"
                    }
                }
            }
        }

        given("an event with a zaak") {
            `when`("it is logged, and then another event without that field") {
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    zacLogger.info(FakeEmployeeAction(zaakUuid = zaakUuid, employee = Employee("fakeUsername")))
                    zacLogger.info(FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "test-group"))
                    logCapture.records
                }

                then("the second record has no field of the first") {
                    records[1].fields.keys shouldNotContain "zaakUuid"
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
                    records.single().fields shouldBe mapOf(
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
                        fields["employee"] shouldBe "fakeKeycloakUserId"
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
                    innerRecords.single().fields.keys shouldNotContain "zaakUuid"
                    innerRecords.single().fields.keys shouldNotContain "employee"
                    innerRecords.single().fields shouldContainAll mapOf("groupId" to "fakeGroupId")
                    outerRecords.single().fields.keys shouldNotContain "groupId"
                    outerRecords.single().fields shouldContainAll mapOf(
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
                    zacLogger.info(FakeGroupLookup(groupId = "fakeGroupId"))
                    logCapture.records
                }

                then("the record has the request ID, so that it can be traced back to its request without tracing") {
                    records[0].fields["requestId"] shouldBe "fakeRequestId"
                }

                and("a record after the block has no request ID") {
                    records[1].fields.keys shouldNotContain "requestId"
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
                    zacLogger.info(FakeGroupLookup(groupId = "fakeGroupId"))
                    logCapture.records
                }

                then("the record has the Keycloak user ID as employee and the block returns its result") {
                    records[0].fields shouldContainAll mapOf(
                        "employee" to "fakeKeycloakUserId",
                        "zaakIdentificatie" to "ZAAK-2026-0000000001"
                    )
                    blockResult shouldBe "fakeBlockResult"
                }

                and("a record after the block has no employee") {
                    records[1].fields.keys shouldNotContain "employee"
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
                    records[0].fields["employee"] shouldBe "fakeOtherKeycloakUserId"
                    records[1].fields["employee"] shouldBe "fakeKeycloakUserId"
                }
            }

            `when`("the block throws") {
                lateinit var illegalStateException: IllegalStateException
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    illegalStateException = shouldThrow<IllegalStateException> {
                        ZacLogger.withLoggedInEmployee("fakeKeycloakUserId") {
                            throw IllegalStateException("fakeBlockError")
                        }
                    }
                    zacLogger.info(FakeGroupLookup(groupId = "fakeGroupId"))
                    logCapture.records
                }

                then("the exception reaches the caller and a record after the block has no employee") {
                    illegalStateException.message shouldBe "fakeBlockError"
                    records.single().fields.keys shouldNotContain "employee"
                }
            }
        }

        given("a logged-in employee before the block") {
            `when`("an event is logged in a nested block of another logged-in employee") {
                val records = LogCapture(ZacLoggerTest::class).use { logCapture ->
                    ZacLogger.withLoggedInEmployee("fakeOuterKeycloakUserId") {
                        ZacLogger.withLoggedInEmployee("fakeInnerKeycloakUserId") {
                            zacLogger.info(FakeZaakAssigned(zaakIdentificatie = "ZAAK-2026-0000000001", groupId = "test-group"))
                        }
                        zacLogger.info(FakeGroupLookup(groupId = "fakeGroupIdAfterInnerBlock"))
                    }
                    zacLogger.info(FakeGroupLookup(groupId = "fakeGroupIdAfterOuterBlock"))
                    logCapture.records
                }

                then("the record has the inner employee and the previous employee is restored after each block") {
                    records[0].fields["employee"] shouldBe "fakeInnerKeycloakUserId"
                    records[1].fields["employee"] shouldBe "fakeOuterKeycloakUserId"
                    records[2].fields.keys shouldNotContain "employee"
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
                        fields shouldContainAll mapOf(
                            "event" to "UnitOfWorkCompleted",
                            "unitOfWorkType" to "COROUTINE",
                            "outcome" to "SUCCESS",
                            "events" to listOf("FakeZaakAssigned"),
                            "FakeZaakAssigned" to mapOf(
                                "zaakIdentificatie" to "ZAAK-2026-0000000001",
                                "groupId" to "fakeGroupId"
                            )
                        )
                        fields.keys shouldNotContain "FakeMailSendCompleted"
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
                    with(unitOfWorkRecords.single()) {
                        fields["outcome"] shouldBe "SUCCESS"
                        fields["durationMs"] shouldNotBe 9_999L
                        eventFields("FakeMailSendCompleted") shouldBe mapOf(
                            "zaakUuid" to zaakUuid.toString(),
                            "recipient" to REDACTED_VALUE,
                            "outcome" to "FAILURE",
                            "durationMs" to 9_999L
                        )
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

                then("the fields of each occurrence are kept in a list, in the order in which they were logged") {
                    with(unitOfWorkRecords.single().fields) {
                        this["events"] shouldBe listOf("FakeGroupLookup", "FakeZaakAssigned", "FakeGroupLookup")
                        this["FakeGroupLookup"] shouldBe listOf(
                            mapOf("groupId" to "fakeGroupId1"),
                            mapOf("groupId" to "fakeGroupId2")
                        )
                        this["FakeZaakAssigned"] shouldBe mapOf(
                            "zaakIdentificatie" to "ZAAK-2026-0000000001",
                            "groupId" to "fakeGroupId"
                        )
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
                        fields["outcome"] shouldBe "SUCCESS"
                    }
                }
            }
        }

        given("a unit of work that catches a failure, logs it at WARNING and ends without an exception") {
            val illegalStateException = IllegalStateException("fakeMessage")

            `when`("the unit of work ends") {
                val unitOfWorkRecords = LogCapture(UnitOfWork::class).use { unitOfWorkLogCapture ->
                    LogCapture(ZacLoggerTest::class).use {
                        ZacLogger.withUnitOfWork(UnitOfWorkType.COROUTINE) { unitOfWork ->
                            unitOfWork.caughtFailure = illegalStateException
                            zacLogger.warning(FakeGroupLookup(groupId = "fakeGroupId"), illegalStateException)
                        }
                    }
                    unitOfWorkLogCapture.records
                }

                then("its record has outcome FAILURE and the caught exception, at WARNING, the level of its event") {
                    with(unitOfWorkRecords.single()) {
                        level shouldBe Level.WARNING
                        fields["outcome"] shouldBe "FAILURE"
                        thrown shouldBe illegalStateException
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
                        fields["outcome"] shouldBe "SUCCESS"
                        fields["errorType"] shouldBe IllegalArgumentException::class.java.name
                        eventFields("FakeGroupLookup")["errorType"] shouldBe IllegalArgumentException::class.java.name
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
                        fields["outcome"] shouldBe "FAILURE"
                        fields["errorType"] shouldBe IllegalStateException::class.java.name
                        eventFields("FakeGroupLookup")["errorType"] shouldBe IllegalArgumentException::class.java.name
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
                    eventRecords.single().fields["event"] shouldBe "FakeZaakAssigned"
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
                        fields["unitOfWorkType"] shouldBe "FLOWABLE_JOB"
                        fields["jobHandlerType"] shouldBe "fakeJobHandlerType"
                        fields["outcome"] shouldBe "FAILURE"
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
