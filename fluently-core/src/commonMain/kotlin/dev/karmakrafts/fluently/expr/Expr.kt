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

/**
 * Base contract for all expression nodes in the Fluent AST.
 *
 * Expressions report an [ExprType] within an [EvaluationContext] and inherit string evaluation
 * and source token metadata from [PatternElement]. The reported type describes the expression's
 * value even though evaluation always returns a string.
 */
public sealed interface Expr : PatternElement {
    /**
     * Returns the type of this expression under the provided [context].
     *
     * Implementations may consult functions, variables, or bundle metadata available in the context
     * to determine their type. Type lookup does not evaluate the expression or guarantee that
     * evaluation will succeed; for example, missing variables have type [ExprType.STRING].
     *
     * @param context The evaluation context providing access to functions, variables, and entries.
     * @return The inferred or declared [ExprType] of this expression.
     * @throws dev.karmakrafts.fluently.eval.FluentlyEvaluationException If function resolution
     * required to determine the type fails.
     */
    public fun getType(context: EvaluationContext): ExprType
}