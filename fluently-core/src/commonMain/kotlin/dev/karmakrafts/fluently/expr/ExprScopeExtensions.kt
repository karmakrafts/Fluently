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

/**
 * Creates a string literal containing `"true"` or `"false"`, with a synthetic token range.
 *
 * @param value The boolean to represent as a string, not a distinct boolean expression type.
 * @return A [StringLiteral] with type [ExprType.STRING].
 */
public fun ExprScope.bool(value: Boolean): Expr = string(value.toString())

/**
 * Creates a string literal from an enum constant's lowercased name, with a synthetic token range.
 *
 * @param value The enum constant whose [Enum.name] is lowercased using Kotlin's invariant casing rules.
 * @return A [StringLiteral] with type [ExprType.STRING]; the enum's `toString()` is not used.
 */
public fun ExprScope.enum(value: Enum<*>): Expr = string(value.name.lowercase())