/** 无需微信运行时：检查全部 JS/JSON 语法，以及 WXML 事件与页面方法是否对应。 */
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const root = path.resolve(__dirname, '../miniapp');
let checked = 0;
let bindings = 0;
let templates = 0;

function visit(directory) {
  for (const entry of fs.readdirSync(directory, { withFileTypes: true })) {
    if (entry.name.startsWith('.')) continue;
    const file = path.join(directory, entry.name);
    if (entry.isDirectory()) {
      visit(file);
      continue;
    }
    if (file.endsWith('.wxml')) {
      const templateSource = fs.readFileSync(file, 'utf8');
      // WXML 的 {{ }} 内是表达式，不能用 HTML 实体转义运算符。
      // 仅检查表达式内的实体，普通展示文字仍可使用 HTML 实体。
      for (const match of templateSource.matchAll(/\{\{([\s\S]*?)\}\}/g)) {
        if (/&(?:amp|lt|gt|quot|apos|#\d+|#x[\da-f]+);/i.test(match[1])) {
          throw new Error(file + ' 的 WXML 表达式含 HTML 转义实体，请直接使用表达式运算符');
        }
      }
      templates++;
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
        const declarationDependency = (name) => {
          if (name !== '../../utils/merchant-workbench') return {};
          const mod = { exports: {} };
          vm.runInNewContext(fs.readFileSync(path.join(root, 'utils/merchant-workbench.js'), 'utf8'),
            { module: mod, require: () => ({}) });
          return mod.exports;
        };
        vm.runInNewContext(source, { require: declarationDependency, Page: capture, Component: capture });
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
console.log(`小程序静态检查通过：${checked} 个 JS/JSON 文件，${templates} 个 WXML 模板，${bindings} 个事件绑定（不替代微信编译器）。`);
