const escapeCsvCell = (value) => {
  if (value === null || value === undefined) return '""';
  let str = String(value).replace(/\r/g, " ").replace(/\n/g, " ");
  if (str.length > 0 && ["=", "+", "-", "@", "\t", "\r"].includes(str[0])) {
    str = `'${str}`;
  }
  return `"${str.replace(/"/g, '""')}"`;
};

const triggerDownload = (blobOrUrl, filename) => {
  const isStringUrl = typeof blobOrUrl === "string";
  const url = isStringUrl ? blobOrUrl : URL.createObjectURL(blobOrUrl);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  if (!isStringUrl) {
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }
};

export const exportAnalyticsCsv = ({ filename, columns, rows }) => {
  if (!columns || !columns.length) return false;
  const header = columns.map((col) => escapeCsvCell(col.label)).join(",");
  const lines = (rows || []).map((row) =>
    columns.map((col) => {
      const raw = typeof col.getValue === "function" ? col.getValue(row) : row?.[col.key];
      return escapeCsvCell(raw ?? "");
    }).join(",")
  );
  const csvContent = [header, ...lines].join("\n");
  const blob = new Blob(["\uFEFF" + csvContent], { type: "text/csv;charset=utf-8;" });
  triggerDownload(blob, filename || "fleetops-analytics.csv");
  return true;
};

export const exportChartAsPng = async ({ containerEl, title, subtitle, filename }) => {
  if (!containerEl) return false;
  const svg = containerEl.querySelector("svg.recharts-surface") || containerEl.querySelector("svg");
  if (!svg) return false;

  const rect = svg.getBoundingClientRect();
  const svgWidth = Math.max(Math.round(rect.width) || 960, 640);
  const svgHeight = Math.max(Math.round(rect.height) || 420, 320);

  const clonedSvg = svg.cloneNode(true);
  clonedSvg.setAttribute("xmlns", "http://www.w3.org/2000/svg");
  clonedSvg.setAttribute("width", String(svgWidth));
  clonedSvg.setAttribute("height", String(svgHeight));

  const serializer = new XMLSerializer();
  const svgString = serializer.serializeToString(clonedSvg);
  const svgBlob = new Blob([svgString], { type: "image/svg+xml;charset=utf-8" });
  const svgUrl = URL.createObjectURL(svgBlob);

  return new Promise((resolve) => {
    const img = new Image();
    img.onload = () => {
      try {
        const padding = 32;
        const headerHeight = 64;
        const scale = 2;
        const canvas = document.createElement("canvas");
        canvas.width = (svgWidth + padding * 2) * scale;
        canvas.height = (svgHeight + headerHeight + padding * 2) * scale;
        const ctx = canvas.getContext("2d");
        if (!ctx) {
          URL.revokeObjectURL(svgUrl);
          resolve(false);
          return;
        }
        ctx.scale(scale, scale);
        ctx.fillStyle = "#FFFFFF";
        ctx.fillRect(0, 0, svgWidth + padding * 2, svgHeight + headerHeight + padding * 2);

        ctx.fillStyle = "#0F172A";
        ctx.font = "bold 18px Inter, system-ui, sans-serif";
        ctx.fillText(title || "FleetOps Analytics", padding, padding + 20);

        if (subtitle) {
          ctx.fillStyle = "#64748B";
          ctx.font = "12px Inter, system-ui, sans-serif";
          ctx.fillText(subtitle, padding, padding + 42);
        }

        ctx.drawImage(img, padding, padding + headerHeight, svgWidth, svgHeight);
        const pngDataUrl = canvas.toDataURL("image/png");
        triggerDownload(pngDataUrl, filename || "fleetops-chart.png");
        URL.revokeObjectURL(svgUrl);
        resolve(true);
      } catch {
        URL.revokeObjectURL(svgUrl);
        resolve(false);
      }
    };
    img.onerror = () => {
      URL.revokeObjectURL(svgUrl);
      resolve(false);
    };
    img.src = svgUrl;
  });
};

export const printAnalyticsView = () => {
  if (typeof window !== "undefined" && typeof window.print === "function") {
    window.print();
    return true;
  }
  return false;
};
