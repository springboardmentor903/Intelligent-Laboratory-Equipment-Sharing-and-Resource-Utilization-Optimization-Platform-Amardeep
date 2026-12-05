import { useState, useEffect } from 'react'
import { useSearchParams } from 'react-router-dom'
import { apiFetch } from '../services/api'
import { useAuth } from '../context/AuthContext'
import SharingTabs from '../components/SharingTabs'

export default function AccessRequests() {
  const { user } = useAuth()
  const [searchParams, setSearchParams] = useSearchParams()

  const activeTab = searchParams.get('tab') || 'my' // 'my' | 'department' | 'outgoing' | 'incoming'

  const [requests, setRequests] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [actionSuccess, setActionSuccess] = useState(null)

  // Action modals
  const [activeAction, setActiveAction] = useState(null) // { type: 'FORWARD'|'REJECT'|'APPROVE'|'WITHDRAW', request }
  const [actionRemarks, setActionRemarks] = useState('')
  const [actionSubmitting, setActionSubmitting] = useState(false)
  const [actionError, setActionError] = useState(null)

  const isDeptHead = user?.roles?.includes('DEPARTMENT_HEAD')
  const isInstAdmin = user?.roles?.includes('INSTITUTION_ADMIN') || user?.roles?.includes('SYSTEM_ADMIN')

  const fetchRequests = async () => {
    setLoading(true)
    setError(null)
    try {
      let endpoint = '/api/sharing/requests/my'
      if (activeTab === 'department') {
        endpoint = '/api/sharing/requests/department'
      } else if (activeTab === 'outgoing') {
        endpoint = '/api/sharing/requests/outgoing'
      } else if (activeTab === 'incoming') {
        endpoint = '/api/sharing/requests/incoming'
      }

      const res = await apiFetch(endpoint)
      if (!res.ok) {
        const errJson = await res.json().catch(() => ({}))
        throw new Error(errJson.message || 'Failed to load access requests')
      }
      const data = await res.json()
      setRequests(data || [])
    } catch (err) {
      setError(err.message)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    fetchRequests()
  }, [activeTab])

  const setTab = (tab) => {
    const next = new URLSearchParams(searchParams)
    next.set('tab', tab)
    setSearchParams(next)
  }

  const openActionModal = (type, req) => {
    setActiveAction({ type, request: req })
    setActionRemarks('')
    setActionError(null)
  }

  const handleExecuteAction = async (e) => {
    e.preventDefault()
    if (!activeAction) return

    const { type, request } = activeAction
    if (type === 'REJECT' && !actionRemarks.trim()) {
      setActionError('Rejection remarks are mandatory.')
      return
    }
    if (actionRemarks.trim().length > 500) {
      setActionError('Remarks must not exceed 500 characters.')
      return
    }

    setActionSubmitting(true)
    setActionError(null)
    try {
      let endpoint = ''
      let body = null

      if (type === 'FORWARD') {
        endpoint = `/api/sharing/requests/${request.id}/forward`
        body = { remarks: actionRemarks.trim() || null }
      } else if (type === 'REJECT') {
        endpoint = `/api/sharing/requests/${request.id}/reject`
        body = { remarks: actionRemarks.trim() }
      } else if (type === 'APPROVE') {
        endpoint = `/api/sharing/requests/${request.id}/approve`
      } else if (type === 'WITHDRAW') {
        endpoint = `/api/sharing/requests/${request.id}/withdraw`
      }

      const res = await apiFetch(endpoint, {
        method: 'POST',
        headers: body ? { 'Content-Type': 'application/json' } : undefined,
        body: body ? JSON.stringify(body) : undefined,
      })

      if (!res.ok) {
        const errJson = await res.json().catch(() => ({}))
        throw new Error(errJson.message || `Failed to ${type.toLowerCase()} request`)
      }

      setActiveAction(null)
      setActionSuccess(`Request #${request.id} successfully ${type.toLowerCase()}ed!`)
      setTimeout(() => setActionSuccess(null), 5000)
      fetchRequests()
    } catch (err) {
      setActionError(err.message)
    } finally {
      setActionSubmitting(false)
    }
  }

  const getStatusBadge = (status) => {
    switch (status) {
      case 'PENDING':
        return <span className="px-2 py-0.5 rounded-full text-xs font-semibold bg-amber-100 text-amber-800">Pending Institution Endorsement</span>
      case 'FORWARDED':
        return <span className="px-2 py-0.5 rounded-full text-xs font-semibold bg-blue-100 text-blue-800">Forwarded (Pending Owner Approval)</span>
      case 'APPROVED':
        return <span className="px-2 py-0.5 rounded-full text-xs font-semibold bg-emerald-100 text-emerald-800">Approved & Active</span>
      case 'REJECTED':
        return <span className="px-2 py-0.5 rounded-full text-xs font-semibold bg-rose-100 text-rose-800">Rejected</span>
      case 'WITHDRAWN':
        return <span className="px-2 py-0.5 rounded-full text-xs font-semibold bg-slate-100 text-slate-700">Withdrawn</span>
      default:
        return <span className="px-2 py-0.5 rounded-full text-xs font-semibold bg-slate-100 text-slate-700">{status}</span>
    }
  }

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8 space-y-6">
      <SharingTabs />
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-slate-900 tracking-tight">
            Inter-Institution Access Requests
          </h1>
          <p className="text-sm text-slate-500 mt-1">
            Manage two-step endorsement and approval workflows for external shared equipment.
          </p>
        </div>
      </div>

      {actionSuccess && (
        <div className="p-4 bg-emerald-50 border border-emerald-200 text-emerald-800 rounded-lg text-sm flex items-center justify-between">
          <span>{actionSuccess}</span>
          <button onClick={() => setActionSuccess(null)} className="text-emerald-700 font-bold">&times;</button>
        </div>
      )}

      {/* Navigation Tabs */}
      <div className="border-b border-slate-200">
        <nav className="flex space-x-6 text-sm font-medium">
          <button
            onClick={() => setTab('my')}
            className={`pb-3 px-1 border-b-2 font-semibold transition ${
              activeTab === 'my'
                ? 'border-sky-600 text-sky-600'
                : 'border-transparent text-slate-500 hover:text-slate-800'
            }`}
          >
            My Requests
          </button>
          {isDeptHead && (
            <button
              onClick={() => setTab('department')}
              className={`pb-3 px-1 border-b-2 font-semibold transition ${
                activeTab === 'department'
                  ? 'border-sky-600 text-sky-600'
                  : 'border-transparent text-slate-500 hover:text-slate-800'
              }`}
            >
              Department Requests (Read-Only)
            </button>
          )}
          {isInstAdmin && (
            <>
              <button
                onClick={() => setTab('outgoing')}
                className={`pb-3 px-1 border-b-2 font-semibold transition ${
                  activeTab === 'outgoing'
                    ? 'border-sky-600 text-sky-600'
                    : 'border-transparent text-slate-500 hover:text-slate-800'
                }`}
              >
                Outgoing Requests (Review & Forward)
              </button>
              <button
                onClick={() => setTab('incoming')}
                className={`pb-3 px-1 border-b-2 font-semibold transition ${
                  activeTab === 'incoming'
                    ? 'border-sky-600 text-sky-600'
                    : 'border-transparent text-slate-500 hover:text-slate-800'
                }`}
              >
                Incoming Requests (Owner Approval)
              </button>
            </>
          )}
        </nav>
      </div>

      {/* Content Table/List */}
      {loading ? (
        <div className="py-20 text-center text-slate-400">
          <div className="inline-block animate-spin rounded-full h-8 w-8 border-4 border-sky-500 border-t-transparent mb-2"></div>
          <p className="text-sm">Loading access requests...</p>
        </div>
      ) : error ? (
        <div className="p-6 bg-rose-50 border border-rose-200 rounded-xl text-center text-rose-700 text-sm">
          {error}
        </div>
      ) : requests.length === 0 ? (
        <div className="py-16 text-center bg-white rounded-xl border border-slate-200 p-8">
          <p className="text-sm font-medium text-slate-600">No requests found in this tab.</p>
        </div>
      ) : (
        <div className="space-y-4">
          {requests.map((req) => (
            <div
              key={req.id}
              className="bg-white rounded-xl border border-slate-200 shadow-sm p-6 hover:border-slate-300 transition space-y-4"
            >
              <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 border-b border-slate-100 pb-3">
                <div className="space-y-1">
                  <div className="flex items-center gap-3">
                    <span className="font-bold text-slate-900 text-base">Request #{req.id}</span>
                    {getStatusBadge(req.status)}
                  </div>
                  <p className="text-xs text-slate-500">
                    Equipment ID: <span className="font-mono text-slate-700">{req.equipmentId}</span> &bull; Dates:{' '}
                    <span className="font-semibold text-slate-800">{req.startDate} to {req.endDate}</span>
                  </p>
                </div>

                {/* Actions */}
                <div className="flex items-center gap-2">
                  {/* Requester withdraw */}
                  {activeTab === 'my' && (req.status === 'PENDING' || req.status === 'FORWARDED') && (
                    <button
                      onClick={() => openActionModal('WITHDRAW', req)}
                      className="px-3 py-1.5 text-xs text-rose-700 hover:bg-rose-50 border border-rose-200 rounded-lg font-medium transition"
                    >
                      Withdraw Request
                    </button>
                  )}

                  {/* Outgoing Review actions */}
                  {activeTab === 'outgoing' && req.status === 'PENDING' && (
                    <>
                      <button
                        onClick={() => openActionModal('FORWARD', req)}
                        className="px-3 py-1.5 text-xs bg-sky-600 hover:bg-sky-700 text-white rounded-lg font-semibold transition"
                      >
                        Forward to Owner
                      </button>
                      <button
                        onClick={() => openActionModal('REJECT', req)}
                        className="px-3 py-1.5 text-xs text-rose-700 hover:bg-rose-50 border border-rose-300 rounded-lg font-semibold transition"
                      >
                        Reject
                      </button>
                    </>
                  )}

                  {/* Incoming Owner Approval actions */}
                  {activeTab === 'incoming' && req.status === 'FORWARDED' && (
                    <>
                      <button
                        onClick={() => openActionModal('APPROVE', req)}
                        className="px-3 py-1.5 text-xs bg-emerald-600 hover:bg-emerald-700 text-white rounded-lg font-semibold transition"
                      >
                        Approve & Create Agreement
                      </button>
                      <button
                        onClick={() => openActionModal('REJECT', req)}
                        className="px-3 py-1.5 text-xs text-rose-700 hover:bg-rose-50 border border-rose-300 rounded-lg font-semibold transition"
                      >
                        Reject
                      </button>
                    </>
                  )}
                </div>
              </div>

              {/* Purpose */}
              <div>
                <span className="text-xs font-semibold text-slate-500 uppercase tracking-wider block mb-1">
                  Research Purpose:
                </span>
                <p className="text-xs text-slate-700 bg-slate-50 p-3 rounded-lg border border-slate-100">
                  {req.purpose || 'No purpose description provided.'}
                </p>
              </div>

              {/* Two-Stage Approval Timeline & Details */}
              <div className="grid grid-cols-1 md:grid-cols-2 gap-4 pt-2 border-t border-slate-100 text-xs">
                {/* Stage 1: Requesting Institution Endorsement */}
                <div className="bg-slate-50/70 p-3 rounded-lg border border-slate-200/60 space-y-1">
                  <div className="flex items-center justify-between">
                    <span className="font-bold text-slate-800">Stage 1: Requesting Institution Endorsement</span>
                    {req.requesterReviewedAt ? (
                      <span className="text-[10px] text-emerald-700 bg-emerald-50 px-2 py-0.5 rounded font-medium border border-emerald-200">
                        Reviewed
                      </span>
                    ) : (
                      <span className="text-[10px] text-slate-400 font-medium">Pending Review</span>
                    )}
                  </div>
                  {req.requesterReviewedAt && (
                    <p className="text-slate-500 text-[11px]">
                      Reviewed at: {new Date(req.requesterReviewedAt).toLocaleString()}
                    </p>
                  )}
                  {req.requesterReviewRemarks && (
                    <p className="text-slate-700 text-[11px] italic mt-1">
                      Remarks: &ldquo;{req.requesterReviewRemarks}&rdquo;
                    </p>
                  )}
                </div>

                {/* Stage 2: Equipment Owner Institution Approval */}
                <div className="bg-slate-50/70 p-3 rounded-lg border border-slate-200/60 space-y-1">
                  <div className="flex items-center justify-between">
                    <span className="font-bold text-slate-800">Stage 2: Owner Institution Final Approval</span>
                    {req.finalReviewedAt ? (
                      <span className="text-[10px] text-emerald-700 bg-emerald-50 px-2 py-0.5 rounded font-medium border border-emerald-200">
                        Completed
                      </span>
                    ) : (
                      <span className="text-[10px] text-slate-400 font-medium">Awaiting Forwarding / Decision</span>
                    )}
                  </div>
                  {req.finalReviewedAt && (
                    <p className="text-slate-500 text-[11px]">
                      Reviewed at: {new Date(req.finalReviewedAt).toLocaleString()}
                    </p>
                  )}
                  {req.finalReviewRemarks && (
                    <p className="text-slate-700 text-[11px] italic mt-1">
                      Remarks: &ldquo;{req.finalReviewRemarks}&rdquo;
                    </p>
                  )}
                </div>
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Action Dialog Modal */}
      {activeAction && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 backdrop-blur-sm p-4">
          <div className="bg-white rounded-2xl max-w-md w-full p-6 shadow-xl border border-slate-100 space-y-4">
            <h3 className="text-lg font-bold text-slate-900">
              {activeAction.type === 'FORWARD' && 'Forward Request to Equipment Owner'}
              {activeAction.type === 'APPROVE' && 'Approve Request & Generate Agreement'}
              {activeAction.type === 'REJECT' && 'Reject Request'}
              {activeAction.type === 'WITHDRAW' && 'Withdraw Access Request'}
            </h3>

            <p className="text-xs text-slate-600">
              Request #{activeAction.request.id} for Equipment ID #{activeAction.request.equipmentId}.
            </p>

            {actionError && (
              <div className="p-3 bg-rose-50 border border-rose-200 text-rose-700 text-xs rounded-lg">
                {actionError}
              </div>
            )}

            <form onSubmit={handleExecuteAction} className="space-y-4 text-xs">
              {activeAction.type === 'REJECT' && (
                <div>
                  <label className="block font-medium text-slate-700 mb-1">
                    Rejection Remarks <span className="text-rose-500">*</span>
                  </label>
                  <textarea
                    rows="3"
                    value={actionRemarks}
                    onChange={(e) => setActionRemarks(e.target.value)}
                    maxLength={500}
                    placeholder="Provide mandatory reason for rejection..."
                    className="w-full p-2 border border-slate-300 rounded-lg focus:ring-2 focus:ring-rose-500 outline-none text-xs"
                    required
                  />
                  <span className="text-[10px] text-slate-400 block text-right">
                    {actionRemarks.length}/500
                  </span>
                </div>
              )}

              {activeAction.type === 'FORWARD' && (
                <div>
                  <label className="block font-medium text-slate-700 mb-1">
                    Endorsement Notes (Optional)
                  </label>
                  <textarea
                    rows="2"
                    value={actionRemarks}
                    onChange={(e) => setActionRemarks(e.target.value)}
                    maxLength={500}
                    placeholder="Optional remarks for the owner institution..."
                    className="w-full p-2 border border-slate-300 rounded-lg focus:ring-2 focus:ring-sky-500 outline-none text-xs"
                  />
                </div>
              )}

              {activeAction.type === 'APPROVE' && (
                <div className="p-3 bg-emerald-50 text-emerald-800 rounded-lg text-xs border border-emerald-200">
                  Approving this request will immediately create an active Sharing Agreement and issue an Access Grant to the requester.
                </div>
              )}

              {activeAction.type === 'WITHDRAW' && (
                <div className="p-3 bg-amber-50 text-amber-800 rounded-lg text-xs border border-amber-200">
                  Are you sure you want to withdraw this request? This action cannot be undone.
                </div>
              )}

              <div className="flex justify-end gap-3 pt-2">
                <button
                  type="button"
                  onClick={() => setActiveAction(null)}
                  className="px-4 py-2 border border-slate-300 text-slate-700 rounded-lg font-medium hover:bg-slate-50"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={actionSubmitting}
                  className={`px-4 py-2 text-white rounded-lg font-semibold shadow-sm disabled:opacity-50 ${
                    activeAction.type === 'REJECT' ? 'bg-rose-600 hover:bg-rose-700' :
                    activeAction.type === 'APPROVE' ? 'bg-emerald-600 hover:bg-emerald-700' :
                    'bg-sky-600 hover:bg-sky-700'
                  }`}
                >
                  {actionSubmitting ? 'Processing...' : 'Confirm'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  )
}

