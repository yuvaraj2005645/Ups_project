import { BrowserRouter, Routes, Route, Navigate } from "react-router-dom";
import { AuthProvider, useAuth } from "./contexts/AuthContext";
import { ToastProvider } from "./components/Toast";
import { PrivateRoute } from "./components/PrivateRoute";
import { AuthLayout } from "./layouts/AuthLayout";
import { AdminLayout } from "./layouts/AdminLayout";
import { DriverLayout } from "./layouts/DriverLayout";
import { LoginPage } from "./pages/auth/LoginPage";
import { ForgotPasswordPage } from "./pages/auth/ForgotPasswordPage";
import { ResetPasswordPage } from "./pages/auth/ResetPasswordPage";
import { AdminDashboard } from "./pages/dashboard/AdminDashboard";
import { ShipmentListPage } from "./pages/shipments/ShipmentListPage";
import { CreateShipmentPage } from "./pages/shipments/CreateShipmentPage";
import { ShipmentDetailPage } from "./pages/shipments/ShipmentDetailPage";
import { ShipmentTrackingPage } from "./pages/shipments/ShipmentTrackingPage";
import { VehicleListPage } from "./pages/fleet/VehicleListPage";
import { AddVehiclePage } from "./pages/fleet/AddVehiclePage";
import { EditVehiclePage } from "./pages/fleet/EditVehiclePage";
import { VehicleDetailPage } from "./pages/fleet/VehicleDetailPage";
import { VehicleAllocationPage } from "./pages/fleet/VehicleAllocationPage";
import { DriverListPage } from "./pages/drivers/DriverListPage";
import { AddDriverPage } from "./pages/drivers/AddDriverPage";
import { EditDriverPage } from "./pages/drivers/EditDriverPage";
import { DriverDetailPage } from "./pages/drivers/DriverDetailPage";
import { RouteListPage } from "./pages/routes/RouteListPage";
import { CreateRoutePage } from "./pages/routes/CreateRoutePage";
import { RouteDetailPage } from "./pages/routes/RouteDetailPage";
import { RouteOptimizationPage } from "./pages/routes/RouteOptimizationPage";
import { CustomerListPage } from "./pages/customers/CustomerListPage";
import { CustomerDetailPage } from "./pages/customers/CustomerDetailPage";
import { WarehouseListPage } from "./pages/warehouses/WarehouseListPage";
import { WarehouseDetailPage } from "./pages/warehouses/WarehouseDetailPage";
import { DeliveryListPage } from "./pages/deliveries/DeliveryListPage";
import { DeliveryDetailPage } from "./pages/deliveries/DeliveryDetailPage";
import { UserManagementPage } from "./pages/admin/UserManagementPage";
import { AuditLogsPage } from "./pages/admin/AuditLogsPage";
import { NotificationListPage } from "./pages/notifications/NotificationListPage";
import { SettingsPage } from "./pages/settings/SettingsPage";
import { ProfilePage } from "./pages/profile/ProfilePage";
import { DriverDashboard } from "./pages/driver-portal/DriverDashboard";
import { DriverDeliveriesPage } from "./pages/driver-portal/DriverDeliveriesPage";
import { DriverProofOfDeliveryPage } from "./pages/driver-portal/DriverProofOfDeliveryPage";
import { DriverProfilePage } from "./pages/driver-portal/DriverProfilePage";
import { MyShipments } from "./pages/driver-portal/MyShipments";
import { MyRoute } from "./pages/driver-portal/MyRoute";
import { RouteNavigation } from "./pages/driver-portal/RouteNavigation";
import { UpdateStatus } from "./pages/driver-portal/UpdateStatus";
import { ProofOfDelivery } from "./pages/driver-portal/ProofOfDelivery";
import { DeliveryHistory } from "./pages/driver-portal/DeliveryHistory";

const RootRedirect = () => {
  const { user, isAuthenticated, isLoading } = useAuth();
  if (isLoading) return null;
  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }
  if (user?.role === "DRIVER") {
    return <Navigate to="/driver/dashboard" replace />;
  }
  return <Navigate to="/dashboard" replace />;
};

export const App = () => {
  return (
    <BrowserRouter>
      <ToastProvider>
        <AuthProvider>
          <Routes>
            {/* Public Auth Routes */}
            <Route element={<AuthLayout />}>
              <Route path="/login" element={<LoginPage />} />
              <Route path="/forgot-password" element={<ForgotPasswordPage />} />
              <Route path="/reset-password" element={<ResetPasswordPage />} />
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

              {/* Customer Accounts */}
              <Route path="/customers" element={<CustomerListPage />} />
              <Route path="/customers/:id" element={<CustomerDetailPage />} />

              {/* Warehouse Facilities */}
              <Route path="/warehouses" element={<WarehouseListPage />} />
              <Route path="/warehouses/:id" element={<WarehouseDetailPage />} />

              {/* Deliveries Registry */}
              <Route path="/deliveries" element={<DeliveryListPage />} />
              <Route path="/deliveries/:id" element={<DeliveryDetailPage />} />

              {/* Reports & Analytics — consolidated into Dashboard.
                  All /reports/* URLs redirect to /dashboard so existing
                  bookmarks and links continue to work without a 404. */}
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
                <PrivateRoute allowedRoles={["DRIVER", "ADMIN"]}>
                  <DriverLayout />
                </PrivateRoute>
              }
            >
              <Route path="dashboard" element={<DriverDashboard />} />
              <Route path="shipments" element={<MyShipments />} />
              <Route path="route" element={<MyRoute />} />
              <Route path="navigate" element={<RouteNavigation />} />
              <Route path="update-status" element={<UpdateStatus />} />
              <Route path="pod" element={<ProofOfDelivery />} />
              <Route path="pod/:id" element={<DriverProofOfDeliveryPage />} />
              <Route path="history" element={<DeliveryHistory />} />
              <Route path="deliveries" element={<DriverDeliveriesPage />} />
              <Route path="profile" element={<DriverProfilePage />} />
            </Route>

            {/* Catch-all Fallback */}
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </AuthProvider>
      </ToastProvider>
    </BrowserRouter>
  );
};

export default App;
