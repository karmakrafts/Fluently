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
 * A string literal expression returned unchanged during evaluation, without unescaping or formatting.
 *
 * @constructor Creates a string literal from a source range and its already-decoded value.
 * @property tokenRange The source token range associated with this literal.
 * @property value The string returned by [evaluate].
 */
public data class StringLiteral( // @formatter:off
    override val tokenRange: TokenRange,
    public val value: String
) : Expr { // @formatter:on
    /** Returns [ExprType.STRING] independently of [context]. */
    override fun getType(context: EvaluationContext): ExprType = ExprType.STRING

    /** Returns [value] unchanged, without consulting [context]. */
    override fun evaluate(context: EvaluationContext): String = value
}

/**
 * Creates a string literal with a synthetic token range.
 *
 * @param value The string to store unchanged; no unescaping or interpolation is performed.
 * @return A literal with type [ExprType.STRING].
 */
public fun ExprScope.string(value: String): StringLiteral = StringLiteral(
    tokenRange = TokenRange.synthetic, value = value
)