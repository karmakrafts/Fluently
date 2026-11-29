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

package dev.karmakrafts.fluently.element

/**
 * A convenience base class for traversing Fluent AST elements when you only need side effects.
 *
 * This class specializes [ElementReducer] with a `Unit` result type and provides
 * no-op defaults for aggregation. Traversal and its empty-collection restrictions are inherited
 * from [ElementReducer]; overriding a visit method replaces its default child traversal.
 *
 * @constructor Creates a visitor with no-op leaf and aggregation results.
 * @see ElementReducer
 */
public abstract class ElementVisitor : ElementReducer<Unit> {
    /**
     * Supplies the no-op result for leaf visits.
     *
     * @return [Unit].
     */
    override fun createDefaultValue(): Unit = Unit

    /**
     * Discards both already-computed child results and returns [Unit].
     *
     * @param aggregate Previous traversal result.
     * @param value Next traversal result.
     * @return [Unit].
     */
    override fun aggregate(aggregate: Unit, value: Unit): Unit = Unit
}