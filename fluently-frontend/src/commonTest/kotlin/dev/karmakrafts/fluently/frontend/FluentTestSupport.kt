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

package dev.karmakrafts.fluently.frontend

import org.antlr.v4.kotlinruntime.BaseErrorListener
import org.antlr.v4.kotlinruntime.CharStreams
import org.antlr.v4.kotlinruntime.CommonTokenStream
import org.antlr.v4.kotlinruntime.RecognitionException
import org.antlr.v4.kotlinruntime.Recognizer

private object FluentTestErrorListener : BaseErrorListener() {
    override fun syntaxError(
        recognizer: Recognizer<*, *>,
        offendingSymbol: Any?,
        line: Int,
        charPositionInLine: Int,
        msg: String,
        e: RecognitionException?
    ) {
        throw AssertionError("$line:$charPositionInLine: $msg", e)
    }
}

internal fun tokenizeFluent(source: String): CommonTokenStream {
    val lexer = FluentLexer(CharStreams.fromString(source))
    lexer.removeErrorListeners()
    lexer.addErrorListener(FluentTestErrorListener)
    return CommonTokenStream(lexer).also { it.fill() }
}

internal fun parseFluent(source: String): FluentParser.FileContext {
    val parser = FluentParser(tokenizeFluent(source))
    parser.removeErrorListeners()
    parser.addErrorListener(FluentTestErrorListener)
    return parser.file()
}