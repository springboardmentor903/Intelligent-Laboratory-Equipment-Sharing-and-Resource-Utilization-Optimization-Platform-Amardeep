import { NavLink } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { hasAnyRole } from '../access/roleAccess.js'

export default function BillingTabs() {
  const { user } = useAuth()
  const roles = user?.roles || []
  const isInstAdmin = hasAnyRole(roles, ['INSTITUTION_ADMIN'])
  const canCosts = hasAnyRole(roles, ['INSTITUTION_ADMIN', 'LAB_MANAGER', 'DEPARTMENT_HEAD'])
  const canBudgets = hasAnyRole(roles, ['INSTITUTION_ADMIN', 'DEPARTMENT_HEAD'])
  const canInvoices = hasAnyRole(roles, ['INSTITUTION_ADMIN', 'DEPARTMENT_HEAD'])

  return (
    <nav className="mw-tabs" aria-label="Cost and Billing sections">
      <NavLink to="/billing/my-charges" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
        My Usage Cost
      </NavLink>
      {isInstAdmin && (
        <NavLink to="/billing/charges" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          All Charges
        </NavLink>
      )}
      {canCosts && (
        <NavLink to="/billing/costs" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          Cost Overview
        </NavLink>
      )}
      {canBudgets && (
        <NavLink to="/billing/budgets" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          Budgets
        </NavLink>
      )}
      {canInvoices && (
        <NavLink to="/billing/invoices" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          Invoices
        </NavLink>
      )}
      {isInstAdmin && (
        <NavLink to="/billing/summary" className={({ isActive }) => `mw-tab${isActive ? ' active' : ''}`}>
          Financial Summary
        </NavLink>
      )}
    </nav>
  )
}
