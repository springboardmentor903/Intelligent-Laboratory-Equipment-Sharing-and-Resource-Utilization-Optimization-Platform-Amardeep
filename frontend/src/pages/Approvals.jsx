import { useCallback, useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import BookingsTabs from '../components/BookingsTabs'
import api from '../api/axiosInstance'
import { useAuth } from '../context/AuthContext'
import { BOOKING_REFRESH_EVENT } from '../access/bookingWorkflow.js'

const PAGE_SIZE = 10

export default function Approvals() {
  const { user } = useAuth()
  const [searchParams, setSearchParams] = useSearchParams()

  const [bookings, setBookings] = useState([])
  const [equipmentList, setEquipmentList] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const [processingId, setProcessingId] = useState(null)

  // Filters from URL
  const selectedEquipment = searchParams.get('equipmentId') || ''
  const startDate = searchParams.get('startDate') || ''
  const endDate = searchParams.get('endDate') || ''
  const page = Math.max(0, parseInt(searchParams.get('page') || '0', 10))

  // Reject modal state
  const [rejectingBooking, setRejectingBooking] = useState(null)
  const [rejectReason, setRejectReason] = useState('')
  const [rejectEntireSeries, setRejectEntireSeries] = useState(false)

  // Series approve modal state
  const [approvingSeriesBooking, setApprovingSeriesBooking] = useState(null)

  const loadEquipment = useCallback(async () => {
    try {
      const resp = await api.get('/api/equipment')
      if (Array.isArray(resp.data)) setEquipmentList(resp.data)
    } catch (_) {}
  }, [])

  const loadPendingBookings = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const params = {}
      if (selectedEquipment) params.equipmentId = selectedEquipment
      if (startDate) params.startDate = startDate
      if (endDate) params.endDate = endDate

      const resp = await api.get('/api/bookings/pending-approval', { params })
      setBookings(Array.isArray(resp.data) ? resp.data : [])
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load bookings pending approval.')
    } finally {
      setLoading(false)
    }
  }, [selectedEquipment, startDate, endDate])

  useEffect(() => {
    loadEquipment()
    loadPendingBookings()
  }, [loadEquipment, loadPendingBookings])

  const handleFilterChange = (updates) => {
    const params = new URLSearchParams(searchParams)
    for (const [key, val] of Object.entries(updates)) {
      if (val) {
        params.set(key, val)
      } else {
        params.delete(key)
      }
    }
    params.set('page', '0')
    setSearchParams(params)
  }

  const handlePageChange = (newPage) => {
    const params = new URLSearchParams(searchParams)
    params.set('page', String(newPage))
    setSearchParams(params)
  }

  const formatDate = (val) => {
    if (!val) return '—'
    const d = new Date(val)
    return Number.isNaN(d.getTime()) ? val : d.toLocaleString()
  }

  const handleApproveSingle = async (booking) => {
    if (!window.confirm(`Are you sure you want to approve Booking #${booking.id} for ${booking.equipmentName}?`)) {
      return
    }
    setProcessingId(booking.id)
    setError('')
    setSuccess('')
    try {
      await api.post(`/api/bookings/${booking.id}/approve`)
      setSuccess(`Booking #${booking.id} has been approved.`)
      await loadPendingBookings()
      window.dispatchEvent(new Event(BOOKING_REFRESH_EVENT))
    } catch (err) {
      setError(err.response?.data?.message || `Failed to approve booking #${booking.id}.`)
    } finally {
      setProcessingId(null)
    }
  }

  const handleApproveSeries = async (booking) => {
    if (!window.confirm(`Are you sure you want to approve the entire recurring series for Booking #${booking.id}?`)) {
      return
    }
    setProcessingId(booking.id)
    setError('')
    setSuccess('')
    try {
      const resp = await api.post(`/api/bookings/series/${booking.id}/approve`)
      setSuccess(resp.data?.message || 'Recurring booking series approved successfully.')
      setApprovingSeriesBooking(null)
      await loadPendingBookings()
      window.dispatchEvent(new Event(BOOKING_REFRESH_EVENT))
    } catch (err) {
      setError(err.response?.data?.message || `Failed to approve series for booking #${booking.id}.`)
    } finally {
      setProcessingId(null)
    }
  }

  const handleOpenRejectModal = (booking) => {
    setRejectingBooking(booking)
    setRejectReason('')
    setRejectEntireSeries(Boolean(booking.recurrenceId))
    setError('')
    setSuccess('')
  }

  const handleConfirmReject = async () => {
    if (!rejectingBooking) return
    const reason = rejectReason.trim()
    if (!reason) {
      setError('Rejection reason is mandatory.')
      return
    }
    if (reason.length > 500) {
      setError('Rejection reason must not exceed 500 characters.')
      return
    }

    const bookingId = rejectingBooking.id
    setProcessingId(bookingId)
    setError('')
    setSuccess('')
    try {
      if (rejectEntireSeries && rejectingBooking.recurrenceId) {
        const resp = await api.post(`/api/bookings/series/${bookingId}/reject`, { reason })
        setSuccess(resp.data?.message || 'Entire recurring series rejected.')
      } else {
        await api.post(`/api/bookings/${bookingId}/reject`, { reason })
        setSuccess(`Booking #${bookingId} rejected.`)
      }
      setRejectingBooking(null)
      setRejectReason('')
      await loadPendingBookings()
      window.dispatchEvent(new Event(BOOKING_REFRESH_EVENT))
    } catch (err) {
      setError(err.response?.data?.message || `Failed to reject booking #${bookingId}.`)
    } finally {
      setProcessingId(null)
    }
  }

  const filteredBookings = bookings
  const totalPages = Math.ceil(filteredBookings.length / PAGE_SIZE)
  const paginatedBookings = filteredBookings.slice(page * PAGE_SIZE, (page + 1) * PAGE_SIZE)

  return (
    <div className="page-container approvals-page" style={{ maxWidth: '1200px', margin: '0 auto', padding: '24px' }}>
      <BookingsTabs />
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '20px', flexWrap: 'wrap', gap: '12px', marginTop: '12px' }}>
        <div>
          <h1 style={{ margin: 0, fontSize: '24px', fontWeight: 800 }}>⏳ Manager Approvals</h1>
          <p className="muted-text" style={{ margin: '4px 0 0 0', fontSize: '14px' }}>
            Review, approve, or reject booking requests for equipment in your institution.
          </p>
        </div>
        <button
          type="button"
          className="btn btn-secondary"
          onClick={loadPendingBookings}
          disabled={loading}
          style={{ fontSize: '13px' }}
        >
          {loading ? 'Refreshing…' : '↻ Refresh Queue'}
        </button>
      </div>

      {error && (
        <div className="alert alert-error" style={{ marginBottom: '16px', padding: '12px', borderRadius: '6px', background: '#fee2e2', color: '#991b1b', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <span>{error}</span>
          <button type="button" onClick={loadPendingBookings} style={{ background: 'transparent', border: '1px solid #991b1b', color: '#991b1b', padding: '4px 8px', borderRadius: '4px', cursor: 'pointer' }}>
            Retry
          </button>
        </div>
      )}

      {success && (
        <div className="alert alert-success" style={{ marginBottom: '16px', padding: '12px', borderRadius: '6px', background: '#d1fae5', color: '#065f46' }}>
          {success}
        </div>
      )}

      {/* Reject Modal */}
      {rejectingBooking && (
        <div style={{ marginBottom: '20px', padding: '20px', borderRadius: '8px', border: '1px solid #ef4444', background: '#fff1f2' }}>
          <h3 style={{ margin: '0 0 8px 0', color: '#b91c1c', fontSize: '18px' }}>
            Reject Booking #{rejectingBooking.id} ({rejectingBooking.equipmentName})
          </h3>
          <p style={{ margin: '0 0 12px 0', fontSize: '13px' }}>
            Provide a mandatory rejection reason for the researcher (up to 500 characters):
          </p>
          <textarea
            className="input-field"
            value={rejectReason}
            maxLength={500}
            onChange={(e) => setRejectReason(e.target.value)}
            placeholder="e.g. Scheduled equipment maintenance or conflicting calibration during this window."
            style={{ width: '100%', minHeight: '80px', padding: '8px', marginBottom: '8px' }}
            required
          />
          <div style={{ textAlign: 'right', fontSize: '11px', color: 'var(--text-muted)', marginBottom: '12px' }}>
            {rejectReason.length}/500
          </div>

          {rejectingBooking.recurrenceId && (
            <div style={{ marginBottom: '14px', display: 'flex', alignItems: 'center', gap: '8px' }}>
              <input
                type="checkbox"
                id="rejectSeries"
                checked={rejectEntireSeries}
                onChange={(e) => setRejectEntireSeries(e.target.checked)}
              />
              <label htmlFor="rejectSeries" style={{ fontSize: '13px', fontWeight: 600, color: '#991b1b' }}>
                Reject entire recurring series ({rejectingBooking.recurrenceId})
              </label>
            </div>
          )}

          <div style={{ display: 'flex', gap: '10px' }}>
            <button
              type="button"
              className="btn btn-danger"
              style={{ background: '#ef4444', color: '#fff', border: 'none', padding: '8px 18px', borderRadius: '6px', fontSize: '13px' }}
              onClick={handleConfirmReject}
              disabled={processingId != null || !rejectReason.trim()}
            >
              {processingId ? 'Rejecting…' : 'Confirm Rejection'}
            </button>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => { setRejectingBooking(null); setRejectReason(''); }}
              disabled={processingId != null}
              style={{ fontSize: '13px' }}
            >
              Cancel
            </button>
          </div>
        </div>
      )}

      {/* Series Approve Modal */}
      {approvingSeriesBooking && (
        <div style={{ marginBottom: '20px', padding: '20px', borderRadius: '8px', border: '2px solid #3b82f6', background: '#eff6ff' }}>
          <h3 style={{ margin: '0 0 10px 0', color: '#1d4ed8', fontSize: '18px' }}>
            Approve Recurring Series: Booking #{approvingSeriesBooking.id}
          </h3>
          <p style={{ margin: '0 0 14px 0', fontSize: '13px' }}>
            This booking is part of a recurring series (<strong>{approvingSeriesBooking.recurrenceId}</strong>).
            Would you like to approve only this occurrence or the entire recurring series?
          </p>
          <div style={{ display: 'flex', gap: '10px' }}>
            <button
              type="button"
              className="btn btn-primary"
              style={{ padding: '8px 16px', fontSize: '13px' }}
              disabled={processingId != null}
              onClick={() => handleApproveSeries(approvingSeriesBooking)}
            >
              Approve Entire Series
            </button>
            <button
              type="button"
              className="btn btn-secondary"
              style={{ padding: '8px 16px', fontSize: '13px' }}
              disabled={processingId != null}
              onClick={() => {
                const b = approvingSeriesBooking
                setApprovingSeriesBooking(null)
                handleApproveSingle(b)
              }}
            >
              Approve This Booking Only
            </button>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => setApprovingSeriesBooking(null)}
              disabled={processingId != null}
              style={{ fontSize: '13px' }}
            >
              Cancel
            </button>
          </div>
        </div>
      )}

      {/* Filters Bar */}
      <div style={{ display: 'flex', gap: '12px', alignItems: 'center', marginBottom: '16px', flexWrap: 'wrap', padding: '12px', background: 'var(--surface-secondary, #f8fafc)', borderRadius: '8px', border: '1px solid var(--border)' }}>
        <div style={{ display: 'flex', gap: '6px', alignItems: 'center' }}>
          <span style={{ fontSize: '12px', fontWeight: 600 }}>Equipment:</span>
          <select
            className="input-field"
            value={selectedEquipment}
            onChange={(e) => handleFilterChange({ equipmentId: e.target.value })}
            style={{ fontSize: '13px', padding: '4px 8px' }}
          >
            <option value="">All Equipment</option>
            {equipmentList.map((eq) => (
              <option key={eq.id} value={eq.id}>
                {eq.name} ({eq.assetTag || 'ID: ' + eq.id})
              </option>
            ))}
          </select>
        </div>
        <div style={{ display: 'flex', gap: '6px', alignItems: 'center' }}>
          <span style={{ fontSize: '12px', fontWeight: 600 }}>Start Date:</span>
          <input
            type="date"
            className="input-field"
            value={startDate}
            onChange={(e) => handleFilterChange({ startDate: e.target.value })}
            style={{ fontSize: '13px', padding: '4px 8px' }}
          />
        </div>
        <div style={{ display: 'flex', gap: '6px', alignItems: 'center' }}>
          <span style={{ fontSize: '12px', fontWeight: 600 }}>End Date:</span>
          <input
            type="date"
            className="input-field"
            value={endDate}
            onChange={(e) => handleFilterChange({ endDate: e.target.value })}
            style={{ fontSize: '13px', padding: '4px 8px' }}
          />
        </div>
        {(selectedEquipment || startDate || endDate) && (
          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => handleFilterChange({ equipmentId: '', startDate: '', endDate: '' })}
            style={{ fontSize: '12px', padding: '4px 8px' }}
          >
            Clear Filters
          </button>
        )}
      </div>

      {/* Table */}
      {loading ? (
        <p className="muted-text">Loading pending approvals…</p>
      ) : paginatedBookings.length === 0 ? (
        <div style={{ textAlign: 'center', padding: '48px', border: '1px dashed var(--border)', borderRadius: '8px' }}>
          <div style={{ fontSize: '36px', marginBottom: '8px' }}>✓</div>
          <div style={{ fontWeight: 700, fontSize: '16px' }}>All caught up! No bookings waiting for approval.</div>
          <div style={{ fontSize: '13px', color: 'var(--text-muted)', marginTop: '4px' }}>
            New booking requests submitted by researchers and students will appear here.
          </div>
        </div>
      ) : (
        <div className="table-responsive">
          <table className="booking-table" style={{ width: '100%', borderCollapse: 'collapse' }}>
            <thead>
              <tr style={{ borderBottom: '2px solid var(--border)', textAlign: 'left' }}>
                <th style={{ padding: '10px 12px' }}>ID</th>
                <th style={{ padding: '10px 12px' }}>Equipment</th>
                <th style={{ padding: '10px 12px' }}>Requester</th>
                <th style={{ padding: '10px 12px' }}>Time Slot</th>
                <th style={{ padding: '10px 12px' }}>Purpose</th>
                <th style={{ padding: '10px 12px' }}>Type</th>
                <th style={{ padding: '10px 12px' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {paginatedBookings.map((b) => (
                <tr key={b.id} style={{ borderBottom: '1px solid var(--border)' }}>
                  <td style={{ padding: '10px 12px', fontWeight: 700 }}>#{b.id}</td>
                  <td style={{ padding: '10px 12px' }}>
                    <div style={{ fontWeight: 600 }}>{b.equipmentName}</div>
                    {b.assetTag && <div style={{ fontSize: '11px', color: 'var(--text-muted)' }}>{b.assetTag}</div>}
                  </td>
                  <td style={{ padding: '10px 12px' }}>
                    <div style={{ fontWeight: 600 }}>{b.requesterName}</div>
                    {b.requesterEmail && <div style={{ fontSize: '11px', color: 'var(--text-muted)' }}>{b.requesterEmail}</div>}
                  </td>
                  <td style={{ padding: '10px 12px', fontSize: '13px' }}>
                    <div>From: {formatDate(b.startTime)}</div>
                    <div>To: {formatDate(b.endTime)}</div>
                  </td>
                  <td style={{ padding: '10px 12px', fontSize: '13px', maxWidth: '220px' }}>
                    {b.purpose || '—'}
                  </td>
                  <td style={{ padding: '10px 12px' }}>
                    {b.recurrenceId ? (
                      <span style={{ background: '#dbeafe', color: '#1e40af', padding: '3px 8px', borderRadius: '4px', fontSize: '11px', fontWeight: 700 }}>
                        🔄 Series ({b.recurrenceId})
                      </span>
                    ) : (
                      <span style={{ background: '#f1f5f9', color: '#475569', padding: '3px 8px', borderRadius: '4px', fontSize: '11px', fontWeight: 600 }}>
                        Single
                      </span>
                    )}
                  </td>
                  <td style={{ padding: '10px 12px' }}>
                    <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
                      <button
                        type="button"
                        className="btn btn-primary"
                        style={{ padding: '4px 10px', fontSize: '12px' }}
                        disabled={processingId === b.id}
                        onClick={() => {
                          if (b.recurrenceId) {
                            setApprovingSeriesBooking(b)
                          } else {
                            handleApproveSingle(b)
                          }
                        }}
                      >
                        ✓ Approve
                      </button>
                      <button
                        type="button"
                        className="btn btn-danger"
                        style={{ padding: '4px 10px', fontSize: '12px', background: '#ef4444', color: '#fff', border: 'none', borderRadius: '4px' }}
                        disabled={processingId === b.id}
                        onClick={() => handleOpenRejectModal(b)}
                      >
                        ✕ Reject
                      </button>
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

