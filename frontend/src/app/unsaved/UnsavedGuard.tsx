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

import { Button, Modal } from 'make-you-chic-ui'
import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { useBlocker } from 'react-router'
import { useI18n } from '../i18n/I18nContext'

interface UnsavedValue {
  /** 変更がある間 true にする（画面が外れるときは false に戻す）。 */
  setDirty: (dirty: boolean) => void
  /** 保存の成功の直後の移動1回は確かめない。 */
  skipNext: () => void
  /** 移る前の確かめ（変更が無ければすぐ true）。 */
  confirmLeave: () => Promise<boolean>
}

const UnsavedContext = createContext<UnsavedValue>({
  setDirty: () => {},
  skipNext: () => {},
  confirmLeave: () => Promise.resolve(true),
})

/** 未保存の確かめ（UI-049）。問い合わせだけが違う移動は止めない。 */
export function UnsavedGuardProvider({ children }: { children: ReactNode }) {
  const { t } = useI18n()
  const [dirty, setDirtyState] = useState(false)
  const skip = useRef(false)
  const [pending, setPending] = useState<((leave: boolean) => void) | null>(null)
  const stayRef = useRef<HTMLButtonElement>(null)

  const blocker = useBlocker(({ currentLocation, nextLocation }) => {
    if (!dirty || currentLocation.pathname === nextLocation.pathname) return false
    if (skip.current) {
      skip.current = false
      return false
    }
    return true
  })

  useEffect(() => {
    if (!dirty) return
    const handler = (e: BeforeUnloadEvent) => {
      e.preventDefault()
    }
    window.addEventListener('beforeunload', handler)
    return () => window.removeEventListener('beforeunload', handler)
  }, [dirty])

  useEffect(() => {
    if (blocker.state === 'blocked') {
      setPending(() => (leave: boolean) => {
        if (leave) {
          setDirtyState(false)
          blocker.proceed()
        } else {
          blocker.reset()
        }
      })
    }
  }, [blocker])

  const confirmLeave = useCallback(
    () =>
      dirty
        ? new Promise<boolean>((resolve) => setPending(() => (leave: boolean) => resolve(leave)))
        : Promise.resolve(true),
    [dirty],
  )
  const value = useMemo<UnsavedValue>(
    () => ({ setDirty: setDirtyState, skipNext: () => (skip.current = true), confirmLeave }),
    [confirmLeave],
  )
  const answer = (leave: boolean) => {
    const resolve = pending
    setPending(null)
    resolve?.(leave)
  }
  return (
    <UnsavedContext.Provider value={value}>
      {children}
      <Modal
        open={pending !== null}
        onClose={() => answer(false)}
        title={t('common.unsavedTitle')}
        role="alertdialog"
        closeOnBackdropClick={false}
        initialFocusRef={stayRef}
        closeLabel={t('common.close')}
      >
        <p>{t('common.unsavedMessage')}</p>
        <div className="ms-actions">
          <Button ref={stayRef} variant="primary" onClick={() => answer(false)}>
            {t('common.stay')}
          </Button>
          <Button variant="secondary" onClick={() => answer(true)}>
            {t('common.leave')}
          </Button>
        </div>
      </Modal>
    </UnsavedContext.Provider>
  )
}

export function useUnsavedGuard(): UnsavedValue {
  return useContext(UnsavedContext)
}
