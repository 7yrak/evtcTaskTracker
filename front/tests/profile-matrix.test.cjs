const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const ts = require('typescript');
const vm = require('node:vm');

const source = fs.readFileSync(path.join(__dirname, '../src/app/models/profile.model.ts'), 'utf8');
const { outputText } = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } });
const mod = { exports: {} };
vm.runInNewContext(outputText, { exports: mod.exports, Set });
const { togglePermission, viewPermissionOf, ACTION_COLUMNS } = mod.exports;

const tasks = {
  module: 'TASKS', label: 'Tareas',
  actions: [
    { action: 'VIEW', label: 'Ver', permission: 'TASKS_VIEW' },
    { action: 'EDIT', label: 'Editar', permission: 'TASKS_EDIT' },
    { action: 'DELETE', label: 'Eliminar', permission: 'TASKS_DELETE' },
  ],
};
const settings = { module: 'SETTINGS', label: 'Configuración', actions: [{ action: 'EDIT', label: 'Editar', permission: 'SETTINGS_EDIT' }] };

test('marcar una acción marca también «Ver» del módulo', () => {
  const next = togglePermission(new Set(), tasks, 'TASKS_EDIT', true);
  assert.deepEqual([...next].sort(), ['TASKS_EDIT', 'TASKS_VIEW']);
});

test('quitar «Ver» quita todas las acciones del módulo, quitar otra acción deja «Ver»', () => {
  const all = new Set(['TASKS_VIEW', 'TASKS_EDIT', 'TASKS_DELETE', 'TEAM_VIEW']);
  assert.deepEqual([...togglePermission(all, tasks, 'TASKS_VIEW', false)], ['TEAM_VIEW']);
  assert.deepEqual([...togglePermission(all, tasks, 'TASKS_EDIT', false)].sort(), ['TASKS_DELETE', 'TASKS_VIEW', 'TEAM_VIEW']);
});

test('un módulo sin «Ver» no exige dependencias y no muta el conjunto original', () => {
  const base = new Set();
  const next = togglePermission(base, settings, 'SETTINGS_EDIT', true);
  assert.deepEqual([...next], ['SETTINGS_EDIT']);
  assert.equal(base.size, 0);
  assert.equal(viewPermissionOf(settings, 'SETTINGS_EDIT'), null);
  assert.equal(viewPermissionOf(tasks, 'TASKS_EDIT'), 'TASKS_VIEW');
});

test('las columnas de la matriz son las seis acciones del catálogo', () => {
  assert.deepEqual(Array.from(ACTION_COLUMNS, c => c.action), ['VIEW', 'CREATE', 'EDIT', 'DELETE', 'BULK', 'IMPORT']);
});
