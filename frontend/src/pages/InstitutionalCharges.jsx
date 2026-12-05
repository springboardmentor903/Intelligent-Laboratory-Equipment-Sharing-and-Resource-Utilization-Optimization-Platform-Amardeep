import { useCallback, useEffect, useState } from 'react'
import api from '../api/axiosInstance'
import BillingTabs from '../components/BillingTabs'
import '../styles/MaintenanceWorkflow.css'

function money(val) {
  return `$${Number(val || 0).toFixed(2)}`
}

export default function InstitutionalCharges() {
  const [data, setData] = useState(null)
  const [departments, setDepartments] = useState([])
  const [departmentId, setDepartmentId] = useState('')
  const [chargeType, setChargeType] = useState('')
  const [status, setStatus] = useState('')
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
      if (departmentId) params.departmentId = departmentId
      if (chargeType) params.chargeType = chargeType
      if (status) params.status = status
      if (start) params.start = start
      if (end) params.end = end
      const res = await api.get('/api/billing/charges', { params })
      setData(res.data)
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to load institutional charges.')
    } finally {
      setLoading(false)
    }
  }, [page, departmentId, chargeType, status, start, end])

  useEffect(() => {
    load()
  }, [load])

  useEffect(() => {
    api.get('/api/departments')
      .then((res) => setDepartments(Array.isArray(res.data) ? res.data : []))
      .catch(() => {})
  }, [])

  const items = data?.content || []

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">COST &amp; BILLING</p>
          <h1>Institutional Usage Charges</h1>
        </div>
      </div>

      <BillingTabs />

      {error && <div className="module-alert" role="alert">{error}</div>}

      <div className="mw-cards">
        <div className="mw-stat-card">
          <div className="mw-stat-label">Total Filtered Amount</div>
          <div className="mw-stat-value">{money(data?.totalAmount)}</div>
        </div>
        <div className="mw-stat-card">
          <div className="mw-stat-label">Total Usage Hours</div>
          <div className="mw-stat-value">{(Number(data?.totalMinutes || 0) / 60).toFixed(2)} hr</div>
        </div>
        <div className="mw-stat-card">
          <div className="mw-stat-label">Records</div>
          <div className="mw-stat-value">{data?.totalElements ?? 0}</div>
        </div>
      </div>

      <div className="mw-filters">
        <div className="form-field">
          <label htmlFor="ic-dept">Department</label>
          <select id="ic-dept" value={departmentId} onChange={(e) => { setDepartmentId(e.target.value); setPage(0) }}>
            <option value="">All departments</option>
            {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
          </select>
        </div>
        <div className="form-field">
          <label htmlFor="ic-type">Charge Type</label>
          <select id="ic-type" value={chargeType} onChange={(e) => { setChargeType(e.target.value); setPage(0) }}>
            <option value="">All types</option>
            <option value="INTERNAL">INTERNAL</option>
            <option value="EXTERNAL">EXTERNAL</option>
            <option value="UNASSIGNED">UNASSIGNED</option>
          </select>
        </div>
        <div className="form-field">
          <label htmlFor="ic-status">Status</label>
          <select id="ic-status" value={status} onChange={(e) => { setStatus(e.target.value); setPage(0) }}>
            <option value="">All statuses</option>
            <option value="PENDING">PENDING</option>
            <option value="INVOICED">INVOICED</option>
            <option value="PAID">PAID</option>
            <option value="UNBILLED">UNBILLED</option>
          </select>
        </div>
        <div className="form-field">
          <label htmlFor="ic-start">From</label>
          <input id="ic-start" type="date" value={start} onChange={(e) => { setStart(e.target.value); setPage(0) }} />
        </div>
        <div className="form-field">
          <label htmlFor="ic-end">To</label>
          <input id="ic-end" type="date" value={end} onChange={(e) => { setEnd(e.target.value); setPage(0) }} />
        </div>
      </div>

      <div className="mw-table-wrap">
        {loading ? (
          <div style={{ padding: '1rem' }} role="status">Loading institutional charges…</div>
        ) : items.length === 0 ? (
          <div style={{ padding: '1rem' }}>No charges found.</div>
        ) : (
          <table className="mw-table">
            <thead>
              <tr>
                <th>Equipment</th>
                <th>User &amp; Department</th>
                <th>Type</th>
                <th>Date</th>
                <th>Usage</th>
                <th>Rate / Hr</th>
                <th>Amount</th>
                <th>Status</th>
              </tr>
            </thead>
            <tbody>
              {items.map((c) => (
                <tr key={c.id}>
                  <td><strong>{c.equipmentName}</strong></td>
                  <td>
                    <div>{c.userName}</div>
                    <small>{c.departmentName}</small>
                  </td>
                  <td><span className="mw-badge">{c.chargeType}</span></td>
                  <td>{c.usageDate ? new Date(c.usageDate).toLocaleString() : '—'}</td>
                  <td>{(Number(c.actualMinutes || 0) / 60).toFixed(2)} hr ({c.actualMinutes}m)</td>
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
