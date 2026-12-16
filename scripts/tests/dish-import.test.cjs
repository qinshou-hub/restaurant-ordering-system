const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

function loadDishUtil(requestMock) {
  const source = fs.readFileSync(
    path.resolve(__dirname, '../../miniapp/utils/dish.js'),
    'utf8'
  );
  const mod = { exports: {} };
  vm.runInNewContext(source, {
    module: mod,
    exports: mod.exports,
    require: () => requestMock
  });
  return mod.exports;
}

test('菜品工具使用正确接口上传文件和下载模板', async () => {
  let uploadOptions;
  let downloadOptions;
  let removedPath;
  const util = loadDishUtil({
    request() {},
    upload(options) {
      uploadOptions = options;
      return Promise.resolve({ success: true, totalRows: 1 });
    },
    download(options) {
      downloadOptions = options;
      return Promise.resolve({ filePath: '/tmp/template.xlsx', fileName: '菜品导入模板.xlsx' });
    },
    removeTemporaryFile(filePath) {
      removedPath = filePath;
    }
  });

  const result = await util.importDishesFile('/tmp/dishes.xlsx');
  assert.equal(uploadOptions.url, '/api/dishes/manage/import');
  assert.equal(uploadOptions.filePath, '/tmp/dishes.xlsx');
  assert.equal(uploadOptions.name, 'file');
  assert.equal(result.success, true);

  const template = await util.downloadImportTemplate();
  assert.equal(downloadOptions.url, '/api/dishes/manage/import/template');
  assert.equal(downloadOptions.includeFileName, true);
  assert.equal(template.fileName, '菜品导入模板.xlsx');
  assert.equal(removedPath, undefined);
});

test('模板文件名不安全时拒绝打开并清理临时文件', async () => {
  let removedPath;
  const util = loadDishUtil({
    request() {},
    upload() {},
    download() {
      return Promise.resolve({ filePath: '/tmp/bad.txt', fileName: '../bad.txt' });
    },
    removeTemporaryFile(filePath) {
      removedPath = filePath;
    }
  });
  await assert.rejects(() => util.downloadImportTemplate(), /无法取得有效模板文件名/);
  assert.equal(removedPath, '/tmp/bad.txt');
});

function runtime(overrides = {}) {
  let page;
  const calls = [];
  const toasts = [];
  const opened = [];
  const api = {
    downloadImportTemplate() {
      calls.push('template');
      if (overrides.templateError) return Promise.reject(overrides.templateError);
      return Promise.resolve({ filePath: '/tmp/template.xlsx', fileName: '菜品导入模板.xlsx' });
    },
    importDishesFile(filePath) {
      calls.push('import:' + filePath);
      if (overrides.importError) return Promise.reject(overrides.importError);
      return Promise.resolve(
        overrides.importResult || {
          success: true,
          totalRows: 1,
          createdCategories: 0,
          createdDishes: 1,
          errors: []
        }
      );
    }
  };
  vm.runInNewContext(
    fs.readFileSync(require.resolve('../../miniapp/pages/merchant-dishes/index.js'), 'utf8'),
    {
      Page(value) {
        page = value;
      },
      require(name) {
        if (name.endsWith('/staff-layout')) return { update() {}, resize() {} };
        if (name.endsWith('/logger')) return { log() {}, error() {} };
        if (name.endsWith('/auth')) return { getToken: () => 'token' };
        if (name.endsWith('/dish')) return api;
        if (name.endsWith('/category')) return {};
        if (name.endsWith('/image')) return { buildImageUrl: value => value };
        if (name.endsWith('/ocr')) return { normalizeFillText: value => value };
        return {};
      },
      wx: {
        showToast(value) {
          toasts.push(value.title);
        },
        openDocument(value) {
          opened.push(value.filePath);
        },
        chooseMessageFile(options) {
          if (overrides.chooseError) return options.fail(overrides.chooseError);
          options.success(
            overrides.chooseResult || {
              tempFiles: [{ path: '/tmp/dishes.xlsx', name: '菜品.xlsx', size: 1024 }]
            }
          );
        }
      }
    }
  );
  page.setData = update => Object.assign(page.data, update);
  return { page, calls, toasts, opened };
}

test('批量导入弹窗可下载模板并打开', async () => {
  const { page, calls, opened } = runtime();
  page.openDishImport();
  assert.equal(page.data.dishImportVisible, true);
  await page.downloadDishImportTemplate();
  assert.deepEqual(calls, ['template']);
  assert.deepEqual(opened, ['/tmp/template.xlsx']);
  assert.equal(page.data.dishImportDownloading, false);
  assert.equal(page.data.dishImportError, '');
});

test('选择非 xlsx 或超过 5MB 的文件不会发起导入', async () => {
  const invalidName = runtime({
    chooseResult: { tempFiles: [{ path: '/tmp/a.xls', name: 'a.xls', size: 100 }] }
  });
  await invalidName.page.chooseDishImportFile();
  assert.equal(invalidName.calls.length, 0);
  assert.equal(invalidName.page.data.dishImportError, '请选择.xlsx格式的Excel文件');

  const oversized = runtime({
    chooseResult: {
      tempFiles: [{ path: '/tmp/a.xlsx', name: 'a.xlsx', size: 5 * 1024 * 1024 + 1 }]
    }
  });
  await oversized.page.chooseDishImportFile();
  assert.equal(oversized.calls.length, 0);
  assert.equal(oversized.page.data.dishImportError, '导入文件不能超过5MB');
});

test('导入失败时展示逐行错误且不刷新菜品列表', async () => {
  const { page, calls } = runtime({
    importResult: {
      success: false,
      totalRows: 3,
      createdCategories: 0,
      createdDishes: 0,
      errors: [
        { row: 2, column: '价格', message: '菜品价格必须是有效数字' },
        { row: 3, column: '菜品名称', message: '菜品名称不能为空' }
      ]
    }
  });
  let reloaded = false;
  page.loadDataOnly = () => {
    reloaded = true;
  };
  await page.chooseDishImportFile();
  assert.deepEqual(calls, ['import:/tmp/dishes.xlsx']);
  assert.equal(page.data.dishImportLoading, false);
  assert.equal(page.data.dishImportResult.success, false);
  assert.equal(page.data.dishImportResult.errors.length, 2);
  assert.equal(page.data.dishImportResult.errors[0].row, 2);
  assert.equal(page.data.dishImportResult.errors[0].key, 0);
  assert.equal(reloaded, false);
});

test('导入成功后提示并刷新列表，网络失败时显示错误信息', async () => {
  const success = runtime();
  let reloaded = false;
  success.page.loadDataOnly = () => {
    reloaded = true;
  };
  await success.page.chooseDishImportFile();
  assert.equal(success.page.data.dishImportResult.success, true);
  assert.equal(reloaded, true);
  assert.equal(success.toasts.at(-1), '导入成功');

  const failed = runtime({ importError: new Error('菜品导入请求中断，请检查网络后重试') });
  await failed.page.chooseDishImportFile();
  assert.equal(failed.page.data.dishImportLoading, false);
  assert.equal(failed.page.data.dishImportError, '菜品导入请求中断，请检查网络后重试');
});

test('模板下载失败时保留弹窗并显示错误', async () => {
  const { page, opened } = runtime({ templateError: new Error('模板下载失败') });
  await page.downloadDishImportTemplate();
  assert.equal(page.data.dishImportDownloading, false);
  assert.equal(page.data.dishImportError, '模板下载失败');
  assert.deepEqual(opened, []);
});
