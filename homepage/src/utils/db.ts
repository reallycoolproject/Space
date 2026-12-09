import { arrayBufferToBase64, base64ToArrayBuffer, getSubtleCrypto } from './crypto';

const memorySentCache = new Map<string, string>();
const DB_NAME = 'AetherDB';
const DB_VERSION = 5; // Increment version to guarantee decrypted_messages store exists

function openDB(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    if (typeof indexedDB === 'undefined') {
      return reject(new Error('IndexedDB not supported'));
    }
    const request = indexedDB.open(DB_NAME, DB_VERSION);
    request.onupgradeneeded = (event: any) => {
      const db = event.target.result;
      if (!db.objectStoreNames.contains('keys')) {
        db.createObjectStore('keys');
      }
      if (!db.objectStoreNames.contains('sent_messages')) {
        db.createObjectStore('sent_messages');
      }
      if (!db.objectStoreNames.contains('decrypted_messages')) {
        db.createObjectStore('decrypted_messages');
      }
    };
    request.onsuccess = (event: any) => {
      resolve(event.target.result);
    };
    request.onerror = (event: any) => {
      reject(event.target.error || new Error('Failed to open IndexedDB'));
    };
    request.onblocked = () => {
      console.warn('IndexedDB upgrade blocked by open connections');
    };
  });
}

export function saveLocalPublicKey(userId: string, publicKeyPem: string): void {
  if (!userId || !publicKeyPem) return;
  try {
    if (typeof window !== 'undefined') {
      window.localStorage?.setItem(`aether_e2ee_spki_${userId}`, publicKeyPem);
      window.sessionStorage?.setItem(`aether_e2ee_spki_${userId}`, publicKeyPem);
    }
  } catch {}
}

export function getLocalPublicKey(userId: string): string | null {
  if (!userId) return null;
  try {
    if (typeof window !== 'undefined') {
      return window.localStorage?.getItem(`aether_e2ee_spki_${userId}`) ||
             window.sessionStorage?.getItem(`aether_e2ee_spki_${userId}`) || null;
    }
  } catch {}
  return null;
}

export async function savePrivateKeyToDB(userId: string, privateKey: CryptoKey, publicKeyPem?: string): Promise<void> {
  if (!userId || !privateKey) return;

  // 1. Save to LocalStorage and SessionStorage (Synchronous & resilient across browser refresh)
  try {
    const subtle = getSubtleCrypto();
    const exported = await subtle.exportKey('pkcs8', privateKey);
    const pkcs8Base64 = arrayBufferToBase64(exported);
    if (typeof window !== 'undefined' && window.localStorage) {
      window.localStorage.setItem(`aether_e2ee_pkcs8_${userId}`, pkcs8Base64);
    }
    if (typeof window !== 'undefined' && window.sessionStorage) {
      window.sessionStorage.setItem(`aether_e2ee_pkcs8_${userId}`, pkcs8Base64);
    }
    if (publicKeyPem) {
      saveLocalPublicKey(userId, publicKeyPem);
    }
  } catch (err) {
    console.warn('Could not export private key to localStorage:', err);
  }

  // 2. Save to IndexedDB with automatic connection closing
  try {
    const db = await openDB();
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction('keys', 'readwrite');
      const store = tx.objectStore('keys');
      store.put(privateKey, `aether_priv_key_${userId}`);
      if (publicKeyPem) {
        store.put(publicKeyPem, `aether_pub_key_${userId}`);
      }
      tx.oncomplete = () => {
        db.close();
        resolve();
      };
      tx.onerror = (e) => {
        db.close();
        reject(e);
      };
      tx.onabort = () => {
        db.close();
        resolve();
      };
    });
  } catch (err) {
    console.warn('IndexedDB savePrivateKey error:', err);
  }
}

export const saveKeyPairToDB = savePrivateKeyToDB;

export async function getPrivateKeyFromDB(userId: string): Promise<CryptoKey | null> {
  if (!userId) return null;

  // 1. Fast path: Check localStorage or sessionStorage (Immediate, 0ms, unaffected by DB locks)
  try {
    const storedPkcs8 = (typeof window !== 'undefined' && window.localStorage?.getItem(`aether_e2ee_pkcs8_${userId}`)) ||
                        (typeof window !== 'undefined' && window.sessionStorage?.getItem(`aether_e2ee_pkcs8_${userId}`));
    if (storedPkcs8) {
      const subtle = getSubtleCrypto();
      const key = await subtle.importKey(
        'pkcs8',
        base64ToArrayBuffer(storedPkcs8),
        { name: 'RSA-OAEP', hash: 'SHA-256' },
        true,
        ['decrypt']
      );
      if (key) return key;
    }
  } catch (err) {
    console.warn('Failed to restore private key from localStorage:', err);
  }

  // 2. Secondary path: Check IndexedDB
  try {
    const db = await openDB();
    const key = await new Promise<CryptoKey | null>((resolve) => {
      try {
        const tx = db.transaction('keys', 'readonly');
        const store = tx.objectStore('keys');
        const getReq = store.get(`aether_priv_key_${userId}`);
        getReq.onsuccess = () => {
          const res = getReq.result || null;
          db.close();
          resolve(res);
        };
        getReq.onerror = () => {
          db.close();
          resolve(null);
        };
      } catch {
        db.close();
        resolve(null);
      }
    });

    if (key) {
      // Sync back to localStorage for next instant load
      try {
        const subtle = getSubtleCrypto();
        const exported = await subtle.exportKey('pkcs8', key);
        const pkcs8Base64 = arrayBufferToBase64(exported);
        window.localStorage?.setItem(`aether_e2ee_pkcs8_${userId}`, pkcs8Base64);
      } catch {}
      return key;
    }
  } catch (err) {
    console.warn('IndexedDB getPrivateKey error:', err);
  }

  return null;
}

export function cacheSentMessageMemory(id: string, plainText: string): void {
  if (id && plainText) {
    memorySentCache.set(id, plainText);
  }
}

export function getSentMessageMemory(id: string): string | null {
  if (!id) return null;
  return memorySentCache.get(id) || null;
}

/**
 * Synchronously checks if decrypted plaintext is already cached in memory or localStorage.
 * Runs in 0ms on initial render to prevent "[Decrypting...]" flicker on page reload.
 */
export function getDecryptedMessageSync(userId: string, messageId: string): string | null {
  if (!messageId) return null;
  const mem = memorySentCache.get(messageId);
  if (mem) return mem;

  if (typeof window !== 'undefined' && window.localStorage) {
    try {
      const stored = window.localStorage.getItem(`space_dec_${userId}_${messageId}`) ||
                     window.localStorage.getItem(`aether_msg_${userId}_${messageId}`);
      if (stored) {
        memorySentCache.set(messageId, stored);
        return stored;
      }
    } catch {}
  }
  return null;
}

export async function saveDecryptedMessageToDB(userId: string, messageId: string, plainText: string): Promise<void> {
  if (!messageId || !plainText) return;
  memorySentCache.set(messageId, plainText);

  // Synchronous localStorage cache for zero-delay instant restores across reloads
  try {
    if (typeof window !== 'undefined' && window.localStorage) {
      window.localStorage.setItem(`space_dec_${userId}_${messageId}`, plainText);
      window.localStorage.setItem(`aether_msg_${userId}_${messageId}`, plainText);
    }
  } catch (e) {
    // LocalStorage quota may be reached in extreme cases
  }

  try {
    const db = await openDB();
    await new Promise<void>((resolve) => {
      const tx = db.transaction(['sent_messages', 'decrypted_messages'], 'readwrite');
      const store1 = tx.objectStore('sent_messages');
      const store2 = tx.objectStore('decrypted_messages');
      store1.put(plainText, `aether_sent_${userId}_${messageId}`);
      store2.put(plainText, `dec_${userId}_${messageId}`);
      tx.oncomplete = () => { db.close(); resolve(); };
      tx.onerror = () => { db.close(); resolve(); };
      tx.onabort = () => { db.close(); resolve(); };
    });
  } catch {}
}

export const saveSentMessageToDB = saveDecryptedMessageToDB;

export function invalidateDecryptedMessage(userId: string, messageId: string): void {
  if (!messageId) return;
  memorySentCache.delete(messageId);
  try {
    if (typeof window !== 'undefined' && window.localStorage) {
      window.localStorage.removeItem(`space_dec_${userId}_${messageId}`);
      window.localStorage.removeItem(`aether_msg_${userId}_${messageId}`);
    }
  } catch {}
  try {
    void openDB().then(db => {
      try {
        const tx = db.transaction(['sent_messages', 'decrypted_messages'], 'readwrite');
        tx.objectStore('sent_messages').delete(`aether_sent_${userId}_${messageId}`);
        tx.objectStore('decrypted_messages').delete(`dec_${userId}_${messageId}`);
        tx.oncomplete = () => db.close();
        tx.onerror = () => db.close();
      } catch {
        db.close();
      }
    });
  } catch {}
}

export async function getDecryptedMessageFromDB(userId: string, messageId: string): Promise<string | null> {
  if (!messageId) return null;
  const syncVal = getDecryptedMessageSync(userId, messageId);
  if (syncVal) return syncVal;

  // Fallback to IndexedDB
  try {
    const db = await openDB();
    return new Promise((resolve) => {
      const tx = db.transaction(['decrypted_messages', 'sent_messages'], 'readonly');
      const store2 = tx.objectStore('decrypted_messages');
      const getReq2 = store2.get(`dec_${userId}_${messageId}`);
      getReq2.onsuccess = () => {
        const val = getReq2.result;
        if (val) {
          db.close();
          memorySentCache.set(messageId, val);
          resolve(val);
        } else {
          const store1 = tx.objectStore('sent_messages');
          const getReq1 = store1.get(`aether_sent_${userId}_${messageId}`);
          getReq1.onsuccess = () => {
            const val1 = getReq1.result || null;
            db.close();
            if (val1) memorySentCache.set(messageId, val1);
            resolve(val1);
          };
          getReq1.onerror = () => {
            db.close();
            resolve(null);
          };
        }
      };
      getReq2.onerror = () => {
        db.close();
        resolve(null);
      };
    });
  } catch {
    return null;
  }
}

export const getSentMessageFromDB = getDecryptedMessageFromDB;
