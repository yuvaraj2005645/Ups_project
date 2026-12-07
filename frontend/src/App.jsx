import { Suspense, lazy } from "react";
import { BrowserRouter, Routes, Route, Navigate } from "react-router-dom";
import { AuthProvider, useAuth } from "./contexts/AuthContext";
import { ToastProvider } from "./components/Toast";
import { PrivateRoute } from "./components/PrivateRoute";
import { ErrorBoundary } from "./components/ErrorBoundary";
import { LoadingSpinner } from "./components/LoadingSpinner";
import { AuthLayout } from "./layouts/AuthLayout";
import { AdminLayout } from "./layouts/AdminLayout";
import { DriverLayout } from "./layouts/DriverLayout";

const lazyNamed = (loader, exportName) =>
  lazy(() => loader().then((mod) => ({ default: mod[exportName] })));

const LoginPage = lazyNamed(() => import("./pages/auth/LoginPage"), "LoginPage");
const RegisterPage = lazyNamed(() => import("./pages/auth/RegisterPage"), "RegisterPage");
const ForgotPasswordPage = lazyNamed(() => import("./pages/auth/ForgotPasswordPage"), "ForgotPasswordPage");
const ResetPasswordPage = lazyNamed(() => import("./pages/auth/ResetPasswordPage"), "ResetPasswordPage");
const AcceptInvitationPage = lazyNamed(() => import("./pages/auth/AcceptInvitationPage"), "AcceptInvitationPage");
const AdminDashboard = lazyNamed(() => import("./pages/dashboard/AdminDashboard"), "AdminDashboard");
const ShipmentListPage = lazyNamed(() => import("./pages/shipments/ShipmentListPage"), "ShipmentListPage");
const CreateShipmentPage = lazyNamed(() => import("./pages/shipments/CreateShipmentPage"), "CreateShipmentPage");
const ShipmentDetailPage = lazyNamed(() => import("./pages/shipments/ShipmentDetailPage"), "ShipmentDetailPage");
const ShipmentTrackingPage = lazyNamed(() => import("./pages/shipments/ShipmentTrackingPage"), "ShipmentTrackingPage");
const VehicleListPage = lazyNamed(() => import("./pages/fleet/VehicleListPage"), "VehicleListPage");
const AddVehiclePage = lazyNamed(() => import("./pages/fleet/AddVehiclePage"), "AddVehiclePage");
const EditVehiclePage = lazyNamed(() => import("./pages/fleet/EditVehiclePage"), "EditVehiclePage");
const VehicleDetailPage = lazyNamed(() => import("./pages/fleet/VehicleDetailPage"), "VehicleDetailPage");
const VehicleAllocationPage = lazyNamed(() => import("./pages/fleet/VehicleAllocationPage"), "VehicleAllocationPage");
const DriverListPage = lazyNamed(() => import("./pages/drivers/DriverListPage"), "DriverListPage");
const AddDriverPage = lazyNamed(() => import("./pages/drivers/AddDriverPage"), "AddDriverPage");
const EditDriverPage = lazyNamed(() => import("./pages/drivers/EditDriverPage"), "EditDriverPage");
const DriverDetailPage = lazyNamed(() => import("./pages/drivers/DriverDetailPage"), "DriverDetailPage");
const RouteListPage = lazyNamed(() => import("./pages/routes/RouteListPage"), "RouteListPage");
const CreateRoutePage = lazyNamed(() => import("./pages/routes/CreateRoutePage"), "CreateRoutePage");
const RouteDetailPage = lazyNamed(() => import("./pages/routes/RouteDetailPage"), "RouteDetailPage");
const RouteOptimizationPage = lazyNamed(() => import("./pages/routes/RouteOptimizationPage"), "RouteOptimizationPage");
const ShipmentAssignmentWizardPage = lazyNamed(() => import("./pages/operations/ShipmentAssignmentWizardPage"), "ShipmentAssignmentWizardPage");
const CustomerListPage = lazyNamed(() => import("./pages/customers/CustomerListPage"), "CustomerListPage");
const CustomerDetailPage = lazyNamed(() => import("./pages/customers/CustomerDetailPage"), "CustomerDetailPage");
const WarehouseListPage = lazyNamed(() => import("./pages/warehouses/WarehouseListPage"), "WarehouseListPage");
const WarehouseDetailPage = lazyNamed(() => import("./pages/warehouses/WarehouseDetailPage"), "WarehouseDetailPage");
const DeliveryListPage = lazyNamed(() => import("./pages/deliveries/DeliveryListPage"), "DeliveryListPage");
const DeliveryDetailPage = lazyNamed(() => import("./pages/deliveries/DeliveryDetailPage"), "DeliveryDetailPage");
const UserManagementPage = lazyNamed(() => import("./pages/admin/UserManagementPage"), "UserManagementPage");
const AuditLogsPage = lazyNamed(() => import("./pages/admin/AuditLogsPage"), "AuditLogsPage");
const NotificationListPage = lazyNamed(() => import("./pages/notifications/NotificationListPage"), "NotificationListPage");
const SettingsPage = lazyNamed(() => import("./pages/settings/SettingsPage"), "SettingsPage");
const ProfilePage = lazyNamed(() => import("./pages/profile/ProfilePage"), "ProfilePage");
const DriverDashboard = lazyNamed(() => import("./pages/driver-portal/DriverDashboard"), "DriverDashboard");
const DriverDeliveriesPage = lazyNamed(() => import("./pages/driver-portal/DriverDeliveriesPage"), "DriverDeliveriesPage");
const DriverProfilePage = lazyNamed(() => import("./pages/driver-portal/DriverProfilePage"), "DriverProfilePage");
const CompleteDriverProfilePage = lazyNamed(() => import("./pages/driver-portal/CompleteDriverProfilePage"), "CompleteDriverProfilePage");
const MyShipments = lazyNamed(() => import("./pages/driver-portal/MyShipments"), "MyShipments");
const MyRoute = lazyNamed(() => import("./pages/driver-portal/MyRoute"), "MyRoute");
const RouteNavigation = lazyNamed(() => import("./pages/driver-portal/RouteNavigation"), "RouteNavigation");
const UpdateStatus = lazyNamed(() => import("./pages/driver-portal/UpdateStatus"), "UpdateStatus");
const ProofOfDelivery = lazyNamed(() => import("./pages/driver-portal/ProofOfDelivery"), "ProofOfDelivery");
const DeliveryHistory = lazyNamed(() => import("./pages/driver-portal/DeliveryHistory"), "DeliveryHistory");

const RootRedirect = () => {
  const { hasRole, isAuthenticated, isLoading } = useAuth();
  if (isLoading) return null;
  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }
  if (hasRole("DRIVER")) {
    return <Navigate to="/driver/dashboard" replace />;
  }
  return <Navigate to="/dashboard" replace />;
};

export const App = () => {
  return (
    <ErrorBoundary>
      <BrowserRouter future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <ToastProvider>
          <AuthProvider>
            <Suspense fallback={<LoadingSpinner fullPage message="Loading FleetOps view..." />}>
              <Routes>
                {/* Public Auth Routes */}
                <Route element={<AuthLayout />}>
                  <Route path="/login" element={<LoginPage />} />
                  <Route path="/register" element={<RegisterPage />} />
                  <Route path="/forgot-password" element={<ForgotPasswordPage />} />
                  <Route path="/reset-password" element={<ResetPasswordPage />} />
                  <Route path="/accept-invitation" element={<AcceptInvitationPage />} />
                </Route>

                {/* Smart Root Index Redirect */}
                <Route path="/" element={<RootRedirect />} />

                {/* Admin & Dispatcher Protected Portal */}
                <Route
                  element={
                    <PrivateRoute allowedRoles={["ADMIN", "DISPATCHER"]}>
                      <AdminLayout />
                    </PrivateRoute>
                  }
                >
                  <Route path="/dashboard" element={<AdminDashboard />} />

                  {/* Shipments */}
                  <Route path="/shipments" element={<ShipmentListPage />} />
                  <Route path="/shipments/new" element={<CreateShipmentPage />} />
                  <Route path="/shipments/:id" element={<ShipmentDetailPage />} />
                  <Route path="/shipments/:id/track" element={<ShipmentTrackingPage />} />

                  {/* Fleet Vehicles */}
                  <Route path="/fleet" element={<VehicleListPage />} />
                  <Route path="/fleet/new" element={<AddVehiclePage />} />
                  <Route path="/fleet/allocation" element={<VehicleAllocationPage />} />
                  <Route path="/fleet/:id" element={<VehicleDetailPage />} />
                  <Route path="/fleet/:id/edit" element={<EditVehiclePage />} />

                  {/* Driver Personnel */}
                  <Route path="/drivers" element={<DriverListPage />} />
                  <Route path="/drivers/new" element={<AddDriverPage />} />
                  <Route path="/drivers/:id" element={<DriverDetailPage />} />
                  <Route path="/drivers/:id/edit" element={<EditDriverPage />} />

                  {/* Delivery Routes */}
                  <Route path="/routes" element={<RouteListPage />} />
                  <Route path="/routes/new" element={<CreateRoutePage />} />
                  <Route path="/routes/optimize" element={<RouteOptimizationPage />} />
                  <Route path="/routes/:id" element={<RouteDetailPage />} />
                  <Route path="/assign-shipments" element={<ShipmentAssignmentWizardPage />} />

                  {/* Customer Accounts */}
                  <Route path="/customers" element={<CustomerListPage />} />
                  <Route path="/customers/:id" element={<CustomerDetailPage />} />

                  {/* Warehouse Facilities */}
                  <Route path="/warehouses" element={<WarehouseListPage />} />
                  <Route path="/warehouses/:id" element={<WarehouseDetailPage />} />

                  {/* Deliveries Registry */}
                  <Route path="/deliveries" element={<DeliveryListPage />} />
                  <Route path="/deliveries/:id" element={<DeliveryDetailPage />} />

                  {/* Reports & Analytics redirect to Dashboard */}
                  <Route path="/reports/shipments" element={<Navigate to="/dashboard" replace />} />
                  <Route path="/reports/deliveries" element={<Navigate to="/dashboard" replace />} />
                  <Route path="/reports/vehicle-utilization" element={<Navigate to="/dashboard" replace />} />
                  <Route path="/reports/driver-performance" element={<Navigate to="/dashboard" replace />} />
                  <Route path="/reports/route-efficiency" element={<Navigate to="/dashboard" replace />} />

                  {/* System Admin only routes */}
                  <Route
                    path="/users"
                    element={
                      <PrivateRoute allowedRoles={["ADMIN"]}>
                        <UserManagementPage />
                      </PrivateRoute>
                    }
                  />
                  <Route
                    path="/audit-logs"
                    element={
                      <PrivateRoute allowedRoles={["ADMIN"]}>
                        <AuditLogsPage />
                      </PrivateRoute>
                    }
                  />
                  <Route
                    path="/settings"
                    element={
                      <PrivateRoute allowedRoles={["ADMIN"]}>
                        <SettingsPage />
                      </PrivateRoute>
                    }
                  />

                  {/* Shared operational notifications & profile */}
                  <Route path="/notifications" element={<NotificationListPage />} />
                  <Route path="/profile" element={<ProfilePage />} />
                </Route>

                {/* Driver Dedicated Protected Portal */}
                <Route
                  path="/driver"
                  element={
                    <PrivateRoute allowedRoles={["DRIVER"]}>
                      <DriverLayout />
                    </PrivateRoute>
                  }
                >
                  <Route index element={<Navigate to="dashboard" replace />} />
                  <Route path="dashboard" element={<DriverDashboard />} />
                  <Route path="shipments" element={<MyShipments />} />
                  <Route path="route" element={<MyRoute />} />
                  <Route path="navigate" element={<RouteNavigation />} />
                  <Route path="update-status" element={<UpdateStatus />} />
                  <Route path="pod" element={<ProofOfDelivery />} />
                  <Route path="pod/:id" element={<ProofOfDelivery />} />
                  <Route path="history" element={<DeliveryHistory />} />
                  <Route path="deliveries" element={<DriverDeliveriesPage />} />
                  <Route path="notifications" element={<NotificationListPage />} />
                  <Route path="profile" element={<DriverProfilePage />} />
                  <Route path="complete-profile" element={<CompleteDriverProfilePage />} />
                </Route>

                {/* Catch-all Fallback */}
                <Route path="*" element={<Navigate to="/" replace />} />
              </Routes>
            </Suspense>
          </AuthProvider>
        </ToastProvider>
      </BrowserRouter>
    </ErrorBoundary>
  );
};

export default App;
