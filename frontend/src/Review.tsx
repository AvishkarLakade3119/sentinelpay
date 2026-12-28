import { useCallback, useEffect, useState } from 'react'
import { api, ApiError } from './api'
import Explain from './Explain'

type Held = { id: string; payer: string; payee: string; amount: number; createdAt: string }
type Event = { paymentId: string; analyst: string; result: string; reason: string; createdAt: string }
const rupees = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' })

export default function Review({ token, expired }: { token: string; expired: () => void }) {
  const [queue, setQueue] = useState<Held[] | null>(null)
  const [events, setEvents] = useState<Event[]>([])
  const [reasons, setReasons] = useState<Record<string, string>>({})
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)

  const fail = useCallback((x: unknown) => {
    if (x instanceof ApiError && x.status === 401) expired()
    else setMessage((x as Error).message)
  }, [expired])

  const load = useCallback(async () => {
    const [q, e] = await Promise.all([api<Held[]>('/review/payments', token), api<Event[]>('/review/audit', token)])
    setQueue(q); setEvents(e)
  }, [token])

  useEffect(() => { load().catch(fail) }, [])

  async function decide(id: string, approve: boolean) {
    const reason = (reasons[id] ?? '').trim()
    if (!reason) { setMessage('Write a reason before deciding.'); return }
    setBusy(true); setMessage('')
    try {
      await api(`/review/payments/${id}`, token, { approve, reason })
      setMessage(approve ? 'Approval recorded.' : 'Payment rejected.')
      await load()
    } catch (x) { fail(x) } finally { setBusy(false) }
  }

  return (
    <div className="space-y-8">
      <section>
        <div className="flex justify-between gap-2">
          <h2 className="text-xl font-semibold">Payments held for review</h2>
          <button className="underline" onClick={() => load().catch(fail)}>Refresh</button>
        </div>
        {queue === null ? <p>Loading</p> : queue.length === 0 ? <p>Nothing is waiting for review.</p> : queue.map(p => (
          <article key={p.id} className="mt-3 border border-rule bg-white p-3">
            <p className="font-semibold">{rupees.format(p.amount)} from {p.payer} to {p.payee}</p>
            <p className="text-sm">{new Date(p.createdAt).toLocaleString('en-IN')}</p>
            <Explain id={p.id} token={token} />
            <label className="mt-2 block">Reason
              <input className="field" maxLength={200} value={reasons[p.id] ?? ''} onChange={e => setReasons({ ...reasons, [p.id]: e.target.value })} />
            </label>
            <div className="mt-2 flex gap-2">
              <button className="btn" disabled={busy} onClick={() => decide(p.id, true)}>Approve</button>
              <button className="rounded border border-red-700 px-4 py-2 font-semibold text-red-700" disabled={busy} onClick={() => decide(p.id, false)}>Reject</button>
            </div>
          </article>
        ))}
      </section>
      <p role="status" className="font-semibold">{message}</p>
      <section>
        <h2 className="text-xl font-semibold">Recent decisions</h2>
        <ul className="divide-y divide-rule">
          {events.map(e => <li key={e.paymentId} className="py-2">{e.result} by {e.analyst}: {e.reason} <span className="text-sm">({new Date(e.createdAt).toLocaleString('en-IN')})</span></li>)}
        </ul>
      </section>
    </div>
  )
}
