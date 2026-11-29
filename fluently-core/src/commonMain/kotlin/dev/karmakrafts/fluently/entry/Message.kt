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
 * A public, addressable Fluent message entry.
 *
 * Messages are the primary entries formatted by consumers. They can contain pattern [elements]
 * and optional [attributes]. During evaluation, the message is pushed onto the parent stack to
 * enable cycle detection; attempting to reference itself directly or indirectly will result in
 * an error raised by the evaluation logic.
 *
 * @constructor Creates a message retaining the supplied elements and attributes without copying or validation.
 * @property tokenRange Source token range associated with this message.
 * @property name Identifier of this message, expected to be unique within its localization file.
 * @property elements Ordered pattern elements that compose the message value.
 * @property attributes Named attributes available on this message; empty if none.
 */
public data class Message(
    override val tokenRange: TokenRange,
    override val name: String,
    override val elements: List<PatternElement>,
    override val attributes: Map<String, Attribute>
) : LocalizationEntry {
    /**
     * Evaluates the message value under [context] with cycle-detection bookkeeping.
     *
     * The message is pushed to [EvaluationContext.parentStack] before delegating to the base
     * implementation and popped afterward, even if evaluation fails. Reference expressions perform
     * cycle checks; this method itself only pushes and pops the message.
     *
     * @param context Context used to evaluate the message's pattern elements.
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