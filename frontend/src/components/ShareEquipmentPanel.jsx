import { useState, useEffect } from 'react'
import { apiFetch } from '../services/api'
import { useAuth } from '../context/AuthContext'

export default function ShareEquipmentPanel({ equipment }) {
  const { user } = useAuth()
  const [listing, setListing] = useState(null)
  const [loading, setLoading] = useState(false)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState(null)
  const [success, setSuccess] = useState(null)

  // Form state
  const [feePerHour, setFeePerHour] = useState('')
  const [externalSharePercentage, setExternalSharePercentage] = useState('20')
  const [minimumNoticeHours, setMinimumNoticeHours] = useState('24')
  const [maximumBookingHours, setMaximumBookingHours] = useState('8')
  const [sharingTerms, setSharingTerms] = useState('')
  const [active, setActive] = useState(true)

  // Only Institution Administrator of owner institution or System Administrator
  const isOwnerInstAdmin = user?.roles?.includes('INSTITUTION_ADMIN') && String(user?.institutionId) === String(equipment?.institutionId)
  const isSysAdmin = user?.roles?.includes('SYSTEM_ADMIN')
  const canManageSharing = isOwnerInstAdmin || isSysAdmin

  if (!canManageSharing || !equipment) {
    return null
  }

  const loadListing = async () => {
    setLoading(true)
    setError(null)
    try {
      const res = await apiFetch(`/api/sharing/listings/equipment/${equipment.id}`)
      if (res.ok) {
        const data = await res.json()
        if (data && data.id) {
          setListing(data)
          setFeePerHour(data.feePerHour || '')
          setExternalSharePercentage(data.externalSharePercentage ?? '20')
          setMinimumNoticeHours(data.minimumNoticeHours ?? '24')
          setMaximumBookingHours(data.maximumBookingHours ?? '8')
          setSharingTerms(data.sharingTerms || '')
          setActive(data.active ?? true)
        } else {
          setListing(null)
        }
      }
    } catch (err) {
      setError(err.message)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    if (equipment?.id) {
      loadListing()
    }
  }, [equipment?.id])

  const handleSaveListing = async (e) => {
    e.preventDefault()
    setSaving(true)
    setError(null)
    setSuccess(null)

    if (!feePerHour || Number(feePerHour) <= 0) {
      setError('Fee per hour must be greater than zero.')
      setSaving(false)
      return
    }

    if (!sharingTerms.trim()) {
      setError('Sharing terms are required.')
      setSaving(false)
      return
    }

    try {
      const res = await apiFetch('/api/sharing/listings', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          equipmentId: equipment.id,
          feePerHour: parseFloat(feePerHour),
          externalSharePercentage: parseFloat(externalSharePercentage || 0),
          minimumNoticeHours: parseInt(minimumNoticeHours || 0, 10),
          maximumBookingHours: parseInt(maximumBookingHours || 24, 10),
          sharingTerms: sharingTerms.trim(),
          active,
        }),
      })

      if (!res.ok) {
        const errJson = await res.json().catch(() => ({}))
        throw new Error(errJson.message || 'Failed to save sharing listing')
      }

      const saved = await res.json()
      setListing(saved)
      setSuccess('Sharing listing saved successfully!')
      setTimeout(() => setSuccess(null), 4000)
    } catch (err) {
      setError(err.message)
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="bg-slate-50 border border-slate-200 rounded-xl p-5 mt-6 space-y-4">
      <div className="flex items-center justify-between border-b border-slate-200 pb-3">
        <div>
          <h3 className="text-base font-bold text-slate-900 flex items-center gap-2">
            <span>Share This Equipment</span>
            {listing?.active ? (
              <span className="text-[10px] bg-emerald-100 text-emerald-800 font-semibold px-2 py-0.5 rounded-full">
                Active Listing
              </span>
            ) : listing ? (
              <span className="text-[10px] bg-slate-200 text-slate-700 font-semibold px-2 py-0.5 rounded-full">
                Inactive
              </span>
            ) : (
              <span className="text-[10px] bg-amber-100 text-amber-800 font-semibold px-2 py-0.5 rounded-full">
                Not Listed
              </span>
            )}
          </h3>
          <p className="text-xs text-slate-500 mt-0.5">
            Configure inter-institution sharing terms, quotas, and hourly rental rates.
          </p>
        </div>

        <button
          type="button"
          onClick={loadListing}
          className="text-xs text-slate-600 hover:text-slate-900 font-medium px-2 py-1 bg-white border border-slate-200 rounded"
        >
          Refresh
        </button>
      </div>

      {loading ? (
        <p className="text-xs text-slate-400 py-3">Loading sharing settings...</p>
      ) : (
        <form onSubmit={handleSaveListing} className="space-y-4 text-xs">
          {error && (
            <div className="p-3 bg-rose-50 border border-rose-200 text-rose-700 rounded-lg text-xs">
              {error}
            </div>
          )}
          {success && (
            <div className="p-3 bg-emerald-50 border border-emerald-200 text-emerald-800 rounded-lg text-xs">
              {success}
            </div>
          )}

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
            <div>
              <label className="block font-semibold text-slate-700 mb-1">
                Fee per Hour ($) *
              </label>
              <input
                type="number"
                step="0.01"
                min="0.01"
                value={feePerHour}
                onChange={(e) => setFeePerHour(e.target.value)}
                placeholder="e.g. 50.00"
                className="w-full p-2 border border-slate-300 rounded-md focus:ring-1 focus:ring-sky-500 outline-none text-xs"
                required
              />
            </div>

            <div>
              <label className="block font-semibold text-slate-700 mb-1">
                Weekly Share Quota (%) *
              </label>
              <input
                type="number"
                min="0"
                max="100"
                value={externalSharePercentage}
                onChange={(e) => setExternalSharePercentage(e.target.value)}
                placeholder="0 - 100"
                className="w-full p-2 border border-slate-300 rounded-md focus:ring-1 focus:ring-sky-500 outline-none text-xs"
                required
              />
            </div>

            <div>
              <label className="block font-semibold text-slate-700 mb-1">
                Min Notice (Hours)
              </label>
              <input
                type="number"
                min="0"
                value={minimumNoticeHours}
                onChange={(e) => setMinimumNoticeHours(e.target.value)}
                className="w-full p-2 border border-slate-300 rounded-md focus:ring-1 focus:ring-sky-500 outline-none text-xs"
              />
            </div>

            <div>
              <label className="block font-semibold text-slate-700 mb-1">
                Max Duration (Hours)
              </label>
              <input
                type="number"
                min="1"
                value={maximumBookingHours}
                onChange={(e) => setMaximumBookingHours(e.target.value)}
                className="w-full p-2 border border-slate-300 rounded-md focus:ring-1 focus:ring-sky-500 outline-none text-xs"
              />
            </div>
          </div>

          <div>
            <label className="block font-semibold text-slate-700 mb-1">
              Sharing Terms & Conditions *
            </label>
            <textarea
              rows="2"
              maxLength={1000}
              value={sharingTerms}
              onChange={(e) => setSharingTerms(e.target.value)}
              placeholder="Operational rules, safety prerequisites, training requirements, or sample restrictions..."
              className="w-full p-2 border border-slate-300 rounded-md focus:ring-1 focus:ring-sky-500 outline-none text-xs"
              required
            />
          </div>

          <div className="flex items-center justify-between pt-1">
            <label className="flex items-center gap-2 cursor-pointer text-slate-800 font-medium">
              <input
                type="checkbox"
                checked={active}
                onChange={(e) => setActive(e.target.checked)}
                className="rounded border-slate-300 text-sky-600 focus:ring-sky-500"
              />
              <span>Activate listing for discovery by external partner institutions</span>
            </label>

            <button
              type="submit"
              disabled={saving}
              className="px-4 py-2 bg-sky-600 hover:bg-sky-700 text-white font-semibold rounded-lg shadow-sm disabled:opacity-50 transition"
            >
              {saving ? 'Saving...' : listing ? 'Update Listing' : 'Publish Listing'}
            </button>
          </div>
        </form>
      )}
    </div>
  )
}

