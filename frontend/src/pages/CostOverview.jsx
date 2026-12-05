import { useCallback, useEffect, useState } from 'react'
import { BarChart, Bar, XAxis, YAxis, Tooltip, Legend, ResponsiveContainer, CartesianGrid } from 'recharts'
import api from '../api/axiosInstance'
import BillingTabs from '../components/BillingTabs'
import '../styles/MaintenanceWorkflow.css'

function money(val) {
  return `$${Number(val || 0).toFixed(2)}`
}

export default function CostOverview() {
  const [tab, setTab] = useState('equipment')
  const [departments, setDepartments] = useState([])
  const [departmentId, setDepartmentId] = useState('')
  const [start, setStart] = useState('')
  const [end, setEnd] = useState('')

  const [equipmentCosts, setEquipmentCosts] = useState([])
  const [deptAllocation, setDeptAllocation] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const params = {}
      if (departmentId) params.departmentId = departmentId
      if (start) params.start = start
      if (end) params.end = end
      const [eqRes, deptRes] = await Promise.all([
        api.get('/api/billing/costs/equipment', { params }),
        api.get('/api/billing/costs/departments', { params }),
      ])
      setEquipmentCosts(Array.isArray(eqRes.data) ? eqRes.data : [])
      setDeptAllocation(deptRes.data || null)
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to load cost overview.')
    } finally {
      setLoading(false)
    }
  }, [departmentId, start, end])

  useEffect(() => {
    load()
  }, [load])

  useEffect(() => {
    api.get('/api/departments')
      .then((res) => setDepartments(Array.isArray(res.data) ? res.data : []))
      .catch(() => {})
  }, [])

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">COST &amp; BILLING</p>
          <h1>Cost Overview</h1>
        </div>
      </div>

      <BillingTabs />

      {error && <div className="module-alert" role="alert">{error}</div>}

      <div className="mw-tabs">
        <button type="button" className={`mw-tab${tab === 'equipment' ? ' active' : ''}`} onClick={() => setTab('equipment')}>
          Equipment Cost
        </button>
        <button type="button" className={`mw-tab${tab === 'departments' ? ' active' : ''}`} onClick={() => setTab('departments')}>
          Department Allocation
        </button>
      </div>

      <div className="mw-filters">
        <div className="form-field">
          <label htmlFor="co-dept">Department</label>
          <select id="co-dept" value={departmentId} onChange={(e) => setDepartmentId(e.target.value)}>
            <option value="">All departments</option>
            {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
          </select>
        </div>
        <div className="form-field">
          <label htmlFor="co-start">From</label>
          <input id="co-start" type="date" value={start} onChange={(e) => setStart(e.target.value)} />
        </div>
        <div className="form-field">
          <label htmlFor="co-end">To</label>
          <input id="co-end" type="date" value={end} onChange={(e) => setEnd(e.target.value)} />
        </div>
      </div>

      {loading ? (
        <p role="status">Loading cost breakdown…</p>
      ) : tab === 'equipment' ? (
        <>
          {equipmentCosts.length > 0 && (
            <div className="booking-form-card">
              <h2 style={{ marginTop: 0 }}>Equipment Usage Cost vs. Separate Maintenance Cost</h2>
              <div style={{ width: '100%', height: 320 }}>
                <ResponsiveContainer>
                  <BarChart data={equipmentCosts.slice(0, 12)}>
                    <CartesianGrid strokeDasharray="3 3" />
                    <XAxis dataKey="equipmentName" />
                    <YAxis />
                    <Tooltip />
                    <Legend />
                    <Bar dataKey="internalCost" name="Internal Usage ($)" stackId="usage" fill="#2563eb" />
                    <Bar dataKey="externalCost" name="External Usage ($)" stackId="usage" fill="#16a34a" />
                    <Bar dataKey="unassignedCost" name="Unassigned Usage ($)" stackId="usage" fill="#94a3b8" />
                    <Bar dataKey="maintenanceCost" name="Maintenance Cost ($)" fill="#f97316" />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>
          )}

          <div className="mw-table-wrap">
            {equipmentCosts.length === 0 ? (
              <div style={{ padding: '1rem' }}>No equipment cost data available.</div>
            ) : (
              <table className="mw-table">
                <thead>
                  <tr>
                    <th>Equipment</th>
                    <th>Department</th>
                    <th>Usage Hours</th>
                    <th>Internal Cost</th>
                    <th>External Cost</th>
                    <th>Unassigned Cost</th>
                    <th>Total Usage Cost</th>
                    <th>Maintenance Cost (Separate)</th>
                  </tr>
                </thead>
                <tbody>
                  {equipmentCosts.map((row) => (
                    <tr key={row.equipmentId}>
                      <td><strong>{row.equipmentName}</strong> {row.assetTag ? `(${row.assetTag})` : ''}</td>
                      <td>{row.departmentName}</td>
                      <td>{Number(row.usageHours || 0).toFixed(2)} hr</td>
                      <td>{money(row.internalCost)}</td>
                      <td>{money(row.externalCost)}</td>
                      <td>{money(row.unassignedCost)}</td>
                      <td><strong>{money(row.totalUsageCost)}</strong></td>
                      <td>{money(row.maintenanceCost)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        </>
      ) : (
        <>
          <div className="mw-cards">
            <div className="mw-stat-card">
              <div className="mw-stat-label">Grand Total Usage Cost</div>
              <div className="mw-stat-value">{money(deptAllocation?.grandTotalCost)}</div>
            </div>
            <div className="mw-stat-card">
              <div className="mw-stat-label">Unallocated Charges</div>
              <div className="mw-stat-value">{money(deptAllocation?.unallocatedCost)}</div>
            </div>
          </div>

          <div className="mw-table-wrap">
            {!deptAllocation?.items?.length ? (
              <div style={{ padding: '1rem' }}>No department allocation data for this period.</div>
            ) : (
              <table className="mw-table">
                <thead>
                  <tr>
                    <th>Department</th>
                    <th>Internal Cost</th>
                    <th>External Cost</th>
                    <th>Total Cost</th>
                    <th>Share (%)</th>
                  </tr>
                </thead>
                <tbody>
                  {deptAllocation.items.map((item) => (
                    <tr key={item.departmentId}>
                      <td><strong>{item.departmentName}</strong></td>
                      <td>{money(item.internalCost)}</td>
                      <td>{money(item.externalCost)}</td>
                      <td><strong>{money(item.totalCost)}</strong></td>
                      <td>{Number(item.percentageShare || 0).toFixed(2)}%</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        </>
      )}
    </section>
  )
}
