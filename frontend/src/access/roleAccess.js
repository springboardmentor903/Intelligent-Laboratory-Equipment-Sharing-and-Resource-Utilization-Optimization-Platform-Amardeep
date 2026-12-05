export const SUPPORTED_ROLES = Object.freeze([
  'RESEARCHER_STUDENT',
  'LAB_TECHNICIAN',
  'LAB_MANAGER',
  'DEPARTMENT_HEAD',
  'INSTITUTION_ADMIN',
  'SYSTEM_ADMIN',
])

export const BOOKING_LIST_ROLES = Object.freeze([
  'LAB_TECHNICIAN',
  'LAB_MANAGER',
  'DEPARTMENT_HEAD',
  'INSTITUTION_ADMIN',
  'SYSTEM_ADMIN',
])

export const MAINTENANCE_SUMMARY_ROLES = Object.freeze([
  'LAB_TECHNICIAN',
  'LAB_MANAGER',
  'DEPARTMENT_HEAD',
  'INSTITUTION_ADMIN',
  'SYSTEM_ADMIN',
])

export const WAITLIST_ROLES = Object.freeze([
  'RESEARCHER_STUDENT',
  'DEPARTMENT_HEAD',
])

export const APPROVAL_PAGE_ROLES = Object.freeze([
  'LAB_MANAGER',
  'INSTITUTION_ADMIN',
  'SYSTEM_ADMIN',
])

export const BOOKING_APPROVAL_ROLES = Object.freeze([
  'LAB_TECHNICIAN',
  'LAB_MANAGER',
  'DEPARTMENT_HEAD',
  'INSTITUTION_ADMIN',
  'SYSTEM_ADMIN',
])

export const SHARING_DISCOVERY_ROLES = Object.freeze([
  'RESEARCHER_STUDENT',
  'LAB_TECHNICIAN',
  'LAB_MANAGER',
  'DEPARTMENT_HEAD',
  'INSTITUTION_ADMIN',
  'SYSTEM_ADMIN',
])

export const SHARING_AGREEMENTS_ROLES = Object.freeze([
  'INSTITUTION_ADMIN',
  'SYSTEM_ADMIN',
])

export const SHARING_ANALYTICS_ROLES = Object.freeze([
  'INSTITUTION_ADMIN',
  'SYSTEM_ADMIN',
])

export const MY_SHARED_ACCESS_ROLES = Object.freeze([
  'RESEARCHER_STUDENT',
  'DEPARTMENT_HEAD',
  'LAB_TECHNICIAN',
  'LAB_MANAGER',
])

export const WORK_ORDERS_ROLES = Object.freeze([
  'LAB_TECHNICIAN',
  'LAB_MANAGER',
  'INSTITUTION_ADMIN',
])

export const MAINTENANCE_REQUESTS_ROLES = Object.freeze([
  'RESEARCHER_STUDENT',
  'DEPARTMENT_HEAD',
  'LAB_TECHNICIAN',
  'LAB_MANAGER',
  'INSTITUTION_ADMIN',
])

export const PREVENTIVE_SCHEDULES_ROLES = Object.freeze([
  'LAB_MANAGER',
  'INSTITUTION_ADMIN',
])

export const MAINTENANCE_OVERVIEW_ROLES = Object.freeze([
  'LAB_MANAGER',
  'INSTITUTION_ADMIN',
])

export const CALIBRATION_ROLES = Object.freeze([
  'LAB_TECHNICIAN',
  'LAB_MANAGER',
  'INSTITUTION_ADMIN',
])

export const MY_TASKS_ROLES = Object.freeze([
  'LAB_TECHNICIAN',
])

export const TECHNICIANS_ROLES = Object.freeze([
  'LAB_MANAGER',
  'INSTITUTION_ADMIN',
])

export const COST_OVERVIEW_ROLES = Object.freeze([
  'INSTITUTION_ADMIN',
  'LAB_MANAGER',
  'DEPARTMENT_HEAD',
])

export const BUDGETS_ROLES = Object.freeze([
  'INSTITUTION_ADMIN',
  'DEPARTMENT_HEAD',
])

export const INVOICES_ROLES = Object.freeze([
  'INSTITUTION_ADMIN',
  'DEPARTMENT_HEAD',
])

export const INSTITUTION_BILLING_ROLES = Object.freeze([
  'INSTITUTION_ADMIN',
])

export const REPORTS_ROLES = Object.freeze([
  'INSTITUTION_ADMIN',
  'LAB_MANAGER',
  'DEPARTMENT_HEAD',
  'SYSTEM_ADMIN',
])

const BASE_NAVIGATION = Object.freeze([
  { label: 'Dashboard', to: '/dashboard' },
  { label: 'Equipment', to: '/equipment' },
  { label: 'Sharing', to: '/sharing/discovery' },
  { label: 'Bookings', to: '/bookings' },
  { label: 'Utilization', to: '/utilization' },
  { label: 'Maintenance', to: '/maintenance' },
  { label: 'Cost & Billing', to: '/billing/my-charges' },
  { label: 'Profile', to: '/profile' },
])

const ALL_POSSIBLE_NAV = Object.freeze([
  { label: 'Dashboard', to: '/dashboard' },
  { label: 'Equipment', to: '/equipment' },
  { label: 'Sharing', to: '/sharing/discovery' },
  { label: 'Bookings', to: '/bookings' },
  { label: 'Utilization', to: '/utilization' },
  { label: 'Maintenance', to: '/maintenance' },
  { label: 'Cost & Billing', to: '/billing/my-charges' },
  { label: 'Profile', to: '/profile' },
])

export const ROLE_NAVIGATION = Object.freeze({
  RESEARCHER_STUDENT: Object.freeze([...BASE_NAVIGATION]),
  DEPARTMENT_HEAD: Object.freeze([...BASE_NAVIGATION]),
  LAB_MANAGER: Object.freeze([...BASE_NAVIGATION]),
  INSTITUTION_ADMIN: Object.freeze([...BASE_NAVIGATION]),
  SYSTEM_ADMIN: Object.freeze(
    BASE_NAVIGATION.filter((item) => item.to !== '/maintenance'),
  ),
  LAB_TECHNICIAN: Object.freeze([...BASE_NAVIGATION]),
})

export function hasValidRoles(roles) {
  return Array.isArray(roles)
    && roles.length > 0
    && roles.every((role) => typeof role === 'string' && SUPPORTED_ROLES.includes(role))
}

export function hasAnyRole(roles, allowedRoles) {
  return hasValidRoles(roles)
    && roles.some((role) => allowedRoles.includes(role))
}

export function getNavigationItems(roles) {
  if (!hasValidRoles(roles)) return []
  const visibleRoutes = new Set(
    roles.flatMap((role) => (ROLE_NAVIGATION[role] || []).map((item) => item.to)),
  )
  return ALL_POSSIBLE_NAV.filter((item) => visibleRoutes.has(item.to))
}

export function getBookingRecordsUrl(roles, userId) {
  if (!hasValidRoles(roles)) return null
  if (hasAnyRole(roles, BOOKING_LIST_ROLES)) return '/api/bookings'
  if (roles.includes('RESEARCHER_STUDENT') && userId != null && userId !== '') {
    return `/api/bookings/user/${encodeURIComponent(userId)}`
  }
  return null
}

export function getMaintenanceAccessPlan(roles, userId) {
  if (!hasValidRoles(roles)) {
    return { canView: false, recordsUrl: null, summaryUrl: null, scope: 'none' }
  }

  if (hasAnyRole(roles, MAINTENANCE_SUMMARY_ROLES)) {
    return {
      canView: true,
      recordsUrl: '/api/maintenance',
      summaryUrl: '/api/maintenance/summary',
      scope: roles.includes('SYSTEM_ADMIN') ? 'platform' : 'institution',
    }
  }

  if (roles.includes('RESEARCHER_STUDENT') && userId != null && userId !== '') {
    return {
      canView: true,
      recordsUrl: `/api/maintenance/reporter/${encodeURIComponent(userId)}`,
      summaryUrl: null,
      scope: 'owner',
    }
  }

  return { canView: false, recordsUrl: null, summaryUrl: null, scope: 'none' }
}

export function getDashboardAccessPlan(roles, userId) {
  if (!hasValidRoles(roles)) return null
  const maintenance = getMaintenanceAccessPlan(roles, userId)
  return {
    bookingsUrl: getBookingRecordsUrl(roles, userId),
    maintenanceSummaryUrl: maintenance.summaryUrl,
    bookingScope: roles.includes('SYSTEM_ADMIN')
      ? 'platform'
      : hasAnyRole(roles, BOOKING_LIST_ROLES) ? 'institution' : 'owner',
  }
}

export function canRequestBooking(roles) {
  return hasAnyRole(roles, ['RESEARCHER_STUDENT', 'DEPARTMENT_HEAD'])
}

export function canApproveBookings(roles) {
  return hasAnyRole(roles, BOOKING_APPROVAL_ROLES)
}
