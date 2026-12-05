import { useCallback, useEffect, useState } from 'react'
import api from '../api/axiosInstance'
import { useAuth } from '../context/AuthContext'
import { hasAnyRole } from '../access/roleAccess.js'
import BillingTabs from '../components/BillingTabs'
import '../styles/MaintenanceWorkflow.css'

function money(val) {
  return val == null ? '—' : `$${Number(val).toFixed(2)}`
}

function statusBadge(status) {
  switch (status) {
    case 'OK': return 'mw-badge mw-badge-completed'
    case 'WARNING': return 'mw-badge mw-badge-in_progress'
    case 'EXCEEDED': return 'mw-badge mw-badge-cancelled'
    default: return 'mw-badge'
  }
}

export default function Budgets() {
  const { user } = useAuth()
  const isInstAdmin = hasAnyRole(user?.roles || [], ['INSTITUTION_ADMIN'])

  const [fiscalYear, setFiscalYear] = useState(new Date().getFullYear())
  const [budgets, setBudgets] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const [modalBudget, setModalBudget] = useState(null)
  const [allocatedAmount, setAllocatedAmount] = useState('')
  const [notes, setNotes] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const res = await api.get('/api/billing/budgets', { params: { fiscalYear } })
      setBudgets(Array.isArray(res.data) ? res.data : [])
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to load budgets.')
    } finally {
      setLoading(false)
    }
  }, [fiscalYear])

  useEffect(() => {
    load()
  }, [load])

  function openSetBudget(b) {
    setModalBudget(b)
    setAllocatedAmount(b.allocatedAmount != null ? String(b.allocatedAmount) : '')
    setNotes(b.notes || '')
  }

  async function handleSave(e) {
    e.preventDefault()
    setSubmitting(true)
    setError('')
    setNotice('')
    try {
      if (modalBudget.id) {
        await api.put(`/api/billing/budgets/${modalBudget.id}`, {
          allocatedAmount: Number(allocatedAmount),
          notes,
        })
        setNotice(`Budget updated for ${modalBudget.departmentName}.`)
      } else {
        await api.post('/api/billing/budgets', {
          departmentId: modalBudget.departmentId,
          fiscalYear,
          allocatedAmount: Number(allocatedAmount),
          notes,
        })
        setNotice(`Budget created for ${modalBudget.departmentName}.`)
      }
      setModalBudget(null)
      await load()
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Failed to save budget.')
    } finally {
      setSubmitting(false)
    }
  }

  const years = [fiscalYear - 1, fiscalYear, fiscalYear + 1]

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">COST &amp; BILLING</p>
          <h1>Department Budgets</h1>
        </div>
      </div>

      <BillingTabs />

      {notice && <div className="mw-notice" role="status">{notice}</div>}
      {error && <div className="module-alert" role="alert">{error}</div>}

      <div className="mw-filters">
        <div className="form-field">
          <label htmlFor="budget-fy">Fiscal Year</label>
          <select id="budget-fy" value={fiscalYear} onChange={(e) => setFiscalYear(Number(e.target.value))}>
            {years.map((y) => <option key={y} value={y}>FY {y}</option>)}
          </select>
        </div>
      </div>

      <div className="mw-table-wrap">
        {loading ? (
          <div style={{ padding: '1rem' }} role="status">Loading budgets…</div>
        ) : budgets.length === 0 ? (
          <div style={{ padding: '1rem' }}>No departments found for this institution.</div>
        ) : (
          <table className="mw-table">
            <thead>
              <tr>
                <th>Department</th>
                <th>Allocated</th>
                <th>Spent</th>
                <th>Remaining</th>
                <th>Utilization</th>
                <th>Status</th>
                {isInstAdmin && <th>Action</th>}
              </tr>
            </thead>
            <tbody>
              {budgets.map((b) => (
                <tr key={b.departmentId}>
                  <td>
                    <div><strong>{b.departmentName}</strong></div>
                    <small>{b.fiscalYearStart} to {b.fiscalYearEnd}</small>
                  </td>
                  <td>{b.status === 'NO_BUDGET' ? 'No budget set' : money(b.allocatedAmount)}</td>
                  <td>{money(b.spentAmount)}</td>
                  <td>{b.status === 'NO_BUDGET' ? '—' : money(b.remainingAmount)}</td>
                  <td style={{ minWidth: '140px' }}>
                    {b.status === 'NO_BUDGET' ? (
                      <small style={{ color: '#64748b' }}>Set a budget to track utilization</small>
                    ) : (
                      <>
                        <div style={{ background: '#e2e8f0', borderRadius: '999px', height: '8px', overflow: 'hidden' }}>
                          <div style={{
                            width: `${Math.min(100, b.utilizationPercent || 0)}%`,
                            height: '100%',
                            background: b.status === 'EXCEEDED' ? '#dc2626' : b.status === 'WARNING' ? '#d97706' : '#16a34a',
                          }} />
                        </div>
                        <small>{Number(b.utilizationPercent || 0).toFixed(1)}%</small>
                      </>
                    )}
                  </td>
                  <td><span className={statusBadge(b.status)}>{b.status}</span></td>
                  {isInstAdmin && (
                    <td>
                      <button type="button" className="mw-btn-sm mw-btn-primary" onClick={() => openSetBudget(b)}>
                        {b.id ? 'Update Budget' : 'Set Budget'}
                      </button>
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      {modalBudget && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={handleSave}>
            <h3>{modalBudget.id ? 'Update' : 'Set'} Budget — {modalBudget.departmentName} (FY {fiscalYear})</h3>
            <div className="form-field">
              <label htmlFor="b-amount">Allocated Amount ($) *</label>
              <input id="b-amount" type="number" step="0.01" min="0" required value={allocatedAmount} onChange={(e) => setAllocatedAmount(e.target.value)} />
            </div>
            <div className="form-field">
              <label htmlFor="b-notes">Notes</label>
              <textarea id="b-notes" rows={2} value={notes} onChange={(e) => setNotes(e.target.value)} />
            </div>
            <div className="mw-actions">
              <button type="submit" className="primary-button" disabled={submitting}>Save Budget</button>
              <button type="button" className="secondary-button" onClick={() => setModalBudget(null)}>Cancel</button>
            </div>
          </form>
        </div>
      )}
    </section>
  )
}
