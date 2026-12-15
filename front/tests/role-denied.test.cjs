const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const ts = require('typescript');
const vm = require('node:vm');

const source = fs.readFileSync(path.join(__dirname, '../src/app/core/auth.ts'), 'utf8');
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, experimentalDecorators: true },
});
const noop = () => undefined;
const exportsForTest = {};
vm.runInNewContext(outputText, {
  exports: exportsForTest,
  require: () => new Proxy({}, { get: (_t, name) => (name === 'Injectable' ? () => (target) => target : noop) }),
  URL, URLSearchParams,
});
const { endsSession } = exportsForTest;

test('un rechazo por rol no saca a la persona de TaskTracker', () => {
  assert.equal(endsSession(403, 'role'), false);
});

test('sesión vencida o desactivada (401) sí se cierra', () => {
  assert.equal(endsSession(401, null), true);
  assert.equal(endsSession(401, 'role'), true);
});

test('otros errores no tocan la sesión', () => {
  for (const status of [400, 403, 404, 409, 500, 503]) assert.equal(endsSession(status, null), false, String(status));
});
