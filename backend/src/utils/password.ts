import { scrypt, randomBytes, timingSafeEqual } from 'crypto';
import bcrypt from 'bcryptjs';

const SCRYPT_PREFIX = 'scrypt$';
const SCRYPT_N = 16384;
const SCRYPT_R = 8;
const SCRYPT_P = 1;
const KEY_LENGTH = 64;

function deriveScrypt(password: string, saltHex: string, N = SCRYPT_N, r = SCRYPT_R, p = SCRYPT_P): Promise<Buffer> {
  return new Promise((resolve, reject) => {
    scrypt(password, saltHex, KEY_LENGTH, { N, r, p }, (err, derivedKey) => {
      if (err) reject(err);
      else resolve(derivedKey);
    });
  });
}

/**
 * Hashes a password asynchronously using native C++ OpenSSL scrypt (~20ms, non-blocking).
 */
export async function hashPassword(password: string): Promise<string> {
  const saltHex = randomBytes(16).toString('hex');
  const derived = await deriveScrypt(password, saltHex);
  return `${SCRYPT_PREFIX}${SCRYPT_N}$${SCRYPT_R}$${SCRYPT_P}$${saltHex}$${derived.toString('hex')}`;
}

/**
 * Verifies a plaintext password against either a native scrypt hash or a legacy bcrypt hash.
 */
export async function verifyPassword(password: string, storedHash: string): Promise<boolean> {
  if (!password || !storedHash) return false;

  if (storedHash.startsWith(SCRYPT_PREFIX)) {
    const parts = storedHash.split('$');
    if (parts.length !== 6) return false;
    const N = Number(parts[1]);
    const r = Number(parts[2]);
    const p = Number(parts[3]);
    const saltHex = parts[4];
    const expectedHex = parts[5];
    if (!Number.isFinite(N) || !Number.isFinite(r) || !Number.isFinite(p) || !saltHex || !expectedHex) {
      return false;
    }
    const derived = await deriveScrypt(password, saltHex, N, r, p);
    const expected = Buffer.from(expectedHex, 'hex');
    if (derived.length !== expected.length) return false;
    return timingSafeEqual(derived, expected);
  }

  // Legacy bcrypt fallback
  return bcrypt.compare(password, storedHash);
}

/**
 * Returns true when a stored hash uses legacy bcrypt and should be silently upgraded to scrypt.
 */
export function needsPasswordRehash(storedHash: string): boolean {
  return Boolean(storedHash && !storedHash.startsWith(SCRYPT_PREFIX));
}
