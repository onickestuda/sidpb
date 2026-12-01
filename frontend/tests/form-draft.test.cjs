const assert = require('node:assert/strict');
const fs = require('node:fs');
const test = require('node:test');
const ts = require('typescript');

require.extensions['.ts'] = (module, filename) => {
  const output = ts.transpileModule(fs.readFileSync(filename, 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 },
    fileName: filename,
  });
  module._compile(output.outputText, filename);
};

// Minimal browser storage for the pure helpers.
const memory = new Map();
global.window = { localStorage: {
  getItem: (key) => (memory.has(key) ? memory.get(key) : null),
  setItem: (key, value) => memory.set(key, String(value)),
  removeItem: (key) => memory.delete(key),
} };

const { draftStorageKey, readDraft, writeDraft, removeDraft } = require('../src/lib/form-draft.ts');

test('drafts are isolated per account and per form', () => {
  assert.equal(draftStorageKey(7, 'submissao'), 'sidpb:rascunho:7:submissao');
  assert.equal(draftStorageKey(7, 'curadoria:42'), 'sidpb:rascunho:7:curadoria:42');
  assert.notEqual(draftStorageKey(7, 'submissao'), draftStorageKey(8, 'submissao'));
});

test('write, read back with the save time, and remove', () => {
  const key = draftStorageKey(1, 'submissao');
  const data = { link: 'https://doi.org/10.1/x', occurrences: [{ disease: 'Miíase' }], pdfName: 'artigo.pdf' };
  writeDraft(key, JSON.stringify(data), new Date('2026-12-01T10:00:00Z'));
  assert.deepEqual(readDraft(key), { savedAt: '2026-12-01T10:00:00.000Z', data });
  assert.equal(readDraft(draftStorageKey(2, 'submissao')), null, 'another account sees nothing');
  removeDraft(key);
  assert.equal(readDraft(key), null);
});

test('a corrupted draft is ignored instead of breaking the form', () => {
  memory.set('sidpb:rascunho:1:curadoria:9', '{not json');
  assert.equal(readDraft('sidpb:rascunho:1:curadoria:9'), null);
  memory.set('sidpb:rascunho:1:curadoria:9', JSON.stringify({ something: 'else' }));
  assert.equal(readDraft('sidpb:rascunho:1:curadoria:9'), null);
});
