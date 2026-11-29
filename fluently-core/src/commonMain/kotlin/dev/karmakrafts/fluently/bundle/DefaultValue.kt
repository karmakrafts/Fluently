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

package dev.karmakrafts.fluently.bundle

import dev.karmakrafts.fluently.eval.EvaluationContextBuilder
import dev.karmakrafts.fluently.expr.Expr
import dev.karmakrafts.fluently.expr.ExprScope
import dev.karmakrafts.fluently.expr.number
import dev.karmakrafts.fluently.expr.string
import kotlinx.serialization.Polymorphic
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/**
 * A polymorphic default value that can seed an [EvaluationContextBuilder] with a variable.
 *
 * Implementations correspond to primitive types supported by the evaluation context. These values are
 * typically declared in a [BundleEntry] and applied when a [LocalizationBundle] loads a locale, so that
 * messages can rely on predefined variables.
 */
@Polymorphic
@Serializable
public sealed interface DefaultValue {
    /**
     * A string default value.
     * @property value The text used to create the string expression.
     */
    @SerialName("string")
    @Serializable
    public data class StringValue(public val value: String) : DefaultValue {
        /** Creates a string expression containing [value] using [scope]. */
        context(scope: ExprScope)
        override fun asExpr(): Expr = scope.string(value)
    }

    /**
     * An integral default value.
     * @property value The number used to create the numeric expression.
     */
    @SerialName("long")
    @Serializable
    public data class LongValue(public val value: Long) : DefaultValue {
        /** Creates a number expression containing [value] using [scope]. */
        context(scope: ExprScope)
        override fun asExpr(): Expr = scope.number(value)
    }

    /**
     * A floating-point default value.
     * @property value The number used to create the numeric expression.
     */
    @SerialName("double")
    @Serializable
    public data class DoubleValue(public val value: Double) : DefaultValue {
        /** Creates a number expression containing [value] using [scope]. */
        context(scope: ExprScope)
        override fun asExpr(): Expr = scope.number(value)
    }

    /**
     * A boolean default represented as a lowercase string expression, not a numeric value.
     * @property value The boolean converted to `"true"` or `"false"` by [asExpr].
     */
    @SerialName("bool")
    @Serializable
    public data class BoolValue(public val value: Boolean) : DefaultValue {
        /** Creates a string expression containing `"true"` or `"false"` using [scope]. */
        context(scope: ExprScope)
        override fun asExpr(): Expr = scope.string(value.toString())
    }

    /**
     * Converts this default to an expression using [scope].
     * Strings and booleans become string expressions; longs and doubles become number expressions.
     *
     * @param scope The expression-construction scope.
     * @return The expression to bind to a default variable.
     */
    context(scope: ExprScope)
    public fun asExpr(): Expr
}

/** Serializer module registering all [DefaultValue] implementations for polymorphic JSON. */
internal val defaultValueSerializer: SerializersModule = SerializersModule {
    polymorphic(DefaultValue::class) {
        subclass(DefaultValue.StringValue::class)
        subclass(DefaultValue.LongValue::class)
        subclass(DefaultValue.DoubleValue::class)
        subclass(DefaultValue.BoolValue::class)
    }
}