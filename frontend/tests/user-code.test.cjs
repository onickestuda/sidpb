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

const { formatUserCode } = require('../src/lib/user-code.ts');

test('the same number gets the prefix of the current role', () => {
  assert.equal(formatUserCode('482910', 'ADMIN'), 'ADM-482910');
  assert.equal(formatUserCode('482910', 'CURATOR'), 'CUR-482910');
  assert.equal(formatUserCode('482910', 'USER'), 'USR-482910');
});

test('missing code gives null; missing or unknown role falls back to USR', () => {
  assert.equal(formatUserCode(null, 'ADMIN'), null);
  assert.equal(formatUserCode('  ', 'CURATOR'), null);
  assert.equal(formatUserCode(undefined, undefined), null);
  assert.equal(formatUserCode('482910', null), 'USR-482910');
  assert.equal(formatUserCode('482910', 'OTHER'), 'USR-482910');
});
