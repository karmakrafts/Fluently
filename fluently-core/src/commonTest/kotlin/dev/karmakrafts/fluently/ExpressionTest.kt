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

package dev.karmakrafts.fluently

import dev.karmakrafts.fluently.eval.FluentlyEvaluationException
import dev.karmakrafts.fluently.eval.evaluationContext
import dev.karmakrafts.fluently.expr.ExprType
import dev.karmakrafts.fluently.expr.number
import dev.karmakrafts.fluently.expr.string
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ExpressionTest {
    @Test
    fun preserveSignedNumericLiterals() {
        for (number in listOf("0", "42", "-42", "3.25", "-3.25", "-9223372036854775808")) {
            assertEquals(number, LocalizationFile.parse("message = { $number }").format("message"))
        }
    }

    @Test
    fun decodeStringEscapesAndSupplementaryUnicode() {
        val file = LocalizationFile.parse("message = { \"\\u0041\\U01F600\\n\\r\\t\\\"\\\\\" }")
        assertEquals("A😀\n\r\t\"\\", file.format("message"))
    }

    @Test
    fun decodeUnicodeBoundariesAndReplaceInvalidScalarValues() {
        val file = LocalizationFile.parse("message = { \"\\uD7FF\\uD800\\uDFFF\\uE000\\U010000\\U10FFFF\\U110000\" }")
        assertEquals("\uD7FF\uFFFD\uFFFD\uE000\uD800\uDC00\uDBFF\uDFFF\uFFFD", file.format("message"))
    }

    @Test
    fun resolveMessagesAttributesNestedPlaceablesAndMissingVariables() {
        val file =
            LocalizationFile.parse($$"base = Value\n    .label = Label\nmessage = { base } { base.label } { { $name } }")
        assertEquals("Value Label <missing:name>", file.format("message"))
        assertEquals("Value Label Ada", file.format("message") { variable("name", string("Ada")) })
    }

    @Test
    fun rejectMissingMessageAttributeAndFunctionReferences() {
        for (expression in listOf("missing", "base.missing", "MISSING()")) {
            val file = LocalizationFile.parse("base = Value\nmessage = { $expression }")
            assertFailsWith<FluentlyEvaluationException>(expression) { file.format("message") }
        }
    }

    @Test
    fun selectMatchingStringNumericAndDefaultVariants() {
        val file =
            LocalizationFile.parse($$"message = { $key ->\n    [one] One\n    [-2] Negative\n   *[other] Other\n}")
        assertEquals("One", file.format("message") { variable("key", string("one")) })
        assertEquals("Negative", file.format("message") { variable("key", number(-2)) })
        assertEquals("Other", file.format("message") { variable("key", string("unknown")) })
        assertEquals("Other", file.format("message"))
    }

    @Test
    fun bindPositionalAndNamedFunctionArguments() {
        for (arguments in listOf("\"Ada\", 42", "name: \"Ada\", 42", "index: 42, name: \"Ada\"")) {
            val file = LocalizationFile.parse("message = { LABEL($arguments) }")
            assertEquals("Ada:42", file.format("message") {
                function("LABEL") {
                    parameter("name", ExprType.STRING)
                    parameter("index", ExprType.NUMBER)
                    action { ctx, args ->
                        string(
                            "${args.getValue("name").evaluate(ctx)}:${
                                args.getValue("index").evaluate(ctx)
                            }"
                        )
                    }
                }
            })
        }
    }

    @Test
    fun acceptNumericVariablesAsNumericFunctionArguments() {
        val file = LocalizationFile.parse($$"message = { NUMBER($value) }")
        assertEquals("42", file.format("message") {
            variable("value", number(42))
            function("NUMBER") {
                parameter("value", ExprType.NUMBER)
                action { _, args -> args.getValue("value") }
            }
        })
    }

    @Test
    fun validateFunctionArgumentNamesTypesAndExcessArgumentsBeforeCallback() {
        for (arguments in listOf("unknown: 1", "\"wrong type\"", "1, 2")) {
            val file = LocalizationFile.parse("message = { FUNC($arguments) }")
            assertFailsWith<FluentlyEvaluationException>(arguments) {
                file.format("message") {
                    function("FUNC") {
                        parameter("value", ExprType.NUMBER)
                        action { _, _ -> error("Invalid call reached callback") }
                    }
                }
            }
        }
    }

    @Test
    fun detectDirectIndirectAndAttributeReferenceCycles() {
        for (source in listOf(
            "message = { message }",
            "message = { other }\nother = { message }",
            "message = { message.label }\n    .label = { message.label }"
        )) {
            val file = LocalizationFile.parse(source)
            val error = assertFailsWith<FluentlyEvaluationException> { file.format("message") }
            assertTrue(error.message!!.contains("cannot reference itself"))
        }
    }

    @Test
    fun restoreEvaluationStackAfterFailedMessageAndAttributeEvaluation() {
        val file = LocalizationFile.parse("message = { MISSING() }\n    .label = { MISSING() }")
        val context = evaluationContext(file) {}
        assertFailsWith<FluentlyEvaluationException> { file["message"]!!.evaluate(context) }
        assertTrue(context.parentStack.isEmpty())
        assertFailsWith<FluentlyEvaluationException> { file["message", "label"]!!.evaluate(context) }
        assertTrue(context.parentStack.isEmpty())
    }
}