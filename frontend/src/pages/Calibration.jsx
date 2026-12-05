import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api from '../api/axiosInstance'
import { useAuth } from '../context/AuthContext'
import { hasAnyRole } from '../access/roleAccess.js'
import MaintenanceTabs from '../components/MaintenanceTabs'
import DocumentUploader from '../components/DocumentUploader'
import '../styles/MaintenanceWorkflow.css'

const STATES = ['', 'VALID', 'DUE_SOON', 'EXPIRED', 'NONE']

function stateBadge(state) {
  switch (state) {
    case 'VALID': return 'mw-badge mw-badge-completed'
    case 'DUE_SOON': return 'mw-badge mw-badge-in_progress'
    case 'EXPIRED': return 'mw-badge mw-badge-cancelled'
    default: return 'mw-badge'
  }
}

function extractError(err) {
  return err?.response?.data?.message || err?.response?.data?.error || err?.message || 'Unable to load calibration data.'
}

export default function Calibration() {
  const { user } = useAuth()
  const roles = user?.roles || []
  const isManager = hasAnyRole(roles, ['LAB_MANAGER'])
  const canUploadCert = hasAnyRole(roles, ['LAB_TECHNICIAN', 'LAB_MANAGER', 'INSTITUTION_ADMIN'])

  const [rows, setRows] = useState([])
  const [reminders, setReminders] = useState([])
  const [departments, setDepartments] = useState([])
  const [stateFilter, setStateFilter] = useState('')
  const [departmentId, setDepartmentId] = useState('')
  const [keyword, setKeyword] = useState('')
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(1)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [certModal, setCertModal] = useState(null)
  const [creatingWoFor, setCreatingWoFor] = useState(null)

  const loadData = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const params = { page, size: 10 }
      if (stateFilter) params.state = stateFilter
      if (departmentId) params.departmentId = departmentId
      if (keyword.trim()) params.keyword = keyword.trim()

      const [overviewRes, remindersRes] = await Promise.all([
        api.get('/api/calibration/overview', { params }),
        api.get('/api/calibration/reminders'),
      ])

      const overview = overviewRes.data || {}
      setRows(Array.isArray(overview.content) ? overview.content : [])
      setTotalPages(overview.totalPages || 1)
      setReminders(Array.isArray(remindersRes.data) ? remindersRes.data : [])
    } catch (err) {
      setError(extractError(err))
    } finally {
      setLoading(false)
    }
  }, [page, stateFilter, departmentId, keyword])

  useEffect(() => {
    loadData()
  }, [loadData])

  useEffect(() => {
    api.get('/api/departments')
      .then((res) => setDepartments(Array.isArray(res.data) ? res.data : []))
      .catch(() => {})
  }, [])

  async function createCalibrationWorkOrder(equipmentId) {
    setCreatingWoFor(equipmentId)
    setError('')
    setNotice('')
    try {
      const res = await api.post(`/api/calibration/equipment/${equipmentId}/work-order`)
      setNotice(`Calibration work order ${res.data?.workOrderNumber || ''} created.`)
      await loadData()
    } catch (err) {
      setError(extractError(err))
    } finally {
      setCreatingWoFor(null)
    }
  }

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">CALIBRATION &amp; COMPLIANCE</p>
          <h1>Calibration Tracking &amp; Renewal Reminders</h1>
        </div>
      </div>

      <MaintenanceTabs />

      {notice && <div className="mw-notice" role="status">{notice}</div>}
      {error && <div className="module-alert" role="alert">{error}</div>}

      <div className="booking-form-card">
        <h2 style={{ marginTop: 0 }}>Renewal Reminders ({reminders.length})</h2>
        {reminders.length === 0 ? (
          <p style={{ margin: 0, color: '#64748b' }}>No equipment is currently due soon or expired for calibration.</p>
        ) : (
          <div className="mw-table-wrap">
            <table className="mw-table">
              <thead>
                <tr>
                  <th>Equipment</th>
                  <th>Department</th>
                  <th>Next Due Date</th>
                  <th>Urgency</th>
                  <th>State</th>
                  <th>Calibration Work Order</th>
                </tr>
              </thead>
              <tbody>
                {reminders.map((r) => (
                  <tr key={r.equipmentId}>
                    <td>
                      <strong>{r.equipmentName}</strong> {r.assetTag ? `(${r.assetTag})` : ''}
                    </td>
                    <td>{r.departmentName}</td>
                    <td>{r.nextDueDate || '—'}</td>
                    <td>
                      {r.daysUntilDue == null
                        ? '—'
                        : r.daysUntilDue < 0
                          ? `${Math.abs(r.daysUntilDue)} day(s) overdue`
                          : `Due in ${r.daysUntilDue} day(s)`}
                    </td>
                    <td><span className={stateBadge(r.calibrationState)}>{r.calibrationState}</span></td>
                    <td>
                      {r.activeCalibrationWorkOrderId ? (
                        <Link to={`/maintenance/work-orders/${r.activeCalibrationWorkOrderId}`}>
                          {r.activeCalibrationWorkOrderNumber || `WO #${r.activeCalibrationWorkOrderId}`}
                        </Link>
                      ) : isManager ? (
                        <button
                          type="button"
                          className="mw-btn-sm mw-btn-primary"
                          disabled={creatingWoFor === r.equipmentId}
                          onClick={() => createCalibrationWorkOrder(r.equipmentId)}
                        >
                          {creatingWoFor === r.equipmentId ? 'Creating…' : 'Create Calibration WO'}
                        </button>
                      ) : (
                        'None'
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <div className="mw-filters">
        <div className="form-field">
          <label htmlFor="cal-state">Calibration State</label>
          <select id="cal-state" value={stateFilter} onChange={(e) => { setStateFilter(e.target.value); setPage(0) }}>
            {STATES.map((s) => <option key={s || 'all'} value={s}>{s || 'All states'}</option>)}
          </select>
        </div>
        <div className="form-field">
          <label htmlFor="cal-dept">Department</label>
          <select id="cal-dept" value={departmentId} onChange={(e) => { setDepartmentId(e.target.value); setPage(0) }}>
            <option value="">All departments</option>
            {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
          </select>
        </div>
        <div className="form-field">
          <label htmlFor="cal-kw">Search Equipment</label>
          <input
            id="cal-kw"
            placeholder="Name or asset tag…"
            value={keyword}
            onChange={(e) => { setKeyword(e.target.value); setPage(0) }}
          />
        </div>
      </div>

      <div className="mw-table-wrap">
        {loading ? (
          <div style={{ padding: '1rem' }} role="status">Loading calibration overview…</div>
        ) : rows.length === 0 ? (
          <div style={{ padding: '1rem' }}>No equipment matches the current filters.</div>
        ) : (
          <table className="mw-table">
            <thead>
              <tr>
                <th>Equipment</th>
                <th>Department</th>
                <th>Last Calibration</th>
                <th>Next Due</th>
                <th>Days Remaining</th>
                <th>State</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((r) => (
                <tr key={r.equipmentId}>
                  <td>
                    <div><strong>{r.equipmentName}</strong></div>
                    <small>{r.assetTag || '—'}</small>
                  </td>
                  <td>{r.departmentName}</td>
                  <td>{r.latestCalibrationDate || '—'}</td>
                  <td>{r.nextDueDate || '—'}</td>
                  <td>{r.daysUntilDue != null ? `${r.daysUntilDue} day(s)` : '—'}</td>
                  <td><span className={stateBadge(r.calibrationState)}>{r.calibrationState}</span></td>
                  <td>
                    <div className="mw-actions">
                      {r.latestCalibrationId && (
                        <button type="button" className="mw-btn-sm" onClick={() => setCertModal(r)}>
                          Certificate
                        </button>
                      )}
                      {r.activeCalibrationWorkOrderId ? (
                        <Link className="mw-btn-sm" to={`/maintenance/work-orders/${r.activeCalibrationWorkOrderId}`}>
                          {r.activeCalibrationWorkOrderNumber}
                        </Link>
                      ) : isManager && (r.calibrationState === 'DUE_SOON' || r.calibrationState === 'EXPIRED' || r.calibrationState === 'NONE') ? (
                        <button
                          type="button"
                          className="mw-btn-sm mw-btn-primary"
                          disabled={creatingWoFor === r.equipmentId}
                          onClick={() => createCalibrationWorkOrder(r.equipmentId)}
                        >
                          Create WO
                        </button>
                      ) : null}
                    </div>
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
        <span>Page {page + 1} of {totalPages}</span>
        <button type="button" className="secondary-button" disabled={page + 1 >= totalPages} onClick={() => setPage((p) => p + 1)}>
          Next
        </button>
      </div>

      {certModal && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <div className="mw-modal">
            <h3>Calibration Certificate — {certModal.equipmentName}</h3>
            <p style={{ margin: 0 }}>
              Latest calibration: {certModal.latestCalibrationDate} ({certModal.latestResult || '—'})
            </p>
            <DocumentUploader
              entityType="CALIBRATION_CERTIFICATE"
              entityId={certModal.latestCalibrationId}
              canUpload={canUploadCert}
              canDelete={canUploadCert}
              title="Certificate File"
            />
            <div className="mw-actions">
              <button type="button" className="secondary-button" onClick={() => setCertModal(null)}>Close</button>
            </div>
          </div>
        </div>
      )}
    </section>
  )
}
