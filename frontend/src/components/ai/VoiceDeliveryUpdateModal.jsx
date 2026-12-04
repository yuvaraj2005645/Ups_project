import { useState, useEffect, useRef } from "react";
import { Mic, MicOff, CheckCircle2, AlertCircle, RefreshCw, X, ArrowRight, ShieldCheck } from "lucide-react";
import { aiService } from "../../services/aiService";
import { useToast } from "../Toast";
import { AiBadge } from "./AiBadge";
import { formatStatus } from "../../utils/formatters";

export const VoiceDeliveryUpdateModal = ({ isOpen, onClose, onUpdateConfirmed, defaultShipmentId = "" }) => {
  const { success, error: toastError } = useToast();
  const [isListening, setIsListening] = useState(false);
  const [speechText, setSpeechText] = useState("");
  const [parsing, setParsing] = useState(false);
  const [parseResult, setParseResult] = useState(null);
  const [confirming, setConfirming] = useState(false);
  const [manualInput, setManualInput] = useState("");
  const [speechSupported, setSpeechSupported] = useState(true);
  const recognitionRef = useRef(null);

  useEffect(() => {
    const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SpeechRecognition) {
      setSpeechSupported(false);
    }
    return () => {
      try {
        recognitionRef.current?.stop?.();
      } catch {
        // Ignore teardown errors
      }
      recognitionRef.current = null;
    };
  }, []);

  if (!isOpen) return null;

  const stopListening = () => {
    try {
      recognitionRef.current?.stop?.();
    } catch {
      // Ignore stop errors
    }
    recognitionRef.current = null;
    setIsListening(false);
  };

  const handleStartListening = () => {
    const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SpeechRecognition) {
      toastError("Voice speech recognition is not supported in this browser. Please use manual text entry below.");
      return;
    }

    try {
      recognitionRef.current?.stop?.();
      const recognition = new SpeechRecognition();
      recognitionRef.current = recognition;
      recognition.continuous = false;
      recognition.interimResults = false;
      recognition.lang = "en-US";

      recognition.onstart = () => {
        setIsListening(true);
      };

      recognition.onresult = (event) => {
        const transcript = event.results[0][0].transcript;
        setSpeechText(transcript);
        setManualInput(transcript);
        setIsListening(false);
        recognitionRef.current = null;
        // Automatically trigger AI parse
        handleParse(transcript);
      };

      recognition.onerror = (event) => {
        setIsListening(false);
        recognitionRef.current = null;
        toastError("Microphone input error: " + (event.error || "Could not capture voice"));
      };

      recognition.onend = () => {
        setIsListening(false);
        recognitionRef.current = null;
      };

      recognition.start();
    } catch (err) {
      setIsListening(false);
      recognitionRef.current = null;
      toastError("Failed to access microphone: " + err.message);
    }
  };

  const handleParse = async (textToParse) => {
    const text = textToParse || manualInput;
    if (!text || text.trim().length === 0) {
      toastError("Please speak or type a delivery update phrase.");
      return;
    }

    setParsing(true);
    setParseResult(null);
    try {
      const res = await aiService.parseVoiceUpdate({ speechText: text });
      setParseResult(res);
      if (!res.validTransition) {
        toastError(res.validationMessage || "Validation warning for proposed status");
      }
    } catch (err) {
      toastError(err.response?.data?.message || err.message || "Failed to interpret speech update");
    } finally {
      setParsing(false);
    }
  };

  const handleConfirmSave = async () => {
    if (!parseResult || !parseResult.identifiedShipmentId || !parseResult.proposedStatus) {
      toastError("No valid shipment update to confirm.");
      return;
    }

    setConfirming(true);
    try {
      await aiService.confirmVoiceUpdate({
        shipmentId: parseResult.identifiedShipmentId,
        confirmedStatus: parseResult.proposedStatus,
        remarks: parseResult.remarks
      });
      success(`Shipment ${parseResult.identifiedShipmentId} successfully updated to ${formatStatus(parseResult.proposedStatus)}.`);
      if (onUpdateConfirmed) onUpdateConfirmed();
      handleClose();
    } catch (err) {
      toastError(err.response?.data?.message || err.message || "Failed to confirm status update");
    } finally {
      setConfirming(false);
    }
  };

  const handleClose = () => {
    stopListening();
    setSpeechText("");
    setManualInput("");
    setParseResult(null);
    onClose();
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/60 backdrop-blur-sm animate-fadeIn">
      <div className="bg-white rounded-3xl shadow-2xl border border-slate-100 w-full max-w-lg flex flex-col overflow-hidden">
        {/* Header */}
        <div className="p-6 bg-slate-900 text-white flex items-center justify-between border-b border-slate-800">
          <div className="flex items-center gap-3">
            <div className="p-2.5 bg-blue-600 rounded-xl text-white">
              <Mic className="w-5 h-5" />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <h3 className="text-base font-bold text-white">Voice Delivery Status Update</h3>
                <AiBadge label="Voice AI" />
              </div>
              <p className="text-xs text-slate-300 mt-0.5">
                Speak status updates naturally with mandatory driver confirmation.
              </p>
            </div>
          </div>
          <button
            onClick={handleClose}
            className="p-2 text-slate-400 hover:text-white rounded-xl hover:bg-slate-800 transition-colors"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Content */}
        <div className="p-6 space-y-5">
          {/* Microphone interaction button */}
          <div className="flex flex-col items-center justify-center p-6 bg-slate-50 border border-slate-200 rounded-3xl text-center space-y-3">
            <button
              onClick={isListening ? stopListening : handleStartListening}
              className={`w-20 h-20 rounded-full flex items-center justify-center text-white transition-all shadow-lg ${
                isListening
                  ? "bg-red-500 animate-pulse scale-110 shadow-red-500/40"
                  : "bg-blue-600 hover:bg-blue-700 shadow-blue-500/30"
              }`}
            >
              {isListening ? <MicOff className="w-8 h-8" /> : <Mic className="w-8 h-8" />}
            </button>
            <div>
              <span className="text-xs font-bold text-slate-800 block">
                {isListening ? "Listening... Speak now" : "Tap Microphone to Speak Update"}
              </span>
              <span className="text-[11px] text-slate-500 block mt-0.5">
                Example: “Shipment {defaultShipmentId || "SH-1001"} delivered” or “Customer unavailable”
              </span>
            </div>
          </div>

          {/* Manual text entry fallback */}
          <div className="space-y-1.5">
            <label className="text-xs font-semibold text-slate-700 block">
              Spoken Transcript or Manual Input
            </label>
            <div className="flex gap-2">
              <input
                type="text"
                value={manualInput}
                onChange={(e) => setManualInput(e.target.value)}
                placeholder="e.g. Shipment delivered to customer front desk"
                className="flex-1 px-3.5 py-2.5 rounded-xl border border-slate-200 text-xs focus:ring-2 focus:ring-blue-500 focus:outline-none"
              />
              <button
                onClick={() => handleParse()}
                disabled={parsing || !manualInput.trim()}
                className="px-4 py-2.5 bg-blue-600 hover:bg-blue-700 text-white rounded-xl text-xs font-semibold disabled:opacity-50 transition-all flex items-center gap-1.5"
              >
                {parsing ? <RefreshCw className="w-3.5 h-3.5 animate-spin" /> : "Interpret"}
              </button>
            </div>
          </div>

          {/* Parsed proposal preview card */}
          {parseResult && (
            <div
              className={`p-4 rounded-2xl border transition-all ${
                parseResult.validTransition
                  ? "bg-blue-50/60 border-blue-200"
                  : "bg-amber-50/80 border-amber-300"
              }`}
            >
              <div className="flex items-center justify-between gap-2 pb-2 border-b border-slate-200/60">
                <span className="text-xs font-bold text-slate-900 flex items-center gap-1.5">
                  <ShieldCheck className="w-4 h-4 text-blue-600" />
                  Proposed Status Update Preview
                </span>
                <span
                  className={`text-[10px] font-bold px-2 py-0.5 rounded-full ${
                    parseResult.validTransition
                      ? "bg-emerald-100 text-emerald-800"
                      : "bg-amber-100 text-amber-900"
                  }`}
                >
                  {parseResult.validTransition ? "Valid Transition" : "Review Required"}
                </span>
              </div>

              <div className="mt-3 space-y-2 text-xs">
                <div className="flex justify-between text-slate-600">
                  <span>Shipment Identified:</span>
                  <span className="font-bold text-slate-900 font-mono">
                    {parseResult.identifiedShipmentId || "Unknown"}
                  </span>
                </div>
                <div className="flex justify-between text-slate-600">
                  <span>Current Status:</span>
                  <span className="font-medium text-slate-700">
                    {formatStatus(parseResult.currentStatus)}
                  </span>
                </div>
                <div className="flex justify-between items-center text-slate-600">
                  <span>Proposed New Status:</span>
                  <span className="font-bold text-blue-700 bg-blue-100 px-2 py-0.5 rounded">
                    {formatStatus(parseResult.proposedStatus)}
                  </span>
                </div>
                <div className="pt-2 text-[11px] text-slate-500 border-t border-slate-200/50">
                  <span className="font-semibold text-slate-700">Validation Note:</span>{" "}
                  {parseResult.validationMessage}
                </div>
              </div>
            </div>
          )}
        </div>

        {/* Footer actions */}
        <div className="p-4 bg-slate-50 border-t border-slate-200 flex items-center justify-between gap-3">
          <button
            onClick={handleClose}
            className="px-4 py-2.5 rounded-xl text-xs font-semibold text-slate-600 hover:bg-slate-200/60 transition-colors"
          >
            Cancel
          </button>
          <button
            onClick={handleConfirmSave}
            disabled={!parseResult?.validTransition || confirming}
            className="px-5 py-2.5 bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl text-xs font-bold shadow-md shadow-emerald-600/20 disabled:opacity-40 transition-all flex items-center gap-1.5"
          >
            {confirming ? (
              <>
                <RefreshCw className="w-3.5 h-3.5 animate-spin" />
                Saving Update...
              </>
            ) : (
              <>
                <CheckCircle2 className="w-4 h-4" />
                Confirm & Save Status
              </>
            )}
          </button>
        </div>
      </div>
    </div>
  );
};
