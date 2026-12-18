import fs from "node:fs";
import path from "node:path";
import react from "@vitejs/plugin-react";
import { defineConfig, type Plugin } from "vite";

const safeName = (value: string) => /^[\w.-]+$/.test(value);

const mediaApi = (): Plugin => ({
  name: "media-api",
  configureServer(server) {
    server.middlewares.use(async (req, res, next) => {
      if (req.method !== "POST" || req.url !== "/api/save") {
        next();
        return;
      }

      const name = req.headers["x-filename"];
      if (typeof name !== "string" || !safeName(name)) {
        res.statusCode = 400;
        res.end("bad filename");
        return;
      }

      const chunks: Buffer[] = [];
      for await (const chunk of req) {
        chunks.push(Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk));
      }

      const dir = path.join(process.cwd(), "public", "media");
      fs.mkdirSync(dir, { recursive: true });
      fs.writeFileSync(path.join(dir, name), Buffer.concat(chunks));
      res.setHeader("content-type", "application/json");
      res.end(JSON.stringify({ ok: true, url: `/media/${name}` }));
    });
  },
});

export default defineConfig({
  plugins: [react(), mediaApi()],
  server: {
    port: 5173,
    strictPort: true,
    host: true,
  },
});
