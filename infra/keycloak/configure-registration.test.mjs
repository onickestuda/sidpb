import test from 'node:test';
import assert from 'node:assert/strict';
import { configureRegistration, USER_PROFILE } from './configure-registration.mjs';

function fixture() {
  const state = {
    writes: [],
    profile: { attributes: [{ name: 'username' }, { name: 'email' }, { name: 'fullName' }], groups: [{ name: 'user-metadata' }] },
    localization: { 'pt-BR': { 'profile.attributes.fullName': '{{givenName}} {{familyName}}', keep: 'x' }, en: {} },
    executions: [{ id: 'a', providerId: 'registration-page-form', requirement: 'REQUIRED' },
      { id: 't', providerId: 'registration-terms-and-conditions', requirement: 'DISABLED' }],
    action: { alias: 'TERMS_AND_CONDITIONS', enabled: true, defaultAction: false },
  };
  state.api = async (method, path, body) => {
    if (method !== 'GET') state.writes.push({ method, path, body });
    if (path === '/users/profile') { if (method === 'PUT') state.profile = body; return state.profile; }
    const loc = path.match(/^\/localization\/([^/]+)(?:\/(.+))?$/);
    if (loc) { if (method === 'DELETE') delete state.localization[loc[1]][decodeURIComponent(loc[2])]; return state.localization[loc[1]]; }
    if (path === '/authentication/flows/registration/executions') {
      if (method === 'PUT') state.executions = state.executions.map((row) => (row.id === body.id ? body : row));
      return state.executions;
    }
    if (path === '/authentication/required-actions/TERMS_AND_CONDITIONS') { if (method === 'PUT') state.action = body; return state.action; }
    throw new Error(`Unexpected ${method} ${path}`);
  };
  return state;
}

test('single full-name field, broken label removed, terms required and default; a rerun only rewrites the profile', async () => {
  const state = fixture();
  await configureRegistration(state.api);
  assert.deepEqual(state.profile.attributes.map((a) => a.name), ['username', 'email', 'firstName', 'lastName']);
  assert.deepEqual(state.profile.attributes.find((a) => a.name === 'firstName').required, { roles: ['user'] });
  assert.equal(state.profile.attributes.find((a) => a.name === 'lastName').required, undefined);
  assert.deepEqual(state.profile.attributes.find((a) => a.name === 'lastName').permissions.view, ['admin']);
  assert.equal(state.localization['pt-BR'].keep, 'x');
  assert.ok(!('profile.attributes.fullName' in state.localization['pt-BR']));
  assert.equal(state.executions.find((e) => e.id === 't').requirement, 'REQUIRED');
  assert.equal(state.action.defaultAction, true);
  assert.ok(state.writes.every((w) => !/users\/[0-9a-f-]{8,}|credentials|secret/.test(w.path)));
  const before = state.writes.length;
  await configureRegistration(state.api);
  assert.deepEqual(state.writes.slice(before).map((w) => w.path), ['/users/profile']);
});

test('profile keeps groups and other settings', () => {
  const next = USER_PROFILE({ attributes: [{ name: 'email' }], groups: [{ name: 'g' }], unmanagedAttributePolicy: 'ADMIN_VIEW' });
  assert.deepEqual(next.groups, [{ name: 'g' }]);
  assert.equal(next.unmanagedAttributePolicy, 'ADMIN_VIEW');
});
