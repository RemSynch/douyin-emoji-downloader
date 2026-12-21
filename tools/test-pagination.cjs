const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

const responses = [
  { status_code: 0, custom_sticker_page_list: { resources: [], has_more: 1, next_cursor: '123' } },
  { status_code: 0, custom_sticker_page_list: { resources: [] }, has_more: 0, next_cursor: 0 },
  { status_code: 0, custom_sticker_page_list: { resources: [] } },
  { status_code: 0, custom_sticker_page_list: { resources: [], is_completed: false, next_cursor: 79, total_counts: 562 } },
  { status_code: 0, custom_sticker_page_list: { resources: [], is_completed: true, next_cursor: 562 } },
];
const cursors = [];
const window = {
  AbogusLib: { signParams(params) { cursors.push(params.custom_cursor); return { searchParams: new URLSearchParams(params), aBogus: 'test' }; } },
};
const context = { window, location: { origin: 'https://www.douyin.com' }, navigator: { userAgent: 'test' },
  fetch: async () => ({ status: 200, text: async () => JSON.stringify(responses.shift()) }),
};
vm.runInNewContext(fs.readFileSync(path.join(__dirname, '../app/src/main/assets/web/douyin_bridge.js'), 'utf8'), context);
(async () => {
  const first = JSON.parse(await window.__douyinBridge.fetchFavorites('0'));
  const second = JSON.parse(await window.__douyinBridge.fetchFavorites(first.nextCursor));
  assert.equal(first.hasMore, true);
  assert.equal(first.nextCursor, '123');
  assert.equal(second.hasMore, false);
  const unknown = JSON.parse(await window.__douyinBridge.fetchFavorites('0'));
  assert.equal(unknown.hasMore, null);
  const actualFirst = JSON.parse(await window.__douyinBridge.fetchFavorites('0'));
  assert.equal(actualFirst.hasMore, true);
  assert.equal(actualFirst.nextCursor, '79');
  const actualLast = JSON.parse(await window.__douyinBridge.fetchFavorites(actualFirst.nextCursor));
  assert.equal(actualLast.hasMore, false);
  assert.deepEqual(cursors, ['0', '123', '0', '0', '79']);
  console.log('Pagination bridge tests passed');
})().catch(error => { console.error(error); process.exitCode = 1; });
