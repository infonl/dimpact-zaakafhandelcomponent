/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.log

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import java.util.logging.Level

class ZacLoggerEmptyUnitOfWorkTest : BehaviorSpec({
    val zacLogger = ZacLogger.getLogger(ZacLoggerEmptyUnitOfWorkTest::class)

    context("Running a unit of work without events") {
        given("a coroutine unit of work, such as a retry round that finds nothing to retry") {
            `when`("it succeeds without logging an event") {
                val unitOfWorkRecords = captureUnitOfWorkRecords(ZacLoggerEmptyUnitOfWorkTest::class) {
                    ZacLogger.withUnitOfWork(UnitOfWorkType.COROUTINE) {}
                }

                then("no record is written, so that a background round that has nothing to do does not fill the log") {
                    unitOfWorkRecords.shouldBeEmpty()
                }
            }

            `when`("it succeeds with only an event at a level that is not enabled for the logger of that event") {
                val unitOfWorkRecords = LogCapture(UnitOfWork::class).use { unitOfWorkLogCapture ->
                    LogCapture(ZacLoggerEmptyUnitOfWorkTest::class, Level.INFO).use {
                        ZacLogger.withUnitOfWork(UnitOfWorkType.COROUTINE) {
                            zacLogger.fine(FakeGroupLookup(groupId = "fakeGroupId"))
                        }
                    }
                    unitOfWorkLogCapture.records
                }

                then("no record is written, as the event is not logged") {
                    unitOfWorkRecords.shouldBeEmpty()
                }
            }

            `when`("it catches a failure without logging an event") {
                val illegalStateException = IllegalStateException("fakeMessage")
                val unitOfWorkRecords = captureUnitOfWorkRecords(ZacLoggerEmptyUnitOfWorkTest::class) {
                    ZacLogger.withUnitOfWork(UnitOfWorkType.COROUTINE) { unitOfWork ->
                        unitOfWork.caughtFailure = illegalStateException
                    }
                }

                then("its record is written with outcome FAILURE and the caught exception") {
                    with(unitOfWorkRecords.single()) {
                        fields["outcome"] shouldBe "FAILURE"
                        thrown shouldBe illegalStateException
                    }
                }
            }

            `when`("it fails without logging an event") {
                val illegalStateException = IllegalStateException("fakeMessage")
                val unitOfWorkRecords = captureUnitOfWorkRecords(ZacLoggerEmptyUnitOfWorkTest::class) {
                    shouldThrow<IllegalStateException> {
                        ZacLogger.withUnitOfWork(UnitOfWorkType.COROUTINE) { throw illegalStateException }
                    }
                }

                then("its record is written at SEVERE with outcome FAILURE") {
                    with(unitOfWorkRecords.single()) {
                        level shouldBe Level.SEVERE
                        fields["outcome"] shouldBe "FAILURE"
                    }
                }
            }
        }

        given("a REST request") {
            `when`("it succeeds without logging an event") {
                val unitOfWorkRecords = captureUnitOfWorkRecords(ZacLoggerEmptyUnitOfWorkTest::class) {
                    ZacLogger.withUnitOfWork(UnitOfWorkType.REST_REQUEST) { unitOfWork -> unitOfWork.httpStatus = 200 }
                }

                then("its record is written at INFO, so that every request stays visible with its duration") {
                    with(unitOfWorkRecords.single()) {
                        level shouldBe Level.INFO
                        fields["outcome"] shouldBe "SUCCESS"
                        fields["events"] shouldBe emptyList<String>()
                    }
                }
            }
        }
    }
})
