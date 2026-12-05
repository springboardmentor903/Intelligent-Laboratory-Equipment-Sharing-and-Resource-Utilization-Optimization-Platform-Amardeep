import { NavLink } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { hasAnyRole } from '../access/roleAccess.js'

export default function MaintenanceTabs() {
  const { user } = useAuth()
  const roles = user?.roles || []
  const isSysAdmin = roles.includes('SYSTEM_ADMIN')

  if (isSysAdmin) return null

  const canWorkOrders = hasAnyRole(roles, ['LAB_MANAGER', 'INSTITUTION_ADMIN', 'LAB_TECHNICIAN'])
  const canMyTasks = hasAnyRole(roles, ['LAB_TECHNICIAN'])
  const canCalibration = hasAnyRole(roles, ['LAB_TECHNICIAN', 'LAB_MANAGER', 'INSTITUTION_ADMIN'])
  const canTechnicians = hasAnyRole(roles, ['LAB_MANAGER', 'INSTITUTION_ADMIN'])
  const canRequests = hasAnyRole(roles, ['RESEARCHER_STUDENT', 'DEPARTMENT_HEAD', 'LAB_TECHNICIAN', 'LAB_MANAGER', 'INSTITUTION_ADMIN'])
  const canSchedules = hasAnyRole(roles, ['LAB_MANAGER', 'INSTITUTION_ADMIN'])
  const canOverview = hasAnyRole(roles, ['LAB_MANAGER', 'INSTITUTION_ADMIN'])

  return (
    <nav className="mw-tabs" aria-label="Maintenance sections">
      <NavLink to="/maintenance" end className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
        Maintenance Log
      </NavLink>
      {canMyTasks && (
        <NavLink to="/maintenance/my-tasks" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          My Tasks
        </NavLink>
      )}
      {canWorkOrders && (
        <NavLink to="/maintenance/work-orders" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          Work Orders
        </NavLink>
      )}
      {canCalibration && (
        <NavLink to="/maintenance/calibration" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          Calibration
        </NavLink>
      )}
      {canTechnicians && (
        <NavLink to="/maintenance/technicians" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          Technicians
        </NavLink>
      )}
      {canRequests && (
        <NavLink to="/maintenance/requests" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          Maintenance Requests
        </NavLink>
      )}
      {canSchedules && (
        <NavLink to="/maintenance/schedules" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          Preventive Schedules
        </NavLink>
      )}
      {canOverview && (
        <NavLink to="/maintenance/overview" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          Downtime Overview
        </NavLink>
      )}
    </nav>
  )
}
