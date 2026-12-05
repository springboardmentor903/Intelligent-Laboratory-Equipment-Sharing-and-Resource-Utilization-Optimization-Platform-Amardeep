import { lazy, Suspense } from 'react'
import { Routes, Route } from 'react-router-dom'
import MainLayout from './layouts/MainLayout'
import ProtectedRoute from './components/ProtectedRoute'
import Home from './pages/Home'
import Login from './pages/Login'
import Register from './pages/Register'
import RegisterInstitution from './pages/RegisterInstitution'
import ApplySystemAdmin from './pages/ApplySystemAdmin'
import Dashboard from './pages/Dashboard'
import Equipment from './pages/Equipment'
import Bookings from './pages/Bookings'
import BookingDetails from './pages/BookingDetails'
import Utilization from './pages/Utilization'
import Monitoring from './pages/Monitoring'
import Maintenance from './pages/Maintenance'
import NotFound from './pages/NotFound'
import PasswordReset from './pages/PasswordReset'
import Profile from './pages/Profile'
import MyWaitlist from './pages/MyWaitlist'
import Approvals from './pages/Approvals'
import SharedEquipment from './pages/SharedEquipment'
import AccessRequests from './pages/AccessRequests'
import Agreements from './pages/Agreements'
import MySharedAccess from './pages/MySharedAccess'
import SharingAnalytics from './pages/SharingAnalytics'
import PartnershipReport from './pages/PartnershipReport'
import OAuthCallback from './pages/OAuthCallback'
import WorkOrders from './pages/WorkOrders'
import WorkOrderDetail from './pages/WorkOrderDetail'
import MaintenanceRequests from './pages/MaintenanceRequests'
import PreventiveSchedules from './pages/PreventiveSchedules'
import MaintenanceOverview from './pages/MaintenanceOverview'
import Calibration from './pages/Calibration'
import MyTasks from './pages/MyTasks'
import Technicians from './pages/Technicians'
import MyUsageCost from './pages/MyUsageCost'
import InstitutionalCharges from './pages/InstitutionalCharges'
import CostOverview from './pages/CostOverview'
import Budgets from './pages/Budgets'
import Invoices from './pages/Invoices'
import InvoiceDetail from './pages/InvoiceDetail'
import FinancialSummary from './pages/FinancialSummary'
import Notifications from './pages/Notifications'
import NotificationPreferences from './pages/NotificationPreferences'
import Reports from './pages/Reports'
const BookingCalendar = lazy(() => import('./pages/BookingCalendar'))
import {
  BUDGETS_ROLES,
  CALIBRATION_ROLES,
  COST_OVERVIEW_ROLES,
  INSTITUTION_BILLING_ROLES,
  INVOICES_ROLES,
  MAINTENANCE_OVERVIEW_ROLES,
  MAINTENANCE_REQUESTS_ROLES,
  MY_TASKS_ROLES,
  PREVENTIVE_SCHEDULES_ROLES,
  REPORTS_ROLES,
  SHARING_ANALYTICS_ROLES,
  SUPPORTED_ROLES,
  TECHNICIANS_ROLES,
  WORK_ORDERS_ROLES,
} from './access/roleAccess.js'

export default function App() {
  return (
    <Routes>
      <Route element={<MainLayout />}>
        <Route path="/" element={<Home />} />
        <Route path="/login" element={<Login />} />
        <Route path="/register" element={<Register />} />
        <Route path="/register-institution" element={<RegisterInstitution />} />
        <Route path="/apply-system-admin" element={<ApplySystemAdmin />} />

        <Route element={<ProtectedRoute allowedRoles={SUPPORTED_ROLES} />}>
          <Route path="/dashboard" element={<Dashboard />} />
          <Route path="/equipment" element={<Equipment />} />
          <Route path="/sharing/discovery" element={<SharedEquipment />} />
          <Route path="/sharing/requests" element={<AccessRequests />} />
          <Route path="/sharing/agreements" element={<Agreements />} />
          <Route path="/sharing/my-access" element={<MySharedAccess />} />
          <Route path="/bookings" element={<Bookings />} />
          <Route path="/bookings/:id" element={<BookingDetails />} />
          <Route path="/booking-calendar" element={
            <Suspense fallback={<div className="module-state" role="status">Loading calendar…</div>}>
              <BookingCalendar />
            </Suspense>
          } />
          <Route path="/utilization" element={<Utilization />} />
          <Route path="/monitoring" element={<Monitoring />} />
          <Route path="/maintenance" element={<Maintenance />} />
          <Route path="/profile" element={<Profile />} />
          <Route path="/waitlist" element={<MyWaitlist />} />
          <Route path="/approvals" element={<Approvals />} />
        </Route>
        <Route element={<ProtectedRoute allowedRoles={SHARING_ANALYTICS_ROLES} />}>
          <Route path="/sharing/analytics" element={<SharingAnalytics />} />
          <Route path="/sharing/partnership-report" element={<PartnershipReport />} />
        </Route>
        <Route element={<ProtectedRoute allowedRoles={WORK_ORDERS_ROLES} />}>
          <Route path="/maintenance/work-orders" element={<WorkOrders />} />
          <Route path="/maintenance/work-orders/:id" element={<WorkOrderDetail />} />
        </Route>
        <Route element={<ProtectedRoute allowedRoles={MAINTENANCE_REQUESTS_ROLES} />}>
          <Route path="/maintenance/requests" element={<MaintenanceRequests />} />
        </Route>
        <Route element={<ProtectedRoute allowedRoles={PREVENTIVE_SCHEDULES_ROLES} />}>
          <Route path="/maintenance/schedules" element={<PreventiveSchedules />} />
        </Route>
        <Route element={<ProtectedRoute allowedRoles={MAINTENANCE_OVERVIEW_ROLES} />}>
          <Route path="/maintenance/overview" element={<MaintenanceOverview />} />
        </Route>
        <Route element={<ProtectedRoute allowedRoles={CALIBRATION_ROLES} />}>
          <Route path="/maintenance/calibration" element={<Calibration />} />
        </Route>
        <Route element={<ProtectedRoute allowedRoles={MY_TASKS_ROLES} />}>
          <Route path="/maintenance/my-tasks" element={<MyTasks />} />
        </Route>
        <Route element={<ProtectedRoute allowedRoles={TECHNICIANS_ROLES} />}>
          <Route path="/maintenance/technicians" element={<Technicians />} />
        </Route>
        <Route element={<ProtectedRoute allowedRoles={SUPPORTED_ROLES} />}>
          <Route path="/billing/my-charges" element={<MyUsageCost />} />
          <Route path="/notifications" element={<Notifications />} />
          <Route path="/notifications/preferences" element={<NotificationPreferences />} />
        </Route>
        <Route element={<ProtectedRoute allowedRoles={COST_OVERVIEW_ROLES} />}>
          <Route path="/billing/costs" element={<CostOverview />} />
        </Route>
        <Route element={<ProtectedRoute allowedRoles={BUDGETS_ROLES} />}>
          <Route path="/billing/budgets" element={<Budgets />} />
        </Route>
        <Route element={<ProtectedRoute allowedRoles={INVOICES_ROLES} />}>
          <Route path="/billing/invoices" element={<Invoices />} />
          <Route path="/billing/invoices/:id" element={<InvoiceDetail />} />
        </Route>
        <Route element={<ProtectedRoute allowedRoles={INSTITUTION_BILLING_ROLES} />}>
          <Route path="/billing/charges" element={<InstitutionalCharges />} />
          <Route path="/billing/summary" element={<FinancialSummary />} />
        </Route>
        <Route element={<ProtectedRoute allowedRoles={REPORTS_ROLES} />}>
          <Route path="/reports" element={<Reports />} />
        </Route>
        <Route path="/password-reset" element={<PasswordReset />} />
        <Route path="/oauth/callback" element={<OAuthCallback />} />
        <Route path="*" element={<NotFound />} />
      </Route>
    </Routes>
  )
}
