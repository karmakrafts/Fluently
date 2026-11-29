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

import dev.karmakrafts.fluently.eval.EvaluationContext
import dev.karmakrafts.fluently.util.TokenRange

/**
 * A block element that inserts a newline before the contained [element].
 *
 * This represents a continuation line in Fluent patterns. During evaluation the inner element is
 * evaluated and its value is prefixed with a single newline character.
 *
 * @constructor Creates a continuation block wrapping the supplied element.
 * @property tokenRange Source token range associated with this block.
 * @property element The nested pattern element to render after the newline.
 */
public data class Block( // @formatter:off
    override val tokenRange: TokenRange,
    public val element: PatternElement
) : PatternElement { // @formatter:on
    /**
     * Evaluates the nested element and prefixes its value with one newline, even if the value is empty.
     *
     * @param context Context passed to the nested element.
     * @return A newline followed by the evaluated nested value.
     */
    override fun evaluate(context: EvaluationContext): String {
        return "\n${element.evaluate(context)}"
    }
}