/*
 * SPDX-FileCopyrightText: 2021 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.processengine

import nl.info.zac.flowable.bpmn.UserTaskCompletionListener
import nl.info.zac.flowable.bpmn.function.TaskFunctionsDelegate
import nl.info.zac.flowable.cmmn.CompleteTaskInterceptor
import nl.info.zac.flowable.cmmn.ZacCreateHumanTaskInterceptor
import nl.info.zac.flowable.task.TaskEndedScreenEventListener
import nl.info.zac.flowable.task.ZacCreateUserTaskInterceptor
import org.flowable.cdi.CdiStandaloneProcessEngineConfiguration
import org.flowable.cdi.spi.ProcessEngineLookup
import org.flowable.cmmn.engine.CmmnEngineConfiguration
import org.flowable.cmmn.engine.configurator.CmmnEngineConfigurator
import org.flowable.common.engine.impl.AbstractEngineConfiguration.DATABASE_TYPE_POSTGRES
import org.flowable.common.engine.impl.AbstractEngineConfiguration.DB_SCHEMA_UPDATE_TRUE
import org.flowable.common.engine.impl.history.HistoryLevel.AUDIT
import org.flowable.common.engine.impl.interceptor.EngineConfigurationConstants
import org.flowable.engine.ProcessEngine
import org.flowable.engine.impl.cfg.ProcessEngineConfigurationImpl
import org.flowable.job.service.impl.asyncexecutor.AbstractAsyncExecutor
import org.flowable.cmmn.engine.impl.cfg.DelegateExpressionFieldInjectionMode as CmmnDelegateExpressionFieldInjectionMode
import org.flowable.engine.impl.cfg.DelegateExpressionFieldInjectionMode as BpmnDelegateExpressionFieldInjectionMode

class ProcessEngineLookupImpl : ProcessEngineLookup {
    companion object {
        const val DATABASE_SCHEMA = "flowable"
        const val DATA_SOURCE_JNDI_NAME = "java:comp/env/jdbc/FlowableDS"

        private val sharedProcessEngine: ProcessEngine by lazy {
            createProcessEngineConfiguration().buildProcessEngine().also(::runJobsAsUnitsOfWork)
        }

        fun getCmmnEngineConfiguration() =
            sharedProcessEngine.processEngineConfiguration
                .engineConfigurations[EngineConfigurationConstants.KEY_CMMN_ENGINE_CONFIG] as CmmnEngineConfiguration

        private fun createProcessEngineConfiguration() =
            CdiStandaloneProcessEngineConfiguration().apply {
                dataSourceJndiName = DATA_SOURCE_JNDI_NAME
                databaseType = DATABASE_TYPE_POSTGRES
                databaseSchema = DATABASE_SCHEMA
                databaseSchemaUpdate = DB_SCHEMA_UPDATE_TRUE
                historyLevel = AUDIT
                isEnableSafeBpmnXml = true
                delegateExpressionFieldInjectionMode = BpmnDelegateExpressionFieldInjectionMode.DISABLED
                isEnableHistoricTaskLogging = true
                isDisableIdmEngine = true
                isAsyncExecutorActivate = true
                createUserTaskInterceptor = ZacCreateUserTaskInterceptor()
                eventListeners = (eventListeners ?: mutableListOf()).apply {
                    add(UserTaskCompletionListener())
                    add(TaskEndedScreenEventListener())
                }
                customFlowableFunctionDelegates = (customFlowableFunctionDelegates ?: mutableListOf()).apply {
                    add(TaskFunctionsDelegate())
                }
                configurators = listOf(
                    BpmnAllowlistEngineConfigurator(),
                    CmmnEngineConfigurator().apply { cmmnEngineConfiguration = createCmmnEngineConfiguration() }
                )
            }

        /**
         * Lets the async executors of the BPMN and the CMMN engine run each job as a unit of work. They are only
         * known once the engines are built, and an executor that both engines share is configured once.
         */
        private fun runJobsAsUnitsOfWork(processEngine: ProcessEngine) {
            val processEngineConfiguration = processEngine.processEngineConfiguration as ProcessEngineConfigurationImpl
            val cmmnEngineConfiguration = processEngineConfiguration
                .engineConfigurations[EngineConfigurationConstants.KEY_CMMN_ENGINE_CONFIG] as CmmnEngineConfiguration
            listOfNotNull(processEngineConfiguration.asyncExecutor, cmmnEngineConfiguration.asyncExecutor)
                .distinct()
                .filterIsInstance<AbstractAsyncExecutor>()
                .forEach { it.jobExecutionObservationProvider = UnitOfWorkJobExecutionObservationProvider() }
        }

        private fun createCmmnEngineConfiguration() =
            CmmnEngineConfiguration().apply {
                dataSourceJndiName = DATA_SOURCE_JNDI_NAME
                databaseType = DATABASE_TYPE_POSTGRES
                databaseSchema = DATABASE_SCHEMA
                databaseSchemaUpdate = DB_SCHEMA_UPDATE_TRUE
                historyLevel = AUDIT
                isEnableSafeCmmnXml = true
                delegateExpressionFieldInjectionMode = CmmnDelegateExpressionFieldInjectionMode.DISABLED
                isEnableHistoricTaskLogging = true
                createHumanTaskInterceptor = ZacCreateHumanTaskInterceptor()
                identityLinkInterceptor = CompleteTaskInterceptor(this)
                eventListeners = (eventListeners ?: mutableListOf()).apply { add(TaskEndedScreenEventListener()) }
                isDisableIdmEngine = true
            }
    }

    override fun getPrecedence() = 0

    override fun getProcessEngine(): ProcessEngine = sharedProcessEngine

    override fun ungetProcessEngine() {
        // no action needed
    }
}
