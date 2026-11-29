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
 * An inclusive range of indices into a localization file's token list.
 *
 * @property start Index of the first token, or [UNDEFINED] or [SYNTHETIC].
 * @property end Index of the last token, or a sentinel value.
 */
public data class TokenRange( // @formatter:off
    public val start: Int,
    public val end: Int
) { // @formatter:on
    public companion object {
        /** Index value used when the token position is unknown. */
        public const val UNDEFINED: Int = -1

        /** Index value used for elements created without source tokens. */
        public const val SYNTHETIC: Int = -2

        /** A range with two unknown indices. */
        public val undefined: TokenRange = TokenRange(UNDEFINED, UNDEFINED)

        /** A range for an element created without source tokens. */
        public val synthetic: TokenRange = TokenRange(SYNTHETIC, SYNTHETIC)

        /** Returns a range containing only [token]'s index. */
        public fun fromToken(token: Token): TokenRange = TokenRange(token.tokenIndex, token.tokenIndex)

        /** Returns the single-token range for [node]. */
        public fun fromTerminalNode(node: TerminalNode): TokenRange = fromToken(node.symbol)

        /**
         * Returns the inclusive indices of [context]'s start and stop tokens.
         * @throws IllegalArgumentException if either token is unavailable.
         */
        public fun fromContext(context: ParserRuleContext): TokenRange {
            val start = requireNotNull(context.start).tokenIndex
            val end = requireNotNull(context.stop).tokenIndex
            return TokenRange(start, end)
        }
    }

    /** Whether either endpoint is [UNDEFINED]. */
    inline val isUndefined: Boolean
        get() = start == UNDEFINED || end == UNDEFINED

    /** Whether either endpoint is [SYNTHETIC]. */
    inline val isSynthetic: Boolean
        get() = start == SYNTHETIC || end == SYNTHETIC

    /**
     * Resolves both indices against [tokens] to obtain their starting source positions.
     *
     * Sentinel ranges are not special-cased; both indices must be valid in [tokens].
     * @throws IndexOutOfBoundsException if either index is outside [tokens].
     */
    public fun toSourceRange(tokens: List<Token>): SourceRange {
        val startLocation = SourceLocation.fromToken(tokens[start])
        val endLocation = SourceLocation.fromToken(tokens[end])
        return SourceRange(startLocation, endLocation)
    }
}