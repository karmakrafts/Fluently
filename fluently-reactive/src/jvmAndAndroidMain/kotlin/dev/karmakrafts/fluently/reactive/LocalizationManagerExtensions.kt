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
import dev.karmakrafts.fluently.bundle.fromResource
import dev.karmakrafts.fluently.eval.EvaluationContextBuilder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.io.asSource
import kotlinx.io.buffered
import kotlin.coroutines.CoroutineContext

/**
 * Creates a JVM/Android [LocalizationManager] loading Fluent resources from the classpath.
 *
 * Each bundle entry's path is passed unchanged to `Class.getResourceAsStream`, relative to the
 * manager companion's class unless it starts with `/`. Prefer absolute classpath paths.
 * Returned resource sources are closed by the bundle loader after parsing, even on failure.
 * The manager eagerly loads resources and separately collects [bundle] in its internal pipelines.
 *
 * Typical usage:
 * ```
 * val manager = LocalizationManager.fromResources(flowOf(bundle), lifecycleScope.coroutineContext)
 * ```
 *
 * Missing Fluent resources cause a [NullPointerException] in the manager's loading coroutine,
 * not synchronously in this factory. Other loading and parsing failures also propagate there.
 *
 * @param bundle Updates describing available locales and their resource paths.
 * @param coroutineContext Context for eager loading and state sharing; supply a lifecycle-owned job.
 * @param globalContextInit File-wide function and variable initializer applied before bundle and
 * locale defaults. Explicit formatting contexts can override those registrations.
 * @return A manager backed by classpath resource loading.
 */
public fun LocalizationManager.Companion.fromResources(
    bundle: Flow<LocalizationBundle>,
    coroutineContext: CoroutineContext,
    globalContextInit: EvaluationContextBuilder.() -> Unit = {}
): LocalizationManager = LocalizationManager(bundle, { path ->
    this::class.java.getResourceAsStream(path)!!.asSource().buffered()
}, coroutineContext, globalContextInit)

/**
 * Creates a [LocalizationManager] loading a bundle and Fluent files from a classpath directory.
 *
 * The function expects a directory structure packaged into the classpath as follows:
 * - `$basePath/languages.json` — bundle manifest with locales and default locale
 * - `$basePath/<entry.path>` — per-locale Fluent files referenced by the bundle
 *
 * Reads and parses the manifest synchronously, closing its reader, then starts eager locale
 * loading. Entry paths are appended to [basePath] as written, even if they start with `/`.
 * Fluent sources are closed by the bundle loader after parsing, including on failure.
 *
 * Example:
 * ```
 * val manager = LocalizationManager.fromResources("/i18n", lifecycleScope.coroutineContext)
 * ```
 *
 * @param basePath Classpath directory, preferably absolute and without a trailing slash, e.g. `/i18n`.
 * @param coroutineContext Context for eager loading and state sharing; supply a lifecycle-owned job.
 * @param globalContextInit File-wide function and variable initializer applied before bundle and
 * locale defaults. Explicit formatting contexts can override those registrations.
 * @return A manager with a static bundle and classpath resource loading.
 * @throws NullPointerException if the bundle manifest is missing. Missing Fluent files fail later
 * in the manager's loading coroutine instead of being thrown by this factory.
 * @throws kotlinx.serialization.SerializationException if the manifest is not a valid bundle definition.
 * @throws dev.karmakrafts.fluently.bundle.FluentlyBundleException if the bundle version is unsupported.
 */
public fun LocalizationManager.Companion.fromResources( // @formatter:off
    basePath: String,
    coroutineContext: CoroutineContext,
    globalContextInit: EvaluationContextBuilder.() -> Unit = {}
): LocalizationManager { // @formatter:on
    val bundle = LocalizationBundle.fromResource("$basePath/languages.json")
    return LocalizationManager(flowOf(bundle), { path ->
        this::class.java.getResourceAsStream("$basePath/$path")!!.asSource().buffered()
    }, coroutineContext, globalContextInit)
}