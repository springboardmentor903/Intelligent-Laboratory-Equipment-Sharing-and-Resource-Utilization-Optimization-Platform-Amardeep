import { useCallback, useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import BookingsTabs from '../components/BookingsTabs'
import api from '../api/axiosInstance'
import { useAuth } from '../context/AuthContext'
import { BOOKING_REFRESH_EVENT } from '../access/bookingWorkflow.js'

const PAGE_SIZE = 10

const STATUS_OPTIONS = [
  { value: 'ALL', label: 'All Statuses' },
  { value: 'OFFERED', label: 'Offered (Action Required)' },
  { value: 'WAITING', label: 'In Queue' },
  { value: 'ACCEPTED', label: 'Accepted / Booked' },
  { value: 'DECLINED', label: 'Declined' },
  { value: 'EXPIRED', label: 'Expired' },
  { value: 'CANCELLED', label: 'Cancelled' },
]

export default function MyWaitlist() {
  const { user } = useAuth()
  const [searchParams, setSearchParams] = useSearchParams()

  const statusFilter = searchParams.get('status') || 'ALL'
  const page = Math.max(0, parseInt(searchParams.get('page') || '0', 10))

  const [entries, setEntries] = useState([])
  const [equipmentList, setEquipmentList] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const [processingId, setProcessingId] = useState(null)

  // Accept / Claim offer modal
  const [claimingEntry, setClaimingEntry] = useState(null)
  const [claimPurpose, setClaimPurpose] = useState('')
  const [createdBooking, setCreatedBooking] = useState(null)

  // Direct join waitlist toggle / form
  const [showJoinForm, setShowJoinForm] = useState(false)
  const [joinForm, setJoinForm] = useState({
    equipmentId: '',
    startTime: '',
    endTime: '',
    notes: '',
  })
  const [submittingJoin, setSubmittingJoin] = useState(false)

  // Countdown tick
  const [, setTick] = useState(0)

  const loadEquipment = useCallback(async () => {
    try {
      const resp = await api.get('/api/equipment')
      if (Array.isArray(resp.data)) setEquipmentList(resp.data)
    } catch (_) {}
  }, [])

  const loadWaitlist = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const resp = await api.get('/api/waitlist/my')
      const data = Array.isArray(resp.data) ? resp.data : []
      setEntries(data)
    } catch (err) {
      setError(err.response?.data?.message || 'Unable to load waitlist entries. Please retry.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    loadEquipment()
    loadWaitlist()
  }, [loadEquipment, loadWaitlist])

  // Refresh every 60s & on tab visibility change
  useEffect(() => {
    const timer = setInterval(() => {
      loadWaitlist()
    }, 60000)

    const handleVisibility = () => {
      if (document.visibilityState === 'visible') {
        loadWaitlist()
      }
    }
    document.addEventListener('visibilitychange', handleVisibility)

    // Secondary 1-sec tick for smooth countdown display
    const ticker = setInterval(() => setTick((t) => t + 1), 1000)

    return () => {
      clearInterval(timer)
      clearInterval(ticker)
      document.removeEventListener('visibilitychange', handleVisibility)
    }
  }, [loadWaitlist])

  const getEquipmentName = (equipmentId) => {
    const item = equipmentList.find((e) => String(e.id) === String(equipmentId))
    return item ? `${item.name} (${item.assetTag || 'ID: ' + item.id})` : `Equipment #${equipmentId}`
  }

  const formatDate = (val) => {
    if (!val) return '—'
    const d = new Date(val)
    return Number.isNaN(d.getTime()) ? val : d.toLocaleString()
  }

  const getRemainingSeconds = (w) => {
    if (w.status !== 'OFFERED') return 0
    const expiry = w.expiresAt
      ? new Date(w.expiresAt).getTime()
      : w.notifiedAt
      ? new Date(w.notifiedAt).getTime() + 60 * 60 * 1000
      : null
    if (!expiry) return 0
    const diff = Math.floor((expiry - Date.now()) / 1000)
    return Math.max(0, diff)
  }

  const handleFilterChange = (newStatus) => {
    const params = new URLSearchParams(searchParams)
    if (newStatus && newStatus !== 'ALL') {
      params.set('status', newStatus)
    } else {
      params.delete('status')
    }
    params.set('page', '0')
    setSearchParams(params)
  }

  const handlePageChange = (newPage) => {
    const params = new URLSearchParams(searchParams)
    params.set('page', String(newPage))
    setSearchParams(params)
  }

  const handleOpenClaimModal = (entry) => {
    setClaimingEntry(entry)
    setClaimPurpose(entry.notes ? `Waitlist Claim: ${entry.notes}` : '')
    setError('')
    setSuccess('')
    setCreatedBooking(null)
  }

  const handleConfirmClaim = async () => {
    if (!claimingEntry) return
    const purpose = claimPurpose.trim()
    if (!purpose) {
      setError('Booking purpose is required to claim the waitlist offer.')
      return
    }
    if (purpose.length > 500) {
      setError('Booking purpose must not exceed 500 characters.')
      return
    }

    setProcessingId(claimingEntry.id)
    setError('')
    setSuccess('')
    try {
      const resp = await api.post(`/api/waitlist/${claimingEntry.id}/accept`, { purpose })
      setCreatedBooking(resp.data)
      setSuccess(`Waitlist offer accepted! Booking #${resp.data.id} has been created (${resp.data.status || 'CONFIRMED'}).`)
      setClaimingEntry(null)
      setClaimPurpose('')
      await loadWaitlist()
      window.dispatchEvent(new Event(BOOKING_REFRESH_EVENT))
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to accept waitlist offer.')
    } finally {
      setProcessingId(null)
    }
  }

  const handleDecline = async (entry) => {
    if (!window.confirm(`Are you sure you want to decline this offer for ${getEquipmentName(entry.equipmentId)}? This will offer the slot to the next researcher in line.`)) {
      return
    }
    setProcessingId(entry.id)
    setError('')
    setSuccess('')
    try {
      await api.post(`/api/waitlist/${entry.id}/decline`)
      setSuccess('Waitlist offer declined. Time slot released to the next eligible user.')
      await loadWaitlist()
      window.dispatchEvent(new Event(BOOKING_REFRESH_EVENT))
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to decline waitlist offer.')
    } finally {
      setProcessingId(null)
    }
  }

  const handleCancel = async (entry) => {
    if (!window.confirm(`Are you sure you want to leave the waitlist for ${getEquipmentName(entry.equipmentId)}?`)) {
      return
    }
    setProcessingId(entry.id)
    setError('')
    setSuccess('')
    try {
      await api.post(`/api/waitlist/${entry.id}/cancel`)
      setSuccess('You have left the waitlist.')
      await loadWaitlist()
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to leave waitlist.')
    } finally {
      setProcessingId(null)
    }
  }

  const handleJoinSubmit = async (e) => {
    e.preventDefault()
    if (!joinForm.equipmentId || !joinForm.startTime || !joinForm.endTime) {
      setError('Please select equipment, start time, and end time.')
      return
    }
    setSubmittingJoin(true)
    setError('')
    setSuccess('')
    try {
      const resp = await api.post('/api/waitlist', {
        equipmentId: Number(joinForm.equipmentId),
        requestedStartTime: joinForm.startTime,
        requestedEndTime: joinForm.endTime,
        notes: joinForm.notes || undefined,
      })
      const queuePos = resp.data?.priority ? `#${resp.data.priority}` : 'in queue'
      setSuccess(`Successfully joined waitlist! You are ${queuePos}.`)
      setShowJoinForm(false)
      setJoinForm({ equipmentId: '', startTime: '', endTime: '', notes: '' })
      await loadWaitlist()
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to join waitlist.')
    } finally {
      setSubmittingJoin(false)
    }
  }

  // Active offered entries for top offer banner
  const offeredEntries = entries.filter((e) => e.status === 'OFFERED')

  // Filtered & paginated entries
  const filteredEntries = entries.filter((e) => {
    if (statusFilter === 'ALL') return true
    return String(e.status || '').toUpperCase() === statusFilter
  })

  const totalPages = Math.ceil(filteredEntries.length / PAGE_SIZE)
  const paginatedEntries = filteredEntries.slice(page * PAGE_SIZE, (page + 1) * PAGE_SIZE)

  const renderStatusBadge = (w) => {
    const s = String(w.status || '').toUpperCase()
    if (s === 'OFFERED') {
      const secs = getRemainingSeconds(w)
      return (
        <span style={{ background: '#10b981', color: '#fff', padding: '4px 8px', borderRadius: '4px', fontSize: '11px', fontWeight: 700 }}>
          🎉 OFFERED {secs > 0 ? `(${Math.floor(secs / 60)}m ${secs % 60}s)` : '(Expired)'}
        </span>
      )
    }
    if (s === 'WAITING') {
      return (
        <span style={{ background: '#3b82f6', color: '#fff', padding: '4px 8px', borderRadius: '4px', fontSize: '11px', fontWeight: 700 }}>
          ⏳ In Queue (#{w.priority || 1})
        </span>
      )
    }
    if (s === 'ACCEPTED' || s === 'CONVERTED') {
      return (
        <span style={{ background: '#059669', color: '#fff', padding: '4px 8px', borderRadius: '4px', fontSize: '11px', fontWeight: 700 }}>
          ✓ Accepted
        </span>
      )
    }
    if (s === 'DECLINED') {
      return (
        <span style={{ background: '#6b7280', color: '#fff', padding: '4px 8px', borderRadius: '4px', fontSize: '11px', fontWeight: 700 }}>
          ✕ Declined
        </span>
      )
    }
    if (s === 'EXPIRED') {
      return (
        <span style={{ background: '#ef4444', color: '#fff', padding: '4px 8px', borderRadius: '4px', fontSize: '11px', fontWeight: 700 }}>
          ⌛ Expired
        </span>
      )
    }
    if (s === 'CANCELLED') {
      return (
        <span style={{ background: '#9ca3af', color: '#fff', padding: '4px 8px', borderRadius: '4px', fontSize: '11px', fontWeight: 700 }}>
          Cancelled
        </span>
      )
    }
    return <span className="badge">{s}</span>
  }

  return (
    <div className="page-container waitlist-page" style={{ maxWidth: '1200px', margin: '0 auto', padding: '24px' }}>
      <BookingsTabs />
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '20px', flexWrap: 'wrap', gap: '12px', marginTop: '12px' }}>
        <div>
          <h1 style={{ margin: 0, fontSize: '24px', fontWeight: 800 }}>📋 My Waitlist</h1>
          <p className="muted-text" style={{ margin: '4px 0 0 0', fontSize: '14px' }}>
            Track queue positions and claim reservations held for you when occupied slots become available.
          </p>
        </div>
        <div style={{ display: 'flex', gap: '8px' }}>
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => setShowJoinForm(!showJoinForm)}
            style={{ fontSize: '13px' }}
          >
            {showJoinForm ? '✕ Close Form' : '+ Join Waitlist'}
          </button>
          <button
            type="button"
            className="btn btn-secondary"
            onClick={loadWaitlist}
            disabled={loading}
            style={{ fontSize: '13px' }}
          >
            {loading ? 'Refreshing…' : '↻ Refresh'}
          </button>
        </div>
      </div>

      {error && (
        <div className="alert alert-error" style={{ marginBottom: '16px', padding: '12px', borderRadius: '6px', background: '#fee2e2', color: '#991b1b', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <span>{error}</span>
          <button type="button" onClick={loadWaitlist} style={{ background: 'transparent', border: '1px solid #991b1b', color: '#991b1b', padding: '4px 8px', borderRadius: '4px', cursor: 'pointer' }}>
            Retry
          </button>
        </div>
      )}

      {success && (
        <div className="alert alert-success" style={{ marginBottom: '16px', padding: '12px', borderRadius: '6px', background: '#d1fae5', color: '#065f46' }}>
          {success}
          {createdBooking && (
            <div style={{ marginTop: '6px' }}>
              <Link to={`/bookings/${createdBooking.id}`} style={{ fontWeight: 700, color: '#065f46', textDecoration: 'underline' }}>
                View Booking #{createdBooking.id} →
              </Link>
            </div>
          )}
        </div>
      )}

      {/* Top Offer Cards */}
      {offeredEntries.length > 0 && (
        <div style={{ marginBottom: '24px' }}>
          <h2 style={{ fontSize: '16px', fontWeight: 700, color: '#065f46', marginBottom: '10px' }}>
            ⚡ Active Offers Requiring Your Decision ({offeredEntries.length})
          </h2>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: '14px' }}>
            {offeredEntries.map((offer) => {
              const secs = getRemainingSeconds(offer)
              const mins = Math.floor(secs / 60)
              const remainingSecs = secs % 60
              return (
                <div
                  key={offer.id}
                  style={{
                    padding: '16px',
                    borderRadius: '8px',
                    border: '2px solid #10b981',
                    background: '#ecfdf5',
                    display: 'flex',
                    flexDirection: 'column',
                    justifyContent: 'space-between',
                  }}
                >
                  <div>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
                      <span style={{ fontWeight: 800, fontSize: '15px', color: '#065f46' }}>
                        {getEquipmentName(offer.equipmentId)}
                      </span>
                      <span style={{ background: '#10b981', color: '#fff', padding: '2px 8px', borderRadius: '4px', fontSize: '11px', fontWeight: 700 }}>
                        OFFER HELD
                      </span>
                    </div>
                    <div style={{ fontSize: '13px', color: '#1e293b', marginBottom: '4px' }}>
                      <strong>Slot:</strong> {formatDate(offer.requestedStartTime)} – {formatDate(offer.requestedEndTime)}
                    </div>
                    <div style={{ fontSize: '12px', color: secs > 0 ? '#047857' : '#ef4444', fontWeight: 700, marginBottom: '12px' }}>
                      ⏱️ {secs > 0 ? `Offer Expires In: ${mins}m ${remainingSecs}s` : '⚠️ Offer has expired'}
                    </div>
                  </div>
                  <div style={{ display: 'flex', gap: '8px' }}>
                    <button
                      type="button"
                      className="btn btn-primary"
                      style={{ flex: 1, background: '#10b981', borderColor: '#10b981', color: '#fff', fontSize: '13px', fontWeight: 700 }}
                      disabled={processingId === offer.id || secs <= 0}
                      onClick={() => handleOpenClaimModal(offer)}
                    >
                      {processingId === offer.id ? 'Processing…' : '✓ Accept Offer'}
                    </button>
                    <button
                      type="button"
                      className="btn btn-secondary"
                      style={{ fontSize: '13px', color: '#ef4444' }}
                      disabled={processingId === offer.id}
                      onClick={() => handleDecline(offer)}
                    >
                      Decline
                    </button>
                  </div>
                </div>
              )
            })}
          </div>
        </div>
      )}

      {/* Accept Offer Modal */}
      {claimingEntry && (
        <div style={{ marginBottom: '20px', padding: '20px', borderRadius: '8px', border: '2px solid #10b981', background: 'var(--surface, #ffffff)', boxShadow: '0 4px 12px rgba(0,0,0,0.08)' }}>
          <h3 style={{ margin: '0 0 10px 0', fontSize: '18px', color: '#065f46' }}>
            Accept Reservation Offer: {getEquipmentName(claimingEntry.equipmentId)}
          </h3>
          <p style={{ margin: '0 0 14px 0', fontSize: '13px', color: 'var(--text-muted)' }}>
            Requested window: <strong>{formatDate(claimingEntry.requestedStartTime)}</strong> to <strong>{formatDate(claimingEntry.requestedEndTime)}</strong>.
            Please specify your booking purpose (mandatory, up to 500 characters):
          </p>
          <div style={{ marginBottom: '14px' }}>
            <textarea
              className="input-field"
              value={claimPurpose}
              maxLength={500}
              onChange={(e) => setClaimPurpose(e.target.value)}
              placeholder="e.g. Completing HPLC analysis for research cohort sample #4"
              style={{ width: '100%', minHeight: '80px', padding: '8px' }}
              required
            />
            <div style={{ textAlign: 'right', fontSize: '11px', color: 'var(--text-muted)' }}>
              {claimPurpose.length}/500
            </div>
          </div>
          <div style={{ display: 'flex', gap: '10px' }}>
            <button
              type="button"
              className="btn btn-primary"
              style={{ background: '#10b981', borderColor: '#10b981', color: '#fff', padding: '8px 20px', fontSize: '13px', fontWeight: 700 }}
              disabled={processingId != null || !claimPurpose.trim()}
              onClick={handleConfirmClaim}
            >
              {processingId ? 'Creating Booking…' : '✓ Confirm & Create Booking'}
            </button>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => setClaimingEntry(null)}
              disabled={processingId != null}
              style={{ fontSize: '13px' }}
            >
              Cancel
            </button>
          </div>
        </div>
      )}

      {/* Manual Join Form */}
      {showJoinForm && (
        <form onSubmit={handleJoinSubmit} style={{ marginBottom: '20px', padding: '20px', borderRadius: '8px', border: '1px solid var(--border)', background: 'var(--surface-secondary, #f8fafc)' }}>
          <h3 style={{ margin: '0 0 14px 0', fontSize: '16px' }}>Join Equipment Waitlist</h3>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '12px', marginBottom: '12px' }}>
            <div>
              <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, marginBottom: '4px' }}>Equipment</label>
              <select
                className="input-field"
                value={joinForm.equipmentId}
                onChange={(e) => setJoinForm({ ...joinForm, equipmentId: e.target.value })}
                required
                style={{ width: '100%' }}
              >
                <option value="">Select equipment…</option>
                {equipmentList.map((eq) => (
                  <option key={eq.id} value={eq.id}>
                    {eq.name} ({eq.assetTag || 'ID: ' + eq.id})
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, marginBottom: '4px' }}>Desired Start Time</label>
              <input
                type="datetime-local"
                className="input-field"
                value={joinForm.startTime}
                onChange={(e) => setJoinForm({ ...joinForm, startTime: e.target.value })}
                required
                style={{ width: '100%' }}
              />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, marginBottom: '4px' }}>Desired End Time</label>
              <input
                type="datetime-local"
                className="input-field"
                value={joinForm.endTime}
                onChange={(e) => setJoinForm({ ...joinForm, endTime: e.target.value })}
                required
                style={{ width: '100%' }}
              />
            </div>
          </div>
          <div style={{ marginBottom: '12px' }}>
            <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, marginBottom: '4px' }}>Notes / Context</label>
            <input
              type="text"
              className="input-field"
              value={joinForm.notes}
              onChange={(e) => setJoinForm({ ...joinForm, notes: e.target.value })}
              placeholder="e.g. Urgent thesis project deadline"
              style={{ width: '100%' }}
            />
          </div>
          <button type="submit" className="btn btn-primary" disabled={submittingJoin} style={{ padding: '8px 20px', fontSize: '13px' }}>
            {submittingJoin ? 'Submitting…' : 'Submit Waitlist Request'}
          </button>
        </form>
      )}

      {/* Filter Bar */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '14px', flexWrap: 'wrap', gap: '10px' }}>
        <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
          <span style={{ fontSize: '13px', fontWeight: 600 }}>Filter by Status:</span>
          <select
            className="input-field"
            value={statusFilter}
            onChange={(e) => handleFilterChange(e.target.value)}
            style={{ fontSize: '13px', padding: '4px 8px' }}
          >
            {STATUS_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
        </div>
        <div style={{ fontSize: '13px', color: 'var(--text-muted)' }}>
          Showing {filteredEntries.length} entries
        </div>
      </div>

      {/* Table */}
      {loading ? (
        <p className="muted-text">Loading waitlist entries…</p>
      ) : paginatedEntries.length === 0 ? (
        <div style={{ textAlign: 'center', padding: '40px', border: '1px dashed var(--border)', borderRadius: '8px' }}>
          <div style={{ fontSize: '32px', marginBottom: '8px' }}>📋</div>
          <div style={{ fontWeight: 700 }}>No waitlist entries found.</div>
          <div style={{ fontSize: '13px', color: 'var(--text-muted)', marginTop: '4px' }}>
            When bookable slots are unavailable, you can join the queue to be offered the slot when freed.
          </div>
        </div>
      ) : (
        <div className="table-responsive">
          <table className="booking-table" style={{ width: '100%', borderCollapse: 'collapse' }}>
            <thead>
              <tr style={{ borderBottom: '2px solid var(--border)', textAlign: 'left' }}>
                <th style={{ padding: '10px 12px' }}>Queue Pos</th>
                <th style={{ padding: '10px 12px' }}>Equipment</th>
                <th style={{ padding: '10px 12px' }}>Requested Window</th>
                <th style={{ padding: '10px 12px' }}>Status</th>
                <th style={{ padding: '10px 12px' }}>Notes</th>
                <th style={{ padding: '10px 12px' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {paginatedEntries.map((w) => (
                <tr key={w.id} style={{ borderBottom: '1px solid var(--border)', background: w.status === 'OFFERED' ? 'rgba(16, 185, 129, 0.06)' : 'transparent' }}>
                  <td style={{ padding: '10px 12px', fontWeight: 700 }}>#{w.priority || 1}</td>
                  <td style={{ padding: '10px 12px' }}>{getEquipmentName(w.equipmentId)}</td>
                  <td style={{ padding: '10px 12px', fontSize: '13px' }}>
                    <div>From: {formatDate(w.requestedStartTime)}</div>
                    <div>To: {formatDate(w.requestedEndTime)}</div>
                  </td>
                  <td style={{ padding: '10px 12px' }}>{renderStatusBadge(w)}</td>
                  <td style={{ padding: '10px 12px', fontSize: '13px', maxWidth: '180px' }}>{w.notes || '—'}</td>
                  <td style={{ padding: '10px 12px' }}>
                    <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
                      {w.status === 'OFFERED' && (
                        <>
                          <button
                            type="button"
                            className="btn btn-primary"
                            style={{ padding: '4px 10px', fontSize: '12px', background: '#10b981', borderColor: '#10b981', color: '#fff' }}
                            disabled={processingId === w.id}
                            onClick={() => handleOpenClaimModal(w)}
                          >
                            Accept
                          </button>
                          <button
                            type="button"
                            className="btn btn-secondary"
                            style={{ padding: '4px 8px', fontSize: '12px', color: '#ef4444' }}
                            disabled={processingId === w.id}
                            onClick={() => handleDecline(w)}
                          >
                            Decline
                          </button>
                        </>
                      )}
                      {['WAITING', 'OFFERED'].includes(w.status) && (
                        <button
                          type="button"
                          className="btn btn-secondary"
                          style={{ padding: '4px 8px', fontSize: '12px' }}
                          disabled={processingId === w.id}
                          onClick={() => handleCancel(w)}
                        >
                          Leave
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* Pagination */}
      {totalPages > 1 && (
        <div style={{ display: 'flex', justifyContent: 'center', gap: '8px', marginTop: '16px' }}>
          <button
            type="button"
            className="btn btn-secondary"
            disabled={page <= 0}
            onClick={() => handlePageChange(page - 1)}
            style={{ padding: '6px 12px', fontSize: '12px' }}
          >
            ← Previous
          </button>
          <span style={{ display: 'flex', alignItems: 'center', fontSize: '13px' }}>
            Page {page + 1} of {totalPages}
          </span>
          <button
            type="button"
            className="btn btn-secondary"
            disabled={page >= totalPages - 1}
            onClick={() => handlePageChange(page + 1)}
            style={{ padding: '6px 12px', fontSize: '12px' }}
          >
            Next →
          </button>
        </div>
      )}
    </div>
  )
}

