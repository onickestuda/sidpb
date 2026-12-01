// Incremental, idempotent registration setup of the sidpb realm:
//  - one "Nome completo" field: the native firstName holds the full name (label from the SIDPB theme);
//    lastName stays optional and visible only to administrators, so the token "name" keeps working;
//  - mandatory terms checkbox on the registration form (consent to update e-mails, theme texts);
//  - "Terms and Conditions" as default action, so accounts created through Google accept it at first login.
// Never touches users, credentials or secrets.
export const USER_PROFILE = (current) => ({
  ...current,
  attributes: [
    ...(current.attributes ?? []).filter((attribute) => attribute.name === 'username' || attribute.name === 'email'),
    {
      name: 'firstName', displayName: '${firstName}', multivalued: false,
      validations: { length: { max: 255 }, 'person-name-prohibited-characters': {} },
      required: { roles: ['user'] }, permissions: { view: ['admin', 'user'], edit: ['admin', 'user'] },
    },
    {
      name: 'lastName', displayName: '${lastName}', multivalued: false,
      validations: { length: { max: 255 }, 'person-name-prohibited-characters': {} },
      permissions: { view: ['admin'], edit: ['admin'] },
    },
  ],
});

const TERMS_STEP = 'registration-terms-and-conditions';
const TERMS_ACTION = 'TERMS_AND_CONDITIONS';
// Realm-level label overrides that broke the registration page ("{givenName}" is not a valid message argument).
const BROKEN_OVERRIDES = ['profile.attributes.fullName'];

export async function configureRegistration(api) {
  const profile = await api('GET', '/users/profile');
  await api('PUT', '/users/profile', USER_PROFILE(profile));

  for (const locale of ['pt-BR', 'en']) {
    const texts = await api('GET', `/localization/${locale}`).catch(() => ({}));
    for (const key of BROKEN_OVERRIDES) {
      if (texts && key in texts) await api('DELETE', `/localization/${locale}/${encodeURIComponent(key)}`);
    }
  }

  const executions = await api('GET', '/authentication/flows/registration/executions');
  const terms = executions.find((execution) => execution.providerId === TERMS_STEP);
  if (!terms) throw new Error('Registration flow has no terms step; review the realm flows');
  if (terms.requirement !== 'REQUIRED') {
    await api('PUT', '/authentication/flows/registration/executions', { ...terms, requirement: 'REQUIRED' });
  }

  const action = await api('GET', `/authentication/required-actions/${TERMS_ACTION}`);
  if (!action.enabled || !action.defaultAction) {
    await api('PUT', `/authentication/required-actions/${TERMS_ACTION}`, { ...action, enabled: true, defaultAction: true });
  }
  console.log('Registration ready: single "Nome completo" field, mandatory terms with e-mail consent, terms at first Google login.');
}
