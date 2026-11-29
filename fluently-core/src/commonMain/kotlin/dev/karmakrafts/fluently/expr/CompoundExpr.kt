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

import dev.karmakrafts.fluently.element.PatternElement
import dev.karmakrafts.fluently.eval.EvaluationContext
import dev.karmakrafts.fluently.util.TokenRange

/**
 * Concatenation of multiple [PatternElement]s into a single string expression.
 *
 * This node represents the common case of a message pattern mixing text and inline expressions.
 * Its type is always [ExprType.STRING].
 *
 * @constructor Creates an expression from the supplied source range and ordered elements.
 * @property tokenRange The source token range associated with this expression.
 * @property elements The ordered list of pattern elements to be concatenated without separators.
 */
public data class CompoundExpr( // @formatter:off
    override val tokenRange: TokenRange,
    public val elements: List<PatternElement>
) : Expr { // @formatter:on
    /** Returns [ExprType.STRING] without inspecting [elements] or [context]. */
    override fun getType(context: EvaluationContext): ExprType {
        return ExprType.STRING
    }

    /**
     * Evaluates [elements] in order using [context] and concatenates their results without separators.
     * An empty list produces an empty string; failures from individual elements propagate.
     */
    override fun evaluate(context: EvaluationContext): String {
        return elements.joinToString("") { element -> element.evaluate(context) }
    }
}

/**
 * Creates a concatenation expression with a synthetic token range.
 *
 * @param elements The pattern elements in evaluation order; the list is not copied.
 * @return An expression that concatenates the elements without separators.
 */
public fun ExprScope.compound(elements: List<PatternElement>): CompoundExpr = CompoundExpr(
    tokenRange = TokenRange.synthetic, elements = elements
)