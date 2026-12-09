import { useState, useEffect, useCallback, useContext } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import {
  Plus,
  Edit,
  Trash2,
  Key,
  UserCheck,
  UserX,
  Eye,
  CheckCircle2,
  XCircle,
  Clock,
  Mail,
  Shield,
  Send,
  RefreshCw,
  Ban,
  UserPlus,
  Phone
} from "lucide-react";
import { userService } from "../../services/userService";
import { AuthContext } from "../../contexts/AuthContext";
import { DataTable } from "../../components/DataTable";
import { SearchBar } from "../../components/SearchBar";
import { FilterDropdown } from "../../components/FilterDropdown";
import { Modal } from "../../components/Modal";
import { ConfirmModal } from "../../components/ConfirmModal";
import { StatusBadge } from "../../components/StatusBadge";
import { useToast } from "../../components/Toast";
import { formatDate, formatDateTime } from "../../utils/formatters";

const QUICK_FILTER_TABS = [
  { key: "ALL", label: "All" },
  { key: "PENDING", label: "Pending" },
  { key: "APPROVED", label: "Approved" },
  { key: "REJECTED", label: "Rejected" },
  { key: "ADMINS", label: "Administrators" },
  { key: "DRIVER", label: "Driver" },
  { key: "DISPATCHER", label: "Dispatcher" }
];

const INVITATION_TABS = [
  { key: "ALL", label: "All" },
  { key: "PENDING", label: "Pending" },
  { key: "ACCEPTED", label: "Accepted" },
  { key: "EXPIRED", label: "Expired" },
  { key: "REVOKED", label: "Revoked" },
  { key: "REJECTED", label: "Rejected" }
];

const ROLE_BADGE_STYLES = {
  SUPER_ADMIN: "bg-indigo-50 text-indigo-700 border-indigo-200",
  ADMIN: "bg-purple-50 text-purple-700 border-purple-200",
  DISPATCHER: "bg-blue-50 text-blue-700 border-blue-200",
  DRIVER: "bg-emerald-50 text-emerald-700 border-emerald-200"
};

export const UserManagementPage = () => {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const initialTab = searchParams.get("tab") || "ALL";
  const initialReviewId = searchParams.get("review") || "";

  const authContext = useContext(AuthContext);
  const currentUser = authContext?.user || null;
  const isSuperAdmin = currentUser?.role === "SUPER_ADMIN";

  const { success, error } = useToast();
  const [users, setUsers] = useState([]);
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState("");
  const [activeQuickTab, setActiveQuickTab] = useState(initialTab);
  const [roleFilter, setRoleFilter] = useState("");
  const [statusFilter, setStatusFilter] = useState("");

  // Administrator Invitations state (SUPER_ADMIN only)
  const [invitations, setInvitations] = useState([]);
  const [invitationsLoading, setInvitationsLoading] = useState(false);
  const [invitationTab, setInvitationTab] = useState("ALL");
  const [isInviteModalOpen, setIsInviteModalOpen] = useState(false);
  const [inviteFullName, setInviteFullName] = useState("");
  const [inviteEmail, setInviteEmail] = useState("");
  const [invitePhone, setInvitePhone] = useState("");
  const [inviteRole, setInviteRole] = useState("ADMIN");
  const [isInviting, setIsInviting] = useState(false);
  const [resendingInvitationId, setResendingInvitationId] = useState(null);
  const [revokeTargetInvitation, setRevokeTargetInvitation] = useState(null);
  const [isRevokingInvitation, setIsRevokingInvitation] = useState(false);

  // Create / Edit modal state
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [isEditing, setIsEditing] = useState(false);
  const [editUserId, setEditUserId] = useState(null);
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [role, setRole] = useState("DISPATCHER");
  const [editOriginalRole, setEditOriginalRole] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);

  // View details modal state
  const [detailsModalData, setDetailsModalData] = useState(null);
  const [loadingDetails, setLoadingDetails] = useState(false);

  // Approve / Reject modal states
  const [approveTargetUser, setApproveTargetUser] = useState(null);
  const [isApproving, setIsApproving] = useState(false);
  const [rejectTargetUser, setRejectTargetUser] = useState(null);
  const [rejectionReason, setRejectionReason] = useState("");
  const [isRejecting, setIsRejecting] = useState(false);

  // Status toggle confirmation
  const [statusTargetUser, setStatusTargetUser] = useState(null);
  const [isTogglingStatus, setIsTogglingStatus] = useState(false);

  // Reset password modal state
  const [resetTargetUser, setResetTargetUser] = useState(null);
  const [newPassword, setNewPassword] = useState("");
  const [isResettingPassword, setIsResettingPassword] = useState(false);

  // Delete modal state
  const [deleteTargetId, setDeleteTargetId] = useState(null);
  const [isDeleting, setIsDeleting] = useState(false);

  const fetchUsers = useCallback(async () => {
    setLoading(true);
    try {
      const data = await userService.getAll({
        search: search || undefined
      });
      setUsers(Array.isArray(data) ? data : []);
    } catch (err) {
      console.error(err);
      error("Failed to load users", "Could not retrieve staff accounts.");
    } finally {
      setLoading(false);
    }
  }, [search, error]);

  const fetchInvitations = useCallback(async () => {
    if (!isSuperAdmin || typeof userService.getInvitations !== "function") {
      return;
    }
    setInvitationsLoading(true);
    try {
      const data = await userService.getInvitations();
      setInvitations(Array.isArray(data) ? data : []);
    } catch (err) {
      console.error(err);
      error("Failed to load invitations", err.response?.data?.message || "Could not retrieve administrator invitations.");
    } finally {
      setInvitationsLoading(false);
    }
  }, [isSuperAdmin, error]);

  useEffect(() => {
    fetchUsers();
  }, [fetchUsers]);

  useEffect(() => {
    fetchInvitations();
  }, [fetchInvitations]);

  const openDetailsModal = useCallback(async (u) => {
    setLoadingDetails(true);
    setDetailsModalData({ user: u, driver: null });
    try {
      const full = await userService.getDetails(u.id);
      setDetailsModalData(full);
    } catch {
      // keep summary user view
    } finally {
      setLoadingDetails(false);
    }
  }, []);

  useEffect(() => {
    if (initialReviewId && users.length > 0) {
      const match = users.find((u) => u.id === initialReviewId);
      if (match) {
        openDetailsModal(match);
      }
    }
  }, [initialReviewId, users, openDetailsModal]);

  const pendingUsers = users.filter((u) => (u.approvalStatus || "APPROVED") === "PENDING");

  const filteredUsers = users.filter((u) => {
    const approval = u.approvalStatus || "APPROVED";
    if (activeQuickTab === "PENDING" && approval !== "PENDING") return false;
    if (activeQuickTab === "APPROVED" && approval !== "APPROVED") return false;
    if (activeQuickTab === "REJECTED" && approval !== "REJECTED") return false;
    if (activeQuickTab === "ADMINS" && u.role !== "ADMIN" && u.role !== "SUPER_ADMIN") return false;
    if (activeQuickTab === "DRIVER" && u.role !== "DRIVER") return false;
    if (activeQuickTab === "DISPATCHER" && u.role !== "DISPATCHER") return false;
    if (roleFilter && u.role !== roleFilter) return false;
    if (statusFilter === "ACTIVE" && !u.active) return false;
    if (statusFilter === "INACTIVE" && u.active) return false;
    return true;
  });

  const filteredInvitations = invitations.filter((inv) =>
    invitationTab === "ALL" ? true : inv.status === invitationTab
  );

  const openInviteModal = () => {
    setInviteFullName("");
    setInviteEmail("");
    setInvitePhone("");
    setInviteRole("ADMIN");
    setIsInviteModalOpen(true);
  };

  const handleInviteSubmit = async (e) => {
    e.preventDefault();
    setIsInviting(true);
    try {
      const res = await userService.inviteAdmin({
        fullName: inviteFullName.trim(),
        email: inviteEmail.trim(),
        phone: invitePhone.trim() || null,
        role: inviteRole
      });
      const created = res?.data;
      if (created?.emailStatus === "SENT") {
        success("Invitation Sent", `Secure invitation email dispatched to ${created.email}.`);
      } else {
        success(
          "Invitation Created",
          res?.message || `Invitation created for ${inviteEmail.trim()} (Email status: ${created?.emailStatus || "UNAVAILABLE"}).`
        );
      }
      setIsInviteModalOpen(false);
      fetchInvitations();
    } catch (err) {
      error("Invitation Failed", err.response?.data?.message || "Could not send administrator invitation.");
    } finally {
      setIsInviting(false);
    }
  };

  const handleResendInvitation = async (inv) => {
    setResendingInvitationId(inv.id);
    try {
      const res = await userService.resendInvitation(inv.id);
      const updated = res?.data;
      if (updated?.emailStatus === "SENT") {
        success("Invitation Resent", `Fresh single-use invitation link dispatched to ${inv.email}.`);
      } else {
        success("Invitation Renewed", res?.message || `Invitation refreshed for ${inv.email}.`);
      }
      fetchInvitations();
    } catch (err) {
      error("Resend Failed", err.response?.data?.message || "Could not resend invitation.");
    } finally {
      setResendingInvitationId(null);
    }
  };

  const handleConfirmRevokeInvitation = async () => {
    if (!revokeTargetInvitation) return;
    setIsRevokingInvitation(true);
    try {
      await userService.revokeInvitation(revokeTargetInvitation.id);
      success("Invitation Revoked", `Invitation for ${revokeTargetInvitation.email} has been revoked.`);
      setRevokeTargetInvitation(null);
      fetchInvitations();
    } catch (err) {
      error("Revoke Failed", err.response?.data?.message || "Could not revoke invitation.");
    } finally {
      setIsRevokingInvitation(false);
    }
  };

  const handleConfirmApprove = async () => {
    if (!approveTargetUser) return;
    setIsApproving(true);
    try {
      const res = await userService.approve(approveTargetUser.id);
      success("Account Approved", res?.message || `${approveTargetUser.name}'s account has been approved.`);
      setApproveTargetUser(null);
      if (detailsModalData?.user?.id === approveTargetUser.id) {
        setDetailsModalData(null);
      }
      fetchUsers();
    } catch (err) {
      error("Approval Failed", err.response?.data?.message || "Could not approve user.");
    } finally {
      setIsApproving(false);
    }
  };

  const handleConfirmReject = async (e) => {
    e.preventDefault();
    if (!rejectTargetUser) return;
    if (!rejectionReason.trim()) {
      error("Reason Required", "Please provide a reason for rejecting this registration.");
      return;
    }
    setIsRejecting(true);
    try {
      const res = await userService.reject(rejectTargetUser.id, rejectionReason.trim());
      success("Registration Rejected", res?.message || `${rejectTargetUser.name}'s registration was rejected.`);
      setRejectTargetUser(null);
      setRejectionReason("");
      if (detailsModalData?.user?.id === rejectTargetUser.id) {
        setDetailsModalData(null);
      }
      fetchUsers();
    } catch (err) {
      error("Rejection Failed", err.response?.data?.message || "Could not reject registration.");
    } finally {
      setIsRejecting(false);
    }
  };

  const handleResendEmail = async (u) => {
    try {
      const res = await userService.resendEmail(u.id);
      if (res?.data?.sent) {
        success("Email Sent", res.message);
      } else {
        error("Email Unavailable", res?.message || "Email delivery is unavailable or failed.");
      }
    } catch (err) {
      error("Email Error", err.response?.data?.message || "Could not resend notification email.");
    }
  };

  const openCreateModal = () => {
    setIsEditing(false);
    setEditUserId(null);
    setName("");
    setEmail("");
    setPassword("");
    setRole("DISPATCHER");
    setEditOriginalRole("");
    setIsModalOpen(true);
  };

  const openEditModal = (u) => {
    setIsEditing(true);
    setEditUserId(u.id);
    setName(u.name);
    setEmail(u.email);
    setPassword("");
    setRole(u.role);
    setEditOriginalRole(u.role);
    setIsModalOpen(true);
  };

  const handleFormSubmit = async (e) => {
    e.preventDefault();
    setIsSubmitting(true);
    try {
      if (isEditing && editUserId) {
        await userService.update(editUserId, { name });
        if (role && role !== editOriginalRole) {
          await userService.updateRole(editUserId, role);
        }
        success("User Updated", `Account for ${name} updated.`);
      } else {
        await userService.create({
          name,
          email,
          password,
          role
        });
        success("User Created", `User account created for ${name}.`);
      }
      setIsModalOpen(false);
      fetchUsers();
    } catch (err) {
      error("Operation failed", err.response?.data?.message || "Could not save user.");
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleToggleStatus = async () => {
    if (!statusTargetUser) return;
    setIsTogglingStatus(true);
    try {
      const newStatus = !statusTargetUser.active;
      await userService.toggleStatus(statusTargetUser.id, newStatus);
      success(
        newStatus ? "Account Activated" : "Account Suspended",
        `${statusTargetUser.name}'s account status has been updated without deleting historical records.`
      );
      setStatusTargetUser(null);
      fetchUsers();
    } catch (err) {
      error("Status change failed", err.response?.data?.message || "Could not update user status");
    } finally {
      setIsTogglingStatus(false);
    }
  };

  const handleResetPassword = async (e) => {
    e.preventDefault();
    if (!resetTargetUser) return;
    if (newPassword.length < 8) {
      error("Password Too Short", "Password must be at least 8 characters long.");
      return;
    }
    setIsResettingPassword(true);
    try {
      await userService.resetPassword(resetTargetUser.id, newPassword);
      success("Access Reset", `Temporary password set for ${resetTargetUser.name}.`);
      setResetTargetUser(null);
      setNewPassword("");
    } catch (err) {
      error("Password reset failed", err.response?.data?.message || "Could not reset password.");
    } finally {
      setIsResettingPassword(false);
    }
  };

  const handleDelete = async () => {
    if (!deleteTargetId) return;
    setIsDeleting(true);
    try {
      await userService.delete(deleteTargetId);
      success("User Removed", "Account deleted from FleetOps.");
      setDeleteTargetId(null);
      fetchUsers();
    } catch (err) {
      error("Delete failed", err.response?.data?.message || "Could not delete user.");
    } finally {
      setIsDeleting(false);
    }
  };

  const columns = [
    {
      key: "name",
      header: "User / Identity",
      sortable: true,
      render: (row) => (
        <div className="flex items-center space-x-3">
          <div className="w-8 h-8 rounded-full bg-slate-100 text-slate-700 flex items-center justify-center font-bold text-xs shrink-0">
            {row.name.charAt(0)}
          </div>
          <div>
            <p className="font-semibold text-slate-900 text-xs">{row.name}</p>
            <p className="text-[11px] text-slate-400">{row.email}</p>
          </div>
        </div>
      )
    },
    {
      key: "role",
      header: "Access Role",
      sortable: true,
      render: (row) => (
        <span
          className={`text-[11px] font-bold px-2.5 py-0.5 rounded-full border ${
            ROLE_BADGE_STYLES[row.role] || "bg-slate-50 text-slate-700 border-slate-200"
          }`}
        >
          {row.role}
        </span>
      )
    },
    {
      key: "approvalStatus",
      header: "Approval Status",
      sortable: true,
      render: (row) => (
        <div className="flex flex-col gap-1">
          <StatusBadge status={row.approvalStatus || "APPROVED"} />
          <span className="text-[10px] text-slate-400">
            {row.active ? "Login Active" : "Login Disabled"}
          </span>
        </div>
      )
    },
    {
      key: "createdAt",
      header: "Registration Date",
      sortable: true,
      render: (row) => (
        <span className="text-xs text-slate-500">
          {formatDate(row.createdAt)}
        </span>
      )
    },
    {
      key: "actions",
      header: "Actions",
      render: (row) => {
        const isAdminTier = row.role === "ADMIN" || row.role === "SUPER_ADMIN";
        const isSelfRow = Boolean(currentUser?.id && row.id === currentUser.id);
        const canManageRow = !isAdminTier || isSuperAdmin;
        const canToggleOrDelete = canManageRow && !isSelfRow;
        const isPending = (row.approvalStatus || "APPROVED") === "PENDING";

        return (
          <div className="flex items-center space-x-1" onClick={(e) => e.stopPropagation()}>
            <button
              onClick={() => openDetailsModal(row)}
              className="p-1.5 text-slate-500 hover:text-blue-600 hover:bg-blue-50 rounded-lg transition-colors"
              title="View Details"
            >
              <Eye className="w-4 h-4" />
            </button>

            {isPending && (
              <>
                <button
                  onClick={() => setApproveTargetUser(row)}
                  className="px-2 py-1 text-[11px] font-bold bg-emerald-600 hover:bg-emerald-700 text-white rounded-lg transition-colors flex items-center gap-1"
                  title="Approve Registration"
                >
                  <CheckCircle2 className="w-3.5 h-3.5" />
                  Approve
                </button>
                <button
                  onClick={() => {
                    setRejectTargetUser(row);
                    setRejectionReason("");
                  }}
                  className="px-2 py-1 text-[11px] font-bold bg-rose-600 hover:bg-rose-700 text-white rounded-lg transition-colors flex items-center gap-1"
                  title="Reject Registration"
                >
                  <XCircle className="w-3.5 h-3.5" />
                  Reject
                </button>
              </>
            )}

            {!isAdminTier && (
              <button
                onClick={() => handleResendEmail(row)}
                className="p-1.5 text-slate-400 hover:text-blue-600 hover:bg-blue-50 rounded-lg transition-colors"
                title="Resend Notification Email"
              >
                <Mail className="w-4 h-4" />
              </button>
            )}

            {canManageRow && (
              <button
                onClick={() => openEditModal(row)}
                className="p-1.5 text-slate-400 hover:text-amber-600 hover:bg-amber-50 rounded-lg transition-colors"
                title="Edit Profile & Role"
              >
                <Edit className="w-4 h-4" />
              </button>
            )}

            {canToggleOrDelete && (
              <>
                <button
                  onClick={() => {
                    setResetTargetUser(row);
                    setNewPassword("");
                  }}
                  className="p-1.5 text-slate-400 hover:text-indigo-600 hover:bg-indigo-50 rounded-lg transition-colors"
                  title="Reset Password & Access"
                >
                  <Key className="w-4 h-4" />
                </button>

                <button
                  onClick={() => setStatusTargetUser(row)}
                  className={`p-1.5 rounded-lg transition-colors ${
                    row.active
                      ? "text-slate-400 hover:text-rose-600 hover:bg-rose-50"
                      : "text-slate-400 hover:text-emerald-600 hover:bg-emerald-50"
                  }`}
                  title={row.active ? "Deactivate / Suspend Account" : "Activate Account"}
                >
                  {row.active ? <UserX className="w-4 h-4" /> : <UserCheck className="w-4 h-4" />}
                </button>

                <button
                  onClick={() => setDeleteTargetId(row.id)}
                  className="p-1.5 text-slate-400 hover:text-rose-600 hover:bg-rose-50 rounded-lg transition-colors"
                  title="Delete Account"
                >
                  <Trash2 className="w-4 h-4" />
                </button>
              </>
            )}
          </div>
        );
      }
    }
  ];

  const isEditingAdminTier = isEditing && (editOriginalRole === "ADMIN" || editOriginalRole === "SUPER_ADMIN");
  const canEditRoleInModal = !isEditing || isSuperAdmin || !isEditingAdminTier;

  return (
    <div className="space-y-6 animate-fade-in">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h2 className="text-xl font-bold text-slate-900 tracking-tight">User Accounts & Approval Queue</h2>
          <p className="text-xs text-slate-500 mt-0.5">
            Review pending Dispatcher and Driver registrations, administer roles, and control portal login access.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2.5 self-start sm:self-auto">
          {isSuperAdmin && (
            <button
              type="button"
              onClick={openInviteModal}
              data-testid="invite-admin-button"
              className="inline-flex items-center px-4 py-2.5 min-h-[40px] bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-semibold rounded-xl shadow-md shadow-indigo-500/20 transition-all"
            >
              <UserPlus className="w-4 h-4 mr-1.5" />
              Invite Administrator
            </button>
          )}
          <button
            type="button"
            onClick={openCreateModal}
            className="inline-flex items-center px-4 py-2.5 min-h-[40px] bg-primary hover:bg-primary-dark text-white text-xs font-semibold rounded-xl shadow-md shadow-blue-500/20 transition-all"
          >
            <Plus className="w-4 h-4 mr-1.5" />
            Enroll New User
          </button>
        </div>
      </div>

      {/* Super Admin Invitations Section */}
      {isSuperAdmin && (
        <div className="bg-white rounded-2xl border border-indigo-200 shadow-sm p-4 sm:p-5 space-y-3" data-testid="admin-invitations-section">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <Shield className="w-4 h-4 text-indigo-600" />
              <h3 className="text-sm font-bold text-slate-900">Administrator Invitations</h3>
              <span className="px-2.5 py-0.5 rounded-full text-xs font-bold bg-indigo-50 text-indigo-700 border border-indigo-200">
                {invitations.filter((i) => i.status === "PENDING").length} Pending
              </span>
            </div>
            <div className="flex flex-wrap items-center gap-1.5">
              {INVITATION_TABS.map((tab) => (
                <button
                  key={tab.key}
                  type="button"
                  onClick={() => setInvitationTab(tab.key)}
                  className={`px-2.5 py-1 rounded-lg text-[11px] font-semibold transition-colors ${
                    invitationTab === tab.key
                      ? "bg-indigo-600 text-white"
                      : "bg-slate-100 text-slate-600 hover:bg-slate-200"
                  }`}
                >
                  {tab.label}
                </button>
              ))}
              <button
                type="button"
                onClick={fetchInvitations}
                className="p-1.5 rounded-lg bg-slate-100 hover:bg-slate-200 text-slate-600"
                title="Refresh Invitations"
              >
                <RefreshCw className={`w-3.5 h-3.5 ${invitationsLoading ? "animate-spin" : ""}`} />
              </button>
            </div>
          </div>

          {invitationsLoading && invitations.length === 0 ? (
            <p className="text-xs text-slate-400">Loading administrator invitations...</p>
          ) : filteredInvitations.length > 0 ? (
            <div className="overflow-x-auto rounded-xl border border-slate-200">
              <table className="w-full text-left text-xs">
                <thead className="bg-slate-50 text-slate-500 uppercase text-[10px]">
                  <tr>
                    <th className="px-4 py-2.5">Invitee</th>
                    <th className="px-4 py-2.5">Role</th>
                    <th className="px-4 py-2.5">Status</th>
                    <th className="px-4 py-2.5">Invited By</th>
                    <th className="px-4 py-2.5">Sent / Expires</th>
                    <th className="px-4 py-2.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {filteredInvitations.map((inv) => {
                    const canResendOrRevoke = inv.status === "PENDING" || inv.status === "EXPIRED";
                    return (
                      <tr key={inv.id} className="hover:bg-slate-50/70">
                        <td className="px-4 py-2.5">
                          <div className="font-semibold text-slate-900">{inv.fullName}</div>
                          <div className="text-[11px] text-slate-500">{inv.email}</div>
                        </td>
                        <td className="px-4 py-2.5">
                          <span
                            className={`text-[10px] font-bold px-2 py-0.5 rounded-full border ${
                              ROLE_BADGE_STYLES[inv.role] || "bg-slate-50 text-slate-700 border-slate-200"
                            }`}
                          >
                            {inv.role}
                          </span>
                        </td>
                        <td className="px-4 py-2.5">
                          <div className="flex flex-col gap-0.5">
                            <StatusBadge status={inv.status} />
                            {inv.emailStatus && (
                              <span className="text-[10px] text-slate-400">Email: {inv.emailStatus}</span>
                            )}
                          </div>
                        </td>
                        <td className="px-4 py-2.5 text-slate-600">
                          <div>{inv.invitedByName}</div>
                          <div className="text-[11px] text-slate-400">{inv.invitedByEmail}</div>
                        </td>
                        <td className="px-4 py-2.5 text-slate-500">
                          <div>Sent: {formatDateTime(inv.lastSentAt || inv.createdAt)}</div>
                          <div className="text-[11px] text-slate-400">Expires: {formatDateTime(inv.expiresAt)}</div>
                        </td>
                        <td className="px-4 py-2.5 text-right">
                          {canResendOrRevoke ? (
                            <div className="inline-flex items-center gap-1.5">
                              <button
                                type="button"
                                disabled={resendingInvitationId === inv.id}
                                onClick={() => handleResendInvitation(inv)}
                                className="px-2.5 py-1 rounded-lg bg-blue-50 hover:bg-blue-100 text-blue-700 font-semibold border border-blue-200 inline-flex items-center gap-1 disabled:opacity-50"
                              >
                                <Send className="w-3 h-3" />
                                {resendingInvitationId === inv.id ? "Sending..." : "Resend"}
                              </button>
                              <button
                                type="button"
                                onClick={() => setRevokeTargetInvitation(inv)}
                                className="px-2.5 py-1 rounded-lg bg-rose-50 hover:bg-rose-100 text-rose-700 font-semibold border border-rose-200 inline-flex items-center gap-1"
                              >
                                <Ban className="w-3 h-3" />
                                Revoke
                              </button>
                            </div>
                          ) : (
                            <span className="text-[11px] text-slate-400">
                              {inv.acceptedAt
                                ? `Accepted ${formatDate(inv.acceptedAt)}`
                                : inv.revokedAt
                                  ? `Revoked ${formatDate(inv.revokedAt)}`
                                  : inv.rejectedAt
                                    ? `Declined ${formatDate(inv.rejectedAt)}`
                                    : "—"}
                            </span>
                          )}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          ) : (
            <p className="text-xs text-slate-400 italic">No administrator invitations match the selected filter.</p>
          )}
        </div>
      )}

      {/* Pending User Approvals Section */}
      <div className="bg-white rounded-2xl border border-amber-200 shadow-sm p-4 sm:p-5 space-y-3" data-testid="pending-approvals-section">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <Clock className="w-4 h-4 text-amber-600" />
            <h3 className="text-sm font-bold text-slate-900">Pending User Approvals</h3>
            <span className="px-2.5 py-0.5 rounded-full text-xs font-bold bg-amber-100 text-amber-800 border border-amber-200">
              {pendingUsers.length} Pending
            </span>
          </div>
          <p className="text-[11px] text-slate-500">
            Drivers approved for login still complete separate professional credential verification before route dispatch.
          </p>
        </div>
        {pendingUsers.length > 0 ? (
          <div className="overflow-x-auto rounded-xl border border-slate-200">
            <table className="w-full text-left text-xs">
              <thead className="bg-slate-50 text-slate-500 uppercase text-[10px]">
                <tr>
                  <th className="px-4 py-2.5">User Name</th>
                  <th className="px-4 py-2.5">Email Address</th>
                  <th className="px-4 py-2.5">Role</th>
                  <th className="px-4 py-2.5">Registration Date</th>
                  <th className="px-4 py-2.5">Approval Status</th>
                  <th className="px-4 py-2.5 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {pendingUsers.map((pu) => (
                  <tr key={pu.id} className="hover:bg-slate-50/70">
                    <td className="px-4 py-2.5 font-semibold text-slate-900">{pu.name}</td>
                    <td className="px-4 py-2.5 text-slate-600">{pu.email}</td>
                    <td className="px-4 py-2.5 font-bold text-slate-700">{pu.role}</td>
                    <td className="px-4 py-2.5 text-slate-500">{formatDateTime(pu.createdAt)}</td>
                    <td className="px-4 py-2.5"><StatusBadge status={pu.approvalStatus || "PENDING"} /></td>
                    <td className="px-4 py-2.5 text-right">
                      <div className="inline-flex items-center gap-1.5">
                        <button
                          type="button"
                          onClick={() => openDetailsModal(pu)}
                          className="px-2.5 py-1 rounded-lg border border-slate-200 hover:bg-slate-100 text-slate-700 font-semibold"
                        >
                          View Details
                        </button>
                        <button
                          type="button"
                          onClick={() => setApproveTargetUser(pu)}
                          className="px-2.5 py-1 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white font-semibold"
                        >
                          Approve
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            setRejectTargetUser(pu);
                            setRejectionReason("");
                          }}
                          className="px-2.5 py-1 rounded-lg bg-rose-600 hover:bg-rose-700 text-white font-semibold"
                        >
                          Reject
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : (
          <p className="text-xs text-slate-400 italic">All user registrations have been reviewed.</p>
        )}
      </div>

      {/* Quick Filter Pills + Search */}
      <div className="bg-white p-4 rounded-xl border border-slate-200 shadow-sm space-y-3">
        <div className="flex flex-wrap items-center gap-1.5">
          {QUICK_FILTER_TABS.map((tab) => (
            <button
              key={tab.key}
              type="button"
              onClick={() => setActiveQuickTab(tab.key)}
              className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-colors ${
                activeQuickTab === tab.key
                  ? "bg-primary text-white shadow-sm"
                  : "bg-slate-100 text-slate-600 hover:bg-slate-200"
              }`}
            >
              {tab.label}
              {tab.key === "PENDING" && pendingUsers.length > 0 ? ` (${pendingUsers.length})` : ""}
            </button>
          ))}
        </div>
        <div className="flex flex-col lg:flex-row items-stretch lg:items-center justify-between gap-3">
          <SearchBar
            value={search}
            onChange={setSearch}
            placeholder="Search by name, email..."
            className="w-full lg:w-80"
          />
          <div className="flex flex-wrap items-center gap-2.5">
            <FilterDropdown
              value={roleFilter}
              onChange={setRoleFilter}
              placeholder="All Roles"
              options={[
                { label: "Super Admin", value: "SUPER_ADMIN" },
                { label: "Admin", value: "ADMIN" },
                { label: "Dispatcher", value: "DISPATCHER" },
                { label: "Driver", value: "DRIVER" }
              ]}
            />
            <FilterDropdown
              value={statusFilter}
              onChange={setStatusFilter}
              placeholder="All Login States"
              options={[
                { label: "Active", value: "ACTIVE" },
                { label: "Disabled / Suspended", value: "INACTIVE" }
              ]}
            />
          </div>
        </div>
      </div>

      <DataTable
        columns={columns}
        data={filteredUsers}
        isLoading={loading}
        emptyMessage="No user accounts match the filter criteria."
      />

      {/* Invite Administrator Modal */}
      <Modal
        isOpen={isInviteModalOpen}
        onClose={() => setIsInviteModalOpen(false)}
        title="Invite Administrator"
      >
        <form onSubmit={handleInviteSubmit} className="space-y-4">
          <div className="p-3 rounded-xl bg-indigo-50 border border-indigo-100 text-xs text-indigo-900">
            <p className="font-bold">Secure Single-Use Email Invitation</p>
            <p className="mt-0.5 text-indigo-700">
              The recipient will receive a time-limited single-use invitation link to verify their email and set their own password.
            </p>
          </div>
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Full Name *</label>
            <input
              type="text"
              required
              value={inviteFullName}
              onChange={(e) => setInviteFullName(e.target.value)}
              placeholder="e.g. Priya Sharma"
              className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs text-slate-800"
            />
          </div>
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Email Address *</label>
            <input
              type="email"
              required
              value={inviteEmail}
              onChange={(e) => setInviteEmail(e.target.value)}
              placeholder="e.g. priya.sharma@company.com"
              className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs text-slate-800"
            />
          </div>
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Phone Number (optional)</label>
            <div className="relative">
              <Phone className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
              <input
                type="text"
                value={invitePhone}
                onChange={(e) => setInvitePhone(e.target.value)}
                placeholder="+91 98765 43210"
                className="w-full pl-8 pr-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs text-slate-800"
              />
            </div>
          </div>
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Role *</label>
            <select
              value={inviteRole}
              onChange={(e) => setInviteRole(e.target.value)}
              className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs text-slate-800"
            >
              <option value="ADMIN">ADMIN — Standard Administrator (Operations & Staff)</option>
              <option value="SUPER_ADMIN">SUPER_ADMIN — Super Administrator (Full Governance)</option>
            </select>
            <p className="text-[11px] text-slate-500 mt-1">
              {inviteRole === "SUPER_ADMIN"
                ? "Super Administrators can invite administrators, manage admin accounts, and assign privileged roles."
                : "Standard Administrators manage fleet operations, Dispatchers, and Drivers, but cannot invite or modify other admins."}
            </p>
          </div>
          <div className="flex justify-end space-x-2.5 pt-4 border-t border-slate-100">
            <button
              type="button"
              onClick={() => setIsInviteModalOpen(false)}
              className="px-4 py-2 border border-slate-200 text-slate-600 rounded-lg text-xs font-semibold hover:bg-slate-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={isInviting}
              className="px-5 py-2 bg-indigo-600 hover:bg-indigo-700 text-white rounded-lg text-xs font-semibold shadow-sm disabled:opacity-50 inline-flex items-center gap-1.5"
            >
              <Send className="w-3.5 h-3.5" />
              {isInviting ? "Sending..." : "Send Invitation"}
            </button>
          </div>
        </form>
      </Modal>

      {/* Revoke Invitation Confirmation Modal */}
      <ConfirmModal
        isOpen={!!revokeTargetInvitation}
        onClose={() => setRevokeTargetInvitation(null)}
        onConfirm={handleConfirmRevokeInvitation}
        title="Revoke Administrator Invitation"
        message={`Revoke the pending invitation for ${revokeTargetInvitation?.fullName} (${revokeTargetInvitation?.email})? Their link will stop working immediately.`}
        confirmText="Revoke Invitation"
        variant="danger"
        isLoading={isRevokingInvitation}
      />

      {/* Add / Edit User Modal */}
      <Modal
        isOpen={isModalOpen}
        onClose={() => setIsModalOpen(false)}
        title={isEditing ? "Modify User Account" : "Enroll New Dispatcher or Driver"}
      >
        <form onSubmit={handleFormSubmit} className="space-y-4">
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Full Name</label>
            <input
              type="text"
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
              className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs text-slate-800"
            />
          </div>
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Email Address</label>
            <input
              type="email"
              required
              disabled={isEditing}
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              className={`w-full px-3 py-2 border border-slate-200 rounded-lg text-xs text-slate-800 ${
                isEditing ? "bg-slate-100 text-slate-500 cursor-not-allowed" : "bg-slate-50"
              }`}
            />
          </div>
          {!isEditing && (
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Password</label>
              <input
                type="password"
                required
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="Minimum 8 characters"
                className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs text-slate-800"
              />
            </div>
          )}
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Operational Role</label>
            <select
              value={role}
              disabled={!canEditRoleInModal}
              onChange={(e) => setRole(e.target.value)}
              className={`w-full px-3 py-2 border border-slate-200 rounded-lg text-xs text-slate-800 ${
                !canEditRoleInModal ? "bg-slate-100 text-slate-500 cursor-not-allowed" : "bg-slate-50"
              }`}
            >
              {isEditing && isSuperAdmin && (
                <>
                  <option value="SUPER_ADMIN">Super Administrator (Full Governance)</option>
                  <option value="ADMIN">Administrator (Operations & Staff)</option>
                </>
              )}
              <option value="DISPATCHER">Dispatcher (Operations Command)</option>
              <option value="DRIVER">Driver (Field Carrier)</option>
            </select>
          </div>
          <div className="flex justify-end space-x-2.5 pt-4 border-t border-slate-100">
            <button
              type="button"
              onClick={() => setIsModalOpen(false)}
              className="px-4 py-2 border border-slate-200 text-slate-600 rounded-lg text-xs font-semibold hover:bg-slate-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={isSubmitting}
              className="px-5 py-2 bg-primary hover:bg-primary-dark text-white rounded-lg text-xs font-semibold shadow-sm disabled:opacity-50"
            >
              {isSubmitting ? "Saving..." : isEditing ? "Save Changes" : "Create Account"}
            </button>
          </div>
        </form>
      </Modal>

      {/* Reset Password Modal */}
      <Modal
        isOpen={!!resetTargetUser}
        onClose={() => setResetTargetUser(null)}
        title="Reset Account Access & Password"
      >
        <form onSubmit={handleResetPassword} className="space-y-4">
          <div className="p-3 bg-indigo-50 border border-indigo-100 rounded-xl text-xs text-indigo-900">
            <p className="font-bold">Resetting Access for {resetTargetUser?.name}</p>
            <p className="mt-0.5 text-indigo-700">Enter a new secure password. The user can log in with this password immediately.</p>
          </div>
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">New Password</label>
            <input
              type="password"
              required
              minLength={8}
              value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)}
              placeholder="Minimum 8 characters"
              className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs text-slate-800"
            />
          </div>
          <div className="flex justify-end space-x-2.5 pt-4 border-t border-slate-100">
            <button
              type="button"
              onClick={() => setResetTargetUser(null)}
              className="px-4 py-2 border border-slate-200 text-slate-600 rounded-lg text-xs font-semibold hover:bg-slate-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={isResettingPassword}
              className="px-5 py-2 bg-indigo-600 hover:bg-indigo-700 text-white rounded-lg text-xs font-semibold shadow-sm disabled:opacity-50"
            >
              {isResettingPassword ? "Updating..." : "Update Password"}
            </button>
          </div>
        </form>
      </Modal>

      {/* Toggle Status Confirmation Modal */}
      <ConfirmModal
        isOpen={!!statusTargetUser}
        onClose={() => setStatusTargetUser(null)}
        onConfirm={handleToggleStatus}
        title={statusTargetUser?.active ? "Suspend User Account" : "Activate User Account"}
        message={
          statusTargetUser?.active
            ? `Are you sure you want to suspend ${statusTargetUser?.name}'s account? The user will be prevented from signing in, but all historical shipments, routes, and deliveries will be safely preserved.`
            : `Are you sure you want to reactivate ${statusTargetUser?.name}'s account? They will regain access to their portal immediately.`
        }
        confirmText={statusTargetUser?.active ? "Suspend Account" : "Activate Account"}
        variant={statusTargetUser?.active ? "danger" : "primary"}
        isLoading={isTogglingStatus}
      />

      {/* User Details Modal */}
      <Modal
        isOpen={!!detailsModalData}
        onClose={() => setDetailsModalData(null)}
        title="User Registration & Profile Details"
      >
        {detailsModalData && (
          <div className="space-y-4 text-xs">
            {loadingDetails && <p className="text-slate-400 italic">Loading full profile...</p>}
            <div className="p-4 rounded-xl bg-slate-50 border border-slate-200 space-y-2">
              <div className="flex items-center justify-between gap-2">
                <span className="font-bold text-sm text-slate-900">{detailsModalData.user?.name}</span>
                <StatusBadge status={detailsModalData.user?.approvalStatus || "APPROVED"} />
              </div>
              <p className="text-slate-600">{detailsModalData.user?.email} &bull; {detailsModalData.user?.phone || "No phone"}</p>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5 pt-2 border-t border-slate-200">
                <div className="min-w-0"><span className="text-slate-400 block">Role</span><span className="font-bold text-slate-800">{detailsModalData.user?.role}</span></div>
                <div className="min-w-0"><span className="text-slate-400 block">Registered</span><span className="font-semibold text-slate-800 break-words">{formatDateTime(detailsModalData.user?.createdAt)}</span></div>
                <div className="min-w-0"><span className="text-slate-400 block">Login State</span><span className="font-semibold text-slate-800">{detailsModalData.user?.active ? "Active" : "Disabled until approved"}</span></div>
                {detailsModalData.user?.approvedBy && (
                  <div className="min-w-0"><span className="text-slate-400 block">Approved By</span><span className="font-semibold text-emerald-700 break-all">{detailsModalData.user.approvedBy}</span></div>
                )}
              </div>
              {detailsModalData.user?.rejectionReason && (
                <div className="p-2.5 rounded-lg bg-rose-50 border border-rose-200 text-rose-800 break-words">
                  <strong>Rejection Reason:</strong> {detailsModalData.user.rejectionReason}
                </div>
              )}
            </div>

            {detailsModalData.user?.role === "DRIVER" && (
              <div className="p-4 rounded-xl bg-emerald-50/50 border border-emerald-200 space-y-2">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="font-bold text-slate-900">Driver Profile & Credential Verification</span>
                  <StatusBadge status={detailsModalData.driver?.verificationStatus || "PROFILE_INCOMPLETE"} />
                </div>
                {detailsModalData.driver ? (
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-2 text-[11px] text-slate-700">
                    <div className="min-w-0"><span className="text-slate-400 block">Driver ID</span><span className="font-mono font-semibold break-all">{detailsModalData.driver.id}</span></div>
                    <div className="min-w-0"><span className="text-slate-400 block">License Number</span><span className="font-mono font-semibold break-all">{detailsModalData.driver.licenseNumber || "Not submitted"}</span></div>
                    <div className="min-w-0"><span className="text-slate-400 block">City</span><span className="font-semibold">{detailsModalData.driver.city || "Not provided"}</span></div>
                    <div className="min-w-0"><span className="text-slate-400 block">License Expiry</span><span className="font-semibold">{formatDate(detailsModalData.driver.licenseExpiry)}</span></div>
                  </div>
                ) : (
                  <p className="text-slate-500">Driver profile record will synchronize after approval.</p>
                )}
                {detailsModalData.driver?.id && (
                  <button
                    type="button"
                    onClick={() => {
                      const dId = detailsModalData.driver.id;
                      setDetailsModalData(null);
                      navigate(`/drivers/${dId}`);
                    }}
                    className="text-xs font-semibold text-emerald-700 hover:underline pt-1 py-1"
                  >
                    Inspect Full Driver Credential Page &rarr;
                  </button>
                )}
              </div>
            )}

            <div className="flex flex-wrap justify-end gap-2 pt-3 border-t border-slate-100">
              {(detailsModalData.user?.approvalStatus || "APPROVED") === "PENDING" && (
                <>
                  <button
                    type="button"
                    onClick={() => setApproveTargetUser(detailsModalData.user)}
                    className="px-4 py-2 bg-emerald-600 hover:bg-emerald-700 text-white rounded-lg font-semibold"
                  >
                    Approve Account
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setRejectTargetUser(detailsModalData.user);
                      setRejectionReason("");
                    }}
                    className="px-4 py-2 bg-rose-600 hover:bg-rose-700 text-white rounded-lg font-semibold"
                  >
                    Reject
                  </button>
                </>
              )}
              <button
                type="button"
                onClick={() => setDetailsModalData(null)}
                className="px-4 py-2 border border-slate-200 text-slate-600 rounded-lg font-semibold hover:bg-slate-50"
              >
                Close
              </button>
            </div>
          </div>
        )}
      </Modal>

      {/* Approve Confirmation Modal */}
      <ConfirmModal
        isOpen={!!approveTargetUser}
        onClose={() => setApproveTargetUser(null)}
        onConfirm={handleConfirmApprove}
        title="Approve User Registration"
        message={`Approve ${approveTargetUser?.name} (${approveTargetUser?.role})? Their account will become active for portal login immediately and an approval email notification will be dispatched.`}
        confirmText="Approve & Activate"
        variant="primary"
        isLoading={isApproving}
      />

      {/* Reject Reason Modal */}
      <Modal
        isOpen={!!rejectTargetUser}
        onClose={() => setRejectTargetUser(null)}
        title="Reject User Registration"
      >
        <form onSubmit={handleConfirmReject} className="space-y-4">
          <p className="text-xs text-slate-600">
            Provide a rejection reason for <strong>{rejectTargetUser?.name}</strong> ({rejectTargetUser?.email}). Login will remain blocked and a review email will be sent.
          </p>
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Rejection Reason *</label>
            <textarea
              rows={3}
              required
              value={rejectionReason}
              onChange={(e) => setRejectionReason(e.target.value)}
              placeholder="e.g. Unable to verify applicant affiliation or duplicate registration."
              className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs text-slate-800"
            />
          </div>
          <div className="flex justify-end space-x-2.5 pt-3 border-t border-slate-100">
            <button
              type="button"
              onClick={() => setRejectTargetUser(null)}
              className="px-4 py-2 border border-slate-200 text-slate-600 rounded-lg text-xs font-semibold hover:bg-slate-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={isRejecting}
              className="px-5 py-2 bg-rose-600 hover:bg-rose-700 text-white rounded-lg text-xs font-semibold shadow-sm disabled:opacity-50"
            >
              {isRejecting ? "Rejecting..." : "Confirm Reject"}
            </button>
          </div>
        </form>
      </Modal>

      {/* Confirm Deletion Modal */}
      <ConfirmModal
        isOpen={!!deleteTargetId}
        onClose={() => setDeleteTargetId(null)}
        onConfirm={handleDelete}
        title="Revoke & Delete User"
        message="Are you sure you want to permanently delete this user account? Access tokens will immediately be invalidated."
        confirmText="Delete Account"
        variant="danger"
        isLoading={isDeleting}
      />
    </div>
  );
};
