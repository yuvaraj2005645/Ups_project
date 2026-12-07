export const OPERATIONAL_SEQUENCE_STAGES = [
  {
    id: "shipments",
    step: 1,
    title: "Shipments",
    shortDesc: "Create or select pending consignments with pickup, destination, weight, and volume.",
    path: "/shipments",
    ctaLabel: "Open Shipments"
  },
  {
    id: "routes",
    step: 2,
    title: "Routes",
    shortDesc: "Plan origin hub, stop sequence, and estimated transit corridor.",
    path: "/routes",
    ctaLabel: "Plan Routes"
  },
  {
    id: "vehicle-allocation",
    step: 3,
    title: "Vehicle Allocation",
    shortDesc: "Match payload weight and volume against available fleet vehicle capacity.",
    path: "/fleet/allocation",
    ctaLabel: "Allocate Vehicles"
  },
  {
    id: "driver-assignment",
    step: 4,
    title: "Driver Assignment",
    shortDesc: "Assign an available, verified driver with a valid licence to the route.",
    path: "/assign-shipments",
    ctaLabel: "Assign Wizard"
  },
  {
    id: "delivery-tracking",
    step: 5,
    title: "Delivery Tracking",
    shortDesc: "Monitor live route execution, stop arrivals, and transit exceptions.",
    path: "/deliveries",
    ctaLabel: "Track Deliveries"
  },
  {
    id: "proof-of-delivery",
    step: 6,
    title: "Proof of Delivery",
    shortDesc: "Verify driver POD photos, signatures, customer feedback, and completion status.",
    path: "/deliveries",
    ctaLabel: "View Completed POD"
  }
];

export const ADMIN_GUIDE_CATEGORIES = [
  {
    id: "admin-overview",
    title: "Dashboard & Workflow",
    description: "Understand enterprise metrics, operational queues, and the end-to-end dispatch pipeline.",
    topics: [
      {
        id: "admin-dashboard",
        title: "Understanding the Admin Dashboard",
        summary: "Monitor live fleet utilization, active routes, pending approvals, and real-time operational KPIs.",
        keywords: ["dashboard", "kpi", "metrics", "charts", "overview", "alerts", "workflow"],
        illustration: "workflow",
        steps: [
          {
            title: "Filter by operational date range",
            description: "Use Today, Last 7 Days, Last 30 Days, or a Custom range at the top-right to scope shipment, delivery, and efficiency analytics."
          },
          {
            title: "Inspect top KPIs & action queue",
            description: "Review active shipments, fleet utilization, available drivers, and Pending Actions cards that highlight unassigned shipments or pending approvals."
          },
          {
            title: "Use How FleetOps Works & Guided Assignment",
            description: "Follow the 6-stage operational flow directly from the dashboard or click Assign Shipments to launch the guided dispatch wizard."
          }
        ],
        tip: "Click any analytics chart card on the Admin Dashboard to open an expanded drill-down view with CSV export.",
        actionLink: { label: "Go to Dashboard", to: "/dashboard" }
      }
    ]
  },
  {
    id: "admin-shipments-partners",
    title: "Shipments, Customers & Warehouses",
    description: "Register hubs, onboard customers, and prepare freight consignments.",
    topics: [
      {
        id: "admin-shipments",
        title: "Creating and Managing Shipments",
        summary: "Create consignments with accurate weight (kg), volume (m³), pickup origin, and delivery destination.",
        keywords: ["shipment", "create", "weight", "volume", "priority", "pending", "consignment"],
        illustration: "assignment",
        steps: [
          {
            title: "Navigate to Shipments -> Create Shipment",
            description: "Select a customer (auto-fills delivery address) or enter pickup/delivery coordinates manually."
          },
          {
            title: "Enter accurate cargo weight and volume",
            description: "Weight (kg) and volume (m³) power vehicle capacity matching and overload prevention across routes."
          },
          {
            title: "Set priority and expected delivery date",
            description: "Newly created shipments enter PENDING status and are ready for the Shipment Assignment Wizard or Route planner."
          }
        ],
        tip: "Use the Guided Shipment Assignment Wizard to bundle multiple PENDING shipments into a single vehicle and route.",
        actionLink: { label: "Manage Shipments", to: "/shipments" }
      },
      {
        id: "admin-customers-warehouses",
        title: "Managing Customers and Warehouses",
        summary: "Maintain origin hubs with coordinates and customer delivery profiles for faster dispatch entry.",
        keywords: ["customers", "warehouses", "hub", "origin", "storage", "capacity"],
        steps: [
          {
            title: "Add dispatch warehouses first",
            description: "Open Warehouses to configure hub addresses, latitude/longitude, and storage capacity before creating routes."
          },
          {
            title: "Maintain customer directory",
            description: "Open Customers to store recurring consignee addresses, contact phones, and shipment history."
          }
        ],
        actionLink: { label: "Open Warehouses", to: "/warehouses" }
      }
    ]
  },
  {
    id: "admin-fleet-drivers",
    title: "Fleet & Driver Verification",
    description: "Manage vehicles, payload capacities, driver onboarding, and licence approvals.",
    topics: [
      {
        id: "admin-vehicles-capacity",
        title: "Managing Vehicles and Vehicle Capacity",
        summary: "Configure fleet weight/volume limits and monitor real-time payload utilization.",
        keywords: ["vehicle", "fleet", "capacity", "weight", "volume", "maintenance", "allocation"],
        illustration: "capacity",
        steps: [
          {
            title: "Register vehicles with payload limits",
            description: "In Fleet Management, enter exact Max Weight (kg) and Max Volume (m³) for each truck or van."
          },
          {
            title: "Track availability and maintenance status",
            description: "Vehicles marked UNDER_MAINTENANCE or INACTIVE or assigned to active routes are automatically locked against double-booking."
          },
          {
            title: "Check remaining load with Vehicle Allocation",
            description: "Use Vehicle Allocation or the Shipment Assignment Wizard to preview weight and volume utilization percentages before confirming."
          }
        ],
        actionLink: { label: "Open Fleet Management", to: "/fleet" }
      },
      {
        id: "admin-driver-verification",
        title: "Managing Drivers and Driver Verification",
        summary: "Review Stage 2 driving licence uploads, approve qualified drivers, or reject invalid documents.",
        keywords: ["driver", "verify", "license", "approval", "document", "rejected", "pending"],
        illustration: "verification",
        steps: [
          {
            title: "Receive verification notifications",
            description: "When a driver completes /driver/complete-profile, FleetOps alerts Administrators with a direct Review Driver Profile link."
          },
          {
            title: "Inspect licence document and expiry date",
            description: "Open the Driver Details page to preview or download the PDF/image driving licence scan and confirm future expiry."
          },
          {
            title: "Approve or reject with remarks",
            description: "Click Approve & Verify to unlock dispatch eligibility (AVAILABLE), or Reject with a clear reason so the driver can correct and resubmit."
          }
        ],
        tip: "Only VERIFIED drivers with an unexpired licence and active user account can be assigned to routes.",
        actionLink: { label: "Open Drivers", to: "/drivers" }
      }
    ]
  },
  {
    id: "admin-routes-dispatch",
    title: "Routes & Shipment Assignment",
    description: "Use the guided wizard or route planner to connect shipments, vehicles, and drivers.",
    topics: [
      {
        id: "admin-assignment-wizard",
        title: "Guided Shipment Assignment Wizard",
        summary: "Complete Shipments -> Route -> Vehicle -> Driver -> Confirm in a single guided workflow.",
        keywords: ["assign", "wizard", "dispatch", "route", "vehicle", "driver", "confirm"],
        illustration: "workflow",
        steps: [
          {
            title: "Step 1 – Select unassigned shipments",
            description: "Pick one or more PENDING/SCHEDULED shipments and inspect total payload weight and volume automatically."
          },
          {
            title: "Step 2 – Create or select a route",
            description: "Choose an existing PLANNED/ACTIVE route or create a new route with origin warehouse, stop sequence, distance, and live map preview."
          },
          {
            title: "Step 3 – Select an eligible vehicle",
            description: "Only vehicles with sufficient weight and volume capacity can be selected; overloaded or busy vehicles show exact exclusion reasons."
          },
          {
            title: "Step 4 – Assign a verified driver",
            description: "Select a VERIFIED, available driver with no active conflicting route."
          },
          {
            title: "Step 5 – Review and confirm dispatch",
            description: "Confirm to persist relationships atomically, notify the assigned driver, and publish stops immediately to the Driver Portal."
          }
        ],
        actionLink: { label: "Launch Assignment Wizard", to: "/assign-shipments" }
      },
      {
        id: "admin-routes-create",
        title: "Creating Routes and Dispatch Operations",
        summary: "Build multi-stop corridors, optimize stop sequences, and manage ACTIVE / COMPLETED transitions.",
        keywords: ["route", "stops", "optimize", "map", "dispatch"],
        steps: [
          {
            title: "Create or optimize a corridor",
            description: "Open Route Management -> Plan Route or Optimize Route to order waypoints geographically and save estimated distance and travel time."
          },
          {
            title: "Monitor active dispatch status",
            description: "Drivers run pre-trip inspections before starting a route (ACTIVE) and mark arrival/completion at each stop."
          }
        ],
        actionLink: { label: "Open Route Management", to: "/routes" }
      }
    ]
  },
  {
    id: "admin-deliveries-system",
    title: "Deliveries, Users, Audit & Settings",
    description: "Track completions, manage staff accounts, inspect audit trails, and configure alerts.",
    topics: [
      {
        id: "admin-deliveries-tracking",
        title: "Tracking Deliveries & Proof of Delivery",
        summary: "Inspect shipment history, live stop progress, POD photos/signatures, and customer ratings.",
        keywords: ["delivery", "pod", "proof", "tracking", "failed", "delayed", "exception"],
        steps: [
          {
            title: "Monitor active deliveries",
            description: "Open Deliveries to filter SCHEDULED, IN_TRANSIT, OUT_FOR_DELIVERY, DELIVERED, or FAILED records."
          },
          {
            title: "Inspect POD & exception details",
            description: "Click any delivery to inspect receiver signature, uploaded proof photo, GPS coordinates, or failure remarks."
          }
        ],
        actionLink: { label: "Track Deliveries", to: "/deliveries" }
      },
      {
        id: "admin-users-audit-settings",
        title: "Users, Permissions, Audit Logs & Settings",
        summary: "Approve staff registrations, invite Administrators (Super Admin), review immutable audit logs, and adjust platform settings.",
        keywords: ["users", "permissions", "roles", "super admin", "invite", "audit", "logs", "settings", "notifications", "reports"],
        steps: [
          {
            title: "Review pending registrations & invite admins",
            description: "In User Management, approve/reject Dispatcher and Driver registrations. Super Admins can also send single-use Administrator email invitations."
          },
          {
            title: "Inspect Activity & Audit logs",
            description: "Audit Logs track user actions, role changes, driver verifications, and route dispatches chronologically with exportable filtering."
          },
          {
            title: "Configure system notifications & policies",
            description: "Use Notifications and Settings (plus My Profile security preferences) to tune alert rules and operational defaults."
          }
        ],
        actionLink: { label: "Open User Management", to: "/users" }
      }
    ]
  }
];

export const DISPATCHER_GUIDE_CATEGORIES = [
  {
    id: "dispatcher-overview",
    title: "Dispatcher Workspace",
    description: "Navigate daily dispatch queues, workload indicators, and shipment priorities.",
    topics: [
      {
        id: "dispatcher-dashboard",
        title: "Understanding the Dispatcher Dashboard",
        summary: "Monitor your daily workload, delayed shipments, available vehicles, and verified drivers ready for dispatch.",
        keywords: ["dashboard", "dispatcher", "workload", "kpi", "queue", "workflow"],
        illustration: "workflow",
        steps: [
          {
            title: "Check urgent queues first",
            description: "Review the Dispatcher Workload card and Pending Actions list to spot unassigned or delayed shipments immediately."
          },
          {
            title: "Monitor fleet and driver readiness",
            description: "Check Ready Drivers and Available Vehicles counts before launching a new route assignment."
          },
          {
            title: "Follow the 6-stage operational flow",
            description: "Use How FleetOps Works or click Assign Shipments to execute Shipments -> Routes -> Vehicle -> Driver dispatch."
          }
        ],
        actionLink: { label: "Go to Dashboard", to: "/dashboard" }
      }
    ]
  },
  {
    id: "dispatcher-shipments-routes",
    title: "Shipments, Routes & Stops",
    description: "Inspect consignments, plan multi-stop routes, and sequence stops accurately.",
    topics: [
      {
        id: "dispatcher-shipments",
        title: "Viewing, Creating and Updating Shipments",
        summary: "Browse pending consignments, create new orders, and verify weight/volume before dispatch.",
        keywords: ["shipment", "view", "create", "update", "pending", "priority", "address"],
        steps: [
          {
            title: "Filter unassigned shipments",
            description: "Open Shipments and filter by PENDING status or URGENT/HIGH priority to identify loads awaiting dispatch."
          },
          {
            title: "Create or update consignment details",
            description: "Use Create Shipment to add customer pickup/delivery addresses, weight (kg), and volume (m³) when new freight requests arrive."
          }
        ],
        actionLink: { label: "Open Shipments", to: "/shipments" }
      },
      {
        id: "dispatcher-routes-stops",
        title: "Creating Delivery Routes and Selecting Stops",
        summary: "Set hub origins, order delivery stops, and review distance & ETA on the route map.",
        keywords: ["route", "stops", "waypoints", "sequence", "map", "distance", "optimize"],
        illustration: "assignment",
        steps: [
          {
            title: "Select origin warehouse and destination",
            description: "In Route Management or Step 2 of the Assignment Wizard, pick the origin warehouse so coordinates and address pre-fill automatically."
          },
          {
            title: "Arrange delivery stops in order",
            description: "Add stops linked to selected shipments, reorder stops sequentially, and inspect the interactive map polyline and distance estimate."
          }
        ],
        actionLink: { label: "Plan a Route", to: "/routes" }
      }
    ]
  },
  {
    id: "dispatcher-allocation-drivers",
    title: "Capacity, Vehicles & Drivers",
    description: "Verify truck capacity limits, prevent overloads, and assign verified drivers cleanly.",
    topics: [
      {
        id: "dispatcher-capacity-vehicles",
        title: "Checking Vehicle Capacity & Selecting Available Vehicles",
        summary: "Ensure total shipment weight (kg) and volume (m³) fit comfortably within remaining vehicle limits.",
        keywords: ["vehicle", "capacity", "weight", "volume", "utilization", "overload", "available"],
        illustration: "capacity",
        steps: [
          {
            title: "Inspect current and remaining payload",
            description: "Compare shipment total weight/volume against each vehicle's Remaining Capacity bars before confirming."
          },
          {
            title: "Avoid blocked or over-capacity units",
            description: "Vehicles under maintenance, already assigned to another active route, or exceeding weight/volume thresholds are automatically disabled."
          }
        ],
        actionLink: { label: "Open Vehicle Allocation", to: "/fleet/allocation" }
      },
      {
        id: "dispatcher-verified-drivers",
        title: "Assigning Verified Drivers & Confirming Allocation",
        summary: "Match eligible, licence-verified drivers to vehicles and confirm shipment allocations.",
        keywords: ["driver", "verified", "assign", "wizard", "confirm", "conflict"],
        illustration: "verification",
        steps: [
          {
            title: "Select only VERIFIED & AVAILABLE drivers",
            description: "Drivers with PENDING_VERIFICATION, REJECTED, expired licences, or active conflicting routes cannot be assigned."
          },
          {
            title: "Review and confirm in the Assignment Wizard",
            description: "Inspect total weight, volume, utilization, stops, vehicle, and driver in Step 5 before clicking Confirm Assignment to notify the driver immediately."
          }
        ],
        actionLink: { label: "Launch Assignment Wizard", to: "/assign-shipments" }
      }
    ]
  },
  {
    id: "dispatcher-monitoring",
    title: "Monitoring & Exceptions",
    description: "Track live delivery milestones and resolve delayed or failed attempts quickly.",
    topics: [
      {
        id: "dispatcher-monitoring-exceptions",
        title: "Monitoring Progress & Handling Delayed/Failed Deliveries",
        summary: "Follow stop arrivals, inspect Proof of Delivery, and recover delayed or failed shipments.",
        keywords: ["deliveries", "progress", "delayed", "failed", "exception", "tracking", "pod"],
        steps: [
          {
            title: "Track deliveries and route milestones",
            description: "Monitor Deliveries and Route Details to confirm pre-trip inspection completion, stop arrivals, and final POD completion."
          },
          {
            title: "Recover delayed or failed consignments",
            description: "Filter Deliveries/Shipments by DELAYED or FAILED to inspect driver failure remarks, reassign another verified driver/vehicle, or trigger Recovery Copilot."
          }
        ],
        actionLink: { label: "Open Deliveries", to: "/deliveries" }
      }
    ]
  }
];

export const getGuideCategoriesForRole = (role) => {
  const normalized = typeof role === "string" ? role.trim().toUpperCase().replace(/^ROLE_/, "") : "";
  if (normalized === "ADMIN" || normalized === "SUPER_ADMIN") {
    return ADMIN_GUIDE_CATEGORIES;
  }
  return DISPATCHER_GUIDE_CATEGORIES;
};
