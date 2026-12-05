import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer } from 'recharts'
import api from '../../api/axiosInstance'
import '../../styles/MaintenanceWorkflow.css'

export default function ResearcherDashboard() {
  const [data, setData] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const res = await api.get('/api/dashboard/researcher')
      setData(res.data)
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to load researcher dashboard.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  if (loading) return <p role="status">Loading researcher dashboard…</p>
  if (error) {
    return (
      <div className="module-alert" role="alert">
        {error}{' '}
        <button type="button" className="mw-btn-sm" onClick={load}>Retry</button>
      </div>
    )
  }
  if (!data) return null

  const usageChartData = Object.entries(data.usageSummary?.bookingsByStatus || {}).map(([status, count]) => ({
    status,
    count,
  }))

  return (
    <div className="mw-page">
      {data.waitlist?.offeredCount > 0 && (
        <div className="mw-notice" role="status" style={{ background: '#fffbeb', borderColor: '#fde68a', color: '#92400e' }}>
          <strong>Waitlist Offer Waiting!</strong> You have {data.waitlist.offeredCount} open waitlist offer(s).{' '}
          <Link to="/waitlist"><strong>Claim your slot now</strong></Link>
        </div>
      )}

      <div className="mw-cards">
        <div className="mw-stat-card">
          <div className="mw-stat-label">90d Hours Used</div>
          <div className="mw-stat-value">{data.usageSummary?.hoursUsed ?? 0} hr</div>
        </div>
        <div className="mw-stat-card">
          <div className="mw-stat-label">90d Usage Cost</div>
          <div className="mw-stat-value">${Number(data.usageSummary?.usageCost || 0).toFixed(2)}</div>
        </div>
        <div className="mw-stat-card">
          <div className="mw-stat-label">90d No-Shows</div>
          <div className="mw-stat-value">{data.usageSummary?.noShowCount ?? 0}</div>
        </div>
        <div className="mw-stat-card">
          <div className="mw-stat-label">Waitlist (Waiting / Offered)</div>
          <div className="mw-stat-value">{data.waitlist?.waitingCount ?? 0} / {data.waitlist?.offeredCount ?? 0}</div>
        </div>
      </div>

      <div className="booking-time-grid">
        <div className="booking-form-card">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <h2 style={{ margin: 0 }}>Upcoming Bookings</h2>
            <Link to="/bookings">All bookings</Link>
          </div>
          {data.upcomingBookings?.length ? (
            <ul style={{ paddingLeft: '1.1rem', marginTop: '0.6rem' }}>
              {data.upcomingBookings.map((b) => (
                <li key={b.bookingId} style={{ marginBottom: '0.4rem' }}>
                  <Link to={`/bookings/${b.bookingId}`}><strong>{b.equipmentName}</strong></Link> — {b.status} (
                  {b.startTime ? new Date(b.startTime).toLocaleString() : ''})
                </li>
              ))}
            </ul>
          ) : (
            <p style={{ color: '#64748b' }}>No upcoming bookings.</p>
          )}
        </div>

        <div className="booking-form-card">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <h2 style={{ margin: 0 }}>Equipment Availability</h2>
            <Link to="/equipment">Browse catalog</Link>
          </div>
          <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap', marginTop: '0.75rem' }}>
            {Object.entries(data.equipmentAvailabilityByStatus || {}).map(([st, cnt]) => (
              <span key={st} className="mw-badge">{st}: {cnt}</span>
            ))}
          </div>
          {usageChartData.length > 0 && (
            <div style={{ width: '100%', height: 180, marginTop: '0.75rem' }}>
              <ResponsiveContainer>
                <BarChart data={usageChartData}>
                  <XAxis dataKey="status" />
                  <YAxis allowDecimals={false} />
                  <Tooltip />
                  <Bar dataKey="count" fill="#2563eb" />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>
      </div>

      <div className="booking-form-card">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <h2 style={{ margin: 0 }}>Recommended Equipment</h2>
          <Link to="/equipment">View all equipment</Link>
        </div>
        {data.recommendedEquipment?.length ? (
          <div className="mw-cards" style={{ marginTop: '0.75rem' }}>
            {data.recommendedEquipment.map((eq) => (
              <div key={eq.equipmentId} className="mw-stat-card" style={{ display: 'flex', flexDirection: 'column', gap: '0.4rem' }}>
                <strong>{eq.name}</strong>
                <small>{eq.category || 'General'} • {eq.labLocation || 'Lab'}</small>
                <small style={{ color: '#475569' }}>{eq.reason}</small>
                <div style={{ marginTop: 'auto', paddingTop: '0.4rem' }}>
                  <Link to={`/bookings?equipmentId=${eq.equipmentId}`} className="mw-btn-sm mw-btn-primary">
                    Book
                  </Link>
                </div>
              </div>
            ))}
          </div>
        ) : (
          <p style={{ color: '#64748b' }}>No equipment recommendations available yet.</p>
        )}
      </div>

      <div className="booking-form-card">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <h2 style={{ margin: 0 }}>Latest Notifications ({data.unreadNotificationCount} unread)</h2>
          <Link to="/notifications">Notification Center</Link>
        </div>
        {data.latestNotifications?.length ? (
          <ul style={{ paddingLeft: '1.1rem', marginTop: '0.6rem' }}>
            {data.latestNotifications.map((n) => (
              <li key={n.id}>
                <strong>{n.title}</strong>: {n.message}
              </li>
            ))}
          </ul>
        ) : (
          <p style={{ color: '#64748b' }}>No recent notifications.</p>
        )}
      </div>
    </div>
  )
}
