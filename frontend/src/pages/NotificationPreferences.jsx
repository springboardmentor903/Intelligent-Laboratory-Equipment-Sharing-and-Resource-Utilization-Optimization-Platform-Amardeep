import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api from '../api/axiosInstance'
import '../styles/MaintenanceWorkflow.css'

const PUSH_TOKEN_KEY = 'labresource_push_token'

export default function NotificationPreferences() {
  const [prefs, setPrefs] = useState({
    inAppEnabled: true,
    emailEnabled: true,
    smsEnabled: false,
    pushEnabled: false,
    hasPhoneNumber: false,
    phoneNumber: '',
  })
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  useEffect(() => {
    setLoading(true)
    api.get('/api/notifications/preferences')
      .then((res) => {
        if (res.data) setPrefs(res.data)
      })
      .catch((err) => setError(err?.response?.data?.message || err?.message || 'Unable to load preferences.'))
      .finally(() => setLoading(false))
  }, [])

  async function handlePushToggle(checked) {
    setError('')
    setNotice('')
    if (!checked) {
      setPrefs((p) => ({ ...p, pushEnabled: false }))
      const existingToken = localStorage.getItem(PUSH_TOKEN_KEY)
      if (existingToken) {
        try {
          await api.delete('/api/notifications/devices', { params: { token: existingToken } })
        } catch {
          // Best-effort token removal
        }
        localStorage.removeItem(PUSH_TOKEN_KEY)
      }
      return
    }

    if (typeof window === 'undefined' || !('Notification' in window)) {
      setError('This browser does not support push notifications.')
      return
    }

    const permission = await window.Notification.requestPermission()
    if (permission !== 'granted') {
      setError('Browser notification permission was denied. Push notifications remain disabled.')
      setPrefs((p) => ({ ...p, pushEnabled: false }))
      return
    }

    const token = localStorage.getItem(PUSH_TOKEN_KEY) || `web-${crypto.randomUUID()}`
    try {
      await api.post('/api/notifications/devices', { token, platform: 'WEB' })
      localStorage.setItem(PUSH_TOKEN_KEY, token)
      setPrefs((p) => ({ ...p, pushEnabled: true }))
      setNotice('Browser push notifications enabled for this device.')
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to register device for push notifications.')
      setPrefs((p) => ({ ...p, pushEnabled: false }))
    }
  }

  async function handleSave(e) {
    e.preventDefault()
    setSaving(true)
    setError('')
    setNotice('')
    try {
      const res = await api.put('/api/notifications/preferences', {
        emailEnabled: prefs.emailEnabled,
        smsEnabled: prefs.smsEnabled,
        pushEnabled: prefs.pushEnabled,
      })
      setPrefs(res.data)
      setNotice('Notification preferences saved.')
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to save preferences.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">ALERTS &amp; UPDATES</p>
          <h1>Notification Preferences</h1>
        </div>
        <div className="mw-header-actions">
          <Link to="/notifications" className="secondary-button">Back to Notification Center</Link>
        </div>
      </div>

      {notice && <div className="mw-notice" role="status">{notice}</div>}
      {error && <div className="module-alert" role="alert">{error}</div>}

      {loading ? (
        <p role="status">Loading preferences…</p>
      ) : (
        <form className="booking-form-card" onSubmit={handleSave} style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
          <div style={{ padding: '0.75rem', background: '#f8fafc', borderRadius: '8px' }}>
            <label style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontWeight: 600 }}>
              <span>In-App Notifications (Always Enabled)</span>
              <input type="checkbox" checked disabled />
            </label>
            <small style={{ color: '#64748b' }}>
              In-app notifications are always created in your Notification Center regardless of external channel settings.
            </small>
          </div>

          <div style={{ padding: '0.75rem', border: '1px solid #e2e8f0', borderRadius: '8px' }}>
            <label style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontWeight: 600 }}>
              <span>Email Notifications</span>
              <input
                type="checkbox"
                checked={prefs.emailEnabled}
                onChange={(e) => setPrefs((p) => ({ ...p, emailEnabled: e.target.checked }))}
              />
            </label>
            <small style={{ color: '#64748b' }}>
              Receive email alerts with event details and direct links to the relevant booking, work order, or request.
            </small>
          </div>

          <div style={{ padding: '0.75rem', border: '1px solid #e2e8f0', borderRadius: '8px' }}>
            <label style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontWeight: 600 }}>
              <span>SMS Notifications</span>
              <input
                type="checkbox"
                checked={prefs.smsEnabled}
                disabled={!prefs.hasPhoneNumber}
                onChange={(e) => setPrefs((p) => ({ ...p, smsEnabled: e.target.checked }))}
              />
            </label>
            <small style={{ color: '#64748b' }}>
              {prefs.hasPhoneNumber
                ? `Receive text alerts on your registered phone number (${prefs.phoneNumber}).`
                : <>Register a phone number in your <Link to="/profile">Profile</Link> before enabling SMS notifications.</>}
            </small>
          </div>

          <div style={{ padding: '0.75rem', border: '1px solid #e2e8f0', borderRadius: '8px' }}>
            <label style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontWeight: 600 }}>
              <span>Browser Push Notifications</span>
              <input
                type="checkbox"
                checked={prefs.pushEnabled}
                onChange={(e) => handlePushToggle(e.target.checked)}
              />
            </label>
            <small style={{ color: '#64748b' }}>
              Receive instant browser push notifications on this device. Permission is requested when enabled.
            </small>
          </div>

          <div>
            <button type="submit" className="primary-button" disabled={saving}>
              {saving ? 'Saving…' : 'Save Preferences'}
            </button>
          </div>
        </form>
      )}
    </section>
  )
}
