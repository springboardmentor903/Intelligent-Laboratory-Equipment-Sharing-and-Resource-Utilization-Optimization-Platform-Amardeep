import { useCallback, useEffect, useState } from 'react'
import api from '../api/axiosInstance'
import BillingTabs from '../components/BillingTabs'
import '../styles/MaintenanceWorkflow.css'

function formatHours(minutes) {
  const m = Number(minutes || 0)
  return `${(m / 60).toFixed(2)} hr (${m} min)`
}

function money(val) {
  return `$${Number(val || 0).toFixed(2)}`
}

export default function MyUsageCost() {
  const [data, setData] = useState(null)
  const [start, setStart] = useState('')
  const [end, setEnd] = useState('')
  const [page, setPage] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const params = { page, size: 10 }
      if (start) params.start = start
      if (end) params.end = end
      const res = await api.get('/api/billing/charges/my', { params })
      setData(res.data)
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to load your usage charges.')
    } finally {
      setLoading(false)
    }
  }, [page, start, end])

  useEffect(() => {
    load()
  }, [load])

  const items = data?.content || []

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">COST &amp; BILLING</p>
          <h1>My Usage Cost</h1>
        </div>
      </div>

      <BillingTabs />

      {error && <div className="module-alert" role="alert">{error}</div>}

      <div className="mw-cards">
        <div className="mw-stat-card">
          <div className="mw-stat-label">Total Charges</div>
          <div className="mw-stat-value">{money(data?.totalAmount)}</div>
        </div>
        <div className="mw-stat-card">
          <div className="mw-stat-label">Total Usage</div>
          <div className="mw-stat-value">{formatHours(data?.totalMinutes)}</div>
        </div>
        <div className="mw-stat-card">
          <div className="mw-stat-label">Charge Records</div>
          <div className="mw-stat-value">{data?.totalElements ?? 0}</div>
        </div>
      </div>

      <div className="mw-filters">
        <div className="form-field">
          <label htmlFor="my-start">From Date</label>
          <input id="my-start" type="date" value={start} onChange={(e) => { setStart(e.target.value); setPage(0) }} />
        </div>
        <div className="form-field">
          <label htmlFor="my-end">To Date</label>
          <input id="my-end" type="date" value={end} onChange={(e) => { setEnd(e.target.value); setPage(0) }} />
        </div>
      </div>

      <div className="mw-table-wrap">
        {loading ? (
          <div style={{ padding: '1rem' }} role="status">Loading charges…</div>
        ) : items.length === 0 ? (
          <div style={{ padding: '1rem' }}>No usage charges found for this period.</div>
        ) : (
          <table className="mw-table">
            <thead>
              <tr>
                <th>Equipment</th>
                <th>Date</th>
                <th>Hours Used</th>
                <th>Rate / Hr</th>
                <th>Amount</th>
                <th>Status</th>
              </tr>
            </thead>
            <tbody>
              {items.map((c) => (
                <tr key={c.id}>
                  <td><strong>{c.equipmentName}</strong> {c.assetTag ? `(${c.assetTag})` : ''}</td>
                  <td>{c.usageDate ? new Date(c.usageDate).toLocaleString() : '—'}</td>
                  <td>{formatHours(c.actualMinutes)}</td>
                  <td>{money(c.hourlyRateSnapshot)}</td>
                  <td><strong>{money(c.amount)}</strong></td>
                  <td><span className="mw-badge">{c.status}</span></td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      <div className="mw-pagination">
        <button type="button" className="secondary-button" disabled={page === 0} onClick={() => setPage((p) => Math.max(0, p - 1))}>
          Previous
        </button>
        <span>Page {(data?.page ?? 0) + 1} of {data?.totalPages ?? 1}</span>
        <button type="button" className="secondary-button" disabled={(data?.page ?? 0) + 1 >= (data?.totalPages ?? 1)} onClick={() => setPage((p) => p + 1)}>
          Next
        </button>
      </div>
    </section>
  )
}
