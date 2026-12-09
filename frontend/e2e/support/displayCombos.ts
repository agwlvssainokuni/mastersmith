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

/** 見た目の検査の組（UI-902）。 */
export interface DisplayCombo {
  name: string
  theme: 'light' | 'dark'
  fontSize: 'sm' | 'md' | 'lg'
  brandColor: 'blue' | 'green' | 'purple' | 'orange'
  viewport?: { width: number; height: number }
}

const themes = ['light', 'dark'] as const
const sizes = ['sm', 'md', 'lg'] as const
const brands = ['blue', 'green', 'purple', 'orange'] as const

export const displayCombos: DisplayCombo[] = [
  // (a) テーマ × 文字の大きさ（blue・既定の幅）
  ...themes.flatMap((theme) =>
    sizes.map((fontSize) => ({
      name: `a-${theme}-${fontSize}`,
      theme,
      fontSize,
      brandColor: 'blue' as const,
    })),
  ),
  // (b) ブランドカラー × テーマ（md）
  ...brands.flatMap((brandColor) =>
    themes.map((theme) => ({
      name: `b-${brandColor}-${theme}`,
      theme,
      fontSize: 'md' as const,
      brandColor,
    })),
  ),
  // (c) (a) を 375 × 812 で
  ...themes.flatMap((theme) =>
    sizes.map((fontSize) => ({
      name: `c-${theme}-${fontSize}`,
      theme,
      fontSize,
      brandColor: 'blue' as const,
      viewport: { width: 375, height: 812 },
    })),
  ),
]

/** 狭い幅の悪い側の組。 */
export const narrowWorst: DisplayCombo = {
  name: 'narrow-dark-lg-blue',
  theme: 'dark',
  fontSize: 'lg',
  brandColor: 'blue',
  viewport: { width: 360, height: 800 },
}
