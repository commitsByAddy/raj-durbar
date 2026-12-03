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
});
