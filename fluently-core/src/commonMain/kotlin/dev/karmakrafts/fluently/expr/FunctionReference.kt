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
 * Reference to a built-in or user-defined function call in an expression.
 *
 * Functions are resolved from [EvaluationContext.functions] by [name]. Positional and named arguments
 * are supported. Each argument is represented as a pair where the first component is an optional
 * parameter name and the second is the value expression.
 *
 * Arguments are processed in list order. A named argument selects its parameter and moves the
 * positional cursor immediately after that parameter; an unnamed argument consumes the parameter
 * at the cursor. Later assignments to the same parameter replace earlier ones. Argument types
 * are checked using [Expr.getType], but argument expressions are passed unevaluated to the callback.
 * Missing parameters are not rejected here; the callback receives only the supplied bindings.
 *
 * @constructor Creates a function call without resolving the function or validating its arguments.
 * @property tokenRange The source token range used for call-resolution and argument errors.
 * @property name The function identifier to invoke.
 * @property arguments The ordered list of call arguments; each pair is (parameterName?, valueExpr).
 */
public data class FunctionReference( // @formatter:off
    override val tokenRange: TokenRange,
    public val name: String,
    public val arguments: List<Pair<String?, Expr>>
) : Expr { // @formatter:on
    /**
     * Resolves [name] in [context] and returns the function's declared return type.
     * Arguments are neither checked nor evaluated.
     *
     * @throws FluentlyEvaluationException If no function with [name] is registered.
     */
    override fun getType(context: EvaluationContext): ExprType {
        val function = context.functions[name] ?: throw FluentlyEvaluationException( // @formatter:off
            message = "No function named '$name'",
            tokenRange = tokenRange
        ) // @formatter:on
        return function.returnType
    }

    /**
     * Binds and type-checks [arguments], invokes the resolved callback, and evaluates its result
     * using the same [context]. The callback runs with [DefaultExprScope] as its receiver.
     *
     * @return The evaluated callback result, or `"<missing:NAME()>"` if the function disappears
     * from the context's function map between initial resolution and invocation.
     * @throws FluentlyEvaluationException If the function or a named parameter is missing,
     * a positional argument has no corresponding parameter, or an argument type does not match.
     */
    override fun evaluate(context: EvaluationContext): String {
        val function = context.functions[name] ?: throw FluentlyEvaluationException( // @formatter:off
            message = "No function named '$name'",
            tokenRange = tokenRange
        ) // @formatter:on
        val parameters = function.parameters
        val arguments = HashMap<String, Expr>()
        var currentArgIndex = 0
        for (argumentIndex in this.arguments.indices) {
            val [name, value] = this.arguments[argumentIndex]
            val valueType = value.getType(context)
            if (name != null) {
                val parameter =
                    parameters.find { [paramName, _] -> paramName == name } ?: throw FluentlyEvaluationException(
                        message = "No parameter named '$name' in call to function ${this.name}", tokenRange = tokenRange
                    )
                val [_, paramType] = parameter
                if (valueType != paramType) {
                    throw FluentlyEvaluationException(
                        message = "Expected argument of type $paramType for '$name' but got $valueType",
                        tokenRange = tokenRange
                    )
                }
                arguments[name] = value
                currentArgIndex = parameters.indexOf(parameter) + 1
                continue
            }
            val [paramName, paramType] = parameters.getOrNull(currentArgIndex) ?: throw FluentlyEvaluationException(
                message = "Could not match parameter $currentArgIndex for function ${this.name}",
                tokenRange = tokenRange
            )
            if (valueType != paramType) {
                throw FluentlyEvaluationException(
                    message = "Expected argument of type $paramType for '$name' but got $valueType",
                    tokenRange = tokenRange
                )
            }
            arguments[paramName] = value
            currentArgIndex++
        }
        return context.functions[name]?.callback?.invoke(DefaultExprScope, context, arguments)?.evaluate(context)
            ?: "<missing:${name}()>"
    }
}

/**
 * Creates a function call with a synthetic token range, without resolving or validating it.
 *
 * @param name The function identifier to invoke.
 * @param arguments Ordered pairs of optional parameter names and value expressions; the list is not copied.
 * @return A function reference whose argument binding is performed during evaluation.
 */
public fun ExprScope.functionReference(name: String, arguments: List<Pair<String?, Expr>>): FunctionReference =
    FunctionReference( // @formatter:off
        tokenRange = TokenRange.synthetic,
        name = name,
        arguments = arguments
    ) // @formatter:on