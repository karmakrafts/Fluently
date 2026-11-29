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

import dev.karmakrafts.fluently.eval.EvaluationContext
import dev.karmakrafts.fluently.eval.FluentlyEvaluationException
import dev.karmakrafts.fluently.util.TokenRange

/**
 * Reference to a message, message attribute, or variable within the current file or context.
 *
 * The [referenceType] determines how [name] (and optionally [attributeName]) are interpreted.
 * Message and attribute references are resolved from the [EvaluationContext.file], while variable
 * references are taken from [EvaluationContext.variables].
 *
 * @constructor Creates a reference without resolving its target or validating its attribute name.
 * @property tokenRange The source token range used for missing-target and cycle errors.
 * @property referenceType The kind of target being referenced.
 * @property name The identifier of the message or variable being referenced.
 * @property attributeName The required non-null attribute name when [referenceType] is [Type.ATTRIBUTE];
 * ignored for other reference types.
 */
public data class Reference( // @formatter:off
    override val tokenRange: TokenRange,
    public val referenceType: Type,
    public val name: String,
    public val attributeName: String?
) : Expr { // @formatter:on
    /** The supported kinds of references. */
    public enum class Type {
        /** A message value in the current localization file, identified by [Reference.name]. */
        MESSAGE,

        /** An attribute of a message, identified by [Reference.name] and [Reference.attributeName]. */
        ATTRIBUTE,

        /** An expression in [EvaluationContext.variables], identified by [Reference.name]. */
        VARIABLE
    }

    /**
     * Returns the referenced variable's type, or [ExprType.STRING] if the variable is missing.
     * Message and attribute references always report [ExprType.STRING] without resolving their targets.
     * Errors from a variable expression's type lookup propagate.
     */
    override fun getType(context: EvaluationContext): ExprType {
        return if (referenceType == Type.VARIABLE) context.variables[name]?.getType(context) ?: ExprType.STRING
        else ExprType.STRING
    }

    /**
     * Resolves and evaluates the target using [context]. Message and attribute targets are checked
     * against the context's parent stack before evaluation; variable expressions are evaluated directly.
     *
     * @return The target's evaluated value, or `"<missing:NAME>"` for a missing variable.
     * @throws FluentlyEvaluationException If a message or attribute is missing or already on the parent stack.
     * @throws NullPointerException If an attribute reference has a null [attributeName].
     */
    override fun evaluate(context: EvaluationContext): String {
        return when (referenceType) {
            Type.MESSAGE -> {
                val message = context.file[name] ?: throw FluentlyEvaluationException( // @formatter:off
                    message = "No message named '$name'",
                    tokenRange = tokenRange
                ) // @formatter:on
                if (context.hasVisitedParent(message)) {
                    throw FluentlyEvaluationException(
                        message = "Message '$name' cannot reference itself (${context.getParentCycle()})",
                        tokenRange = tokenRange
                    )
                }
                message.evaluate(context)
            }

            Type.ATTRIBUTE -> {
                val attribute = context.file[name, attributeName!!] ?: throw FluentlyEvaluationException( // @formatter:off
                    message = "No attribute named '$name.$attributeName'",
                    tokenRange = tokenRange
                ) // @formatter:on
                if (context.hasVisitedParent(attribute)) {
                    throw FluentlyEvaluationException(
                        message = "Attribute '$name.$attributeName' cannot reference itself (${context.getParentCycle()})",
                        tokenRange = tokenRange
                    )
                }
                attribute.evaluate(context)
            }

            Type.VARIABLE -> context.variables[name]?.evaluate(context) ?: "<missing:$name>"
        }
    }
}

/**
 * Creates a reference with a synthetic token range, without resolving or validating its target.
 *
 * @param type The kind of target to resolve.
 * @param name The message or variable identifier.
 * @param attributeName The attribute identifier, required for [Reference.Type.ATTRIBUTE] and ignored otherwise.
 * @return A reference resolved against the context when evaluated.
 */
public fun ExprScope.reference(type: Reference.Type, name: String, attributeName: String? = null): Reference = Reference( // @formatter:off
    tokenRange = TokenRange.synthetic,
    referenceType = type,
    name = name,
    attributeName = attributeName
) // @formatter:on