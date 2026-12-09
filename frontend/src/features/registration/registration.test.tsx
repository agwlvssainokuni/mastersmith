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

import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { findHeading, renderApp } from '../../test/harness'

describe('登録の完了の後のログインの画面', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('ブラウザの言語が ja でも、招待の言語 en で保存した値でログインの画面を描く（UI-061・UI-176）', async () => {
    vi.spyOn(navigator, 'languages', 'get').mockReturnValue(['ja-JP'])
    localStorage.setItem(
      'mastersmith.display-settings',
      JSON.stringify({ language: 'ja', theme: 'system', fontSize: 'md' }),
    )
    const { calls } = renderApp('/register#token=abc', {
      session: null,
      routes: {
        'POST /api/registration/verify': { body: { email: 'new@example.com', language: 'en' } },
        'POST /api/registration/complete': { status: 204 },
      },
    })
    expect(await findHeading('Complete your registration')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('radio', { name: 'Large' }))
    await userEvent.type(screen.getByLabelText('Password', { exact: true }), 'long-password-123')
    await userEvent.type(screen.getByLabelText('Password (confirmation)'), 'long-password-123')
    await userEvent.click(screen.getByRole('button', { name: 'Complete registration' }))
    expect(await findHeading('Sign in')).toBeInTheDocument()
    expect(
      screen.getByText('Registration is complete. Log in with the password you set.'),
    ).toBeInTheDocument()
    expect(calls.find((c) => c.path === '/api/registration/complete')?.body).toMatchObject({
      language: 'en',
      fontSize: 'lg',
    })
    // 登録の画面の見本（preview）が外れた後も、保存した言語と文字の大きさのまま
    await waitFor(() => expect(document.documentElement.lang).toBe('en'))
    expect(await findHeading('Sign in')).toBeInTheDocument()
    expect(JSON.parse(localStorage.getItem('mastersmith.display-settings') ?? '{}')).toMatchObject({
      language: 'en',
      fontSize: 'lg',
    })
    expect(localStorage.getItem('design-system-font-size')).toBe('lg')
  })
})
