import { useCallback, useEffect, useState } from 'react'
import api from '../api/axiosInstance'
import MaintenanceTabs from '../components/MaintenanceTabs'
import '../styles/MaintenanceWorkflow.css'

function formatDuration(minutes) {
  if (minutes == null) return '0 min'
  const m = Number(minutes)
  if (m < 60) return `${m} min`
  const h = Math.floor(m / 60)
  const rem = m % 60
  return rem ? `${h}h ${rem}m` : `${h}h`
}

function extractError(err) {
  return err?.response?.data?.message || err?.response?.data?.error || err?.message || 'Unable to load downtime analytics.'
}

export default function MaintenanceOverview() {
  const [scope, setScope] = useState('INSTITUTION')
  const [scopeId, setScopeId] = useState('')
  const [start, setStart] = useState(() => new Date(Date.now() - 30 * 86400 * 1000).toISOString().slice(0, 16))
  const [end, setEnd] = useState(() => new Date().toISOString().slice(0, 16))
  const [equipment, setEquipment] = useState([])
  const [summary, setSummary] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const loadSummary = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const params = { scope }
      if (scope === 'EQUIPMENT' && scopeId) params.scopeId = scopeId
      if (start) params.start = `${start}:00`
      if (end) params.end = `${end}:00`
      const res = await api.get('/api/maintenance/analytics/downtime', { params })
      setSummary(res.data)
    } catch (err) {
      setError(extractError(err))
    } finally {
      setLoading(false)
    }
  }, [scope, scopeId, start, end])

  useEffect(() => {
    loadSummary()
  }, [loadSummary])

  useEffect(() => {
    api.get('/api/equipment')
      .then((res) => setEquipment(Array.isArray(res.data) ? res.data : []))
      .catch(() => {})
  }, [])

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">MAINTENANCE ANALYTICS</p>
          <h1>Downtime Overview</h1>
        </div>
      </div>

      <MaintenanceTabs />

      {error && <div className="module-alert" role="alert">{error}</div>}

      <div className="mw-filters">
        <div className="form-field">
          <label htmlFor="ov-scope">Scope</label>
          <select id="ov-scope" value={scope} onChange={(e) => setScope(e.target.value)}>
            <option value="INSTITUTION">Institution</option>
            <option value="EQUIPMENT">Specific Equipment</option>
          </select>
        </div>
        {scope === 'EQUIPMENT' && (
          <div className="form-field">
            <label htmlFor="ov-eq">Equipment</label>
            <select id="ov-eq" value={scopeId} onChange={(e) => setScopeId(e.target.value)}>
              <option value="">Select equipment…</option>
              {equipment.map((eq) => <option key={eq.id} value={eq.id}>{eq.name} ({eq.assetTag})</option>)}
            </select>
          </div>
        )}
        <div className="form-field">
          <label htmlFor="ov-start">Start</label>
          <input id="ov-start" type="datetime-local" value={start} onChange={(e) => setStart(e.target.value)} />
        </div>
        <div className="form-field">
          <label htmlFor="ov-end">End</label>
          <input id="ov-end" type="datetime-local" value={end} onChange={(e) => setEnd(e.target.value)} />
        </div>
      </div>

      {loading ? (
        <p role="status">Loading downtime summary…</p>
      ) : summary && (
        <>
          <div className="mw-cards">
            <div className="mw-stat-card">
              <div className="mw-stat-label">Total Raw Downtime</div>
              <div className="mw-stat-value">{formatDuration(summary.totalRawDowntimeMinutes)}</div>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">Open-Hours Downtime</div>
              <div className="mw-stat-value">{formatDuration(summary.totalOpenHoursDowntimeMinutes)}</div>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">Work Orders</div>
              <div className="mw-stat-value">{summary.workOrderCount ?? 0}</div>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">Avg Downtime / WO</div>
              <div className="mw-stat-value">{formatDuration(Math.round(summary.averageDowntimeMinutes || 0))}</div>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">% Open Hours Lost</div>
              <div className="mw-stat-value">{Number(summary.openHoursLostPercent || 0).toFixed(2)}%</div>
            </div>
          </div>

          <div className="mw-table-wrap">
            {summary.equipmentBreakdown?.length ? (
              <table className="mw-table">
                <thead>
                  <tr>
                    <th>Equipment</th>
                    <th>Asset Tag</th>
                    <th>Work Orders</th>
                    <th>Raw Downtime</th>
                    <th>Open-Hours Downtime</th>
                    <th>% Open Hours Lost</th>
                  </tr>
                </thead>
                <tbody>
                  {summary.equipmentBreakdown.map((row) => (
                    <tr key={row.equipmentId}>
                      <td><strong>{row.equipmentName || `#${row.equipmentId}`}</strong></td>
                      <td>{row.assetTag || '—'}</td>
                      <td>{row.workOrderCount ?? 0}</td>
                      <td>{formatDuration(row.rawDowntimeMinutes)}</td>
                      <td>{formatDuration(row.openHoursDowntimeMinutes)}</td>
                      <td>{Number(row.openHoursLostPercent || 0).toFixed(2)}%</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            ) : (
              <div style={{ padding: '1rem' }}>No downtime recorded in this window.</div>
            )}
          </div>
        </>
      )}
    </section>
  )
}
