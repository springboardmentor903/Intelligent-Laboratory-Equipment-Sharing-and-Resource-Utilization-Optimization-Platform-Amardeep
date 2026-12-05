import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import api from '../api/axiosInstance'
import { useAuth } from '../context/AuthContext'
import { getNotificationIcon, getNotificationRoute } from '../access/notificationNav.js'

export default function NotificationBell() {
  const { isAuthenticated, user } = useAuth()
  const navigate = useNavigate()
  const [unreadCount, setUnreadCount] = useState(0)
  const [latest, setLatest] = useState([])
  const [open, setOpen] = useState(false)
  const dropdownRef = useRef(null)

  const fetchUnreadCount = useCallback(async () => {
    if (!isAuthenticated || !user?.id) {
      setUnreadCount(0)
      return
    }
    try {
      const res = await api.get('/api/notifications/unread-count')
      setUnreadCount(Number(res.data?.unreadCount || 0))
    } catch {
      // Ignore transient polling failures
    }
  }, [isAuthenticated, user?.id])

  const fetchLatest = useCallback(async () => {
    if (!isAuthenticated || !user?.id) {
      setLatest([])
      return
    }
    try {
      const res = await api.get('/api/notifications', { params: { page: 0, size: 5 } })
      setLatest(Array.isArray(res.data?.content) ? res.data.content : [])
      if (res.data?.unreadCount != null) {
        setUnreadCount(Number(res.data.unreadCount))
      }
    } catch {
      setLatest([])
    }
  }, [isAuthenticated, user?.id])

  // Clear stale notifications on user/session change
  useEffect(() => {
    setUnreadCount(0)
    setLatest([])
    setOpen(false)
  }, [user?.id, isAuthenticated])

  // Initial fetch + 60-second polling fallback
  useEffect(() => {
    if (!isAuthenticated || !user?.id) return undefined
    fetchUnreadCount()
    const timer = setInterval(fetchUnreadCount, 60000)
    return () => clearInterval(timer)
  }, [isAuthenticated, user?.id, fetchUnreadCount])

  // Existing WebSocket connection for real-time unread count
  useEffect(() => {
    if (!isAuthenticated || !user?.id) return undefined
    const token = localStorage.getItem('token')
    if (!token) return undefined

    let ws
    try {
      const base = (api.defaults.baseURL || 'http://localhost:8080').replace(/^http/, 'ws')
      ws = new WebSocket(`${base}/ws/equipment?token=${encodeURIComponent(token)}`)
      ws.onmessage = (event) => {
        try {
          const msg = JSON.parse(event.data)
          if (msg?.type === 'NOTIFICATION_UNREAD_COUNT' && String(msg.userId) === String(user.id)) {
            setUnreadCount(Number(msg.unreadCount || 0))
          }
        } catch {
          // Ignore non-JSON frames
        }
      }
    } catch {
      // WebSocket optional; 60s polling fallback stays active
    }

    return () => {
      if (ws && ws.readyState < 2) {
        ws.close()
      }
    }
  }, [isAuthenticated, user?.id])

  useEffect(() => {
    function handleOutsideClick(e) {
      if (dropdownRef.current && !dropdownRef.current.contains(e.target)) {
        setOpen(false)
      }
    }
    document.addEventListener('mousedown', handleOutsideClick)
    return () => document.removeEventListener('mousedown', handleOutsideClick)
  }, [])

  if (!isAuthenticated) return null

  const badgeText = unreadCount > 99 ? '99+' : String(unreadCount)

  async function toggleDropdown() {
    const next = !open
    setOpen(next)
    if (next) {
      await fetchLatest()
    }
  }

  async function handleNotificationClick(n) {
    setOpen(false)
    if (!n.read) {
      try {
        await api.patch(`/api/notifications/${n.id}/read`)
        setUnreadCount((c) => Math.max(0, c - 1))
      } catch {
        // Non-blocking
      }
    }
    navigate(getNotificationRoute(n))
  }

  return (
    <div ref={dropdownRef} style={{ position: 'relative', display: 'inline-flex', alignItems: 'center' }}>
      <button
        type="button"
        className="theme-toggle"
        aria-label={`Notifications (${unreadCount} unread)`}
        onClick={toggleDropdown}
        style={{ position: 'relative' }}
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
          <path d="M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9" />
          <path d="M13.73 21a2 2 0 0 1-3.46 0" />
        </svg>
        {unreadCount > 0 && (
          <span
            style={{
              position: 'absolute',
              top: '-4px',
              right: '-4px',
              background: '#dc2626',
              color: '#fff',
              borderRadius: '999px',
              fontSize: '0.68rem',
              fontWeight: 700,
              padding: '0.05rem 0.35rem',
              lineHeight: 1.2,
            }}
          >
            {badgeText}
          </span>
        )}
      </button>

      {open && (
        <div
          style={{
            position: 'absolute',
            top: 'calc(100% + 8px)',
            right: 0,
            width: '340px',
            maxWidth: '90vw',
            background: '#ffffff',
            color: '#0f172a',
            border: '1px solid #e2e8f0',
            borderRadius: '10px',
            boxShadow: '0 10px 25px rgba(0,0,0,0.15)',
            zIndex: 1200,
            overflow: 'hidden',
          }}
        >
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '0.7rem 0.9rem', borderBottom: '1px solid #f1f5f9' }}>
            <strong>Notifications</strong>
            <Link to="/notifications/preferences" onClick={() => setOpen(false)} style={{ fontSize: '0.8rem' }}>
              Preferences
            </Link>
          </div>
          {latest.length === 0 ? (
            <div style={{ padding: '1rem', color: '#64748b', fontSize: '0.9rem' }}>No notifications yet.</div>
          ) : (
            <ul style={{ listStyle: 'none', margin: 0, padding: 0 }}>
              {latest.map((n) => (
                <li
                  key={n.id}
                  onClick={() => handleNotificationClick(n)}
                  style={{
                    padding: '0.65rem 0.9rem',
                    borderBottom: '1px solid #f1f5f9',
                    cursor: 'pointer',
                    background: n.important ? '#fef2f2' : (n.read ? '#ffffff' : '#eff6ff'),
                  }}
                >
                  <div style={{ display: 'flex', gap: '0.5rem', alignItems: 'flex-start' }}>
                    <span>{getNotificationIcon(n.type)}</span>
                    <div style={{ flex: 1 }}>
                      <div style={{ fontWeight: n.read ? 500 : 700, fontSize: '0.88rem' }}>{n.title}</div>
                      <div style={{ fontSize: '0.8rem', color: '#475569' }}>{n.message}</div>
                      <small style={{ color: '#94a3b8' }}>{n.createdAt ? new Date(n.createdAt).toLocaleString() : ''}</small>
                    </div>
                  </div>
                </li>
              ))}
            </ul>
          )}
          <div style={{ padding: '0.6rem 0.9rem', textAlign: 'center', background: '#f8fafc' }}>
            <Link to="/notifications" onClick={() => setOpen(false)} style={{ fontWeight: 600, fontSize: '0.85rem' }}>
              View All Notifications
            </Link>
          </div>
        </div>
      )}
    </div>
  )
}
