/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.processengine

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import nl.info.zac.log.FakeGroupLookup
import nl.info.zac.log.ZacLogger
import nl.info.zac.log.captureUnitOfWorkRecords
import nl.info.zac.log.eventFields
import org.flowable.job.api.JobInfo
import java.util.logging.Level

class UnitOfWorkJobExecutionObservationTest : BehaviorSpec({
    val zacLogger = ZacLogger.getLogger(UnitOfWorkJobExecutionObservationTest::class)
    val jobInfo = mockk<JobInfo>()

    given("a Flowable job that logs an event") {
        every { jobInfo.jobHandlerType } returns "async-continuation"

        `when`("Flowable observes its execution") {
            val records = captureUnitOfWorkRecords(UnitOfWorkJobExecutionObservationTest::class) {
                with(UnitOfWorkJobExecutionObservationProvider().create(jobInfo)) {
                    start()
                    executionScope().use { zacLogger.info(FakeGroupLookup(groupId = "fakeGroupId")) }
                    stop()
                }
            }

            then("one record of the job is written, with its job handler type and the event") {
                with(records.single()) {
                    level shouldBe Level.INFO
                    fields["unitOfWorkType"] shouldBe "FLOWABLE_JOB"
                    fields["jobHandlerType"] shouldBe "async-continuation"
                    fields["outcome"] shouldBe "SUCCESS"
                    eventFields("FakeGroupLookup")["groupId"] shouldBe "fakeGroupId"
                }
            }
        }
    }

    given("an exclusive Flowable job that cannot be locked") {
        every { jobInfo.jobHandlerType } returns "async-continuation"
        val illegalStateException = IllegalStateException("fakeMessage")

        `when`("Flowable observes its lock error, skips its execution and stops") {
            val records = captureUnitOfWorkRecords(UnitOfWorkJobExecutionObservationTest::class) {
                with(UnitOfWorkJobExecutionObservationProvider().create(jobInfo)) {
                    start()
                    lockError(illegalStateException)
                    stop()
                }
            }

            then("the record of the job has outcome FAILURE and the lock error, at INFO, because Flowable retries it") {
                with(records.single()) {
                    level shouldBe Level.INFO
                    fields["outcome"] shouldBe "FAILURE"
                    thrown shouldBe illegalStateException
                }
            }
        }
    }

    given("a Flowable job whose execution fails") {
        every { jobInfo.jobHandlerType } returns "async-continuation"
        val illegalStateException = IllegalStateException("fakeMessage")

        `when`("Flowable observes its execution and its error") {
            val records = captureUnitOfWorkRecords(UnitOfWorkJobExecutionObservationTest::class) {
                with(UnitOfWorkJobExecutionObservationProvider().create(jobInfo)) {
                    start()
                    executionError(illegalStateException)
                    stop()
                }
            }

            then("the record of the job is written at SEVERE with outcome FAILURE and the error") {
                with(records.single()) {
                    level shouldBe Level.SEVERE
                    fields["outcome"] shouldBe "FAILURE"
                    thrown shouldBe illegalStateException
                }
            }
        }
    }
})
