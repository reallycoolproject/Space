import { createContext, useContext, useState, useEffect, type ReactNode } from 'react'
import { generateE2EEKeyPair, deriveKeyFromPassword, encryptPrivateKey, decryptPrivateKey, verifyKeyPairMatch } from '../utils/crypto'
import { getPrivateKeyFromDB, savePrivateKeyToDB, getLocalPublicKey, saveLocalPublicKey } from '../utils/db'
import { API_BASE } from '../config'

interface User {
  _id: string
  userId: string
  username: string
  email: string
  provider: string
  displayName?: string
  avatar?: string
  bio?: string
  pronouns?: string
  status?: 'active' | 'inactive' | 'dnd'
  banner?: string
  themeGradient?: { color1?: string; color2?: string; angle?: number }
  hasCompletedOnboarding: boolean
  contacts?: string[]
  allowGroupAdds?: boolean
  groupAddExceptions?: string[]
  pendingRequests?: string[]
  publicKey?: string
  encryptedPrivateKey?: string
  keySalt?: string
  badges?: any[]
  memberNumber?: number
  connections?: any[]
  activity?: any
}

interface AuthContextType {
  user: User | null
  setUser: (user: any) => void
  token: string | null
  privateKey: CryptoKey | null
  isAuthenticated: boolean
  isLoading: boolean
  isPrivateKeyReady: boolean
  keyInitializationError: string | null
  login: (user: User, token: string, password?: string) => void
  logout: () => void
  verifyToken: () => Promise<void>
  retryKeyInitialization: () => Promise<void>
  unlockEscrowedKey: (passphrase: string) => Promise<{ ok: boolean; message: string }>
  syncExistingKeyWithPassword: (password: string) => Promise<{ ok: boolean; message: string }>
  exportPortableKeyBackup: () => Promise<string>
  importPortableKeyBackup: (rawKey: string, escrowPassword?: string) => Promise<{ ok: boolean; message: string }>
  resetAndRotateE2EEKeys: (password?: string) => Promise<{ ok: boolean; message: string }>
}

// Global singleton to prevent context dissociation across Vite HMR and chunk re-evaluations
const globalForAuth = typeof window !== 'undefined' ? (window as any) : (globalThis as any);
const AuthContext = (globalForAuth.__SPACE_AUTH_CONTEXT__ =
  globalForAuth.__SPACE_AUTH_CONTEXT__ || createContext<AuthContextType | undefined>(undefined));

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) {
    const globalContext = (typeof window !== 'undefined' ? (window as any) : (globalThis as any)).__SPACE_AUTH_ACTIVE_VALUE__;
    if (globalContext) {
      return globalContext;
    }
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
};

export const AuthProvider = ({ children }: { children: ReactNode }) => {
  const [user, setUser] = useState<User | null>(null)
  const [token, setToken] = useState<string | null>(null)
  const [privateKey, setPrivateKey] = useState<CryptoKey | null>(null)
  const [isAuthenticated, setIsAuthenticated] = useState(false)
  const [isLoading, setIsLoading] = useState(true)
  const [isPrivateKeyReady, setIsPrivateKeyReady] = useState(false)
  const [keyInitializationError, setKeyInitializationError] = useState<string | null>(null)


  const initCipher = async (userData: User, authToken: string, password?: string) => {
    setKeyInitializationError(null)
    try {
      // Add timeout guard for key operations
      const timeoutPromise = new Promise((_, reject) => 
        setTimeout(() => reject(new Error('Key initialization timeout')), 10000)
      );
      
      let key = await Promise.race([
        getPrivateKeyFromDB(userData.userId),
        timeoutPromise
      ]) as CryptoKey | null;
      
      let pubKeyPem = getLocalPublicKey(userData.userId) || '';
      let newEncryptedPrivateKey = ''
      let newKeySalt = ''

      // Fast path: optimistically expose cached private key immediately if public keys match
      if (key && pubKeyPem && userData.publicKey && pubKeyPem === userData.publicKey) {
        setPrivateKey(key);
        setIsPrivateKeyReady(true);
      }

      // 1. Check if existing local key mathematically matches the server's public key
      let isKeyValid = false;
      if (key && userData.publicKey) {
        isKeyValid = await verifyKeyPairMatch(key, userData.publicKey);
        if (isKeyValid) {
          pubKeyPem = userData.publicKey;
          saveLocalPublicKey(userData.userId, pubKeyPem);
        }
      } else if (key && pubKeyPem) {
        isKeyValid = await verifyKeyPairMatch(key, pubKeyPem);
      }
      
      // 2. If key is missing or invalid, attempt to restore escrowed key if available and password passed
      if (!isKeyValid && userData.encryptedPrivateKey && userData.keySalt && password) {
        try {
          const aesKey = await Promise.race([
            deriveKeyFromPassword(password, userData.keySalt),
            timeoutPromise
          ]) as CryptoKey;
          const restoredKey = await Promise.race([
            decryptPrivateKey(userData.encryptedPrivateKey, aesKey),
            timeoutPromise
          ]) as CryptoKey;
          if (restoredKey && userData.publicKey) {
            const matchesServer = await verifyKeyPairMatch(restoredKey, userData.publicKey);
            if (matchesServer) {
              key = restoredKey;
              pubKeyPem = userData.publicKey;
              isKeyValid = true;
              await savePrivateKeyToDB(userData.userId, key, pubKeyPem);
            }
          }
        } catch (error) {
          console.warn('Failed to decrypt escrowed key:', error);
        }
      }

      // 2b. If device already holds a valid key AND user logged in with password, ensure cloud escrow matches this password
      if (isKeyValid && key && pubKeyPem && password) {
        let escrowMatchesPassword = false;
        if (userData.encryptedPrivateKey && userData.keySalt) {
          try {
            const existingAes = await deriveKeyFromPassword(password, userData.keySalt);
            const testRestored = await decryptPrivateKey(userData.encryptedPrivateKey, existingAes);
            escrowMatchesPassword = await verifyKeyPairMatch(testRestored, userData.publicKey || pubKeyPem);
          } catch {
            escrowMatchesPassword = false;
          }
        }
        if (!escrowMatchesPassword) {
          const saltArray = window.crypto.getRandomValues(new Uint8Array(16));
          newKeySalt = Array.from(saltArray).map(b => b.toString(16).padStart(2, '0')).join('');
          const aesKey = await deriveKeyFromPassword(password, newKeySalt);
          newEncryptedPrivateKey = await encryptPrivateKey(key, aesKey);
        }
      }

      // 3. Only auto-generate a fresh keypair when the account has NO existing publicKey on the server.
      // Never silently overwrite another device's existing publicKey!
      if (!isKeyValid || !key) {
        if (userData.publicKey) {
          setPrivateKey(null);
          setIsPrivateKeyReady(false);
          setKeyInitializationError(
            'Encrypted chats need your E2EE key synced: sign in once on your original device, or unlock/import in Settings → Privacy.'
          );
          return;
        }
        console.log('Generating initial E2EE keypair for new user...');
        const pair = await Promise.race([
          generateE2EEKeyPair(),
          timeoutPromise
        ]) as { publicKeyPem: string; privateKey: CryptoKey };
        key = pair.privateKey;
        pubKeyPem = pair.publicKeyPem;
        await savePrivateKeyToDB(userData.userId, key, pubKeyPem);

        if (password) {
          const saltArray = window.crypto.getRandomValues(new Uint8Array(16));
          newKeySalt = Array.from(saltArray).map(b => b.toString(16).padStart(2, '0')).join('');

          const aesKey = await Promise.race([
            deriveKeyFromPassword(password, newKeySalt),
            timeoutPromise
          ]) as CryptoKey;
          newEncryptedPrivateKey = await Promise.race([
            encryptPrivateKey(key, aesKey),
            timeoutPromise
          ]) as string;
        }
      }
      
      setPrivateKey(key);

      // 4. CRITICAL: Always ensure server has the exact public key matching our private key!
      const shouldUploadKey = (!userData.publicKey && pubKeyPem) || 
                              (pubKeyPem && userData.publicKey !== pubKeyPem) || 
                              Boolean(newEncryptedPrivateKey);

      if (shouldUploadKey && pubKeyPem) {
        try {
          const response = await fetch(`${API_BASE}/api/auth/user/public-key`, {
            method: 'POST',
            headers: {
              'Content-Type': 'application/json',
              Authorization: `Bearer ${authToken}`
            },
            body: JSON.stringify({
              publicKey: pubKeyPem,
              encryptedPrivateKey: newEncryptedPrivateKey || undefined,
              keySalt: newKeySalt || undefined
            })
          });
          const data = await response.json();
          if (response.ok && data.ok) {
            setUser({
              ...userData,
              publicKey: pubKeyPem,
              encryptedPrivateKey: newEncryptedPrivateKey || userData.encryptedPrivateKey,
              keySalt: newKeySalt || userData.keySalt
            });
          }
        } catch (uploadErr) {
          console.warn('Could not sync public key to server:', uploadErr);
        }
      } else if (pubKeyPem && !userData.publicKey) {
        setUser({
          ...userData,
          publicKey: pubKeyPem
        });
      }

      setIsPrivateKeyReady(true);
      setKeyInitializationError(null);
    } catch (err) {
      console.error('Failed to init cipher', err);
      setIsPrivateKeyReady(false);
      setKeyInitializationError(err instanceof Error ? err.message : 'Secure key setup failed.');
    }
  };

  const retryKeyInitialization = async () => {
    if (!user || !token) return
    setIsPrivateKeyReady(false)
    await initCipher(user, token)
  }

  const unlockEscrowedKey = async (passphrase: string): Promise<{ ok: boolean; message: string }> => {
    if (!user?.encryptedPrivateKey || !user?.keySalt || !user?.publicKey) {
      return { ok: false, message: 'No cloud-backed E2EE key found for this account yet.' };
    }
    try {
      const aesKey = await deriveKeyFromPassword(passphrase, user.keySalt);
      const restoredKey = await decryptPrivateKey(user.encryptedPrivateKey, aesKey);
      const matches = await verifyKeyPairMatch(restoredKey, user.publicKey);
      if (!matches) return { ok: false, message: 'Passphrase did not unlock your account key.' };
      await savePrivateKeyToDB(user.userId, restoredKey, user.publicKey);
      setPrivateKey(restoredKey);
      setIsPrivateKeyReady(true);
      setKeyInitializationError(null);
      return { ok: true, message: 'E2EE key unlocked and synced to this device!' };
    } catch {
      return { ok: false, message: 'Incorrect passphrase for backed-up key.' };
    }
  };

  const syncExistingKeyWithPassword = async (passphrase: string): Promise<{ ok: boolean; message: string }> => {
    if (!user || !token || !privateKey || !user.publicKey) {
      return { ok: false, message: 'No active unlocked E2EE key on this device.' };
    }
    try {
      const saltArray = window.crypto.getRandomValues(new Uint8Array(16));
      const newKeySalt = Array.from(saltArray).map(b => b.toString(16).padStart(2, '0')).join('');
      const aesKey = await deriveKeyFromPassword(passphrase, newKeySalt);
      const newEncryptedPrivateKey = await encryptPrivateKey(privateKey, aesKey);
      const response = await fetch(`${API_BASE}/api/auth/user/public-key`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
        body: JSON.stringify({ publicKey: user.publicKey, encryptedPrivateKey: newEncryptedPrivateKey, keySalt: newKeySalt })
      });
      const data = await response.json();
      if (!response.ok || !data.ok) return { ok: false, message: data.message || 'Could not sync key to server.' };
      setUser({ ...user, encryptedPrivateKey: newEncryptedPrivateKey, keySalt: newKeySalt });
      return { ok: true, message: 'E2EE key backed up with your password. Other devices can now sync!' };
    } catch {
      return { ok: false, message: 'Failed to encrypt/upload backup key.' };
    }
  };

  const exportPortableKeyBackup = async (): Promise<string> => {
    if (!privateKey) throw new Error('No unlocked private key to export.');
    const subtle = window.crypto.subtle;
    const exported = await subtle.exportKey('pkcs8', privateKey);
    const bytes = new Uint8Array(exported);
    let binary = '';
    for (let i = 0; i < bytes.byteLength; i++) binary += String.fromCharCode(bytes[i]);
    return `SPACE-KEY-V1:${window.btoa(binary)}`;
  };

  const importPortableKeyBackup = async (rawKey: string, escrowPassword?: string): Promise<{ ok: boolean; message: string }> => {
    if (!user?.userId || !user?.publicKey) return { ok: false, message: 'No account public key found.' };
    try {
      const cleaned = rawKey.trim().replace(/^SPACE-KEY-V1:/i, '').replace(/[\r\n\s]/g, '');
      const binary = window.atob(cleaned);
      const bytes = new Uint8Array(binary.length);
      for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
      const imported = await window.crypto.subtle.importKey(
        'pkcs8',
        bytes.buffer,
        { name: 'RSA-OAEP', hash: 'SHA-256' },
        true,
        ['decrypt']
      );
      const matches = await verifyKeyPairMatch(imported, user.publicKey);
      if (!matches) return { ok: false, message: 'That transfer key does not match this account.' };
      await savePrivateKeyToDB(user.userId, imported, user.publicKey);
      setPrivateKey(imported);
      setIsPrivateKeyReady(true);
      setKeyInitializationError(null);
      if (escrowPassword && token) {
        const saltArray = window.crypto.getRandomValues(new Uint8Array(16));
        const newKeySalt = Array.from(saltArray).map(b => b.toString(16).padStart(2, '0')).join('');
        const aesKey = await deriveKeyFromPassword(escrowPassword, newKeySalt);
        const newEncryptedPrivateKey = await encryptPrivateKey(imported, aesKey);
        await fetch(`${API_BASE}/api/auth/user/public-key`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
          body: JSON.stringify({ publicKey: user.publicKey, encryptedPrivateKey: newEncryptedPrivateKey, keySalt: newKeySalt })
        }).catch(() => {});
      }
      return { ok: true, message: 'E2EE key imported! All past chats are unlocked.' };
    } catch {
      return { ok: false, message: 'Invalid transfer key format.' };
    }
  };

  const resetAndRotateE2EEKeys = async (escrowPassword?: string): Promise<{ ok: boolean; message: string }> => {
    if (!user || !token) return { ok: false, message: 'Sign in first.' };
    try {
      const pair = await generateE2EEKeyPair();
      await savePrivateKeyToDB(user.userId, pair.privateKey, pair.publicKeyPem);
      let newEncryptedPrivateKey = '';
      let newKeySalt = '';
      if (escrowPassword) {
        const saltArray = window.crypto.getRandomValues(new Uint8Array(16));
        newKeySalt = Array.from(saltArray).map(b => b.toString(16).padStart(2, '0')).join('');
        const aesKey = await deriveKeyFromPassword(escrowPassword, newKeySalt);
        newEncryptedPrivateKey = await encryptPrivateKey(pair.privateKey, aesKey);
      }
      const res = await fetch(`${API_BASE}/api/auth/user/public-key`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
        body: JSON.stringify({
          publicKey: pair.publicKeyPem,
          encryptedPrivateKey: newEncryptedPrivateKey || undefined,
          keySalt: newKeySalt || undefined
        })
      });
      const data = await res.json();
      if (!res.ok || !data.ok) return { ok: false, message: data.message || 'Failed to rotate keys.' };
      setPrivateKey(pair.privateKey);
      setUser({ ...user, publicKey: pair.publicKeyPem, encryptedPrivateKey: newEncryptedPrivateKey || user.encryptedPrivateKey, keySalt: newKeySalt || user.keySalt });
      setIsPrivateKeyReady(true);
      setKeyInitializationError(null);
      return { ok: true, message: 'Fresh E2EE keys generated.' };
    } catch {
      return { ok: false, message: 'Key rotation failed.' };
    }
  };

  const login = (userData: User, authToken: string, password?: string) => {
    setUser(userData)
    setToken(authToken)
    localStorage.setItem('token', authToken)
    // Set Frutiger theme as default on login
    document.documentElement.setAttribute('data-theme', localStorage.getItem('theme') || 'frutiger-metro')
    // Render Dashboard immediately while E2EE key restore/verification runs concurrently
    setIsAuthenticated(true)
    void initCipher(userData, authToken, password)
  }

  const logout = () => {
    setUser(null)
    setToken(null)
    setPrivateKey(null)
    setIsAuthenticated(false)
    setIsPrivateKeyReady(false)
    setKeyInitializationError(null)
    localStorage.removeItem('token')
  }

  const verifyToken = async () => {
    const storedToken = localStorage.getItem('token')
    if (storedToken) {
      try {
        const response = await fetch(`${API_BASE}/api/auth/verify-token`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ token: storedToken })
        })
        const data = await response.json()
        if (data.ok && data.user) {
          setUser(data.user)
          setToken(storedToken)
          // Set Frutiger theme as default on token verification
          document.documentElement.setAttribute('data-theme', localStorage.getItem('theme') || 'frutiger-metro')
          setIsAuthenticated(true)
          setIsLoading(false)
          void initCipher(data.user, storedToken)
          return
        } else {
          localStorage.removeItem('token')
        }
      } catch (error) {
        console.error('Token verification failed:', error)
        localStorage.removeItem('token')
      } finally {
        setIsLoading(false)
      }
    } else {
      setIsLoading(false)
    }
  }

  useEffect(() => {
    verifyToken()
  }, [])

  const contextValue: AuthContextType = {
    user,
    setUser,
    token,
    privateKey,
    isAuthenticated,
    isLoading,
    isPrivateKeyReady,
    keyInitializationError,
    login,
    logout,
    verifyToken,
    retryKeyInitialization,
    unlockEscrowedKey,
    syncExistingKeyWithPassword,
    exportPortableKeyBackup,
    importPortableKeyBackup,
    resetAndRotateE2EEKeys
  };

  if (typeof window !== 'undefined') {
    (window as any).__SPACE_AUTH_ACTIVE_VALUE__ = contextValue;
  }

  return (
    <AuthContext.Provider value={contextValue}>
      {children}
    </AuthContext.Provider>
  );
}
