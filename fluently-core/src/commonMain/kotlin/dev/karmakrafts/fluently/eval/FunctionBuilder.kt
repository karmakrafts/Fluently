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

import dev.karmakrafts.fluently.expr.DefaultExprScope
import dev.karmakrafts.fluently.expr.ExprScope
import dev.karmakrafts.fluently.expr.ExprType
import dev.karmakrafts.fluently.expr.string

/**
 * DSL builder for declaring a [Function].
 *
 * Instances are created by [EvaluationContextBuilder.function] and configured by setting [returnType],
 * adding [parameter]s, and providing an [action] (the callback body).
 * Without an action, the function returns an empty string expression. Expression factories from
 * [ExprScope] are available for constructing callback results.
 *
 * @constructor Creates a builder for a function with the given name.
 * @param name Declared name of the function produced by [build].
 */
public class FunctionBuilder(private val name: String) : ExprScope by DefaultExprScope {
    /** The function's static return type. Defaults to [ExprType.STRING]. */
    public var returnType: ExprType = ExprType.STRING
    private val parameters: ArrayList<Pair<String, ExprType>> = ArrayList()
    internal var callback: FunctionCallback = { _, _ -> string("") }

    /**
     * Appends a parameter in positional argument order without checking for duplicate names.
     *
     * @param name Parameter name used for named arguments and callback argument lookup.
     * @param type Expected expression type for supplied arguments.
     */
    public fun parameter(name: String, type: ExprType) {
        parameters += name to type
    }

    /**
     * Replaces the function implementation.
     *
     * @param callback Body receiving the context and unevaluated argument expressions.
     */
    public fun action(callback: FunctionCallback) {
        this.callback = callback
    }

    /**
     * Creates a function using the current return type and callback, without validating its signature.
     * The parameter list is shared with this builder, so later [parameter] calls affect built functions.
     *
     * @return A function definition using this builder's current configuration.
     */
    public fun build(): Function = Function( // @formatter:off
        name = name,
        returnType = returnType,
        parameters = parameters,
        callback = callback
    ) // @formatter:on
}