/*
 * Copyright 2026 Karma Krafts & associates
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.karmakrafts.fluently.element

import dev.karmakrafts.fluently.entry.LocalizationEntry
import dev.karmakrafts.fluently.entry.Message
import dev.karmakrafts.fluently.entry.Term
import dev.karmakrafts.fluently.expr.CompoundExpr
import dev.karmakrafts.fluently.expr.Expr
import dev.karmakrafts.fluently.expr.FunctionReference
import dev.karmakrafts.fluently.expr.NumberLiteral
import dev.karmakrafts.fluently.expr.Reference
import dev.karmakrafts.fluently.expr.SelectExpr
import dev.karmakrafts.fluently.expr.StringLiteral
import dev.karmakrafts.fluently.expr.TermReference

/**
 * A generic visitor-style reducer for the Fluent AST elements.
 *
 * Implementations walk over elements of messages, terms, attributes, and expressions,
 * producing a single accumulated value of type [T]. The reduction is driven by:
 * - [createDefaultValue] to provide a neutral element for leaf nodes.
 * - [aggregate] to combine results from child nodes.
 *
 * Default implementations traverse the tree and delegate to more specific visit methods.
 * References are not resolved and expressions are not evaluated. Override only the methods you
 * need for your use case; overriding a visit method replaces its default child traversal.
 *
 * Child collections are visited eagerly in iteration order, then reduced from left to right without
 * an initial value. Empty collections therefore throw [UnsupportedOperationException] in
 * [visitAttribute], [visitMessage], [visitTerm], [visitTermReference], [visitCompoundExpr], and
 * [visitFunctionReference]. [createDefaultValue] is used for leaves, not as an empty-collection fallback.
 *
 * @param T the result type produced by the reduction.
 */
public interface ElementReducer<T> {
    /**
     * Provides a neutral/identity value for this reducer.
     *
     * This value is used for leaf nodes or cases where a node contributes nothing
     * to the aggregate. For example, a numeric reducer might return 0, and a list
     * reducer might return an empty list.
     *
     * @return The result for a leaf that contributes no specialized value.
     */
    public fun createDefaultValue(): T

    /**
     * Combines two partial results into one.
     *
     * @param aggregate the running aggregate up to this point.
     * @param value the next value to fold into the aggregate.
     * @return the combined aggregate.
     */
    public fun aggregate(aggregate: T, value: T): T

    /**
     * Dispatches reduction based on the concrete [Element] subtype.
     *
     * @param element the element to reduce.
     * @return the reduced value for the given element.
     * @throws IllegalStateException If the element is not an attribute, pattern element, or entry.
     */
    public fun visitElement(element: Element): T = when (element) {
        is Attribute -> visitAttribute(element)
        is PatternElement -> visitPatternElement(element)
        is LocalizationEntry -> visitLocalizationEntry(element)
        else -> error("Unsupported element type: ${element::class}")
    }

    /**
     * Dispatches reduction based on the concrete [PatternElement] subtype.
     *
     * @param element The block, text, or expression to visit.
     * @return The result of the matching specialized visit method.
     * @throws IllegalStateException If the pattern element has an unsupported type.
     */
    public fun visitPatternElement(element: PatternElement): T = when (element) {
        is Block -> visitBlock(element)
        is Text -> visitText(element)
        is Expr -> visitExpr(element)
        else -> error("Unsupported pattern element type: ${element::class}")
    }

    /**
     * Reduces a [Block] by visiting its inner [PatternElement].
     * The newline emitted during evaluation does not contribute a separate visit.
     *
     * @param block The continuation block to traverse.
     * @return The nested element's visit result.
     */
    public fun visitBlock(block: Block): T = visitPatternElement(block.element)

    /**
     * Reduces a text literal. By default returns [createDefaultValue].
     *
     * @param text The literal being visited; its content is not inspected by default.
     * @return The default leaf result.
     */
    public fun visitText(text: Text): T = createDefaultValue()

    /**
     * Reduces an [Attribute] by reducing and aggregating its pattern elements.
     *
     * @param attribute The attribute whose elements are visited in list order.
     * @return The element results reduced from left to right.
     * @throws UnsupportedOperationException If the attribute has no pattern elements.
     */
    public fun visitAttribute(attribute: Attribute): T {
        return attribute.elements.map(::visitPatternElement).reduce(::aggregate)
    }

    /**
     * Dispatches reduction based on the concrete [LocalizationEntry] subtype.
     *
     * @param entry The message or term to visit.
     * @return The result of [visitMessage] or [visitTerm].
     */
    public fun visitLocalizationEntry(entry: LocalizationEntry): T = when (entry) {
        is Term -> visitTerm(entry)
        is Message -> visitMessage(entry)
    }

    /**
     * Reduces a [Message] by reducing its pattern elements and attributes and aggregating the results.
     * Pattern elements are visited first in list order, then attributes in map iteration order.
     *
     * @param message The message to traverse.
     * @return All child results reduced from left to right.
     * @throws UnsupportedOperationException If there are no children, or a default attribute visit
     * encounters an attribute without pattern elements.
     */
    public fun visitMessage(message: Message): T { // @formatter:off
        return (message.elements.map(::visitPatternElement) + message.attributes.values.map(::visitAttribute))
            .reduce(::aggregate)
    } // @formatter:on

    /**
     * Reduces a [Term] by reducing its pattern elements and attributes and aggregating the results.
     * Pattern elements are visited first in list order, then attributes in map iteration order.
     *
     * @param term The term to traverse.
     * @return All child results reduced from left to right.
     * @throws UnsupportedOperationException If there are no children, or a default attribute visit
     * encounters an attribute without pattern elements.
     */
    public fun visitTerm(term: Term): T { // @formatter:off
        return (term.elements.map(::visitPatternElement) + term.attributes.values.map(::visitAttribute))
            .reduce(::aggregate)
    } // @formatter:on

    /**
     * Dispatches reduction based on the concrete [Expr] subtype.
     *
     * @param expr The expression to visit without evaluating it.
     * @return The result of the matching specialized expression visit method.
     */
    public fun visitExpr(expr: Expr): T = when (expr) {
        is CompoundExpr -> visitCompoundExpr(expr)
        is NumberLiteral -> visitNumberLiteral(expr)
        is StringLiteral -> visitStringLiteral(expr)
        is SelectExpr -> visitSelectExpr(expr)
        is FunctionReference -> visitFunctionReference(expr)
        is Reference -> visitReference(expr)
        is TermReference -> visitTermReference(expr)
    }

    /**
     * Reduces a [TermReference] by reducing and aggregating its argument expressions.
     * The referenced term and its attributes are not visited.
     *
     * @param reference The reference whose arguments are visited in map iteration order.
     * @return The argument results reduced from left to right.
     * @throws UnsupportedOperationException If there are no arguments.
     */
    public fun visitTermReference(reference: TermReference): T {
        return reference.arguments.values.map(::visitExpr).reduce(::aggregate)
    }

    /**
     * Reduces a variable/message reference. By default returns [createDefaultValue].
     * The reference is not resolved and its target is not traversed.
     *
     * @param reference The reference being visited.
     * @return The default leaf result.
     */
    public fun visitReference(reference: Reference): T = createDefaultValue()

    /**
     * Reduces a [SelectExpr] by reducing its selector, keys, and all variant bodies, aggregating everything.
     * Resolves the default variant before traversal, then visits the selector, the default key and
     * body, and every variant's key and body in map value iteration order. This visits the default
     * variant twice. Keys come from [SelectExpr.Variant.key], not the enclosing map keys. Bodies
     * are visited in pattern order, regardless of which variant would be selected during evaluation.
     *
     * @param expr The selection expression to traverse.
     * @return All visited child results reduced from left to right.
     * @throws NoSuchElementException If the expression has no default variant.
     */
    public fun visitSelectExpr(expr: SelectExpr): T {
        (val key, val elements) = expr.defaultVariant
        val variants = expr.variants.values
        return buildList {
            addAll(listOf(this@ElementReducer.visitExpr(expr.variable)))
            add(this@ElementReducer.visitExpr(key))
            addAll(elements.map(::visitPatternElement))
            variants.flatMapTo(this) { (val variantKey = key, val variantElements = elements) ->
                listOf(this@ElementReducer.visitExpr(variantKey)) + variantElements.map(::visitPatternElement)
            }
        }.reduce(::aggregate)
    }

    /**
     * Reduces a [CompoundExpr] by reducing its constituent pattern elements and aggregating them.
     *
     * @param expr The compound expression whose elements are visited in list order.
     * @return The element results reduced from left to right.
     * @throws UnsupportedOperationException If there are no pattern elements.
     */
    public fun visitCompoundExpr(expr: CompoundExpr): T {
        return expr.elements.map(::visitPatternElement).reduce(::aggregate)
    }

    /**
     * Reduces a [FunctionReference] by reducing its argument expressions and aggregating them.
     * The function is not resolved or invoked, and parameter names are not visited separately.
     *
     * @param reference The function call whose argument expressions are visited in list order.
     * @return The argument results reduced from left to right.
     * @throws UnsupportedOperationException If there are no arguments.
     */
    public fun visitFunctionReference(reference: FunctionReference): T {
        return reference.arguments.map { [_, expr] -> visitExpr(expr) }.reduce(::aggregate)
    }

    /**
     * Reduces a numeric literal. By default returns [createDefaultValue].
     *
     * @param literal The numeric literal being visited; its value is not inspected by default.
     * @return The default leaf result.
     */
    public fun visitNumberLiteral(literal: NumberLiteral): T = createDefaultValue()

    /**
     * Reduces a string literal. By default returns [createDefaultValue].
     *
     * @param literal The string literal being visited; its value is not inspected by default.
     * @return The default leaf result.
     */
    public fun visitStringLiteral(literal: StringLiteral): T = createDefaultValue()
}