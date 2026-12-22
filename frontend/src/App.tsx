import { FormEvent, useCallback, useEffect, useRef, useState } from 'react'
import { api, ApiError, Payment } from './api'
import Review from './Review'

const rupees = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' })
const STATUS = {
  COMPLETED: ['Completed', 'text-bank'],
  PENDING_REVIEW: ['Held for review', 'text-amber-800'],
  BLOCKED: ['Blocked', 'text-red-700'],
  DECLINED: ['Declined, low balance', 'text-red-700'],
} as const

function deviceId() {
  let id = localStorage.getItem('device')
  if (!id) localStorage.setItem('device', (id = crypto.randomUUID()))
  return id
}

export default function App() {
  const [session, setSession] = useState<{ token: string; user: string; role: string } | null>(null)
  const [notice, setNotice] = useState('')
  const expire = () => { setSession(null); setNotice('Your session ended. Sign in again.') }
  return (
    <main className="mx-auto max-w-3xl p-4 sm:p-8">
      <header className="mb-6 flex flex-wrap items-baseline justify-between gap-2 border-b-4 border-double border-rule pb-3">
        <h1 className="text-2xl font-bold">SentinelPay</h1>
        <p className="text-sm">Simulated money only</p>
        {session && <button className="underline" onClick={() => { setSession(null); setNotice('') }}>Sign out {session.user}</button>}
      </header>
      {!session ? <SignIn notice={notice} done={setSession} />
        : session.role === 'ANALYST' ? <Review token={session.token} expired={expire} />
        : <Dashboard token={session.token} expired={expire} />}
    </main>
  )
}

function SignIn({ notice, done }: { notice: string; done: (s: { token: string; user: string; role: string }) => void }) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [isNew, setNew] = useState(false)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(e: FormEvent) {
    e.preventDefault(); setBusy(true); setError('')
    try {
      if (isNew) await api('/auth/register', undefined, { username, password })
      const r = await api<{ access_token: string; role: string }>('/auth/login', undefined, { username, password })
      done({ token: r.access_token, user: username, role: r.role })
    } catch (x) {
      const s = x instanceof ApiError ? x.status : 0
      setError(s === 401 ? 'Wrong username or password.' : s === 409 ? 'That username is taken.' : (x as Error).message)
    } finally { setBusy(false) }
  }

  return (
    <form onSubmit={submit} className="mx-auto max-w-sm space-y-4">
      <h2 className="text-xl font-semibold">{isNew ? 'Create account' : 'Sign in'}</h2>
      {notice && <p role="status">{notice}</p>}
      <label className="block">Username
        <input className="field" required pattern={isNew ? '[a-z0-9_]{3,30}' : '[a-z0-9_\\-]{3,30}'} title="3 to 30 lowercase letters, digits or _" autoComplete="username" value={username} onChange={e => setUsername(e.target.value)} />
      </label>
      <label className="block">Password
        <input className="field" type="password" required minLength={8} maxLength={64} autoComplete={isNew ? 'new-password' : 'current-password'} value={password} onChange={e => setPassword(e.target.value)} />
      </label>
      {error && <p role="alert" className="text-red-700">{error}</p>}
      <button className="btn w-full" disabled={busy}>{isNew ? 'Create account' : 'Sign in'}</button>
      <button type="button" className="underline" onClick={() => { setNew(!isNew); setError('') }}>{isNew ? 'I already have an account' : 'Create a new account'}</button>
    </form>
  )
}

function Dashboard({ token, expired }: { token: string; expired: () => void }) {
  const [balance, setBalance] = useState<number | null>(null)
  const [history, setHistory] = useState<Payment[]>([])
  const [funds, setFunds] = useState('50000')
  const [payee, setPayee] = useState('')
  const [amount, setAmount] = useState('')
  const [newDevice, setNewDevice] = useState(false)
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)
  // Reused if the same payment is retried after a failure, so it cannot be charged twice
  const attempt = useRef({ body: '', key: '' })

  const fail = useCallback((x: unknown) => {
    if (x instanceof ApiError && x.status === 401) expired()
    else setMessage((x as Error).message)
  }, [expired])

  const load = useCallback(async () => {
    const [w, h] = await Promise.all([api<{ balance: number }>('/wallet', token), api<Payment[]>('/payments', token)])
    setBalance(w.balance); setHistory(h)
  }, [token])

  useEffect(() => { load().catch(fail) }, [])

  async function run(action: () => Promise<string>) {
    setBusy(true); setMessage('')
    try { setMessage(await action()); await load() } catch (x) { fail(x) } finally { setBusy(false) }
  }

  const addFunds = (e: FormEvent) => { e.preventDefault(); run(async () => {
    await api('/wallet/demo-funds', token, { amount: funds })
    return 'Demo funds added.'
  }) }

  const pay = (e: FormEvent) => { e.preventDefault(); run(async () => {
    const body = JSON.stringify({ payee, amount, newDevice })
    if (attempt.current.body !== body) attempt.current = { body, key: crypto.randomUUID() }
    const p = await api<Payment>('/payments', token, { payee, amount }, {
      'Idempotency-Key': attempt.current.key,
      'X-Device-Id': newDevice ? crypto.randomUUID() : deviceId(),
    })
    attempt.current = { body: '', key: '' }
    setAmount('')
    return `Payment to ${p.payee}: ${STATUS[p.status][0]}.`
  }) }

  return (
    <div className="space-y-8">
      <section>
        <h2 className="text-sm">Wallet balance</h2>
        <p className="text-4xl font-bold tabular-nums">{balance === null ? 'Loading' : rupees.format(balance)}</p>
        <form onSubmit={addFunds} className="mt-3 flex items-end gap-2">
          <label>Demo funds (₹)
            <input className="field" type="number" min="0.01" max="999999" step="0.01" required value={funds} onChange={e => setFunds(e.target.value)} />
          </label>
          <button className="btn" disabled={busy}>Add funds</button>
        </form>
      </section>
      <form onSubmit={pay} className="grid gap-3 sm:grid-cols-2">
        <h2 className="text-xl font-semibold sm:col-span-2">Send a payment</h2>
        <label>Recipient username
          <input className="field" required value={payee} onChange={e => setPayee(e.target.value)} />
        </label>
        <label>Amount (₹)
          <input className="field" type="number" min="0.01" max="9999999" step="0.01" required value={amount} onChange={e => setAmount(e.target.value)} />
        </label>
        <label className="sm:col-span-2"><input type="checkbox" className="mr-2" checked={newDevice} onChange={e => setNewDevice(e.target.checked)} />Simulate a new device (for testing fraud rules)</label>
        <button className="btn justify-self-start" disabled={busy}>Send payment</button>
      </form>
      <p role="status" className="font-semibold">{message}</p>
      <section>
        <h2 className="mb-2 text-xl font-semibold">Sent payments</h2>
        {history.length === 0 ? <p>No payments yet. Add funds, then pay another account.</p> : (
          <ul className="divide-y divide-rule border-y border-rule bg-white">
            {history.map(p => (
              <li key={p.id} className="flex flex-wrap items-center justify-between gap-2 px-3 py-3">
                <span>{p.payee}<span className="block text-sm">{new Date(p.createdAt).toLocaleString('en-IN')}</span></span>
                <span className="text-right tabular-nums">{rupees.format(p.amount)}<span className={`block text-sm font-semibold ${STATUS[p.status][1]}`}>{STATUS[p.status][0]}</span></span>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}
