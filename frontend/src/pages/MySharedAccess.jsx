import { useState, useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import { apiFetch } from '../services/api'
import { formatCurrency } from '../utils/formatters'
import UsageFeesSection from '../components/UsageFeesSection'
import SharingTabs from '../components/SharingTabs'

export default function MySharedAccess() {
  const navigate = useNavigate()
  const [agreements, setAgreements] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [selectedAgreement, setSelectedAgreement] = useState(null)

  const fetchMyAccess = async () => {
    setLoading(true)
    setError(null)
    try {
      const res = await apiFetch('/api/sharing/my-access')
      if (!res.ok) {
        const errJson = await res.json().catch(() => ({}))
        throw new Error(errJson.message || 'Failed to load shared access agreements')
      }
      const data = await res.json()
      setAgreements(data || [])
      if (data && data.length > 0 && !selectedAgreement) {
        setSelectedAgreement(data[0])
      }
    } catch (err) {
      setError(err.message)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    fetchMyAccess()
  }, [])

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8 space-y-8">
      <SharingTabs />
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-slate-900 tracking-tight">
            My Shared Access
          </h1>
          <p className="text-sm text-slate-500 mt-1">
            Active external laboratory equipment agreements and grants available for you to book.
          </p>
        </div>
        <button
          onClick={() => navigate('/sharing/discovery')}
          className="px-4 py-2 bg-sky-600 hover:bg-sky-700 text-white text-sm font-semibold rounded-lg shadow-sm transition"
        >
          Discover More Equipment
        </button>
      </div>

      {loading ? (
        <div className="py-20 text-center text-slate-400">
          <div className="inline-block animate-spin rounded-full h-8 w-8 border-4 border-sky-500 border-t-transparent mb-2"></div>
          <p className="text-sm">Loading your shared access grants...</p>
        </div>
      ) : error ? (
        <div className="p-6 bg-rose-50 border border-rose-200 rounded-xl text-center text-rose-700 text-sm">
          {error}
        </div>
      ) : agreements.length === 0 ? (
        <div className="py-16 text-center bg-white rounded-xl border border-slate-200 p-8 space-y-3">
          <p className="text-base font-medium text-slate-700">No active shared access agreements found.</p>
          <p className="text-xs text-slate-500">
            You do not currently hold any active access grants for external equipment.
          </p>
          <button
            onClick={() => navigate('/sharing/discovery')}
            className="px-4 py-2 bg-sky-600 text-white text-xs font-semibold rounded-lg hover:bg-sky-700 transition"
          >
            Browse Shared Equipment
          </button>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
          {agreements.map((agr) => {
            const isSelected = selectedAgreement?.agreementId === agr.agreementId
            return (
              <div
                key={agr.agreementId}
                className={`bg-white rounded-xl border ${
                  isSelected ? 'border-sky-500 ring-2 ring-sky-200' : 'border-slate-200'
                } shadow-sm hover:shadow-md transition p-6 flex flex-col justify-between space-y-4`}
              >
                <div className="space-y-3">
                  <div className="flex justify-between items-start gap-2">
                    <div>
                      <h3 className="text-base font-bold text-slate-900 line-clamp-1" title={agr.equipmentName}>
                        {agr.equipmentName}
                      </h3>
                      <p className="text-xs text-slate-500 font-mono">
                        Tag: {agr.assetTag || 'N/A'}
                      </p>
                    </div>
                    <span className="text-sm font-bold text-slate-900 bg-sky-50 px-2.5 py-1 rounded-md text-sky-700">
                      {formatCurrency(agr.feePerHour)}/hr
                    </span>
                  </div>

                  <div className="bg-slate-50 rounded-lg p-3 text-xs space-y-1.5 border border-slate-100">
                    <div className="flex justify-between">
                      <span className="text-slate-500">Institution:</span>
                      <span className="font-semibold text-slate-800">{agr.ownerInstitutionName}</span>
                    </div>
                    <div className="flex justify-between">
                      <span className="text-slate-500">Valid Through:</span>
                      <span className="font-semibold text-slate-800">{agr.agreementEndDate || 'Indefinite'}</span>
                    </div>
                    {agr.allowedHours && (
                      <div className="flex justify-between">
                        <span className="text-slate-500">Allowed Hours:</span>
                        <span className="font-mono text-sky-700">{agr.allowedHours}</span>
                      </div>
                    )}
                    <div className="flex justify-between">
                      <span className="text-slate-500">Notice Required:</span>
                      <span className="text-slate-700">{agr.minimumNoticeHours || 0}h minimum</span>
                    </div>
                    <div className="flex justify-between">
                      <span className="text-slate-500">Max Duration:</span>
                      <span className="text-slate-700">{agr.maximumBookingHours || 24}h maximum</span>
                    </div>
                  </div>
                </div>

                <div className="pt-2 border-t border-slate-100 flex items-center justify-between gap-2">
                  <button
                    onClick={() => setSelectedAgreement(agr)}
                    className="text-xs font-medium text-slate-600 hover:text-slate-900"
                  >
                    {isSelected ? '✓ Viewing Fees' : 'View Usage Fees'}
                  </button>
                  <button
                    onClick={() =>
                      navigate(
                        `/booking-calendar?equipmentId=${agr.equipmentId}&agreementId=${agr.agreementId}`
                      )
                    }
                    className="px-4 py-2 bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-bold rounded-lg shadow-sm transition"
                  >
                    Book Equipment
                  </button>
                </div>
              </div>
            )
          })}
        </div>
      )}

      {/* Usage Fees Section */}
      {selectedAgreement && (
        <UsageFeesSection
          agreementId={selectedAgreement.agreementId}
          agreementTitle={`${selectedAgreement.equipmentName} (${selectedAgreement.ownerInstitutionName})`}
        />
      )}
    </div>
  )
}

