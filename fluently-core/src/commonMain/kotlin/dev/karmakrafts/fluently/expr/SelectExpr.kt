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
 * A selection expression that chooses among variants based on the value of [variable].
 *
 * Each entry in [variants] maps a selector key expression to a [Variant]. Map keys are evaluated
 * in iteration order and compared by exact string equality; there is no plural-category or numeric
 * coercion. The first matching entry wins. If none matches, the first default variant is used.
 * The overall type is always [ExprType.STRING].
 *
 * @constructor Creates a selection without validating its keys or the presence or uniqueness of a default.
 * @property tokenRange The source token range associated with this expression.
 * @property variable The selector expression whose string value is compared to variant keys.
 * @property variants The mapping from key expressions to their corresponding [Variant].
 */
public data class SelectExpr( // @formatter:off
    override val tokenRange: TokenRange,
    public val variable: Expr,
    public val variants: Map<Expr, Variant>
) : Expr { // @formatter:on
    /**
     * Describes a single selectable variant.
     *
     * @constructor Creates a variant without validating that [key] matches its enclosing map key.
     * @property key The variant's key metadata; selection uses the enclosing [SelectExpr.variants]
     * map key rather than this property.
     * @property elements The pattern elements concatenated without separators when this variant is selected.
     * @property isDefault Whether this variant can be used as the fallback; defaults to `false`.
     */
    public data class Variant( // @formatter:off
        public val key: Expr,
        public val elements: List<PatternElement>,
        public val isDefault: Boolean = false
    ) // @formatter:on

    /**
     * The first variant marked as default, in map value iteration order.
     *
     * @throws NoSuchElementException If no variant is marked as default.
     */
    inline val defaultVariant: Variant
        get() = variants.values.first { variant -> variant.isDefault }

    /** Returns [ExprType.STRING] without evaluating the selector or variants in [context]. */
    override fun getType(context: EvaluationContext): ExprType {
        return ExprType.STRING
    }

    /**
     * Evaluates [variable] once, then map keys until a matching string value is found, using [context].
     * Only the selected variant's elements are evaluated and concatenated; an empty list yields an empty string.
     *
     * @throws NoSuchElementException If no key matches and no default variant exists.
     */
    override fun evaluate(context: EvaluationContext): String {
        val value = variable.evaluate(context)
        for ([key, variant] in variants) {
            val keyValue = key.evaluate(context)
            if (keyValue != value) continue
            return variant.elements.joinToString("") { element -> element.evaluate(context) }
        }
        return defaultVariant.elements.joinToString("") { element -> element.evaluate(context) }
    }
}

/**
 * Creates a selection expression with a synthetic token range, without validating its variants.
 *
 * @param variable The expression whose evaluated string is compared to evaluated map keys.
 * @param variants The map of selector keys to variants, retained without copying; iteration order
 * determines match precedence and which default is used. A default is needed when no key matches.
 * @return An expression that evaluates only the selected variant's elements.
 */
public fun ExprScope.select(variable: Expr, variants: Map<Expr, SelectExpr.Variant>): SelectExpr = SelectExpr(
    tokenRange = TokenRange.synthetic, variable = variable, variants = variants
)