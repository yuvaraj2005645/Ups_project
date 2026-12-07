import { lazy } from "react";

const lazyNamed = (loader, exportName) =>
  lazy(() => loader().then((mod) => ({ default: mod[exportName] })));

export const routeLoaders = {
  "/login": () => import("../pages/auth/LoginPage"),
  "/register": () => import("../pages/auth/RegisterPage"),
  "/forgot-password": () => import("../pages/auth/ForgotPasswordPage"),
  "/reset-password": () => import("../pages/auth/ResetPasswordPage"),
  "/accept-invitation": () => import("../pages/auth/AcceptInvitationPage"),

  "/dashboard": () => import("../pages/dashboard/AdminDashboard"),
  "/assign-shipments": () => import("../pages/operations/ShipmentAssignmentWizardPage"),
  "/shipments": () => import("../pages/shipments/ShipmentListPage"),
  "/shipments/new": () => import("../pages/shipments/CreateShipmentPage"),
  "/shipments/:id": () => import("../pages/shipments/ShipmentDetailPage"),
  "/shipments/:id/track": () => import("../pages/shipments/ShipmentTrackingPage"),

  "/fleet": () => import("../pages/fleet/VehicleListPage"),
  "/fleet/new": () => import("../pages/fleet/AddVehiclePage"),
  "/fleet/allocation": () => import("../pages/fleet/VehicleAllocationPage"),
  "/fleet/:id": () => import("../pages/fleet/VehicleDetailPage"),
  "/fleet/:id/edit": () => import("../pages/fleet/EditVehiclePage"),

  "/drivers": () => import("../pages/drivers/DriverListPage"),
  "/drivers/new": () => import("../pages/drivers/AddDriverPage"),
  "/drivers/:id": () => import("../pages/drivers/DriverDetailPage"),
  "/drivers/:id/edit": () => import("../pages/drivers/EditDriverPage"),

  "/routes": () => import("../pages/routes/RouteListPage"),
  "/routes/new": () => import("../pages/routes/CreateRoutePage"),
  "/routes/optimize": () => import("../pages/routes/RouteOptimizationPage"),
  "/routes/:id": () => import("../pages/routes/RouteDetailPage"),

  "/customers": () => import("../pages/customers/CustomerListPage"),
  "/customers/:id": () => import("../pages/customers/CustomerDetailPage"),

  "/warehouses": () => import("../pages/warehouses/WarehouseListPage"),
  "/warehouses/:id": () => import("../pages/warehouses/WarehouseDetailPage"),

  "/deliveries": () => import("../pages/deliveries/DeliveryListPage"),
  "/deliveries/:id": () => import("../pages/deliveries/DeliveryDetailPage"),

  "/users": () => import("../pages/admin/UserManagementPage"),
  "/audit-logs": () => import("../pages/admin/AuditLogsPage"),
  "/notifications": () => import("../pages/notifications/NotificationListPage"),
  "/settings": () => import("../pages/settings/SettingsPage"),
  "/profile": () => import("../pages/profile/ProfilePage"),

  "/driver/dashboard": () => import("../pages/driver-portal/DriverDashboard"),
  "/driver/shipments": () => import("../pages/driver-portal/MyShipments"),
  "/driver/route": () => import("../pages/driver-portal/MyRoute"),
  "/driver/navigate": () => import("../pages/driver-portal/RouteNavigation"),
  "/driver/update-status": () => import("../pages/driver-portal/UpdateStatus"),
  "/driver/pod": () => import("../pages/driver-portal/ProofOfDelivery"),
  "/driver/history": () => import("../pages/driver-portal/DeliveryHistory"),
  "/driver/deliveries": () => import("../pages/driver-portal/DriverDeliveriesPage"),
  "/driver/notifications": () => import("../pages/notifications/NotificationListPage"),
  "/driver/profile": () => import("../pages/driver-portal/DriverProfilePage"),
  "/driver/complete-profile": () => import("../pages/driver-portal/CompleteDriverProfilePage")
};

export const routeComponents = {
  LoginPage: lazyNamed(routeLoaders["/login"], "LoginPage"),
  RegisterPage: lazyNamed(routeLoaders["/register"], "RegisterPage"),
  ForgotPasswordPage: lazyNamed(routeLoaders["/forgot-password"], "ForgotPasswordPage"),
  ResetPasswordPage: lazyNamed(routeLoaders["/reset-password"], "ResetPasswordPage"),
  AcceptInvitationPage: lazyNamed(routeLoaders["/accept-invitation"], "AcceptInvitationPage"),

  AdminDashboard: lazyNamed(routeLoaders["/dashboard"], "AdminDashboard"),
  ShipmentListPage: lazyNamed(routeLoaders["/shipments"], "ShipmentListPage"),
  CreateShipmentPage: lazyNamed(routeLoaders["/shipments/new"], "CreateShipmentPage"),
  ShipmentDetailPage: lazyNamed(routeLoaders["/shipments/:id"], "ShipmentDetailPage"),
  ShipmentTrackingPage: lazyNamed(routeLoaders["/shipments/:id/track"], "ShipmentTrackingPage"),

  VehicleListPage: lazyNamed(routeLoaders["/fleet"], "VehicleListPage"),
  AddVehiclePage: lazyNamed(routeLoaders["/fleet/new"], "AddVehiclePage"),
  EditVehiclePage: lazyNamed(routeLoaders["/fleet/:id/edit"], "EditVehiclePage"),
  VehicleDetailPage: lazyNamed(routeLoaders["/fleet/:id"], "VehicleDetailPage"),
  VehicleAllocationPage: lazyNamed(routeLoaders["/fleet/allocation"], "VehicleAllocationPage"),

  DriverListPage: lazyNamed(routeLoaders["/drivers"], "DriverListPage"),
  AddDriverPage: lazyNamed(routeLoaders["/drivers/new"], "AddDriverPage"),
  EditDriverPage: lazyNamed(routeLoaders["/drivers/:id/edit"], "EditDriverPage"),
  DriverDetailPage: lazyNamed(routeLoaders["/drivers/:id"], "DriverDetailPage"),

  RouteListPage: lazyNamed(routeLoaders["/routes"], "RouteListPage"),
  CreateRoutePage: lazyNamed(routeLoaders["/routes/new"], "CreateRoutePage"),
  RouteDetailPage: lazyNamed(routeLoaders["/routes/:id"], "RouteDetailPage"),
  RouteOptimizationPage: lazyNamed(routeLoaders["/routes/optimize"], "RouteOptimizationPage"),
  ShipmentAssignmentWizardPage: lazyNamed(routeLoaders["/assign-shipments"], "ShipmentAssignmentWizardPage"),

  CustomerListPage: lazyNamed(routeLoaders["/customers"], "CustomerListPage"),
  CustomerDetailPage: lazyNamed(routeLoaders["/customers/:id"], "CustomerDetailPage"),

  WarehouseListPage: lazyNamed(routeLoaders["/warehouses"], "WarehouseListPage"),
  WarehouseDetailPage: lazyNamed(routeLoaders["/warehouses/:id"], "WarehouseDetailPage"),

  DeliveryListPage: lazyNamed(routeLoaders["/deliveries"], "DeliveryListPage"),
  DeliveryDetailPage: lazyNamed(routeLoaders["/deliveries/:id"], "DeliveryDetailPage"),

  UserManagementPage: lazyNamed(routeLoaders["/users"], "UserManagementPage"),
  AuditLogsPage: lazyNamed(routeLoaders["/audit-logs"], "AuditLogsPage"),
  NotificationListPage: lazyNamed(routeLoaders["/notifications"], "NotificationListPage"),
  SettingsPage: lazyNamed(routeLoaders["/settings"], "SettingsPage"),
  ProfilePage: lazyNamed(routeLoaders["/profile"], "ProfilePage"),

  DriverDashboard: lazyNamed(routeLoaders["/driver/dashboard"], "DriverDashboard"),
  DriverDeliveriesPage: lazyNamed(routeLoaders["/driver/deliveries"], "DriverDeliveriesPage"),
  DriverProfilePage: lazyNamed(routeLoaders["/driver/profile"], "DriverProfilePage"),
  CompleteDriverProfilePage: lazyNamed(routeLoaders["/driver/complete-profile"], "CompleteDriverProfilePage"),
  MyShipments: lazyNamed(routeLoaders["/driver/shipments"], "MyShipments"),
  MyRoute: lazyNamed(routeLoaders["/driver/route"], "MyRoute"),
  RouteNavigation: lazyNamed(routeLoaders["/driver/navigate"], "RouteNavigation"),
  UpdateStatus: lazyNamed(routeLoaders["/driver/update-status"], "UpdateStatus"),
  ProofOfDelivery: lazyNamed(routeLoaders["/driver/pod"], "ProofOfDelivery"),
  DeliveryHistory: lazyNamed(routeLoaders["/driver/history"], "DeliveryHistory")
};

const prefetchedPaths = new Set();

export const prefetchRoute = (path) => {
  if (!path || prefetchedPaths.has(path)) return;
  const loader = routeLoaders[path];
  if (!loader) return;
  prefetchedPaths.add(path);
  loader().catch(() => {
    prefetchedPaths.delete(path);
  });
};

export const prefetchPortalModules = (portal = "admin") => {
  if (typeof window === "undefined") return () => {};
  const targets =
    portal === "driver"
      ? [
          "/driver/dashboard",
          "/driver/shipments",
          "/driver/route",
          "/driver/update-status",
          "/driver/pod"
        ]
      : [
          "/dashboard",
          "/assign-shipments",
          "/shipments",
          "/fleet",
          "/drivers",
          "/routes"
        ];

  const runPrefetch = () => {
    targets.forEach((p) => prefetchRoute(p));
  };

  if (typeof window.requestIdleCallback === "function") {
    const id = window.requestIdleCallback(runPrefetch, { timeout: 1500 });
    return () => window.cancelIdleCallback?.(id);
  }
  const timerId = window.setTimeout(runPrefetch, 400);
  return () => window.clearTimeout(timerId);
};
