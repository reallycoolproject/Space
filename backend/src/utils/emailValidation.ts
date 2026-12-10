import { promises as dns } from 'dns';

// Comprehensive disposable/temporary email domains
const DISPOSABLE_DOMAINS = new Set([
  'mailinator.com',
  'tempmail.com',
  '10minutemail.com',
  'guerrillamail.com',
  'trashmail.com',
  'yopmail.com',
  'sharklasers.com',
  'getairmail.com',
  'temp-mail.org',
  'throwawaymail.com',
  'maildrop.cc',
  'fakeinbox.com',
  'mailnesia.com',
  'tempmail.net',
  'tempmail.de',
  'mytemp.email',
  'temp-mail.com',
  'tempmaildemo.com',
  'mailtemp.com',
  'mailde.com',
  'tempmail.co',
  'tempmailaddress.com',
  'tempmailbox.com',
  'tempmailgenerator.com',
  'tempmailpro.com',
  'tempmails.com',
  'tempmailservice.com',
  'tempmailsoftware.com',
  'tempmailsystem.com',
  'tempmailtool.com',
  'tempmailweb.com',
  'tempmaily.com',
  'tempmailz.com',
  'dispostable.com',
  'mohmal.com',
  'crazymailing.com',
  'burnermail.io',
  'inboxkitten.com',
  'generator.email',
  'fakemailgenerator.com',
  'emailfake.com',
  'nada.ltd',
  'getnada.com',
  'abcvg.com',
  'dropmail.me',
  'armyspy.com',
  'cuvox.de',
  'dayrep.com',
  'einrot.com',
  'fleckens.hu',
  'gustr.com',
  'jourrapide.com',
  'rhyta.com',
  'superrito.com',
  'teleworm.us',
  'trashmail.net',
  'trashmail.me',
  'trashmail.org',
  'guerrillamail.biz',
  'guerrillamail.de',
  'guerrillamail.net',
  'guerrillamail.org',
  'guerrillamailblock.com',
  'pokemail.net',
  'spam4.me',
  'grr.la'
]);

// In-memory cache for validated email domains: domain -> { valid: boolean; reason?: string; timestamp: number }
interface CacheEntry {
  valid: boolean;
  reason?: string;
  timestamp: number;
}

const DOMAIN_CACHE = new Map<string, CacheEntry>();
const CACHE_TTL_SUCCESS_MS = 60 * 60 * 1000; // 1 hour for valid domains
const CACHE_TTL_FAILURE_MS = 5 * 60 * 1000;  // 5 minutes for failures

// Pre-seed known reputable providers (Proton, Gmail, Outlook, Apple, etc.)
const KNOWN_REPUTABLE_DOMAINS = new Set([
  'proton.me',
  'pm.me',
  'protonmail.com',
  'gmail.com',
  'googlemail.com',
  'outlook.com',
  'hotmail.com',
  'live.com',
  'msn.com',
  'yahoo.com',
  'ymail.com',
  'icloud.com',
  'me.com',
  'mac.com',
  'aol.com',
  'zoho.com',
  'mail.com',
  'gmx.com',
  'gmx.de',
  'gmx.net',
  'fastmail.com',
  'tutanota.com',
  'tutamail.com',
  'hey.com',
  'yandex.com',
  'mail.ru',
  'web.de'
]);

/**
 * Checks whether the email string adheres to strict RFC format rules.
 */
export function isValidEmailFormat(email: string): boolean {
  if (!email || typeof email !== 'string') return false;
  if (email.length > 320) return false;

  const parts = email.split('@');
  if (parts.length !== 2) return false;

  const [local, domain] = parts;
  if (!local || !domain) return false;
  if (local.length > 64 || domain.length > 255) return false;

  // Local part cannot start or end with a dot, nor contain consecutive dots
  if (local.startsWith('.') || local.endsWith('.') || local.includes('..')) return false;

  // Domain must contain at least one dot, cannot start/end with dot or hyphen
  if (domain.startsWith('.') || domain.endsWith('.') || domain.startsWith('-') || domain.endsWith('-')) return false;
  if (domain.includes('..')) return false;

  // RFC-compliant email regex
  const emailRegex = /^[a-zA-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(?:\.[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)+$/;
  if (!emailRegex.test(email)) return false;

  // Top-level domain must be at least 2 characters long and alphabetic
  const tld = domain.split('.').pop();
  if (!tld || tld.length < 2 || !/^[a-zA-Z]+$/.test(tld)) return false;

  return true;
}

/**
 * Checks if the email domain is a known temporary or disposable inbox provider.
 */
export function isDisposableEmail(email: string): boolean {
  try {
    const domain = email.split('@')[1]?.toLowerCase().trim();
    if (!domain) return true;

    // Check exact domain
    if (DISPOSABLE_DOMAINS.has(domain)) return true;

    // Check parent domains (e.g., sub.mailinator.com)
    const parts = domain.split('.');
    for (let i = 1; i < parts.length - 1; i++) {
      const parent = parts.slice(i).join('.');
      if (DISPOSABLE_DOMAINS.has(parent)) return true;
    }

    // Pattern-based disposable detection (e.g. tempmail-*)
    if (domain.startsWith('tempmail') || domain.startsWith('10minutemail') || domain.startsWith('throwaway')) {
      return true;
    }

    return false;
  } catch {
    return true;
  }
}

/**
 * Checks if the email's domain actually exists and has active mail servers (MX records).
 * Transparently accepts all real providers (Proton, Gmail, Outlook, custom domains, universities, etc.)
 * while rejecting nonexistent, mistyped, or non-functional domains.
 */
export async function verifyEmailDomain(email: string): Promise<{ valid: boolean; reason?: string }> {
  // 1. Format check
  if (!isValidEmailFormat(email)) {
    return { valid: false, reason: 'Invalid email address format. Please enter a valid email.' };
  }

  // 2. Disposable domain check
  if (isDisposableEmail(email)) {
    return { valid: false, reason: 'Temporary or disposable email addresses are not permitted.' };
  }

  const domain = email.split('@')[1]?.toLowerCase().trim();
  if (!domain) {
    return { valid: false, reason: 'Invalid email address.' };
  }

  // Fast path: Pre-seeded reputable domains
  if (KNOWN_REPUTABLE_DOMAINS.has(domain)) {
    return { valid: true };
  }

  // 3. Cache lookup
  const cached = DOMAIN_CACHE.get(domain);
  if (cached) {
    const ttl = cached.valid ? CACHE_TTL_SUCCESS_MS : CACHE_TTL_FAILURE_MS;
    if (Date.now() - cached.timestamp < ttl) {
      return { valid: cached.valid, reason: cached.reason };
    }
    DOMAIN_CACHE.delete(domain);
  }

  // 4. Authoritative DNS MX Record Query with timeout
  try {
    const mxLookup = dns.resolveMx(domain);
    const timeout = new Promise<never>((_, reject) =>
      setTimeout(() => reject(new Error('DNS_TIMEOUT')), 3500)
    );

    const mxRecords = await Promise.race([mxLookup, timeout]);

    if (mxRecords && mxRecords.length > 0) {
      // RFC 7505: Null MX record (".") indicates the domain explicitly refuses mail
      if (mxRecords.length === 1 && (mxRecords[0].exchange === '.' || mxRecords[0].exchange === '')) {
        const failure = { valid: false, reason: 'This email domain does not accept incoming emails.' };
        DOMAIN_CACHE.set(domain, { ...failure, timestamp: Date.now() });
        return failure;
      }

      DOMAIN_CACHE.set(domain, { valid: true, timestamp: Date.now() });
      return { valid: true };
    }
  } catch (err: any) {
    // If ENODATA, RFC 5321 allows fallback to direct A / AAAA address
    if (err.code === 'ENODATA') {
      try {
        const aLookup = dns.resolve4(domain);
        const aTimeout = new Promise<never>((_, reject) =>
          setTimeout(() => reject(new Error('DNS_TIMEOUT')), 2500)
        );
        const aRecords = await Promise.race([aLookup, aTimeout]);
        if (aRecords && aRecords.length > 0) {
          DOMAIN_CACHE.set(domain, { valid: true, timestamp: Date.now() });
          return { valid: true };
        }
      } catch {
        // Fallback failed
      }
    }

    if (err.code === 'ENOTFOUND') {
      const failure = { valid: false, reason: 'The email domain does not exist. Please check for typos or enter a real email.' };
      DOMAIN_CACHE.set(domain, { ...failure, timestamp: Date.now() });
      return failure;
    }

    if (err.message === 'DNS_TIMEOUT') {
      // On DNS timeout, fail gracefully so temporary network delays don't block legitimate users
      console.warn(`[EmailValidation] DNS query timed out for domain: ${domain}`);
      return { valid: true };
    }
  }

  // If no MX records could be resolved
  const failure = { valid: false, reason: 'Could not find active mail servers for this domain. Please use a real email address.' };
  DOMAIN_CACHE.set(domain, { ...failure, timestamp: Date.now() });
  return failure;
}
