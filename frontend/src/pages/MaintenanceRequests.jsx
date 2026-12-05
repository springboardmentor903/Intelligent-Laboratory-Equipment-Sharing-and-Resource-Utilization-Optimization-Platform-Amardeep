import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api from '../api/axiosInstance'
import { useAuth } from '../context/AuthContext'
import { hasAnyRole } from '../access/roleAccess.js'
import MaintenanceTabs from '../components/MaintenanceTabs'
import '../styles/MaintenanceWorkflow.css'

const STATUSES = ['', 'PENDING', 'APPROVED', 'REJECTED']
const PRIORITIES = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL']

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

export default function MaintenanceRequests() {
  const { user } = useAuth()
  const roles = user?.roles || []
  const isManager = hasAnyRole(roles, ['LAB_MANAGER'])
  const isReviewerView = hasAnyRole(roles, ['LAB_MANAGER', 'INSTITUTION_ADMIN'])
  const canSubmit = hasAnyRole(roles, ['RESEARCHER_STUDENT', 'DEPARTMENT_HEAD', 'LAB_TECHNICIAN'])

  const [viewMode, setViewMode] = useState(isReviewerView ? 'institution' : 'my')
  const [requests, setRequests] = useState([])
  const [equipment, setEquipment] = useState([])
  const [status, setStatus] = useState('')
  const [priority, setPriority] = useState('')
  const [equipmentId, setEquipmentId] = useState('')
  const [page, setPage] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  // Submit form
  const [showCreate, setShowCreate] = useState(false)
  const [form, setForm] = useState({ equipmentId: '', title: '', description: '', priority: 'MEDIUM' })

  // Review modal
  const [reviewModal, setReviewModal] = useState(null) // { req, action: 'approve'|'reject' }
  const [remarks, setRemarks] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const loadRequests = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const endpoint = viewMode === 'institution' ? '/api/maintenance/requests' : '/api/maintenance/requests/my'
      const params = { page, size: 10 }
      if (status) params.status = status
      if (priority) params.priority = priority
      if (equipmentId) params.equipmentId = equipmentId
      const res = await api.get(endpoint, { params })
      setRequests(Array.isArray(res.data) ? res.data : [])
    } catch (err) {
      setError(extractError(err))
    } finally {
      setLoading(false)
    }
  }, [viewMode, page, status, priority, equipmentId])

  useEffect(() => {
    loadRequests()
  }, [loadRequests])

  useEffect(() => {
    api.get('/api/equipment')
      .then((res) => setEquipment(Array.isArray(res.data) ? res.data : []))
      .catch(() => {})
  }, [])

  async function handleCreate(e) {
    e.preventDefault()
    setSubmitting(true)
    setError('')
    setNotice('')
    try {
      await api.post('/api/maintenance/requests', {
        equipmentId: Number(form.equipmentId),
        title: form.title,
        description: form.description,
        priority: form.priority,
      })
      setNotice('Maintenance request submitted.')
      setShowCreate(false)
      setForm({ equipmentId: '', title: '', description: '', priority: 'MEDIUM' })
      setViewMode('my')
      await loadRequests()
    } catch (err) {
      setError(extractError(err))
    } finally {
      setSubmitting(false)
    }
  }

  async function handleReview(e) {
    e.preventDefault()
    if (!reviewModal) return
    setSubmitting(true)
    setError('')
    setNotice('')
    try {
      const { req, action } = reviewModal
      await api.post(`/api/maintenance/requests/${req.id}/${action}`, { remarks })
      setNotice(action === 'approve' ? 'Request approved and corrective work order created.' : 'Request rejected.')
      setReviewModal(null)
      setRemarks('')
      await loadRequests()
    } catch (err) {
      setError(extractError(err))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">MAINTENANCE WORKFLOW</p>
          <h1>Maintenance Requests</h1>
        </div>
        <div className="mw-header-actions">
          {canSubmit && (
            <button type="button" className="primary-button" onClick={() => setShowCreate((v) => !v)}>
              {showCreate ? 'Close Form' : 'Report a Problem'}
            </button>
          )}
        </div>
      </div>

      <MaintenanceTabs />

      {notice && <div className="mw-notice" role="status">{notice}</div>}
      {error && <div className="module-alert" role="alert">{error}</div>}

      {showCreate && canSubmit && (
        <form className="booking-form-card" onSubmit={handleCreate}>
          <h2>Report an Equipment Problem</h2>
          <div className="booking-time-grid">
            <div className="form-field">
              <label htmlFor="req-eq">Equipment</label>
              <select id="req-eq" required value={form.equipmentId} onChange={(e) => setForm({ ...form, equipmentId: e.target.value })}>
                <option value="">Select equipment…</option>
                {equipment.map((eq) => (
                  <option key={eq.id} value={eq.id}>{eq.name} ({eq.assetTag})</option>
                ))}
              </select>
            </div>
            <div className="form-field">
              <label htmlFor="req-priority">Priority</label>
              <select id="req-priority" value={form.priority} onChange={(e) => setForm({ ...form, priority: e.target.value })}>
                {PRIORITIES.map((p) => <option key={p} value={p}>{p}</option>)}
              </select>
            </div>
          </div>
          <div className="form-field">
            <label htmlFor="req-title">Title</label>
            <input id="req-title" required maxLength={150} value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} placeholder="Brief summary of the issue" />
          </div>
          <div className="form-field">
            <label htmlFor="req-desc">Description</label>
            <textarea id="req-desc" required rows={3} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} placeholder="Describe symptoms, error codes, or safety concerns" />
          </div>
          <div className="mw-actions">
            <button type="submit" className="primary-button" disabled={submitting}>Submit Request</button>
            <button type="button" className="secondary-button" onClick={() => setShowCreate(false)}>Cancel</button>
          </div>
        </form>
      )}

      <div className="mw-filters">
        {isReviewerView && canSubmit && (
          <div className="form-field">
            <label htmlFor="req-scope">View</label>
            <select id="req-scope" value={viewMode} onChange={(e) => { setViewMode(e.target.value); setPage(0) }}>
              <option value="institution">Institution Queue</option>
              <option value="my">My Submitted Requests</option>
            </select>
          </div>
        )}
        <div className="form-field">
          <label htmlFor="req-status">Status</label>
          <select id="req-status" value={status} onChange={(e) => { setStatus(e.target.value); setPage(0) }}>
            {STATUSES.map((s) => <option key={s || 'all'} value={s}>{s || 'All statuses'}</option>)}
          </select>
        </div>
        <div className="form-field">
          <label htmlFor="req-prio">Priority</label>
          <select id="req-prio" value={priority} onChange={(e) => { setPriority(e.target.value); setPage(0) }}>
            <option value="">All priorities</option>
            {PRIORITIES.map((p) => <option key={p} value={p}>{p}</option>)}
          </select>
        </div>
        <div className="form-field">
          <label htmlFor="req-filter-eq">Equipment</label>
          <select id="req-filter-eq" value={equipmentId} onChange={(e) => { setEquipmentId(e.target.value); setPage(0) }}>
            <option value="">All equipment</option>
            {equipment.map((eq) => <option key={eq.id} value={eq.id}>{eq.name}</option>)}
          </select>
        </div>
      </div>

      <div className="mw-table-wrap">
        {loading ? (
          <div style={{ padding: '1rem' }} role="status">Loading maintenance requests…</div>
        ) : requests.length === 0 ? (
          <div style={{ padding: '1rem' }}>No maintenance requests found.</div>
        ) : (
          <table className="mw-table">
            <thead>
              <tr>
                <th>Title &amp; Description</th>
                <th>Equipment</th>
                <th>Requester</th>
                <th>Priority</th>
                <th>Status</th>
                <th>Review / Work Order</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {requests.map((req) => (
                <tr key={req.id}>
                  <td>
                    <div><strong>{req.title}</strong></div>
                    <small>{req.description}</small>
                  </td>
                  <td>{req.equipmentName || `#${req.equipmentId}`} {req.assetTag ? `(${req.assetTag})` : ''}</td>
                  <td>
                    <div>{req.requesterName || `User #${req.requestedBy}`}</div>
                    <small>{formatDateTime(req.createdAt)}</small>
                  </td>
                  <td><span className={badgeClass(req.priority)}>{req.priority}</span></td>
                  <td><span className={badgeClass(req.status)}>{req.status}</span></td>
                  <td>
                    {req.reviewRemarks && <div>{req.reviewRemarks}</div>}
                    {req.workOrderId && (
                      <Link to={`/maintenance/work-orders/${req.workOrderId}`}>View Work Order #{req.workOrderId}</Link>
                    )}
                    {!req.reviewRemarks && !req.workOrderId && '—'}
                  </td>
                  <td>
                    {isManager && req.status === 'PENDING' ? (
                      <div className="mw-actions">
                        <button type="button" className="mw-btn-sm mw-btn-primary" onClick={() => { setReviewModal({ req, action: 'approve' }); setRemarks('') }}>
                          Approve
                        </button>
                        <button type="button" className="mw-btn-sm mw-btn-danger" onClick={() => { setReviewModal({ req, action: 'reject' }); setRemarks('') }}>
                          Reject
                        </button>
                      </div>
                    ) : '—'}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      <div className="mw-pagination">
        <button type="button" className="secondary-button" disabled={page === 0} onClick={() => setPage((p) => Math.max(0, p - 1))}>
          Previous
        </button>
        <span>Page {page + 1}</span>
        <button type="button" className="secondary-button" disabled={requests.length < 10} onClick={() => setPage((p) => p + 1)}>
          Next
        </button>
      </div>

      {reviewModal && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={handleReview}>
            <h3>{reviewModal.action === 'approve' ? 'Approve Request' : 'Reject Request'} — {reviewModal.req.title}</h3>
            <div className="form-field">
              <label htmlFor="review-remarks">
                Remarks {reviewModal.action === 'reject' ? '(required)' : '(optional)'}
              </label>
              <textarea
                id="review-remarks"
                rows={3}
                required={reviewModal.action === 'reject'}
                value={remarks}
                onChange={(e) => setRemarks(e.target.value)}
              />
            </div>
            <div className="mw-actions">
              <button
                type="submit"
                className={reviewModal.action === 'approve' ? 'primary-button' : 'mw-btn-sm mw-btn-danger'}
                disabled={submitting}
              >
                {reviewModal.action === 'approve' ? 'Approve & Create Work Order' : 'Confirm Reject'}
              </button>
              <button type="button" className="secondary-button" onClick={() => setReviewModal(null)}>Cancel</button>
            </div>
          </form>
        </div>
      )}
    </section>
  )
}
