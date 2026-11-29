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

import dev.karmakrafts.fluently.expr.Expr
import dev.karmakrafts.fluently.expr.ExprScope
import dev.karmakrafts.fluently.expr.bool
import dev.karmakrafts.fluently.expr.enum
import dev.karmakrafts.fluently.expr.number
import dev.karmakrafts.fluently.expr.string
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapLatest

/**
 * Maps strings to string literal expressions with synthetic token ranges.
 *
 * Mapping starts when the returned flow is collected and collects [flow] anew for each collection.
 * Uses [mapLatest], cancelling the previous transformation when a new value arrives; it adds no
 * sharing or caching. Upstream failures and cancellation propagate to the collector.
 *
 * @param flow Source of string values, retained without immediate collection.
 * @return A flow of string literals, without evaluating them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
public fun ExprScope.string(flow: Flow<String>): Flow<Expr> = flow.mapLatest { value ->
    string(value)
}

/**
 * Maps numbers to number literal expressions with synthetic token ranges.
 *
 * Mapping starts when the returned flow is collected and collects [flow] anew for each collection.
 * Uses [mapLatest], cancelling the previous transformation when a new value arrives; it adds no
 * sharing or caching. Upstream failures and cancellation propagate to the collector.
 *
 * @param flow Source of numeric values, retained without immediate collection.
 * @return A flow of number literals retaining the supplied numeric values, without evaluating them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
public fun ExprScope.number(flow: Flow<Number>): Flow<Expr> = flow.mapLatest { value ->
    number(value)
}

/**
 * Maps booleans to string literals containing `"true"` or `"false"`, with synthetic token ranges.
 * These are string expressions, not a distinct boolean expression type.
 *
 * Mapping starts when the returned flow is collected and collects [flow] anew for each collection.
 * Uses [mapLatest], cancelling the previous transformation when a new value arrives; it adds no
 * sharing or caching. Upstream failures and cancellation propagate to the collector.
 *
 * @param flow Source of boolean values, retained without immediate collection.
 * @return A flow of string literals representing the booleans, without evaluating them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
public fun ExprScope.bool(flow: Flow<Boolean>): Flow<Expr> = flow.mapLatest { value ->
    bool(value)
}

/**
 * Maps enum constants to string literals containing their lowercased names, with synthetic token ranges.
 * Uses [Enum.name] and Kotlin's invariant casing rules, not the constant's `toString()` result.
 *
 * Mapping starts when the returned flow is collected and collects [flow] anew for each collection.
 * Uses [mapLatest], cancelling the previous transformation when a new value arrives; it adds no
 * sharing or caching. Upstream failures and cancellation propagate to the collector.
 *
 * @param flow Source of enum constants, retained without immediate collection.
 * @return A flow of string literals representing enum names, without evaluating them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
public fun ExprScope.enum(flow: Flow<Enum<*>>): Flow<Expr> = flow.mapLatest { value ->
    enum(value)
}