import { NavLink } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { hasAnyRole, MY_SHARED_ACCESS_ROLES, SHARING_AGREEMENTS_ROLES, SHARING_ANALYTICS_ROLES } from '../access/roleAccess.js'
import '../styles/MaintenanceWorkflow.css'

export default function SharingTabs() {
  const { user } = useAuth()
  const roles = user?.roles || []

  return (
    <nav className="mw-tabs" aria-label="Sharing sections">
      <NavLink to="/sharing/discovery" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
        Shared Equipment
      </NavLink>
      <NavLink to="/sharing/requests" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
        Access Requests
      </NavLink>
      {hasAnyRole(roles, MY_SHARED_ACCESS_ROLES) && (
        <NavLink to="/sharing/my-access" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          My Shared Access
        </NavLink>
      )}
      {hasAnyRole(roles, SHARING_AGREEMENTS_ROLES) && (
        <NavLink to="/sharing/agreements" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          Agreements
        </NavLink>
      )}
      {hasAnyRole(roles, SHARING_ANALYTICS_ROLES) && (
        <NavLink to="/sharing/analytics" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          Sharing Analytics
        </NavLink>
      )}
    </nav>
  )
}
