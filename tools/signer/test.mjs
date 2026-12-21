import { readFile } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import vm from 'node:vm';

const here = dirname(fileURLToPath(import.meta.url));
const code = await readFile(resolve(here, '../../app/src/main/assets/web/abogus.js'), 'utf8');

// Browser-like context: no Node Buffer global, matching a WebView page.
const context = {
  TextEncoder,
  TextDecoder,
  URLSearchParams,
  Math,
  Date,
  crypto: globalThis.crypto,
  navigator: {
    userAgent:
      'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 ' +
      '(KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36',
  },
};
vm.createContext(context);
vm.runInContext(code, context);

if (!context.AbogusLib || typeof context.AbogusLib.signParams !== 'function') {
  throw new Error('AbogusLib.signParams is missing');
}

const result = context.AbogusLib.signParams(
  {
    device_platform: 'webapp',
    aid: '1128',
    scenes: 'CUSTOM_STICKER_PAGE',
    custom_cursor: '0',
    custom_page_size: '100',
    msToken: '',
  },
  {
    url: 'https://www.douyin.com/aweme/v1/web/im/resource/list/aggregation',
    userAgent: context.navigator.userAgent,
  },
);

if (!result.aBogus || result.aBogus.length < 100) {
  throw new Error(`Unexpected a_bogus output: ${result.aBogus}`);
}
if (!result.searchParams.toString().includes('scenes=CUSTOM_STICKER_PAGE')) {
  throw new Error('Signed query is missing sticker parameters');
}

console.log(`abogus smoke test passed (a_bogus length ${result.aBogus.length})`);
