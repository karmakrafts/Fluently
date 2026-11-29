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

import dev.karmakrafts.fluently.LocalizationFile
import dev.karmakrafts.fluently.expr.DefaultExprScope
import dev.karmakrafts.fluently.expr.Expr
import dev.karmakrafts.fluently.expr.ExprScope

/**
 * Builder DSL for constructing an [EvaluationContext].
 *
 * Use [variable] helpers to declare runtime variables and [function] to register Fluent functions
 * before calling the internal [build] method via the extension [Evaluable.evaluate].
 */
public class EvaluationContextBuilder @PublishedApi internal constructor() : ExprScope by DefaultExprScope {
    @PublishedApi
    internal val functions: HashMap<String, Function> = HashMap()

    @PublishedApi
    internal val variables: HashMap<String, Expr> = HashMap()

    /** Adds all given functions to the function map of this builder instance. */
    public fun functions(functions: Map<String, Function>) {
        this.functions += functions
    }

    /** Adds all given variables to the variable map of this builder instance. */
    public fun variables(variables: Map<String, Expr>) {
        this.variables += variables
    }

    /** Adds the given expression (literal) as a value under [name]. */
    public fun variable(name: String, value: Expr) {
        variables[name] = value
    }

    /** Registers a function named [name]. */
    public fun function(name: String, function: Function) {
        functions[name] = function
    }

    /** Registers a function named [name] using a [FunctionBuilder] DSL. */
    public inline fun function(name: String, block: FunctionBuilder.() -> Unit) {
        functions[name] = FunctionBuilder(name).apply(block).build()
    }

    /**
     * Builds an [EvaluationContext] for the provided [file].
     *
     * Normally not called directly; prefer [Evaluable.evaluate]. Marked [PublishedApi] to make it
     * accessible to inline call sites while keeping the constructor internal.
     */
    public fun build(file: LocalizationFile): EvaluationContext = EvaluationContext( // @formatter:off
        file = file,
        functions = functions,
        variables = variables
    ) // @formatter:on
}

/**
 * Specification block (DSL) used by [EvaluationContextBuilder].
 *
 * This typealias represents the builder lambda that configures variables and functions
 * before creating an [EvaluationContext].
 */
public typealias EvaluationContextSpec = EvaluationContextBuilder.() -> Unit

/**
 * Creates an [EvaluationContext] for the given [file] using a builder [spec].
 *
 * This is a convenience for `EvaluationContextBuilder().apply(spec).build(file)`.
 * Typical usage is to pass variables and functions needed by message evaluation.
 */
public inline fun evaluationContext(file: LocalizationFile, spec: EvaluationContextSpec): EvaluationContext {
    return EvaluationContextBuilder().apply(spec).build(file)
}