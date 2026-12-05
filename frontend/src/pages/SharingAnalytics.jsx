import { useState, useEffect, useCallback } from 'react'
import { useNavigate, useLocation } from 'react-router-dom'
import SharingTabs from '../components/SharingTabs'
import '../styles/SharingAnalytics.css'

const API = 'http://localhost:8080'

function getAuthHeaders() {
  const token = localStorage.getItem('token')
  return token ? { Authorization: `Bearer ${token}` } : {}
}

function getUser() {
  try { return JSON.parse(localStorage.getItem('user') || '{}') } catch { return {} }
}

const PRESETS = [
  { label: 'Last 7 days', days: 7 },
  { label: 'Last 30 days', days: 30 },
  { label: 'Last 90 days', days: 90 },
  { label: 'Last 6 months', days: 180 },
]

function formatDate(d) { return d ? d.toISOString().slice(0, 16) : '' }
function addDays(d, n) { const r = new Date(d); r.setDate(r.getDate() + n); return r }

export default function SharingAnalytics() {
  const navigate = useNavigate()
  const location = useLocation()
  const savedFilters = location.state?.filters || {}
  const user = getUser()
  const isSystemAdmin = user.roles?.includes('SYSTEM_ADMIN')
  const myInstitutionId = user.institutionId

  const [preset, setPreset] = useState(savedFilters.preset ?? 1) // index into PRESETS (30 days default)
  const [customStart, setCustomStart] = useState(savedFilters.customStart ?? '')
  const [customEnd, setCustomEnd] = useState(savedFilters.customEnd ?? '')
  const [groupBy, setGroupBy] = useState(savedFilters.groupBy ?? 'monthly')
  const [institutionId, setInstitutionId] = useState(
    savedFilters.institutionId !== undefined ? savedFilters.institutionId : (isSystemAdmin ? '' : myInstitutionId)
  )
  const [institutions, setInstitutions] = useState([])

  const [summary, setSummary] = useState(null)
  const [trends, setTrends] = useState([])
  const [partners, setPartners] = useState([])
  const [equipment, setEquipment] = useState([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)

  const [partnerPage, setPartnerPage] = useState(savedFilters.partnerPage ?? 0)
  const [partnerSortBy, setPartnerSortBy] = useState(savedFilters.partnerSortBy ?? 'totalFees')
  const [partnerSortDir, setPartnerSortDir] = useState(savedFilters.partnerSortDir ?? 'desc')
  const [equipPage, setEquipPage] = useState(savedFilters.equipPage ?? 0)
  const [equipSortBy, setEquipSortBy] = useState(savedFilters.equipSortBy ?? 'minutesProvided')
  const [equipSortDir, setEquipSortDir] = useState(savedFilters.equipSortDir ?? 'desc')
  const PAGE_SIZE = 10

  // Fetch institutions for system admin
  useEffect(() => {
    if (isSystemAdmin) {
      fetch(`${API}/api/institutions`, { headers: getAuthHeaders() })
        .then(r => r.ok ? r.json() : [])
        .then(data => setInstitutions(Array.isArray(data) ? data : data.content || []))
        .catch(() => {})
    }
  }, [isSystemAdmin])

  const getDateRange = useCallback(() => {
    if (preset === -1) {
      return { start: customStart, end: customEnd }
    }
    const end = new Date()
    const start = addDays(end, -PRESETS[preset].days)
    return { start: formatDate(start), end: formatDate(end) }
  }, [preset, customStart, customEnd])

  const fetchAll = useCallback(async () => {
    setLoading(true); setError(null)
    const { start, end } = getDateRange()
    const params = new URLSearchParams()
    if (institutionId) params.set('institutionId', institutionId)
    if (start) params.set('start', start)
    if (end) params.set('end', end)

    const trendParams = new URLSearchParams(params)
    trendParams.set('groupBy', groupBy)

    const partnerParams = new URLSearchParams(params)
    partnerParams.set('sortBy', partnerSortBy)
    partnerParams.set('sortDir', partnerSortDir)
    partnerParams.set('page', partnerPage)
    partnerParams.set('size', PAGE_SIZE)

    const equipParams = new URLSearchParams(params)
    equipParams.set('sortBy', equipSortBy)
    equipParams.set('sortDir', equipSortDir)
    equipParams.set('page', equipPage)
    equipParams.set('size', PAGE_SIZE)

    try {
      const [sumRes, trendRes, partRes, equipRes] = await Promise.all([
        fetch(`${API}/api/analytics/sharing/summary?${params}`, { headers: getAuthHeaders() }),
        fetch(`${API}/api/analytics/sharing/trends?${trendParams}`, { headers: getAuthHeaders() }),
        fetch(`${API}/api/analytics/sharing/partners?${partnerParams}`, { headers: getAuthHeaders() }),
        fetch(`${API}/api/analytics/sharing/most-shared-equipment?${equipParams}`, { headers: getAuthHeaders() }),
      ])
      if (!sumRes.ok) throw new Error(await sumRes.text())
      setSummary(await sumRes.json())
      setTrends(trendRes.ok ? await trendRes.json() : [])
      setPartners(partRes.ok ? await partRes.json() : [])
      setEquipment(equipRes.ok ? await equipRes.json() : [])
    } catch (e) {
      setError(e.message)
    } finally {
      setLoading(false)
    }
  }, [getDateRange, groupBy, institutionId, partnerPage, partnerSortBy, partnerSortDir, equipPage, equipSortBy, equipSortDir])

  useEffect(() => { fetchAll() }, [fetchAll])

  function handleApply() {
    setPartnerPage(0)
    setEquipPage(0)
    fetchAll()
  }

  function togglePartnerSort(field) {
    setPartnerPage(0)
    if (partnerSortBy === field) {
      setPartnerSortDir(d => (d === 'asc' ? 'desc' : 'asc'))
    } else {
      setPartnerSortBy(field)
      setPartnerSortDir('desc')
    }
  }

  function toggleEquipSort(field) {
    setEquipPage(0)
    if (equipSortBy === field) {
      setEquipSortDir(d => (d === 'asc' ? 'desc' : 'asc'))
    } else {
      setEquipSortBy(field)
      setEquipSortDir('desc')
    }
  }

  const sortIndicator = (current, dir, field) => current === field ? (dir === 'asc' ? ' ▲' : ' ▼') : ''

  const currentFilters = {
    preset, customStart, customEnd, groupBy, institutionId,
    partnerPage, partnerSortBy, partnerSortDir,
    equipPage, equipSortBy, equipSortDir,
  }

  const fmtHours = v => v != null ? `${Number(v).toFixed(1)}h` : '—'
  const fmtFee = v => v != null ? `₹${Number(v).toFixed(2)}` : '—'
  const fmtPct = v => v != null ? `${Number(v).toFixed(1)}%` : '—'

  const maxHours = trends.length ? Math.max(...trends.map(t => Math.max(t.hoursProvided || 0, t.hoursUsed || 0)), 1) : 1

  return (
    <div className="sa-page">
      <SharingTabs />
      <div className="sa-header">
        <h1>Sharing Analytics</h1>
        <p className="sa-subtitle">Track equipment sharing activities and partnership performance</p>
      </div>

      {/* Filter Bar */}
      <div className="sa-filters">
        <div className="sa-preset-row">
          {PRESETS.map((p, i) => (
            <button key={i} className={`sa-preset-btn${preset === i ? ' active' : ''}`} onClick={() => setPreset(i)}>{p.label}</button>
          ))}
          <button className={`sa-preset-btn${preset === -1 ? ' active' : ''}`} onClick={() => setPreset(-1)}>Custom</button>
          {preset === -1 && (
            <>
              <input type="datetime-local" className="sa-date-input" value={customStart} onChange={e => setCustomStart(e.target.value)} />
              <span>to</span>
              <input type="datetime-local" className="sa-date-input" value={customEnd} onChange={e => setCustomEnd(e.target.value)} />
            </>
          )}
          <div className="sa-group-toggle">
            <button className={`sa-toggle-btn${groupBy === 'weekly' ? ' active' : ''}`} onClick={() => setGroupBy('weekly')}>Weekly</button>
            <button className={`sa-toggle-btn${groupBy === 'monthly' ? ' active' : ''}`} onClick={() => setGroupBy('monthly')}>Monthly</button>
          </div>
          {isSystemAdmin && (
            <select className="sa-select" value={institutionId} onChange={e => setInstitutionId(e.target.value)}>
              <option value="">All Institutions</option>
              {institutions.map(i => <option key={i.id} value={i.id}>{i.name}</option>)}
            </select>
          )}
          <button className="sa-apply-btn" onClick={handleApply} disabled={loading}>
            {loading ? 'Loading…' : 'Apply'}
          </button>
        </div>
      </div>

      {error && <div className="sa-error">Error: {error}</div>}

      {/* Summary Cards */}
      {summary && (
        <>
          <div className="sa-cards-grid">
            <div className="sa-card sa-card-blue">
              <div className="sa-card-label">Hours Provided</div>
              <div className="sa-card-value">{fmtHours(summary.hoursProvided)}</div>
              <div className="sa-card-sub">Equipment shared with partners</div>
            </div>
            <div className="sa-card sa-card-green">
              <div className="sa-card-label">Hours Used</div>
              <div className="sa-card-value">{fmtHours(summary.hoursUsed)}</div>
              <div className="sa-card-sub">External equipment accessed</div>
            </div>
            <div className="sa-card sa-card-teal">
              <div className="sa-card-label">Fees Earned</div>
              <div className="sa-card-value">{fmtFee(summary.feesEarned)}</div>
              <div className="sa-card-sub">From completed sessions</div>
            </div>
            <div className="sa-card sa-card-orange">
              <div className="sa-card-label">Fees Owed</div>
              <div className="sa-card-value">{fmtFee(summary.feesOwed)}</div>
              <div className="sa-card-sub">To partner institutions</div>
            </div>
            <div className="sa-card sa-card-purple">
              <div className="sa-card-label">Expected Fees</div>
              <div className="sa-card-value">{fmtFee(summary.expectedFees)}</div>
              <div className="sa-card-sub">Pending bookings</div>
            </div>
            <div className="sa-card sa-card-indigo">
              <div className="sa-card-label">Bookings Under Agreements</div>
              <div className="sa-card-value">{summary.bookingsUnderAgreements ?? '—'}</div>
              <div className="sa-card-sub">Total bookings via sharing</div>
            </div>
            <div className="sa-card sa-card-red">
              <div className="sa-card-label">No-Show Rate</div>
              <div className="sa-card-value">{fmtPct(summary.noShowRate)}</div>
              <div className="sa-card-sub">Of attended sessions</div>
            </div>
            <div className="sa-card sa-card-cyan">
              <div className="sa-card-label">External Share</div>
              <div className="sa-card-value">{fmtPct(summary.externalSharePercent)}</div>
              <div className="sa-card-sub">Of total equipment usage</div>
            </div>
          </div>
          <div className="sa-cards-row">
            <div className="sa-stat-chip">
              <span className="sa-stat-num">{summary.activeAgreements ?? 0}</span>
              <span className="sa-stat-lbl">Active Agreements</span>
            </div>
            <div className="sa-stat-chip">
              <span className="sa-stat-num">{summary.partnerCount ?? 0}</span>
              <span className="sa-stat-lbl">Partner Institutions</span>
            </div>
            <div className="sa-stat-chip sa-stat-warn">
              <span className="sa-stat-num">{summary.agreementsExpiringSoon ?? 0}</span>
              <span className="sa-stat-lbl">Expiring in 30 Days</span>
            </div>
          </div>
        </>
      )}

      {/* Trends Chart */}
      {trends.length > 0 && (
        <div className="sa-section">
          <h2 className="sa-section-title">Sharing Trends</h2>
          <div className="sa-chart-legend">
            <span className="sa-legend-dot sa-blue"></span><span>Hours Provided</span>
            <span className="sa-legend-dot sa-green" style={{marginLeft:16}}></span><span>Hours Used</span>
          </div>
          <div className="sa-chart-scroll">
            <div className="sa-chart">
              {trends.map((t, i) => (
                <div key={i} className="sa-chart-col">
                  <div className="sa-chart-bars">
                    <div className="sa-bar sa-bar-blue" style={{height: `${((t.hoursProvided||0)/maxHours)*120}px`}} title={`Provided: ${fmtHours(t.hoursProvided)}`}></div>
                    <div className="sa-bar sa-bar-green" style={{height: `${((t.hoursUsed||0)/maxHours)*120}px`}} title={`Used: ${fmtHours(t.hoursUsed)}`}></div>
                  </div>
                  <div className="sa-chart-label">{t.periodLabel}</div>
                </div>
              ))}
            </div>
          </div>
          <div className="sa-chart-legend" style={{marginTop:12}}>
            <span className="sa-legend-dot" style={{background:'#0d9488'}}></span><span>Fees Earned</span>
            <span className="sa-legend-dot" style={{background:'#f97316',marginLeft:16}}></span><span>Fees Owed</span>
          </div>
          <div className="sa-chart-scroll">
            <div className="sa-chart">
              {(() => {
                const maxFee = Math.max(...trends.map(t => Math.max(Number(t.feesEarned)||0, Number(t.feesOwed)||0)), 1)
                return trends.map((t, i) => (
                  <div key={i} className="sa-chart-col">
                    <div className="sa-chart-bars">
                      <div className="sa-bar" style={{height:`${((Number(t.feesEarned)||0)/maxFee)*80}px`,background:'#0d9488'}} title={`Earned: ${fmtFee(t.feesEarned)}`}></div>
                      <div className="sa-bar" style={{height:`${((Number(t.feesOwed)||0)/maxFee)*80}px`,background:'#f97316'}} title={`Owed: ${fmtFee(t.feesOwed)}`}></div>
                    </div>
                    <div className="sa-chart-label">{t.periodLabel}</div>
                  </div>
                ))
              })()}
            </div>
          </div>
        </div>
      )}

      {/* Most Shared Equipment */}
      <div className="sa-section">
        <div className="sa-section-header">
          <h2 className="sa-section-title">Most Shared Equipment</h2>
        </div>
        <div className="sa-table-wrap">
          <table className="sa-table">
            <thead><tr>
              <th style={{cursor:'pointer'}} onClick={() => toggleEquipSort('equipmentName')}>Equipment{sortIndicator(equipSortBy, equipSortDir, 'equipmentName')}</th>
              <th>Asset Tag</th>
              <th style={{cursor:'pointer'}} onClick={() => toggleEquipSort('hoursProvided')}>Hours Provided{sortIndicator(equipSortBy, equipSortDir, 'hoursProvided')}</th>
              <th style={{cursor:'pointer'}} onClick={() => toggleEquipSort('feesEarned')}>Fees Earned{sortIndicator(equipSortBy, equipSortDir, 'feesEarned')}</th>
              <th style={{cursor:'pointer'}} onClick={() => toggleEquipSort('externalSharePercent')}>External Share %{sortIndicator(equipSortBy, equipSortDir, 'externalSharePercent')}</th>
              <th style={{cursor:'pointer'}} onClick={() => toggleEquipSort('bookingCount')}>Bookings{sortIndicator(equipSortBy, equipSortDir, 'bookingCount')}</th>
            </tr></thead>
            <tbody>
              {equipment.length === 0 ? (
                <tr><td colSpan={6} className="sa-empty">No shared equipment data for this period</td></tr>
              ) : equipment.map((e, i) => (
                <tr key={i}>
                  <td className="sa-bold">{e.equipmentName}</td>
                  <td><span className="sa-tag">{e.assetTag}</span></td>
                  <td>{fmtHours(e.hoursProvided)}</td>
                  <td className="sa-fee">{fmtFee(e.feesEarned)}</td>
                  <td><div className="sa-progress-wrap"><div className="sa-progress-bar" style={{width:`${Math.min(100,e.externalSharePercent||0)}%`}}></div><span>{fmtPct(e.externalSharePercent)}</span></div></td>
                  <td>{e.bookingCount}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <div className="sa-pagination">
          <button disabled={equipPage === 0} onClick={() => setEquipPage(p => p - 1)}>← Prev</button>
          <span>Page {equipPage + 1}</span>
          <button disabled={equipment.length < PAGE_SIZE} onClick={() => setEquipPage(p => p + 1)}>Next →</button>
        </div>
      </div>

      {/* Partners Table */}
      <div className="sa-section">
        <div className="sa-section-header">
          <h2 className="sa-section-title">Partner Institutions</h2>
          <p className="sa-section-sub">Click a row to view the full partnership report</p>
        </div>
        <div className="sa-table-wrap">
          <table className="sa-table">
            <thead><tr>
              <th style={{cursor:'pointer'}} onClick={() => togglePartnerSort('partnerInstitutionName')}>Partner Institution{sortIndicator(partnerSortBy, partnerSortDir, 'partnerInstitutionName')}</th>
              <th style={{cursor:'pointer'}} onClick={() => togglePartnerSort('hoursProvided')}>Hours Provided{sortIndicator(partnerSortBy, partnerSortDir, 'hoursProvided')}</th>
              <th style={{cursor:'pointer'}} onClick={() => togglePartnerSort('hoursUsed')}>Hours Used{sortIndicator(partnerSortBy, partnerSortDir, 'hoursUsed')}</th>
              <th style={{cursor:'pointer'}} onClick={() => togglePartnerSort('feesEarned')}>Fees Earned{sortIndicator(partnerSortBy, partnerSortDir, 'feesEarned')}</th>
              <th style={{cursor:'pointer'}} onClick={() => togglePartnerSort('feesOwed')}>Fees Owed{sortIndicator(partnerSortBy, partnerSortDir, 'feesOwed')}</th>
              <th style={{cursor:'pointer'}} onClick={() => togglePartnerSort('balance')}>Balance{sortIndicator(partnerSortBy, partnerSortDir, 'balance')}</th>
              <th style={{cursor:'pointer'}} onClick={() => togglePartnerSort('agreementCount')}>Agreements{sortIndicator(partnerSortBy, partnerSortDir, 'agreementCount')}</th>
              <th style={{cursor:'pointer'}} onClick={() => togglePartnerSort('bookingCount')}>Bookings{sortIndicator(partnerSortBy, partnerSortDir, 'bookingCount')}</th>
            </tr></thead>
            <tbody>
              {partners.length === 0 ? (
                <tr><td colSpan={8} className="sa-empty">No partner data for this period</td></tr>
              ) : partners.map((p, i) => {
                const balance = Number(p.balance || 0)
                const myId = institutionId || myInstitutionId
                return (
                  <tr
                    key={i}
                    className={myId ? 'sa-clickable' : ''}
                    onClick={() => myId && navigate(`/sharing/partnership-report?a=${myId}&b=${p.partnerInstitutionId}`, { state: { filters: currentFilters } })}
                  >
                    <td className="sa-bold">{p.partnerInstitutionName}</td>
                    <td>{fmtHours(p.hoursProvided)}</td>
                    <td>{fmtHours(p.hoursUsed)}</td>
                    <td className="sa-fee">{fmtFee(p.feesEarned)}</td>
                    <td className="sa-fee">{fmtFee(p.feesOwed)}</td>
                    <td className={balance >= 0 ? 'sa-balance-pos' : 'sa-balance-neg'}>
                      {balance >= 0 ? '+' : ''}{fmtFee(p.balance)}
                    </td>
                    <td>{p.agreementCount}</td>
                    <td>{p.bookingCount}</td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
        <div className="sa-pagination">
          <button disabled={partnerPage === 0} onClick={() => setPartnerPage(p => p - 1)}>← Prev</button>
          <span>Page {partnerPage + 1}</span>
          <button disabled={partners.length < PAGE_SIZE} onClick={() => setPartnerPage(p => p + 1)}>Next →</button>
        </div>
      </div>
    </div>
  )
}
