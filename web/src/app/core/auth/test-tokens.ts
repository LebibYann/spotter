import { Role } from './session';

/** An unsigned token with the claims the API puts in its own. Only the API checks signatures. */
export function fakeToken(role: Role, expiresInSeconds = 900, id = 'b2a7c2f0-0000-4000-8000-000000000001'): string {
  const encode = (value: object) =>
    btoa(JSON.stringify(value)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  const exp = Math.floor(Date.now() / 1000) + expiresInSeconds;
  return `${encode({ alg: 'HS256' })}.${encode({ sub: id, role, exp })}.signature`;
}
