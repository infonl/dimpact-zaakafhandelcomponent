/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.bpmn.allowlist

/**
 * Decides which members an expression in a BPMN process definition may use. An expression may use the variable
 * methods and properties of `execution` and `task`, the properties of process variables, and a fixed set of methods
 * of strings and numbers. It may not call any other method, nor use a member that reaches a class, because Flowable
 * would otherwise let it run any code on the class path. Both the check at upload and the process engine apply this
 * policy. At upload the type of a process variable is not known, so only the name of a string or number method is
 * checked there; the process engine also checks that the object is a string or a number.
 */
object BpmnExpressionPolicy {
    /**
     * What is known about the object whose member an expression uses.
     */
    enum class Base {
        /** The current execution or task. */
        VARIABLE_SCOPE,

        /** A [String], known when the expression runs. */
        STRING,

        /** A [java.math.BigDecimal], known when the expression runs. */
        BIG_DECIMAL,

        /** Another [Number], known when the expression runs. */
        NUMBER,

        /** Another Java object, known when the expression runs. */
        OBJECT,

        /** Not known before the expression runs, such as a process variable at upload. */
        UNKNOWN
    }

    /**
     * The names under which Flowable offers the current execution or task to an expression.
     */
    val VARIABLE_SCOPE_IDENTIFIERS = setOf("execution", "task")

    private val VARIABLE_SCOPE_METHODS = setOf(
        "getVariable", "getVariableLocal", "getVariables", "getVariablesLocal", "getVariableNames",
        "getVariableNamesLocal", "hasVariable", "hasVariableLocal", "hasVariables", "setVariable", "setVariableLocal",
        "setVariables", "setVariablesLocal", "removeVariable", "removeVariableLocal", "getTransientVariable",
        "getTransientVariables", "setTransientVariable", "getId", "getName", "getEventName", "getProcessInstanceId",
        "getProcessInstanceBusinessKey", "getProcessDefinitionId", "getCurrentActivityId", "getTaskDefinitionKey",
        "getAssignee", "getOwner", "getPriority", "getDueDate", "getCategory", "getDescription", "getTenantId"
    )

    private val VARIABLE_SCOPE_PROPERTIES = VARIABLE_SCOPE_METHODS
        .filter { it.startsWith("get") }
        .map { it.removePrefix("get").replaceFirstChar(Char::lowercaseChar) }
        .toSet()

    private val STRING_METHODS = setOf(
        "toUpperCase", "toLowerCase", "trim", "strip", "length", "isEmpty", "isBlank", "contains", "startsWith",
        "endsWith", "indexOf", "lastIndexOf", "equals", "equalsIgnoreCase", "compareTo", "substring", "charAt",
        "replace", "replaceAll", "split", "concat", "matches", "toString"
    )

    private val NUMBER_METHODS = setOf("intValue", "longValue", "doubleValue", "toString", "compareTo", "equals")

    private val BIG_DECIMAL_METHODS = NUMBER_METHODS + setOf("setScale", "add", "multiply")

    private val FORBIDDEN_MEMBER_NAMES = setOf(
        "class", "getClass", "classLoader", "getClassLoader", "declaringClass", "getDeclaringClass", "module",
        "getModule"
    )

    /**
     * Returns why an expression may not use the given member, or `null` when it may.
     */
    fun findViolation(base: Base, memberName: String, isMethodCall: Boolean): String? {
        val kind = if (isMethodCall) "method call" else "property"
        return when {
            memberName in FORBIDDEN_MEMBER_NAMES -> "$kind '$memberName' is not allowed"
            base == Base.VARIABLE_SCOPE ->
                if (memberName in (if (isMethodCall) VARIABLE_SCOPE_METHODS else VARIABLE_SCOPE_PROPERTIES)) {
                    null
                } else {
                    "$kind '$memberName' of execution or task is not allowed"
                }
            isMethodCall -> if (memberName in allowedMethods(base)) null else "$kind '$memberName' is not allowed"
            base != Base.UNKNOWN -> "$kind '$memberName' of a Java object is not allowed"
            else -> null
        }
    }

    private fun allowedMethods(base: Base) =
        when (base) {
            Base.STRING -> STRING_METHODS
            Base.BIG_DECIMAL -> BIG_DECIMAL_METHODS
            Base.NUMBER -> NUMBER_METHODS
            Base.UNKNOWN -> STRING_METHODS + BIG_DECIMAL_METHODS
            Base.VARIABLE_SCOPE, Base.OBJECT -> emptySet()
        }
}
