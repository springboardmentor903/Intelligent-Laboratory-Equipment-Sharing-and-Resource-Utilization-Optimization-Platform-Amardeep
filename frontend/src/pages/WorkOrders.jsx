import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api from '../api/axiosInstance'
import { useAuth } from '../context/AuthContext'
import { hasAnyRole } from '../access/roleAccess.js'
import MaintenanceTabs from '../components/MaintenanceTabs'
import DocumentUploader from '../components/DocumentUploader'
import '../styles/MaintenanceWorkflow.css'

const STATUSES = ['', 'OPEN', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED']
const TYPES = ['', 'CORRECTIVE', 'PREVENTIVE', 'CALIBRATION']
const PRIORITIES = ['', 'LOW', 'MEDIUM', 'HIGH', 'CRITICAL']

function badgeClass(value) {
  return `mw-badge mw-badge-${String(value || '').toLowerCase()}`
}

function formatDateTime(value) {
  if (!value) return '—'
  const d = new Date(value)
  return Number.isNaN(d.getTime()) ? value : d.toLocaleString()
}

function extractError(err) {
  return err?.response?.data?.message || err?.response?.data?.error || err?.message || 'Request failed.'
}

export default function WorkOrders() {
  const { user } = useAuth()
  const roles = user?.roles || []
  const isManager = hasAnyRole(roles, ['LAB_MANAGER'])
  const isTech = hasAnyRole(roles, ['LAB_TECHNICIAN'])
  const canOperate = isManager || isTech

  const [workOrders, setWorkOrders] = useState([])
  const [equipment, setEquipment] = useState([])
  const [status, setStatus] = useState('')
  const [type, setType] = useState('')
  const [priority, setPriority] = useState('')
  const [equipmentId, setEquipmentId] = useState('')
  const [assignedToMe, setAssignedToMe] = useState(isTech && !isManager)
  const [page, setPage] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  // Modal states
  const [technicians, setTechnicians] = useState([])
  const [assignModal, setAssignModal] = useState(null)
  const [techIdInput, setTechIdInput] = useState('')

  const [startModal, setStartModal] = useState(null)
  const [expectedEndTime, setExpectedEndTime] = useState('')
  const [startPreview, setStartPreview] = useState(null)
  const [previewLoading, setPreviewLoading] = useState(false)

  const [extendModal, setExtendModal] = useState(null)
  const [extendEndTime, setExtendEndTime] = useState('')

  const [completeModal, setCompleteModal] = useState(null)
  const [resolutionNotes, setResolutionNotes] = useState('')
  const [cost, setCost] = useState('')
  const [calDate, setCalDate] = useState(() => new Date().toISOString().slice(0, 10))
  const [calNextDue, setCalNextDue] = useState('')
  const [calResult, setCalResult] = useState('PASS')
  const [calNotes, setCalNotes] = useState('')
  const [postCompleteCertId, setPostCompleteCertId] = useState(null)

  const [cancelModal, setCancelModal] = useState(null)
  const [cancelReason, setCancelReason] = useState('')

  const [noteModal, setNoteModal] = useState(null)
  const [noteText, setNoteText] = useState('')

  const [submitting, setSubmitting] = useState(false)

  const loadWorkOrders = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const params = { page, size: 10, assignedToMe }
      if (status) params.status = status
      if (type) params.type = type
      if (priority) params.priority = priority
      if (equipmentId) params.equipmentId = equipmentId
      const res = await api.get('/api/maintenance/work-orders', { params })
      setWorkOrders(Array.isArray(res.data) ? res.data : [])
    } catch (err) {
      setError(extractError(err))
    } finally {
      setLoading(false)
    }
  }, [page, status, type, priority, equipmentId, assignedToMe])

  useEffect(() => {
    loadWorkOrders()
  }, [loadWorkOrders])

  useEffect(() => {
    api.get('/api/equipment')
      .then((res) => setEquipment(Array.isArray(res.data) ? res.data : []))
      .catch(() => {})
    if (isManager) {
      api.get('/api/maintenance/technicians')
        .then((res) => setTechnicians(Array.isArray(res.data) ? res.data : []))
        .catch(() => {})
    }
  }, [isManager])

  async function runAction(fn, successMsg, closeFn) {
    setSubmitting(true)
    setError('')
    setNotice('')
    try {
      await fn()
      setNotice(successMsg)
      closeFn()
      await loadWorkOrders()
    } catch (err) {
      setError(extractError(err))
    } finally {
      setSubmitting(false)
    }
  }

  async function openStartModal(wo) {
    const defaultEnd = new Date(Date.now() + 4 * 3600 * 1000).toISOString().slice(0, 16)
    setStartModal(wo)
    setExpectedEndTime(defaultEnd)
    setStartPreview(null)
    await fetchStartPreview(wo.id, defaultEnd)
  }

  async function fetchStartPreview(woId, endVal) {
    setPreviewLoading(true)
    try {
      const params = endVal ? { expectedEndTime: `${endVal}:00` } : {}
      const res = await api.get(`/api/maintenance/work-orders/${woId}/start-preview`, { params })
      setStartPreview(res.data)
    } catch {
      setStartPreview(null)
    } finally {
      setPreviewLoading(false)
    }
  }

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">MAINTENANCE WORKFLOW</p>
          <h1>Work Orders</h1>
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

      <div className="mw-filters">
        <div className="form-field">
          <label htmlFor="wo-status">Status</label>
          <select id="wo-status" value={status} onChange={(e) => { setStatus(e.target.value); setPage(0) }}>
            {STATUSES.map((s) => <option key={s || 'all'} value={s}>{s || 'All statuses'}</option>)}
          </select>
        </div>
        <div className="form-field">
          <label htmlFor="wo-type">Type</label>
          <select id="wo-type" value={type} onChange={(e) => { setType(e.target.value); setPage(0) }}>
            {TYPES.map((t) => <option key={t || 'all'} value={t}>{t || 'All types'}</option>)}
          </select>
        </div>
        <div className="form-field">
          <label htmlFor="wo-priority">Priority</label>
          <select id="wo-priority" value={priority} onChange={(e) => { setPriority(e.target.value); setPage(0) }}>
            {PRIORITIES.map((p) => <option key={p || 'all'} value={p}>{p || 'All priorities'}</option>)}
          </select>
        </div>
        <div className="form-field">
          <label htmlFor="wo-equipment">Equipment</label>
          <select id="wo-equipment" value={equipmentId} onChange={(e) => { setEquipmentId(e.target.value); setPage(0) }}>
            <option value="">All equipment</option>
            {equipment.map((eq) => <option key={eq.id} value={eq.id}>{eq.name} ({eq.assetTag})</option>)}
          </select>
        </div>
        {isTech && (
          <div className="form-field">
            <label>
              <input
                type="checkbox"
                checked={assignedToMe}
                onChange={(e) => { setAssignedToMe(e.target.checked); setPage(0) }}
              />{' '}
              Assigned to me
            </label>
          </div>
        )}
      </div>

      <div className="mw-table-wrap">
        {loading ? (
          <div style={{ padding: '1rem' }} role="status">Loading work orders…</div>
        ) : workOrders.length === 0 ? (
          <div style={{ padding: '1rem' }}>No work orders match the current filters.</div>
        ) : (
          <table className="mw-table">
            <thead>
              <tr>
                <th>WO #</th>
                <th>Title &amp; Equipment</th>
                <th>Type</th>
                <th>Priority</th>
                <th>Status</th>
                <th>Technician</th>
                <th>Scheduled / Downtime</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {workOrders.map((wo) => {
                const isOwnTech = isTech && String(wo.assignedTechnicianId) === String(user?.id)
                const canActOnWo = isManager || isOwnTech
                const isActive = wo.status !== 'COMPLETED' && wo.status !== 'CANCELLED'
                return (
                  <tr key={wo.id}>
                    <td>
                      <Link to={`/maintenance/work-orders/${wo.id}`}><strong>{wo.workOrderNumber}</strong></Link>
                    </td>
                    <td>
                      <div><strong>{wo.title}</strong></div>
                      <small>{wo.equipmentName || `Equipment #${wo.equipmentId}`} {wo.assetTag ? `(${wo.assetTag})` : ''}</small>
                    </td>
                    <td>{wo.type}</td>
                    <td><span className={badgeClass(wo.priority)}>{wo.priority}</span></td>
                    <td><span className={badgeClass(wo.status)}>{wo.status}</span></td>
                    <td>{wo.assignedTechnicianName || (wo.assignedTechnicianId ? `User #${wo.assignedTechnicianId}` : 'Unassigned')}</td>
                    <td>
                      <div>Sched: {wo.scheduledDate || '—'}</div>
                      {wo.downtimeMinutes != null && <small>Downtime: {wo.downtimeMinutes} min</small>}
                    </td>
                    <td>
                      <div className="mw-actions">
                        <Link to={`/maintenance/work-orders/${wo.id}`} className="mw-btn-sm">View</Link>
                        {isManager && isActive && (
                          <button type="button" className="mw-btn-sm" onClick={() => { setAssignModal(wo); setTechIdInput(wo.assignedTechnicianId || '') }}>
                            Assign
                          </button>
                        )}
                        {canOperate && canActOnWo && (wo.status === 'OPEN' || wo.status === 'ASSIGNED') && (
                          <button type="button" className="mw-btn-sm mw-btn-primary" onClick={() => openStartModal(wo)}>
                            Start
                          </button>
                        )}
                        {canOperate && canActOnWo && wo.status === 'IN_PROGRESS' && (
                          <>
                            <button type="button" className="mw-btn-sm" onClick={() => {
                              setExtendModal(wo)
                              setExtendEndTime(wo.expectedEndTime ? String(wo.expectedEndTime).slice(0, 16) : '')
                            }}>Extend</button>
                            <button type="button" className="mw-btn-sm mw-btn-primary" onClick={() => {
                              setCompleteModal(wo); setResolutionNotes(''); setCost('')
                            }}>Complete</button>
                          </>
                        )}
                        {canOperate && canActOnWo && isActive && (
                          <button type="button" className="mw-btn-sm" onClick={() => { setNoteModal(wo); setNoteText('') }}>
                            Add Note
                          </button>
                        )}
                        {isManager && isActive && (
                          <button type="button" className="mw-btn-sm mw-btn-danger" onClick={() => { setCancelModal(wo); setCancelReason('') }}>
                            Cancel
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        )}
      </div>

      <div className="mw-pagination">
        <button type="button" className="secondary-button" disabled={page === 0} onClick={() => setPage((p) => Math.max(0, p - 1))}>
          Previous
        </button>
        <span>Page {page + 1}</span>
        <button type="button" className="secondary-button" disabled={workOrders.length < 10} onClick={() => setPage((p) => p + 1)}>
          Next
        </button>
      </div>

      {assignModal && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={(e) => {
            e.preventDefault()
            runAction(
              () => api.post(`/api/maintenance/work-orders/${assignModal.id}/assign`, { technicianId: Number(techIdInput) }),
              'Technician assigned.',
              () => setAssignModal(null)
            )
          }}>
            <h3>Assign Technician — {assignModal.workOrderNumber}</h3>
            {technicians.length > 0 ? (
              <div className="form-field">
                <label htmlFor="assign-tech-id">Select Technician (with workload)</label>
                <select id="assign-tech-id" required value={techIdInput} onChange={(e) => setTechIdInput(e.target.value)}>
                  <option value="">Choose technician…</option>
                  {technicians.map((t) => (
                    <option key={t.technicianId} value={t.technicianId}>
                      {t.fullName} — {t.activeTaskCount} active, {t.overdueTaskCount} overdue
                    </option>
                  ))}
                </select>
              </div>
            ) : (
              <div className="form-field">
                <label htmlFor="assign-tech-id">Technician User ID</label>
                <input id="assign-tech-id" type="number" required value={techIdInput} onChange={(e) => setTechIdInput(e.target.value)} />
              </div>
            )}
            <div className="mw-actions">
              <button type="submit" className="primary-button" disabled={submitting}>Assign</button>
              <button type="button" className="secondary-button" onClick={() => setAssignModal(null)}>Close</button>
            </div>
          </form>
        </div>
      )}

      {startModal && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={(e) => {
            e.preventDefault()
            runAction(
              () => api.post(`/api/maintenance/work-orders/${startModal.id}/start`, {
                expectedEndTime: expectedEndTime ? `${expectedEndTime}:00` : null,
              }),
              'Work order started. Equipment set to UNDER_MAINTENANCE.',
              () => setStartModal(null)
            )
          }}>
            <h3>Start Work Order — {startModal.workOrderNumber}</h3>
            <div className="form-field">
              <label htmlFor="start-end-time">Expected Completion Time</label>
              <input
                id="start-end-time"
                type="datetime-local"
                required
                value={expectedEndTime}
                onChange={(e) => {
                  setExpectedEndTime(e.target.value)
                  fetchStartPreview(startModal.id, e.target.value)
                }}
              />
            </div>
            {previewLoading ? (
              <p>Checking overlapping bookings…</p>
            ) : startPreview && (
              <div className="module-alert" style={{ background: '#fffbeb', borderColor: '#fde68a', color: '#92400e' }}>
                <strong>Impact Preview:</strong> {startPreview.affectedBookingCount} overlapping booking(s) will be cancelled with reason &ldquo;Equipment under maintenance&rdquo;.
                {startPreview.affectedBookings?.length > 0 && (
                  <ul style={{ margin: '0.5rem 0 0 1.2rem' }}>
                    {startPreview.affectedBookings.map((b) => (
                      <li key={b.bookingId}>Booking #{b.bookingId} ({b.userName || `User #${b.userId}`}) — {formatDateTime(b.startTime)} to {formatDateTime(b.endTime)}</li>
                    ))}
                  </ul>
                )}
              </div>
            )}
            <div className="mw-actions">
              <button type="submit" className="primary-button" disabled={submitting}>Confirm &amp; Start</button>
              <button type="button" className="secondary-button" onClick={() => setStartModal(null)}>Cancel</button>
            </div>
          </form>
        </div>
      )}

      {extendModal && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={(e) => {
            e.preventDefault()
            runAction(
              () => api.post(`/api/maintenance/work-orders/${extendModal.id}/extend`, {
                expectedEndTime: extendEndTime ? `${extendEndTime}:00` : null,
              }),
              'Expected completion time extended.',
              () => setExtendModal(null)
            )
          }}>
            <h3>Extend Work Order — {extendModal.workOrderNumber}</h3>
            <div className="form-field">
              <label htmlFor="extend-end-time">New Expected End Time</label>
              <input id="extend-end-time" type="datetime-local" required value={extendEndTime} onChange={(e) => setExtendEndTime(e.target.value)} />
            </div>
            <div className="mw-actions">
              <button type="submit" className="primary-button" disabled={submitting}>Save</button>
              <button type="button" className="secondary-button" onClick={() => setExtendModal(null)}>Close</button>
            </div>
          </form>
        </div>
      )}

      {completeModal && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={(e) => {
            e.preventDefault()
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
            runAction(
              async () => {
                const res = await api.post(`/api/maintenance/work-orders/${completeModal.id}/complete`, payload)
                if (res.data?.calibrationRecordId) {
                  setPostCompleteCertId(res.data.calibrationRecordId)
                }
              },
              'Work order completed.',
              () => setCompleteModal(null)
            )
          }}>
            <h3>Complete Work Order — {completeModal.workOrderNumber}</h3>
            <div className="form-field">
              <label htmlFor="complete-notes">Resolution Notes</label>
              <textarea id="complete-notes" rows={3} required value={resolutionNotes} onChange={(e) => setResolutionNotes(e.target.value)} />
            </div>
            <div className="form-field">
              <label htmlFor="complete-cost">Cost (optional)</label>
              <input id="complete-cost" type="number" step="0.01" min="0" value={cost} onChange={(e) => setCost(e.target.value)} />
            </div>
            {completeModal.type === 'CALIBRATION' && (
              <>
                <hr />
                <strong>Calibration Record Details (saved in same transaction)</strong>
                <div className="booking-time-grid">
                  <div className="form-field">
                    <label htmlFor="wo-cal-date">Calibration Date *</label>
                    <input id="wo-cal-date" type="date" required value={calDate} onChange={(e) => setCalDate(e.target.value)} />
                  </div>
                  <div className="form-field">
                    <label htmlFor="wo-cal-due">Next Due Date *</label>
                    <input id="wo-cal-due" type="date" required value={calNextDue} onChange={(e) => setCalNextDue(e.target.value)} />
                  </div>
                </div>
                <div className="form-field">
                  <label htmlFor="wo-cal-result">Calibration Result *</label>
                  <select id="wo-cal-result" value={calResult} onChange={(e) => setCalResult(e.target.value)}>
                    <option value="PASS">PASS</option>
                    <option value="FAIL">FAIL</option>
                    <option value="CONDITIONAL">CONDITIONAL</option>
                  </select>
                </div>
                <div className="form-field">
                  <label htmlFor="wo-cal-notes">Calibration Notes</label>
                  <textarea id="wo-cal-notes" rows={2} value={calNotes} onChange={(e) => setCalNotes(e.target.value)} />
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

      {cancelModal && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={(e) => {
            e.preventDefault()
            runAction(
              () => api.post(`/api/maintenance/work-orders/${cancelModal.id}/cancel`, { reason: cancelReason }),
              'Work order cancelled.',
              () => setCancelModal(null)
            )
          }}>
            <h3>Cancel Work Order — {cancelModal.workOrderNumber}</h3>
            <div className="form-field">
              <label htmlFor="cancel-reason">Cancellation Reason</label>
              <textarea id="cancel-reason" rows={3} required value={cancelReason} onChange={(e) => setCancelReason(e.target.value)} />
            </div>
            <div className="mw-actions">
              <button type="submit" className="mw-btn-sm mw-btn-danger" disabled={submitting}>Confirm Cancel</button>
              <button type="button" className="secondary-button" onClick={() => setCancelModal(null)}>Close</button>
            </div>
          </form>
        </div>
      )}

      {noteModal && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={(e) => {
            e.preventDefault()
            runAction(
              () => api.post(`/api/maintenance/work-orders/${noteModal.id}/notes`, { notes: noteText }),
              'Service log note added.',
              () => setNoteModal(null)
            )
          }}>
            <h3>Add Service Note — {noteModal.workOrderNumber}</h3>
            <div className="form-field">
              <label htmlFor="service-note">Note</label>
              <textarea id="service-note" rows={3} required value={noteText} onChange={(e) => setNoteText(e.target.value)} />
            </div>
            <div className="mw-actions">
              <button type="submit" className="primary-button" disabled={submitting}>Add Note</button>
              <button type="button" className="secondary-button" onClick={() => setNoteModal(null)}>Close</button>
            </div>
          </form>
        </div>
      )}
    </section>
  )
}
