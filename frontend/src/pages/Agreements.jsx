import { useState, useEffect } from 'react'
import { apiFetch } from '../services/api'
import { formatCurrency } from '../utils/formatters'
import UsageFeesSection from '../components/UsageFeesSection'
import SharingTabs from '../components/SharingTabs'

export default function Agreements() {
  const [agreements, setAgreements] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [actionSuccess, setActionSuccess] = useState(null)

  // Expandable grants state: { [agreementId]: { loading: boolean, grants: [] } }
  const [grantsMap, setGrantsMap] = useState({})
  const [expandedAgreements, setExpandedAgreements] = useState({})

  // Selected agreement for viewing usage fees
  const [selectedFeeAgreement, setSelectedFeeAgreement] = useState(null)

  // Revocation Modal
  const [revokeModal, setRevokeModal] = useState(null) // { type: 'AGREEMENT'|'GRANT', agreementId, userId }
  const [revokeReason, setRevokeReason] = useState('')
  const [revokeSubmitting, setRevokeSubmitting] = useState(false)
  const [revokeError, setRevokeError] = useState(null)

  const fetchAgreements = async () => {
    setLoading(true)
    setError(null)
    try {
      const res = await apiFetch('/api/sharing/agreements')
      if (!res.ok) {
        const errJson = await res.json().catch(() => ({}))
        throw new Error(errJson.message || 'Failed to fetch agreements')
      }
      const data = await res.json()
      setAgreements(data || [])
      if (data && data.length > 0 && !selectedFeeAgreement) {
        setSelectedFeeAgreement(data[0])
      }
    } catch (err) {
      setError(err.message)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    fetchAgreements()
  }, [])

  const toggleGrants = async (agreementId) => {
    const isExpanded = !!expandedAgreements[agreementId]
    setExpandedAgreements((prev) => ({ ...prev, [agreementId]: !isExpanded }))

    if (!isExpanded && !grantsMap[agreementId]) {
      setGrantsMap((prev) => ({ ...prev, [agreementId]: { loading: true, list: [] } }))
      try {
        const res = await apiFetch(`/api/sharing/agreements/${agreementId}/grants`)
        if (!res.ok) throw new Error('Failed to load access grants')
        const data = await res.json()
        setGrantsMap((prev) => ({ ...prev, [agreementId]: { loading: false, list: data || [] } }))
      } catch (err) {
        setGrantsMap((prev) => ({ ...prev, [agreementId]: { loading: false, list: [], error: err.message } }))
      }
    }
  }

  const openRevokeModal = (type, agreementId, userId = null) => {
    setRevokeModal({ type, agreementId, userId })
    setRevokeReason('')
    setRevokeError(null)
  }

  const handleExecuteRevoke = async (e) => {
    e.preventDefault()
    if (!revokeModal) return
    if (!revokeReason.trim()) {
      setRevokeError('Revocation reason is mandatory.')
      return
    }

    setRevokeSubmitting(true)
    setRevokeError(null)
    try {
      let endpoint = ''
      if (revokeModal.type === 'AGREEMENT') {
        endpoint = `/api/sharing/agreements/${revokeModal.agreementId}/revoke`
      } else {
        endpoint = `/api/sharing/agreements/${revokeModal.agreementId}/grants/${revokeModal.userId}/revoke`
      }

      const res = await apiFetch(endpoint, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ reason: revokeReason.trim() }),
      })

      if (!res.ok) {
        const errJson = await res.json().catch(() => ({}))
        throw new Error(errJson.message || 'Revocation failed')
      }

      setRevokeModal(null)
      setActionSuccess(`Successfully revoked ${revokeModal.type.toLowerCase()}! Affected future bookings cancelled.`)
      setTimeout(() => setActionSuccess(null), 5000)
      fetchAgreements()
      if (revokeModal.type === 'GRANT') {
        // Refresh grant list
        const gRes = await apiFetch(`/api/sharing/agreements/${revokeModal.agreementId}/grants`)
        if (gRes.ok) {
          const gData = await gRes.json()
          setGrantsMap((prev) => ({ ...prev, [revokeModal.agreementId]: { loading: false, list: gData } }))
        }
      }
    } catch (err) {
      setRevokeError(err.message)
    } finally {
      setRevokeSubmitting(false)
    }
  }

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8 space-y-8">
      <SharingTabs />
      <div>
        <h1 className="text-2xl font-bold text-slate-900 tracking-tight">
          Inter-Institution Sharing Agreements
        </h1>
        <p className="text-sm text-slate-500 mt-1">
          Manage partner agreements, monitor issued user grants, handle revocations, and track usage fees.
        </p>
      </div>

      {actionSuccess && (
        <div className="p-4 bg-emerald-50 border border-emerald-200 text-emerald-800 rounded-lg text-sm flex items-center justify-between">
          <span>{actionSuccess}</span>
          <button onClick={() => setActionSuccess(null)} className="text-emerald-700 font-bold">&times;</button>
        </div>
      )}

      {loading ? (
        <div className="py-20 text-center text-slate-400">
          <div className="inline-block animate-spin rounded-full h-8 w-8 border-4 border-sky-500 border-t-transparent mb-2"></div>
          <p className="text-sm">Loading sharing agreements...</p>
        </div>
      ) : error ? (
        <div className="p-6 bg-rose-50 border border-rose-200 rounded-xl text-center text-rose-700 text-sm">
          {error}
        </div>
      ) : agreements.length === 0 ? (
        <div className="py-16 text-center bg-white rounded-xl border border-slate-200 p-8">
          <p className="text-sm font-medium text-slate-600">No sharing agreements established yet.</p>
        </div>
      ) : (
        <div className="space-y-4">
          {agreements.map((agr) => {
            const isRevoked = agr.status === 'REVOKED'
            const isExpired = agr.agreementEndDate && new Date(agr.agreementEndDate) < new Date()
            const computedStatus = isRevoked ? 'REVOKED' : isExpired ? 'EXPIRED' : 'ACTIVE'

            return (
              <div
                key={agr.id}
                className={`bg-white rounded-xl border ${
                  selectedFeeAgreement?.id === agr.id ? 'border-sky-400 ring-1 ring-sky-300' : 'border-slate-200'
                } shadow-sm p-6 space-y-4 transition`}
              >
                <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 border-b border-slate-100 pb-3">
                  <div className="flex items-center gap-3">
                    <span className="text-base font-bold text-slate-900">
                      Agreement #{agr.id} &bull; Equipment #{agr.equipmentId}
                    </span>
                    <span
                      className={`px-2.5 py-0.5 rounded-full text-xs font-semibold ${
                        computedStatus === 'ACTIVE'
                          ? 'bg-emerald-100 text-emerald-800'
                          : computedStatus === 'REVOKED'
                          ? 'bg-rose-100 text-rose-800'
                          : 'bg-slate-100 text-slate-600'
                      }`}
                    >
                      {computedStatus}
                    </span>
                  </div>

                  <div className="flex items-center gap-2">
                    <button
                      onClick={() => setSelectedFeeAgreement(agr)}
                      className={`px-3 py-1.5 text-xs font-medium rounded-lg border transition ${
                        selectedFeeAgreement?.id === agr.id
                          ? 'bg-sky-50 border-sky-300 text-sky-700'
                          : 'border-slate-300 text-slate-700 hover:bg-slate-50'
                      }`}
                    >
                      {selectedFeeAgreement?.id === agr.id ? 'Viewing Usage Fees' : 'View Fees'}
                    </button>

                    {computedStatus === 'ACTIVE' && (
                      <button
                        onClick={() => openRevokeModal('AGREEMENT', agr.id)}
                        className="px-3 py-1.5 text-xs font-semibold text-rose-700 hover:bg-rose-50 border border-rose-300 rounded-lg transition"
                      >
                        Revoke Agreement
                      </button>
                    )}
                  </div>
                </div>

                {/* Details Grid */}
                <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 text-xs">
                  <div>
                    <span className="text-slate-400 block font-medium">Owner Institution:</span>
                    <span className="font-semibold text-slate-800">Institution #{agr.ownerInstitutionId}</span>
                  </div>
                  <div>
                    <span className="text-slate-400 block font-medium">Partner Institution:</span>
                    <span className="font-semibold text-slate-800">Institution #{agr.partnerInstitutionId}</span>
                  </div>
                  <div>
                    <span className="text-slate-400 block font-medium">Validity Period:</span>
                    <span className="font-semibold text-slate-800 font-mono">
                      {agr.agreementStartDate} to {agr.agreementEndDate}
                    </span>
                  </div>
                  <div>
                    <span className="text-slate-400 block font-medium">Agreed Fee:</span>
                    <span className="font-bold text-slate-900">{formatCurrency(agr.feePerHour)} / hr</span>
                  </div>
                </div>

                {agr.allowedHours && (
                  <div className="text-xs text-slate-600 bg-slate-50 p-2 rounded border border-slate-100 flex items-center gap-2">
                    <span className="font-semibold">Allowed Hours:</span>
                    <span className="font-mono text-sky-700">{agr.allowedHours}</span>
                  </div>
                )}

                {isRevoked && agr.revocationReason && (
                  <div className="text-xs text-rose-800 bg-rose-50 p-2.5 rounded border border-rose-200">
                    <strong>Revocation Reason:</strong> &ldquo;{agr.revocationReason}&rdquo;
                  </div>
                )}

                {/* Associated Grants Toggle */}
                <div className="pt-2 border-t border-slate-100">
                  <button
                    onClick={() => toggleGrants(agr.id)}
                    className="text-xs font-semibold text-sky-600 hover:text-sky-800 flex items-center gap-1"
                  >
                    <span>{expandedAgreements[agr.id] ? '▲ Hide' : '▼ View'} Associated Access Grants</span>
                  </button>

                  {expandedAgreements[agr.id] && (
                    <div className="mt-3 bg-slate-50 rounded-lg p-3 border border-slate-200 text-xs space-y-2">
                      {grantsMap[agr.id]?.loading ? (
                        <p className="text-slate-500">Loading grants...</p>
                      ) : grantsMap[agr.id]?.list && grantsMap[agr.id].list.length > 0 ? (
                        <div className="space-y-2">
                          {grantsMap[agr.id].list.map((g) => (
                            <div
                              key={g.id}
                              className="bg-white p-2.5 rounded border border-slate-200 flex items-center justify-between"
                            >
                              <div>
                                <span className="font-medium text-slate-800">User #{g.userId}</span>
                                <span className="text-slate-400 ml-2">
                                  Granted: {new Date(g.grantedAt).toLocaleDateString()}
                                </span>
                                <span className={`ml-3 px-2 py-0.5 rounded text-[10px] font-semibold ${
                                  g.status === 'ACTIVE' ? 'bg-emerald-100 text-emerald-800' : 'bg-rose-100 text-rose-800'
                                }`}>
                                  {g.status}
                                </span>
                                {g.revocationReason && (
                                  <p className="text-[11px] text-rose-700 mt-1">Reason: {g.revocationReason}</p>
                                )}
                              </div>

                              {g.status === 'ACTIVE' && computedStatus === 'ACTIVE' && (
                                <button
                                  onClick={() => openRevokeModal('GRANT', agr.id, g.userId)}
                                  className="px-2.5 py-1 text-[11px] font-semibold text-rose-600 hover:bg-rose-50 border border-rose-200 rounded"
                                >
                                  Revoke Grant
                                </button>
                              )}
                            </div>
                          ))}
                        </div>
                      ) : (
                        <p className="text-slate-400">No access grants found for this agreement.</p>
                      )}
                    </div>
                  )}
                </div>
              </div>
            )
          })}
        </div>
      )}

      {/* Usage Fees Section for Selected Agreement */}
      {selectedFeeAgreement && (
        <UsageFeesSection
          agreementId={selectedFeeAgreement.id}
          agreementTitle={`Agreement #${selectedFeeAgreement.id} (Equip #${selectedFeeAgreement.equipmentId})`}
        />
      )}

      {/* Revocation Modal */}
      {revokeModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 backdrop-blur-sm p-4">
          <div className="bg-white rounded-2xl max-w-md w-full p-6 shadow-xl border border-slate-100 space-y-4">
            <h3 className="text-lg font-bold text-slate-900 text-rose-600">
              Revoke {revokeModal.type === 'AGREEMENT' ? 'Sharing Agreement' : 'User Access Grant'}
            </h3>
            <p className="text-xs text-slate-600">
              Revoking will immediately cancel all pending and confirmed future bookings associated with this {revokeModal.type === 'AGREEMENT' ? 'agreement' : 'grant'}, and release the time slots to waitlist users.
            </p>

            {revokeError && (
              <div className="p-3 bg-rose-50 border border-rose-200 text-rose-700 text-xs rounded-lg">
                {revokeError}
              </div>
            )}

            <form onSubmit={handleExecuteRevoke} className="space-y-4 text-xs">
              <div>
                <label className="block font-medium text-slate-700 mb-1">
                  Mandatory Revocation Reason <span className="text-rose-500">*</span>
                </label>
                <textarea
                  rows="3"
                  value={revokeReason}
                  onChange={(e) => setRevokeReason(e.target.value)}
                  maxLength={500}
                  placeholder="Specify reason for revocation..."
                  className="w-full p-2 border border-slate-300 rounded-lg focus:ring-2 focus:ring-rose-500 outline-none text-xs"
                  required
                />
                <span className="text-[10px] text-slate-400 block text-right">
                  {revokeReason.length}/500
                </span>
              </div>

              <div className="flex justify-end gap-3 pt-2">
                <button
                  type="button"
                  onClick={() => setRevokeModal(null)}
                  className="px-4 py-2 border border-slate-300 text-slate-700 rounded-lg font-medium hover:bg-slate-50"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={revokeSubmitting}
                  className="px-4 py-2 bg-rose-600 hover:bg-rose-700 text-white rounded-lg font-semibold shadow-sm disabled:opacity-50"
                >
                  {revokeSubmitting ? 'Revoking...' : 'Confirm Revocation'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  )
}

