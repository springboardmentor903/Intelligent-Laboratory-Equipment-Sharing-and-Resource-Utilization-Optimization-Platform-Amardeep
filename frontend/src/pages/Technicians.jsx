import { useEffect, useState } from 'react'
import api from '../api/axiosInstance'
import MaintenanceTabs from '../components/MaintenanceTabs'
import '../styles/MaintenanceWorkflow.css'

export default function Technicians() {
  const [technicians, setTechnicians] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    setLoading(true)
    api.get('/api/maintenance/technicians')
      .then((res) => setTechnicians(Array.isArray(res.data) ? res.data : []))
      .catch((err) => setError(err?.response?.data?.message || err?.message || 'Unable to load technicians.'))
      .finally(() => setLoading(false))
  }, [])

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">WORKLOAD &amp; STAFFING</p>
          <h1>Lab Technicians</h1>
        </div>
      </div>

      <MaintenanceTabs />

      {error && <div className="module-alert" role="alert">{error}</div>}

      <div className="mw-table-wrap">
        {loading ? (
          <div style={{ padding: '1rem' }} role="status">Loading technician workloads…</div>
        ) : technicians.length === 0 ? (
          <div style={{ padding: '1rem' }}>No approved Lab Technicians found in this institution.</div>
        ) : (
          <table className="mw-table">
            <thead>
              <tr>
                <th>Technician</th>
                <th>Email</th>
                <th>Active Tasks</th>
                <th>In Progress</th>
                <th>Overdue Tasks</th>
                <th>Next Scheduled Date</th>
              </tr>
            </thead>
            <tbody>
              {technicians.map((t) => (
                <tr key={t.technicianId}>
                  <td><strong>{t.fullName}</strong></td>
                  <td>{t.email}</td>
                  <td>{t.activeTaskCount}</td>
                  <td>{t.inProgressTaskCount}</td>
                  <td>
                    <span className={t.overdueTaskCount > 0 ? 'mw-badge mw-badge-cancelled' : 'mw-badge mw-badge-completed'}>
                      {t.overdueTaskCount}
                    </span>
                  </td>
                  <td>{t.nextScheduledDate || '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </section>
  )
}
