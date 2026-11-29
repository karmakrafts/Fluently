/*
 * Copyright 2025 Karma Krafts & associates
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

import dev.karmakrafts.fluently.util.Accessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.reflect.KMutableProperty0
import kotlin.reflect.KMutableProperty1

public interface LocalizationScope {
    public val localizationManager: LocalizationManager
    public val coroutineScope: CoroutineScope

    public fun format(name: String, context: ReactiveEvaluationContext): Flow<String>
    public fun format(name: String, attribName: String, context: ReactiveEvaluationContext): Flow<String>
}

public fun LocalizationScope.format( // @formatter:off
    name: String,
    context: ReactiveEvaluationContext,
    callback: (String) -> Unit
) { // @formatter:on
    coroutineScope.launch {
        format(name, context).collect(callback)
    }
}

public fun LocalizationScope.format( // @formatter:off
    name: String,
    context: ReactiveEvaluationContext,
    property: KMutableProperty0<String>
) { // @formatter:on
    coroutineScope.launch {
        format(name, context).collect(property::set)
    }
}

context(instance: T)
public fun <T> LocalizationScope.format( // @formatter:off
    name: String,
    context: ReactiveEvaluationContext,
    property: KMutableProperty1<T, String>
) { // @formatter:on
    coroutineScope.launch {
        format(name, context).collect { text ->
            property.set(instance, text)
        }
    }
}

public inline fun LocalizationScope.format( // @formatter:off
    name: String,
    crossinline contextInit: ReactiveEvaluationContextSpec = {}
): Flow<String> { // @formatter:on
    return format(name, reactiveEvaluationContext(localizationManager.currentLocalizations, contextInit))
}

public inline fun LocalizationScope.format( // @formatter:off
    name: String,
    crossinline contextInit: ReactiveEvaluationContextSpec = {},
    noinline callback: (String) -> Unit
) { // @formatter:on
    coroutineScope.launch {
        format(name, contextInit).collect(callback)
    }
}

public inline fun LocalizationScope.format( // @formatter:off
    name: String,
    crossinline contextInit: ReactiveEvaluationContextSpec = {},
    property: KMutableProperty0<String>
) { // @formatter:on
    coroutineScope.launch {
        format(name, contextInit).collect(property::set)
    }
}

context(instance: T)
public inline fun <T> LocalizationScope.format( // @formatter:off
    name: String,
    crossinline contextInit: ReactiveEvaluationContextSpec = {},
    property: KMutableProperty1<T, String>
) { // @formatter:on
    coroutineScope.launch {
        format(name, contextInit).collect { text ->
            property.set(instance, text)
        }
    }
}

public fun LocalizationScope.format( // @formatter:off
    name: String,
    attribName: String,
    context: ReactiveEvaluationContext,
    callback: (String) -> Unit
) { // @formatter:on
    coroutineScope.launch {
        format(name, attribName, context).collect(callback)
    }
}

public fun LocalizationScope.format( // @formatter:off
    name: String,
    attribName: String,
    context: ReactiveEvaluationContext,
    property: KMutableProperty0<String>
) { // @formatter:on
    coroutineScope.launch {
        format(name, attribName, context).collect(property::set)
    }
}

context(instance: T)
public fun <T> LocalizationScope.format( // @formatter:off
    name: String,
    attribName: String,
    context: ReactiveEvaluationContext,
    property: KMutableProperty1<T, String>
) { // @formatter:on
    coroutineScope.launch {
        format(name, attribName, context).collect { text ->
            property.set(instance, text)
        }
    }
}

public inline fun LocalizationScope.format( // @formatter:off
    name: String,
    attribName: String,
    crossinline contextInit: ReactiveEvaluationContextSpec = {}
): Flow<String> { // @formatter:on
    return format(
        name, attribName, reactiveEvaluationContext(localizationManager.currentLocalizations, contextInit)
    )
}

public inline fun LocalizationScope.format( // @formatter:off
    name: String,
    attribName: String,
    crossinline contextInit: ReactiveEvaluationContextSpec = {},
    noinline callback: (String) -> Unit
) { // @formatter:on
    coroutineScope.launch {
        format(name, attribName, contextInit).collect(callback)
    }
}

public inline fun LocalizationScope.format( // @formatter:off
    name: String,
    attribName: String,
    crossinline contextInit: ReactiveEvaluationContextSpec,
    property: KMutableProperty0<String>
) { // @formatter:on
    coroutineScope.launch {
        format(name, attribName, contextInit).collect(property::set)
    }
}

context(instance: T)
public inline fun <T> LocalizationScope.format( // @formatter:off
    name: String,
    attribName: String,
    crossinline contextInit: ReactiveEvaluationContextSpec = {},
    property: KMutableProperty1<T, String>
) { // @formatter:on
    coroutineScope.launch {
        format(name, attribName, contextInit).collect { text ->
            property.set(instance, text)
        }
    }
}

public fun LocalizationScope.formatting(context: ReactiveEvaluationContext): Accessor<Flow<String>> =
    Accessor { format(it, context) }

public inline fun LocalizationScope.formatting(crossinline contextInit: ReactiveEvaluationContextSpec = {}): Accessor<Flow<String>> =
    Accessor { format(it, contextInit) }

public fun LocalizationScope.formatting(entryName: String, context: ReactiveEvaluationContext): Accessor<Flow<String>> =
    Accessor { attribName ->
        format(entryName, attribName, context)
    }

public inline fun LocalizationScope.formatting(
    entryName: String, crossinline contextInit: ReactiveEvaluationContextSpec = {}
): Accessor<Flow<String>> = Accessor { attribName ->
    format(entryName, attribName, contextInit)
}