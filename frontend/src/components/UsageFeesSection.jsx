import { useState, useEffect } from 'react'
import { useSearchParams } from 'react-router-dom'
import { apiFetch } from '../services/api'
import { formatCurrency } from '../utils/formatters'

export default function UsageFeesSection({ agreementId, agreementTitle }) {
  const [searchParams, setSearchParams] = useSearchParams()
  const [feesData, setFeesData] = useState(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)

  const startDate = searchParams.get('feeStartDate') || ''
  const endDate = searchParams.get('feeEndDate') || ''

  const loadFees = async () => {
    if (!agreementId) return
    setLoading(true)
    setError(null)
    try {
      const q = new URLSearchParams()
      if (startDate) q.set('startDate', startDate)
      if (endDate) q.set('endDate', endDate)
      const queryStr = q.toString() ? `?${q.toString()}` : ''
      const res = await apiFetch(`/api/sharing/agreements/${agreementId}/usage-fees${queryStr}`)
      if (!res.ok) {
        const errJson = await res.json().catch(() => ({}))
        throw new Error(errJson.message || 'Failed to load usage fees')
      }
      const data = await res.json()
      setFeesData(data)
    } catch (err) {
      setError(err.message)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    loadFees()
  }, [agreementId, startDate, endDate])

  const handleFilterChange = (field, val) => {
    const next = new URLSearchParams(searchParams)
    if (val) {
      next.set(field, val)
    } else {
      next.delete(field)
    }
    setSearchParams(next)
  }

  const handleClearFilter = () => {
    const next = new URLSearchParams(searchParams)
    next.delete('feeStartDate')
    next.delete('feeEndDate')
    setSearchParams(next)
  }

  return (
    <div className="bg-white rounded-xl border border-slate-200 shadow-sm p-6 mt-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 border-b border-slate-100 pb-4 mb-4">
        <div>
          <h3 className="text-lg font-semibold text-slate-800">
            Usage Fees & Booking Log
          </h3>
          <p className="text-xs text-slate-500">
            {agreementTitle ? `Agreement: ${agreementTitle}` : 'Calculated by agreement hourly rate'}
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <label className="text-xs font-medium text-slate-600">Period:</label>
          <input
            type="date"
            value={startDate}
            onChange={(e) => handleFilterChange('feeStartDate', e.target.value)}
            className="px-2 py-1 text-xs border border-slate-300 rounded-md focus:ring-1 focus:ring-sky-500"
          />
          <span className="text-xs text-slate-400">to</span>
          <input
            type="date"
            value={endDate}
            onChange={(e) => handleFilterChange('feeEndDate', e.target.value)}
            className="px-2 py-1 text-xs border border-slate-300 rounded-md focus:ring-1 focus:ring-sky-500"
          />
          {(startDate || endDate) && (
            <button
              onClick={handleClearFilter}
              className="px-2 py-1 text-xs text-slate-600 hover:text-slate-900 border border-slate-300 rounded-md"
            >
              Clear
            </button>
          )}
          <button
            onClick={loadFees}
            className="px-3 py-1 text-xs bg-slate-100 hover:bg-slate-200 text-slate-700 rounded-md transition font-medium"
          >
            Refresh
          </button>
        </div>
      </div>

      {loading && (
        <div className="py-8 text-center text-slate-500 text-sm">
          Loading fee calculations...
        </div>
      )}

      {error && (
        <div className="p-4 bg-rose-50 border border-rose-200 rounded-lg text-rose-700 text-sm flex items-center justify-between">
          <span>{error}</span>
          <button
            onClick={loadFees}
            className="px-3 py-1 bg-rose-600 text-white rounded text-xs hover:bg-rose-700"
          >
            Retry
          </button>
        </div>
      )}

      {!loading && !error && feesData && (
        <>
          {feesData.items && feesData.items.length > 0 ? (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs text-slate-600 border-collapse">
                <thead>
                  <tr className="bg-slate-50 border-b border-slate-200 text-slate-700 font-semibold uppercase tracking-wider">
                    <th className="py-2.5 px-3">Booking Date</th>
                    <th className="py-2.5 px-3">Time Window</th>
                    <th className="py-2.5 px-3 text-right">Booked Hours</th>
                    <th className="py-2.5 px-3 text-right">Used Hours</th>
                    <th className="py-2.5 px-3 text-right">Estimated Fee</th>
                    <th className="py-2.5 px-3 text-right">Actual Fee</th>
                    <th className="py-2.5 px-3 text-center">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {feesData.items.map((item) => (
                    <tr key={item.bookingId} className="hover:bg-slate-50/70 transition">
                      <td className="py-2.5 px-3 font-medium text-slate-900">
                        {item.bookingDate || '-'}
                      </td>
                      <td className="py-2.5 px-3 font-mono text-[11px]">
                        {item.startTime ? new Date(item.startTime).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : ''} -{' '}
                        {item.endTime ? new Date(item.endTime).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : ''}
                      </td>
                      <td className="py-2.5 px-3 text-right font-mono">
                        {item.bookedHours != null ? `${Number(item.bookedHours).toFixed(2)}h` : '-'}
                      </td>
                      <td className="py-2.5 px-3 text-right font-mono">
                        {item.usedHours != null ? `${Number(item.usedHours).toFixed(2)}h` : '-'}
                      </td>
                      <td className="py-2.5 px-3 text-right font-semibold text-slate-700">
                        {item.estimatedFee != null ? formatCurrency(item.estimatedFee) : '-'}
                      </td>
                      <td className="py-2.5 px-3 text-right font-semibold text-emerald-600">
                        {item.actualFee != null ? formatCurrency(item.actualFee) : (
                          <span className="text-slate-400 font-normal" title="Pending session completion">-</span>
                        )}
                      </td>
                      <td className="py-2.5 px-3 text-center">
                        <span className={`inline-block px-2 py-0.5 rounded-full text-[10px] font-semibold ${
                          item.status === 'COMPLETED' ? 'bg-emerald-100 text-emerald-800' :
                          item.status === 'CONFIRMED' ? 'bg-sky-100 text-sky-800' :
                          item.status === 'IN_USE' ? 'bg-amber-100 text-amber-800' :
                          'bg-slate-100 text-slate-700'
                        }`}>
                          {item.status}
                        </span>
                      </td>
                    </tr>
                  ))}
                </tbody>
                <tfoot>
                  <tr className="bg-slate-100/80 border-t-2 border-slate-300 font-bold text-slate-900">
                    <td className="py-3 px-3" colSpan="2">
                      Total Amounts
                    </td>
                    <td className="py-3 px-3 text-right font-mono">
                      {feesData.totalBookedHours != null ? `${Number(feesData.totalBookedHours).toFixed(2)}h` : '0.00h'}
                    </td>
                    <td className="py-3 px-3 text-right font-mono">
                      {feesData.totalUsedHours != null ? `${Number(feesData.totalUsedHours).toFixed(2)}h` : '0.00h'}
                    </td>
                    <td className="py-3 px-3 text-right text-slate-800 font-semibold">
                      {formatCurrency(feesData.totalEstimatedFee || 0)}
                    </td>
                    <td className="py-3 px-3 text-right text-emerald-700 font-bold">
                      {formatCurrency(feesData.totalActualFee || 0)}
                    </td>
                    <td></td>
                  </tr>
                </tfoot>
              </table>
            </div>
          ) : (
            <div className="py-8 text-center text-slate-400 text-sm">
              No usage or booking records found for this agreement period.
            </div>
          )}
        </>
      )}
    </div>
  )
}

