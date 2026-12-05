export function getNotificationRoute(notification) {
  const refType = String(notification?.referenceType || '').toUpperCase()
  const refId = notification?.referenceId
  switch (refType) {
    case 'BOOKING':
      return refId ? `/bookings/${refId}` : '/bookings'
    case 'WAITLIST':
      return '/waitlist'
    case 'WORK_ORDER':
      return refId ? `/maintenance/work-orders/${refId}` : '/maintenance/work-orders'
    case 'EQUIPMENT':
      return '/equipment'
    case 'SHARING_REQUEST':
      return '/sharing/requests'
    case 'AGREEMENT':
      return '/sharing/agreements'
    default:
      return '/notifications'
  }
}

export function getNotificationIcon(type) {
  const t = String(type || '').toUpperCase()
  if (t.includes('BOOKING_CANCELLED_MAINTENANCE')) return '⚠️'
  if (t.includes('BOOKING_CONFIRMED')) return '✅'
  if (t.includes('BOOKING_REJECTED') || t.includes('BOOKING_CANCELLED')) return '❌'
  if (t.includes('BOOKING_REMINDER')) return '⏰'
  if (t.includes('WAITLIST')) return '⏳'
  if (t.includes('CALIBRATION_EXPIRED')) return '🚨'
  if (t.includes('CALIBRATION') || t.includes('PREVENTIVE')) return '🔧'
  if (t.includes('IDLE_EQUIPMENT')) return '💤'
  if (t.includes('SHARING_REQUEST')) return '🤝'
  if (t.includes('AGREEMENT') || t.includes('GRANT')) return '📄'
  return '🔔'
}
