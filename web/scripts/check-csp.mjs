// The CloudFront CSP header allows inline scripts (infra/modules/web). Only the
// <meta> CSP that Astro adds to each page limits them to known hashes. Fail the
// build if a page has no such <meta>, or if a script or style comes before it
// (a <meta> CSP applies only to the content after it).
import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const dist = fileURLToPath(new URL('../dist/', import.meta.url));

const htmlFiles = (dir) =>
  readdirSync(dir, { withFileTypes: true }).flatMap((e) =>
    e.isDirectory() ? htmlFiles(join(dir, e.name)) : e.name.endsWith('.html') ? [join(dir, e.name)] : [],
  );

const files = htmlFiles(dist);
const bad = files.filter((file) => {
  const html = readFileSync(file, 'utf8').toLowerCase();
  const meta = html.search(/<meta http-equiv="content-security-policy"[^>]*script-src[^>]*'sha256-/);
  const first = Math.min(...['<script', '<style'].map((t) => html.indexOf(t)).filter((i) => i >= 0), Infinity);
  return meta < 0 || meta > first;
});

if (files.length === 0 || bad.length > 0) {
  console.error(files.length === 0 ? 'No HTML pages found in dist/.' : `No <meta> CSP before the first script or style:\n${bad.join('\n')}`);
  process.exit(1);
}
console.log(`<meta> CSP OK on ${files.length} pages.`);
