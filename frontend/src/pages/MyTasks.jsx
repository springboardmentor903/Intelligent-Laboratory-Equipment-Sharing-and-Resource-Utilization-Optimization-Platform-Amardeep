import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api from '../api/axiosInstance'
import MaintenanceTabs from '../components/MaintenanceTabs'
import DocumentUploader from '../components/DocumentUploader'
import '../styles/MaintenanceWorkflow.css'

const STATUSES = ['', 'OPEN', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED']
const TYPES = ['', 'CORRECTIVE', 'PREVENTIVE', 'CALIBRATION']
const PRIORITIES = ['', 'CRITICAL', 'HIGH', 'MEDIUM', 'LOW']

function badgeClass(value) {
  return `mw-badge mw-badge-${String(value || '').toLowerCase()}`
}

function extractError(err) {
  return err?.response?.data?.message || err?.response?.data?.error || err?.message || 'Unable to load tasks.'
}

export default function MyTasks() {
  const [data, setData] = useState(null)
  const [status, setStatus] = useState('')
  const [type, setType] = useState('')
  const [priority, setPriority] = useState('')
  const [page, setPage] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const [startModal, setStartModal] = useState(null)
  const [expectedEndTime, setExpectedEndTime] = useState('')
  const [startPreview, setStartPreview] = useState(null)

  const [completeModal, setCompleteModal] = useState(null)
  const [resolutionNotes, setResolutionNotes] = useState('')
  const [cost, setCost] = useState('')
  const [calDate, setCalDate] = useState(() => new Date().toISOString().slice(0, 10))
  const [calNextDue, setCalNextDue] = useState('')
  const [calResult, setCalResult] = useState('PASS')
  const [calNotes, setCalNotes] = useState('')

  const [postCompleteCertId, setPostCompleteCertId] = useState(null)
  const [reportModal, setReportModal] = useState(null)
  const [submitting, setSubmitting] = useState(false)

  const loadTasks = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const params = { page, size: 20 }
      if (status) params.status = status
      if (type) params.type = type
      if (priority) params.priority = priority
      const res = await api.get('/api/maintenance/my-tasks', { params })
      setData(res.data)
    } catch (err) {
      setError(extractError(err))
    } finally {
      setLoading(false)
    }
  }, [page, status, type, priority])

  useEffect(() => {
    loadTasks()
  }, [loadTasks])

  async function openStartModal(wo) {
    const defaultEnd = new Date(Date.now() + 4 * 3600 * 1000).toISOString().slice(0, 16)
    setStartModal(wo)
    setExpectedEndTime(defaultEnd)
    try {
      const res = await api.get(`/api/maintenance/work-orders/${wo.id}/start-preview`, {
        params: { expectedEndTime: `${defaultEnd}:00` },
      })
      setStartPreview(res.data)
    } catch {
      setStartPreview(null)
    }
  }

  async function handleStart(e) {
    e.preventDefault()
    setSubmitting(true)
    setError('')
    setNotice('')
    try {
      await api.post(`/api/maintenance/work-orders/${startModal.id}/start`, {
        expectedEndTime: expectedEndTime ? `${expectedEndTime}:00` : null,
      })
      setNotice(`Work order ${startModal.workOrderNumber} started.`)
      setStartModal(null)
      await loadTasks()
    } catch (err) {
      setError(extractError(err))
    } finally {
      setSubmitting(false)
    }
  }

  async function handleComplete(e) {
    e.preventDefault()
    setSubmitting(true)
    setError('')
    setNotice('')
    try {
      const payload = {
        resolutionNotes,
        cost: cost !== '' ? cost : null,
      }
      if (completeModal.type === 'CALIBRATION') {
        payload.calibrationDate = calDate
        payload.nextDueDate = calNextDue
        payload.calibrationResult = calResult
        payload.calibrationNotes = calNotes
      }
      const res = await api.post(`/api/maintenance/work-orders/${completeModal.id}/complete`, payload)
      setNotice(`Work order ${completeModal.workOrderNumber} completed.`)
      if (res.data?.calibrationRecordId) {
        setPostCompleteCertId(res.data.calibrationRecordId)
      }
      setCompleteModal(null)
      await loadTasks()
    } catch (err) {
      setError(extractError(err))
    } finally {
      setSubmitting(false)
    }
  }

  function renderGroup(title, items) {
    if (!items || items.length === 0) return null
    return (
      <div className="booking-form-card">
        <h2 style={{ marginTop: 0 }}>{title} ({items.length})</h2>
        <div className="mw-table-wrap">
          <table className="mw-table">
            <thead>
              <tr>
                <th>WO #</th>
                <th>Type</th>
                <th>Equipment</th>
                <th>Priority</th>
                <th>Scheduled Date</th>
                <th>Status</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {items.map((wo) => (
                <tr key={wo.id}>
                  <td>
                    <Link to={`/maintenance/work-orders/${wo.id}`}><strong>{wo.workOrderNumber}</strong></Link>
                    {wo.overdue && <div><span className="mw-badge mw-badge-cancelled">OVERDUE</span></div>}
                  </td>
                  <td>{wo.type}</td>
                  <td>
                    <div><strong>{wo.title}</strong></div>
                    <small>{wo.equipmentName} {wo.assetTag ? `(${wo.assetTag})` : ''}</small>
                  </td>
                  <td><span className={badgeClass(wo.priority)}>{wo.priority}</span></td>
                  <td>{wo.scheduledDate || '—'}</td>
                  <td><span className={badgeClass(wo.status)}>{wo.status}</span></td>
                  <td>
                    <div className="mw-actions">
                      <Link to={`/maintenance/work-orders/${wo.id}`} className="mw-btn-sm">View</Link>
                      {(wo.status === 'OPEN' || wo.status === 'ASSIGNED') && (
                        <button type="button" className="mw-btn-sm mw-btn-primary" onClick={() => openStartModal(wo)}>
                          Start
                        </button>
                      )}
                      {wo.status === 'IN_PROGRESS' && (
                        <button
                          type="button"
                          className="mw-btn-sm mw-btn-primary"
                          onClick={() => {
                            setCompleteModal(wo)
                            setResolutionNotes('')
                            setCost('')
                            setCalDate(new Date().toISOString().slice(0, 10))
                            setCalNextDue('')
                            setCalResult('PASS')
                            setCalNotes('')
                          }}
                        >
                          Complete
                        </button>
                      )}
                      <button type="button" className="mw-btn-sm" onClick={() => setReportModal(wo)}>
                        Report
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    )
  }

  const counts = data?.statusCounts || {}

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">TECHNICIAN WORKSPACE</p>
          <h1>My Tasks</h1>
        </div>
      </div>

      <MaintenanceTabs />

      {notice && <div className="mw-notice" role="status">{notice}</div>}
      {error && <div className="module-alert" role="alert">{error}</div>}

      {postCompleteCertId && (
        <div className="booking-form-card">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <h2 style={{ margin: 0 }}>Upload Calibration Certificate (Optional)</h2>
            <button type="button" className="secondary-button" onClick={() => setPostCompleteCertId(null)}>Dismiss</button>
          </div>
          <DocumentUploader
            entityType="CALIBRATION_CERTIFICATE"
            entityId={postCompleteCertId}
            canUpload
            canDelete
            title="Calibration Certificate"
          />
        </div>
      )}

      {data && (
        <div className="mw-cards">
          <div className="mw-stat-card">
            <div className="mw-stat-label">Overdue Tasks</div>
            <div className="mw-stat-value" style={{ color: data.overdueCount > 0 ? '#dc2626' : '#0f172a' }}>
              {data.overdueCount ?? 0}
            </div>
          </div>
          <div className="mw-stat-card">
            <div className="mw-stat-label">Assigned</div>
            <div className="mw-stat-value">{counts.ASSIGNED ?? 0}</div>
          </div>
          <div className="mw-stat-card">
            <div className="mw-stat-label">In Progress</div>
            <div className="mw-stat-value">{counts.IN_PROGRESS ?? 0}</div>
          </div>
          <div className="mw-stat-card">
            <div className="mw-stat-label">Completed</div>
            <div className="mw-stat-value">{counts.COMPLETED ?? 0}</div>
          </div>
        </div>
      )}

      <div className="mw-filters">
        <div className="form-field">
          <label htmlFor="mt-status">Status</label>
          <select id="mt-status" value={status} onChange={(e) => { setStatus(e.target.value); setPage(0) }}>
            {STATUSES.map((s) => <option key={s || 'all'} value={s}>{s || 'All statuses'}</option>)}
          </select>
        </div>
        <div className="form-field">
          <label htmlFor="mt-type">Type</label>
          <select id="mt-type" value={type} onChange={(e) => { setType(e.target.value); setPage(0) }}>
            {TYPES.map((t) => <option key={t || 'all'} value={t}>{t || 'All types'}</option>)}
          </select>
        </div>
        <div className="form-field">
          <label htmlFor="mt-priority">Priority</label>
          <select id="mt-priority" value={priority} onChange={(e) => { setPriority(e.target.value); setPage(0) }}>
            {PRIORITIES.map((p) => <option key={p || 'all'} value={p}>{p || 'All priorities'}</option>)}
          </select>
        </div>
      </div>

      {loading ? (
        <p role="status">Loading your tasks…</p>
      ) : data && (
        <>
          {renderGroup('Overdue', data.overdue)}
          {renderGroup('Today', data.today)}
          {renderGroup('This Week', data.thisWeek)}
          {renderGroup('Later', data.later)}
          {data.overdue?.length === 0 && data.today?.length === 0 && data.thisWeek?.length === 0 && data.later?.length === 0 && (
            <div className="booking-form-card">No tasks match the current filters.</div>
          )}
        </>
      )}

      {startModal && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={handleStart}>
            <h3>Start Work Order — {startModal.workOrderNumber}</h3>
            <div className="form-field">
              <label htmlFor="mt-start-end">Expected End Time</label>
              <input id="mt-start-end" type="datetime-local" required value={expectedEndTime} onChange={(e) => setExpectedEndTime(e.target.value)} />
            </div>
            {startPreview && (
              <div className="module-alert" style={{ background: '#fffbeb', borderColor: '#fde68a', color: '#92400e' }}>
                <strong>Impact Preview:</strong> {startPreview.affectedBookingCount} overlapping booking(s) will be cancelled.
              </div>
            )}
            <div className="mw-actions">
              <button type="submit" className="primary-button" disabled={submitting}>Confirm &amp; Start</button>
              <button type="button" className="secondary-button" onClick={() => setStartModal(null)}>Cancel</button>
            </div>
          </form>
        </div>
      )}

      {completeModal && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={handleComplete}>
            <h3>Complete {completeModal.type === 'CALIBRATION' ? 'Calibration ' : ''}Work Order — {completeModal.workOrderNumber}</h3>
            <div className="form-field">
              <label htmlFor="mt-res">Resolution Notes *</label>
              <textarea id="mt-res" rows={3} required value={resolutionNotes} onChange={(e) => setResolutionNotes(e.target.value)} />
            </div>
            <div className="form-field">
              <label htmlFor="mt-cost">Cost (optional)</label>
              <input id="mt-cost" type="number" step="0.01" min="0" value={cost} onChange={(e) => setCost(e.target.value)} />
            </div>
            {completeModal.type === 'CALIBRATION' && (
              <>
                <hr />
                <strong>Calibration Record Details (saved in same transaction)</strong>
                <div className="booking-time-grid">
                  <div className="form-field">
                    <label htmlFor="mt-cal-date">Calibration Date *</label>
                    <input id="mt-cal-date" type="date" required value={calDate} onChange={(e) => setCalDate(e.target.value)} />
                  </div>
                  <div className="form-field">
                    <label htmlFor="mt-cal-due">Next Due Date *</label>
                    <input id="mt-cal-due" type="date" required value={calNextDue} onChange={(e) => setCalNextDue(e.target.value)} />
                  </div>
                </div>
                <div className="form-field">
                  <label htmlFor="mt-cal-result">Calibration Result *</label>
                  <select id="mt-cal-result" value={calResult} onChange={(e) => setCalResult(e.target.value)}>
                    <option value="PASS">PASS</option>
                    <option value="FAIL">FAIL</option>
                    <option value="CONDITIONAL">CONDITIONAL</option>
                  </select>
                </div>
                <div className="form-field">
                  <label htmlFor="mt-cal-notes">Calibration Notes</label>
                  <textarea id="mt-cal-notes" rows={2} value={calNotes} onChange={(e) => setCalNotes(e.target.value)} />
                </div>
              </>
            )}
            <div className="mw-actions">
              <button type="submit" className="primary-button" disabled={submitting}>Complete</button>
              <button type="button" className="secondary-button" onClick={() => setCompleteModal(null)}>Close</button>
            </div>
          </form>
        </div>
      )}

      {reportModal && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <div className="mw-modal">
            <h3>Maintenance Report — {reportModal.workOrderNumber}</h3>
            <DocumentUploader
              entityType="MAINTENANCE_REPORT"
              entityId={reportModal.id}
              canUpload
              canDelete
              title="Optional Report Attachment"
            />
            <div className="mw-actions">
              <button type="button" className="secondary-button" onClick={() => setReportModal(null)}>Close</button>
            </div>
          </div>
        </div>
      )}
    </section>
  )
}
