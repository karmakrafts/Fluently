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
 * Use [variable] to declare runtime variables and [function] to register Fluent functions.
 * Expression factories from [ExprScope] are available in the builder. [evaluationContext] provides
 * a convenience entry point that configures the builder and calls [build].
 */
public class EvaluationContextBuilder @PublishedApi internal constructor() : ExprScope by DefaultExprScope {
    @PublishedApi
    internal val functions: HashMap<String, Function> = HashMap()

    @PublishedApi
    internal val variables: HashMap<String, Expr> = HashMap()

    /**
     * Adds functions, replacing registrations with matching keys.
     *
     * @param functions Functions indexed by the names used to resolve calls.
     */
    public fun functions(functions: Map<String, Function>) {
        this.functions += functions
    }

    /**
     * Adds variable expressions, replacing registrations with matching keys.
     *
     * @param variables Variable expressions indexed by name.
     */
    public fun variables(variables: Map<String, Expr>) {
        this.variables += variables
    }

    /**
     * Registers an expression without evaluating it, replacing any variable with the same name.
     *
     * @param name Name used by variable references.
     * @param value Expression to resolve when the variable is used.
     */
    public fun variable(name: String, value: Expr) {
        variables[name] = value
    }

    /**
     * Registers a function, replacing any registration under [name].
     *
     * @param name Lookup name; this need not match [Function.name].
     * @param function Function definition to register.
     */
    public fun function(name: String, function: Function) {
        functions[name] = function
    }

    /**
     * Builds and registers a function, replacing any registration under [name].
     *
     * @param name Name used for both the function definition and its registration.
     * @param block Configuration applied to a new [FunctionBuilder].
     */
    public inline fun function(name: String, block: FunctionBuilder.() -> Unit) {
        functions[name] = FunctionBuilder(name).apply(block).build()
    }

    /**
     * Builds an [EvaluationContext] for the provided [file].
     *
     * The context retains this builder's function and variable maps rather than taking snapshots.
     * Subsequent registrations on this builder are therefore visible to previously built contexts.
     * Each call creates a fresh parent stack.
     *
     * @param file Localization file used for reference resolution.
     * @return A context backed by this builder's maps.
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
 *
 * @param file Localization file used for reference resolution.
 * @param spec Configuration applied once to a new builder.
 * @return The configured context with an initially empty parent stack.
 */
public inline fun evaluationContext(file: LocalizationFile, spec: EvaluationContextSpec): EvaluationContext {
    return EvaluationContextBuilder().apply(spec).build(file)
}