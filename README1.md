# FLEETOPS — COMPLETE ROLE-BASED ORDER, SHIPMENT & DELIVERY MANAGEMENT SYSTEM

## PROJECT OBJECTIVE

Inspect the entire existing FleetOps application and upgrade its current functionality into a fully integrated, role-based logistics management system.

Implement a centralized order-to-delivery workflow in which:

- **ADMIN** manages customers, orders, products, warehouses, inventory and exclusively creates and dispatches shipments.
- **DISPATCHER** receives Admin-created shipments and manages shipment reception, load planning, vehicle allocation, driver assignment and route optimization.
- **DRIVER** receives assigned shipment details, manages delivery execution, updates shipment status, shares GPS location and submits proof of delivery.
- **CUSTOMER** can place orders and track their orders and deliveries if customer functionality already exists.

The entire workflow must work across the existing frontend and backend with actual data synchronization.

IMPORTANT DEVELOPMENT INSTRUCTIONS:

1. Inspect the complete existing project before modifying anything.
2. Understand the current folder structure, components, pages, API integrations, controllers, services, repositories, security configuration and database architecture.
3. Modify the existing application rather than creating a separate application.
4. Reuse existing components, pages, APIs, models and functionality wherever possible.
5. Do not duplicate existing pages or create unnecessary components.
6. Preserve existing UI design, navigation structure, responsive behavior, dashboard charts and working functionalities unless modification is required.
7. Do not introduce fake, hardcoded or randomly generated demo data.
8. Use actual backend responses and existing application data.
9. Implement complete frontend-to-backend integration.
10. Do not introduce TypeScript. Use JavaScript ES6 and JSX.

---

# 1. ADMIN — CENTRALIZED BUSINESS AND ORDER MANAGEMENT

Admin must have complete control over customer orders, products, warehouses, inventory and shipment creation.

## 1.1 Order Management

Modify the existing Admin Order Management page or create one if it does not exist.

Admin must be able to:

- View all customer orders.
- Receive newly submitted customer orders.
- View unique order ID and order date.
- View customer name, contact information and delivery address.
- View ordered products, quantities, prices, weight and volume.
- Review order details before approval.
- Check product availability and warehouse inventory.
- Select the appropriate warehouse for fulfillment.
- Approve or reject orders.
- Provide rejection reasons.
- Track order processing history.
- View pending, approved, rejected, processing, shipped and completed orders.
- Convert approved orders into shipments.

Order approval must validate product availability before confirming fulfillment.

## 1.2 Product Management

Admin must exclusively manage the product catalog.

Implement:

- Create products.
- Edit product information.
- View product details.
- Delete or deactivate products.
- Manage product name, SKU, category and description.
- Manage price, weight, dimensions and volume.
- Associate products with warehouses.
- View available, reserved and total stock.
- Track product inventory.

Prevent deletion of products that are associated with active orders or shipments unless an appropriate archival mechanism exists.

## 1.3 Warehouse Management

Admin must manage all warehouse information and inventory.

Implement:

- Create and update warehouses.
- View warehouse details.
- Manage warehouse name, address and location.
- Manage maximum storage capacity.
- Track current warehouse utilization.
- Associate products with warehouses.
- Manage stock quantities.
- Track available stock and reserved stock.
- Monitor incoming and outgoing inventory.
- View warehouse-wise inventory.
- Prevent stock allocation beyond available inventory.
- Display warehouse capacity and stock utilization.

Warehouse stock should update consistently when orders are approved, shipments are created and inventory is dispatched.

## 1.4 Shipment Management — ADMIN ONLY

This is a critical permission requirement.

**Only Admin can create shipments. Dispatcher must never have shipment creation permissions.**

Admin must be able to:

- View all shipments.
- Create shipments only from approved customer orders.
- Generate unique shipment tracking IDs.
- Associate shipments with the corresponding order and customer.
- Associate products and quantities.
- Select the fulfillment warehouse.
- Calculate total shipment weight and volume.
- Specify shipment priority.
- Set delivery destination and expected delivery date.
- Add delivery instructions and remarks.
- Edit shipment details before dispatch.
- Validate shipment information.
- View shipment history.
- View shipment status and tracking information.

Each shipment must maintain a relationship with its original customer order.

## 1.5 Send Shipment to Dispatcher

Provide a dedicated **Send to Dispatcher** action.

When Admin clicks this action:

1. Validate the shipment information.
2. Confirm the shipment is ready for dispatch planning.
3. Record the dispatch date and time.
4. Associate the shipment with the intended Dispatcher or dispatcher queue.
5. Update shipment status to SENT_TO_DISPATCHER.
6. Make the shipment available in the Dispatcher's Received Shipments page.
7. Record the handover in shipment history.
8. Notify the Dispatcher.

After successful handover, Admin must still be able to monitor the shipment.

Do not allow duplicate dispatch submissions.

---

# 2. DISPATCHER — SHIPMENT RECEPTION AND LOGISTICS MANAGEMENT

Dispatcher is responsible for operational logistics, not order processing or shipment creation.

Dispatcher can only manage shipments that Admin has created and forwarded.

## 2.1 Received Shipments

Create or modify the existing Dispatcher shipment page into a Received Shipments module.

Display all shipments sent by Admin.

Each shipment should contain:

- Shipment tracking ID.
- Original order ID.
- Customer name and contact.
- Product details.
- Product quantities.
- Total weight.
- Total volume.
- Warehouse name.
- Pickup address.
- Delivery destination.
- Shipment priority.
- Expected delivery date.
- Admin dispatch date.
- Current shipment status.

Provide actions to:

- View shipment details.
- Accept or acknowledge receipt.
- Add operational remarks.
- Move the shipment into load planning.
- View shipment history.

The Dispatcher must not be able to:

- Create shipments.
- Create customer orders.
- Approve or reject customer orders.
- Modify original product information.
- Modify original customer order information.
- Change shipment ownership or tracking identity.

Any correction to original order or shipment information must be handled by Admin through an authorized process.

## 2.2 Load Management

Implement a functional Load Management module.

Dispatcher must be able to:

- Create and manage operational loads from received shipments.
- Associate one or multiple compatible shipments with a load.
- View shipment weight and volume.
- Calculate total load weight.
- Calculate total load volume.
- View vehicle capacity requirements.
- Validate weight and volume constraints.
- Display load utilization percentages.
- Prevent overloading.
- Update load planning information.

A load must support shipment consolidation only when the shipments are operationally compatible.

Maintain a relationship between loads and their associated shipments.

## 2.3 Vehicle Allocation

Dispatcher must manage vehicle allocation.

Implement:

- Display available vehicles.
- View vehicle registration number.
- View vehicle type and capacity.
- View maximum weight and volume capacity.
- View current availability.
- View maintenance status.
- Recommend suitable vehicles based on load requirements.
- Confirm vehicle allocation.
- Prevent unavailable vehicles from being assigned.
- Prevent allocation exceeding vehicle weight or volume capacity.
- Associate allocated vehicles with the appropriate load or shipment.

Vehicle allocation must be persisted in the backend.

## 2.4 Driver Assignment

Dispatcher must manage driver allocation.

Implement:

- Display available drivers.
- View driver name and contact information.
- View driver availability.
- View assigned vehicle.
- Assign drivers to loads or individual shipments.
- Associate the driver, vehicle, load and route.
- Prevent assigning unavailable drivers.
- Prevent duplicate active assignments.
- Record assignment date and time.
- Notify drivers after successful assignment.

A driver must receive shipment details automatically after assignment.

If a load contains multiple shipments, all authorized shipment details must be available to the assigned driver.

## 2.5 Route Optimization

Modify the existing Route Optimization functionality.

Implement:

- Generate optimized routes for assigned loads.
- Associate routes with delivery stops.
- Display pickup and destination locations.
- Calculate route distance and estimated travel time when supported by existing routing services.
- Allow dispatcher to review and confirm routes.
- Track delivery stop completion.
- Update route progress based on driver status updates.

Preserve the existing nearest-neighbor and Haversine functionality if already implemented.

## 2.6 Live Tracking and Delivery Monitoring

Dispatcher must be able to:

- View assigned drivers and vehicles.
- Monitor live GPS locations when available.
- View shipment status.
- Track route progress.
- View completed and pending delivery stops.
- Identify failed deliveries.
- Monitor delayed shipments.
- View delivery exceptions.
- Receive status update notifications.

---

# 3. DRIVER — ASSIGNED SHIPMENT AND DELIVERY MANAGEMENT

Modify the existing Driver pages without creating unnecessary duplicate pages.

The driver must only access shipments assigned to the authenticated driver.

## 3.1 My Shipments

Display all shipments assigned to the logged-in driver.

Show:

- Shipment tracking ID.
- Original order ID.
- Customer details.
- Product names and quantities.
- Total weight and volume.
- Pickup warehouse.
- Pickup address.
- Delivery address.
- Assigned vehicle and registration number.
- Assigned load.
- Assigned route.
- Expected delivery date.
- Current status.

Separate active, completed and failed shipments.

## 3.2 Update Status — IMPORTANT MODIFICATION

Modify the existing Driver Update Status page.

When the Dispatcher successfully assigns a shipment to a driver, its complete details must automatically appear on this page.

Do not require drivers to manually enter shipment IDs or search for unassigned shipments.

Display a shipment information card or detail section containing:

**Shipment Information**
- Shipment tracking ID.
- Order reference.
- Shipment priority.
- Shipment creation date.
- Expected delivery date.
- Current shipment status.

**Customer Information**
- Customer name.
- Customer contact number.
- Delivery address.
- Delivery instructions.

**Product Information**
- Product names.
- Product quantities.
- Total shipment weight.
- Total shipment volume.

**Pickup Information**
- Warehouse name.
- Warehouse address.
- Pickup instructions.

**Vehicle and Assignment Information**
- Assigned vehicle registration number.
- Vehicle type.
- Assigned driver.
- Load reference.
- Assigned route.

**Delivery Information**
- Destination.
- Delivery stops.
- Expected delivery time.
- Current delivery progress.

## 3.3 Driver Status Updates

Implement valid delivery status transitions:

ASSIGNED → IN_TRANSIT → OUT_FOR_DELIVERY → DELIVERED.

Additional supported statuses:

- DELIVERY_FAILED
- DELIVERY_EXCEPTION
- RETURNED

Driver must be able to:

- Accept assigned delivery if acceptance is part of the existing workflow.
- Start the delivery.
- Update shipment status.
- Report delivery failure with a mandatory reason.
- Add delivery remarks.
- View the status update history.

Prevent invalid status transitions.

Each status update must include the authenticated driver, timestamp and shipment reference.

## 3.4 GPS Tracking

Integrate with the existing GPS functionality.

- Capture the driver's location when permission is granted.
- Send location updates to the backend.
- Associate GPS information with the active assignment.
- Allow Dispatcher to monitor driver location.
- Stop or appropriately limit tracking when delivery is completed.

Do not fabricate GPS coordinates.

## 3.5 Proof of Delivery

Modify or reuse the existing Proof of Delivery page.

Allow drivers to submit:

- Delivery confirmation.
- Recipient name.
- Recipient contact.
- OTP verification if supported.
- Recipient signature if supported.
- Delivery photograph if supported.
- Delivery timestamp.
- Additional remarks.

After successful validation, mark the delivery as DELIVERED and synchronize the shipment, order and tracking statuses.

---

# 4. ROLE-BASED ACCESS CONTROL

Implement role-based permissions throughout the frontend and backend.

Do not rely only on hiding navigation links or buttons.

Enforce authorization through Spring Security and protected API endpoints.

## ADMIN PERMISSIONS

Admin can:

- Manage customers and users.
- Manage products.
- Manage warehouses.
- Manage inventory.
- View and manage all orders.
- Approve and reject orders.
- Create shipments.
- Modify shipments before dispatch.
- Send shipments to Dispatcher.
- View all shipment and delivery progress.
- Access analytics and operational reports.

## DISPATCHER PERMISSIONS

Dispatcher can:

- View shipments received from Admin.
- Acknowledge received shipments.
- Manage operational loads.
- Allocate vehicles.
- Assign available drivers.
- Manage routes.
- Monitor deliveries.
- View operational shipment details.
- Handle delivery exceptions.

Dispatcher cannot:

- Create shipments.
- Approve or reject orders.
- Create or modify customer orders.
- Modify original product information.
- Manage warehouse inventory.
- Access unauthorized shipment records.

## DRIVER PERMISSIONS

Driver can:

- View assigned shipments.
- View associated products and customer details.
- View assigned vehicle and route.
- Update permitted shipment statuses.
- Share GPS location.
- Report delivery exceptions.
- Submit proof of delivery.
- View delivery history.

Driver cannot:

- Create shipments.
- Assign drivers.
- Allocate vehicles.
- Modify original order information.
- Access another driver's assignments.

## CUSTOMER PERMISSIONS

If customer functionality already exists:

- Place orders.
- View personal order history.
- Track personal shipments.
- View delivery progress.
- Access only their own order and shipment information.

---

# 5. DATA MODEL AND RELATIONSHIPS

Inspect the existing backend data model and extend it only where necessary.

Maintain the following logical relationships:

Customer
→ Order
→ Order Items
→ Products
→ Warehouse Inventory.

Order
→ Shipment
→ Shipment Items.

Shipment
→ Dispatcher Handover
→ Load
→ Vehicle
→ Driver Assignment
→ Route
→ Delivery.

Shipment
→ Tracking History
→ Delivery
→ Proof of Delivery.

Suggested entities, depending on existing architecture:

- Customer
- Order
- OrderItem
- Product
- Warehouse
- WarehouseInventory
- Shipment
- ShipmentItem
- ShipmentDispatch
- Load
- LoadShipment
- Vehicle
- DriverAssignment
- Route
- Delivery
- ProofOfDelivery
- ShipmentTrackingHistory
- AuditLog

Use existing entities wherever possible.

Maintain proper foreign keys, relationships, validations and transaction boundaries.

Prevent:

- Duplicate shipment creation from the same order unless explicitly supported.
- Negative inventory.
- Allocation beyond available warehouse stock.
- Vehicle overloading.
- Duplicate active driver assignments.
- Unauthorized shipment access.
- Invalid shipment status transitions.
- Duplicate shipment handover.

Use transactional service methods to ensure data consistency.

---

# 6. COMPLETE END-TO-END BUSINESS WORKFLOW

Implement this exact operational sequence:

1. Customer places an order.
2. Admin receives the order.
3. Admin reviews customer and product information.
4. Admin verifies warehouse stock.
5. Admin approves or rejects the order.
6. Admin selects the fulfillment warehouse.
7. Admin creates the shipment from the approved order.
8. System generates a unique shipment tracking ID.
9. Admin validates shipment details.
10. Admin clicks Send to Dispatcher.
11. Dispatcher receives the shipment.
12. Dispatcher acknowledges the shipment.
13. Dispatcher creates or selects an appropriate load.
14. Dispatcher groups compatible shipments if required.
15. System calculates total load weight and volume.
16. Dispatcher selects a suitable available vehicle.
17. Dispatcher assigns an available driver.
18. Dispatcher optimizes and confirms the route.
19. System saves all shipment, load, vehicle, driver and route associations.
20. Assigned driver receives a notification.
21. Shipment automatically appears in the driver's My Shipments and Update Status pages.
22. Driver views complete shipment information.
23. Driver begins the delivery and updates shipment status.
24. Dispatcher monitors live progress.
25. Admin can monitor the complete shipment lifecycle.
26. Driver completes the delivery.
27. Driver submits proof of delivery.
28. Backend validates the proof and updates the shipment to DELIVERED.
29. Order and customer tracking statuses are synchronized.
30. Delivery history and audit records are maintained.

All stages must communicate through actual backend APIs and persistent data.

---

# 7. FRONTEND PAGE AND NAVIGATION STRUCTURE

Modify existing role-specific navigation and pages.

## ADMIN SIDEBAR

- Dashboard
- Order Management
- Product Management
- Warehouse Management
- Shipment Management
- Shipment Details
- User Management
- Customer Management
- Fleet Overview
- Analytics
- Audit Logs

Admin shipment management must include shipment creation and Send to Dispatcher actions.

## DISPATCHER SIDEBAR

- Dashboard
- Received Shipments
- Shipment Details
- Load Management
- Vehicle Allocation
- Driver Assignment
- Route Optimization
- Live Tracking
- Delivery Monitoring

Remove all shipment creation buttons and shipment creation routes from the Dispatcher interface.

## DRIVER SIDEBAR

- Dashboard
- My Shipments
- My Route
- Route Navigation
- Update Status
- Proof of Delivery
- Delivery History
- My Profile

Ensure the existing Update Status page receives actual assigned shipment details.

## UI REQUIREMENTS

- Preserve the existing FleetOps visual design and Liquid Glass styling where already implemented.
- Maintain the existing dark and light themes.
- Preserve existing layout dimensions, navigation behavior and responsive design.
- Reuse existing tables, cards, modals, forms and status badges.
- Maintain consistent loading, empty, success and error states.
- Do not redesign unrelated dashboard charts.
- Do not replace working functionality with static mockups.

---

# 8. BACKEND API AND INTEGRATION REQUIREMENTS

Inspect existing REST controllers, service classes, repositories, DTOs, entities and Spring Security configuration.

Extend existing endpoints where appropriate.

Implement the following API capabilities:

### Order APIs
- Retrieve orders.
- Retrieve order details.
- Approve orders.
- Reject orders.
- Retrieve order history.

### Product APIs
- Create products.
- Retrieve products.
- Update products.
- Delete or deactivate products.

### Warehouse APIs
- Create and update warehouses.
- Retrieve warehouse details.
- Retrieve inventory.
- Update inventory.
- Check product availability.

### Shipment APIs
- Create shipments — ADMIN ONLY.
- Retrieve shipments.
- Retrieve shipment details.
- Update pre-dispatch shipment information — ADMIN ONLY.
- Send shipments to Dispatcher — ADMIN ONLY.
- Retrieve shipments received by Dispatcher.
- Acknowledge received shipments.

### Load and Vehicle APIs
- Create and update loads.
- Associate shipments with loads.
- Calculate load utilization.
- Retrieve available vehicles.
- Validate vehicle capacity.
- Allocate vehicles.

### Driver Assignment APIs
- Retrieve available drivers.
- Assign drivers.
- Retrieve authenticated driver's assigned shipments.
- Retrieve assignment details.

### Delivery APIs
- Update shipment status.
- Report delivery exceptions.
- Submit proof of delivery.
- Update GPS location.
- Retrieve delivery history.

### Security Requirements

- Apply appropriate Spring Security role restrictions.
- Use authenticated user identity to filter driver assignments.
- Restrict dispatcher shipment access to authorized received shipments.
- Restrict customer access to personal orders and shipments.
- Validate all incoming DTOs.
- Return appropriate HTTP status codes.
- Handle unauthorized and forbidden operations consistently.

Do not rely on frontend role checks as a security mechanism.

---

# 9. TESTING AND ACCEPTANCE CRITERIA

Test the entire application using the existing project data and actual API integration.

### Admin Tests
1. Admin can view and manage customer orders.
2. Admin can approve and reject orders.
3. Admin can manage products.
4. Admin can manage warehouses and inventory.
5. Admin can create shipments from approved orders.
6. Admin can send shipments to Dispatcher.
7. Admin can monitor all shipment progress.

### Dispatcher Tests
8. Dispatcher can view shipments sent by Admin.
9. Dispatcher can acknowledge received shipments.
10. Dispatcher cannot create shipments.
11. Dispatcher cannot call Admin-only shipment creation endpoints.
12. Dispatcher can create and manage loads.
13. Dispatcher can allocate suitable vehicles.
14. Dispatcher can assign available drivers.
15. Dispatcher can monitor delivery progress.

### Driver Tests
16. Driver receives assigned shipment details automatically.
17. Shipment appears in My Shipments.
18. Shipment appears in Update Status.
19. Driver sees only their authorized assignments.
20. Driver can update valid delivery statuses.
21. Driver can submit delivery proof.
22. Driver can report delivery failures.
23. GPS updates are associated with the correct assignment.

### Integration Tests
24. Admin shipment dispatch appears in the Dispatcher queue.
25. Dispatcher driver assignment appears in the Driver account.
26. Driver status updates reflect in Dispatcher and Admin dashboards.
27. Proof of delivery updates shipment and order completion.
28. Inventory remains consistent throughout the workflow.
29. Vehicle capacity constraints are enforced.
30. Unauthorized API operations are rejected.
31. No existing unrelated functionality is broken.

---

# 10. DEVELOPMENT EXECUTION STRATEGY

Follow this implementation sequence:

PHASE 1 — PROJECT INSPECTION
- Inspect frontend and backend architecture.
- Identify existing role-based pages and endpoints.
- Identify reusable components and existing data relationships.
- Identify missing functionality.

PHASE 2 — BACKEND AND SECURITY
- Implement Admin-only shipment creation.
- Implement order approval and inventory validation.
- Implement Admin-to-Dispatcher shipment handover.
- Implement Dispatcher load, vehicle and driver allocation.
- Implement authenticated driver shipment retrieval.
- Implement delivery status and proof-of-delivery APIs.
- Apply backend authorization.

PHASE 3 — ADMIN FRONTEND
- Update order management.
- Update product and warehouse management.
- Update shipment creation.
- Implement Send to Dispatcher.

PHASE 4 — DISPATCHER FRONTEND
- Implement Received Shipments.
- Update load management.
- Update vehicle allocation.
- Update driver assignment.
- Integrate route optimization and delivery monitoring.

PHASE 5 — DRIVER FRONTEND
- Update My Shipments.
- Modify existing Update Status page.
- Integrate assigned shipment details.
- Integrate status updates, GPS and proof of delivery.

PHASE 6 — END-TO-END TESTING
- Test each role independently.
- Test the complete Admin-to-Dispatcher-to-Driver workflow.
- Verify data persistence.
- Verify security restrictions.
- Fix integration and regression issues.

Do not stop after implementing the UI. Verify that every action communicates with the backend and updates the correct records.

---

# FINAL ACCEPTANCE REQUIREMENT

The final FleetOps application must operate as one integrated logistics management platform with strict role separation:

**ADMIN:** Owns customer orders, products, warehouses, inventory and exclusive shipment creation and dispatch.

**DISPATCHER:** Receives Admin-created shipments and manages load planning, vehicle allocation, driver assignment, routes and delivery monitoring.

**DRIVER:** Receives assigned shipment details automatically and manages delivery execution, status updates, GPS tracking and proof of delivery.

The most important end-to-end validation is:

Admin creates an approved-order shipment → Admin sends it to Dispatcher → Dispatcher receives it → Dispatcher plans the load and assigns a vehicle and driver → Driver automatically receives complete shipment information in Update Status → Driver updates delivery progress → Dispatcher and Admin see synchronized updates → Driver submits proof of delivery → Shipment and order are marked completed.

**Deliver a fully functional, secure and integrated implementation while preserving all existing working FleetOps features.**