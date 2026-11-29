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
import dev.karmakrafts.fluently.element.Attribute
import dev.karmakrafts.fluently.expr.Expr
import dev.karmakrafts.fluently.util.Named

/**
 * Context object used during evaluation and type checking.
 *
 * It provides access to the current [file] being formatted, registered [functions], and
 * runtime [variables]. It also carries a [parentStack] used for cycle detection when entries
 * reference each other.
 *
 * Instances are typically created via [EvaluationContextBuilder]. Properties cannot be reassigned,
 * but maps are not defensively copied and the parent stack is mutable. Copies and overlays share
 * the same parent stack, so they are not independent stacks for concurrent evaluations.
 *
 * @property file The localization file containing messages and terms to resolve references.
 * @property functions The set of available functions indexed by name.
 * @property variables Variable expressions indexed by name, resolved in this context when used.
 * @property parentStack Mutable stack of currently evaluating parents, most recent first.
 */
@ConsistentCopyVisibility
public data class EvaluationContext @PublishedApi internal constructor(
    public val file: LocalizationFile,
    public val functions: Map<String, Function>,
    public val variables: Map<String, Expr>,
    public val parentStack: ArrayDeque<Named> = ArrayDeque() // Used for multi-level cycle detection
) {
    /**
     * Returns a new context that combines this context with [other].
     *
     * The resulting context:
     * - uses this [file],
     * - merges [functions] with [other]'s functions (values from [other] override on key collision),
     * - merges [variables] with [other]'s variables (values from [other] override on key collision),
     * - reuses the same [parentStack] reference for cycle detection.
     *
     * @param other Context supplying overriding functions and variables; its file and stack are ignored.
     * @return A context with merged maps and this context's file and stack.
     */
    public operator fun plus(other: EvaluationContext): EvaluationContext {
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
     * @return A context with the merged functions and all other properties unchanged.
     */
    public fun overlayFunctions(functions: Map<String, Function>): EvaluationContext {
        return copy(functions = this.functions + functions)
    }

    /**
     * Creates a new context with [variables] overlaid on top of the current set.
     * If a variable with the same name exists, the provided one takes precedence.
     *
     * @param variables Variable expressions to add or replace by name.
     * @return A context with the merged variables and all other properties unchanged.
     */
    public fun overlayVariables(variables: Map<String, Expr>): EvaluationContext {
        return copy(variables = this.variables + variables)
    }

    /**
     * Formats the current stack, most recent first, followed by its first element again.
     * Attributes are written as `entryName.name`; other parents use their names.
     * This formats a diagnostic path without checking whether a cycle actually exists.
     *
     * @return Parent names joined by ` -> `, with the first parent repeated at the end.
     * @throws NoSuchElementException If [parentStack] is empty.
     */
    public fun getParentCycle(): String = (parentStack.toList() + parentStack.first()) //
        .joinToString(" -> ") { element ->
            when (element) {
                is Attribute -> "${element.entryName}.${element.name}"
                else -> element.name
            }
        }

    /**
     * Checks whether [element] is present in [parentStack] using equality.
     *
     * @param element Parent to look for.
     * @return Whether an equal parent is already on the stack.
     */
    public fun hasVisitedParent(element: Named): Boolean = element in parentStack

    /**
     * Pushes [element] onto the front of the cycle-detection stack without checking for duplicates.
     * Pair this call with [popParent], including when evaluation fails.
     *
     * @param element Parent whose evaluation is starting.
     */
    public fun pushParent(element: Named) {
        parentStack.addFirst(element)
    }

    /**
     * Removes the most recently pushed parent from the cycle-detection stack.
     *
     * @throws NoSuchElementException If [parentStack] is empty.
     */
    public fun popParent() {
        parentStack.removeFirst()
    }
}