const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const ocr = require('../../miniapp/utils/ocr');

// 使用固定识别结果验证界面交互；严禁调用真实 OCR、上传或创建菜品。
function runtime(windowInfo = { windowWidth: 375, windowHeight: 667 }) {
  let page;
  const notifications = [];
  vm.runInNewContext(fs.readFileSync(require.resolve('../../miniapp/pages/merchant-dishes/index.js'), 'utf8'), {
    Page: value => { page = value; },
    require: name => {
      if (name.endsWith('/ocr')) return ocr;
      if (name.endsWith('/dish')) return { recognizeDishText() { throw new Error('测试不允许调用云端 OCR'); } };
      return { log() {}, error() {} };
    },
    wx: {
      showToast: value => notifications.push(value.title),
      getSystemInfoSync: () => windowInfo,
      chooseMedia() { throw new Error('测试不允许选择或上传真实图片'); }
    }
  });
  page.setData = update => {
    for (const [key, value] of Object.entries(update)) {
      const keys = key.split('.');
      let target = page.data;
      for (const segment of keys.slice(0, -1)) target = target[segment];
      target[keys.at(-1)] = value;
    }
  };
  page.data.formVisible = true;
  page.data.categories = [{ id: 3, name: '川菜' }];
  page.data.ocrImagePath = '/test/fixture-only.png';
  page.data.ocrScanCompleted = true;
  page.data.ocrBlocks = [{ index: 0, text: '宫保鸡\n丁', matchedCategoryIndex: -1 }];
  page.data.ocrFallbackBlocks = [{ index: 1, text: '川菜', matchedCategoryIndex: 0 }];
  return { page, notifications };
}
const event = (blockIndex, field) => ({ currentTarget: { dataset: { blockIndex, field } } });

test('图片点选保留完整预览文字，填入名称时规范化硬换行并退出放大界面', () => {
  const { page, notifications } = runtime();
  page.selectOcrBlock(event(0));
  assert.equal(page.data.ocrSelectedText, '宫保鸡\n丁');
  assert.equal(page.data.ocrSelectedBlockIndex, 0);
  page.openOcrZoom();
  assert.equal(page.data.ocrZoomVisible, true);
  page.fillOcrField(event(0, 'name'));
  assert.equal(page.data.formData.name, '宫保鸡丁');
  assert.equal(page.data.ocrZoomVisible, false);
  assert.equal(notifications.at(-1), '已填入表单');
});

test('简述和详细描述仍追加到原内容，保留长度限制', () => {
  const { page } = runtime();
  page.data.formData.description = '鸡肉鲜嫩';
  page.fillOcrField(event(0, 'description'));
  assert.equal(page.data.formData.description, '鸡肉鲜嫩\n宫保鸡丁');
  page.data.ocrBlocks[0].text = '长'.repeat(11000);
  page.fillOcrField(event(0, 'description'));
  page.fillOcrField(event(0, 'detailDescription'));
  assert.equal(page.data.formData.description.length, 500);
  assert.equal(page.data.formData.detailDescription.length, 10000);
});

test('无坐标文字仍可选择匹配分类；无效点选与未知填入字段不改表单', () => {
  const { page } = runtime();
  page.selectOcrBlock(event(1));
  assert.equal(page.data.ocrSelectedCategoryIndex, 0);
  page.fillOcrField(event(1, 'category'));
  assert.equal(page.data.formData.categoryId, 3);
  assert.equal(page.data.formCategoryIndex, 0);
  const before = JSON.stringify(page.data.formData);
  page.selectOcrBlock(event(999));
  page.fillOcrField(event(999, 'name'));
  page.fillOcrField(event(0, 'unknown'));
  assert.equal(JSON.stringify(page.data.formData), before);
});

test('缩放仍限制在100%至300%，清除识别结果不清除已填入的菜品信息', () => {
  const { page } = runtime();
  page.openOcrZoom();
  assert.equal(page.data.ocrZoomScaleText, '180%');
  page.changeOcrZoom({ currentTarget: { dataset: { delta: 20 } } });
  assert.equal(page.data.ocrZoomScaleText, '300%');
  assert.equal(page.data.ocrZoomWidth, 1125);
  page.changeOcrZoom({ currentTarget: { dataset: { delta: -20 } } });
  assert.equal(page.data.ocrZoomScaleText, '100%');
  page.fillOcrField(event(0, 'name'));
  page.clearOcrBlocks();
  assert.equal(page.data.ocrImagePath, '');
  assert.equal(page.data.ocrSelectedText, '');
  assert.equal(page.data.ocrBlocks.length, 0);
  assert.equal(page.data.ocrFallbackBlocks.length, 0);
  assert.equal(page.data.ocrZoomVisible, false);
  assert.equal(page.data.formData.name, '宫保鸡丁');
});

test('再次点击同一文字框可取消选中，索引0首次点选不被当成取消', () => {
  const { page } = runtime();
  page.data.formData.name = '已填写菜品';
  page.selectOcrBlock(event(0));
  assert.equal(page.data.ocrSelectedBlockIndex, 0);
  assert.equal(page.data.ocrSelectedText, '宫保鸡\n丁');
  page.selectOcrBlock(event('0'));
  assert.equal(page.data.ocrSelectedBlockIndex, null);
  assert.equal(page.data.ocrSelectedText, '');
  assert.equal(page.data.ocrSelectedCategoryIndex, -1);
  assert.equal(page.data.formData.name, '已填写菜品');
  assert.equal(page.data.ocrImagePath, '/test/fixture-only.png');
  assert.equal(page.data.ocrBlocks.length, 1);
  page.selectOcrBlock(event(0));
  assert.equal(page.data.ocrSelectedBlockIndex, 0);
});

test('放大界面和无坐标文字也支持取消，取消不关闭放大或回滚已填入内容', () => {
  const { page } = runtime();
  page.openOcrZoom();
  page.selectOcrBlock(event(1));
  assert.equal(page.data.ocrSelectedCategoryIndex, 0);
  page.fillOcrField(event(1, 'category'));
  page.openOcrZoom();
  page.selectOcrBlock(event(1));
  assert.equal(page.data.ocrSelectedBlockIndex, null);
  assert.equal(page.data.ocrSelectedCategoryIndex, -1);
  assert.equal(page.data.ocrSelectedText, '');
  assert.equal(page.data.ocrZoomVisible, true);
  assert.equal(page.data.formData.categoryId, 3);
});

test('点击其他文字框直接切换，不会因为文字相同而误取消', () => {
  const { page } = runtime();
  page.data.ocrFallbackBlocks[0].text = page.data.ocrBlocks[0].text;
  page.selectOcrBlock(event(0));
  page.selectOcrBlock(event(1));
  assert.equal(page.data.ocrSelectedBlockIndex, 1);
  assert.equal(page.data.ocrSelectedCategoryIndex, 0);
  page.selectOcrBlock(event(999));
  assert.equal(page.data.ocrSelectedBlockIndex, 1);
});

test('文字框字号调小后，放大缩小时按相同比例计算', () => {
  const { page } = runtime();
  page.openOcrZoom();
  assert.equal(page.data.ocrZoomFontSize, 12.6);
  page.changeOcrZoom({ currentTarget: { dataset: { delta: 20 } } });
  assert.equal(page.data.ocrZoomFontSize, 21);
  page.changeOcrZoom({ currentTarget: { dataset: { delta: -20 } } });
  assert.equal(page.data.ocrZoomFontSize, 7);
});

test('横屏按左侧图片视口放大并增大字体，选中与取消不改变图片尺寸', () => {
  for (const width of [667, 1000, 1600]) {
    const { page } = runtime({ windowWidth: width, windowHeight: 375 });
    page.data.staffWide = true;
    const viewport = width - Math.min(360, Math.max(240, width * .32));
    page.openOcrZoom();
    assert.equal(page.data.ocrZoomScaleText, '140%');
    assert.equal(page.data.ocrZoomFontSize, 16.8);
    assert.equal(page.data.ocrZoomWidth, Math.round(viewport * 1.4));
    page.selectOcrBlock(event(0));
    page.selectOcrBlock(event(0));
    assert.equal(page.data.ocrZoomWidth, Math.round(viewport * 1.4));
    page.changeOcrZoom({ currentTarget: { dataset: { delta: -20 } } });
    assert.equal(page.data.ocrZoomFontSize, 12);
    assert.equal(page.data.ocrZoomWidth, Math.round(viewport));
    assert.equal(page.data.ocrZoomVisible, true);
  }
});

test('长段落限制在识别区域宽高内，越界坐标裁切，完整识别内容仍保留', () => {
  const text = '很长的菜品详细介绍'.repeat(50);
  const blocks = ocr.normalizeBlocks([
    { text, x: 90, y: 90, width: 30, height: 20 },
    { text: '无坐标', x: null, y: null, width: 10, height: 10 }
  ], { width: 100, height: 100 }, []);
  assert.equal(blocks[0].overlayStyle, 'left:90%;top:90%;width:10%;height:10%;');
  assert.doesNotMatch(blocks[0].overlayStyle, /min-height/);
  assert.equal(blocks[0].text, text);
  assert.equal(blocks[0].overlayText, text);
  assert.equal(blocks[1].hasBounds, false);
  assert.equal(blocks[1].overlayStyle, '');
  const css = fs.readFileSync(require.resolve('../../miniapp/styles/dish-ocr.wxss'), 'utf8');
  const region = css.match(/\.ocr-region\s*\{([^}]+)\}/)[1];
  assert.match(region, /overflow:\s*hidden/);
  assert.match(region, /font-size:\s*calc\(var\(--staff-unit\) \* 14\)/);
  const selected = css.match(/\.ocr-region-selected\s*\{([^}]+)\}/)[1];
  assert.doesNotMatch(selected, /(?:^|;)\s*(?:height|width|font-size|padding|border-width|border)\s*:/);
});
