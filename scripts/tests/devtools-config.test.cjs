const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const root = path.resolve(__dirname, '../../miniapp');

test('开发配置固定基础库，并关闭热重载和接口调试注入', () => {
  const shared = JSON.parse(fs.readFileSync(path.join(root, 'project.config.json'), 'utf8'));
  assert.equal(shared.libVersion, '3.17.0');
  assert.equal(shared.setting.compileHotReLoad, false);
  assert.equal(shared.setting.useApiHook, false);
  // 私有配置不进入版本库；存在时检查实际生效的覆盖项。
  const localPath = path.join(root, 'project.private.config.json');
  if (fs.existsSync(localPath)) {
    const local = JSON.parse(fs.readFileSync(localPath, 'utf8'));
    const effective = { ...shared.setting, ...local.setting };
    assert.equal(local.libVersion || shared.libVersion, shared.libVersion);
    assert.equal(effective.compileHotReLoad, false);
    assert.equal(effective.useApiHook, false);
  }
});
