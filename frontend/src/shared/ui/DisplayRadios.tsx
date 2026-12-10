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

import { RadioGroup } from 'make-you-chic-ui'
import { useI18n } from '../../app/i18n/I18nContext'
import { LANGUAGES, LANGUAGE_NAMES, type Language } from '../../app/i18n/types'
import type { FontSize, ThemeSetting } from '../../app/display/displaySettings'

interface Props {
  idPrefix: string
  labels: { language: string; theme: string; fontSize: string }
  value: { language: Language; theme: ThemeSetting; fontSize: FontSize }
  onChange: (value: { language: Language; theme: ThemeSetting; fontSize: FontSize }) => void
  disabled?: boolean
  languageHelp?: string
  themeHelp?: string
  /** 項目ごとの誤りの文（サーバーの fieldErrors など）。まとまりのすぐ下に出す */
  errors?: { language?: string; theme?: string; fontSize?: string }
}

/** 言語・テーマ・文字の大きさの選択（登録・プリファレンス）。 */
export function DisplayRadios({
  idPrefix,
  labels,
  value,
  onChange,
  disabled,
  languageHelp,
  themeHelp,
  errors = {},
}: Props) {
  const { t } = useI18n()
  const error = (key: keyof NonNullable<Props['errors']>) =>
    errors[key] ? (
      <p className="ms-error" id={`${idPrefix}-${key}-error`}>
        {errors[key]}
      </p>
    ) : null
  return (
    <>
      <RadioGroup
        name={`${idPrefix}-language`}
        legend={labels.language}
        disabled={disabled}
        value={value.language}
        options={LANGUAGES.map((lang) => ({ value: lang, label: LANGUAGE_NAMES[lang], lang }))}
        onChange={(v) => onChange({ ...value, language: v as Language })}
      />
      {error('language')}
      {languageHelp && <p className="ms-help">{languageHelp}</p>}
      {themeHelp && <p className="ms-help">{themeHelp}</p>}
      <RadioGroup
        name={`${idPrefix}-theme`}
        legend={labels.theme}
        disabled={disabled}
        value={value.theme}
        options={(['system', 'light', 'dark'] as const).map((v) => ({
          value: v,
          label: t(`display.theme.${v}`),
        }))}
        onChange={(v) => onChange({ ...value, theme: v as ThemeSetting })}
      />
      {error('theme')}
      <RadioGroup
        name={`${idPrefix}-fontsize`}
        legend={labels.fontSize}
        disabled={disabled}
        value={value.fontSize}
        options={(['sm', 'md', 'lg'] as const).map((v) => ({
          value: v,
          label: t(`display.fontSize.${v}`),
        }))}
        onChange={(v) => onChange({ ...value, fontSize: v as FontSize })}
      />
      {error('fontSize')}
    </>
  )
}
