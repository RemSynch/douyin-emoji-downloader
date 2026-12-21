import { readFile, writeFile, mkdir } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { build } from 'esbuild';

const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, '../..');
const sourcePath = resolve(here, 'node_modules/abogus/dist/index.js');
const outputPath = resolve(root, 'app/src/main/assets/web/abogus.js');

// The published ESM bundle references Node's Buffer in one helper. Browsers
// have TextEncoder, so replace that single call while bundling for WebView.
let source = await readFile(sourcePath, 'utf8');
source = source.replaceAll('Buffer.from(n,"utf8")', '(new TextEncoder().encode(n))');
await writeFile(resolve(here, '.abogus.browser.js'), source);

const result = await build({
  entryPoints: [resolve(here, '.abogus.browser.js')],
  bundle: true,
  format: 'iife',
  globalName: 'AbogusLib',
  platform: 'browser',
  target: ['chrome100'],
  minify: true,
  legalComments: 'none',
  write: false,
});

const banner = `/*! abogus 2.1.1 (MIT) — https://github.com/sobird/abogus */\n`;
await mkdir(dirname(outputPath), { recursive: true });
await writeFile(outputPath, banner + result.outputFiles[0].text);
console.log(`built ${outputPath} (${(result.outputFiles[0].contents.length / 1024).toFixed(1)} KiB)`);
