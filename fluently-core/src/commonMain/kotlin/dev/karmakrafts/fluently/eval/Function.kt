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

package dev.karmakrafts.fluently.eval

import dev.karmakrafts.fluently.expr.Expr
import dev.karmakrafts.fluently.expr.ExprScope
import dev.karmakrafts.fluently.expr.ExprType

/**
 * Callback invoked to implement a Fluent function.
 *
 * The receiver provides [ExprScope] factories. `ctx` is the current [EvaluationContext], and `args`
 * maps matched parameter names to the original, unevaluated argument expressions. The caller checks
 * supplied argument types before invoking the callback but does not require every parameter to be
 * supplied. The callback must handle any required missing arguments itself.
 *
 * Returns an [Expr] that the caller evaluates in the same context to obtain the function result.
 */
public typealias FunctionCallback = ExprScope.(ctx: EvaluationContext, args: Map<String, Expr>) -> Expr

/**
 * A callable function available to expressions during evaluation.
 *
 * Function-call expressions use [parameters] to match and type-check supplied arguments and
 * [returnType] for type queries. This definition itself performs no validation and does not check
 * the callback result against the declared return type. Collections are retained without copying.
 *
 * @constructor Creates a function definition with the supplied signature and implementation.
 * @property name The function's declared identifier; registration keys control lookup.
 * @property returnType The static [ExprType] returned by this function.
 * @property parameters Ordered parameter list as pairs of (name, type).
 * @property callback The implementation invoked when the function is called.
 */
public data class Function(
    public val name: String,
    public val returnType: ExprType,
    public val parameters: List<Pair<String, ExprType>>,
    public val callback: FunctionCallback
)