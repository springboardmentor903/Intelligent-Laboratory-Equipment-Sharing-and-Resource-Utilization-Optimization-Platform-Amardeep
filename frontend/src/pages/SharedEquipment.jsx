import { useState, useEffect } from 'react'
import { useSearchParams, useNavigate } from 'react-router-dom'
import { apiFetch } from '../services/api'
import { useAuth } from '../context/AuthContext'
import { formatCurrency } from '../utils/formatters'
import SharingTabs from '../components/SharingTabs'

export default function SharedEquipment() {
  const { user } = useAuth()
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()

  const [listings, setListings] = useState([])
  const [totalPages, setTotalPages] = useState(0)
  const [totalElements, setTotalElements] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  // Filters from URL
  const keywordParam = searchParams.get('keyword') || ''
  const categoryParam = searchParams.get('category') || ''
  const pageParam = parseInt(searchParams.get('page') || '0', 10)

  const [searchInput, setSearchInput] = useState(keywordParam)

  // Request Access modal state
  const [selectedListing, setSelectedListing] = useState(null)
  const [requestPurpose, setRequestPurpose] = useState('')
  const [requestStartDate, setRequestStartDate] = useState('')
  const [requestEndDate, setRequestEndDate] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [modalError, setModalError] = useState(null)
  const [successMsg, setSuccessMsg] = useState(null)

  // Debounce search keyword (500ms)
  useEffect(() => {
    const handler = setTimeout(() => {
      const current = searchParams.get('keyword') || ''
      if (searchInput !== current) {
        const next = new URLSearchParams(searchParams)
        if (searchInput.trim()) {
          next.set('keyword', searchInput.trim())
        } else {
          next.delete('keyword')
        }
        next.set('page', '0')
        setSearchParams(next)
      }
    }, 500)
    return () => clearTimeout(handler)
  }, [searchInput])

  const fetchDiscovery = async () => {
    setLoading(true)
    setError(null)
    try {
      const q = new URLSearchParams()
      if (keywordParam) q.set('keyword', keywordParam)
      if (categoryParam) q.set('category', categoryParam)
      q.set('page', pageParam.toString())
      q.set('size', '9')

      const res = await apiFetch(`/api/sharing/discovery?${q.toString()}`)
      if (!res.ok) {
        const errJson = await res.json().catch(() => ({}))
        throw new Error(errJson.message || 'Failed to fetch equipment listings')
      }
      const data = await res.json()
      setListings(data.content || [])
      setTotalPages(data.totalPages || 0)
      setTotalElements(data.totalElements || 0)
    } catch (err) {
      setError(err.message)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    fetchDiscovery()
  }, [keywordParam, categoryParam, pageParam])

  const handleCategoryFilter = (cat) => {
    const next = new URLSearchParams(searchParams)
    if (cat) {
      next.set('category', cat)
    } else {
      next.delete('category')
    }
    next.set('page', '0')
    setSearchParams(next)
  }

  const handlePageChange = (newPage) => {
    const next = new URLSearchParams(searchParams)
    next.set('page', newPage.toString())
    setSearchParams(next)
  }

  const openRequestModal = (listing) => {
    setSelectedListing(listing)
    setRequestPurpose('')
    // Default dates: tomorrow to +1 month
    const tomorrow = new Date()
    tomorrow.setDate(tomorrow.getDate() + 1)
    const nextMonth = new Date()
    nextMonth.setMonth(nextMonth.getMonth() + 1)
    setRequestStartDate(tomorrow.toISOString().split('T')[0])
    setRequestEndDate(nextMonth.toISOString().split('T')[0])
    setModalError(null)
  }

  const handleSubmitRequest = async (e) => {
    e.preventDefault()
    if (!requestPurpose.trim()) {
      setModalError('Purpose is required.')
      return
    }
    if (requestPurpose.length > 500) {
      setModalError('Purpose cannot exceed 500 characters.')
      return
    }
    if (!requestStartDate || !requestEndDate || requestStartDate >= requestEndDate) {
      setModalError('End date must be strictly after start date.')
      return
    }

    setSubmitting(true)
    setModalError(null)
    try {
      const res = await apiFetch('/api/sharing/requests', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          equipmentId: selectedListing.equipmentId,
          purpose: requestPurpose.trim(),
          startDate: requestStartDate,
          endDate: requestEndDate,
        }),
      })
      if (!res.ok) {
        const errJson = await res.json().catch(() => ({}))
        throw new Error(errJson.message || 'Failed to submit request')
      }
      setSelectedListing(null)
      setSuccessMsg('Your access request has been submitted successfully!')
      setTimeout(() => setSuccessMsg(null), 5000)
      fetchDiscovery()
    } catch (err) {
      setModalError(err.message)
    } finally {
      setSubmitting(false)
    }
  }

  const canRequestAccess = user && user.institutionId != null

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8 space-y-6">
      <SharingTabs />
      {/* Header */}
      <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-slate-900 tracking-tight">
            Inter-Institution Shared Equipment
          </h1>
          <p className="text-sm text-slate-500 mt-1">
            Discover research instruments and laboratory equipment shared by partner institutions.
          </p>
        </div>
        <div className="flex items-center gap-3">
          <button
            onClick={() => navigate('/sharing/requests')}
            className="px-4 py-2 bg-slate-100 hover:bg-slate-200 text-slate-700 text-sm font-medium rounded-lg transition"
          >
            Access Request Hub
          </button>
          <button
            onClick={() => navigate('/sharing/my-access')}
            className="px-4 py-2 bg-sky-600 hover:bg-sky-700 text-white text-sm font-medium rounded-lg shadow-sm transition"
          >
            My Shared Access
          </button>
        </div>
      </div>

      {successMsg && (
        <div className="p-4 bg-emerald-50 border border-emerald-200 text-emerald-800 rounded-lg text-sm flex items-center justify-between">
          <span>{successMsg}</span>
          <button onClick={() => setSuccessMsg(null)} className="text-emerald-600 hover:text-emerald-900 font-bold">&times;</button>
        </div>
      )}

      {/* Search & Filters */}
      <div className="bg-white p-4 rounded-xl border border-slate-200 shadow-sm flex flex-col md:flex-row gap-4 items-center justify-between">
        <div className="relative w-full md:w-80">
          <input
            type="text"
            placeholder="Search equipment, tag, terms..."
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
            className="w-full pl-9 pr-4 py-2 text-sm border border-slate-300 rounded-lg focus:ring-2 focus:ring-sky-500 focus:border-sky-500 outline-none"
          />
          <svg className="w-4 h-4 text-slate-400 absolute left-3 top-3" fill="none" stroke="currentColor" viewBox="0 0 24 24">
            <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M21 21l-6-6m2-5a7 7 0 11-14 0 7 7 0 0114 0z" />
          </svg>
        </div>

        <div className="flex flex-wrap items-center gap-3 w-full md:w-auto">
          <span className="text-xs font-medium text-slate-500 uppercase tracking-wider">Category:</span>
          {['', 'Microscopy', 'Spectroscopy', 'Chromatography', 'Centrifuge', 'Analysis'].map((cat) => (
            <button
              key={cat}
              onClick={() => handleCategoryFilter(cat)}
              className={`px-3 py-1.5 text-xs rounded-lg font-medium transition ${
                categoryParam === cat
                  ? 'bg-sky-600 text-white shadow-sm'
                  : 'bg-slate-100 hover:bg-slate-200 text-slate-700'
              }`}
            >
              {cat || 'All Categories'}
            </button>
          ))}
        </div>
      </div>

      {/* Grid */}
      {loading ? (
        <div className="py-20 text-center text-slate-400">
          <div className="inline-block animate-spin rounded-full h-8 w-8 border-4 border-sky-500 border-t-transparent mb-2"></div>
          <p className="text-sm">Discovering available equipment...</p>
        </div>
      ) : error ? (
        <div className="p-6 bg-rose-50 border border-rose-200 rounded-xl text-center text-rose-700 text-sm">
          {error}
        </div>
      ) : listings.length === 0 ? (
        <div className="py-16 text-center bg-white rounded-xl border border-slate-200 p-8">
          <svg className="w-12 h-12 text-slate-300 mx-auto mb-3" fill="none" stroke="currentColor" viewBox="0 0 24 24">
            <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="1.5" d="M19 11H5m14 0a2 2 0 012 2v6a2 2 0 01-2 2H5a2 2 0 01-2-2v-6a2 2 0 012-2m14 0V9a2 2 0 00-2-2M5 11V9a2 2 0 012-2m0 0V5a2 2 0 012-2h6a2 2 0 012 2v2M7 7h10" />
          </svg>
          <p className="text-base font-medium text-slate-700">No external equipment listings found</p>
          <p className="text-xs text-slate-500 mt-1">
            Try adjusting your search terms or filters. Listings from your own institution are not shown here.
          </p>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
          {listings.map((item) => (
            <div
              key={item.listingId}
              className="bg-white rounded-xl border border-slate-200 shadow-sm hover:shadow-md transition-shadow flex flex-col justify-between overflow-hidden"
            >
              <div className="p-6 space-y-4">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <span className="inline-block px-2 py-0.5 rounded text-[11px] font-semibold bg-sky-50 text-sky-700 border border-sky-100 mb-1">
                      {item.category || 'General Equipment'}
                    </span>
                    <h3 className="text-base font-bold text-slate-900 line-clamp-1" title={item.equipmentName}>
                      {item.equipmentName}
                    </h3>
                    <p className="text-xs text-slate-500 font-mono">
                      Tag: {item.assetTag || 'N/A'}
                    </p>
                  </div>
                  <div className="text-right">
                    <span className="text-lg font-bold text-slate-900">
                      {formatCurrency(item.feePerHour)}
                    </span>
                    <span className="text-xs text-slate-500 block">/ hour</span>
                  </div>
                </div>

                <div className="bg-slate-50 rounded-lg p-3 text-xs space-y-1.5 border border-slate-100">
                  <div className="flex justify-between">
                    <span className="text-slate-500 font-medium">Owner Institution:</span>
                    <span className="text-slate-800 font-semibold">{item.ownerInstitutionName}</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-500 font-medium">Notice Required:</span>
                    <span className="text-slate-700">{item.minimumNoticeHours || 0} hours min</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-500 font-medium">Max Booking:</span>
                    <span className="text-slate-700">{item.maximumBookingHours || 24} hours max</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-500 font-medium">External Share Quota:</span>
                    <span className="text-slate-700">{item.externalSharePercentage || 0}%</span>
                  </div>
                </div>

                {item.sharingTerms && (
                  <div>
                    <span className="text-[11px] font-semibold text-slate-500 uppercase tracking-wider block mb-1">Terms:</span>
                    <p className="text-xs text-slate-600 line-clamp-2 italic bg-amber-50/60 p-2 rounded border border-amber-100">
                      &ldquo;{item.sharingTerms}&rdquo;
                    </p>
                  </div>
                )}
              </div>

              {/* Action Button Area */}
              <div className="p-4 bg-slate-50 border-t border-slate-100 flex items-center justify-between">
                {item.hasActiveGrant && item.activeAgreementId ? (
                  <div className="flex items-center justify-between w-full">
                    <span className="text-xs font-semibold text-emerald-700 flex items-center gap-1">
                      <span className="w-2 h-2 rounded-full bg-emerald-500 inline-block animate-pulse"></span>
                      Access Active until {item.agreementEndDate || 'N/A'}
                    </span>
                    <button
                      onClick={() => navigate(`/booking-calendar?equipmentId=${item.equipmentId}&agreementId=${item.activeAgreementId}`)}
                      className="px-3 py-1.5 bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold rounded-md shadow-sm transition"
                    >
                      Book Now
                    </button>
                  </div>
                ) : item.userRequestStatus === 'PENDING' || item.userRequestStatus === 'FORWARDED' ? (
                  <div className="flex items-center justify-between w-full">
                    <span className="text-xs font-medium text-amber-700 bg-amber-100 px-2.5 py-1 rounded-full">
                      Request {item.userRequestStatus}
                    </span>
                    <button
                      onClick={() => navigate('/sharing/requests')}
                      className="text-xs font-medium text-sky-600 hover:text-sky-800"
                    >
                      View in Requests &rarr;
                    </button>
                  </div>
                ) : canRequestAccess ? (
                  <button
                    onClick={() => openRequestModal(item)}
                    className="w-full py-2 bg-sky-600 hover:bg-sky-700 text-white text-xs font-semibold rounded-lg shadow-sm transition"
                  >
                    Request Access
                  </button>
                ) : (
                  <span className="text-xs text-slate-400 italic">
                    Requires institutional membership
                  </span>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Pagination */}
      {totalPages > 1 && (
        <div className="flex items-center justify-between border-t border-slate-200 pt-4">
          <p className="text-xs text-slate-500">
            Showing page <span className="font-semibold text-slate-700">{pageParam + 1}</span> of{' '}
            <span className="font-semibold text-slate-700">{totalPages}</span> ({totalElements} listings)
          </p>
          <div className="flex gap-2">
            <button
              onClick={() => handlePageChange(Math.max(0, pageParam - 1))}
              disabled={pageParam === 0}
              className="px-3 py-1.5 text-xs bg-white border border-slate-300 rounded-md font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
            >
              Previous
            </button>
            <button
              onClick={() => handlePageChange(Math.min(totalPages - 1, pageParam + 1))}
              disabled={pageParam >= totalPages - 1}
              className="px-3 py-1.5 text-xs bg-white border border-slate-300 rounded-md font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
            >
              Next
            </button>
          </div>
        </div>
      )}

      {/* Request Access Modal */}
      {selectedListing && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 backdrop-blur-sm p-4">
          <div className="bg-white rounded-2xl max-w-lg w-full p-6 shadow-xl border border-slate-100 space-y-4">
            <div className="flex justify-between items-start border-b border-slate-100 pb-3">
              <div>
                <h3 className="text-lg font-bold text-slate-900">Request Equipment Access</h3>
                <p className="text-xs text-slate-500">
                  {selectedListing.equipmentName} ({selectedListing.ownerInstitutionName})
                </p>
              </div>
              <button
                onClick={() => setSelectedListing(null)}
                className="text-slate-400 hover:text-slate-600 text-xl font-bold"
              >
                &times;
              </button>
            </div>

            {modalError && (
              <div className="p-3 bg-rose-50 border border-rose-200 text-rose-700 text-xs rounded-lg">
                {modalError}
              </div>
            )}

            <form onSubmit={handleSubmitRequest} className="space-y-4 text-xs">
              <div>
                <label className="block font-medium text-slate-700 mb-1">
                  Research Purpose <span className="text-rose-500">*</span>
                </label>
                <textarea
                  rows="3"
                  value={requestPurpose}
                  onChange={(e) => setRequestPurpose(e.target.value)}
                  maxLength={500}
                  placeholder="Explain why you need access to this instrument and the research project..."
                  className="w-full p-2 border border-slate-300 rounded-lg focus:ring-2 focus:ring-sky-500 outline-none text-xs"
                  required
                />
                <span className="text-[10px] text-slate-400 block text-right">
                  {requestPurpose.length}/500 characters
                </span>
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block font-medium text-slate-700 mb-1">
                    Requested Start Date <span className="text-rose-500">*</span>
                  </label>
                  <input
                    type="date"
                    value={requestStartDate}
                    onChange={(e) => setRequestStartDate(e.target.value)}
                    className="w-full p-2 border border-slate-300 rounded-lg focus:ring-2 focus:ring-sky-500 outline-none text-xs"
                    required
                  />
                </div>
                <div>
                  <label className="block font-medium text-slate-700 mb-1">
                    Requested End Date <span className="text-rose-500">*</span>
                  </label>
                  <input
                    type="date"
                    value={requestEndDate}
                    onChange={(e) => setRequestEndDate(e.target.value)}
                    className="w-full p-2 border border-slate-300 rounded-lg focus:ring-2 focus:ring-sky-500 outline-none text-xs"
                    required
                  />
                </div>
              </div>

              <div className="p-3 bg-slate-50 rounded-lg text-slate-600 border border-slate-200 text-[11px] space-y-1">
                <p><strong>Hourly Fee:</strong> {formatCurrency(selectedListing.feePerHour)}</p>
                <p><strong>Approval Workflow:</strong> Request requires endorsement by your Institution Admin, then approval by the owner Institution Admin.</p>
              </div>

              <div className="flex justify-end gap-3 pt-2">
                <button
                  type="button"
                  onClick={() => setSelectedListing(null)}
                  className="px-4 py-2 border border-slate-300 text-slate-700 rounded-lg font-medium hover:bg-slate-50"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={submitting}
                  className="px-4 py-2 bg-sky-600 hover:bg-sky-700 text-white rounded-lg font-semibold shadow-sm disabled:opacity-50"
                >
                  {submitting ? 'Submitting...' : 'Submit Request'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  )
}

