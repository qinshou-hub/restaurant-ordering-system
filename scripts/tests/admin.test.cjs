const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

function runtime(name, api = {}, auth = () => Promise.resolve({ id: 1, role: 2 }), wx = {}) {
  let page;
  vm.runInNewContext(
    fs.readFileSync(path.resolve(__dirname, '../../miniapp/pages/' + name + '/index.js'), 'utf8'),
    {
      require: (name) => (name.endsWith('/auth') ? { getAdminUser: auth } : api),
      Page: (definition) => {
        page = definition;
      },
      wx: Object.assign({ showToast() {} }, wx)
    }
  );
  page.setData = (update) => Object.assign(page.data, update);
  return page;
}
const empty = (page = 0) => ({ items: [], page, size: 20, total: 0, totalPages: 0 });
const tick = () => new Promise((resolve) => setImmediate(resolve));

test('身份校验失败，不发送任何用户或审计查询', async () => {
  let calls = 0;
  for (const name of ['admin-users', 'admin-audit']) {
    const page = runtime(
      name,
      {
        listUsers() {
          calls++;
        },
        actions() {
          calls++;
        }
      },
      () => Promise.reject({ message: '仅管理员' })
    );
    await page.onShow();
    assert.equal(page.data.ready, false);
    assert.equal(page.data.error, '仅管理员');
  }
  assert.equal(calls, 0);
});

test('管理员页面离开后，迟到的身份响应不能开启界面', async () => {
  for (const name of ['admin-home', 'admin-users', 'admin-audit']) {
    let resolve;
    let calls = 0;
    const page = runtime(
      name,
      {
        actions() {
          calls++;
          return [];
        }
      },
      () =>
        new Promise((done) => {
          resolve = done;
        })
    );
    const pending = page.onShow();
    page.onUnload();
    resolve({ id: 1, role: 2 });
    await pending;
    assert.equal(page.data.ready, false);
    assert.equal(calls, 0);
  }
});

test('不能修改自身角色，取消确认也不发授权请求', async () => {
  let calls = 0;
  let modal;
  const page = runtime(
    'admin-users',
    {
      updateRole() {
        calls++;
      }
    },
    undefined,
    {
      showModal(options) {
        modal = options;
      }
    }
  );
  page.data.selfId = 1;
  page.data.items = [
    { id: 1, role: 2 },
    { id: 2, role: 0, nickname: '测试用户' }
  ];
  page.openAssignment({ currentTarget: { dataset: { id: 1 } } });
  page.submitAssignment();
  assert.equal(modal, undefined);
  page.openAssignment({currentTarget:{dataset:{id:2}}});
  page.assignmentRole({detail:{value:'2'}});
  page.data.restaurants=[{id:1,name:'测试餐厅',status:1}];page.data.assignRestaurant=0;
  page.submitAssignment();
  assert.match(modal.content, /管理员可授权其他账号/);
  modal.success({ confirm: false });
  await tick();
  assert.equal(calls, 0);
});

test('授权失败保留错误信息，不被自动刷新清掉', async () => {
  const page = runtime(
    'admin-users',
    { updateRole: () => Promise.reject({ message: '权限已撤销' }) },
    undefined,
    {
      showModal(options) {
        options.success({ confirm: true });
      }
    }
  );
  page.data.selfId = 1;
  page.data.items = [{ id: 2, role: 0, nickname: '测试用户' }];
  page.openAssignment({currentTarget:{dataset:{id:2}}});
  page.assignmentRole({detail:{value:'1'}});
  page.data.restaurants=[{id:1,name:'测试餐厅',status:1}];page.data.assignRestaurant=0;
  page.submitAssignment();
  await tick();
  assert.equal(page.data.error, '权限已撤销');
  assert.equal(page.data.saving, false);
});

test('离开页面之后再确认授权，不能发送修改请求', async () => {
  let modal;
  let calls = 0;
  const page = runtime(
    'admin-users',
    {
      updateRole() {
        calls++;
      }
    },
    undefined,
    {
      showModal(options) {
        modal = options;
      }
    }
  );
  page.data.selfId = 1;
  page.data.items = [{ id: 2, role: 0, nickname: '测试用户' }];
  page.openAssignment({currentTarget:{dataset:{id:2}}});
  page.assignmentRole({detail:{value:'1'}});
  page.data.restaurants=[{id:1,name:'测试餐厅',status:1}];page.data.assignRestaurant=0;
  page.submitAssignment();
  page.onUnload();
  modal.success({ confirm: true });
  assert.equal(calls, 0);
});

test('审计快速切换筛选条件时，只接受最后一次响应', async () => {
  const pending = [];
  const page = runtime('admin-audit', {
    listLogs: (filters, page) => new Promise((resolve) => pending.push({ filters, page, resolve }))
  });
  page.data.ready = true;
  page.data.actorId = '1';
  const first = page.search();
  await Promise.resolve();
  page.data.actorId = '2';
  const second = page.search();
  await Promise.resolve();
  pending[1].resolve(Object.assign(empty(), { total: 2 }));
  await second;
  pending[0].resolve(Object.assign(empty(), { total: 1 }));
  await first;
  assert.equal(page.data.total, 2);
  assert.equal(pending[0].filters.actorId, '1');
  assert.equal(pending[1].filters.actorId, '2');
});

test('翻页使用已提交筛选，不悄悄使用尚未提交的输入', async () => {
  const ids = [];
  const page = runtime('admin-users', {
    listUsers(id) {
      ids.push(id);
      return Promise.resolve(empty());
    }
  });
  page.data.ready = true;
  page.data.userId = '10';
  await page.search();
  page.data.userId = '20';
  await page.load(1);
  assert.deepEqual(ids, ['10', '10']);
});

test('管理员参数校验与URL编码，拒绝非法或精度丢失的ID', () => {
  const mod = { exports: {} };
  const calls = [];
  vm.runInNewContext(
    fs.readFileSync(path.resolve(__dirname, '../../miniapp/utils/admin.js'), 'utf8'),
    {
      module: mod,
      require: () => ({
        request(options) {
          calls.push(options);
          return Promise.resolve({});
        }
      })
    }
  );
  const api = mod.exports;
  for (const id of ['-1', '0', '1&role=2', '1.1', '9007199254740993'])
    assert.throws(() => api.positiveId(id));
  assert.equal(api.positiveId(' 123 '), '123');
  assert.throws(() => api.listLogs({ from: '2026-10-23', to: '2026-10-22' }, 0));
  api.listLogs({ actorId: '12', action: '修改菜品', from: '', to: '' }, 0);
  assert.equal(calls.length, 1);
  assert.match(calls[0].url, /actorId=12/);
  assert.ok(calls[0].url.includes(encodeURIComponent('修改菜品')));
});
