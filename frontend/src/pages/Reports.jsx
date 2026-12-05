import { useCallback, useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid } from 'recharts'
import api from '../api/axiosInstance'
import UtilizationTabs from '../components/UtilizationTabs'
import '../styles/MaintenanceWorkflow.css'

export default function Reports() {
  const [searchParams, setSearchParams] = useSearchParams()
  const selectedType = searchParams.get('type') || ''
  const start = searchParams.get('start') || new Date(Date.now() - 30 * 86400 * 1000).toISOString().slice(0, 10)
  const end = searchParams.get('end') || new Date().toISOString().slice(0, 10)
  const departmentId = searchParams.get('departmentId') || ''

  const [reports, setReports] = useState([])
  const [departments, setDepartments] = useState([])
  const [preview, setPreview] = useState(null)
  const [loading, setLoading] = useState(true)
  const [previewLoading, setPreviewLoading] = useState(false)
  const [exporting, setExporting] = useState('')
  const [error, setError] = useState('')

  useEffect(() => {
    setLoading(true)
    Promise.all([
      api.get('/api/reports'),
      api.get('/api/departments').catch(() => ({ data: [] })),
    ])
      .then(([repRes, deptRes]) => {
        const list = Array.isArray(repRes.data) ? repRes.data : []
        setReports(list)
        setDepartments(Array.isArray(deptRes.data) ? deptRes.data : [])
        if (!selectedType && list.length > 0) {
          setSearchParams({ type: list[0].type, start, end, ...(departmentId ? { departmentId } : {}) }, { replace: true })
        }
      })
      .catch((err) => setError(err?.response?.data?.message || err?.message || 'Unable to load available reports.'))
      .finally(() => setLoading(false))
  }, []) // eslint-disable-line react-hooks/exhaustive-deps

  const loadPreview = useCallback(async () => {
    if (!selectedType) return
    setPreviewLoading(true)
    setError('')
    try {
      const params = { start, end }
      if (departmentId) params.departmentId = departmentId
      const res = await api.get(`/api/reports/${selectedType}`, { params })
      setPreview(res.data)
    } catch (err) {
      setPreview(null)
      setError(err?.response?.data?.message || err?.message || 'Unable to load report preview.')
    } finally {
      setPreviewLoading(false)
    }
  }, [selectedType, start, end, departmentId])

  useEffect(() => {
    loadPreview()
  }, [loadPreview])

  function updateFilter(patch) {
    const next = {
      type: patch.type !== undefined ? patch.type : selectedType,
      start: patch.start !== undefined ? patch.start : start,
      end: patch.end !== undefined ? patch.end : end,
    }
    const nextDept = patch.departmentId !== undefined ? patch.departmentId : departmentId
    if (nextDept) next.departmentId = nextDept
    setSearchParams(next)
  }

  async function handleExport(format) {
    if (!selectedType) return
    setExporting(format)
    setError('')
    try {
      const params = { format, start, end }
      if (departmentId) params.departmentId = departmentId
      const res = await api.get(`/api/reports/${selectedType}/export`, {
        params,
        responseType: 'blob',
      })
      const disposition = res.headers['content-disposition'] || ''
      const match = disposition.match(/filename="?([^"]+)"?/)
      const filename = match ? match[1] : `${selectedType.toLowerCase()}.${format}`
      const blobUrl = URL.createObjectURL(res.data)
      const a = document.createElement('a')
      a.href = blobUrl
      a.download = filename
      document.body.appendChild(a)
      a.click()
      a.remove()
      URL.revokeObjectURL(blobUrl)
    } catch (err) {
      if (err?.response?.data instanceof Blob) {
        try {
          const text = await err.response.data.text()
          const parsed = JSON.parse(text)
          setError(parsed.message || parsed.error || 'Export failed.')
        } catch {
          setError('Export failed. Check permissions or narrow the date range.')
        }
      } else {
        setError(err?.response?.data?.message || err?.message || 'Export failed.')
      }
    } finally {
      setExporting('')
    }
  }

  return (
    <section className="page-container mw-page">
      <div className="mw-header">
        <div>
          <p className="page-eyebrow">ANALYTICS &amp; EXPORTS</p>
          <h1>Reports &amp; Export</h1>
        </div>
        <div className="mw-header-actions">
          <button
            type="button"
            className="primary-button"
            disabled={!selectedType || Boolean(exporting)}
            onClick={() => handleExport('pdf')}
          >
            {exporting === 'pdf' ? 'Generating PDF…' : 'Export PDF'}
          </button>
          <button
            type="button"
            className="secondary-button"
            disabled={!selectedType || Boolean(exporting)}
            onClick={() => handleExport('xlsx')}
          >
            {exporting === 'xlsx' ? 'Generating Excel…' : 'Export Excel'}
          </button>
        </div>
      </div>

      <UtilizationTabs />

      {error && <div className="module-alert" role="alert">{error}</div>}

      {loading ? (
        <p role="status">Loading available reports…</p>
      ) : reports.length === 0 ? (
        <div className="booking-form-card">No reports are available for your role.</div>
      ) : (
        <>
          <div className="mw-cards">
            {reports.map((r) => (
              <button
                key={r.type}
                type="button"
                onClick={() => updateFilter({ type: r.type })}
                className="mw-stat-card"
                style={{
                  textAlign: 'left',
                  cursor: 'pointer',
                  borderColor: selectedType === r.type ? '#2563eb' : '#e2e8f0',
                  background: selectedType === r.type ? '#eff6ff' : '#ffffff',
                }}
              >
                <strong>{r.title}</strong>
                <div style={{ fontSize: '0.82rem', color: '#475569', marginTop: '0.25rem' }}>{r.description}</div>
              </button>
            ))}
          </div>

          <div className="mw-filters">
            <div className="form-field">
              <label htmlFor="rep-start">From</label>
              <input id="rep-start" type="date" value={start} onChange={(e) => updateFilter({ start: e.target.value })} />
            </div>
            <div className="form-field">
              <label htmlFor="rep-end">To</label>
              <input id="rep-end" type="date" value={end} onChange={(e) => updateFilter({ end: e.target.value })} />
            </div>
            <div className="form-field">
              <label htmlFor="rep-dept">Department (optional)</label>
              <select id="rep-dept" value={departmentId} onChange={(e) => updateFilter({ departmentId: e.target.value })}>
                <option value="">All permitted departments</option>
                {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
              </select>
            </div>
          </div>

          {previewLoading ? (
            <p role="status">Generating report preview…</p>
          ) : preview && (
            <>
              {preview.chartData?.length > 0 && (
                <div className="booking-form-card">
                  <h2 style={{ marginTop: 0 }}>{preview.title} — Chart</h2>
                  <div style={{ width: '100%', height: 280 }}>
                    <ResponsiveContainer>
                      <BarChart data={preview.chartData}>
                        <CartesianGrid strokeDasharray="3 3" />
                        <XAxis dataKey="label" />
                        <YAxis />
                        <Tooltip />
                        <Bar dataKey="value" fill="#2563eb" />
                      </BarChart>
                    </ResponsiveContainer>
                  </div>
                </div>
              )}

              {(preview.tables || []).map((t, idx) => (
                <div key={idx} className="booking-form-card">
                  <h2 style={{ marginTop: 0 }}>{t.title}</h2>
                  {t.totals && Object.keys(t.totals).length > 0 && (
                    <div style={{ display: 'flex', gap: '0.75rem', flexWrap: 'wrap', marginBottom: '0.75rem' }}>
                      {Object.entries(t.totals).map(([k, v]) => (
                        <span key={k} className="mw-badge mw-badge-assigned">{k}: {String(v)}</span>
                      ))}
                    </div>
                  )}
                  <div className="mw-table-wrap">
                    {t.rows?.length ? (
                      <table className="mw-table">
                        <thead>
                          <tr>{t.columns.map((c) => <th key={c}>{c}</th>)}</tr>
                        </thead>
                        <tbody>
                          {t.rows.map((r, rIdx) => (
                            <tr key={rIdx}>
                              {r.map((cell, cIdx) => <td key={cIdx}>{cell != null ? String(cell) : '—'}</td>)}
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    ) : <div style={{ padding: '1rem' }}>No rows for the selected period.</div>}
                  </div>
                </div>
              ))}
            </>
          )}
        </>
      )}
    </section>
  )
}
