const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const read = p => fs.readFileSync(path.join(__dirname, '../../miniapp', p), 'utf8');

test('分类编辑器保持独立滚动内容、固定操作区和原有提交入口', () => {
  const view = read('pages/merchant-categories/index.wxml');
  assert.match(view, /category-editor-scroll/);
  assert.match(view, /ui-editor-close[\s\S]*?bindtap="closeForm"/);
  assert.match(view, /<\/scroll-view>\s*<view class="form-actions">/);
  assert.match(view, /bindtap="submitForm"/);
  assert.match(read('pages/merchant-categories/index.wxss'), /category-editor button\.submit-form-button/);
});

test('堂食账单分区展示金额，查询卡片与排行保留不同网格', () => {
  const view = read('pages/merchant-dining/index.wxml');
  assert.match(view, /bill-summary/);
  for (const field of ['pendingText', 'totalText', 'paidText']) assert.ok(view.includes('selected.' + field));
  assert.match(view, /permissions\.RECEIVE/);
  assert.match(read('pages/merchant-dining-report/index.wxml'), /analytics-results/);
  assert.match(read('pages/merchant-dining-report/index.wxml'), /bill-results/);
});

test('后厨筛选具备当前栏目视觉反馈，顾客扫码入口保持原流程', () => {
  assert.match(read('pages/staff-kitchen/index.wxml'), /tab === 'MAKING' \? 'active'/);
  assert.match(read('pages/dining/index.wxml'), /class="primary scan-entry"[\s\S]*?bindtap="scanTable"/);
  assert.match(read('app.wxss'), /styles\/ui-polish.wxss/);
});
