import { useEffect, useMemo, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import BookingsTabs from '../components/BookingsTabs'
import FullCalendar from '@fullcalendar/react'
import dayGridPlugin from '@fullcalendar/react/daygrid'
import timeGridPlugin from '@fullcalendar/react/timegrid'
import '@fullcalendar/react/skeleton.css'
import api from '../api/axiosInstance'
import { apiFetch } from '../services/api'
import { getBookingRecordsUrl } from '../access/roleAccess.js'
import { toBookingCalendarEvents } from '../access/bookingCalendar.js'
import { useAuth } from '../context/AuthContext'
import { formatCurrency } from '../utils/formatters'

const EMPTY_BOOKINGS = Object.freeze([])

function getErrorMessage(error) {
  if (error?.response?.status === 403) {
    return 'Access denied. Your role or institution scope cannot view these bookings.'
  }
  return error?.response?.data?.message || error?.response?.data?.error || error?.message || 'Unable to load the booking schedule.'
}

export default function BookingCalendar() {
  const { user } = useAuth()
  const [searchParams] = useSearchParams()

  const paramEquipmentId = searchParams.get('equipmentId')
  const paramAgreementId = searchParams.get('agreementId')

  const endpoint = useMemo(
    () => getBookingRecordsUrl(user?.roles, user?.id),
    [user?.id, user?.roles],
  )
  const requestKey = `${user?.id ?? ''}:${endpoint ?? ''}`
  const [result, setResult] = useState({ key: '', bookings: [], error: '' })
  const [selectedEvent, setSelectedEvent] = useState(null)

  // Agreement banner info state
  const [agreementInfo, setAgreementInfo] = useState(null)

  // Shared Schedule View state
  const [isSharedScheduleMode, setIsSharedScheduleMode] = useState(Boolean(paramEquipmentId))
  const [sharedScheduleData, setSharedScheduleData] = useState(null)
  const [sharedScheduleLoading, setSharedScheduleLoading] = useState(false)

  // Load agreement info if agreementId present
  useEffect(() => {
    if (!paramAgreementId) return
    apiFetch('/api/sharing/my-access')
      .then((res) => (res.ok ? res.json() : []))
      .then((list) => {
        const found = list.find((a) => String(a.agreementId) === String(paramAgreementId))
        if (found) {
          setAgreementInfo(found)
        }
      })
      .catch(() => {})
  }, [paramAgreementId])

  // Load shared schedule data when in shared schedule mode and equipmentId is present
  useEffect(() => {
    if (!paramEquipmentId) return
    setSharedScheduleLoading(true)
    apiFetch(`/api/sharing/equipment/${paramEquipmentId}/shared-schedule`)
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => {
        if (data) {
          setSharedScheduleData(data)
        }
      })
      .catch(() => {})
      .finally(() => setSharedScheduleLoading(false))
  }, [paramEquipmentId])

  const loading = result.key !== requestKey
  const bookings = loading ? EMPTY_BOOKINGS : result.bookings
  const error = loading ? '' : result.error

  // If shared schedule data is active, merge its slots into the calendar events
  const events = useMemo(() => {
    if (isSharedScheduleMode && sharedScheduleData?.slots) {
      return toBookingCalendarEvents(sharedScheduleData.slots)
    }
    return toBookingCalendarEvents(bookings)
  }, [isSharedScheduleMode, sharedScheduleData, bookings])

  useEffect(() => {
    const controller = new AbortController()
    let active = true

    async function loadBookings() {
      if (!endpoint) {
        setResult({ key: requestKey, bookings: [], error: 'Booking history is unavailable for this account.' })
        return
      }
      try {
        const response = await api.get(endpoint, { signal: controller.signal })
        if (active) {
          setResult({
            key: requestKey,
            bookings: Array.isArray(response.data) ? response.data : [],
            error: '',
          })
        }
      } catch (requestError) {
        if (active && requestError.name !== 'CanceledError') {
          setResult({ key: requestKey, bookings: [], error: getErrorMessage(requestError) })
        }
      }
    }

    loadBookings()
    return () => {
      active = false
      controller.abort()
    }
  }, [endpoint, requestKey])

  return (
    <div className="module-page">
      <BookingsTabs />
      <section className="module-page-heading">
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 w-full">
          <div>
            <span className="eyebrow">RESERVATION SCHEDULE</span>
            <h1>Booking calendar</h1>
            <p>Laboratory schedule and inter-institution shared reservations.</p>
          </div>

          {paramEquipmentId && (
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => setIsSharedScheduleMode(!isSharedScheduleMode)}
                className={`px-3 py-1.5 text-xs font-semibold rounded-lg border transition ${
                  isSharedScheduleMode
                    ? 'bg-sky-600 text-white border-sky-600 shadow-sm'
                    : 'bg-white text-slate-700 border-slate-300 hover:bg-slate-50'
                }`}
              >
                {isSharedScheduleMode ? '✓ Shared Schedule View (Active)' : 'Switch to Shared Schedule View'}
              </button>
            </div>
          )}
        </div>
      </section>

      {/* External Booking Information Banner (Section 3.1) */}
      {agreementInfo && (
        <div className="bg-sky-50 border border-sky-200 rounded-xl p-4 text-xs space-y-2 text-sky-900 shadow-sm">
          <div className="flex items-center justify-between border-b border-sky-200 pb-2">
            <h3 className="font-bold text-sm text-sky-950 flex items-center gap-2">
              <span className="w-2.5 h-2.5 rounded-full bg-sky-500 inline-block animate-pulse"></span>
              External Sharing Agreement Information
            </h3>
            <span className="font-bold bg-sky-200/80 px-2.5 py-0.5 rounded text-sky-900">
              {formatCurrency(agreementInfo.feePerHour)} / hour
            </span>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 pt-1">
            <div>
              <span className="text-sky-700 block font-medium">Valid Dates:</span>
              <span className="font-semibold">{agreementInfo.agreementStartDate} to {agreementInfo.agreementEndDate || 'Indefinite'}</span>
            </div>
            <div>
              <span className="text-sky-700 block font-medium">Allowed Hours:</span>
              <span className="font-semibold font-mono text-sky-950">{agreementInfo.allowedHours || 'Any Operating Hours'}</span>
            </div>
            <div>
              <span className="text-sky-700 block font-medium">Minimum Notice:</span>
              <span className="font-semibold">{agreementInfo.minimumNoticeHours || 0} hours advance</span>
            </div>
            <div>
              <span className="text-sky-700 block font-medium">Max Duration:</span>
              <span className="font-semibold">{agreementInfo.maximumBookingHours || 24} hours max</span>
            </div>
          </div>
        </div>
      )}

      {/* Weekly Share Progress Bar (Section 3.2) */}
      {isSharedScheduleMode && sharedScheduleData && (
        <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm space-y-2">
          <div className="flex justify-between items-center text-xs">
            <span className="font-bold text-slate-800">
              Weekly External Share Limit & Utilization:
            </span>
            <span className="font-mono text-slate-600 font-semibold">
              {Math.round((sharedScheduleData.weeklyExternalMinutesUsed || 0) / 60)}h /{' '}
              {Math.round((sharedScheduleData.weeklyShareLimitMinutes || 0) / 60)}h{' '}
              ({sharedScheduleData.percentageUsed || 0}% used)
            </span>
          </div>
          <div className="w-full bg-slate-100 rounded-full h-3 overflow-hidden border border-slate-200">
            <div
              className={`h-full transition-all duration-500 rounded-full ${
                Number(sharedScheduleData.percentageUsed) > 90
                  ? 'bg-rose-500'
                  : Number(sharedScheduleData.percentageUsed) > 70
                  ? 'bg-amber-500'
                  : 'bg-sky-500'
              }`}
              style={{ width: `${Math.min(100, Number(sharedScheduleData.percentageUsed) || 0)}%` }}
            />
          </div>
        </div>
      )}

      {/* Calendar Legend */}
      <div className="flex gap-4 flex-wrap items-center my-3 text-xs text-slate-700">
        <span className="font-bold text-slate-900">Legend:</span>
        <span className="flex items-center gap-1.5">
          <span className="w-3 h-3 rounded bg-emerald-500 inline-block" />
          Internal Confirmed
        </span>
        <span className="flex items-center gap-1.5">
          <span className="w-3 h-3 rounded bg-sky-500 inline-block border border-sky-600" />
          External Shared Booking
        </span>
        <span className="flex items-center gap-1.5">
          <span className="w-3 h-3 rounded bg-amber-500 inline-block" />
          Pending Approval
        </span>
        <span className="flex items-center gap-1.5">
          <span className="w-3 h-3 rounded bg-blue-500 inline-block" />
          In Use
        </span>
        <span className="flex items-center gap-1.5">
          <span className="w-3 h-3 rounded bg-purple-500 inline-block" />
          Reserved for Waitlist (Held)
        </span>
        <span className="flex items-center gap-1.5">
          <span className="w-3 h-3 rounded bg-slate-500 inline-block" />
          Completed / Other
        </span>
      </div>

      {loading || sharedScheduleLoading ? (
        <div className="module-state" role="status"><span className="loading-spinner" /><p>Loading booking calendar…</p></div>
      ) : error ? (
        <div className="module-state" role="alert"><h2>Booking schedule unavailable</h2><p>{error}</p></div>
      ) : events.length === 0 ? (
        <div className="module-state"><h2>No bookings to display</h2><p>Your authorized booking collection is empty.</p></div>
      ) : (
        <section className="booking-form-card booking-calendar" aria-label="Booking schedule calendar">
          <FullCalendar
            plugins={[dayGridPlugin, timeGridPlugin]}
            initialView="dayGridMonth"
            headerToolbar={{ left: 'prev,next today', center: 'title', right: 'dayGridMonth,timeGridWeek,timeGridDay' }}
            events={events}
            eventTimeFormat={{ hour: 'numeric', minute: '2-digit', hour12: true }}
            eventClick={({ event }) => setSelectedEvent({
              title: event.title,
              start: event.start?.toLocaleString() || 'Unavailable',
              end: event.end?.toLocaleString() || 'Unavailable',
              purpose: event.extendedProps.purpose,
              isExternal: event.extendedProps.isExternal,
              partnerInstitutionName: event.extendedProps.partnerInstitutionName,
            })}
            height="auto"
          />
          {selectedEvent && (
            <div className="calendar-event-details" role="status">
              <strong>{selectedEvent.title}</strong>
              <p>{selectedEvent.start} – {selectedEvent.end}</p>
              {selectedEvent.partnerInstitutionName && (
                <p className="text-sky-700 font-semibold text-xs">
                  Partner Institution: {selectedEvent.partnerInstitutionName}
                </p>
              )}
              {selectedEvent.purpose && <p>{selectedEvent.purpose}</p>}
            </div>
          )}
        </section>
      )}
    </div>
  )
}
