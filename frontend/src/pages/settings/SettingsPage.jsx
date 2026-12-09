import { useState, useEffect, useCallback, useRef } from "react";
import { Save, Bell, Map, Globe, Mail, CheckCircle2, AlertTriangle, RefreshCw, Send, ShieldCheck, ExternalLink, Trash2 } from "lucide-react";
import { useToast } from "../../components/Toast";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { settingsService } from "../../services/settingsService";
import { extractApiErrorMessage } from "../../services/api";
import { API_BASE_URL } from "../../config/apiBase";

const DEFAULT_SETTINGS = {
  companyName: "FleetOps Logistics Enterprise",
  supportEmail: "operations@fleetops.com",
  timezone: "Asia/Kolkata (IST)",
  currency: "INR (\u20B9)",
  unitSystem: "METRIC",
  emailNotifications: true,
  capacityThresholdAlert: 90,
  licenseExpiryWarningDays: 60,
  defaultMapLat: 13.0827,
  defaultMapLng: 80.2707,
  defaultMapZoom: 11
};

const getAllowedBackendOrigin = () => {
  try {
    return new URL(API_BASE_URL, window.location.origin).origin;
  } catch {
    return null;
  }
};

export const SettingsPage = () => {
  const { success, error } = useToast();
  const [loading, setLoading] = useState(true);
  const [isSaving, setIsSaving] = useState(false);
  const [settings, setSettings] = useState(DEFAULT_SETTINGS);

  const [gmailStatus, setGmailStatus] = useState(null);
  const [gmailLoading, setGmailLoading] = useState(true);
  const [gmailError, setGmailError] = useState("");
  const [gmailFeedback, setGmailFeedback] = useState(null);
  const [isAuthorizingGmail, setIsAuthorizingGmail] = useState(false);
  const [isSendingTestEmail, setIsSendingTestEmail] = useState(false);
  const [isRevokingGmail, setIsRevokingGmail] = useState(false);
  const [testEmailRecipient, setTestEmailRecipient] = useState("");
  const popupWatchRef = useRef(null);

  const loadGmailStatus = useCallback(async ({ silent = false } = {}) => {
    if (typeof settingsService.getGmailOAuthStatus !== "function") {
      setGmailLoading(false);
      return null;
    }
    if (!silent) {
      setGmailLoading(true);
    }
    try {
      const statusData = await settingsService.getGmailOAuthStatus();
      setGmailStatus(statusData || null);
      setGmailError("");
      return statusData;
    } catch (err) {
      const msg = extractApiErrorMessage(err, "Could not load Gmail API OAuth status.");
      setGmailError(msg);
      return null;
    } finally {
      setGmailLoading(false);
    }
  }, []);

  useEffect(() => {
    let active = true;
    const loadAll = async () => {
      try {
        const [data] = await Promise.all([
          settingsService.get(),
          loadGmailStatus()
        ]);
        if (active && data) {
          setSettings({ ...DEFAULT_SETTINGS, ...data });
        }
      } catch (err) {
        if (active) {
          error("Failed to load settings", err.response?.data?.message || "Could not load system settings.");
        }
      } finally {
        if (active) setLoading(false);
      }
    };
    loadAll();
    return () => {
      active = false;
      if (popupWatchRef.current) {
        clearInterval(popupWatchRef.current);
        popupWatchRef.current = null;
      }
    };
  }, [error, loadGmailStatus]);

  useEffect(() => {
    const allowedOrigin = getAllowedBackendOrigin();
    const handleOAuthMessage = async (event) => {
      if (!event?.data || event.data.type !== "FLEETOPS_GMAIL_OAUTH_RESULT") {
        return;
      }
      if (allowedOrigin && event.origin !== allowedOrigin) {
        return;
      }
      if (popupWatchRef.current) {
        clearInterval(popupWatchRef.current);
        popupWatchRef.current = null;
      }
      await loadGmailStatus({ silent: true });
      if (event.data.authorized) {
        const msg = event.data.message || "Gmail API OAuth2 authorization succeeded. Encrypted refresh token saved.";
        setGmailFeedback({ type: "success", message: msg });
        success("Gmail Authorized", msg);
      } else {
        const msg = event.data.message || "Gmail OAuth authorization did not complete.";
        setGmailFeedback({ type: "error", message: msg });
        error("Gmail Authorization Failed", msg);
      }
    };

    window.addEventListener("message", handleOAuthMessage);
    return () => window.removeEventListener("message", handleOAuthMessage);
  }, [loadGmailStatus, success, error]);

  const handleAuthorizeGmail = async () => {
    setIsAuthorizingGmail(true);
    setGmailFeedback(null);
    setGmailError("");
    try {
      const init = await settingsService.authorizeGmailOAuth();
      const authUrl = init?.authorizationUrl;
      if (!authUrl) {
        throw new Error("Backend did not return a Google OAuth authorization URL.");
      }

      const popup = window.open(
        authUrl,
        "fleetops-gmail-oauth",
        "width=560,height=680,noopener=no,resizable=yes,scrollbars=yes"
      );

      if (!popup) {
        window.location.assign(authUrl);
        return;
      }

      setGmailFeedback({
        type: "info",
        message: "Complete Google sign-in and consent in the opened window. Status will refresh automatically when finished."
      });

      if (popupWatchRef.current) {
        clearInterval(popupWatchRef.current);
      }
      popupWatchRef.current = setInterval(() => {
        if (popup.closed) {
          clearInterval(popupWatchRef.current);
          popupWatchRef.current = null;
          loadGmailStatus({ silent: true });
        }
      }, 1000);
    } catch (err) {
      const msg = extractApiErrorMessage(err, "Unable to initiate Gmail OAuth authorization.");
      setGmailFeedback({ type: "error", message: msg });
      error("Authorization Failed", msg);
    } finally {
      setIsAuthorizingGmail(false);
    }
  };

  const handleSendTestEmail = async () => {
    setIsSendingTestEmail(true);
    setGmailFeedback(null);
    try {
      const res = await settingsService.sendGmailTestEmail(testEmailRecipient);
      const data = res?.data || {};
      const recipientText = data.recipient || testEmailRecipient.trim() || gmailStatus?.senderEmail || "configured sender";
      const messageIdText = data.messageId ? ` (Message ID: ${data.messageId})` : "";
      const msg = `Test email accepted by Gmail API for ${recipientText}${messageIdText}.`;
      setGmailFeedback({ type: "success", message: msg });
      success("Test Email Sent", msg);
      await loadGmailStatus({ silent: true });
    } catch (err) {
      const msg = extractApiErrorMessage(err, "Failed to send Gmail API test email.");
      setGmailFeedback({ type: "error", message: msg });
      error("Test Email Failed", msg);
      await loadGmailStatus({ silent: true });
    } finally {
      setIsSendingTestEmail(false);
    }
  };

  const handleRevokeGmail = async () => {
    setIsRevokingGmail(true);
    setGmailFeedback(null);
    try {
      const updated = await settingsService.revokeGmailOAuth();
      setGmailStatus(updated || null);
      const msg = "Stored Gmail OAuth refresh token removed from database.";
      setGmailFeedback({ type: "info", message: msg });
      success("Token Revoked", msg);
    } catch (err) {
      const msg = extractApiErrorMessage(err, "Could not revoke stored Gmail OAuth token.");
      setGmailFeedback({ type: "error", message: msg });
      error("Revoke Failed", msg);
    } finally {
      setIsRevokingGmail(false);
    }
  };

  const renderGmailStatusBadge = () => {
    if (gmailLoading) {
      return (
        <span className="inline-flex items-center px-2.5 py-1 rounded-full text-[11px] font-semibold bg-slate-100 text-slate-600">
          Checking status...
        </span>
      );
    }
    if (!gmailStatus) {
      return (
        <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-semibold bg-rose-50 text-rose-700 border border-rose-200">
          <AlertTriangle className="w-3.5 h-3.5" />
          Status Unavailable
        </span>
      );
    }
    if (!gmailStatus.enabled) {
      return (
        <span className="inline-flex items-center px-2.5 py-1 rounded-full text-[11px] font-semibold bg-slate-100 text-slate-700 border border-slate-200">
          Disabled
        </span>
      );
    }
    if (gmailStatus.configured) {
      return (
        <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-semibold bg-emerald-50 text-emerald-700 border border-emerald-200">
          <CheckCircle2 className="w-3.5 h-3.5" />
          Connected
        </span>
      );
    }
    if (gmailStatus.authorizationStatus === "TOKEN_DECRYPTION_FAILED") {
      return (
        <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-semibold bg-rose-50 text-rose-700 border border-rose-200">
          <AlertTriangle className="w-3.5 h-3.5" />
          Token Decryption Failed
        </span>
      );
    }
    if (gmailStatus.authorizationStatus === "REAUTHORIZATION_REQUIRED") {
      return (
        <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-semibold bg-amber-50 text-amber-800 border border-amber-200">
          <AlertTriangle className="w-3.5 h-3.5" />
          Re-authorization Required
        </span>
      );
    }
    if (gmailStatus.hasClientId && gmailStatus.hasClientSecret && !gmailStatus.hasRefreshToken) {
      return (
        <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-semibold bg-amber-50 text-amber-800 border border-amber-200">
          <AlertTriangle className="w-3.5 h-3.5" />
          Authorization Required
        </span>
      );
    }
    return (
      <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-semibold bg-rose-50 text-rose-700 border border-rose-200">
        <AlertTriangle className="w-3.5 h-3.5" />
        Server Credentials Incomplete
      </span>
    );
  };

  const handleSave = async (e) => {
    e.preventDefault();
    setIsSaving(true);
    try {
      const updated = await settingsService.update(settings);
      if (updated) {
        setSettings({ ...DEFAULT_SETTINGS, ...updated });
      }
      success("Settings Saved", "System configurations persisted to database.");
    } catch (err) {
      error("Save Failed", err.response?.data?.message || "Could not update system configuration.");
    } finally {
      setIsSaving(false);
    }
  };

  if (loading) {
    return <LoadingSpinner fullPage message="Loading system configuration..." />;
  }

  return (
    <div className="space-y-6 max-w-4xl mx-auto">
      <div>
        <h2 className="text-xl font-bold text-slate-900 tracking-tight">System Configuration</h2>
        <p className="text-xs text-slate-500 mt-0.5">
          Configure regional logistics parameters, alert triggers, and geographic map baselines.
        </p>
      </div>
      <form onSubmit={handleSave} className="space-y-6">
        {/* General Settings */}
        <div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4">
          <div className="flex items-center space-x-2 text-slate-900 font-bold text-sm pb-3 border-b border-slate-100">
            <Globe className="w-4 h-4 text-primary" />
            <span>Organization & Regional Defaults</span>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs">
            <div>
              <label className="block font-semibold text-slate-700 mb-1.5">
                Organization Display Name
              </label>
              <input
                type="text"
                required
                value={settings.companyName}
                onChange={(e) => setSettings({ ...settings, companyName: e.target.value })}
                className="w-full px-3 py-2.5 bg-slate-50 border border-slate-200 rounded-xl"
              />
            </div>
            <div>
              <label className="block font-semibold text-slate-700 mb-1.5">
                Dispatch Operations Support Email
              </label>
              <input
                type="email"
                required
                value={settings.supportEmail}
                onChange={(e) => setSettings({ ...settings, supportEmail: e.target.value })}
                className="w-full px-3 py-2.5 bg-slate-50 border border-slate-200 rounded-xl"
              />
            </div>
            <div>
              <label className="block font-semibold text-slate-700 mb-1.5">Default Timezone</label>
              <select
                value={settings.timezone}
                onChange={(e) => setSettings({ ...settings, timezone: e.target.value })}
                className="w-full px-3 py-2.5 bg-slate-50 border border-slate-200 rounded-xl"
              >
                <option value="Asia/Kolkata (IST)">Asia/Kolkata (UTC +05:30)</option>
                <option value="UTC">UTC (Coordinated Universal Time)</option>
                <option value="America/New_York (EST)">America/New_York (EST)</option>
              </select>
            </div>
            <div>
              <label className="block font-semibold text-slate-700 mb-1.5">Operating Currency</label>
              <select
                value={settings.currency}
                onChange={(e) => setSettings({ ...settings, currency: e.target.value })}
                className="w-full px-3 py-2.5 bg-slate-50 border border-slate-200 rounded-xl"
              >
                <option value={"INR (\u20B9)"}>Indian Rupee (INR {"\u20B9"})</option>
                <option value="USD ($)">US Dollar (USD $)</option>
                <option value={"EUR (\u20AC)"}>Euro (EUR {"\u20AC"})</option>
              </select>
            </div>
          </div>
        </div>

        {/* Fleet Thresholds & Compliance */}
        <div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4">
          <div className="flex items-center space-x-2 text-slate-900 font-bold text-sm pb-3 border-b border-slate-100">
            <Bell className="w-4 h-4 text-primary shrink-0" />
            <span>Telemetry Alerts & Thresholds</span>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs">
            <div>
              <label className="block font-semibold text-slate-700 mb-1.5">
                Vehicle Overload Alert Trigger (%)
              </label>
              <input
                type="number"
                min={50}
                max={100}
                value={settings.capacityThresholdAlert}
                onChange={(e) => setSettings({ ...settings, capacityThresholdAlert: Number(e.target.value) })}
                className="w-full px-3 py-2.5 bg-slate-50 border border-slate-200 rounded-xl"
              />
              <p className="text-[11px] text-slate-400 mt-1">
                Flags warning when current payload weight exceeds this % of rated gross capacity.
              </p>
            </div>
            <div>
              <label className="block font-semibold text-slate-700 mb-1.5">
                License Expiration Advance Notice (Days)
              </label>
              <input
                type="number"
                min={15}
                max={180}
                value={settings.licenseExpiryWarningDays}
                onChange={(e) => setSettings({ ...settings, licenseExpiryWarningDays: Number(e.target.value) })}
                className="w-full px-3 py-2.5 bg-slate-50 border border-slate-200 rounded-xl"
              />
              <p className="text-[11px] text-slate-400 mt-1">
                Warns operations dispatchers when driver licenses have fewer days remaining.
              </p>
            </div>
            <label className="sm:col-span-2 flex items-center justify-between gap-4 pt-2 cursor-pointer">
              <div className="min-w-0">
                <p className="font-semibold text-slate-700">Automated Operational Email Notifications</p>
                <p className="text-[11px] text-slate-400">
                  Enable approval, OTP, and high-priority logistics email notifications.
                </p>
              </div>
              <input
                type="checkbox"
                checked={Boolean(settings.emailNotifications)}
                onChange={(e) => setSettings({ ...settings, emailNotifications: e.target.checked })}
                className="h-5 w-5 accent-primary rounded shrink-0"
              />
            </label>
          </div>
        </div>

        {/* Map Center Calibration */}
        <div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4">
          <div className="flex items-center space-x-2 text-slate-900 font-bold text-sm pb-3 border-b border-slate-100">
            <Map className="w-4 h-4 text-primary shrink-0" />
            <span>Geographic Map Calibration</span>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 text-xs">
            <div>
              <label className="block font-semibold text-slate-700 mb-1.5">Default Center Latitude</label>
              <input
                type="number"
                step="0.0001"
                value={settings.defaultMapLat}
                onChange={(e) => setSettings({ ...settings, defaultMapLat: Number(e.target.value) })}
                className="w-full px-3 py-2.5 bg-slate-50 border border-slate-200 rounded-xl"
              />
            </div>
            <div>
              <label className="block font-semibold text-slate-700 mb-1.5">Default Center Longitude</label>
              <input
                type="number"
                step="0.0001"
                value={settings.defaultMapLng}
                onChange={(e) => setSettings({ ...settings, defaultMapLng: Number(e.target.value) })}
                className="w-full px-3 py-2.5 bg-slate-50 border border-slate-200 rounded-xl"
              />
            </div>
            <div>
              <label className="block font-semibold text-slate-700 mb-1.5">Default Zoom Level</label>
              <input
                type="number"
                min={4}
                max={18}
                value={settings.defaultMapZoom}
                onChange={(e) => setSettings({ ...settings, defaultMapZoom: Number(e.target.value) })}
                className="w-full px-3 py-2.5 bg-slate-50 border border-slate-200 rounded-xl"
              />
            </div>
          </div>
        </div>

        <div className="flex justify-end">
          <button
            type="submit"
            disabled={isSaving}
            className="w-full sm:w-auto px-6 py-2.5 min-h-[42px] bg-primary hover:bg-primary-dark text-white rounded-xl text-xs font-semibold shadow-md shadow-blue-500/20 transition-all flex items-center justify-center space-x-2 disabled:opacity-50"
          >
            {isSaving ? (
              <span className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
            ) : (
              <>
                <Save className="w-4 h-4" />
                <span>Save System Settings</span>
              </>
            )}
          </button>
        </div>
      </form>

      {/* Gmail API OAuth2 Email Delivery Section */}
      <section
        aria-label="Gmail API OAuth2 Authorization"
        className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-5"
      >
        <div className="flex flex-wrap items-center justify-between gap-3 pb-3 border-b border-slate-100">
          <div className="flex items-center space-x-2 text-slate-900 font-bold text-sm">
            <Mail className="w-4 h-4 text-primary shrink-0" />
            <span>Gmail API OAuth2 Email Delivery</span>
          </div>
          <div className="flex items-center gap-2">
            {renderGmailStatusBadge()}
            <button
              type="button"
              onClick={() => loadGmailStatus()}
              disabled={gmailLoading}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-slate-200 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${gmailLoading ? "animate-spin" : ""}`} />
              <span>Refresh</span>
            </button>
          </div>
        </div>

        <p className="text-xs text-slate-500 leading-relaxed">
          All FleetOps OTPs, registration approvals, and security alerts are dispatched over HTTPS via the Google Gmail API.
          Authorize your configured Google sender account once to store an AES-GCM encrypted refresh token in Neon PostgreSQL.
        </p>

        {gmailError && (
          <div className="p-3 rounded-xl bg-rose-50 border border-rose-200 text-xs text-rose-700 flex items-start gap-2">
            <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
            <span>{gmailError}</span>
          </div>
        )}

        {gmailFeedback && (
          <div
            className={`p-3 rounded-xl border text-xs flex items-start gap-2 ${
              gmailFeedback.type === "success"
                ? "bg-emerald-50 border-emerald-200 text-emerald-800"
                : gmailFeedback.type === "error"
                ? "bg-rose-50 border-rose-200 text-rose-700"
                : "bg-blue-50 border-blue-200 text-blue-800"
            }`}
          >
            {gmailFeedback.type === "success" ? (
              <CheckCircle2 className="w-4 h-4 shrink-0 mt-0.5" />
            ) : gmailFeedback.type === "error" ? (
              <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
            ) : (
              <ShieldCheck className="w-4 h-4 shrink-0 mt-0.5" />
            )}
            <span>{gmailFeedback.message}</span>
          </div>
        )}

        {gmailStatus && (
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs bg-slate-50 p-3.5 rounded-xl border border-slate-100">
            <div>
              <span className="block text-[11px] font-semibold text-slate-500">Sender Account</span>
              <span className="font-medium text-slate-900">{gmailStatus.senderEmail || "Not configured (set GOOGLE_SENDER_EMAIL)"}</span>
            </div>
            <div>
              <span className="block text-[11px] font-semibold text-slate-500">Refresh Token Source</span>
              <span className="font-medium text-slate-900">
                {gmailStatus.refreshTokenSource === "DATABASE"
                  ? "DATABASE (Encrypted in Neon)"
                  : gmailStatus.refreshTokenSource === "ENVIRONMENT"
                  ? "ENVIRONMENT"
                  : "NONE (Authorization required)"}
              </span>
            </div>
            <div>
              <span className="block text-[11px] font-semibold text-slate-500">OAuth Client Credentials</span>
              <span className="font-medium text-slate-900">
                {(gmailStatus.oauthClientConfigured ?? (gmailStatus.hasClientId && gmailStatus.hasClientSecret))
                  ? "Configured on backend"
                  : "Missing GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET"}
              </span>
            </div>
            <div>
              <span className="block text-[11px] font-semibold text-slate-500">Required Scope</span>
              <span className="font-mono text-[11px] text-slate-700 break-all">
                {gmailStatus.scope || "https://www.googleapis.com/auth/gmail.send"}
              </span>
            </div>
            {Array.isArray(gmailStatus.missingRequirements) && gmailStatus.missingRequirements.length > 0 && (
              <div className="sm:col-span-2">
                <span className="block text-[11px] font-semibold text-amber-700">Missing Requirements</span>
                <span className="text-[11px] text-amber-800">{gmailStatus.missingRequirements.join(", ")}</span>
              </div>
            )}
            {gmailStatus.redirectUri && (
              <div className="sm:col-span-2">
                <span className="block text-[11px] font-semibold text-slate-500">Configured Redirect URI</span>
                <span className="font-mono text-[11px] text-slate-700 break-all">{gmailStatus.redirectUri}</span>
              </div>
            )}
            {(gmailStatus.lastSuccessAt || gmailStatus.lastError) && (
              <div className="sm:col-span-2 pt-2 border-t border-slate-200/70">
                {gmailStatus.lastSuccessAt && (
                  <p className="text-[11px] text-emerald-700">
                    Last successful send: {gmailStatus.lastSuccessAt}
                    {gmailStatus.lastMessageId ? ` (ID: ${gmailStatus.lastMessageId})` : ""}
                  </p>
                )}
                {gmailStatus.lastError && (
                  <p className="text-[11px] text-rose-700 mt-0.5">Last delivery error: {gmailStatus.lastError}</p>
                )}
              </div>
            )}
          </div>
        )}

        <div className="flex flex-wrap items-center gap-3">
          <button
            type="button"
            onClick={handleAuthorizeGmail}
            disabled={isAuthorizingGmail || gmailLoading || !gmailStatus?.hasClientId || !gmailStatus?.hasClientSecret}
            className="px-4 py-2.5 min-h-[40px] bg-primary hover:bg-primary-dark text-white rounded-xl text-xs font-semibold shadow-sm transition-all inline-flex items-center gap-2 disabled:opacity-50"
          >
            <ExternalLink className="w-4 h-4" />
            <span>
              {isAuthorizingGmail
                ? "Starting OAuth..."
                : gmailStatus?.hasRefreshToken
                ? "Re-authorize Gmail"
                : "Authorize Gmail"}
            </span>
          </button>

          {gmailStatus?.refreshTokenSource === "DATABASE" && (
            <button
              type="button"
              onClick={handleRevokeGmail}
              disabled={isRevokingGmail}
              className="px-4 py-2.5 min-h-[40px] bg-white hover:bg-rose-50 text-rose-700 border border-rose-200 rounded-xl text-xs font-semibold transition-all inline-flex items-center gap-2 disabled:opacity-50"
            >
              <Trash2 className="w-4 h-4" />
              <span>{isRevokingGmail ? "Revoking..." : "Revoke Stored Token"}</span>
            </button>
          )}
        </div>

        {/* Test Email Diagnostics */}
        <div className="pt-4 border-t border-slate-100 space-y-2.5">
          <label htmlFor="gmail-test-recipient" className="block text-xs font-semibold text-slate-700">
            Send Diagnostic Test Email
          </label>
          <div className="flex flex-col sm:flex-row gap-2.5">
            <input
              id="gmail-test-recipient"
              type="email"
              value={testEmailRecipient}
              onChange={(e) => setTestEmailRecipient(e.target.value)}
              placeholder={gmailStatus?.senderEmail || "Recipient email (optional, defaults to sender)"}
              className="flex-1 px-3 py-2.5 bg-slate-50 border border-slate-200 rounded-xl text-xs"
            />
            <button
              type="button"
              onClick={handleSendTestEmail}
              disabled={isSendingTestEmail || !gmailStatus?.configured}
              className="px-4 py-2.5 min-h-[40px] bg-slate-900 hover:bg-slate-800 text-white rounded-xl text-xs font-semibold transition-all inline-flex items-center justify-center gap-2 disabled:opacity-50"
            >
              <Send className="w-3.5 h-3.5" />
              <span>{isSendingTestEmail ? "Sending..." : "Test Email"}</span>
            </button>
          </div>
          {!gmailStatus?.configured && !gmailLoading && (
            <p className="text-[11px] text-slate-500">
              Complete Gmail OAuth authorization above (and ensure GOOGLE_SENDER_EMAIL is set) before sending a test email.
            </p>
          )}
        </div>
      </section>
    </div>
  );
};
