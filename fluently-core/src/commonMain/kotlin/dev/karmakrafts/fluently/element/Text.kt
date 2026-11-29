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
 * A plain text pattern element.
 *
 * @constructor Creates a text element with the supplied source location and literal content.
 * @property tokenRange Source token range associated with this text.
 * @property value The literal string content that will be emitted during evaluation.
 */
public data class Text( // @formatter:off
    override val tokenRange: TokenRange,
    public val value: String
) : PatternElement { // @formatter:on
    /**
     * Returns the literal text unchanged, without resolving expressions or escapes.
     *
     * @param context Evaluation context, unused by this element.
     * @return [value] exactly as stored.
     */
    override fun evaluate(context: EvaluationContext): String = value
}