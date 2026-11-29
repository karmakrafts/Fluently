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
 * The type reported by [Expr.getType] for a Fluent expression.
 *
 * Evaluation returns strings for both types. The distinction is used to validate function arguments
 * and to preserve numeric values when binding term arguments.
 */
public enum class ExprType {
    /** A string value, including literals and formatted or concatenated expression results. */
    STRING,

    /** A numeric value whose evaluated string can be interpreted as a number. */
    NUMBER
}