import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import api from '../api/axiosInstance'
import { useAuth } from '../context/AuthContext'
import { hasAnyRole } from '../access/roleAccess.js'
import BillingTabs from '../components/BillingTabs'
import '../styles/MaintenanceWorkflow.css'

function money(val) {
  return `$${Number(val || 0).toFixed(2)}`
}

export default function InvoiceDetail() {
  const { id } = useParams()
  const { user } = useAuth()
  const isInstAdmin = hasAnyRole(user?.roles || [], ['INSTITUTION_ADMIN'])

  const [inv, setInv] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [cancelOpen, setCancelOpen] = useState(false)
  const [cancelReason, setCancelReason] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const res = await api.get(`/api/billing/invoices/${id}`)
      setInv(res.data)
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to load invoice.')
    } finally {
      setLoading(false)
    }
  }, [id])

  useEffect(() => {
    load()
  }, [load])

  const isIssuer = isInstAdmin && inv && String(inv.issuingInstitutionId) === String(user?.institutionId)

  async function runAction(action, body = null, confirmMsg = null) {
    if (confirmMsg && !window.confirm(confirmMsg)) return
    setSubmitting(true)
    setError('')
    setNotice('')
    try {
      await api.post(`/api/billing/invoices/${id}/${action}`, body)
      setNotice(`Invoice ${action} successful.`)
      setCancelOpen(false)
      await load()
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Action failed.')
    } finally {
      setSubmitting(false)
    }
  }

  async function downloadPdf() {
    setError('')
    try {
      const res = await api.get(`/api/billing/invoices/${id}/pdf`, { responseType: 'blob' })
      const url = URL.createObjectURL(res.data)
      const a = document.createElement('a')
      a.href = url
      a.download = `${inv?.invoiceNumber || `invoice-${id}`}.pdf`
      document.body.appendChild(a)
      a.click()
      a.remove()
      URL.revokeObjectURL(url)
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to download invoice PDF.')
    }
  }

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">INVOICE DETAILS</p>
          <h1>{inv ? inv.invoiceNumber : `Invoice #${id}`}</h1>
        </div>
        <div className="mw-header-actions">
          {inv && (
            <button type="button" className="primary-button" onClick={downloadPdf}>
              Download PDF
            </button>
          )}
          <Link to="/billing/invoices" className="secondary-button">Back to Invoices</Link>
        </div>
      </div>

      <BillingTabs />

      {notice && <div className="mw-notice" role="status">{notice}</div>}
      {error && <div className="module-alert" role="alert">{error}</div>}

      {loading ? (
        <p role="status">Loading invoice…</p>
      ) : inv && (
        <>
          <div className="mw-cards">
            <div className="mw-stat-card">
              <div className="mw-stat-label">Status</div>
              <div className="mw-stat-value">
                {inv.status} {inv.overdue && <span className="mw-badge mw-badge-cancelled">OVERDUE</span>}
              </div>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">Subtotal</div>
              <div className="mw-stat-value">{money(inv.subtotal)}</div>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">Tax ({inv.taxRatePercent}%)</div>
              <div className="mw-stat-value">{money(inv.taxAmount)}</div>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">Total</div>
              <div className="mw-stat-value">{money(inv.totalAmount)}</div>
            </div>
          </div>

          <div className="booking-form-card">
            <div className="booking-time-grid">
              <div><strong>Type:</strong> {inv.invoiceType}</div>
              <div><strong>Issuer:</strong> {inv.issuingInstitutionName}</div>
              <div><strong>Recipient:</strong> {inv.recipientInstitutionName || inv.recipientDepartmentName || '—'}</div>
              <div><strong>Period:</strong> {inv.periodStart} to {inv.periodEnd}</div>
              <div><strong>Due Date:</strong> {inv.dueDate || '—'}</div>
              {inv.cancellationReason && <div><strong>Cancellation Reason:</strong> {inv.cancellationReason}</div>}
            </div>

            {isIssuer && (
              <div className="mw-actions" style={{ marginTop: '1rem' }}>
                {inv.status === 'DRAFT' && (
                  <button
                    type="button"
                    className="primary-button"
                    disabled={submitting}
                    onClick={() => runAction('issue', null, `Issue invoice ${inv.invoiceNumber}?`)}
                  >
                    Issue Invoice
                  </button>
                )}
                {inv.status === 'ISSUED' && (
                  <button
                    type="button"
                    className="primary-button"
                    disabled={submitting}
                    onClick={() => runAction('pay', null, `Mark invoice ${inv.invoiceNumber} as PAID?`)}
                  >
                    Mark as Paid
                  </button>
                )}
                {(inv.status === 'DRAFT' || inv.status === 'ISSUED') && (
                  <button type="button" className="mw-btn-sm mw-btn-danger" disabled={submitting} onClick={() => { setCancelReason(''); setCancelOpen(true) }}>
                    Cancel Invoice
                  </button>
                )}
              </div>
            )}
          </div>

          <div className="mw-table-wrap">
            <table className="mw-table">
              <thead>
                <tr>
                  <th>Equipment</th>
                  <th>User</th>
                  <th>Usage</th>
                  <th>Rate / Hr</th>
                  <th>Amount</th>
                  <th>Date</th>
                </tr>
              </thead>
              <tbody>
                {(inv.charges || []).map((c) => (
                  <tr key={c.id}>
                    <td><strong>{c.equipmentName}</strong></td>
                    <td>{c.userName}</td>
                    <td>{(Number(c.actualMinutes || 0) / 60).toFixed(2)} hr ({c.actualMinutes}m)</td>
                    <td>{money(c.hourlyRateSnapshot)}</td>
                    <td><strong>{money(c.amount)}</strong></td>
                    <td>{c.usageDate ? new Date(c.usageDate).toLocaleString() : '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}

      {cancelOpen && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={(e) => { e.preventDefault(); runAction('cancel', { reason: cancelReason }) }}>
            <h3>Cancel Invoice — {inv?.invoiceNumber}</h3>
            <div className="form-field">
              <label htmlFor="inv-cancel-reason">Reason *</label>
              <textarea id="inv-cancel-reason" rows={3} required value={cancelReason} onChange={(e) => setCancelReason(e.target.value)} />
            </div>
            <div className="mw-actions">
              <button type="submit" className="mw-btn-sm mw-btn-danger" disabled={submitting}>Confirm Cancel</button>
              <button type="button" className="secondary-button" onClick={() => setCancelOpen(false)}>Close</button>
            </div>
          </form>
        </div>
      )}
    </section>
  )
}
