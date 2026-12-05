import { useState, useEffect } from 'react'
import { useNavigate, useSearchParams, useLocation } from 'react-router-dom'
import '../styles/SharingAnalytics.css'

const API = 'http://localhost:8080'
function getAuthHeaders() {
  const token = localStorage.getItem('token')
  return token ? { Authorization: `Bearer ${token}` } : {}
}

export default function PartnershipReport() {
  const navigate = useNavigate()
  const location = useLocation()
  const [searchParams] = useSearchParams()
  const aId = searchParams.get('a')
  const bId = searchParams.get('b')

  const [report, setReport] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  useEffect(() => {
    if (!aId || !bId) { setError('Missing institution parameters'); setLoading(false); return }
    fetch(`${API}/api/analytics/sharing/partnership-report?institutionAId=${aId}&institutionBId=${bId}`, { headers: getAuthHeaders() })
      .then(r => r.ok ? r.json() : r.json().then(e => Promise.reject(e.message || 'Failed')))
      .then(data => { setReport(data); setLoading(false) })
      .catch(e => { setError(e); setLoading(false) })
  }, [aId, bId])

  const fmtHours = v => v != null ? `${Number(v).toFixed(1)}h` : '—'
  const fmtFee = v => v != null ? `₹${Number(v).toFixed(2)}` : '—'
  const fmtPct = v => v != null ? `${Number(v).toFixed(1)}%` : '—'

  if (loading) return <div className="sa-page"><div className="sa-loading">Loading partnership report…</div></div>
  if (error) return <div className="sa-page"><div className="sa-error">{error}</div></div>
  if (!report) return null

  const balance = Number(report.balance || 0)
  const maxMonthlyHours = report.monthlyTrends?.length
    ? Math.max(...report.monthlyTrends.map(t => Math.max(t.hoursProvided||0, t.hoursUsed||0)), 1)
    : 1

  return (
    <div className="sa-page">
      <div className="sa-header">
        <button className="sa-back-btn" onClick={() => navigate('/sharing/analytics', { state: { filters: location.state?.filters } })}>← Back to Partners</button>
        <h1>Partnership Report</h1>
        <p className="sa-subtitle">{report.institutionAName} ↔ {report.institutionBName}</p>
      </div>

      {/* Direction cards */}
      <div className="sa-direction-grid">
        <div className="sa-direction-card sa-dir-blue">
          <div className="sa-dir-title">{report.institutionAName} → {report.institutionBName}</div>
          <div className="sa-dir-stat"><span>Hours Provided</span><strong>{fmtHours(report.hoursAtoB)}</strong></div>
          <div className="sa-dir-stat"><span>Fees Received</span><strong className="sa-fee">{fmtFee(report.feesAtoB)}</strong></div>
        </div>
        <div className="sa-direction-card sa-dir-green">
          <div className="sa-dir-title">{report.institutionBName} → {report.institutionAName}</div>
          <div className="sa-dir-stat"><span>Hours Provided</span><strong>{fmtHours(report.hoursBtoA)}</strong></div>
          <div className="sa-dir-stat"><span>Fees Received</span><strong className="sa-fee">{fmtFee(report.feesBtoA)}</strong></div>
        </div>
        <div className="sa-direction-card sa-dir-summary">
          <div className="sa-dir-title">Combined Summary</div>
          <div className="sa-dir-stat"><span>Total Hours</span><strong>{fmtHours(report.totalHours)}</strong></div>
          <div className="sa-dir-stat"><span>Balance (A&apos;s perspective)</span><strong className={balance >= 0 ? 'sa-balance-pos' : 'sa-balance-neg'}>{balance >= 0 ? '+' : ''}{fmtFee(report.balance)}</strong></div>
          <div className="sa-dir-stat"><span>Total Bookings</span><strong>{report.bookingCount}</strong></div>
          <div className="sa-dir-stat"><span>No-Show Rate</span><strong>{fmtPct(report.noShowRate)}</strong></div>
        </div>
      </div>

      {/* Monthly trends chart */}
      {report.monthlyTrends?.length > 0 && (
        <div className="sa-section">
          <h2 className="sa-section-title">Monthly Trends</h2>
          <div className="sa-chart-legend">
            <span className="sa-legend-dot sa-blue"></span><span>A → B Hours</span>
            <span className="sa-legend-dot sa-green" style={{marginLeft:16}}></span><span>B → A Hours</span>
          </div>
          <div className="sa-chart-scroll">
            <div className="sa-chart">
              {report.monthlyTrends.map((t, i) => (
                <div key={i} className="sa-chart-col">
                  <div className="sa-chart-bars">
                    <div className="sa-bar sa-bar-blue" style={{height:`${((t.hoursProvided||0)/maxMonthlyHours)*100}px`}} title={`A→B: ${fmtHours(t.hoursProvided)}`}></div>
                    <div className="sa-bar sa-bar-green" style={{height:`${((t.hoursUsed||0)/maxMonthlyHours)*100}px`}} title={`B→A: ${fmtHours(t.hoursUsed)}`}></div>
                  </div>
                  <div className="sa-chart-label">{t.periodLabel}</div>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* Agreements table */}
      <div className="sa-section">
        <h2 className="sa-section-title">Agreements</h2>
        <div className="sa-table-wrap">
          <table className="sa-table">
            <thead><tr>
              <th>#</th><th>Equipment</th><th>Owner</th><th>Partner</th>
              <th>Start</th><th>End</th><th>Fee/hr</th><th>Status</th>
            </tr></thead>
            <tbody>
              {!report.agreements?.length ? (
                <tr><td colSpan={8} className="sa-empty">No agreements found</td></tr>
              ) : report.agreements.map((a, i) => (
                <tr key={i}>
                  <td>{a.agreementId}</td>
                  <td className="sa-bold">{a.equipmentName}</td>
                  <td>{a.ownerInstitutionName}</td>
                  <td>{a.partnerInstitutionName}</td>
                  <td>{a.startDate}</td>
                  <td>{a.endDate}</td>
                  <td className="sa-fee">₹{Number(a.feePerHour||0).toFixed(2)}</td>
                  <td><span className={`sa-status-badge sa-status-${(a.status||'').toLowerCase()}`}>{a.status}</span></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  )
}
