/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.processengine

import org.flowable.common.engine.impl.AbstractEngineConfiguration
import org.flowable.common.engine.impl.EngineConfigurator
import org.flowable.common.engine.impl.el.DefaultExpressionManager
import org.flowable.engine.impl.cfg.ProcessEngineConfigurationImpl

/**
 * Installs [AllowlistBeanELResolver] in the process engine, so that also an expression of a process definition that
 * was deployed before ZAC checked expressions at upload cannot reach a class.
 * Flowable creates the expression manager after [beforeInit], and creates its resolvers when it evaluates the first
 * expression, after [configure].
 */
class BpmnAllowlistEngineConfigurator : EngineConfigurator {
    override fun beforeInit(engineConfiguration: AbstractEngineConfiguration) = Unit

    override fun configure(engineConfiguration: AbstractEngineConfiguration) {
        ((engineConfiguration as ProcessEngineConfigurationImpl).expressionManager as DefaultExpressionManager)
            .beanResolver = AllowlistBeanELResolver()
    }

    override fun getPriority() = 0
}
