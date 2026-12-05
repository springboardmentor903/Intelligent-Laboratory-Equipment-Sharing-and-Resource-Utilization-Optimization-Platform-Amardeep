import { NavLink } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { APPROVAL_PAGE_ROLES, hasAnyRole, WAITLIST_ROLES } from '../access/roleAccess.js'
import '../styles/MaintenanceWorkflow.css'

export default function BookingsTabs() {
  const { user } = useAuth()
  const roles = user?.roles || []

  return (
    <nav className="mw-tabs" aria-label="Booking sections">
      <NavLink to="/bookings" end className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
        Bookings
      </NavLink>
      <NavLink to="/booking-calendar" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
        Booking Calendar
      </NavLink>
      {hasAnyRole(roles, WAITLIST_ROLES) && (
        <NavLink to="/waitlist" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          My Waitlist
        </NavLink>
      )}
      {hasAnyRole(roles, APPROVAL_PAGE_ROLES) && (
        <NavLink to="/approvals" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          Approvals
        </NavLink>
      )}
    </nav>
  )
}
