/** 无需微信运行时：检查全部 JS/JSON 语法，以及 WXML 事件与页面方法是否对应。 */
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const root = path.resolve(__dirname, '../miniapp');
let checked = 0;
let bindings = 0;

function visit(directory) {
  for (const entry of fs.readdirSync(directory, { withFileTypes: true })) {
    if (entry.name.startsWith('.')) continue;
    const file = path.join(directory, entry.name);
    if (entry.isDirectory()) {
      visit(file);
      continue;
    }
    if (!/\.(js|json)$/.test(file)) continue;
    const source = fs.readFileSync(file, 'utf8');
    if (file.endsWith('.json')) JSON.parse(source);
    else {
      new vm.Script(source, { filename: file });
      const template = file.replace(/\.js$/, '.wxml');
      if (fs.existsSync(template)) {
        let definition;
        const capture = (value) => {
          definition = value;
        };
        // 仅读取页面声明；事件和生命周期不会执行，也不发送任何网络请求。
        vm.runInNewContext(source, { require: () => ({}), Page: capture, Component: capture });
        const methods = definition && (definition.methods || definition);
        if (!methods) throw new Error('无法读取页面声明：' + file);
        const events = fs
          .readFileSync(template, 'utf8')
          .matchAll(/(?:bind|catch):?[\w-]+\s*=\s*"([A-Za-z_$][\w$]*)"/g);
        for (const match of events) {
          if (typeof methods[match[1]] !== 'function')
            throw new Error(file + ' 缺少事件处理方法：' + match[1]);
          bindings++;
        }
      }
    }
    checked++;
  }
}
visit(root);
console.log(`小程序检查通过：${checked} 个 JS/JSON 文件，${bindings} 个事件绑定。`);
