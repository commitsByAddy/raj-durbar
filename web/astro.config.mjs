// @ts-check
import { defineConfig } from 'astro/config';
import react from '@astrojs/react';

// Static build, one folder per page (menu/index.html). CloudFront rewrites
// /menu to /menu/index.html and serves 404.html for missing pages (HLD 2.1).
export default defineConfig({
  site: 'https://rajdurbar.co.uk',
  output: 'static',
  trailingSlash: 'ignore',
  build: {
    format: 'directory',
    // Hashed assets get long cache headers on upload.
    assets: '_astro',
  },
  integrations: [react()],
  // Astro adds a <meta> Content-Security-Policy to each page. It contains a
  // hash for each inline script and style on the page, so that only these run.
  // CloudFront sends the other CSP rules as a header (infra/modules/web).
  // Both policies apply. Thus, the header must also allow inline scripts.
  // The page policy has style-src hashes and no 'unsafe-inline', so style=""
  // attributes and el.setAttribute('style', ...) are blocked. Use classes.
  // CI (scripts/check-csp.mjs) fails if a built page has no <meta> CSP.
  security: {
    csp: true,
  },
});
