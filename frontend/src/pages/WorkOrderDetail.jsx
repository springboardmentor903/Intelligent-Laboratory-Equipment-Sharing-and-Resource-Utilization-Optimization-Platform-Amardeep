import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import api from '../api/axiosInstance'
import { useAuth } from '../context/AuthContext'
import { hasAnyRole } from '../access/roleAccess.js'
import MaintenanceTabs from '../components/MaintenanceTabs'
import DocumentUploader from '../components/DocumentUploader'
import '../styles/MaintenanceWorkflow.css'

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

export default function WorkOrderDetail() {
  const { id } = useParams()
  const { user } = useAuth()
  const roles = user?.roles || []
  const isManager = hasAnyRole(roles, ['LAB_MANAGER'])
  const isTech = hasAnyRole(roles, ['LAB_TECHNICIAN'])

  const [wo, setWo] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const [techIdInput, setTechIdInput] = useState('')
  const [expectedEndTime, setExpectedEndTime] = useState('')
  const [startPreview, setStartPreview] = useState(null)
  const [extendEndTime, setExtendEndTime] = useState('')
  const [resolutionNotes, setResolutionNotes] = useState('')
  const [cost, setCost] = useState('')
  const [cancelReason, setCancelReason] = useState('')
  const [noteText, setNoteText] = useState('')
  const [modal, setModal] = useState(null)
  const [submitting, setSubmitting] = useState(false)

  const loadDetail = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const res = await api.get(`/api/maintenance/work-orders/${id}`)
      setWo(res.data)
    } catch (err) {
      setError(extractError(err))
    } finally {
      setLoading(false)
    }
  }, [id])

  useEffect(() => {
    loadDetail()
  }, [loadDetail])

  async function runAction(fn, msg) {
    setSubmitting(true)
    setError('')
    setNotice('')
    try {
      await fn()
      setNotice(msg)
      setModal(null)
      await loadDetail()
    } catch (err) {
      setError(extractError(err))
    } finally {
      setSubmitting(false)
    }
  }

  async function openStartDialog() {
    const defaultEnd = new Date(Date.now() + 4 * 3600 * 1000).toISOString().slice(0, 16)
    setExpectedEndTime(defaultEnd)
    setModal('start')
    try {
      const res = await api.get(`/api/maintenance/work-orders/${id}/start-preview`, {
        params: { expectedEndTime: `${defaultEnd}:00` },
      })
      setStartPreview(res.data)
    } catch {
      setStartPreview(null)
    }
  }

  const isOwnTech = isTech && wo && String(wo.assignedTechnicianId) === String(user?.id)
  const canAct = isManager || isOwnTech
  const isActive = wo && wo.status !== 'COMPLETED' && wo.status !== 'CANCELLED'

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">WORK ORDER DETAIL</p>
          <h1>{wo ? wo.workOrderNumber : `Work Order #${id}`}</h1>
        </div>
        <div className="mw-header-actions">
          <Link to="/maintenance/work-orders" className="secondary-button">Back to Work Orders</Link>
        </div>
      </div>

      <MaintenanceTabs />

      {notice && <div className="mw-notice" role="status">{notice}</div>}
      {error && <div className="module-alert" role="alert">{error}</div>}

      {loading ? (
        <p role="status">Loading work order details…</p>
      ) : wo && (
        <>
          <div className="mw-cards">
            <div className="mw-stat-card">
              <div className="mw-stat-label">Status</div>
              <div className="mw-stat-value"><span className={badgeClass(wo.status)}>{wo.status}</span></div>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">Priority</div>
              <div className="mw-stat-value"><span className={badgeClass(wo.priority)}>{wo.priority}</span></div>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">Type</div>
              <div className="mw-stat-value">{wo.type}</div>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">Downtime</div>
              <div className="mw-stat-value">{wo.downtimeMinutes != null ? `${wo.downtimeMinutes} min` : '—'}</div>
            </div>
          </div>

          <div className="booking-form-card">
            <h2>{wo.title}</h2>
            <p>{wo.description || 'No description provided.'}</p>
            <div className="booking-time-grid">
              <div><strong>Equipment:</strong> {wo.equipmentName || `#${wo.equipmentId}`} {wo.assetTag ? `(${wo.assetTag})` : ''}</div>
              <div><strong>Assigned Technician:</strong> {wo.assignedTechnicianName || (wo.assignedTechnicianId ? `User #${wo.assignedTechnicianId}` : 'Unassigned')}</div>
              <div><strong>Created By:</strong> {wo.createdByName || (wo.createdBy ? `User #${wo.createdBy}` : 'System')}</div>
              <div><strong>Scheduled Date:</strong> {wo.scheduledDate || '—'}</div>
              <div><strong>Expected End:</strong> {formatDateTime(wo.expectedEndTime)}</div>
              <div><strong>Downtime Window:</strong> {formatDateTime(wo.downtimeStart)} to {formatDateTime(wo.downtimeEnd)}</div>
              <div><strong>Cost:</strong> {wo.cost != null ? wo.cost : '—'}</div>
              <div><strong>Resolution Notes:</strong> {wo.resolutionNotes || '—'}</div>
              {wo.cancellationReason && <div><strong>Cancellation Reason:</strong> {wo.cancellationReason}</div>}
            </div>

            <div className="mw-actions" style={{ marginTop: '1rem' }}>
              {isManager && isActive && (
                <button type="button" className="secondary-button" onClick={() => { setTechIdInput(wo.assignedTechnicianId || ''); setModal('assign') }}>
                  Assign Technician
                </button>
              )}
              {canAct && (wo.status === 'OPEN' || wo.status === 'ASSIGNED') && (
                <button type="button" className="primary-button" onClick={openStartDialog}>
                  Start Work Order
                </button>
              )}
              {canAct && wo.status === 'IN_PROGRESS' && (
                <>
                  <button type="button" className="secondary-button" onClick={() => {
                    setExtendEndTime(wo.expectedEndTime ? String(wo.expectedEndTime).slice(0, 16) : '')
                    setModal('extend')
                  }}>Extend End Time</button>
                  <button type="button" className="primary-button" onClick={() => {
                    setResolutionNotes(''); setCost(''); setModal('complete')
                  }}>Complete Work Order</button>
                </>
              )}
              {canAct && isActive && (
                <button type="button" className="secondary-button" onClick={() => { setNoteText(''); setModal('note') }}>
                  Add Service Note
                </button>
              )}
              {isManager && isActive && (
                <button type="button" className="mw-btn-sm mw-btn-danger" onClick={() => { setCancelReason(''); setModal('cancel') }}>
                  Cancel Work Order
                </button>
              )}
            </div>
          </div>

          <DocumentUploader
            entityType="MAINTENANCE_REPORT"
            entityId={wo.id}
            canUpload={canAct}
            canDelete={canAct}
            title="Maintenance Reports (Optional)"
          />

          <div className="booking-form-card">
            <h2>Service Log Timeline</h2>
            {wo.serviceLogs?.length ? (
              <div className="mw-timeline">
                {wo.serviceLogs.map((log) => (
                  <div key={log.id} className="mw-timeline-item">
                    <div>
                      <strong>{log.action}</strong>{' '}
                      {log.previousStatus || log.newStatus ? `(${log.previousStatus || '—'} → ${log.newStatus || '—'})` : ''}
                    </div>
                    <small>{log.actorName || (log.actorId ? `User #${log.actorId}` : 'System')} • {formatDateTime(log.createdAt)}</small>
                    {log.notes && <p style={{ margin: '0.25rem 0 0' }}>{log.notes}</p>}
                  </div>
                ))}
              </div>
            ) : (
              <p>No service log entries yet.</p>
            )}
          </div>
        </>
      )}

      {modal === 'assign' && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={(e) => {
            e.preventDefault()
            runAction(() => api.post(`/api/maintenance/work-orders/${id}/assign`, { technicianId: Number(techIdInput) }), 'Technician assigned.')
          }}>
            <h3>Assign Technician</h3>
            <div className="form-field">
              <label htmlFor="detail-tech-id">Technician User ID</label>
              <input id="detail-tech-id" type="number" required value={techIdInput} onChange={(e) => setTechIdInput(e.target.value)} />
            </div>
            <div className="mw-actions">
              <button type="submit" className="primary-button" disabled={submitting}>Assign</button>
              <button type="button" className="secondary-button" onClick={() => setModal(null)}>Close</button>
            </div>
          </form>
        </div>
      )}

      {modal === 'start' && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={(e) => {
            e.preventDefault()
            runAction(
              () => api.post(`/api/maintenance/work-orders/${id}/start`, {
                expectedEndTime: expectedEndTime ? `${expectedEndTime}:00` : null,
              }),
              'Work order started.'
            )
          }}>
            <h3>Start Work Order</h3>
            <div className="form-field">
              <label htmlFor="detail-start-end">Expected End Time</label>
              <input id="detail-start-end" type="datetime-local" required value={expectedEndTime} onChange={(e) => setExpectedEndTime(e.target.value)} />
            </div>
            {startPreview && (
              <div className="module-alert" style={{ background: '#fffbeb', borderColor: '#fde68a', color: '#92400e' }}>
                <strong>Impact Preview:</strong> {startPreview.affectedBookingCount} overlapping booking(s) will be cancelled.
              </div>
            )}
            <div className="mw-actions">
              <button type="submit" className="primary-button" disabled={submitting}>Start</button>
              <button type="button" className="secondary-button" onClick={() => setModal(null)}>Close</button>
            </div>
          </form>
        </div>
      )}

      {modal === 'extend' && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={(e) => {
            e.preventDefault()
            runAction(
              () => api.post(`/api/maintenance/work-orders/${id}/extend`, {
                expectedEndTime: extendEndTime ? `${extendEndTime}:00` : null,
              }),
              'Expected completion time extended.'
            )
          }}>
            <h3>Extend Work Order</h3>
            <div className="form-field">
              <label htmlFor="detail-extend-end">New Expected End Time</label>
              <input id="detail-extend-end" type="datetime-local" required value={extendEndTime} onChange={(e) => setExtendEndTime(e.target.value)} />
            </div>
            <div className="mw-actions">
              <button type="submit" className="primary-button" disabled={submitting}>Save</button>
              <button type="button" className="secondary-button" onClick={() => setModal(null)}>Close</button>
            </div>
          </form>
        </div>
      )}

      {modal === 'complete' && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={(e) => {
            e.preventDefault()
            runAction(
              () => api.post(`/api/maintenance/work-orders/${id}/complete`, {
                resolutionNotes,
                cost: cost !== '' ? cost : null,
              }),
              'Work order completed.'
            )
          }}>
            <h3>Complete Work Order</h3>
            <div className="form-field">
              <label htmlFor="detail-complete-notes">Resolution Notes</label>
              <textarea id="detail-complete-notes" rows={3} required value={resolutionNotes} onChange={(e) => setResolutionNotes(e.target.value)} />
            </div>
            <div className="form-field">
              <label htmlFor="detail-complete-cost">Cost (optional)</label>
              <input id="detail-complete-cost" type="number" step="0.01" min="0" value={cost} onChange={(e) => setCost(e.target.value)} />
            </div>
            <div className="mw-actions">
              <button type="submit" className="primary-button" disabled={submitting}>Complete</button>
              <button type="button" className="secondary-button" onClick={() => setModal(null)}>Close</button>
            </div>
          </form>
        </div>
      )}

      {modal === 'note' && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={(e) => {
            e.preventDefault()
            runAction(() => api.post(`/api/maintenance/work-orders/${id}/notes`, { notes: noteText }), 'Service note added.')
          }}>
            <h3>Add Service Note</h3>
            <div className="form-field">
              <label htmlFor="detail-note">Note</label>
              <textarea id="detail-note" rows={3} required value={noteText} onChange={(e) => setNoteText(e.target.value)} />
            </div>
            <div className="mw-actions">
              <button type="submit" className="primary-button" disabled={submitting}>Add Note</button>
              <button type="button" className="secondary-button" onClick={() => setModal(null)}>Close</button>
            </div>
          </form>
        </div>
      )}

      {modal === 'cancel' && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={(e) => {
            e.preventDefault()
            runAction(() => api.post(`/api/maintenance/work-orders/${id}/cancel`, { reason: cancelReason }), 'Work order cancelled.')
          }}>
            <h3>Cancel Work Order</h3>
            <div className="form-field">
              <label htmlFor="detail-cancel-reason">Cancellation Reason</label>
              <textarea id="detail-cancel-reason" rows={3} required value={cancelReason} onChange={(e) => setCancelReason(e.target.value)} />
            </div>
            <div className="mw-actions">
              <button type="submit" className="mw-btn-sm mw-btn-danger" disabled={submitting}>Confirm Cancel</button>
              <button type="button" className="secondary-button" onClick={() => setModal(null)}>Close</button>
            </div>
          </form>
        </div>
      )}
    </section>
  )
}
