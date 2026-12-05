import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  output: "standalone",
  allowedDevOrigins: ["127.0.0.1"],
  redirects: () => {
    return Promise.resolve([
      { source: "/watches/:path*", destination: "/towers/:path*", permanent: true },
      { source: "/admin/watches", destination: "/admin/towers", permanent: true },
    ]);
  },
};

export default nextConfig;
