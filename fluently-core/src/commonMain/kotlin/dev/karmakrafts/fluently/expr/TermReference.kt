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

package dev.karmakrafts.fluently.expr

import dev.karmakrafts.fluently.eval.EvaluationContext
import dev.karmakrafts.fluently.eval.FluentlyEvaluationException
import dev.karmakrafts.fluently.util.TokenRange

/**
 * Represents a reference to a Fluent term within an expression tree.
 *
 * A term reference points to a term defined in the current localization file and
 * may optionally reference a specific attribute of that term. It can also be
 * parameterized with argument expressions. All arguments are evaluated in the caller's context,
 * converted to string or numeric literals according to their reported types, and overlaid on the
 * caller's variables for the target evaluation. Arguments override existing variables with the same
 * names; other caller variables remain available.
 *
 * @constructor Creates a term reference without resolving the term, attribute, or arguments.
 * @property tokenRange The source token range used for missing-target and cycle errors.
 * @property entryName The term's name as stored in the localization file, without the Fluent `-` prefix.
 * @property attribName The term attribute to evaluate, or `null` to evaluate the term's value.
 * @property arguments The named argument expressions evaluated eagerly in the caller's context.
 */
public data class TermReference( // @formatter:off
    override val tokenRange: TokenRange,
    public val entryName: String,
    public val attribName: String?,
    public val arguments: Map<String, Expr>
) : Expr { // @formatter:on
    /** True if at least one argument binding was supplied. */
    inline val isParametrized: Boolean
        get() = arguments.isNotEmpty()

    /** Returns [ExprType.STRING] without resolving the target or checking arguments in [context]. */
    override fun getType(context: EvaluationContext): ExprType {
        return ExprType.STRING
    }

    private fun argumentContext(context: EvaluationContext): EvaluationContext {
        return context.overlayVariables(arguments.mapValues { (_, expr) ->
            val type = expr.getType(context)
            val value = expr.evaluate(context)
            when (type) {
                ExprType.STRING -> StringLiteral(expr.tokenRange, value)
                ExprType.NUMBER -> NumberLiteral(expr.tokenRange, value.toLongOrNull() ?: value.toDouble())
            }
        })
    }

    /**
     * Resolves the term or term attribute in [context], checks for a parent cycle, and evaluates
     * the target with eagerly evaluated argument bindings overlaid on the context's variables.
     * Numeric arguments are parsed as long values when possible and as doubles otherwise.
     *
     * @return The evaluated term or attribute value.
     * @throws FluentlyEvaluationException If the term or attribute is missing or already on the parent stack.
     * @throws NumberFormatException If an argument reports [ExprType.NUMBER] but evaluates to an unparseable number.
     */
    override fun evaluate(context: EvaluationContext): String {
        val term = context.file.terms().find { term -> term.name == entryName } ?: throw FluentlyEvaluationException( // @formatter:off
            message = "No term named '$entryName'",
            tokenRange = tokenRange
        ) // @formatter:on
        // This is a term reference
        if(attribName == null) { // @formatter:off
            if(context.hasVisitedParent(term)) {
                throw FluentlyEvaluationException( // @formatter:off
                    message = "Term '$term' cannot reference itself (${context.getParentCycle()})",
                    tokenRange = tokenRange
                ) // @formatter:on
            }
            return term.evaluate(argumentContext(context))
        } // @formatter:on
        // Otherwise this is a reference to a term attribute
        val attribute = term.attributes[attribName] ?: throw FluentlyEvaluationException( // @formatter:off
            message = "No term attribute named '$attribName' on term '$entryName'",
            tokenRange = tokenRange
        ) // @formatter:on
        if (context.hasVisitedParent(attribute)) {
            throw FluentlyEvaluationException( // @formatter:off
                message = "Attribute '$entryName.$attribName' cannot reference itself (${context.getParentCycle()})",
                tokenRange = tokenRange
            ) // @formatter:on
        }
        return attribute.evaluate(argumentContext(context))
    }
}

/**
 * Creates a term reference with a synthetic token range, without resolving or validating its target.
 *
 * @param entryName The stored term name without the Fluent `-` prefix.
 * @param attribName The term attribute name, or `null` for the term's value.
 * @param arguments Named expressions to evaluate in the caller's context and overlay as target variables;
 * the map is not copied. Defaults to no additional bindings.
 * @return A reference to a term or one of its attributes.
 */
public fun ExprScope.termReference(
    entryName: String, attribName: String? = null, arguments: Map<String, Expr> = emptyMap()
): TermReference = TermReference(
    tokenRange = TokenRange.synthetic, entryName = entryName, attribName = attribName, arguments = arguments
)