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

import dev.karmakrafts.fluently.bundle.LocalizationBundle
import dev.karmakrafts.fluently.expr.string
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.Buffer
import kotlinx.io.writeString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class CachedLocalizationScopeTest {
    private fun TestScope.manager(): LocalizationManager = LocalizationManager(
        LocalizationBundle.fromJsonString(
            """{"default_locale":"en","entries":{"en":{"display_name":"English","path":"en.ftl"},"de":{"display_name":"German","path":"de.ftl"}}}"""
        ), { path ->
            Buffer().apply {
                val prefix = if (path == "en.ftl") "Hello" else "Hallo"
                writeString("message = $prefix, { \$name }!\n    .label = Label { \$name }\nother = Other { \$name }\ncounted = { COUNT() }")
            }
        }, backgroundScope.coroutineContext
    )

    @Test
    fun `Keep callers independent after their initially equal variables diverge`() = runTest {
        val manager = manager()
        runCurrent()
        val scope = CachedLocalizationScope(manager, backgroundScope)
        val firstName = MutableStateFlow("Ada")
        val secondName = MutableStateFlow("Ada")
        val first =
            scope.format("message", contextInit = { variable("name", string(firstName)) }).stateIn(backgroundScope)
        val second =
            scope.format("message", contextInit = { variable("name", string(secondName)) }).stateIn(backgroundScope)
        assertEquals("Hello, Ada!", first.value)
        assertEquals("Hello, Ada!", second.value)
        firstName.value = "Bob"
        runCurrent()
        assertEquals("Hello, Bob!", first.value)
        assertEquals("Hello, Ada!", second.value)
        secondName.value = "Cara"
        runCurrent()
        assertEquals("Hello, Bob!", first.value)
        assertEquals("Hello, Cara!", second.value)
        firstName.value = "Ada"
        runCurrent()
        assertEquals("Hello, Ada!", first.value)
    }

    @Test
    fun `Keep cached attributes independent when variables diverge`() = runTest {
        val manager = manager()
        runCurrent()
        val scope = CachedLocalizationScope(manager, backgroundScope)
        val name = MutableStateFlow("Ada")
        val first =
            scope.format("message", "label", contextInit = { variable("name", string(name)) }).stateIn(backgroundScope)
        val second =
            scope.format("message", "label", contextInit = { variable("name", string("Ada")) }).stateIn(backgroundScope)
        name.value = "Bob"
        runCurrent()
        assertEquals("Label Bob", first.value)
        assertEquals("Label Ada", second.value)
    }

    @Test
    fun `Separate message and attribute cache entries and react to locale changes`() = runTest {
        val manager = manager()
        runCurrent()
        val scope = CachedLocalizationScope(manager, backgroundScope)
        val context = reactiveEvaluationContext(manager.currentLocalizations) { variable("name", string("Ada")) }
        val message = scope.format("message", context).stateIn(backgroundScope)
        val label = scope.format("message", "label", context).stateIn(backgroundScope)
        val other = scope.format("other", context).stateIn(backgroundScope)
        assertEquals("Hello, Ada!", message.value)
        assertEquals("Label Ada", label.value)
        assertEquals("Other Ada", other.value)
        manager.locale.value = "de"
        runCurrent()
        assertEquals("Hallo, Ada!", message.value)
        assertEquals("Label Ada", label.value)
    }

    @Test
    fun `Share evaluation for equal keys while keeping different functions separate`() = runTest {
        val manager = manager()
        runCurrent()
        val scope = CachedLocalizationScope(manager, backgroundScope)
        var calls = 0
        val context = reactiveEvaluationContext(manager.currentLocalizations) {
            function("COUNT") { action { _, _ -> calls++; string("Shared") } }
        }
        val first = scope.format("counted", context).stateIn(backgroundScope)
        runCurrent()
        val before = calls
        val second = scope.format("counted", context).stateIn(backgroundScope)
        runCurrent()
        assertEquals("Shared", first.value)
        assertEquals("Shared", second.value)
        assertEquals(before, calls)
        assertEquals("Separate", scope.format("counted", contextInit = {
            function("COUNT") { action { _, _ -> string("Separate") } }
        }).first())
    }

    @Test
    fun `Bind callback properties and delegated accessors to changing variables`() = runTest {
        val manager = manager()
        runCurrent()
        val scope = CachedLocalizationScope(manager, backgroundScope)
        val name = MutableStateFlow("Ada")
        val context = reactiveEvaluationContext(manager.currentLocalizations) { variable("name", string(name)) }
        val target = Target()
        scope.format("message", context, target::message)
        scope.format("message", "label", context, target::label)
        val callbacks = mutableListOf<String>()
        scope.format("other", context) { callbacks += it }
        runCurrent()
        assertEquals("Hello, Ada!", target.message)
        assertEquals("Label Ada", target.label)
        assertEquals("Other Ada", callbacks.last())
        name.value = "Bob"
        runCurrent()
        assertEquals("Hello, Bob!", target.message)
        assertEquals("Label Bob", target.label)
        assertEquals("Other Bob", callbacks.last())
        val message by scope.formatting(context)
        val label by scope.formatting("message", context)
        assertEquals("Hello, Bob!", message.first())
        assertEquals("Label Bob", label.first())
    }

    private class Target {
        var message = ""
        var label = ""
    }
}