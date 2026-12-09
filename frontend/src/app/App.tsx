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

import {
  ModalStackProvider,
  ThemeProvider,
  ToastProvider,
  useTheme,
  type ThemeBrand,
  type ThemeFontFamily,
} from 'make-you-chic-ui'
import { useEffect, useMemo } from 'react'
import { createBrowserRouter, RouterProvider } from 'react-router'
import type { Session } from '../shared/api/apiClient'
import { RouteSwitch } from './routing/RouteSwitch'
import { AppStateProvider } from './session/AppStateContext'
import { UnsavedGuardProvider } from './unsaved/UnsavedGuard'

export interface Appearance {
  brandColor?: string
  fontFamily?: string
}

const BRANDS: ThemeBrand[] = ['blue', 'green', 'purple', 'orange']
const FONTS: ThemeFontFamily[] = ['sans', 'serif']

/** 見た目の設定を1回だけ当てる（知らない値・失敗では前の値のまま。UI-071）。 */
function AppearanceApplier({ appearance }: { appearance: Appearance | null }) {
  const theme = useTheme()
  useEffect(() => {
    if (!appearance) return
    if (BRANDS.includes(appearance.brandColor as ThemeBrand)) {
      theme.setBrand(appearance.brandColor as ThemeBrand)
    }
    if (FONTS.includes(appearance.fontFamily as ThemeFontFamily)) {
      theme.setFontFamily(appearance.fontFamily as ThemeFontFamily)
    }
    // 1回だけ当てる
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])
  return null
}

function Root() {
  return (
    <UnsavedGuardProvider>
      <RouteSwitch />
    </UnsavedGuardProvider>
  )
}

export function App({
  session,
  appearance,
}: {
  session: Session | null
  appearance: Appearance | null
}) {
  const router = useMemo(() => createBrowserRouter([{ path: '*', element: <Root /> }]), [])
  return (
    <ThemeProvider>
      <ToastProvider>
        <ModalStackProvider>
          <AppearanceApplier appearance={appearance} />
          <AppStateProvider initialSession={session}>
            <RouterProvider router={router} />
          </AppStateProvider>
        </ModalStackProvider>
      </ToastProvider>
    </ThemeProvider>
  )
}
