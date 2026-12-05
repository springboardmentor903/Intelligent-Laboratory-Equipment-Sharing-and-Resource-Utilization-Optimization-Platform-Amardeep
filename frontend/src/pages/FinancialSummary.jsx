import { useCallback, useEffect, useState } from 'react'
import api from '../api/axiosInstance'
import BillingTabs from '../components/BillingTabs'
import '../styles/MaintenanceWorkflow.css'

function money(val) {
  return `$${Number(val || 0).toFixed(2)}`
}

export default function FinancialSummary() {
  const [start, setStart] = useState('')
  const [end, setEnd] = useState('')
  const [summary, setSummary] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const params = {}
      if (start) params.start = start
      if (end) params.end = end
      const res = await api.get('/api/billing/summary', { params })
      setSummary(res.data)
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to load financial summary.')
    } finally {
      setLoading(false)
    }
  }, [start, end])

  useEffect(() => {
    load()
  }, [load])

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">COST &amp; BILLING</p>
          <h1>Financial Summary</h1>
        </div>
      </div>

      <BillingTabs />

      {error && <div className="module-alert" role="alert">{error}</div>}

      <div className="mw-filters">
        <div className="form-field">
          <label htmlFor="fs-start">From</label>
          <input id="fs-start" type="date" value={start} onChange={(e) => setStart(e.target.value)} />
        </div>
        <div className="form-field">
          <label htmlFor="fs-end">To</label>
          <input id="fs-end" type="date" value={end} onChange={(e) => setEnd(e.target.value)} />
        </div>
      </div>

      {loading ? (
        <p role="status">Loading financial summary…</p>
      ) : summary && (
        <>
          <div className="booking-form-card">
            <h2 style={{ marginTop: 0 }}>Pending Charges Awaiting Invoice Generation</h2>
            <div className="mw-cards">
              <div className="mw-stat-card">
                <div className="mw-stat-label">Pending Charges Amount</div>
                <div className="mw-stat-value">{money(summary.pendingChargesAmount)}</div>
              </div>
              <div className="mw-stat-card">
                <div className="mw-stat-label">Pending Charge Count</div>
                <div className="mw-stat-value">{summary.pendingChargesCount ?? 0}</div>
              </div>
            </div>
          </div>

          <div className="booking-form-card">
            <h2 style={{ marginTop: 0 }}>Issued Invoices (Receivables)</h2>
            <div className="mw-cards">
              <div className="mw-stat-card"><div className="mw-stat-label">Invoiced</div><div className="mw-stat-value">{money(summary.issued?.invoiced)}</div></div>
              <div className="mw-stat-card"><div className="mw-stat-label">Paid</div><div className="mw-stat-value">{money(summary.issued?.paid)}</div></div>
              <div className="mw-stat-card"><div className="mw-stat-label">Outstanding</div><div className="mw-stat-value">{money(summary.issued?.outstanding)}</div></div>
              <div className="mw-stat-card"><div className="mw-stat-label">Overdue</div><div className="mw-stat-value" style={{ color: '#dc2626' }}>{money(summary.issued?.overdue)}</div></div>
            </div>
          </div>

          <div className="booking-form-card">
            <h2 style={{ marginTop: 0 }}>Received Invoices (Payables)</h2>
            <div className="mw-cards">
              <div className="mw-stat-card"><div className="mw-stat-label">Invoiced</div><div className="mw-stat-value">{money(summary.received?.invoiced)}</div></div>
              <div className="mw-stat-card"><div className="mw-stat-label">Paid</div><div className="mw-stat-value">{money(summary.received?.paid)}</div></div>
              <div className="mw-stat-card"><div className="mw-stat-label">Outstanding</div><div className="mw-stat-value">{money(summary.received?.outstanding)}</div></div>
              <div className="mw-stat-card"><div className="mw-stat-label">Overdue</div><div className="mw-stat-value" style={{ color: '#dc2626' }}>{money(summary.received?.overdue)}</div></div>
            </div>
          </div>
        </>
      )}
    </section>
  )
}
