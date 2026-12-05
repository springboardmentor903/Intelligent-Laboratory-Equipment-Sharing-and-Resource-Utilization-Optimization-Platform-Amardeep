import { NavLink } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { hasAnyRole, REPORTS_ROLES } from '../access/roleAccess.js'
import '../styles/MaintenanceWorkflow.css'

export default function UtilizationTabs() {
  const { user } = useAuth()
  const roles = user?.roles || []

  return (
    <nav className="mw-tabs" aria-label="Utilization and Reports sections">
      <NavLink to="/utilization" end className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
        Utilization
      </NavLink>
      <NavLink to="/monitoring" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
        Live Monitoring
      </NavLink>
      {hasAnyRole(roles, REPORTS_ROLES) && (
        <NavLink to="/reports" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          Reports &amp; Export
        </NavLink>
      )}
    </nav>
  )
}
