import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { LineChart, Line, BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid, Legend } from 'recharts'
import api from '../../api/axiosInstance'
import '../../styles/MaintenanceWorkflow.css'

export default function InstitutionDashboard({ institutionId = null }) {
  const [days, setDays] = useState(30)
  const [inst, setInst] = useState(null)
  const [procurement, setProcurement] = useState([])
  const [lifecycle, setLifecycle] = useState(null)
  const [sortBy, setSortBy] = useState('equipmentName')
  const [sortDir, setSortDir] = useState('asc')
  const [page, setPage] = useState(0)
  const [system, setSystem] = useState(null)

  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const [rejectModal, setRejectModal] = useState(null)
  const [rejectReason, setRejectReason] = useState('')

  const loadAll = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const baseParams = { days }
      if (institutionId) baseParams.institutionId = institutionId
      const lcParams = { sortBy, sortDir, page, size: 10 }
      if (institutionId) lcParams.institutionId = institutionId

      const [instRes, procRes, lcRes, sysRes] = await Promise.all([
        api.get('/api/dashboard/institution', { params: baseParams }),
        api.get('/api/dashboard/institution/procurement', { params: institutionId ? { institutionId } : {} }),
        api.get('/api/dashboard/institution/lifecycle', { params: lcParams }),
        api.get('/api/dashboard/institution/system', { params: institutionId ? { institutionId } : {} }),
      ])
      setInst(instRes.data)
      setProcurement(Array.isArray(procRes.data) ? procRes.data : [])
      setLifecycle(lcRes.data)
      setSystem(sysRes.data)
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to load institution dashboard.')
    } finally {
      setLoading(false)
    }
  }, [days, institutionId, sortBy, sortDir, page])

  useEffect(() => {
    loadAll()
  }, [loadAll])

  async function handleApproveDeptHead(userId) {
    setError('')
    setNotice('')
    try {
      await api.post(`/api/users/${userId}/approve-membership`)
      setNotice('Department Head approved.')
      await loadAll()
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Approval failed.')
    }
  }

  async function handleRejectDeptHead(e) {
    e.preventDefault()
    if (!rejectModal) return
    setError('')
    setNotice('')
    try {
      await api.post(`/api/users/${rejectModal.userId}/reject-membership`, { reason: rejectReason })
      setNotice('Department Head request rejected.')
      setRejectModal(null)
      setRejectReason('')
      await loadAll()
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Rejection failed.')
    }
  }

  async function handleDeactivateUser(u) {
    if (!window.confirm(`Deactivate user ${u.fullName || u.email}?`)) return
    setError('')
    setNotice('')
    try {
      await api.patch(`/api/users/${u.userId}/status`, { active: false })
      setNotice(`User ${u.email} deactivated.`)
      await loadAll()
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Deactivation failed.')
    }
  }

  if (loading) return <p role="status">Loading institution dashboard…</p>
  if (error && !inst) {
    return (
      <div className="module-alert" role="alert">
        {error} <button type="button" className="mw-btn-sm" onClick={loadAll}>Retry</button>
      </div>
    )
  }

  const roiChartData = (lifecycle?.content || [])
    .filter((i) => i.roiPercent != null)
    .slice(0, 10)

  return (
    <div className="mw-page">
      {notice && <div className="mw-notice" role="status">{notice}</div>}
      {error && <div className="module-alert" role="alert">{error}</div>}

      <div className="mw-filters">
        <div className="form-field">
          <label htmlFor="inst-days">Reporting Period</label>
          <select id="inst-days" value={days} onChange={(e) => setDays(Number(e.target.value))}>
            <option value={30}>Last 30 days</option>
            <option value={90}>Last 90 days</option>
            <option value={180}>Last 180 days</option>
          </select>
        </div>
      </div>

      {inst && (
        <>
          <div className="mw-cards">
            <div className="mw-stat-card">
              <div className="mw-stat-label">Institution Utilization</div>
              <div className="mw-stat-value">{Number(inst.institutionUtilizationPercent || 0).toFixed(1)}% / {inst.institutionTargetPercent}%</div>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">Sharing Hours (Out / In)</div>
              <div className="mw-stat-value">
                {Number(inst.sharingSummary?.outgoingHours || 0).toFixed(1)}h / {Number(inst.sharingSummary?.incomingHours || 0).toFixed(1)}h
              </div>
              <Link to="/sharing/analytics"><small>Sharing Analytics →</small></Link>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">Pending Charges / Outstanding</div>
              <div className="mw-stat-value">
                ${Number(inst.financialSummary?.pendingChargesAmount || 0).toFixed(2)} / ${Number(inst.financialSummary?.issued?.outstanding || 0).toFixed(2)}
              </div>
              <small><Link to="/billing/costs">Costs</Link> • <Link to="/billing/budgets">Budgets</Link> • <Link to="/billing/invoices">Invoices</Link></small>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">System Alerts</div>
              <div className="mw-stat-value">
                {(inst.idleEquipmentAlerts?.length || 0) + (system?.failedDeliveriesLast7Days || 0)}
              </div>
              <small>Idle: {inst.idleEquipmentAlerts?.length || 0} • Failed notif: {system?.failedDeliveriesLast7Days || 0}</small>
            </div>
          </div>

          <div className="booking-time-grid">
            <div className="booking-form-card">
              <h2 style={{ marginTop: 0 }}>Department Utilization</h2>
              <div className="mw-table-wrap">
                <table className="mw-table">
                  <thead>
                    <tr>
                      <th>Department</th>
                      <th>Utilization</th>
                      <th>Target</th>
                      <th>Gap</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(inst.departmentUtilizations || []).map((d) => (
                      <tr key={d.departmentId}>
                        <td><strong>{d.departmentName}</strong></td>
                        <td>{Number(d.averageUtilizationRate || 0).toFixed(1)}%</td>
                        <td>{d.targetUtilizationRate != null ? `${d.targetUtilizationRate}%` : '75.0%'}</td>
                        <td>{d.targetGap != null ? `${Number(d.targetGap).toFixed(1)}%` : '—'}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>

            <div className="booking-form-card">
              <h2 style={{ marginTop: 0 }}>Monthly Utilization Trends</h2>
              {inst.monthlyUtilizationTrends?.length ? (
                <div style={{ width: '100%', height: 240 }}>
                  <ResponsiveContainer>
                    <LineChart data={inst.monthlyUtilizationTrends}>
                      <CartesianGrid strokeDasharray="3 3" />
                      <XAxis dataKey="month" />
                      <YAxis />
                      <Tooltip />
                      <Legend />
                      <Line type="monotone" dataKey="utilizationPercent" name="Utilization %" stroke="#2563eb" />
                    </LineChart>
                  </ResponsiveContainer>
                </div>
              ) : <p style={{ color: '#64748b' }}>No snapshot trend data available yet.</p>}
            </div>
          </div>

          <div className="booking-form-card">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <h2 style={{ margin: 0 }}>Sharing &amp; Cross-Department Overview</h2>
              <Link to="/sharing/analytics">Open Sharing Analytics →</Link>
            </div>
            <p>
              Fees Earned: <strong>${Number(inst.sharingSummary?.feesEarned || 0).toFixed(2)}</strong> •
              Fees Paid: <strong>${Number(inst.sharingSummary?.feesPaid || 0).toFixed(2)}</strong> •
              Cross-Department Sharing: <strong>{Number(inst.crossDepartmentSharingHours || 0).toFixed(2)} hr</strong>
            </p>
            {inst.topDepartmentPairs?.length > 0 && (
              <ul style={{ paddingLeft: '1.1rem' }}>
                {inst.topDepartmentPairs.map((p, idx) => (
                  <li key={idx}>{p.ownerDepartment} → {p.userDepartment}: {p.hours} hr</li>
                ))}
              </ul>
            )}
          </div>
        </>
      )}

      <div className="booking-form-card">
        <h2 style={{ marginTop: 0 }}>Procurement Recommendations</h2>
        {procurement.length === 0 ? (
          <p style={{ color: '#64748b' }}>No procurement recommendations at this time.</p>
        ) : (
          <div className="mw-table-wrap">
            <table className="mw-table">
              <thead>
                <tr>
                  <th>Reason</th>
                  <th>Equipment / Category</th>
                  <th>Description</th>
                  <th>Supporting Figures</th>
                </tr>
              </thead>
              <tbody>
                {procurement.map((r, idx) => (
                  <tr key={idx}>
                    <td><span className="mw-badge">{r.reasonCode}</span></td>
                    <td><strong>{r.equipmentName || r.category}</strong></td>
                    <td>{r.description}</td>
                    <td><small>{JSON.stringify(r.metrics)}</small></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <div className="booking-form-card">
        <h2 style={{ marginTop: 0 }}>Equipment Lifecycle &amp; ROI</h2>
        {roiChartData.length > 0 && (
          <div style={{ width: '100%', height: 240, marginBottom: '1rem' }}>
            <ResponsiveContainer>
              <BarChart data={roiChartData}>
                <CartesianGrid strokeDasharray="3 3" />
                <XAxis dataKey="equipmentName" />
                <YAxis />
                <Tooltip />
                <Bar dataKey="roiPercent" name="ROI %" fill="#16a34a" />
              </BarChart>
            </ResponsiveContainer>
          </div>
        )}
        <div className="mw-filters" style={{ marginBottom: '0.75rem' }}>
          <div className="form-field">
            <label htmlFor="lc-sort">Sort By</label>
            <select id="lc-sort" value={sortBy} onChange={(e) => { setSortBy(e.target.value); setPage(0) }}>
              <option value="equipmentName">Name</option>
              <option value="roiPercent">ROI %</option>
              <option value="usageCharges">Usage Charges</option>
              <option value="maintenanceCost">Maintenance Cost</option>
              <option value="downtimeMinutes">Downtime</option>
            </select>
          </div>
          <div className="form-field">
            <label htmlFor="lc-dir">Order</label>
            <select id="lc-dir" value={sortDir} onChange={(e) => { setSortDir(e.target.value); setPage(0) }}>
              <option value="asc">Ascending</option>
              <option value="desc">Descending</option>
            </select>
          </div>
        </div>
        <div className="mw-table-wrap">
          <table className="mw-table">
            <thead>
              <tr>
                <th>Equipment</th>
                <th>Age (yrs)</th>
                <th>Status</th>
                <th>Calibration</th>
                <th>WOs / Downtime</th>
                <th>Purchase</th>
                <th>Maint Cost</th>
                <th>Usage Charges</th>
                <th>ROI %</th>
              </tr>
            </thead>
            <tbody>
              {(lifecycle?.content || []).map((row) => (
                <tr key={row.equipmentId}>
                  <td><strong>{row.equipmentName}</strong></td>
                  <td>{row.ageYears != null ? row.ageYears : '—'}</td>
                  <td>{row.status}</td>
                  <td>{row.latestCalibrationState}</td>
                  <td>{row.workOrderCount} / {row.downtimeMinutes}m</td>
                  <td>{row.purchaseCost != null ? `$${row.purchaseCost.toFixed(2)}` : '—'}</td>
                  <td>${Number(row.maintenanceCost || 0).toFixed(2)}</td>
                  <td>${Number(row.usageCharges || 0).toFixed(2)}</td>
                  <td><strong>{row.roiPercent != null ? `${row.roiPercent}%` : '—'}</strong></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <div className="mw-pagination" style={{ marginTop: '0.75rem' }}>
          <button type="button" className="secondary-button" disabled={page === 0} onClick={() => setPage((p) => Math.max(0, p - 1))}>Previous</button>
          <span>Page {(lifecycle?.page ?? 0) + 1} of {lifecycle?.totalPages ?? 1}</span>
          <button type="button" className="secondary-button" disabled={(lifecycle?.page ?? 0) + 1 >= (lifecycle?.totalPages ?? 1)} onClick={() => setPage((p) => p + 1)}>Next</button>
        </div>
      </div>

      {system && (
        <div className="booking-form-card">
          <h2 style={{ marginTop: 0 }}>System Monitoring &amp; User Management</h2>
          <div className="mw-cards" style={{ marginBottom: '1rem' }}>
            <div className="mw-stat-card"><div className="mw-stat-label">Total Users</div><div className="mw-stat-value">{system.totalUsers}</div></div>
            <div className="mw-stat-card"><div className="mw-stat-label">Active Equipment</div><div className="mw-stat-value">{system.activeEquipmentCount}</div></div>
            <div className="mw-stat-card"><div className="mw-stat-label">Under Maintenance</div><div className="mw-stat-value">{system.equipmentUnderMaintenanceCount}</div></div>
            <div className="mw-stat-card"><div className="mw-stat-label">Last Snapshot</div><div className="mw-stat-value">{system.lastUtilizationSnapshotDate || '—'}</div></div>
          </div>

          {system.pendingDepartmentHeads?.length > 0 && (
            <>
              <h3>Pending Department Head Approvals</h3>
              <div className="mw-table-wrap" style={{ marginBottom: '1rem' }}>
                <table className="mw-table">
                  <thead>
                    <tr><th>Name</th><th>Email</th><th>Department</th><th>Actions</th></tr>
                  </thead>
                  <tbody>
                    {system.pendingDepartmentHeads.map((u) => (
                      <tr key={u.userId}>
                        <td>{u.fullName || '—'}</td>
                        <td>{u.email}</td>
                        <td>{u.departmentName}</td>
                        <td>
                          <div className="mw-actions">
                            <button type="button" className="mw-btn-sm mw-btn-primary" onClick={() => handleApproveDeptHead(u.userId)}>Approve</button>
                            <button type="button" className="mw-btn-sm mw-btn-danger" onClick={() => { setRejectModal(u); setRejectReason('') }}>Reject</button>
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </>
          )}

          <h3>Institution Users</h3>
          <div className="mw-table-wrap">
            <table className="mw-table">
              <thead>
                <tr><th>Name</th><th>Email</th><th>Roles</th><th>Status</th><th>Action</th></tr>
              </thead>
              <tbody>
                {(system.users || []).map((u) => (
                  <tr key={u.userId}>
                    <td>{u.fullName || '—'}</td>
                    <td>{u.email}</td>
                    <td>{(u.roles || []).join(', ')}</td>
                    <td>{u.active ? u.membershipStatus : 'DEACTIVATED'}</td>
                    <td>
                      {u.active && !u.admin ? (
                        <button type="button" className="mw-btn-sm mw-btn-danger" onClick={() => handleDeactivateUser(u)}>
                          Deactivate
                        </button>
                      ) : '—'}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {rejectModal && (
        <div className="mw-modal-backdrop" role="dialog" aria-modal="true">
          <form className="mw-modal" onSubmit={handleRejectDeptHead}>
            <h3>Reject Department Head — {rejectModal.email}</h3>
            <div className="form-field">
              <label htmlFor="dh-reject-reason">Reason *</label>
              <textarea id="dh-reject-reason" rows={3} required value={rejectReason} onChange={(e) => setRejectReason(e.target.value)} />
            </div>
            <div className="mw-actions">
              <button type="submit" className="mw-btn-sm mw-btn-danger">Confirm Reject</button>
              <button type="button" className="secondary-button" onClick={() => setRejectModal(null)}>Cancel</button>
            </div>
          </form>
        </div>
      )}
    </div>
  )
}
