import { lazy, Suspense, useState, useRef, useEffect } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { BrowserRouter as Router, Routes, Route, Link } from 'react-router-dom';
import { CheckCircle2, X, Lock, ShieldAlert, AlertTriangle, Loader2 } from 'lucide-react';
import FrutigerHomepage from './components/FrutigerHomepage';
import { ErrorBoundary } from './components/ErrorBoundary';
import OnboardingModal from './components/OnboardingModal';
import AdminRoute from './components/AdminRoute';
import { AuthProvider, useAuth } from './contexts/AuthContext';
import { ThemeProvider, useThemeCustomization } from './contexts/ThemeContext';
import { PainterMode } from './components/theme/PainterMode';
import { API_BASE, isTauriMobileOrDesktop, setApiBaseUrl } from './config';
import { deriveKeyFromPassword, decryptPrivateKey, encryptPrivateKey } from './utils/crypto';

// Heavy screens load on demand so the landing page and login stay fast on mobile.
const preloadDashboard = () => import('./components/Dashboard');
const Dashboard = lazy(preloadDashboard);
const AdminLogin = lazy(() => import('./pages/AdminLogin'));
const AdminDashboard = lazy(() => import('./pages/AdminDashboard'));
const QA = lazy(() => import('./pages/QA'));
const MoreInfo = lazy(() => import('./pages/MoreInfo'));
const Docs = lazy(() => import('./pages/Docs'));
const Contact = lazy(() => import('./pages/Contact'));
const Support = lazy(() => import('./pages/Support'));
const PrivacyPolicy = lazy(() => import('./pages/PrivacyPolicy'));
const TermsOfService = lazy(() => import('./pages/TermsOfService'));
const MyTickets = lazy(() => import('./pages/MyTickets'));
const ModeratorLogin = lazy(() => import('./pages/ModeratorLogin'));
const ModeratorDashboard = lazy(() => import('./pages/ModeratorDashboard'));
const CallPage = lazy(() => import('./pages/CallPage'));

function App() {
  const { login, user, isAuthenticated, isLoading } = useAuth();
  const [activeModal, setActiveModal] = useState<'auth' | null>(null);
  const [authMode, setAuthMode] = useState<'signin' | 'register' | 'forgot'>('signin');
  const [username, setUsername] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [recoveryKeyInput, setRecoveryKeyInput] = useState('');
  const [resetNotice, setResetNotice] = useState('');
  const [showServerConfig, setShowServerConfig] = useState(false);
  const [customServerUrl, setCustomServerUrl] = useState(() => (typeof window !== 'undefined' ? window.localStorage.getItem('space_api_url') || API_BASE : ''));
  const [usernameAvailable, setUsernameAvailable] = useState<boolean | null>(null);
  const [passwordStrength, setPasswordStrength] = useState<'weak' | 'medium' | 'strong'>('weak');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [emailStatus, setEmailStatus] = useState<{
    checking: boolean;
    available: boolean | null;
    valid: boolean | null;
    message: string | null;
  }>({ checking: false, available: null, valid: null, message: null });
  const [pwnedState, setPwnedState] = useState<{
    checking: boolean;
    isPwned: boolean;
    breachCount: number;
  }>({ checking: false, isPwned: false, breachCount: 0 });
  const [ignoreBreachWarning, setIgnoreBreachWarning] = useState(false);
  const pwnedDebounceTimer = useRef<NodeJS.Timeout | null>(null);
  const emailDebounceTimer = useRef<NodeJS.Timeout | null>(null);
  const [authError, setAuthError] = useState('');
  const [isAuthSubmitting, setIsAuthSubmitting] = useState(false);
  const [agreedToTerms, setAgreedToTerms] = useState(false);

  const handleAuthSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setAuthError('');
    setResetNotice('');
    setIsAuthSubmitting(true);
    try {
      if (authMode === 'forgot') {
        // 1. Verify recovery key
        const verifyRes = await fetch(`${API_BASE}/api/auth/forgot-password/verify-recovery`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ identifier: email, recoveryKey: recoveryKeyInput })
        });
        const verifyData = await verifyRes.json();
        if (!verifyRes.ok || !verifyData.ok) {
          setAuthError(verifyData.message || 'Invalid recovery key.');
          return;
        }

        // 2. Re-wrap E2EE private key with new password if backup exists
        let newEncryptedPrivateKey: string | undefined;
        let newKeySalt: string | undefined;
        if (verifyData.recoveryEncryptedPrivateKey && verifyData.recoveryKeySalt) {
          try {
            const oldWrap = await deriveKeyFromPassword(recoveryKeyInput.trim().toUpperCase(), verifyData.recoveryKeySalt);
            const priv = await decryptPrivateKey(verifyData.recoveryEncryptedPrivateKey, oldWrap);
            const saltArray = window.crypto.getRandomValues(new Uint8Array(16));
            newKeySalt = Array.from(saltArray).map(b => b.toString(16).padStart(2, '0')).join('');
            const newWrap = await deriveKeyFromPassword(password, newKeySalt);
            newEncryptedPrivateKey = await encryptPrivateKey(priv, newWrap);
          } catch (cryptoErr) {
            console.warn('Could not re-wrap recovery key backup:', cryptoErr);
          }
        }

        // 3. Complete reset
        const resetRes = await fetch(`${API_BASE}/api/auth/forgot-password/reset`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            resetToken: verifyData.resetToken,
            newPassword: password,
            newEncryptedPrivateKey,
            newKeySalt,
            allowBreachedPassword: ignoreBreachWarning
          })
        });
        const resetData = await resetRes.json();
        if (!resetRes.ok || !resetData.ok) {
          if (resetData.isPwned) {
            setPwnedState({ checking: false, isPwned: true, breachCount: resetData.breachCount || 0 });
          }
          setAuthError(resetData.message || 'Could not reset password.');
          return;
        }
        setAuthMode('signin');
        setPassword('');
        setConfirmPassword('');
        setRecoveryKeyInput('');
        setResetNotice('Password reset! Sign in with your new password.');
        return;
      }

      const endpoint = authMode === 'signin' ? '/api/auth/login' : '/api/auth/signup';
      const payload = authMode === 'signin'
        ? { identifier: email, password, provider: 'local' }
        : {
            email,
            username: authMode === 'register' ? username : undefined,
            password,
            provider: 'local',
            allowBreachedPassword: ignoreBreachWarning
          };

      console.log('Auth request:', { endpoint, payload, API_BASE });

      const response = await fetch(`${API_BASE}${endpoint}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
      });

      console.log('Auth response status:', response.status);
      const data = await response.json();
      console.log('Auth response data:', data);

      if (data.ok) {
        login(data.user, data.token, password);
        setActiveModal(null);
        // Preserve the selected theme or use the Frutiger Metro default.
        if (!localStorage.getItem('theme')) {
          document.documentElement.setAttribute('data-theme', 'frutiger-metro');
          localStorage.setItem('theme', 'frutiger-metro');
        } else {
          document.documentElement.setAttribute('data-theme', localStorage.getItem('theme') || 'frutiger-metro');
        }
      } else {
        if (data.isPwned) {
          setPwnedState({ checking: false, isPwned: true, breachCount: data.breachCount || 0 });
        }
        setAuthError(data.message || 'Authentication failed');
      }
    } catch (error) {
      console.error('Auth failed:', error);
      setAuthError('Network error. Please try again.');
    } finally {
      setIsAuthSubmitting(false);
    }
  };

  const handleOnboardingComplete = async (displayName: string, avatar?: string) => {
    const token = localStorage.getItem('token');
    if (!token) return;

    try {
      const response = await fetch(`${API_BASE}/api/auth/onboarding/complete`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Authorization': `Bearer ${token}`
        },
        body: JSON.stringify({ displayName, avatar })
      });

      const data = await response.json();
      if (data.ok) {
        login(data.user, token);
      }
    } catch (error) {
      console.error('Onboarding failed:', error);
      throw error;
    }
  };

  const checkUsernameAvailability = async (val: string) => {
    if (val.length < 3) { setUsernameAvailable(null); return; }
    try {
      const response = await fetch(`${API_BASE}/api/auth/check-username`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username: val })
      });
      const data = await response.json();
      setUsernameAvailable(data.available);
    } catch { setUsernameAvailable(null); }
  };

  const checkEmailAvailability = (val: string) => {
    if (emailDebounceTimer.current) clearTimeout(emailDebounceTimer.current);
    const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
    if (!emailRegex.test(val)) {
      setEmailStatus({
        checking: false,
        available: null,
        valid: false,
        message: val.length > 3 ? 'Invalid email format' : null
      });
      return;
    }

    setEmailStatus(prev => ({ ...prev, checking: true, message: null }));
    emailDebounceTimer.current = setTimeout(async () => {
      try {
        const response = await fetch(`${API_BASE}/api/auth/check-email`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ email: val })
        });
        const data = await response.json();
        if (response.ok && data.ok) {
          setEmailStatus({
            checking: false,
            available: data.available,
            valid: true,
            message: data.available ? 'Real email domain verified & available' : 'This email is already registered'
          });
        } else {
          setEmailStatus({
            checking: false,
            available: false,
            valid: false,
            message: data.message || 'The email domain does not exist or cannot receive mail.'
          });
        }
      } catch {
        setEmailStatus({ checking: false, available: null, valid: null, message: null });
      }
    }, 400);
  };

  const evaluatePasswordStrength = (pass: string) => {
    let strength = 0;
    if (pass.length >= 8) strength++;
    if (/[A-Z]/.test(pass)) strength++;
    if (/[0-9]/.test(pass)) strength++;
    if (/[^A-Za-z0-9]/.test(pass)) strength++;
    if (strength <= 1) setPasswordStrength('weak');
    else if (strength <= 2) setPasswordStrength('medium');
    else setPasswordStrength('strong');
  };

  const evaluatePasswordAndPwned = (pass: string) => {
    evaluatePasswordStrength(pass);
    if (pwnedDebounceTimer.current) clearTimeout(pwnedDebounceTimer.current);

    if (pass.length < 8) {
      setPwnedState({ checking: false, isPwned: false, breachCount: 0 });
      setIgnoreBreachWarning(false);
      return;
    }

    pwnedDebounceTimer.current = setTimeout(async () => {
      setPwnedState(prev => ({ ...prev, checking: true }));
      try {
        const response = await fetch(`${API_BASE}/api/auth/check-password`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ password: pass })
        });
        const data = await response.json();
        if (data.ok) {
          setPwnedState({
            checking: false,
            isPwned: Boolean(data.isPwned),
            breachCount: data.breachCount || 0
          });
          if (data.isPwned) {
            setIgnoreBreachWarning(false); // Reset acknowledgment so user must explicitly re-confirm
          }
        } else {
          setPwnedState({ checking: false, isPwned: false, breachCount: 0 });
        }
      } catch {
        setPwnedState({ checking: false, isPwned: false, breachCount: 0 });
      }
    }, 450);
  };

  const showOnboarding = Boolean(isAuthenticated && user && !user.hasCompletedOnboarding && !user.displayName);

  // Preload Dashboard chunk in parallel with token verification or auth modal entry
  useEffect(() => {
    if (localStorage.getItem('token') || activeModal === 'auth') {
      void preloadDashboard();
    }
  }, [activeModal]);

  if (isLoading) {
    return (
      <div className="min-h-screen flex items-center justify-center" style={{ background: 'var(--app-bg)' }}>
        <div className="flex flex-col items-center gap-4">
          <div
            className="w-12 h-12 rounded-full border-4 animate-spin"
            style={{ borderColor: 'var(--app-accent)', borderTopColor: 'transparent' }}
          />
          <p className="text-sm font-medium" style={{ color: 'var(--text-secondary)' }}>Loading Space…</p>
        </div>
      </div>
    );
  }

  if (isAuthenticated && !showOnboarding) {
    return (
      <ErrorBoundary>
        <Dashboard />
      </ErrorBoundary>
    );
  }

  return (
    <>
      {showOnboarding && (
        <OnboardingModal onComplete={handleOnboardingComplete} />
      )}

      {!isAuthenticated && (
        <FrutigerHomepage
          onSignIn={() => { void preloadDashboard(); setAuthMode('signin'); setActiveModal('auth'); }}
          onSignUp={() => { void preloadDashboard(); setAuthMode('register'); setActiveModal('auth'); }}
        />
      )}

      {/* ── Auth Modal ── */}
      <AnimatePresence>
        {activeModal === 'auth' && (
          <div className="fixed inset-0 z-50 flex items-center justify-center px-4">
            <motion.div
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              className="absolute inset-0 bg-black/40"
              onClick={() => setActiveModal(null)}
            />

            <motion.div
              initial={{ opacity: 0, scale: 0.95, y: 20 }}
              animate={{ opacity: 1, scale: 1, y: 0 }}
              exit={{ opacity: 0, scale: 0.95, y: 20 }}
              className="relative w-full max-w-md rounded-xl border border-[var(--app-border)] bg-[var(--app-panel)] p-7 shadow-2xl"
              onClick={e => e.stopPropagation()}
            >
              <button type="button" onClick={() => setActiveModal(null)} aria-label="Close sign-in" className="absolute right-4 top-4 flex h-8 w-8 items-center justify-center rounded-md text-[var(--text-secondary)] hover:bg-[var(--app-surface-hover)] hover:text-[var(--text-primary)]">
                <X className="w-4 h-4" />
              </button>
              <div className="text-center mb-8">
                <h2 className="text-2xl font-semibold text-[var(--text-primary)] mb-2">
                  {authMode === 'signin' ? 'Welcome back' : authMode === 'forgot' ? 'Reset password' : 'Create your account'}
                </h2>
                <p className="text-sm text-[var(--text-secondary)]">
                  {authMode === 'signin'
                    ? 'Sign in to continue to your conversations.'
                    : authMode === 'forgot'
                      ? 'Use your E2EE Recovery Key to reset your password safely.'
                      : 'Set up your private Space account.'}
                </p>
              </div>

              {resetNotice && (
                <div role="status" className="mb-4 rounded-lg border border-emerald-500/30 bg-emerald-500/10 p-3 text-sm font-medium text-emerald-300">
                  {resetNotice}
                </div>
              )}

              {authError && (
                <div role="alert" className="mb-6 rounded-lg border border-red-500/30 bg-red-500/10 p-3 text-sm font-medium text-red-300">
                  {authError}
                </div>
              )}

              <form onSubmit={handleAuthSubmit} className="space-y-4">
                {authMode === 'register' && (
                  <div>
                    <label className="block text-sm font-medium text-[var(--text-primary)] mb-2">Username</label>
                    <div className="relative">
                      <input
                        type="text"
                        required
                        value={username}
                        onChange={(e) => {
                          setUsername(e.target.value);
                          checkUsernameAvailability(e.target.value);
                        }}
                        className="w-full bg-[var(--bg-input)] border border-[var(--border-input)] text-[var(--text-input)] px-3 py-2.5 rounded-md focus:outline-none focus:ring-2 focus:ring-[var(--app-accent)]/40 placeholder-[var(--text-secondary)]/60"
                        placeholder="your_username"
                      />
                      {username.length >= 3 && usernameAvailable !== null && (
                        <div className="absolute right-4 top-1/2 -translate-y-1/2">
                          {usernameAvailable === true ? (
                            <CheckCircle2 className="w-5 h-5 text-green-500" />
                          ) : (
                            <span className="text-xs font-bold text-red-500 bg-red-50 px-2 py-1 rounded-md">Taken</span>
                          )}
                        </div>
                      )}
                    </div>
                  </div>
                )}

                <div>
                  <label className="block text-sm font-medium text-[var(--text-primary)] mb-2">
                    {authMode === 'signin' ? 'Username or Email' : 'Email'}
                  </label>
                  <div className="relative">
                    <input
                      type={authMode === 'signin' ? "text" : "email"}
                      required
                      value={email}
                      onChange={(e) => {
                        setEmail(e.target.value);
                        if (authMode === 'register') checkEmailAvailability(e.target.value);
                      }}
                      className="w-full bg-[var(--bg-input)] border border-[var(--border-input)] text-[var(--text-input)] px-3 py-2.5 rounded-md focus:outline-none focus:ring-2 focus:ring-[var(--app-accent)]/40 placeholder-[var(--text-secondary)]/60"
                      placeholder={authMode === 'signin' ? 'username or email' : 'you@example.com'}
                    />
                    {authMode === 'register' && email.length > 3 && (
                      <div className="absolute right-3.5 top-1/2 -translate-y-1/2 flex items-center gap-1">
                        {emailStatus.checking ? (
                          <Loader2 className="w-4 h-4 animate-spin text-[var(--text-secondary)]" />
                        ) : emailStatus.valid === true && emailStatus.available === true ? (
                          <CheckCircle2 className="w-4 h-4 text-emerald-400" />
                        ) : emailStatus.valid === false || emailStatus.available === false ? (
                          <span className="text-[10px] font-bold text-red-400 bg-red-500/10 px-2 py-0.5 rounded border border-red-500/20">
                            {emailStatus.available === false && emailStatus.valid === true ? 'Taken' : 'Invalid'}
                          </span>
                        ) : null}
                      </div>
                    )}
                  </div>
                  {authMode === 'register' && email.length > 3 && (
                    <div className="mt-1.5 flex items-center gap-1.5 text-xs">
                      {emailStatus.checking ? (
                        <span className="text-[var(--text-secondary)] flex items-center gap-1">
                          <Loader2 className="w-3.5 h-3.5 animate-spin" /> Verifying email domain...
                        </span>
                      ) : emailStatus.valid === true && emailStatus.available === true ? (
                        <span className="text-emerald-400 font-medium flex items-center gap-1">
                          <CheckCircle2 className="w-3.5 h-3.5 text-emerald-400" /> Real email verified & available
                        </span>
                      ) : emailStatus.message ? (
                        <span className="text-red-400 font-medium flex items-center gap-1">
                          <AlertTriangle className="w-3.5 h-3.5 text-red-400 shrink-0" /> {emailStatus.message}
                        </span>
                      ) : null}
                    </div>
                  )}
                </div>

                {authMode === 'forgot' && (
                  <div>
                    <label className="block text-sm font-medium text-[var(--text-primary)] mb-2">E2EE Recovery Key</label>
                    <input
                      type="text"
                      required
                      value={recoveryKeyInput}
                      onChange={(e) => setRecoveryKeyInput(e.target.value)}
                      className="w-full bg-[var(--bg-input)] border border-[var(--border-input)] text-[var(--text-input)] px-3 py-2.5 rounded-md font-mono text-sm focus:outline-none focus:ring-2 focus:ring-[var(--app-accent)]/40 placeholder-[var(--text-secondary)]/60"
                      placeholder="XXXX-XXXX-XXXX-XXXX-XXXX-XXXX"
                    />
                  </div>
                )}

                <div>
                  <div className="flex items-center justify-between mb-2">
                    <label className="block text-sm font-medium text-[var(--text-primary)]">{authMode === 'forgot' ? 'New Password' : 'Password'}</label>
                    {authMode === 'signin' && (
                      <button
                        type="button"
                        onClick={() => { setAuthMode('forgot'); setAuthError(''); setResetNotice(''); setPassword(''); }}
                        className="text-xs font-medium text-[var(--app-accent)] hover:underline"
                      >
                        Forgot password?
                      </button>
                    )}
                    {(authMode === 'register' || authMode === 'forgot') && pwnedState.checking && (
                      <span className="text-[11px] text-[var(--text-secondary)] flex items-center gap-1">
                        <Loader2 className="w-3 h-3 animate-spin" /> Checking breach database...
                      </span>
                    )}
                  </div>
                  <input
                    type="password"
                    required
                    value={password}
                    onChange={(e) => {
                      setPassword(e.target.value);
                      if (authMode === 'register' || authMode === 'forgot') evaluatePasswordAndPwned(e.target.value);
                    }}
                    className="w-full bg-[var(--bg-input)] border border-[var(--border-input)] text-[var(--text-input)] px-3 py-2.5 rounded-md focus:outline-none focus:ring-2 focus:ring-[var(--app-accent)]/40 placeholder-[var(--text-secondary)]/60"
                    placeholder="••••••••"
                  />
                  {(authMode === 'register' || authMode === 'forgot') && password.length > 0 && (
                    <div className="mt-3 flex gap-2">
                      <div className={`h-1.5 flex-1 rounded-full ${passwordStrength === 'weak' ? 'bg-red-500' : passwordStrength === 'medium' ? 'bg-yellow-500' : 'bg-green-500'}`} />
                      <div className={`h-1.5 flex-1 rounded-full ${passwordStrength === 'medium' || passwordStrength === 'strong' ? (passwordStrength === 'medium' ? 'bg-yellow-500' : 'bg-green-500') : 'bg-[#8B4513]/20'}`} />
                      <div className={`h-1.5 flex-1 rounded-full ${passwordStrength === 'strong' ? 'bg-green-500' : 'bg-[#8B4513]/20'}`} />
                    </div>
                  )}

                  {/* HaveIBeenPwned Compromised Password Warning */}
                  {(authMode === 'register' || authMode === 'forgot') && pwnedState.isPwned && (
                    <div className="mt-3.5 p-3.5 rounded-xl border border-amber-500/40 bg-amber-500/10 text-left space-y-2.5">
                      <div className="flex items-start gap-2.5">
                        <ShieldAlert className="w-5 h-5 text-amber-400 shrink-0 mt-0.5" />
                        <div>
                          <p className="text-xs font-bold text-amber-200 uppercase tracking-wide">
                            Compromised Password Warning
                          </p>
                          <p className="text-xs text-[var(--text-secondary)] mt-1 leading-relaxed">
                            This password has appeared in <strong className="text-amber-300 font-bold">{pwnedState.breachCount.toLocaleString()}</strong> known data breach(es) on <em className="italic">Have I Been Pwned</em>. Compromised passwords leave accounts vulnerable to credential stuffing.
                          </p>
                          <p className="text-[11px] text-amber-200/90 font-medium mt-1">
                            You cannot proceed with this password unless you change it or explicitly accept the security risk below.
                          </p>
                        </div>
                      </div>

                      <div className="pt-2.5 border-t border-amber-500/20">
                        <label className="flex items-start gap-2.5 cursor-pointer select-none">
                          <input
                            type="checkbox"
                            checked={ignoreBreachWarning}
                            onChange={(e) => setIgnoreBreachWarning(e.target.checked)}
                            className="mt-0.5 h-4 w-4 rounded border-amber-400 accent-amber-500 cursor-pointer shrink-0"
                          />
                          <div className="space-y-1 text-xs">
                            <span className="font-semibold text-amber-300">
                              I understand the risks and choose to use this password anyway
                            </span>
                            <p className="text-[11px] text-[var(--text-secondary)] leading-relaxed">
                              <strong className="text-amber-200">Liability Notice:</strong> Because you were explicitly warned upon sign-up, Space assumes no responsibility or liability for unauthorized account access resulting from the use of a known breached password. <span className="text-[var(--text-primary)]">However, our security and support team will always help you recover and secure your account if you ever experience unauthorized access.</span>
                            </p>
                          </div>
                        </label>
                      </div>
                    </div>
                  )}
                </div>

                {(authMode === 'register' || authMode === 'forgot') && (
                  <div>
                    <label className="block text-sm font-medium text-[var(--text-primary)] mb-2">Confirm Password</label>
                    <input
                      type="password"
                      required
                      value={confirmPassword}
                      onChange={(e) => setConfirmPassword(e.target.value)}
                      className={`w-full bg-[var(--bg-input)] border text-[var(--text-input)] px-3 py-2.5 rounded-md focus:outline-none focus:ring-2 focus:ring-[var(--app-accent)]/40 placeholder-[var(--text-secondary)]/60 ${
                        confirmPassword.length > 0 && confirmPassword !== password 
                          ? 'border-red-500 focus:ring-red-500' 
                          : 'border-[var(--border-input)]'
                      }`}
                      placeholder="••••••••"
                    />
                    {confirmPassword.length > 0 && confirmPassword !== password && (
                      <p className="text-red-500 text-xs font-bold mt-2">Passwords do not match</p>
                    )}
                  </div>
                )}

                {authMode === 'register' && (
                  <div className="mt-3.5 flex items-start gap-2.5">
                    <input
                      type="checkbox"
                      id="terms-checkbox"
                      required
                      checked={agreedToTerms}
                      onChange={(e) => setAgreedToTerms(e.target.checked)}
                      className="mt-0.5 h-4 w-4 rounded border-[var(--border-input)] accent-[var(--app-accent)] cursor-pointer"
                    />
                    <label htmlFor="terms-checkbox" className="text-xs text-[var(--text-secondary)] leading-relaxed select-none cursor-pointer">
                      I have read and agree to the{' '}
                      <Link to="/terms" target="_blank" className="text-[var(--app-accent)] font-semibold underline hover:text-[var(--app-accent-hover)]">
                        Terms of Service
                      </Link>{' '}
                      and{' '}
                      <Link to="/privacy" target="_blank" className="text-[var(--app-accent)] font-semibold underline hover:text-[var(--app-accent-hover)]">
                        Privacy Policy
                      </Link>.
                    </label>
                  </div>
                )}

                <button
                  type="submit"
                  disabled={
                    isAuthSubmitting ||
                    (authMode === 'register' && (
                      usernameAvailable === false ||
                      emailStatus.available === false ||
                      emailStatus.valid === false ||
                      emailStatus.checking ||
                      passwordStrength === 'weak' ||
                      password !== confirmPassword ||
                      !agreedToTerms ||
                      (pwnedState.isPwned && !ignoreBreachWarning)
                    )) ||
                    (authMode === 'forgot' && (
                      !recoveryKeyInput.trim() ||
                      passwordStrength === 'weak' ||
                      password !== confirmPassword ||
                      (pwnedState.isPwned && !ignoreBreachWarning)
                    ))
                  }
                  className="w-full py-3 mt-5 rounded-md bg-[var(--app-accent)] hover:bg-[var(--app-accent-hover)] text-[#10201d] font-semibold disabled:opacity-50 disabled:cursor-not-allowed"
                >
                  {isAuthSubmitting ? 'Please wait...' : authMode === 'signin' ? 'Sign in' : authMode === 'forgot' ? 'Reset password' : 'Create account'}
                </button>
              </form>

              <div className="mt-6 flex flex-col items-center gap-2 text-center">
                <button
                  type="button"
                  onClick={() => {
                    setAuthMode(authMode === 'signin' ? 'register' : 'signin');
                    setUsername('');
                    setEmail('');
                    setPassword('');
                    setConfirmPassword('');
                    setRecoveryKeyInput('');
                    setAuthError('');
                    setResetNotice('');
                    setEmailStatus({ checking: false, available: null, valid: null, message: null });
                    setPwnedState({ checking: false, isPwned: false, breachCount: 0 });
                    setIgnoreBreachWarning(false);
                  }}
                  className="text-[var(--app-accent)] font-medium hover:underline text-sm"
                >
                  {authMode === 'signin' ? 'Need an account? Register' : 'Back to Sign in'}
                </button>
                {(isTauriMobileOrDesktop() || showServerConfig) && (
                  <div className="w-full pt-2 border-t border-[var(--app-border)]/50 text-left">
                    {!showServerConfig ? (
                      <button
                        type="button"
                        onClick={() => setShowServerConfig(true)}
                        className="text-xs text-[var(--text-secondary)] hover:text-[var(--text-primary)] underline mx-auto block"
                      >
                        Server URL ({API_BASE || 'Auto'})
                      </button>
                    ) : (
                      <div className="mt-2 flex gap-2">
                        <input
                          type="url"
                          value={customServerUrl}
                          onChange={(e) => setCustomServerUrl(e.target.value)}
                          placeholder="http://127.0.0.1:3000 or https://api.yourdomain.com"
                          className="flex-1 bg-[var(--bg-input)] border border-[var(--border-input)] text-[var(--text-input)] px-2.5 py-1.5 rounded text-xs"
                        />
                        <button
                          type="button"
                          onClick={() => setApiBaseUrl(customServerUrl)}
                          className="px-3 py-1.5 rounded bg-[var(--app-accent)] text-[#10201d] text-xs font-bold"
                        >
                          Save
                        </button>
                      </div>
                    )}
                  </div>
                )}
              </div>
            </motion.div>
          </div>
        )}
      </AnimatePresence>

      {/* Insecure HTTP Warning on non-localhost LAN browsers (skip inside native Tauri Android/Desktop shells) */}
      {typeof window !== 'undefined' &&
        !window.crypto?.subtle &&
        window.location.protocol === 'http:' &&
        !['localhost', '127.0.0.1', 'tauri.localhost'].includes(window.location.hostname) &&
        !(window as any).__TAURI_INTERNALS__ &&
        /^(192\.168\.|10\.|172\.(1[6-9]|2\d|3[01])\.)/.test(window.location.hostname) && (
        <div className="fixed inset-0 z-[9999] flex items-center justify-center bg-black/85 p-4 backdrop-blur-md">
          <div className="w-full max-w-md rounded-2xl border border-[var(--app-border)] bg-[var(--app-panel)] p-6 text-center shadow-2xl">
            <div className="mx-auto mb-4 flex h-14 w-14 items-center justify-center rounded-2xl bg-amber-500/20 text-amber-400">
              <ShieldAlert className="h-7 w-7" />
            </div>
            <h2 className="mb-2 text-lg font-bold text-[var(--text-primary)]">HTTPS Required for Phone</h2>
            <p className="mb-5 text-sm text-[var(--text-secondary)] leading-relaxed">
              Mobile browsers (Safari & Chrome) disable encryption keys and microphones over plain HTTP (<code className="text-xs bg-black/30 px-1 py-0.5 rounded text-amber-300">http://...</code>).
              <br /><br />
              Tap below to switch to the secure HTTPS link where encryption and voice recording are fully enabled:
            </p>
            <a
              href={`https://${typeof window !== 'undefined' ? window.location.hostname : '192.168.1.3'}:5174`}
              className="inline-flex w-full items-center justify-center gap-2 rounded-xl frutiger-btn frutiger-btn-primary py-3 text-sm font-bold text-white shadow-lg"
            >
              <Lock className="w-4 h-4" /> Open via Fast Local Wi-Fi (HTTPS)
            </a>
          </div>
        </div>
      )}
    </>
  );
}

function PageFallback() {
  return (
    <div className="flex min-h-screen items-center justify-center" style={{ background: 'var(--app-bg)' }}>
      <div className="h-10 w-10 animate-spin rounded-full border-4" style={{ borderColor: 'var(--app-accent)', borderTopColor: 'transparent' }} />
    </div>
  );
}

function AppRouteContent() {
  return (
    <>
      <PainterMode />
      <div className="h-full w-full">
        <Suspense fallback={<PageFallback />}>
          <Routes>
          <Route path="/" element={<App />} />
          <Route path="/call" element={<CallPage />} />
          <Route path="/qa" element={<QA />} />
          <Route path="/more-info" element={<MoreInfo />} />
          <Route path="/docs" element={<Docs />} />
          <Route path="/contact" element={<Contact />} />
          <Route path="/support" element={<Support />} />
          <Route path="/privacy" element={<PrivacyPolicy />} />
          <Route path="/terms" element={<TermsOfService />} />
          <Route path="/my-tickets" element={<MyTickets />} />
          <Route path="/moderator/login" element={<ModeratorLogin />} />
          <Route path="/moderator/dashboard" element={<ModeratorDashboard />} />
          <Route path="/admin" element={<AdminLogin />} />
          <Route path="/admin/login" element={<AdminLogin />} />
          <Route path="/admin/dashboard" element={<AdminRoute><AdminDashboard /></AdminRoute>} />
          </Routes>
        </Suspense>
      </div>
    </>
  );
}

export default function AppWrapper() {
  return (
    <Router>
      <ThemeProvider>
        <AuthProvider>
          <AppRouteContent />
        </AuthProvider>
      </ThemeProvider>
    </Router>
  );
}
