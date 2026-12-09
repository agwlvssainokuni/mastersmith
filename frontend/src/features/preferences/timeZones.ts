/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import { isValidZone, offsetOf } from '../../app/time/DisplayTimeZone'

/** 選べるタイムゾーンの一覧（UTC を足し、コード点の順。時差は1回だけ求める。UI-203）。 */
export function zoneOptions(stored: string | null): { value: string; label: string }[] {
  let names: string[] = []
  try {
    names =
      (Intl as unknown as { supportedValuesOf?: (k: string) => string[] }).supportedValuesOf?.(
        'timeZone',
      ) ?? []
  } catch {
    names = []
  }
  const set = new Set(names.filter(isValidZone))
  set.add('UTC')
  const sorted = [...set].sort((a, b) => (a < b ? -1 : a > b ? 1 : 0))
  const now = new Date()
  const options = sorted.map((zone) => ({ value: zone, label: `${zone} (${offsetOf(now, zone)})` }))
  if (stored && !set.has(stored) && isValidZone(stored)) {
    options.unshift({ value: stored, label: `${stored} (${offsetOf(now, stored)})` })
  }
  return options
}
