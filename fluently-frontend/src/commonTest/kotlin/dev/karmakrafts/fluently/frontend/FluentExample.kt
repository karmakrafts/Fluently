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

import org.intellij.lang.annotations.Language

@Language("fluent")
internal const val FLUENT_EXAMPLE: String = $$"""
## Closing tabs

tabs-close-button = Close
tabs-close-tooltip = {$tabCount ->
    [one] Close {$tabCount} tab
   *[other] Close {$tabCount} tabs
}
tabs-close-warning =  {$tabCount ->
    [one] You are about to close {$tabCount} tab.
          Are you sure you want to continue?
   *[other] You are about to close {$tabCount} tabs.
            Are you sure you want to continue?
}
    .some-attribute = Hello World!

## Syncing

-sync-brand-name = Firefox Account
    .some-attribute = Hello World!

sync-dialog-title = {-sync-brand-name}
sync-headline-title =
    {-sync-brand-name}: The best way to bring
    your data always with you
sync-signedout-title =
    Connect with your {-sync-brand-name}
"""