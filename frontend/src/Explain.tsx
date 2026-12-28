import { useState } from 'react'
import { api } from './api'

type Result = { model_probability: number | null; findings: { fact: string; policy: { title: string; text: string } }[] }

export default function Explain({ id, token }: { id: string; token: string }) {
  const [result, setResult] = useState<Result | null>(null)
  const [error, setError] = useState('')

  async function load() {
    setError('')
    try { setResult(await api<Result>(`/review/payments/${id}/explanation`, token)) }
    catch (x) { setError((x as Error).message) }
  }

  return (
    <div className="mt-2">
      <button className="underline" onClick={load}>Explain this payment</button>
      {error && <p role="alert" className="text-red-700">{error}</p>}
      {result && (
        <div className="mt-2 border-l-4 border-rule pl-3 text-sm">
          <p>Model score now: {result.model_probability === null ? 'model unavailable' : result.model_probability.toFixed(2)}</p>
          {result.findings.length === 0 && <p>No policy point matched these facts.</p>}
          {result.findings.map(f => (
            <p key={f.fact} className="mt-2"><strong>{f.fact}.</strong> {f.policy.title}: {f.policy.text}</p>
          ))}
          <p className="mt-2">Facts are recalculated from stored payments. You make the decision.</p>
        </div>
      )}
    </div>
  )
}
