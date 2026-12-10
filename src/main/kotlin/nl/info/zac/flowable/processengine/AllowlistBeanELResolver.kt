/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.processengine

import nl.info.zac.flowable.bpmn.allowlist.BpmnExpressionPolicy
import nl.info.zac.flowable.bpmn.allowlist.BpmnExpressionPolicy.Base
import org.flowable.common.engine.api.variable.VariableContainer
import org.flowable.common.engine.impl.javax.el.BeanELResolver
import org.flowable.common.engine.impl.javax.el.ELContext
import org.flowable.common.engine.impl.javax.el.ELException
import java.math.BigDecimal

/**
 * Replaces the bean resolver of Flowable, which lets an expression call any method of any Java object, with one that
 * applies [BpmnExpressionPolicy]. Flowable resolves process variables, maps, lists and JSON before this resolver, so
 * it only sees the members of `execution`, `task`, strings, numbers and other Java objects.
 */
class AllowlistBeanELResolver : BeanELResolver() {
    override fun getValue(context: ELContext, base: Any?, property: Any?): Any? {
        base?.let { assertAllowed(it, property.toString(), isMethodCall = false) }
        return super.getValue(context, base, property)
    }

    override fun getType(context: ELContext, base: Any?, property: Any?): Class<*>? {
        base?.let { assertAllowed(it, property.toString(), isMethodCall = false) }
        return super.getType(context, base, property)
    }

    override fun setValue(context: ELContext, base: Any?, property: Any?, value: Any?) {
        base?.let { throw ELException("property '$property' of '${it.javaClass.name}' may not be set in an expression") }
        super.setValue(context, base, property, value)
    }

    override fun invoke(
        context: ELContext,
        base: Any?,
        method: Any?,
        paramTypes: Array<out Class<*>>?,
        params: Array<out Any?>?
    ): Any? {
        base?.let { assertAllowed(it, method.toString(), isMethodCall = true) }
        return super.invoke(context, base, method, paramTypes, params)
    }

    private fun assertAllowed(base: Any, memberName: String, isMethodCall: Boolean) =
        BpmnExpressionPolicy.findViolation(
            base = when (base) {
                is VariableContainer -> Base.VARIABLE_SCOPE
                is String -> Base.STRING
                is BigDecimal -> Base.BIG_DECIMAL
                is Number -> Base.NUMBER
                else -> Base.OBJECT
            },
            memberName = memberName,
            isMethodCall = isMethodCall
        )?.let { throw ELException("$it on '${base.javaClass.name}'") }
}
