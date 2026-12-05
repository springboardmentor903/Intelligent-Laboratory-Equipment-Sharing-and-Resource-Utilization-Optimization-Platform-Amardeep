import { useCallback, useEffect, useState } from 'react'
import api from '../api/axiosInstance'
import { useAuth } from '../context/AuthContext'
import { hasAnyRole } from '../access/roleAccess.js'
import MaintenanceTabs from '../components/MaintenanceTabs'
import '../styles/MaintenanceWorkflow.css'

function badgeClass(value) {
  return `mw-badge mw-badge-${String(value || '').toLowerCase()}`
}

function extractError(err) {
  return err?.response?.data?.message || err?.response?.data?.error || err?.message || 'Request failed.'
}

export default function PreventiveSchedules() {
  const { user } = useAuth()
  const isManager = hasAnyRole(user?.roles || [], ['LAB_MANAGER'])

  const [schedules, setSchedules] = useState([])
  const [equipment, setEquipment] = useState([])
  const [equipmentFilter, setEquipmentFilter] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const [modalOpen, setModalOpen] = useState(false)
  const [editing, setEditing] = useState(null)
  const [form, setForm] = useState({
    equipmentId: '',
    title: '',
    description: '',
    repeatPeriodDays: '30',
    nextDueDate: '',
  })
  const [submitting, setSubmitting] = useState(false)

  const loadSchedules = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const params = equipmentFilter ? { equipmentId: equipmentFilter } : {}
      const res = await api.get('/api/maintenance/schedules', { params })
      setSchedules(Array.isArray(res.data) ? res.data : [])
    } catch (err) {
      setError(extractError(err))
    } finally {
      setLoading(false)
    }
  }, [equipmentFilter])

  useEffect(() => {
    loadSchedules()
  }, [loadSchedules])

  useEffect(() => {
    api.get('/api/equipment')
      .then((res) => setEquipment(Array.isArray(res.data) ? res.data : []))
      .catch(() => {})
  }, [])

  function openCreate() {
    setEditing(null)
    setForm({
      equipmentId: '',
      title: '',
      description: '',
      repeatPeriodDays: '30',
      nextDueDate: new Date(Date.now() + 7 * 86400 * 1000).toISOString().slice(0, 10),
    })
    setModalOpen(true)
  }

  function openEdit(schedule) {
    setEditing(schedule)
    setForm({
      equipmentId: String(schedule.equipmentId),
      title: schedule.title || '',
      description: schedule.description || '',
      repeatPeriodDays: String(schedule.repeatPeriodDays || 30),
      nextDueDate: schedule.nextDueDate || '',
    })
    setModalOpen(true)
  }

  async function handleSave(e) {
    e.preventDefault()
    setSubmitting(true)
    setError('')
    setNotice('')
    try {
      const payload = {
        equipmentId: Number(form.equipmentId),
        title: form.title,
        description: form.description,
        repeatPeriodDays: Number(form.repeatPeriodDays),
        nextDueDate: form.nextDueDate || null,
      }
      if (editing) {
        await api.put(`/api/maintenance/schedules/${editing.id}`, payload)
        setNotice('Preventive schedule updated.')
      } else {
        await api.post('/api/maintenance/schedules', payload)
        setNotice('Preventive schedule created.')
      }
      setModalOpen(false)
      await loadSchedules()
    } catch (err) {
      setError(extractError(err))
    } finally {
      setSubmitting(false)
    }
  }

  async function toggleActive(schedule) {
    setError('')
    setNotice('')
    try {
      const action = schedule.active ? 'deactivate' : 'activate'
      await api.patch(`/api/maintenance/schedules/${schedule.id}/${action}`)
      setNotice(`Schedule ${schedule.active ? 'deactivated' : 'activated'}.`)
      await loadSchedules()
    } catch (err) {
      setError(extractError(err))
    }
  }

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">PREVENTIVE MAINTENANCE</p>
          <h1>Preventive Schedules</h1>
        </div>
        {isManager && (
          <div className="mw-header-actions">
            <button type="button" className="primary-button" onClick={openCreate}>
              Add Schedule
            </button>
          </div>
        )}
      </div>

      <MaintenanceTabs />

      {notice && <div className="mw-notice" role="status">{notice}</div>}
      {error && <div className="module-alert" role="alert">{error}</div>}

      <div className="mw-filters">
        <div className="form-field">
          <label htmlFor="sched-eq-filter">Filter by Equipment</label>
          <select id="sched-eq-filter" value={equipmentFilter} onChange={(e) => setEquipmentFilter(e.target.value)}>
            <option value="">All equipment</option>
            {equipment.map((eq) => <option key={eq.id} value={eq.id}>{eq.name} ({eq.assetTag})</option>)}
          </select>
        </div>
      </div>

      <div className="mw-table-wrap">
        {loading ? (
          <div style={{ padding: '1rem' }} role="status">Loading preventive schedules…</div>
        ) : schedules.length === 0 ? (
          <div style={{ padding: '1rem' }}>No preventive schedules found.</div>
        ) : (
          <table className="mw-table">
            <thead>
              <tr>
                <th>Title</th>
                <th>Equipment</th>
                <th>Interval</th>
                <th>Last Completed</th>
                <th>Next Due</th>
                <th>Due Status</th>
                <th>Active</th>
                {isManager && <th>Actions</th>}
              </tr>
            </thead>
            <tbody>
              {schedules.map((s) => (
                <tr key={s.id}>
                  <td>
                    <div><strong>{s.title}</strong></div>
                    {s.description && <small>{s.description}</small>}
                  </td>
                  <td>{s.equipmentName || `#${s.equipmentId}`} {s.assetTag ? `(${s.assetTag})` : ''}</td>
                  <td>Every {s.repeatPeriodDays} day(s)</td>
                  <td>{s.lastCompletedDate || '—'}</td>
                  <td>{s.nextDueDate || '—'}</td>
                  <td><span className={badgeClass(s.scheduleStatus)}>{s.scheduleStatus || 'OK'}</span></td>
                  <td>{s.active ? 'Active' : 'Paused'}</td>
                  {isManager && (
                    <td>
                      <div className="mw-actions">
                        <button type="button" className="mw-btn-sm" onClick={() => openEdit(s)}>Edit</button>
                        <button type="button" className="mw-btn-sm" onClick={() => toggleActive(s)}>
                          {s.active ? 'Deactivate' : 'Activate'}
                        </button>
                      </div>
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      {modalOpen && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={handleSave}>
            <h3>{editing ? 'Edit Preventive Schedule' : 'Add Preventive Schedule'}</h3>
            {!editing && (
              <div className="form-field">
                <label htmlFor="sched-eq">Equipment</label>
                <select id="sched-eq" required value={form.equipmentId} onChange={(e) => setForm({ ...form, equipmentId: e.target.value })}>
                  <option value="">Select equipment…</option>
                  {equipment.map((eq) => <option key={eq.id} value={eq.id}>{eq.name} ({eq.assetTag})</option>)}
                </select>
              </div>
            )}
            <div className="form-field">
              <label htmlFor="sched-title">Title</label>
              <input id="sched-title" required maxLength={150} value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} />
            </div>
            <div className="form-field">
              <label htmlFor="sched-desc">Description</label>
              <textarea id="sched-desc" rows={3} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
            </div>
            <div className="booking-time-grid">
              <div className="form-field">
                <label htmlFor="sched-days">Repeat Period (days)</label>
                <input id="sched-days" type="number" min="1" required value={form.repeatPeriodDays} onChange={(e) => setForm({ ...form, repeatPeriodDays: e.target.value })} />
              </div>
              <div className="form-field">
                <label htmlFor="sched-due">Next Due Date</label>
                <input id="sched-due" type="date" required value={form.nextDueDate} onChange={(e) => setForm({ ...form, nextDueDate: e.target.value })} />
              </div>
            </div>
            <div className="mw-actions">
              <button type="submit" className="primary-button" disabled={submitting}>Save Schedule</button>
              <button type="button" className="secondary-button" onClick={() => setModalOpen(false)}>Cancel</button>
            </div>
          </form>
        </div>
      )}
    </section>
  )
}
