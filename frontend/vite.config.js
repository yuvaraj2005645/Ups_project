import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    host: true
  },
  build: {
    rollupOptions: {
      output: {
        manualChunks(id) {
          const normId = id.replace(/\\/g, "/");
          if (!normId.includes("node_modules/")) return;
          if (normId.includes("recharts") || normId.includes("d3-")) {
            return "vendor-charts";
          }
          if (normId.includes("leaflet")) {
            return "vendor-maps";
          }
          if (normId.includes("lucide-react")) {
            return "vendor-icons";
          }
          if (
            normId.includes("react-router") ||
            normId.includes("react-dom") ||
            normId.includes("node_modules/react/")
          ) {
            return "vendor-react";
          }
        }
      }
    }
  }
});
