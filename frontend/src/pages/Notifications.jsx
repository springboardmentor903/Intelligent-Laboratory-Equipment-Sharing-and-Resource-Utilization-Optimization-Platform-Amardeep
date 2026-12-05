import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import api from '../api/axiosInstance'
import { getNotificationIcon, getNotificationRoute } from '../access/notificationNav.js'
import '../styles/MaintenanceWorkflow.css'

const NOTIFICATION_TYPES = [
  '',
  'BOOKING_CONFIRMED',
  'BOOKING_REJECTED',
  'BOOKING_CANCELLED',
  'BOOKING_CANCELLED_MAINTENANCE',
  'BOOKING_REMINDER',
  'WAITLIST_OFFER',
  'PREVENTIVE_WO_CREATED',
  'CALIBRATION_WO_CREATED',
  'CALIBRATION_EXPIRED',
  'IDLE_EQUIPMENT_ALERT',
  'SHARING_REQUEST_SUBMITTED',
  'SHARING_REQUEST_FORWARDED',
  'SHARING_REQUEST_APPROVED',
  'SHARING_REQUEST_REJECTED',
  'AGREEMENT_REVOKED',
  'GRANT_REVOKED',
]

export default function Notifications() {
  const navigate = useNavigate()
  const [items, setItems] = useState([])
  const [unreadOnly, setUnreadOnly] = useState(false)
  const [typeFilter, setTypeFilter] = useState('')
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(1)
  const [unreadCount, setUnreadCount] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const params = { page, size: 15 }
      if (unreadOnly) params.unreadOnly = true
      if (typeFilter) params.type = typeFilter
      const res = await api.get('/api/notifications', { params })
      setItems(Array.isArray(res.data?.content) ? res.data.content : [])
      setTotalPages(res.data?.totalPages || 1)
      setUnreadCount(Number(res.data?.unreadCount || 0))
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to load notifications.')
    } finally {
      setLoading(false)
    }
  }, [page, unreadOnly, typeFilter])

  useEffect(() => {
    load()
  }, [load])

  async function markAllAsRead() {
    setError('')
    try {
      await api.patch('/api/notifications/read-all')
      await load()
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to mark all as read.')
    }
  }

  async function handleClick(n) {
    if (!n.read) {
      try {
        await api.patch(`/api/notifications/${n.id}/read`)
      } catch {
        // Non-blocking
      }
    }
    navigate(getNotificationRoute(n))
  }

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">ALERTS &amp; UPDATES</p>
          <h1>Notification Center ({unreadCount} unread)</h1>
        </div>
        <div className="mw-header-actions">
          <button type="button" className="secondary-button" disabled={unreadCount === 0} onClick={markAllAsRead}>
            Mark All as Read
          </button>
          <Link to="/notifications/preferences" className="primary-button">
            Preferences
          </Link>
        </div>
      </div>

      {error && <div className="module-alert" role="alert">{error}</div>}

      <div className="mw-filters">
        <div className="form-field">
          <label htmlFor="nc-type">Notification Type</label>
          <select id="nc-type" value={typeFilter} onChange={(e) => { setTypeFilter(e.target.value); setPage(0) }}>
            {NOTIFICATION_TYPES.map((t) => (
              <option key={t || 'all'} value={t}>{t ? t.replaceAll('_', ' ') : 'All types'}</option>
            ))}
          </select>
        </div>
        <div className="form-field">
          <label>
            <input
              type="checkbox"
              checked={unreadOnly}
              onChange={(e) => { setUnreadOnly(e.target.checked); setPage(0) }}
            />{' '}
            Unread only
          </label>
        </div>
      </div>

      {loading ? (
        <p role="status">Loading notifications…</p>
      ) : items.length === 0 ? (
        <div className="booking-form-card">No notifications match the selected filters.</div>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '0.65rem' }}>
          {items.map((n) => (
            <div
              key={n.id}
              onClick={() => handleClick(n)}
              role="button"
              tabIndex={0}
              onKeyDown={(e) => { if (e.key === 'Enter') handleClick(n) }}
              style={{
                padding: '0.9rem 1rem',
                borderRadius: '10px',
                cursor: 'pointer',
                border: n.important ? '1px solid #fca5a5' : '1px solid #e2e8f0',
                background: n.important ? '#fef2f2' : (n.read ? '#ffffff' : '#eff6ff'),
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'flex-start',
                gap: '1rem',
              }}
            >
              <div style={{ display: 'flex', gap: '0.75rem', alignItems: 'flex-start' }}>
                <span style={{ fontSize: '1.25rem' }}>{getNotificationIcon(n.type)}</span>
                <div>
                  <div style={{ fontWeight: n.read ? 500 : 700 }}>{n.title}</div>
                  <div style={{ color: '#334155', marginTop: '0.2rem' }}>{n.message}</div>
                  <small style={{ color: '#64748b' }}>
                    {n.createdAt ? new Date(n.createdAt).toLocaleString() : ''} • {n.type}
                  </small>
                </div>
              </div>
              <div>
                <span className={n.read ? 'mw-badge' : 'mw-badge mw-badge-assigned'}>
                  {n.read ? 'Read' : 'Unread'}
                </span>
              </div>
            </div>
          ))}
        </div>
      )}

      <div className="mw-pagination">
        <button type="button" className="secondary-button" disabled={page === 0} onClick={() => setPage((p) => Math.max(0, p - 1))}>
          Previous
        </button>
        <span>Page {page + 1} of {totalPages}</span>
        <button type="button" className="secondary-button" disabled={page + 1 >= totalPages} onClick={() => setPage((p) => p + 1)}>
          Next
        </button>
      </div>
    </section>
  )
}
