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

package dev.karmakrafts.fluently.reactive

import dev.karmakrafts.fluently.LocalizationFile
import dev.karmakrafts.fluently.eval.EvaluationContext
import dev.karmakrafts.fluently.eval.Function
import dev.karmakrafts.fluently.eval.FunctionBuilder
import dev.karmakrafts.fluently.expr.DefaultExprScope
import dev.karmakrafts.fluently.expr.Expr
import dev.karmakrafts.fluently.expr.ExprScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlin.js.JsName
import kotlin.jvm.JvmName

/**
 * Builder DSL for constructing a [ReactiveEvaluationContext].
 *
 * Use [variable] to supply static expressions or expression flows and [function] to register
 * Fluent functions. Expression factories from [ExprScope] are available in the builder.
 * Registrations replace earlier entries with the same name, including across static and reactive
 * overloads. Neither registration nor [build] collects flows or evaluates expressions.
 * [reactiveEvaluationContext] configures a new builder and builds a context in one call.
 */
public class ReactiveEvaluationContextBuilder @PublishedApi internal constructor() : ExprScope by DefaultExprScope {
    @PublishedApi
    internal val functions: HashMap<String, Function> = HashMap()
    private val variables: HashMap<String, Flow<Expr>> = HashMap()

    /**
     * Adds functions, replacing registrations with matching keys.
     *
     * @param functions Functions indexed by the names used to resolve calls.
     */
    public fun functions(functions: Map<String, Function>) {
        this.functions += functions
    }

    /**
     * Adds static expressions as single-emission flows, replacing variables with matching keys.
     *
     * @param variables Variable expressions indexed by name; expressions are not evaluated here.
     */
    public fun variables(variables: Map<String, Expr>) {
        this.variables += variables.mapValues { [_, value] -> flowOf(value) }
    }

    /**
     * Adds expression flows without collecting them, replacing variables with matching keys.
     *
     * @param variables Expression flows indexed by variable name.
     */
    @JsName("variablesReactive")
    @JvmName("variablesReactive")
    public fun variables(variables: Map<String, Flow<Expr>>) {
        this.variables += variables
    }

    /**
     * Registers an expression as a single-emission flow, replacing any variable with the same name.
     *
     * @param name Name used by variable references.
     * @param value Expression to supply without evaluating it; it need not be a literal.
     */
    public fun variable(name: String, value: Expr) {
        variables[name] = flowOf(value)
    }

    /**
     * Registers an expression flow without collecting it, replacing any variable with the same name.
     *
     * @param name Name used by variable references.
     * @param value Flow supplying expressions for subsequent evaluation contexts.
     */
    public fun variable(name: String, value: Flow<Expr>) {
        variables[name] = value
    }

    /**
     * Builds and registers a function immediately, replacing any registration under [name].
     *
     * @param name Name used for both the function definition and its registration.
     * @param block Configuration applied once to a new [FunctionBuilder].
     */
    public inline fun function(name: String, block: FunctionBuilder.() -> Unit) {
        functions[name] = FunctionBuilder(name).apply(block).build()
    }

    /**
     * Builds a [ReactiveEvaluationContext] for the provided [file] without collecting any flows.
     *
     * Function and variable registration maps are copied, so later registrations on this builder
     * do not affect the result. Function objects and flow references are shared, not cloned.
     * [ReactiveEvaluationContext.asContextFlow] collects the inputs and combines their latest
     * values only after the file and every variable have emitted at least once.
     *
     * @param file Flow of localization files used for reference resolution.
     * @return A context containing shallow snapshots of this builder's registration maps.
     */
    public fun build(file: Flow<LocalizationFile>): ReactiveEvaluationContext = ReactiveEvaluationContext( // @formatter:off
        file = file,
        functions = functions.toMap(),
        variables = variables.toMap()
    ) // @formatter:on
}

/**
 * Specification block (DSL) used by [ReactiveEvaluationContextBuilder].
 *
 * This typealias represents the builder lambda that configures reactive variables and
 * functions before creating a [ReactiveEvaluationContext]. The block runs synchronously during
 * [reactiveEvaluationContext], not once per flow collection or emission.
 */
public typealias ReactiveEvaluationContextSpec = ReactiveEvaluationContextBuilder.() -> Unit

/**
 * Creates a [ReactiveEvaluationContext] for the given [file] using a builder [spec].
 *
 * This is a convenience for `ReactiveEvaluationContextBuilder().apply(spec).build(file)`.
 * Configuration runs immediately; no input flows are collected until the resulting
 * [ReactiveEvaluationContext.asContextFlow] is collected.
 *
 * @param file Flow of localization files used for reference resolution.
 * @param spec Configuration applied once to a new builder.
 * @return A context with shallow copies of the configured registration maps.
 */
public inline fun reactiveEvaluationContext( // @formatter:off
    file: Flow<LocalizationFile>,
    spec: ReactiveEvaluationContextSpec
): ReactiveEvaluationContext { // @formatter:on
    return ReactiveEvaluationContextBuilder().apply(spec).build(file)
}

/**
 * Converts a non-reactive [EvaluationContext] into a [ReactiveEvaluationContext].
 *
 * Captures the current [EvaluationContext.file] and each entry of [EvaluationContext.variables]
 * in single-emission flows that emit the same captured objects on each collection. The variable
 * registration map is copied, but [EvaluationContext.functions] is retained by reference.
 * No values are cloned, and later variable-map changes do not update these flows.
 *
 * The original [EvaluationContext.parentStack] is not retained. Contexts subsequently emitted by
 * [ReactiveEvaluationContext.asContextFlow] have fresh stacks. This conversion does not collect
 * flows, evaluate expressions, or observe changes to the original context.
 *
 * @return Reactive inputs wrapping the captured file and expressions and sharing the functions map.
 */
public fun EvaluationContext.asReactive(): ReactiveEvaluationContext {
    return ReactiveEvaluationContext(flowOf(file), functions, variables.mapValues { [_, value] -> flowOf(value) })
}