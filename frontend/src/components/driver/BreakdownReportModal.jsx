import { useState } from "react";
import { X, AlertOctagon, MapPin, Upload, Loader2 } from "lucide-react";
import { driverService } from "../../services/driverService";
import { useToast } from "../Toast";

const ISSUE_TYPES = [
  { value: "MECHANICAL_FAILURE", label: "Mechanical Failure" },
  { value: "TIRE_PUNCTURE", label: "Tyre Puncture / Blowout" },
  { value: "ENGINE_TROUBLE", label: "Engine Trouble" },
  { value: "ACCIDENT", label: "Traffic Accident" },
  { value: "FUEL_ISSUE", label: "Fuel / Battery Issue" },
  { value: "ROAD_BLOCKAGE", label: "Road Blockage / Weather" },
  { value: "MEDICAL_EMERGENCY", label: "Medical Emergency" },
  { value: "OTHER", label: "Other Emergency" },
];

export const BreakdownReportModal = ({ isOpen, onClose, route, vehicleId, onSubmitted }) => {
  const { success, error } = useToast();
  const [issueType, setIssueType] = useState("MECHANICAL_FAILURE");
  const [description, setDescription] = useState("");
  const [locationText, setLocationText] = useState("");
  const [coords, setCoords] = useState({ lat: null, lng: null });
  const [photoData, setPhotoData] = useState("");
  const [submitting, setSubmitting] = useState(false);

  if (!isOpen) return null;

  const detectLocation = () => {
    if (!navigator.geolocation) {
      error("GPS Unavailable", "Browser geolocation is not supported on this device.");
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const lat = Number(pos.coords.latitude.toFixed(6));
        const lng = Number(pos.coords.longitude.toFixed(6));
        setCoords({ lat, lng });
        if (!locationText) {
          setLocationText(`GPS: ${lat}, ${lng}`);
        }
        success("Location Captured", "Current GPS coordinates attached.");
      },
      () => error("GPS Error", "Could not access device location.")
    );
  };

  const handlePhoto = (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (file.size > 5 * 1024 * 1024) {
      error("File Too Large", "Photo must be under 5 MB.");
      return;
    }
    const reader = new FileReader();
    reader.onload = () => setPhotoData(reader.result);
    reader.readAsDataURL(file);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!description.trim()) {
      return error("Description Required", "Please describe the breakdown or emergency.");
    }
    setSubmitting(true);
    try {
      const created = await driverService.reportBreakdown({
        routeId: route?.id || null,
        vehicleId: route?.vehicleId || vehicleId || null,
        issueType,
        description: description.trim(),
        locationText: locationText.trim() || null,
        lat: coords.lat,
        lng: coords.lng,
        photoData: photoData || null,
      });
      success("Alert Sent", "Admin & Dispatchers have been notified immediately.");
      setDescription("");
      setPhotoData("");
      onSubmitted?.(created);
      onClose();
    } catch (err) {
      error("Alert Failed", err.response?.data?.message || "Could not submit breakdown report.");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-slate-900/60 backdrop-blur-sm flex items-center justify-center p-3 sm:p-4">
      <div className="bg-white rounded-2xl border border-slate-200 shadow-2xl w-full max-w-lg max-h-[90dvh] flex flex-col overflow-hidden">
        <div className="px-4 sm:px-6 py-4 bg-rose-700 text-white flex items-center justify-between gap-2 shrink-0">
          <div className="flex items-center gap-2.5 min-w-0">
            <AlertOctagon className="w-5 h-5 shrink-0" />
            <div className="min-w-0">
              <h2 className="text-sm font-bold truncate">Report Breakdown or Emergency</h2>
              <p className="text-[11px] text-rose-100 truncate">Alerts Dispatch & Operations immediately</p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close modal"
            className="text-rose-100 hover:text-white min-w-[40px] min-h-[40px] flex items-center justify-center rounded-lg hover:bg-rose-800/50 shrink-0"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-4 sm:p-6 space-y-4 overflow-y-auto flex-1">
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Issue Type *</label>
            <select
              value={issueType}
              onChange={(e) => setIssueType(e.target.value)}
              className="w-full px-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-rose-500 outline-none"
            >
              {ISSUE_TYPES.map((t) => (
                <option key={t.value} value={t.value}>{t.label}</option>
              ))}
            </select>
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Description *</label>
            <textarea
              rows={3}
              required
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Explain the issue, vehicle status, and assistance required..."
              className="w-full px-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-rose-500 outline-none"
            />
          </div>

          <div>
            <div className="flex flex-wrap items-center justify-between gap-2 mb-1">
              <label className="block text-xs font-semibold text-slate-700">Current Location</label>
              <button
                type="button"
                onClick={detectLocation}
                className="text-xs font-semibold text-blue-600 hover:underline flex items-center gap-1 py-1 px-1.5 rounded-lg hover:bg-blue-50"
              >
                <MapPin className="w-3.5 h-3.5" /> Attach GPS
              </button>
            </div>
            <input
              type="text"
              value={locationText}
              onChange={(e) => setLocationText(e.target.value)}
              placeholder="Landmark, highway marker, or street name"
              className="w-full px-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-rose-500 outline-none"
            />
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Optional Photo</label>
            <label className="flex items-center justify-center gap-2 border border-dashed border-slate-300 rounded-xl p-3 text-xs text-slate-600 cursor-pointer hover:bg-slate-50">
              <Upload className="w-4 h-4 text-slate-400" />
              <span>{photoData ? "Photo attached (click to change)" : "Attach incident photo (optional)"}</span>
              <input type="file" accept="image/*" className="hidden" onChange={handlePhoto} />
            </label>
          </div>

          <div className="pt-3 border-t border-slate-100 flex flex-wrap justify-end gap-2">
            <button
              type="button"
              onClick={onClose}
              className="px-4 py-2.5 min-h-[40px] text-xs font-semibold text-slate-600 hover:bg-slate-100 rounded-xl"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="px-4 py-2.5 min-h-[40px] bg-rose-600 hover:bg-rose-700 text-white text-xs font-semibold rounded-xl flex items-center gap-1.5"
            >
              {submitting && <Loader2 className="w-3.5 h-3.5 animate-spin" />}
              Send Emergency Alert
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
