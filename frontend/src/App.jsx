import { Suspense } from "react";
import { BrowserRouter, Routes, Route, Navigate } from "react-router-dom";
import { AuthProvider, useAuth } from "./contexts/AuthContext";
import { ToastProvider } from "./components/Toast";
import { PrivateRoute } from "./components/PrivateRoute";
import { ErrorBoundary } from "./components/ErrorBoundary";
import { LoadingSpinner } from "./components/LoadingSpinner";
import { AuthLayout } from "./layouts/AuthLayout";
import { AdminLayout } from "./layouts/AdminLayout";
import { DriverLayout } from "./layouts/DriverLayout";
import { routeComponents } from "./utils/routePrefetch";

const {
  LoginPage,
  RegisterPage,
  ForgotPasswordPage,
  ResetPasswordPage,
  AcceptInvitationPage,
  AdminDashboard,
  ShipmentListPage,
  CreateShipmentPage,
  ShipmentDetailPage,
  ShipmentTrackingPage,
  VehicleListPage,
  AddVehiclePage,
  EditVehiclePage,
  VehicleDetailPage,
  VehicleAllocationPage,
  DriverListPage,
  AddDriverPage,
  EditDriverPage,
  DriverDetailPage,
  RouteListPage,
  CreateRoutePage,
  RouteDetailPage,
  RouteOptimizationPage,
  ShipmentAssignmentWizardPage,
  CustomerListPage,
  CustomerDetailPage,
  WarehouseListPage,
  WarehouseDetailPage,
  DeliveryListPage,
  DeliveryDetailPage,
  UserManagementPage,
  AuditLogsPage,
  NotificationListPage,
  SettingsPage,
  ProfilePage,
  DriverDashboard,
  DriverDeliveriesPage,
  DriverProfilePage,
  CompleteDriverProfilePage,
  MyShipments,
  MyRoute,
  RouteNavigation,
  UpdateStatus,
  ProofOfDelivery,
  DeliveryHistory
} = routeComponents;

const PublicSuspense = ({ children }) => (
  <Suspense fallback={<LoadingSpinner fullPage message="Loading FleetOps view..." />}>
    {children}
  </Suspense>
);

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
            <Routes>
              {/* Public Auth Routes */}
              <Route element={<PublicSuspense><AuthLayout /></PublicSuspense>}>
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
          </AuthProvider>
        </ToastProvider>
      </BrowserRouter>
    </ErrorBoundary>
  );
};

export default App;
