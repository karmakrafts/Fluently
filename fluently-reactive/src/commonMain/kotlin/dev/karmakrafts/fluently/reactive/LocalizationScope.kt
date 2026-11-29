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

import dev.karmakrafts.fluently.util.Accessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.reflect.KMutableProperty0
import kotlin.reflect.KMutableProperty1

/**
 * Reactive formatting service with a scope for callback and property bindings.
 *
 * Flow-returning helpers delegate to this implementation without collecting. Callback and property
 * helpers launch a new collector on every call in [coroutineScope]; they return no job handle.
 * Collectors live until their flow completes, fails, or the scope is cancelled. Callbacks and setters
 * run in that scope's context, so callers must supply an appropriate dispatcher for UI bindings.
 * Exceptions from formatting, callbacks, or setters follow normal coroutine exception handling.
 */
public interface LocalizationScope {
    /** Manager supplying the current localization file for context-building helpers. */
    public val localizationManager: LocalizationManager

    /** Scope owning collectors launched by callback and property-binding helpers. */
    public val coroutineScope: CoroutineScope

    /**
     * Produces reactive formatted values for a message.
     * @param name Message identifier.
     * @param context Reactive evaluation inputs.
     * @return Formatted values; sharing and caching are implementation-defined.
     */
    public fun format(name: String, context: ReactiveEvaluationContext): Flow<String>

    /**
     * Produces reactive formatted values for a message attribute.
     * @param name Message identifier.
     * @param attribName Attribute identifier.
     * @param context Reactive evaluation inputs.
     * @return Formatted attribute values; sharing and caching are implementation-defined.
     */
    public fun format(name: String, attribName: String, context: ReactiveEvaluationContext): Flow<String>
}

/**
 * Launches a message collector in [LocalizationScope.coroutineScope].
 * @param name Message identifier.
 * @param context Reactive evaluation inputs.
 * @param callback Receives each formatted value in the scope's coroutine context.
 */
public fun LocalizationScope.format( // @formatter:off
    name: String,
    context: ReactiveEvaluationContext,
    callback: (String) -> Unit
) { // @formatter:on
    coroutineScope.launch {
        format(name, context).collect(callback)
    }
}

/**
 * Launches a message collector that updates a bound or top-level [property].
 * @param name Message identifier.
 * @param context Reactive evaluation inputs.
 * @param property String property set for each value in [LocalizationScope.coroutineScope].
 */
public fun LocalizationScope.format( // @formatter:off
    name: String,
    context: ReactiveEvaluationContext,
    property: KMutableProperty0<String>
) { // @formatter:on
    coroutineScope.launch {
        format(name, context).collect(property::set)
    }
}

/**
 * Launches a message collector that updates [property] on the contextual [instance].
 * @param T Type of the property owner.
 * @param instance Property owner captured when this function is called.
 * @param name Message identifier.
 * @param context Reactive evaluation inputs.
 * @param property Member property set for each value in [LocalizationScope.coroutineScope].
 */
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

/**
 * Produces a message flow using the manager's current localizations as the context's file.
 * @param name Message identifier.
 * @param contextInit Configures a new builder once, immediately when this function is called.
 * @return The implementation's formatting flow, without starting a collector.
 */
public inline fun LocalizationScope.format( // @formatter:off
    name: String,
    crossinline contextInit: ReactiveEvaluationContextSpec = {}
): Flow<String> { // @formatter:on
    return format(name, reactiveEvaluationContext(localizationManager.currentLocalizations, contextInit))
}

/**
 * Launches a message collector, building its context when the coroutine starts.
 * @param name Message identifier.
 * @param contextInit Configures the collector's context once, backed by the manager's current files.
 * @param callback Receives each formatted value in [LocalizationScope.coroutineScope].
 */
public inline fun LocalizationScope.format( // @formatter:off
    name: String,
    crossinline contextInit: ReactiveEvaluationContextSpec = {},
    noinline callback: (String) -> Unit
) { // @formatter:on
    coroutineScope.launch {
        format(name, contextInit).collect(callback)
    }
}

/**
 * Launches a message collector that updates a bound or top-level [property].
 * @param name Message identifier.
 * @param contextInit Configures the collector's context once when its coroutine starts.
 * The context follows the manager's current localization file.
 * @param property String property set for each value in [LocalizationScope.coroutineScope].
 */
public inline fun LocalizationScope.format( // @formatter:off
    name: String,
    crossinline contextInit: ReactiveEvaluationContextSpec = {},
    property: KMutableProperty0<String>
) { // @formatter:on
    coroutineScope.launch {
        format(name, contextInit).collect(property::set)
    }
}

/**
 * Launches a message collector that updates [property] on the contextual [instance].
 * @param T Type of the property owner.
 * @param instance Property owner captured when this function is called.
 * @param name Message identifier.
 * @param contextInit Configures the collector's context once when its coroutine starts.
 * The context follows the manager's current localization file.
 * @param property Member property set for each value in [LocalizationScope.coroutineScope].
 */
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

/**
 * Launches an attribute collector in [LocalizationScope.coroutineScope].
 * @param name Message identifier.
 * @param attribName Attribute identifier.
 * @param context Reactive evaluation inputs.
 * @param callback Receives each formatted value in the scope's coroutine context.
 */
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

/**
 * Launches an attribute collector that updates a bound or top-level [property].
 * @param name Message identifier.
 * @param attribName Attribute identifier.
 * @param context Reactive evaluation inputs.
 * @param property String property set for each value in [LocalizationScope.coroutineScope].
 */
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

/**
 * Launches an attribute collector that updates [property] on the contextual [instance].
 * @param T Type of the property owner.
 * @param instance Property owner captured when this function is called.
 * @param name Message identifier.
 * @param attribName Attribute identifier.
 * @param context Reactive evaluation inputs.
 * @param property Member property set for each value in [LocalizationScope.coroutineScope].
 */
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

/**
 * Produces an attribute flow using the manager's current localizations as the context's file.
 * @param name Message identifier.
 * @param attribName Attribute identifier.
 * @param contextInit Configures a new builder once, immediately when this function is called.
 * @return The implementation's formatting flow, without starting a collector.
 */
public inline fun LocalizationScope.format( // @formatter:off
    name: String,
    attribName: String,
    crossinline contextInit: ReactiveEvaluationContextSpec = {}
): Flow<String> { // @formatter:on
    return format(
        name, attribName, reactiveEvaluationContext(localizationManager.currentLocalizations, contextInit)
    )
}

/**
 * Launches an attribute collector, building its context when the coroutine starts.
 * @param name Message identifier.
 * @param attribName Attribute identifier.
 * @param contextInit Configures the collector's context once, backed by the manager's current files.
 * @param callback Receives each formatted value in [LocalizationScope.coroutineScope].
 */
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

/**
 * Launches an attribute collector that updates a bound or top-level [property].
 * @param name Message identifier.
 * @param attribName Attribute identifier.
 * @param contextInit Configures the collector's context once when its coroutine starts.
 * The context follows the manager's current localization file.
 * @param property String property set for each value in [LocalizationScope.coroutineScope].
 */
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

/**
 * Launches an attribute collector that updates [property] on the contextual [instance].
 * @param T Type of the property owner.
 * @param instance Property owner captured when this function is called.
 * @param name Message identifier.
 * @param attribName Attribute identifier.
 * @param contextInit Configures the collector's context once when its coroutine starts.
 * The context follows the manager's current localization file.
 * @param property Member property set for each value in [LocalizationScope.coroutineScope].
 */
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

/**
 * Returns a lazy accessor mapping message identifiers to formatting flows without collecting them.
 * @param context Reactive evaluation inputs reused by every lookup.
 * @return An accessor delegating each lookup to [LocalizationScope.format].
 */
public fun LocalizationScope.formatting(context: ReactiveEvaluationContext): Accessor<Flow<String>> =
    Accessor { format(it, context) }

/**
 * Returns a lazy accessor mapping message identifiers to formatting flows without collecting them.
 * @param contextInit Configures a new context on each lookup, backed by the manager's current files.
 * @return An accessor delegating each lookup to [LocalizationScope.format].
 */
public inline fun LocalizationScope.formatting(crossinline contextInit: ReactiveEvaluationContextSpec = {}): Accessor<Flow<String>> =
    Accessor { format(it, contextInit) }

/**
 * Returns a lazy accessor mapping attribute identifiers to formatting flows without collecting them.
 * @param entryName Message whose attributes are accessed.
 * @param context Reactive evaluation inputs reused by every lookup.
 * @return An accessor delegating each lookup to [LocalizationScope.format].
 */
public fun LocalizationScope.formatting(entryName: String, context: ReactiveEvaluationContext): Accessor<Flow<String>> =
    Accessor { attribName ->
        format(entryName, attribName, context)
    }

/**
 * Returns a lazy accessor mapping attribute identifiers to formatting flows without collecting them.
 * @param entryName Message whose attributes are accessed.
 * @param contextInit Configures a new context on each lookup, backed by the manager's current files.
 * @return An accessor delegating each lookup to [LocalizationScope.format].
 */
public inline fun LocalizationScope.formatting(
    entryName: String, crossinline contextInit: ReactiveEvaluationContextSpec = {}
): Accessor<Flow<String>> = Accessor { attribName ->
    format(entryName, attribName, contextInit)
}