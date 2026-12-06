import { Modal } from "./Modal";
import { AlertTriangle, AlertCircle, Info } from "lucide-react";

export const ConfirmModal = ({
  isOpen,
  onClose,
  onConfirm,
  title,
  message,
  confirmText = "Confirm",
  cancelText = "Cancel",
  variant = "danger",
  isLoading = false
}) => {
  const getIcon = () => {
    switch (variant) {
      case "danger":
        return <AlertCircle className="w-6 h-6 text-rose-600" />;
      case "warning":
        return <AlertTriangle className="w-6 h-6 text-amber-600" />;
      default:
        return <Info className="w-6 h-6 text-blue-600" />;
    }
  };

  const getButtonClass = () => {
    switch (variant) {
      case "danger":
        return "bg-rose-600 hover:bg-rose-700 text-white focus:ring-rose-500";
      case "warning":
        return "bg-amber-600 hover:bg-amber-700 text-white focus:ring-amber-500";
      default:
        return "bg-primary hover:bg-primary-dark text-white focus:ring-primary";
    }
  };

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      maxWidth="sm"
      footer={
        <>
          <button
            type="button"
            onClick={onClose}
            disabled={isLoading}
            className="px-4 py-2.5 min-h-[42px] text-sm font-medium text-slate-700 hover:bg-slate-100 rounded-lg transition-colors border border-slate-200"
          >
            {cancelText}
          </button>
          <button
            type="button"
            onClick={onConfirm}
            disabled={isLoading}
            className={`px-4 py-2.5 min-h-[42px] text-sm font-medium rounded-lg shadow-sm transition-colors flex items-center justify-center min-w-[90px] ${getButtonClass()}`}
          >
            {isLoading ? (
              <span className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
            ) : (
              confirmText
            )}
          </button>
        </>
      }
    >
      <div className="flex items-start space-x-3.5 pt-1">
        <div className="p-2.5 rounded-full bg-slate-100 shrink-0">{getIcon()}</div>
        <div className="min-w-0 flex-1">
          <h4 className="text-base font-semibold text-slate-900 break-words">{title}</h4>
          <p className="mt-1 text-sm text-slate-500 leading-relaxed break-words">{message}</p>
        </div>
      </div>
    </Modal>
  );
};
