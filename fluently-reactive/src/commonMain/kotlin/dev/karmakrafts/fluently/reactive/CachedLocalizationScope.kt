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

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A [LocalizationScope] sharing formatted values for equal message, attribute, function, and
 * latest variable-expression combinations. Context files trigger key updates but are not part
 * of the key; formatting always uses the manager's current and default localizations.
 *
 * Each cached flow runs while subscribed and replays its last value to new subscribers. The
 * replay value survives periods without subscribers, so it may be emitted before a refreshed
 * value on resubscription. Keys are never evicted; avoid unbounded sets of variable values in
 * long-lived scopes. Cache entries are isolated per scope instance.
 * Formatting failures terminate the corresponding sharing coroutine and are handled by its scope,
 * rather than being emitted to subscribers as failures.
 *
 * @property localizationManager Manager supplying locale files and default-file fallback.
 * @property coroutineScope Scope owning shared formatting jobs and collectors started by scope
 * helpers. By default uses the manager's coroutine context, including its job if present.
 * Cancellation follows that job's lifetime and can affect the manager when the job is shared.
 * No cache-clearing operation is provided.
 */
@OptIn(ExperimentalCoroutinesApi::class)
public open class CachedLocalizationScope( // @formatter:off
    override val localizationManager: LocalizationManager,
    override val coroutineScope: CoroutineScope = CoroutineScope(localizationManager.coroutineContext)
) : LocalizationScope { // @formatter:on
    private val cache: HashMap<ReactiveLocalizationKey, SharedFlow<String>> = HashMap()
    private val cacheMutex: Mutex = Mutex()

    /**
     * Formats a message through a cached, shared flow selected by the latest context values.
     * @param name Message identifier.
     * @param context Reactive evaluation inputs; all variables must emit before a key is available.
     * @return A flow switching to the matching cache entry on context updates, with the manager's
     * default-file fallback and `<name>` placeholder for missing messages.
     */
    override fun format(name: String, context: ReactiveEvaluationContext): Flow<String> {
        return ReactiveLocalizationKey.fromContext(name, context).flatMapLatest { key ->
            cacheMutex.withLock {
                cache.getOrPut(key) {
                    localizationManager.format(name, key.asContext())
                        .shareIn(coroutineScope, SharingStarted.WhileSubscribed(), 1)
                }
            }
        }
    }

    /**
     * Formats an attribute through a cached, shared flow selected by the latest context values.
     * @param name Message identifier.
     * @param attribName Attribute identifier, cached separately from the message value.
     * @param context Reactive evaluation inputs; all variables must emit before a key is available.
     * @return A flow switching to the matching cache entry on context updates, with the manager's
     * default-file fallback and `<name.attribName>` placeholder for missing attributes.
     */
    override fun format(name: String, attribName: String, context: ReactiveEvaluationContext): Flow<String> {
        return ReactiveLocalizationKey.fromContext(name, attribName, context).flatMapLatest { key ->
            cacheMutex.withLock {
                cache.getOrPut(key) {
                    localizationManager.format(name, attribName, key.asContext())
                        .shareIn(coroutineScope, SharingStarted.WhileSubscribed(), 1)
                }
            }
        }
    }

    private fun ReactiveLocalizationKey.asContext(): ReactiveEvaluationContext = ReactiveEvaluationContext(
        file = localizationManager.currentLocalizations,
        functions = functions,
        variables = variables.mapValues { (_, value) -> flowOf(value) })
}