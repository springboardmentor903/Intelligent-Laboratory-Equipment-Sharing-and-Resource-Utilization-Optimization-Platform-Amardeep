import { useCallback, useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import api from '../../api/axiosInstance'
import { useAuth } from '../../context/AuthContext'
import { hasAnyRole } from '../../access/roleAccess.js'
import UtilizationHeatmap from '../analytics/UtilizationHeatmap'
import '../../styles/MaintenanceWorkflow.css'

export default function ManagerDashboard() {
  const { user } = useAuth()
  const isLabManager = hasAnyRole(user?.roles || [], ['LAB_MANAGER'])
  const [searchParams, setSearchParams] = useSearchParams()
  const days = Number(searchParams.get('days') || 30)

  const [data, setData] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const res = await api.get('/api/dashboard/manager', { params: { days } })
      setData(res.data)
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to load manager dashboard.')
    } finally {
      setLoading(false)
    }
  }, [days])

  useEffect(() => {
    load()
  }, [load])

  return (
    <div className="mw-page">
      <div className="mw-filters">
        <div className="form-field">
          <label htmlFor="mgr-days">Reporting Period</label>
          <select
            id="mgr-days"
            value={days}
            onChange={(e) => setSearchParams({ days: e.target.value })}
          >
            <option value={7}>Last 7 days</option>
            <option value={30}>Last 30 days</option>
            <option value={90}>Last 90 days</option>
          </select>
        </div>
      </div>

      {loading ? (
        <p role="status">Loading manager dashboard…</p>
      ) : error ? (
        <div className="module-alert" role="alert">
          {error} <button type="button" className="mw-btn-sm" onClick={load}>Retry</button>
        </div>
      ) : data && (
        <>
          <div className="mw-cards">
            <div className="mw-stat-card">
              <div className="mw-stat-label">Utilization vs Target</div>
              <div className="mw-stat-value">{data.actualUtilizationPercent}% / {data.targetUtilizationPercent}%</div>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">Booking Adoption</div>
              <div className="mw-stat-value">{data.bookingAdoptionPercent}%</div>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">No-Show Rate</div>
              <div className="mw-stat-value">{data.noShowRatePercent}%</div>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">{isLabManager ? 'Pending Booking Approvals' : 'Dept Sharing Requests'}</div>
              <div className="mw-stat-value">
                {isLabManager ? (data.pendingBookingApprovals?.length ?? 0) : (data.departmentSharingRequests?.length ?? 0)}
              </div>
            </div>
          </div>

          {data.utilizationHeatmap && (
            <div className="booking-form-card">
              <h2 style={{ marginTop: 0 }}>Utilization Heatmap</h2>
              <UtilizationHeatmap data={data.utilizationHeatmap} />
            </div>
          )}

          <div className="booking-time-grid">
            <div className="booking-form-card">
              <h2 style={{ marginTop: 0 }}>High-Demand Equipment</h2>
              {data.highDemandEquipment?.length ? (
                <ul style={{ paddingLeft: '1.1rem' }}>
                  {data.highDemandEquipment.map((eq) => (
                    <li key={eq.equipmentId}>
                      <strong>{eq.name}</strong> <span className="mw-badge mw-badge-high">{eq.bookingRatePercent}%</span>
                      {' '}({eq.waitlistCount} waitlisted)
                    </li>
                  ))}
                </ul>
              ) : <p style={{ color: '#64748b' }}>No high-demand alerts in this period.</p>}
            </div>

            <div className="booking-form-card">
              <h2 style={{ marginTop: 0 }}>Maintenance &amp; Calibration Overview</h2>
              <div style={{ display: 'flex', gap: '0.4rem', flexWrap: 'wrap', marginBottom: '0.6rem' }}>
                {Object.entries(data.openWorkOrdersByStatus || {}).map(([st, cnt]) => (
                  <span key={st} className="mw-badge">{st}: {cnt}</span>
                ))}
                <span className="mw-badge mw-badge-in_progress">Due Schedules: {data.dueSoonOrOverdueSchedulesCount}</span>
              </div>
              <div style={{ display: 'flex', gap: '0.4rem', flexWrap: 'wrap', marginBottom: '0.6rem' }}>
                {Object.entries(data.calibrationCountsByState || {}).map(([st, cnt]) => (
                  <span key={st} className="mw-badge">Cal {st}: {cnt}</span>
                ))}
              </div>
              {data.equipmentUnderMaintenance?.length > 0 && (
                <ul style={{ paddingLeft: '1.1rem' }}>
                  {data.equipmentUnderMaintenance.map((m) => (
                    <li key={m.equipmentId}>
                      {m.name} — <Link to={`/maintenance/work-orders/${m.workOrderId}`}>{m.workOrderNumber}</Link>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </div>

          {isLabManager ? (
            <div className="booking-form-card">
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <h2 style={{ margin: 0 }}>Pending Booking Approvals</h2>
                <Link to="/bookings">Manage bookings</Link>
              </div>
              {data.pendingBookingApprovals?.length ? (
                <ul style={{ paddingLeft: '1.1rem', marginTop: '0.5rem' }}>
                  {data.pendingBookingApprovals.map((b) => (
                    <li key={b.bookingId}>
                      <Link to={`/bookings/${b.bookingId}`}><strong>{b.equipmentName}</strong></Link> — {b.requesterName}
                    </li>
                  ))}
                </ul>
              ) : <p style={{ color: '#64748b' }}>No pending booking approvals.</p>}
            </div>
          ) : (
            <div className="booking-form-card">
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <h2 style={{ margin: 0 }}>Department Sharing Requests (Read-Only)</h2>
                <Link to="/sharing/requests">View sharing requests</Link>
              </div>
              {data.departmentSharingRequests?.length ? (
                <ul style={{ paddingLeft: '1.1rem', marginTop: '0.5rem' }}>
                  {data.departmentSharingRequests.map((r) => (
                    <li key={r.requestId}>
                      <strong>{r.equipmentName}</strong> ({r.requesterName}) — {r.status}
                    </li>
                  ))}
                </ul>
              ) : <p style={{ color: '#64748b' }}>No department sharing requests.</p>}
            </div>
          )}
        </>
      )}
    </div>
  )
}
