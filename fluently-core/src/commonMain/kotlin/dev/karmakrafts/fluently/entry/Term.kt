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

package dev.karmakrafts.fluently.entry

import dev.karmakrafts.fluently.element.Attribute
import dev.karmakrafts.fluently.element.PatternElement
import dev.karmakrafts.fluently.eval.EvaluationContext
import dev.karmakrafts.fluently.util.TokenRange

/**
 * A private reusable Fluent term entry (identifier starts with a dash in source).
 *
 * Terms are intended for reuse through references, optionally with arguments. They may define
 * [attributes] and contain pattern [elements], similar to messages. Despite their private role in
 * Fluent source, term objects support direct [evaluate] calls using the supplied context.
 *
 * @constructor Creates a term retaining the supplied elements and attributes without copying or validation.
 * @property tokenRange Source token range associated with this term.
 * @property name Identifier of this term without the leading dash, expected to be unique within its file.
 * @property elements Ordered pattern elements that compose the term's value.
 * @property attributes Named attributes available on this term; empty if none.
 */
public data class Term(
    override val tokenRange: TokenRange,
    override val name: String,
    override val elements: List<PatternElement>,
    override val attributes: Map<String, Attribute>
) : LocalizationEntry {
    /**
     * Evaluates the term's pattern while recording it on the context's parent stack.
     * The parent is removed even if evaluation fails. Reference expressions perform cycle checks;
     * this method itself only pushes and pops the term.
     *
     * @param context Context used to resolve variables, functions, and references in the pattern.
     * @return Concatenated pattern values, excluding attributes; empty for an empty pattern.
     */
    override fun evaluate(context: EvaluationContext): String {
        context.pushParent(this)
        return try {
            super.evaluate(context)
        }
        finally {
            context.popParent()
        }
    }
}