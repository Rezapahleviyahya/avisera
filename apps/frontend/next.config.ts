import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // Gzip would buffer the streamed chat reply.
  compress: false,
  // The default 30 s is too short while a local model loads.
  experimental: { proxyTimeout: 300_000 },
  async rewrites() {
    const backend = process.env.BACKEND_URL ?? "http://127.0.0.1:8080";
    return [{ source: "/api/:path*", destination: `${backend}/api/:path*` }];
  },
  cacheComponents: true,
  partialPrefetching: true,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
