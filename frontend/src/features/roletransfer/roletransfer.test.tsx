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

import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { axe } from 'vitest-axe'
import { roleTransferMessages } from './messages'
import {
  findHeading,
  normalUser,
  renderApp,
  session,
  type Call,
  type Reply,
} from '../../test/harness'

const PATH = '/admin/role-transfer'

const change = (i: number, over: Record<string, unknown> = {}) => ({
  target: { schemaName: 'sales', tableName: `t${i}`, columnName: null },
  before: null,
  after: { main: 'READ', create: true, delete: false },
  reason: 'ADDED',
  inCurrentDsl: true,
  ...over,
})

const checkResult = {
  fingerprint: 'fp-123',
  roles: [
    {
      name: '営業',
      roleId: 1,
      action: 'REPLACE',
      added: 1,
      changed: 1,
      cleared: 2,
      notInDsl: 1,
      changes: [
        change(1),
        change(2, {
          target: { schemaName: 'sales', tableName: 'emp', columnName: 'salary' },
          before: { main: 'FULL', create: null, delete: null },
          after: { main: null, create: null, delete: null },
          reason: 'CHANGED',
        }),
        change(3, {
          target: { schemaName: 'old', tableName: null, columnName: null },
          before: { main: 'READ', create: false, delete: true },
          after: null,
          reason: 'CLEARED',
          inCurrentDsl: false,
        }),
      ],
    },
    {
      name: '新任',
      roleId: null,
      action: 'CREATE',
      added: 0,
      changed: 0,
      cleared: 0,
      notInDsl: 0,
      changes: [],
    },
  ],
  untouchedRoles: ['閲覧', '監査'],
}

const yaml = (name = 'roles.yaml', text = 'version: 1\nroles: []\n') =>
  new File([text], name, { type: 'application/yaml' })

const refreshCalls = (calls: Call[]) =>
  calls.filter((c) => c.method === 'POST' && c.path === '/api/auth/session/refresh')

/** シェルの「権限が無い」の扱いは今の道（window.location）で決まるので、開く道に合わせる。 */
function atRoleTransfer() {
  window.history.replaceState(null, '', PATH)
}

afterEach(() => {
  window.history.replaceState(null, '', '/')
})

async function chooseFile(f: File) {
  await userEvent.upload(screen.getByLabelText('ファイルを選ぶ'), f)
}

describe('権限の書き出し', () => {
  let saved: { name: string; href: string }[]
  const originalCreate = URL.createObjectURL
  const originalRevoke = URL.revokeObjectURL

  beforeEach(() => {
    saved = []
    URL.createObjectURL = vi.fn(() => 'blob:roles')
    URL.revokeObjectURL = vi.fn()
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (
      this: HTMLAnchorElement,
    ) {
      saved.push({ name: this.download, href: this.getAttribute('href') ?? '' })
    })
  })

  afterEach(() => {
    URL.createObjectURL = originalCreate
    URL.revokeObjectURL = originalRevoke
    vi.restoreAllMocks()
  })

  it('ファイルの名前を受け取って保存する', async () => {
    let headers: Record<string, string> = {
      'Content-Type': 'application/yaml',
      'Content-Disposition': 'attachment; filename="roles-20261210.yaml"',
    }
    const { calls, container } = renderApp(PATH, {
      routes: {
        'GET /api/admin/role-transfer/export': () => ({ body: 'version: 1\n', headers }),
      },
    })
    await findHeading('権限の受け渡し')
    expect(screen.getByText('ファイルが選ばれていません。')).toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()
    const exportButton = screen.getByRole('button', { name: '書き出す' })
    await userEvent.click(exportButton)
    await waitFor(() =>
      expect(saved).toEqual([{ name: 'roles-20261210.yaml', href: 'blob:roles' }]),
    )
    expect(calls.filter((c) => c.path === '/api/admin/role-transfer/export').length).toBe(1)
    await waitFor(() => expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:roles'))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()

    // filename* だけのときは既定の名前
    headers = {
      'Content-Type': 'application/yaml',
      'Content-Disposition': "attachment; filename*=UTF-8''%E6%A8%A9%E9%99%90.yaml",
    }
    await userEvent.click(exportButton)
    await waitFor(() => expect(saved.at(-1)?.name).toBe('roles.yaml'))

    // 安全でない名前は既定の名前
    headers = {
      'Content-Type': 'application/yaml',
      'Content-Disposition': 'attachment; filename="../evil.sh"',
    }
    await userEvent.click(exportButton)
    await waitFor(() => expect(saved.length).toBe(3))
    expect(saved[2].name).toBe('roles.yaml')

    // 見出しが無いときも既定の名前
    headers = { 'Content-Type': 'application/yaml' }
    await userEvent.click(exportButton)
    await waitFor(() => expect(saved.length).toBe(4))
    expect(saved[3].name).toBe('roles.yaml')
  })

  it('読み込みの上限を超えると知らせる', async () => {
    renderApp(PATH, {
      routes: {
        'GET /api/admin/role-transfer/export': {
          body: 'version: 1\n',
          headers: {
            'Content-Type': 'application/yaml',
            'Content-Disposition': 'attachment; filename="roles.yml"',
            'X-Role-Transfer-Exceeds-Import-Limit': 'true',
          },
        },
      },
    })
    await findHeading('権限の受け渡し')
    await userEvent.click(screen.getByRole('button', { name: '書き出す' }))
    expect(
      await screen.findByText(
        '書き出したファイルは読み込みの上限（5 MiB）を超えています。このままでは読み込めません。',
      ),
    ).toBeInTheDocument()
    expect(saved).toEqual([{ name: 'roles.yml', href: 'blob:roles' }])
  })

  it('書き出せない', async () => {
    let reply: Reply = { status: 500, body: {} }
    renderApp(PATH, {
      routes: { 'GET /api/admin/role-transfer/export': () => reply },
    })
    await findHeading('権限の受け渡し')
    const exportButton = screen.getByRole('button', { name: '書き出す' })
    await userEvent.click(exportButton)
    expect(
      await screen.findByText('操作できませんでした。もう一度お試しください。'),
    ).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '知らせを閉じる' }))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()

    reply = 'network'
    await userEvent.click(exportButton)
    expect(
      await screen.findByText('操作できませんでした。もう一度お試しください。'),
    ).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '知らせを閉じる' }))

    // ACCESS_DENIED でない 403 は、画面は code によらず知らせず、シェルも扱わない
    reply = { status: 403, body: { code: 'FORBIDDEN' } }
    await userEvent.click(exportButton)
    await waitFor(() => expect(exportButton).toHaveAttribute('aria-disabled', 'false'))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
    expect(saved).toEqual([])
  })

  it('書き出しの 403（ACCESS_DENIED）はシェルが権限の無い表示に替え、ログインの状態を読み直す', async () => {
    atRoleTransfer()
    const { calls } = renderApp(PATH, {
      routes: {
        'GET /api/admin/role-transfer/export': { status: 403, body: { code: 'ACCESS_DENIED' } },
        'POST /api/auth/session/refresh': { body: session(normalUser) },
      },
    })
    await findHeading('権限の受け渡し')
    await userEvent.click(screen.getByRole('button', { name: '書き出す' }))
    expect(await screen.findByText('この画面を使う権限がありません')).toBeInTheDocument()
    expect(await findHeading('権限の受け渡し')).toBeInTheDocument()
    await waitFor(() => expect(refreshCalls(calls).length).toBe(1))
    // 画面の失敗の知らせを重ねて出さず、保存もしない
    expect(
      screen.queryByText('操作できませんでした。もう一度お試しください。'),
    ).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '書き出す' })).not.toBeInTheDocument()
    expect(saved).toEqual([])
  })
})

describe('権限の読み込み', () => {
  it('確かめて、変わる点を見て、適用する', async () => {
    let applyReply: Reply = { status: 409, body: { code: 'ROLE_TRANSFER_STALE' } }
    const { calls, container } = renderApp(PATH, {
      routes: {
        'POST /api/admin/role-transfer/check': { body: checkResult },
        'POST /api/admin/role-transfer/apply': () => applyReply,
      },
    })
    await findHeading('権限の受け渡し')
    const check = screen.getByRole('button', { name: '確かめる' })
    // ファイルを選ぶ前は確かめられない
    expect(check).toHaveAttribute('aria-disabled', 'true')
    await userEvent.click(check)
    expect(calls.some((c) => c.method === 'POST')).toBe(false)

    const text = 'version: 1\nroles:\n  - name: 営業\n'
    await chooseFile(yaml('roles.yaml', text))
    expect(
      screen.getByText(`選んだファイル: roles.yaml（${new Blob([text]).size} バイト）`),
    ).toBeInTheDocument()
    await userEvent.click(check)
    expect(await screen.findByRole('heading', { name: '確かめた結果' })).toBeInTheDocument()
    const sent = calls.find((c) => c.path === '/api/admin/role-transfer/check')
    expect(sent?.body).toBe(text)
    expect(sent?.headers['Content-Type']).toBe('application/yaml')

    const table = screen.getByRole('table', { name: 'ロールごとの変わる点' })
    expect(within(table).getByText('置き換える')).toBeInTheDocument()
    expect(within(table).getByText('作る')).toBeInTheDocument()
    expect(
      screen.getByText(
        '置き換えるロールでは、ファイルに無い対象の設定は「設定なし」に戻ります（消える: 2）。',
      ),
    ).toBeInTheDocument()
    expect(screen.getByText('ファイルに無いロール（閲覧、監査）は残ります。')).toBeInTheDocument()

    // 変わる点を開く
    const toggle = screen.getByRole('button', { name: '営業の変わる点を開く' })
    expect(toggle).toHaveAttribute('aria-expanded', 'false')
    await userEvent.click(toggle)
    expect(screen.getByRole('button', { name: '営業の変わる点を閉じる' })).toHaveAttribute(
      'aria-expanded',
      'true',
    )
    expect(screen.getByText('sales.t1')).toBeInTheDocument()
    expect(screen.getByText('主権限 READ・CREATE 可・DELETE 不可')).toBeInTheDocument()
    expect(screen.getByText('主権限 FULL・CREATE 設定なし・DELETE 設定なし')).toBeInTheDocument()
    expect(
      screen.getByText('主権限 設定なし・CREATE 設定なし・DELETE 設定なし'),
    ).toBeInTheDocument()
    expect(screen.getByText('主権限 READ・CREATE 不可・DELETE 可')).toBeInTheDocument()
    expect(screen.getAllByText('設定なし').length).toBe(2)
    expect(screen.getByText('sales.emp.salary')).toBeInTheDocument()
    expect(screen.getByText('⚠ 今の DSL に無い')).toBeInTheDocument()
    expect(screen.getByText('ファイルで足す')).toBeInTheDocument()
    expect(screen.getByText('ファイルで変わる')).toBeInTheDocument()
    expect(screen.getByText('ファイルに無い')).toBeInTheDocument()
    expect(screen.getByText('1〜3 件目 / 全 3 件')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '新任の変わる点を開く' }))
    expect(screen.getByText('変わる点はありません。')).toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()

    // 適用の確かめ（やめる）
    const applyButton = screen.getByRole('button', { name: '適用する' })
    await userEvent.click(applyButton)
    let dialog = await screen.findByRole('alertdialog', { name: '適用する' })
    expect(
      within(dialog).getByText(
        '2 つのロールを置き換え・作成します。置き換えるロールでは、ファイルに無い対象の設定（2 件）は設定なしに戻ります。ファイルに無いロールは残ります。',
      ),
    ).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: 'やめる' }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    await waitFor(() => expect(applyButton).toHaveFocus())
    expect(calls.some((c) => c.path === '/api/admin/role-transfer/apply')).toBe(false)

    // 確かめた後に変わっていた（結果を捨てる）
    await userEvent.click(applyButton)
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '適用する' }))
    expect(
      await screen.findByText(
        '確かめた後にロールの設定が変わったため、適用できませんでした。もう一度[確かめる]を押してください。',
      ),
    ).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: '確かめた結果' })).not.toBeInTheDocument()
    const applied = calls.find((c) => c.path === '/api/admin/role-transfer/apply')
    expect(applied?.body).toBe(text)
    expect(applied?.headers['X-Role-Transfer-Fingerprint']).toBe('fp-123')
    expect(applied?.headers['Content-Type']).toBe('application/yaml')

    // もう一度確かめて適用する
    applyReply = { body: { created: 1, replaced: 1 } }
    await userEvent.click(check)
    await userEvent.click(await screen.findByRole('button', { name: '適用する' }))
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '適用する' }))
    expect(await screen.findByText('適用しました（作成 1・置き換え 1）。')).toBeInTheDocument()
    expect(screen.getByText('ファイルが選ばれていません。')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: '確かめた結果' })).not.toBeInTheDocument()
    expect((screen.getByLabelText('ファイルを選ぶ') as HTMLInputElement).value).toBe('')
  })

  it('変わる点が 100 件を超えるとページを送る', async () => {
    const many = Array.from({ length: 150 }, (_, i) => change(i + 1))
    renderApp(PATH, {
      routes: {
        'POST /api/admin/role-transfer/check': {
          body: {
            fingerprint: 'fp',
            roles: [{ ...checkResult.roles[0], changes: many }],
            untouchedRoles: [],
          },
        },
      },
    })
    await findHeading('権限の受け渡し')
    await chooseFile(yaml())
    await userEvent.click(screen.getByRole('button', { name: '確かめる' }))
    await userEvent.click(await screen.findByRole('button', { name: '営業の変わる点を開く' }))
    // 残るロールが無ければ知らせない
    expect(screen.queryByText(/ファイルに無いロール/)).not.toBeInTheDocument()
    expect(screen.getByText('1〜100 件目 / 全 150 件')).toBeInTheDocument()
    expect(screen.getByText('sales.t100')).toBeInTheDocument()
    expect(screen.queryByText('sales.t101')).not.toBeInTheDocument()
    const prev = screen.getByRole('button', { name: '前へ' })
    const next = screen.getByRole('button', { name: '次へ' })
    expect(prev).toHaveAttribute('aria-disabled', 'true')
    await userEvent.click(prev)
    expect(screen.getByText('1〜100 件目 / 全 150 件')).toBeInTheDocument()
    await userEvent.click(next)
    expect(screen.getByText('101〜150 件目 / 全 150 件')).toBeInTheDocument()
    expect(screen.getByText('sales.t150')).toBeInTheDocument()
    expect(next).toHaveAttribute('aria-disabled', 'true')
    await userEvent.click(next)
    expect(screen.getByText('101〜150 件目 / 全 150 件')).toBeInTheDocument()
    await userEvent.click(prev)
    expect(screen.getByText('1〜100 件目 / 全 150 件')).toBeInTheDocument()
  })

  it('大きすぎるファイルは確かめない', async () => {
    const { calls } = renderApp(PATH, {
      routes: { 'POST /api/admin/role-transfer/check': { body: checkResult } },
    })
    await findHeading('権限の受け渡し')
    const big = yaml('big.yaml')
    Object.defineProperty(big, 'size', { value: 5_242_881 })
    await chooseFile(big)
    expect(screen.getByRole('alert')).toHaveTextContent('ファイルが大きすぎます（上限 5 MiB）。')
    const check = screen.getByRole('button', { name: '確かめる' })
    expect(check).toHaveAttribute('aria-disabled', 'true')
    await userEvent.click(check)
    expect(calls.some((c) => c.method === 'POST')).toBe(false)
    // 選び直すと誤りは消える
    await chooseFile(yaml('ok.yaml'))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(check).toHaveAttribute('aria-disabled', 'false')
  })

  it('誤りの種類の13個の理由に文言がある（UI-706）', () => {
    const reasons = [
      'SYNTAX',
      'TOO_DEEP',
      'TOO_MANY_ALIASES',
      'TAG_NOT_ALLOWED',
      'DUPLICATE_KEY',
      'UNSUPPORTED_VERSION',
      'MISSING_KEY',
      'UNKNOWN_KEY',
      'INVALID_VALUE',
      'INVALID_ROLE_NAME',
      'DUPLICATE_ROLE',
      'INVALID_TARGET_NAME',
      'COLUMN_AUX_NOT_ALLOWED',
    ]
    for (const lang of ['ja', 'en'] as const) {
      const messages: Record<string, string> = roleTransferMessages[lang]
      for (const r of reasons)
        expect(messages[`roletransfer.err.${r}`], `${lang}:${r}`).toBeTruthy()
    }
  })

  it('ファイルの誤りを表で出す', async () => {
    let reply: Reply = {
      status: 400,
      body: {
        code: 'ROLE_TRANSFER_INVALID',
        errors: [
          { reason: 'TAG_NOT_ALLOWED', line: 3, column: 5, path: null },
          { reason: 'MISSING_KEY', line: null, column: null, path: 'roles[0].name' },
          { reason: 'SOMETHING_NEW', line: 9, column: 1, path: '' },
        ],
      },
    }
    const { container } = renderApp(PATH, {
      routes: { 'POST /api/admin/role-transfer/check': () => reply },
    })
    await findHeading('権限の受け渡し')
    await chooseFile(yaml())
    const check = screen.getByRole('button', { name: '確かめる' })
    await userEvent.click(check)
    const alert = await screen.findByText('ファイルに誤りがあります（3 件）。')
    await waitFor(() => expect(alert.closest('[tabindex="-1"]')).toHaveFocus())
    const region = screen.getByRole('region', { name: 'ファイルに誤りがあります（3 件）。' })
    expect(within(region).getByText('タグ（!!str など）は使えません')).toBeInTheDocument()
    expect(within(region).getByText('必要な項目がありません')).toBeInTheDocument()
    expect(within(region).getByText('roles[0].name')).toBeInTheDocument()
    // 知らない理由は一般の文
    expect(within(region).getByText('ファイルに誤りがあります')).toBeInTheDocument()
    // 無い値は「なし」と読ませる
    expect(within(region).getAllByText('なし').length).toBe(4)
    expect(await axe(container)).toHaveNoViolations()

    // 誤りの一覧が無いときは 0 件
    reply = { status: 400, body: { code: 'ROLE_TRANSFER_INVALID' } }
    await userEvent.click(check)
    expect(await screen.findByText('ファイルに誤りがあります（0 件）。')).toBeInTheDocument()

    // ファイルを選び直すと誤りは消える
    await chooseFile(yaml('again.yaml'))
    expect(screen.queryByText(/ファイルに誤りがあります/)).not.toBeInTheDocument()
  })

  it('確かめの失敗を出し分ける', async () => {
    let reply: Reply = { status: 413, body: { code: 'PAYLOAD_TOO_LARGE' } }
    const { calls } = renderApp(PATH, {
      routes: { 'POST /api/admin/role-transfer/check': () => reply },
    })
    await findHeading('権限の受け渡し')
    await chooseFile(yaml())
    const check = screen.getByRole('button', { name: '確かめる' })
    const expectNotice = async (text: string) => {
      await userEvent.click(check)
      expect(await screen.findByText(text)).toBeInTheDocument()
      expect(screen.queryByRole('heading', { name: '確かめた結果' })).not.toBeInTheDocument()
      await userEvent.click(screen.getByRole('button', { name: '知らせを閉じる' }))
    }
    await expectNotice('ファイルが大きすぎます（上限 5 MiB）。')
    reply = { status: 409, body: { code: 'DSL_NOT_APPLIED' } }
    await expectNotice('DSL が適用されていないため読み込めません。')
    reply = { status: 409, body: { code: 'ROLE_BUSY' } }
    await expectNotice('ほかの読み込みか操作と重なりました。少し待ってからもう一度お試しください。')
    reply = { status: 500, body: {} }
    await expectNotice('操作できませんでした。もう一度お試しください。')
    reply = 'network'
    await expectNotice('操作できませんでした。もう一度お試しください。')
    // ACCESS_DENIED でない 403 は、画面は code によらず知らせず、シェルも扱わない
    reply = { status: 403, body: { code: 'FORBIDDEN' } }
    await userEvent.click(check)
    await waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/admin/role-transfer/check').length).toBe(6),
    )
    await waitFor(() => expect(check).toHaveAttribute('aria-disabled', 'false'))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: '確かめた結果' })).not.toBeInTheDocument()
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
    expect(refreshCalls(calls)).toEqual([])
  })

  it('適用の失敗を出し分ける', async () => {
    let reply: Reply = { status: 409, body: { code: 'ROLE_NO_CHANGE' } }
    const { calls } = renderApp(PATH, {
      routes: {
        'POST /api/admin/role-transfer/check': { body: checkResult },
        'POST /api/admin/role-transfer/apply': () => reply,
      },
    })
    await findHeading('権限の受け渡し')
    await chooseFile(yaml())
    await userEvent.click(screen.getByRole('button', { name: '確かめる' }))
    const applyOnce = async () => {
      await userEvent.click(await screen.findByRole('button', { name: '適用する' }))
      const dialog = await screen.findByRole('alertdialog')
      await userEvent.click(within(dialog).getByRole('button', { name: '適用する' }))
      await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    }
    await applyOnce()
    // 変わる点が無いのは情報として出す
    const info = await screen.findByText('変わる点はありませんでした。')
    expect(info.closest('[role="status"]')).not.toBeNull()
    // 結果は残るのでもう一度適用できる
    reply = { status: 409, body: { code: 'ROLE_BUSY' } }
    await applyOnce()
    expect(
      await screen.findByText(
        'ほかの読み込みか操作と重なりました。少し待ってからもう一度お試しください。',
      ),
    ).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '知らせを閉じる' }))
    const expectNotice = async (text: string) => {
      await applyOnce()
      expect(await screen.findByText(text)).toBeInTheDocument()
      // 確かめた結果は残る
      expect(screen.getByRole('heading', { name: '確かめた結果' })).toBeInTheDocument()
      await userEvent.click(screen.getByRole('button', { name: '知らせを閉じる' }))
    }
    reply = { status: 409, body: { code: 'DSL_NOT_APPLIED' } }
    await expectNotice('DSL が適用されていないため読み込めません。')
    reply = { status: 500, body: {} }
    await expectNotice('操作できませんでした。もう一度お試しください。')
    reply = 'network'
    await expectNotice('操作できませんでした。もう一度お試しください。')
    // ACCESS_DENIED でない 403 は、画面は code によらず知らせず、シェルも扱わない
    reply = { status: 403, body: { code: 'FORBIDDEN' } }
    await applyOnce()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(calls.filter((c) => c.path === '/api/admin/role-transfer/apply').length).toBe(6)
    expect(screen.getByRole('heading', { name: '確かめた結果' })).toBeInTheDocument()
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
    expect(refreshCalls(calls)).toEqual([])
  })

  it.each([
    ['確かめ', 'check'],
    ['適用', 'apply'],
  ])(
    '%sの 403（ACCESS_DENIED）はシェルが権限の無い表示に替え、画面は知らせない',
    async (_label, op) => {
      atRoleTransfer()
      const { calls } = renderApp(PATH, {
        routes: {
          'POST /api/admin/role-transfer/check':
            op === 'check'
              ? { status: 403, body: { code: 'ACCESS_DENIED' } }
              : { body: checkResult },
          'POST /api/admin/role-transfer/apply': { status: 403, body: { code: 'ACCESS_DENIED' } },
          'POST /api/auth/session/refresh': { body: session(normalUser) },
        },
      })
      await findHeading('権限の受け渡し')
      await chooseFile(yaml())
      await userEvent.click(screen.getByRole('button', { name: '確かめる' }))
      if (op === 'apply') {
        await userEvent.click(await screen.findByRole('button', { name: '適用する' }))
        const dialog = await screen.findByRole('alertdialog')
        await userEvent.click(within(dialog).getByRole('button', { name: '適用する' }))
      }
      expect(await screen.findByText('この画面を使う権限がありません')).toBeInTheDocument()
      expect(await findHeading('権限の受け渡し')).toBeInTheDocument()
      await waitFor(() => expect(refreshCalls(calls).length).toBe(1))
      expect(calls.filter((c) => c.path === `/api/admin/role-transfer/${op}`).length).toBe(1)
      // 画面の失敗の知らせを重ねて出さない
      expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
      expect(
        screen.queryByText('操作できませんでした。もう一度お試しください。'),
      ).not.toBeInTheDocument()
      expect(screen.queryByRole('heading', { name: '確かめた結果' })).not.toBeInTheDocument()
    },
  )
})
