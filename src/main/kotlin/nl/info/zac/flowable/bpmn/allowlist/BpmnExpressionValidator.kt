/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.bpmn.allowlist

import nl.info.zac.flowable.bpmn.allowlist.BpmnExpressionPolicy.Base
import org.flowable.bpmn.constants.BpmnXMLConstants.ATTRIBUTE_ID
import org.flowable.bpmn.constants.BpmnXMLConstants.BPMN2_NAMESPACE
import org.flowable.bpmn.constants.BpmnXMLConstants.ELEMENT_DOCUMENTATION
import org.flowable.bpmn.constants.BpmnXMLConstants.ELEMENT_FIELD_STRING
import org.flowable.bpmn.constants.BpmnXMLConstants.ELEMENT_TEXT_ANNOTATION
import org.flowable.bpmn.constants.BpmnXMLConstants.FLOWABLE_EXTENSIONS_NAMESPACE
import org.flowable.common.engine.impl.de.odysseus.el.tree.Node
import org.flowable.common.engine.impl.de.odysseus.el.tree.TreeBuilderException
import org.flowable.common.engine.impl.de.odysseus.el.tree.impl.Builder
import org.flowable.common.engine.impl.de.odysseus.el.tree.impl.ast.AstBracket
import org.flowable.common.engine.impl.de.odysseus.el.tree.impl.ast.AstDot
import org.flowable.common.engine.impl.de.odysseus.el.tree.impl.ast.AstIdentifier
import org.flowable.common.engine.impl.de.odysseus.el.tree.impl.ast.AstLambdaExpression
import org.flowable.common.engine.impl.de.odysseus.el.tree.impl.ast.AstMethod
import org.flowable.common.engine.impl.de.odysseus.el.tree.impl.ast.AstString
import java.io.StringReader
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLStreamConstants
import javax.xml.stream.XMLStreamReader

/**
 * Checks the expressions of a BPMN process definition against [BpmnExpressionPolicy] before it is deployed.
 * Flowable evaluates expressions in many attributes and elements, such as the name of a user task and the definition
 * of a timer, so every attribute and text in the XML is checked, except the text of string fields, documentation and
 * text annotations, including the copy of the text that Flowable Design keeps in the extension elements of a text
 * annotation, because Flowable never evaluates them. Flowable joins the text of an element around a comment or a
 * processing instruction, so the text of an element is checked as a whole.
 */
object BpmnExpressionValidator {
    private const val DOT_PROPERTY_PREFIX = ". "
    private val treeBuilder = Builder(Builder.Feature.METHOD_INVOCATIONS, Builder.Feature.VARARGS)

    /**
     * Returns the violations in the XML of a process definition, each prefixed with the id of its element.
     */
    fun findViolationsInXml(processDefinitionContent: String): List<String> {
        val xmlStreamReader = XMLInputFactory.newInstance().apply {
            setProperty(XMLInputFactory.SUPPORT_DTD, false)
            setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false)
            setProperty(XMLInputFactory.IS_COALESCING, true)
        }.createXMLStreamReader(StringReader(processDefinitionContent))
        try {
            return findViolationsInXml(xmlStreamReader)
        } finally {
            xmlStreamReader.close()
        }
    }

    fun findViolations(text: String): List<String> =
        if (text.contains("\${") || text.contains("#{")) {
            try {
                findViolations(treeBuilder.build(text).root)
            } catch (treeBuilderException: TreeBuilderException) {
                listOf("expression '$text' cannot be parsed: ${treeBuilderException.message}")
            }
        } else {
            emptyList()
        }

    private fun findViolationsInXml(xmlStreamReader: XMLStreamReader): List<String> {
        val violations = mutableListOf<String>()
        val elementIds = ArrayDeque<String?>()
        val skippedElements = ArrayDeque<Boolean>()
        val elementTexts = ArrayDeque<StringBuilder>()
        fun addViolations(text: String) =
            findViolations(text).forEach { violations += elementIds.last()?.let { id -> "'$id': $it" } ?: it }
        while (xmlStreamReader.hasNext()) {
            when (xmlStreamReader.next()) {
                XMLStreamConstants.START_ELEMENT -> {
                    elementIds.addLast(xmlStreamReader.getAttributeValue(null, ATTRIBUTE_ID) ?: elementIds.lastOrNull())
                    skippedElements.addLast(xmlStreamReader.isSkippedElement() || skippedElements.lastOrNull() == true)
                    elementTexts.addLast(StringBuilder())
                    for (attributeIndex in 0 until xmlStreamReader.attributeCount) {
                        addViolations(xmlStreamReader.getAttributeValue(attributeIndex))
                    }
                }
                XMLStreamConstants.END_ELEMENT -> {
                    val elementText = elementTexts.removeLast()
                    if (!skippedElements.removeLast()) addViolations(elementText.toString())
                    elementIds.removeLast()
                }
                XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA, XMLStreamConstants.SPACE ->
                    elementTexts.lastOrNull()?.append(xmlStreamReader.text)
            }
        }
        return violations
    }

    private fun XMLStreamReader.isSkippedElement() =
        (namespaceURI == FLOWABLE_EXTENSIONS_NAMESPACE && localName == ELEMENT_FIELD_STRING) ||
            (namespaceURI == BPMN2_NAMESPACE && localName in setOf(ELEMENT_DOCUMENTATION, ELEMENT_TEXT_ANNOTATION))

    private fun findViolations(node: Node): List<String> =
        when (node) {
            // the called property is checked here as a method call, so only its base is checked further
            is AstMethod -> listOfNotNull(findViolationOfMember(node.getChild(0), isMethodCall = true)) +
                findViolationsOfChildren(node.getChild(0)) +
                findViolations(node.getChild(1))
            is AstDot, is AstBracket -> listOfNotNull(findViolationOfMember(node, isMethodCall = false)) +
                findViolationsOfChildren(node)
            is AstLambdaExpression -> listOf("lambda expressions are not allowed")
            else -> findViolationsOfChildren(node)
        }

    private fun findViolationsOfChildren(node: Node) =
        (0 until node.cardinality).flatMap { findViolations(node.getChild(it)) }

    /**
     * A member with a name that is computed when the expression runs, such as `variable[name]`, is checked by the
     * process engine.
     */
    private fun findViolationOfMember(property: Node, isMethodCall: Boolean): String? {
        val memberName = when (property) {
            is AstDot -> property.toString().removePrefix(DOT_PROPERTY_PREFIX)
            is AstBracket -> (property.getChild(1) as? AstString)?.eval(null, null) as String?
            else -> null
        } ?: return if (isMethodCall) "method call '$property' is not allowed" else null
        val base = if ((property.getChild(0) as? AstIdentifier)?.name in BpmnExpressionPolicy.VARIABLE_SCOPE_IDENTIFIERS) {
            Base.VARIABLE_SCOPE
        } else {
            Base.UNKNOWN
        }
        return BpmnExpressionPolicy.findViolation(base, memberName, isMethodCall)
    }
}
