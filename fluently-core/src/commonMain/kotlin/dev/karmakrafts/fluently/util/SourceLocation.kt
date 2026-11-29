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

package dev.karmakrafts.fluently.util

import org.antlr.v4.kotlinruntime.ParserRuleContext
import org.antlr.v4.kotlinruntime.Token
import org.antlr.v4.kotlinruntime.tree.TerminalNode

/**
 * A position in Fluent source, or a sentinel for an unavailable position.
 *
 * @property line One-based line number, or [UNDEFINED] or [SYNTHETIC].
 * @property column Zero-based character position within the line, or a sentinel value.
 */
public data class SourceLocation( // @formatter:off
    public val line: Int,
    public val column: Int
) { // @formatter:on
    public companion object {
        /** Coordinate value used when a source position is unknown. */
        public const val UNDEFINED: Int = -1

        /** Coordinate value used for elements created without source text. */
        public const val SYNTHETIC: Int = -2

        /** A location whose line and column are unknown. */
        public val undefined: SourceLocation = SourceLocation(UNDEFINED, UNDEFINED)

        /** A location representing an element created without source text. */
        public val synthetic: SourceLocation = SourceLocation(SYNTHETIC, SYNTHETIC)

        /** Returns the starting position of [token]. */
        public fun fromToken(token: Token): SourceLocation = SourceLocation(
            token.line, token.charPositionInLine
        )

        /**
         * Returns the position of [context]'s start token, falling back to its stop token.
         * @throws IllegalArgumentException if neither token is available.
         */
        public fun fromContext(
            context: ParserRuleContext
        ): SourceLocation = fromToken(requireNotNull(context.start ?: context.stop))

        /** Returns the starting position of [node]'s token. */
        public fun fromTerminalNode(
            node: TerminalNode
        ): SourceLocation = fromToken(node.symbol)
    }

    /** Whether either coordinate is [UNDEFINED]. */
    inline val isUndefined: Boolean
        get() = line == UNDEFINED || column == UNDEFINED

    /** Whether either coordinate is [SYNTHETIC]. */
    inline val isSynthetic: Boolean
        get() = line == SYNTHETIC || column == SYNTHETIC
}