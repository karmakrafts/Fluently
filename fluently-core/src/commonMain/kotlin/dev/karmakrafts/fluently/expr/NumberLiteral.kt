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
import dev.karmakrafts.fluently.util.TokenRange

/**
 * A numeric literal expression.
 *
 * Evaluation uses `Double.toString()` for [Double] values and `Long.toString()` after conversion
 * for every other [Number] implementation, including [Float]. It does not apply locale formatting.
 *
 * @constructor Creates a numeric literal from a source range and number without normalizing it.
 * @property tokenRange The source token range associated with this literal.
 * @property value The stored number; only [Double] values retain a fractional part during evaluation.
 */
public data class NumberLiteral( // @formatter:off
    override val tokenRange: TokenRange,
    public val value: Number
) : Expr { // @formatter:on
    /** True if [value] is specifically a [Double], not any other floating-point number type. */
    inline val isDouble: Boolean
        get() = value is Double

    /** Returns [ExprType.NUMBER] independently of [context] and the concrete number type. */
    override fun getType(context: EvaluationContext): ExprType {
        return ExprType.NUMBER
    }

    /**
     * Returns [value] as a double string when [isDouble], or as a converted long string otherwise.
     * The supplied [context] is not used.
     */
    override fun evaluate(context: EvaluationContext): String {
        return if (isDouble) value.toDouble().toString()
        else value.toLong().toString()
    }
}

/**
 * Creates a numeric literal with a synthetic token range.
 *
 * @param value The number to store; non-[Double] values are converted to long during evaluation.
 * @return A literal with type [ExprType.NUMBER].
 */
public fun ExprScope.number(value: Number): NumberLiteral = NumberLiteral(TokenRange.synthetic, value)