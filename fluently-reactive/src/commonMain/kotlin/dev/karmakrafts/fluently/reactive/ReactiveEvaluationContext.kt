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
import dev.karmakrafts.fluently.eval.evaluationContext
import dev.karmakrafts.fluently.expr.Expr
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/**
 * Reactive inputs for producing [EvaluationContext] snapshots through [asContextFlow].
 *
 * Construction does not collect any flows. The constructor retains the supplied maps and flows
 * without defensive copies; use [ReactiveEvaluationContextBuilder] to snapshot builder registrations.
 * Changes must be emitted by the inputs to trigger new evaluation contexts.
 *
 * @property file Flow of localization files used to resolve messages and terms.
 * @property functions Functions indexed by lookup name, copied into each emitted context.
 * @property variables Expression flows indexed by variable name, combined using their latest values.
 */
public data class ReactiveEvaluationContext( // @formatter:off
    public val file: Flow<LocalizationFile>,
    public val functions: Map<String, Function>,
    public val variables: Map<String, Flow<Expr>>
) { // @formatter:on
    /**
     * Produces a cold flow of contexts containing the latest file and variable expressions.
     *
     * Each collection collects [file] and all registered variable flows. No context is emitted
     * until the file and every variable have emitted at least once. With no variables, an empty
     * variable map is supplied immediately, so only the first file emission is required.
     * Thereafter, [combine] uses the latest values when inputs change; this is not a zip and
     * does not guarantee a separate context for every intermediate upstream emission.
     * An input that never emits prevents context emission. Upstream failures and cancellation
     * propagate through the returned flow; no sharing, caching, or recovery is added.
     *
     * Variable names and flow references are captured when this method is called. Each emitted
     * context copies the current [functions] and combined variable mappings and has a fresh parent
     * stack. These are shallow snapshots: files, functions, and expressions are not cloned, and
     * [EvaluationContext.parentStack] remains mutable. Expressions are not evaluated here.
     *
     * @return A flow that assembles contexts when collected, without collecting anything immediately.
     */
    public fun asContextFlow(): Flow<EvaluationContext> {
        val variableValues = variables.values.toList()
        val variableFlow = if (variableValues.isEmpty()) {
            flowOf(emptyMap<String, Expr>())
        }
        else {
            val variableNames = variables.keys.toList()
            combine(variableValues) { values ->
                variableNames.mapIndexed { index, name -> name to values[index] }.toMap()
            }
        }
        return combine(file, variableFlow) { file, variables ->
            evaluationContext(file) {
                functions(functions)
                variables(variables)
            }
        }
    }

    /**
     * Returns a new context that combines this context with [other].
     *
     * The resulting context:
     * - uses this [file],
     * - merges [functions] with [other]'s functions (values from [other] override on key collision),
     * - merges [variables] with [other]'s variables (values from [other] override on key collision),
     *
     * No flows are collected or combined by this operation; merging is by registration name.
     *
     * @param other Context supplying overriding registrations; its file flow is ignored.
     * @return A context with merged maps and this context's file flow.
     */
    public operator fun plus(other: ReactiveEvaluationContext): ReactiveEvaluationContext {
        return copy( // @formatter:off
            functions = functions + other.functions,
            variables = variables + other.variables
        ) // @formatter:on
    }

    /**
     * Creates a new context with [functions] overlaid on top of the current set.
     * If a function with the same name exists, the provided one takes precedence.
     *
     * @param functions Functions to add or replace by name.
     * @return A context with merged functions and all other properties unchanged.
     */
    public fun overlayFunctions(functions: Map<String, Function>): ReactiveEvaluationContext {
        return copy(functions = this.functions + functions)
    }

    /**
     * Creates a new context with [variables] overlaid on top of the current set.
     * If a variable with the same name exists, the provided one takes precedence.
     * No flows are collected by this operation.
     *
     * @param variables Expression flows to add or replace by name.
     * @return A context with merged variable registrations and all other properties unchanged.
     */
    public fun overlayVariables(variables: Map<String, Flow<Expr>>): ReactiveEvaluationContext {
        return copy(variables = this.variables + variables)
    }
}