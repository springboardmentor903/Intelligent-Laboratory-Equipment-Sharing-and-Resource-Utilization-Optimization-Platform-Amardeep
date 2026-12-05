import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api from '../api/axiosInstance'
import { useAuth } from '../context/AuthContext'
import { hasAnyRole } from '../access/roleAccess.js'
import BillingTabs from '../components/BillingTabs'
import '../styles/MaintenanceWorkflow.css'

function money(val) {
  return `$${Number(val || 0).toFixed(2)}`
}

function statusBadge(status) {
  switch (status) {
    case 'PAID': return 'mw-badge mw-badge-completed'
    case 'ISSUED': return 'mw-badge mw-badge-assigned'
    case 'CANCELLED': return 'mw-badge mw-badge-cancelled'
    default: return 'mw-badge mw-badge-pending'
  }
}

export default function Invoices() {
  const { user } = useAuth()
  const isInstAdmin = hasAnyRole(user?.roles || [], ['INSTITUTION_ADMIN'])

  const [tab, setTab] = useState(isInstAdmin ? 'issued' : 'received')
  const [statusFilter, setStatusFilter] = useState('')
  const [invoices, setInvoices] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const [genOpen, setGenOpen] = useState(false)
  const [genForm, setGenForm] = useState({
    invoiceType: 'INTER_INSTITUTION',
    periodStart: new Date(Date.now() - 30 * 86400 * 1000).toISOString().slice(0, 10),
    periodEnd: new Date().toISOString().slice(0, 10),
  })
  const [submitting, setSubmitting] = useState(false)

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const endpoint = tab === 'issued' ? '/api/billing/invoices/issued' : '/api/billing/invoices/received'
      const params = statusFilter ? { status: statusFilter } : {}
      const res = await api.get(endpoint, { params })
      setInvoices(Array.isArray(res.data) ? res.data : [])
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to load invoices.')
    } finally {
      setLoading(false)
    }
  }, [tab, statusFilter])

  useEffect(() => {
    load()
  }, [load])

  async function handleGenerate(e) {
    e.preventDefault()
    setSubmitting(true)
    setError('')
    setNotice('')
    try {
      const res = await api.post('/api/billing/invoices/generate', genForm)
      const count = Array.isArray(res.data) ? res.data.length : 1
      setNotice(`Generated ${count} draft invoice(s).`)
      setGenOpen(false)
      setTab('issued')
      await load()
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to generate invoices.')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">COST &amp; BILLING</p>
          <h1>Invoices</h1>
        </div>
        {isInstAdmin && (
          <div className="mw-header-actions">
            <button type="button" className="primary-button" onClick={() => setGenOpen(true)}>
              Generate Invoice
            </button>
          </div>
        )}
      </div>

      <BillingTabs />

      {notice && <div className="mw-notice" role="status">{notice}</div>}
      {error && <div className="module-alert" role="alert">{error}</div>}

      <div className="mw-tabs">
        {isInstAdmin && (
          <button type="button" className={`mw-tab${tab === 'issued' ? ' active' : ''}`} onClick={() => setTab('issued')}>
            Issued Invoices
          </button>
        )}
        <button type="button" className={`mw-tab${tab === 'received' ? ' active' : ''}`} onClick={() => setTab('received')}>
          Received Invoices
        </button>
      </div>

      <div className="mw-filters">
        <div className="form-field">
          <label htmlFor="inv-status">Status</label>
          <select id="inv-status" value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
            <option value="">All statuses</option>
            {tab === 'issued' && <option value="DRAFT">DRAFT</option>}
            <option value="ISSUED">ISSUED</option>
            <option value="PAID">PAID</option>
            <option value="CANCELLED">CANCELLED</option>
          </select>
        </div>
      </div>

      <div className="mw-table-wrap">
        {loading ? (
          <div style={{ padding: '1rem' }} role="status">Loading invoices…</div>
        ) : invoices.length === 0 ? (
          <div style={{ padding: '1rem' }}>No invoices found.</div>
        ) : (
          <table className="mw-table">
            <thead>
              <tr>
                <th>Invoice #</th>
                <th>Type</th>
                <th>{tab === 'issued' ? 'Recipient' : 'Issuer'}</th>
                <th>Period</th>
                <th>Total</th>
                <th>Due Date</th>
                <th>Status</th>
                <th>Details</th>
              </tr>
            </thead>
            <tbody>
              {invoices.map((inv) => (
                <tr key={inv.id}>
                  <td><Link to={`/billing/invoices/${inv.id}`}><strong>{inv.invoiceNumber}</strong></Link></td>
                  <td>{inv.invoiceType}</td>
                  <td>
                    {tab === 'issued'
                      ? (inv.recipientInstitutionName || inv.recipientDepartmentName || '—')
                      : inv.issuingInstitutionName}
                  </td>
                  <td>{inv.periodStart} to {inv.periodEnd}</td>
                  <td><strong>{money(inv.totalAmount)}</strong></td>
                  <td>
                    {inv.dueDate || '—'}
                    {inv.overdue && <div><span className="mw-badge mw-badge-cancelled">OVERDUE</span></div>}
                  </td>
                  <td><span className={statusBadge(inv.status)}>{inv.status}</span></td>
                  <td>
                    <Link to={`/billing/invoices/${inv.id}`} className="mw-btn-sm">View</Link>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      {genOpen && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={handleGenerate}>
            <h3>Generate Draft Invoices</h3>
            <div className="form-field">
              <label htmlFor="gen-type">Invoice Type</label>
              <select id="gen-type" value={genForm.invoiceType} onChange={(e) => setGenForm({ ...genForm, invoiceType: e.target.value })}>
                <option value="INTER_INSTITUTION">Inter-Institution (EXTERNAL charges)</option>
                <option value="DEPARTMENT_CHARGEBACK">Department Chargeback (INTERNAL charges)</option>
              </select>
            </div>
            <div className="booking-time-grid">
              <div className="form-field">
                <label htmlFor="gen-start">Period Start</label>
                <input id="gen-start" type="date" required value={genForm.periodStart} onChange={(e) => setGenForm({ ...genForm, periodStart: e.target.value })} />
              </div>
              <div className="form-field">
                <label htmlFor="gen-end">Period End</label>
                <input id="gen-end" type="date" required value={genForm.periodEnd} onChange={(e) => setGenForm({ ...genForm, periodEnd: e.target.value })} />
              </div>
            </div>
            <div className="mw-actions">
              <button type="submit" className="primary-button" disabled={submitting}>Generate Drafts</button>
              <button type="button" className="secondary-button" onClick={() => setGenOpen(false)}>Cancel</button>
            </div>
          </form>
        </div>
      )}
    </section>
  )
}
