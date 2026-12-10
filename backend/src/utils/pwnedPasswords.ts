import { createHash } from 'crypto';

export interface PwnedCheckResult {
  isPwned: boolean;
  breachCount: number;
}

/**
 * Checks a password against HaveIBeenPwned's Pwned Passwords API using k-Anonymity.
 * Only the first 5 characters of the SHA-1 hash are sent. The password itself
 * and the remaining 35 characters never leave the server.
 */
export async function checkPasswordPwned(password: string): Promise<PwnedCheckResult> {
  if (!password || typeof password !== 'string') {
    return { isPwned: false, breachCount: 0 };
  }

  try {
    const sha1 = createHash('sha1').update(password).digest('hex').toUpperCase();
    const prefix = sha1.slice(0, 5);
    const suffix = sha1.slice(5);

    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 4000);

    const response = await fetch(`https://api.pwnedpasswords.com/range/${prefix}`, {
      headers: {
        'User-Agent': 'Space-App-Security-Check',
        'Add-Padding': 'true' // HIBP padding for enhanced privacy
      },
      signal: controller.signal
    });

    clearTimeout(timeout);

    if (!response.ok) {
      console.warn(`[HIBP] API returned status ${response.status}`);
      return { isPwned: false, breachCount: 0 };
    }

    const text = await response.text();
    const lines = text.split('\n');

    for (const rawLine of lines) {
      const line = rawLine.trim();
      if (!line) continue;
      const [hashSuffix, countStr] = line.split(':');
      if (hashSuffix && hashSuffix.trim() === suffix) {
        const breachCount = parseInt(countStr || '0', 10);
        return { isPwned: true, breachCount: isNaN(breachCount) ? 1 : breachCount };
      }
    }

    return { isPwned: false, breachCount: 0 };
  } catch (err: any) {
    console.warn(`[HIBP] Password check error (failing open):`, err.message);
    // On network failure or timeout, fail open so users are not blocked
    return { isPwned: false, breachCount: 0 };
  }
}
