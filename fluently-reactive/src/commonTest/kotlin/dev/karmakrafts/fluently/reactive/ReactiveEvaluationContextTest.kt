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

package dev.karmakrafts.fluently.reactive

import dev.karmakrafts.fluently.LocalizationFile
import dev.karmakrafts.fluently.eval.EvaluationContext
import dev.karmakrafts.fluently.eval.FunctionBuilder
import dev.karmakrafts.fluently.eval.evaluationContext
import dev.karmakrafts.fluently.expr.DefaultExprScope
import dev.karmakrafts.fluently.expr.Expr
import dev.karmakrafts.fluently.expr.number
import dev.karmakrafts.fluently.expr.string
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ReactiveEvaluationContextTest {
    private enum class Choice {
        FIRST,
        SECOND_CHOICE
    }

    private fun string(value: String): Expr = DefaultExprScope.string(value)

    private fun function(value: String) = FunctionBuilder("VALUE").apply {
        action { _, _ -> string(value) }
    }.build()

    private fun TestScope.collectContexts(context: ReactiveEvaluationContext): MutableList<EvaluationContext> {
        val snapshots = mutableListOf<EvaluationContext>()
        backgroundScope.launch { context.asContextFlow().collect { snapshots += it } }
        return snapshots
    }

    private suspend fun <T> TestScope.assertConversions(
        values: List<T>, expected: List<Expr>, convert: (Flow<T>) -> Flow<Expr>
    ) {
        val source = MutableStateFlow(values.first())
        val expressions = mutableListOf<Expr>()
        backgroundScope.launch { convert(source).collect { expressions += it } }
        runCurrent()
        assertEquals(expected.take(1), expressions)
        for (index in 1 until values.size) {
            source.value = values[index]
            runCurrent()
            assertEquals(expected.take(index + 1), expressions)
        }
    }

    @Test
    fun `Build static and reactive variable maps and individual variables`() = runTest {
        val file = LocalizationFile.parse("message = { \$staticMap } { \$reactiveMap } { \$static } { \$reactive }")
        val mapped = MutableStateFlow<Expr>(string("mapped"))
        val individual = MutableStateFlow<Expr>(string("individual"))
        val context = reactiveEvaluationContext(flowOf(file)) {
            variables(mapOf("staticMap" to string("static map"), "static" to string("replaced")))
            variables(mapOf("reactiveMap" to mapped, "reactive" to flowOf(string("replaced"))))
            variable("static", string("static value"))
            variable("reactive", individual)
        }
        val snapshots = collectContexts(context)
        runCurrent()
        assertEquals("static map mapped static value individual", file.format("message", snapshots.single()))

        mapped.value = string("updated map")
        runCurrent()
        individual.value = string("updated individual")
        runCurrent()
        assertEquals(3, snapshots.size)
        assertEquals("static map updated map static value individual", file.format("message", snapshots[1]))
        assertEquals("static map updated map static value updated individual", file.format("message", snapshots[2]))
        assertEquals("static map mapped static value individual", file.format("message", snapshots[0]))
    }

    @Test
    fun `Register function maps and override functions through the builder DSL`() = runTest {
        val file = LocalizationFile.parse("message = { VALUE() } { OTHER() }")
        val original = function("original")
        val other = function("other").copy(name = "OTHER")
        val context = reactiveEvaluationContext(flowOf(file)) {
            functions(mapOf("VALUE" to original, "OTHER" to other))
            function("VALUE") { action { _, _ -> string("replacement") } }
        }.asContextFlow().first()

        assertEquals(setOf("VALUE", "OTHER"), context.functions.keys)
        assertSame(other, context.functions["OTHER"])
        assertEquals("replacement other", file.format("message", context))
    }

    @Test
    fun `Build empty contexts and react to file changes without variables`() = runTest {
        val firstFile = LocalizationFile.parse("message = First")
        val secondFile = LocalizationFile.parse("message = Second")
        val files = MutableStateFlow(firstFile)
        val registered = function("function")
        val snapshots = collectContexts(reactiveEvaluationContext(files) {
            functions(mapOf("VALUE" to registered))
        })
        runCurrent()
        assertSame(firstFile, snapshots.single().file)
        assertTrue(snapshots.single().variables.isEmpty())
        assertSame(registered, snapshots.single().functions["VALUE"])

        files.value = secondFile
        runCurrent()
        assertEquals(2, snapshots.size)
        assertSame(secondFile, snapshots.last().file)
        assertEquals("Second", snapshots.last().file.format("message", snapshots.last()))
        assertSame(registered, snapshots.last().functions["VALUE"])
    }

    @Test
    fun `Combine variables only after every flow has emitted`() = runTest {
        val first = MutableSharedFlow<Expr>()
        val second = MutableSharedFlow<Expr>()
        val file = LocalizationFile.parse("message = { \$first } { \$second }")
        val snapshots = collectContexts(reactiveEvaluationContext(flowOf(file)) {
            variables(linkedMapOf("second" to second, "first" to first))
        })
        runCurrent()
        assertTrue(snapshots.isEmpty())
        first.emit(string("one"))
        runCurrent()
        assertTrue(snapshots.isEmpty())
        second.emit(string("two"))
        runCurrent()
        assertEquals("one two", file.format("message", snapshots.single()))

        first.emit(string("updated"))
        runCurrent()
        assertEquals(2, snapshots.size)
        assertEquals("updated two", file.format("message", snapshots.last()))
        assertEquals("one two", file.format("message", snapshots.first()))
        assertNotSame(snapshots.first(), snapshots.last())
    }

    @Test
    fun `File and variable updates use the latest state`() = runTest {
        val firstFile = LocalizationFile.parse("message = First { \$value }")
        val secondFile = LocalizationFile.parse("message = Second { \$value }")
        val files = MutableStateFlow(firstFile)
        val value = MutableStateFlow<Expr>(string("initial"))
        val snapshots = collectContexts(reactiveEvaluationContext(files) { variable("value", value) })
        runCurrent()
        value.value = string("updated")
        runCurrent()
        files.value = secondFile
        runCurrent()
        value.value = string("latest")
        runCurrent()

        assertEquals(listOf("First initial", "First updated", "Second updated", "Second latest"), snapshots.map {
            it.file.format("message", it)
        })
        assertSame(firstFile, snapshots.first().file)
        assertSame(secondFile, snapshots.last().file)
    }

    @Test
    fun `File changes retain the latest value of non-replaying variables`() = runTest {
        val files = MutableStateFlow(LocalizationFile.parse("message = First { \$value }"))
        val value = MutableSharedFlow<Expr>()
        val snapshots = collectContexts(reactiveEvaluationContext(files) { variable("value", value) })
        runCurrent()
        value.emit(string("current"))
        runCurrent()
        assertEquals("First current", snapshots.single().file.format("message", snapshots.single()))

        files.value = LocalizationFile.parse("message = Second { \$value }")
        runCurrent()
        assertEquals(2, snapshots.size)
        assertEquals("Second current", snapshots.last().file.format("message", snapshots.last()))
    }

    @Test
    fun `Built variable maps do not change when reusing the builder`() = runTest {
        val file = flowOf(LocalizationFile.parse("message = { \$value }"))
        val builder = ReactiveEvaluationContextBuilder().apply { variable("value", string("first")) }
        val first = builder.build(file)
        builder.variable("value", string("second"))
        builder.variable("additional", string("extra"))
        val second = builder.build(file)

        assertEquals(mapOf("value" to string("first")), first.asContextFlow().first().variables)
        assertEquals(
            mapOf("value" to string("second"), "additional" to string("extra")),
            second.asContextFlow().first().variables
        )
    }

    @Test
    fun `Built function maps do not change when reusing the builder`() = runTest {
        val file = flowOf(LocalizationFile.parse("message = { VALUE() }"))
        val original = function("first")
        val replacement = function("second")
        val builder = ReactiveEvaluationContextBuilder().apply { functions(mapOf("VALUE" to original)) }
        val first = builder.build(file)
        builder.functions(mapOf("VALUE" to replacement, "OTHER" to replacement.copy(name = "OTHER")))
        val second = builder.build(file)

        assertEquals(mapOf("VALUE" to original), first.asContextFlow().first().functions)
        assertSame(replacement, second.asContextFlow().first().functions["VALUE"])
        assertEquals(setOf("VALUE", "OTHER"), second.functions.keys)
    }

    @Test
    fun `Function overlays replace collisions and retain the original context`() = runTest {
        val file = LocalizationFile.parse("message = { VALUE() }")
        val original = function("original")
        val replacement = function("replacement")
        val base = reactiveEvaluationContext(flowOf(file)) {
            functions(mapOf("VALUE" to original, "KEEP" to original))
            variable("value", string("variable"))
        }
        val overlaid = base.overlayFunctions(mapOf("VALUE" to replacement, "NEW" to replacement))

        assertSame(base.file, overlaid.file)
        assertSame(base.variables, overlaid.variables)
        assertEquals(mapOf("VALUE" to original, "KEEP" to original), base.functions)
        assertEquals(mapOf("VALUE" to replacement, "KEEP" to original, "NEW" to replacement), overlaid.functions)
        assertEquals("original", file.format("message", base.asContextFlow().first()))
        assertEquals("replacement", file.format("message", overlaid.asContextFlow().first()))
    }

    @Test
    fun `Variable overlays retain unrelated values and react to the replacement flow`() = runTest {
        val file = LocalizationFile.parse("message = { \$value } { \$keep } { \$new }")
        val original = MutableStateFlow<Expr>(string("original"))
        val replacement = MutableStateFlow<Expr>(string("replacement"))
        val base = reactiveEvaluationContext(flowOf(file)) {
            variable("value", original)
            variable("keep", string("kept"))
        }
        val overlaid = base.overlayVariables(mapOf("value" to replacement, "new" to flowOf(string("added"))))
        val snapshots = collectContexts(overlaid)
        runCurrent()
        assertEquals("replacement kept added", file.format("message", snapshots.single()))
        original.value = string("ignored")
        runCurrent()
        assertEquals(1, snapshots.size)
        replacement.value = string("updated")
        runCurrent()
        assertEquals("updated kept added", file.format("message", snapshots.last()))
        assertEquals(2, snapshots.size)
        assertSame(base.file, overlaid.file)
        assertSame(base.functions, overlaid.functions)
        assertEquals(setOf("value", "keep"), base.variables.keys)
        assertSame(original, base.variables["value"])
    }

    @Test
    fun `Plus retains the left file and merges maps with right precedence`() = runTest {
        val leftFile = LocalizationFile.parse("message = Left { VALUE() } { \$value } { \$keep } { \$new }")
        val rightFile = LocalizationFile.parse("message = Right")
        val leftFunction = function("left")
        val rightFunction = function("right")
        val left = reactiveEvaluationContext(flowOf(leftFile)) {
            functions(mapOf("VALUE" to leftFunction, "KEEP" to leftFunction))
            variables(mapOf("value" to string("left"), "keep" to string("kept")))
        }
        val right = reactiveEvaluationContext(flowOf(rightFile)) {
            functions(mapOf("VALUE" to rightFunction, "NEW" to rightFunction))
            variables(mapOf("value" to string("right"), "new" to string("added")))
        }
        val merged = left + right
        val snapshot = merged.asContextFlow().first()

        assertSame(left.file, merged.file)
        assertSame(leftFile, snapshot.file)
        assertEquals("Left right right kept added", leftFile.format("message", snapshot))
        assertEquals(mapOf("VALUE" to rightFunction, "KEEP" to leftFunction, "NEW" to rightFunction), merged.functions)
        assertSame(leftFunction, left.functions["VALUE"])
        assertEquals(setOf("value", "keep"), left.variables.keys)
        assertEquals(setOf("value", "new"), right.variables.keys)
    }

    @Test
    fun `Convert static contexts to single-emission reactive snapshots`() = runTest {
        val file = LocalizationFile.parse("message = { VALUE() } { \$value }")
        val registered = function("function")
        val original = evaluationContext(file) {
            functions(mapOf("VALUE" to registered))
            variable("value", string("variable"))
        }
        val converted = original.asReactive()
        val snapshots = converted.asContextFlow().toList()
        val snapshot = snapshots.single()

        assertSame(file, snapshot.file)
        assertEquals(original.functions, snapshot.functions)
        assertEquals(original.variables, snapshot.variables)
        assertEquals("function variable", file.format("message", snapshot))
        assertEquals(listOf(string("variable")), converted.variables.getValue("value").toList())
        assertEquals(listOf(file), converted.file.toList())
    }

    @Test
    fun `Convert empty static contexts without losing the file`() = runTest {
        val file = LocalizationFile.parse("message = Value")
        val snapshots = evaluationContext(file) {}.asReactive().asContextFlow().toList()
        assertSame(file, snapshots.single().file)
        assertTrue(snapshots.single().functions.isEmpty())
        assertTrue(snapshots.single().variables.isEmpty())
    }

    @Test
    fun `Convert string flows including empty and Unicode values`() = runTest {
        assertConversions(
            listOf("first", "", "世界\nvalue"),
            listOf(string("first"), string(""), string("世界\nvalue"))
        ) {
            DefaultExprScope.string(it)
        }
    }

    @Test
    fun `Convert number flows without coercing numeric types`() = runTest {
        val values = listOf<Number>(-7, 2.5, 9_000_000_000L)
        assertConversions(values, values.map { DefaultExprScope.number(it) }) { DefaultExprScope.number(it) }
    }

    @Test
    fun `Convert boolean flows to lowercase string expressions`() = runTest {
        assertConversions(listOf(true, false, true), listOf(string("true"), string("false"), string("true"))) {
            DefaultExprScope.bool(it)
        }
    }

    @Test
    fun `Convert enum flows to lowercase names including underscores`() = runTest {
        assertConversions(
            listOf(Choice.FIRST, Choice.SECOND_CHOICE),
            listOf(string("first"), string("second_choice"))
        ) {
            DefaultExprScope.enum(it)
        }
    }
}