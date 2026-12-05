import { formatBookingStatus } from './bookingWorkflow.js'

export function toBookingCalendarEvents(bookings) {
  if (!Array.isArray(bookings)) return []

  return bookings
    .filter((booking) => booking?.startTime && booking?.endTime)
    .map((booking) => {
      const status = String(booking.status || 'UNKNOWN').toUpperCase()
      const isHeld = status === 'HELD'
      const isExternal = Boolean(booking.isExternal || booking.sharingAgreementId)

      const color = isHeld
        ? '#8b5cf6'
        : status === 'CONFIRMED' || status === 'APPROVED'
        ? (isExternal ? '#0ea5e9' : '#10b981')
        : status === 'PENDING' || status === 'PENDING_APPROVAL'
        ? (isExternal ? '#f97316' : '#f59e0b')
        : status === 'IN_USE'
        ? '#3b82f6'
        : '#64748b'

      const title = isHeld
        ? `Equipment #${booking.equipmentId ?? '—'} · Reserved for Waitlist`
        : isExternal
        ? `[External Shared] Equipment #${booking.equipmentId ?? '—'} · ${formatBookingStatus(status)}`
        : `Equipment #${booking.equipmentId ?? '—'} · ${formatBookingStatus(status)}`

      return {
        id: String(booking.id || `${booking.equipmentId}-${booking.startTime}`),
        title,
        start: booking.startTime,
        end: booking.endTime,
        backgroundColor: color,
        borderColor: isExternal ? '#0284c7' : color,
        extendedProps: {
          bookingId: booking.id,
          equipmentId: booking.equipmentId,
          status,
          isExternal,
          partnerInstitutionName: booking.partnerInstitutionName || null,
          purpose: isHeld ? 'Slot temporarily held for top waitlisted user' : (booking.purpose || ''),
        },
      }
    })
}
