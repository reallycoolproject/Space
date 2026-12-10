import { useEffect, useState } from 'react';
import {
  Wifi,
  WifiOff,
  RefreshCw,
  Eye,
  EyeOff,
  ShieldAlert,
  ShieldCheck,
  KeyRound,
  Mail,
  Lock,
  User,
  CheckCircle2,
  AlertTriangle,
  ChevronDown,
  ChevronUp,
  HelpCircle,
  Palette,
} from 'lucide-react';
import {
  API_BASE,
  discoverSpaceServersOnWifi,
  probeSpaceServer,
  setApiBaseUrl,
  type BackendProbeResult,
} from '../config';
import { useAuth } from '../contexts/AuthContext';
import { useThemeCustomization } from '../contexts/ThemeContext';
import { MobileSupportSheet } from './MobileSupportSheet';

type AuthMode = 'signin' | 'register' | 'forgot';

const QUICK_AUTH_THEMES = [
  { id: 'frutiger-aero', label: 'Aero' },
  { id: 'frutiger-metro', label: 'Metro' },
  { id: 'frutiger-eco', label: 'Eco' },
  { id: 'frutiger-aqua', label: 'Aqua' },
  { id: 'frutiger-glacier', label: 'Glacier' },
  { id: 'frutiger-aurora', label: 'Aurora' },
  { id: 'y2k', label: 'Y2K' },
  { id: 'superflat-pop', label: 'Pop' },
];

export function MobileAuthScreen() {
  const { login } = useAuth();
  const { currentTheme, transitionToTheme } = useThemeCustomization();
  const [authMode, setAuthMode] = useState<AuthMode>('signin');
  const [identifier, setIdentifier] = useState('');
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [recoveryKeyInput, setRecoveryKeyInput] = useState('');
  const [recoveryVerified, setRecoveryVerified] = useState(false);
  const [showPassword, setShowPassword] = useState(false);
  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const [emailStatus, setEmailStatus] = useState<{ checking: boolean; valid?: boolean; message?: string }>({
    checking: false,
  });
  const [usernameStatus, setUsernameStatus] = useState<{ checking: boolean; available?: boolean; message?: string }>({
    checking: false,
  });
  const [pwnedState, setPwnedState] = useState<{ checking: boolean; isPwned: boolean; breachCount: number }>({
    checking: false,
    isPwned: false,
    breachCount: 0,
  });
  const [ignoreBreachWarning, setIgnoreBreachWarning] = useState(false);

  const [probe, setProbe] = useState<BackendProbeResult | null>(null);
  const [isProbing, setIsProbing] = useState(true);
  const [isScanningWifi, setIsScanningWifi] = useState(false);
  const [discoveredServers, setDiscoveredServers] = useState<BackendProbeResult[]>([]);
  const [showServerPanel, setShowServerPanel] = useState(false);
  const [showThemeBar, setShowThemeBar] = useState(false);
  const [customUrl, setCustomUrl] = useState(API_BASE || 'http://192.168.1.8:3000');
  const [showSupport, setShowSupport] = useState(false);

  useEffect(() => {
    let active = true;
    const checkInitialConnection = async () => {
      setIsProbing(true);
      const target = API_BASE || 'http://192.168.1.8:3000';
      const result = await probeSpaceServer(target);
      if (!active) return;

      if (result.ok) {
        setProbe(result);
        setIsProbing(false);
        return;
      }

      const alreadyAutoTried = window.sessionStorage.getItem('space_mobile_autodiscover_tried') === '1';
      if (!alreadyAutoTried) {
        window.sessionStorage.setItem('space_mobile_autodiscover_tried', '1');
        setIsScanningWifi(true);
        const found = await discoverSpaceServersOnWifi([target]);
        if (!active) return;
        setDiscoveredServers(found);
        setIsScanningWifi(false);
        if (found.length > 0 && found[0].url !== target) {
          setApiBaseUrl(found[0].url, true);
          return;
        }
        if (found.length > 0) {
          setProbe(found[0]);
          setIsProbing(false);
          return;
        }
      }

      setProbe(result);
      setIsProbing(false);
      setShowServerPanel(true);
    };

    void checkInitialConnection();
    return () => {
      active = false;
    };
  }, []);

  const handleTestServer = async (urlToTest: string) => {
    setIsProbing(true);
    const result = await probeSpaceServer(urlToTest);
    setProbe(result);
    setIsProbing(false);
    return result;
  };

  const handleScanWifi = async () => {
    setIsScanningWifi(true);
    const found = await discoverSpaceServersOnWifi([customUrl]);
    setDiscoveredServers(found);
    setIsScanningWifi(false);
    if (found.length > 0) {
      setCustomUrl(found[0].url);
      setProbe(found[0]);
      if (found[0].url !== API_BASE) {
        setApiBaseUrl(found[0].url, true);
      }
    }
  };

  useEffect(() => {
    if (authMode !== 'register') return;
    const trimmed = username.trim();
    if (trimmed.length < 3) {
      setUsernameStatus({ checking: false });
      return;
    }
    const timer = window.setTimeout(async () => {
      setUsernameStatus({ checking: true });
      try {
        const res = await fetch(`${API_BASE}/api/auth/check-username`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ username: trimmed }),
        });
        const data = await res.json();
        setUsernameStatus({ checking: false, available: Boolean(data.available), message: data.message });
      } catch {
        setUsernameStatus({ checking: false });
      }
    }, 350);
    return () => window.clearTimeout(timer);
  }, [username, authMode]);

  useEffect(() => {
    if (authMode !== 'register') return;
    const trimmed = identifier.trim();
    if (!trimmed.includes('@') || !trimmed.includes('.')) {
      setEmailStatus({ checking: false });
      return;
    }
    const timer = window.setTimeout(async () => {
      setEmailStatus({ checking: true });
      try {
        const res = await fetch(`${API_BASE}/api/auth/check-email`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ email: trimmed }),
        });
        const data = await res.json();
        setEmailStatus({ checking: false, valid: Boolean(data.ok), message: data.message });
      } catch {
        setEmailStatus({ checking: false });
      }
    }, 450);
    return () => window.clearTimeout(timer);
  }, [identifier, authMode]);

  useEffect(() => {
    if (authMode !== 'register') return;
    if (password.length < 6) {
      setPwnedState({ checking: false, isPwned: false, breachCount: 0 });
      return;
    }
    setIgnoreBreachWarning(false);
    const timer = window.setTimeout(async () => {
      setPwnedState((prev) => ({ ...prev, checking: true }));
      try {
        const res = await fetch(`${API_BASE}/api/auth/check-password`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ password }),
        });
        const data = await res.json();
        setPwnedState({
          checking: false,
          isPwned: Boolean(data.isPwned),
          breachCount: Number(data.breachCount || 0),
        });
      } catch {
        setPwnedState({ checking: false, isPwned: false, breachCount: 0 });
      }
    }, 450);
    return () => window.clearTimeout(timer);
  }, [password, authMode]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setNotice('');

    if (authMode === 'forgot') {
      if (!recoveryVerified) {
        if (!identifier.trim() || !recoveryKeyInput.trim()) {
          setError('Enter your email/username and E2EE recovery key.');
          return;
        }
        setIsLoading(true);
        try {
          const res = await fetch(`${API_BASE}/api/auth/forgot-password/verify-recovery`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ identifier: identifier.trim(), recoveryKey: recoveryKeyInput.trim() }),
          });
          const data = await res.json();
          if (!res.ok || !data.ok) {
            setError(data.message || 'Invalid recovery key or account.');
            return;
          }
          setRecoveryVerified(true);
          setNotice('Recovery key verified! Set your new password below.');
        } catch (err) {
          setError(err instanceof Error ? err.message : 'Cannot reach Space server.');
        } finally {
          setIsLoading(false);
        }
        return;
      }

      if (password.length < 6 || password !== confirmPassword) {
        setError('Passwords must match and be at least 6 characters.');
        return;
      }
      setIsLoading(true);
      try {
        const res = await fetch(`${API_BASE}/api/auth/forgot-password/reset`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            identifier: identifier.trim(),
            recoveryKey: recoveryKeyInput.trim(),
            newPassword: password,
          }),
        });
        const data = await res.json();
        if (!res.ok || !data.ok) {
          setError(data.message || 'Password reset failed.');
          return;
        }
        setAuthMode('signin');
        setRecoveryVerified(false);
        setPassword('');
        setConfirmPassword('');
        setRecoveryKeyInput('');
        setNotice('Password updated! Sign in with your new password.');
      } catch (err) {
        setError(err instanceof Error ? err.message : 'Cannot reach Space server.');
      } finally {
        setIsLoading(false);
      }
      return;
    }

    if (authMode === 'register') {
      if (!identifier.trim() || !username.trim() || !password) {
        setError('Please fill in email, username, and password.');
        return;
      }
      if (password !== confirmPassword) {
        setError('Passwords do not match.');
        return;
      }
      if (pwnedState.isPwned && !ignoreBreachWarning) {
        setError('Change this exposed password or confirm the warning checkbox below.');
        return;
      }
    }

    setIsLoading(true);
    try {
      const endpoint = authMode === 'signin' ? '/api/auth/login' : '/api/auth/signup';
      const payload =
        authMode === 'signin'
          ? { identifier: identifier.trim(), password, provider: 'local' }
          : {
              email: identifier.trim(),
              username: username.trim(),
              password,
              provider: 'local',
              allowBreachedPassword: ignoreBreachWarning,
            };

      const res = await fetch(`${API_BASE}${endpoint}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      });
      const data = await res.json();
      if (!res.ok || !data.ok) {
        if (data.isPwned) {
          setPwnedState({ checking: false, isPwned: true, breachCount: data.breachCount || 0 });
        }
        setError(data.message || 'Authentication failed.');
        return;
      }

      login(data.user, data.token, password);
    } catch (err) {
      const detail = err instanceof Error ? err.message : 'Network error';
      setError(`Could not connect to ${API_BASE || 'server'} (${detail}). Check your Wi-Fi connection above.`);
      setShowServerPanel(true);
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div className="dashboard-shell frutiger-shell-bg min-h-[100dvh] w-full flex flex-col justify-between overflow-y-auto px-4 py-5 mobile-safe-top mobile-safe-bottom-bar relative">
      {/* Subtle 2000s Aero Ambient Aura */}
      <div
        aria-hidden="true"
        className="pointer-events-none fixed -top-24 -right-20 w-72 h-72 rounded-full opacity-35 blur-3xl"
        style={{ background: 'radial-gradient(circle, var(--app-accent), transparent 70%)' }}
      />
      <div
        aria-hidden="true"
        className="pointer-events-none fixed -bottom-24 -left-20 w-72 h-72 rounded-full opacity-25 blur-3xl"
        style={{ background: 'radial-gradient(circle, var(--app-accent-secondary, var(--app-accent)), transparent 70%)' }}
      />

      <div className="w-full max-w-md mx-auto flex flex-col gap-4 relative z-10">
        {/* Top Row: Server Status & Quick Frutiger Theme Switch */}
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => setShowServerPanel((v) => !v)}
            className="flex-1 min-w-0 frutiger-card rounded-2xl px-3 py-2.5 flex items-center justify-between gap-2 text-left"
          >
            <div className="flex items-center gap-2 min-w-0">
              <span
                className={`h-2.5 w-2.5 rounded-full shrink-0 ${
                  isProbing || isScanningWifi
                    ? 'bg-amber-400 animate-pulse'
                    : probe?.ok
                      ? 'bg-emerald-500 shadow-[0_0_8px_#10b981]'
                      : 'bg-rose-500'
                }`}
              />
              <div className="min-w-0">
                <p className="text-xs font-bold text-[var(--text-primary)] truncate">
                  {isScanningWifi
                    ? 'Finding laptop on Wi-Fi...'
                    : isProbing
                      ? 'Checking server...'
                      : probe?.ok
                        ? `Live • ${probe.latencyMs}ms`
                        : 'Server offline'}
                </p>
                <p className="text-[11px] text-[var(--text-secondary)] truncate">{API_BASE}</p>
              </div>
            </div>
            <div className="flex items-center gap-1 shrink-0 text-[var(--text-secondary)]">
              {probe?.ok ? <Wifi className="w-4 h-4 text-emerald-500" /> : <WifiOff className="w-4 h-4 text-rose-500" />}
              {showServerPanel ? <ChevronUp className="w-4 h-4" /> : <ChevronDown className="w-4 h-4" />}
            </div>
          </button>

          <button
            type="button"
            onClick={() => setShowThemeBar((v) => !v)}
            className="frutiger-card rounded-2xl px-3 py-2.5 flex items-center gap-1.5 text-xs font-bold text-[var(--text-primary)] shrink-0"
            title="Switch Space Theme"
          >
            <Palette className="w-4 h-4 text-[var(--app-accent)]" />
            <span>Theme</span>
          </button>
        </div>

        {/* Theme Switch Strip */}
        {showThemeBar && (
          <div className="frutiger-card rounded-2xl p-2 flex gap-1.5 overflow-x-auto no-scrollbar" data-no-swipe="true">
            {QUICK_AUTH_THEMES.map((t) => (
              <button
                key={t.id}
                type="button"
                onClick={() => transitionToTheme(t.id)}
                className={`shrink-0 px-3 py-1.5 rounded-xl text-xs font-bold border transition-all ${
                  currentTheme === t.id
                    ? 'frutiger-gloss-pill'
                    : 'bg-[var(--app-panel)] border-[var(--app-border)] text-[var(--text-primary)]'
                }`}
              >
                {t.label}
              </button>
            ))}
          </div>
        )}

        {/* Expandable Wi-Fi Server Config */}
        {showServerPanel && (
          <div className="frutiger-card rounded-2xl p-3 space-y-2.5">
            <div className="flex gap-2">
              <input
                type="url"
                value={customUrl}
                onChange={(e) => setCustomUrl(e.target.value)}
                placeholder="http://192.168.1.8:3000"
                className="flex-1 min-w-0 rounded-xl matte-input px-3 py-2 text-sm"
              />
              <button
                type="button"
                onClick={async () => {
                  const res = await handleTestServer(customUrl);
                  if (res.ok && customUrl.trim().replace(/\/$/, '') !== API_BASE) {
                    setApiBaseUrl(customUrl, true);
                  }
                }}
                className="px-3.5 py-2 rounded-xl frutiger-gloss-pill text-xs font-bold shrink-0"
              >
                Save & Test
              </button>
            </div>

            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={() => void handleScanWifi()}
                disabled={isScanningWifi}
                className="flex items-center gap-1.5 px-3 py-2 rounded-xl frutiger-btn-success text-white text-xs font-bold disabled:opacity-50"
              >
                <RefreshCw className={`w-3.5 h-3.5 ${isScanningWifi ? 'animate-spin' : ''}`} />
                <span>Auto-Find Laptop on Wi-Fi</span>
              </button>
              <button
                type="button"
                onClick={() => setApiBaseUrl('http://127.0.0.1:3000', true)}
                className="px-3 py-2 rounded-xl frutiger-btn-light text-[var(--text-primary)] text-xs font-bold"
              >
                USB (127.0.0.1:3000)
              </button>
            </div>

            {discoveredServers.length > 0 && (
              <div className="space-y-1">
                <p className="text-[11px] font-bold text-[var(--text-secondary)]">Found on Wi-Fi:</p>
                {discoveredServers.map((srv) => (
                  <button
                    key={srv.url}
                    type="button"
                    onClick={() => setApiBaseUrl(srv.url, true)}
                    className="w-full flex items-center justify-between px-3 py-2 rounded-xl bg-emerald-500/15 border border-emerald-500/35 text-xs font-bold text-[var(--text-primary)]"
                  >
                    <span>{srv.url}</span>
                    <span>{srv.latencyMs}ms</span>
                  </button>
                ))}
              </div>
            )}

            {probe && !probe.ok && probe.error && (
              <p className="text-xs text-rose-500 font-semibold bg-rose-500/10 border border-rose-500/25 rounded-xl px-3 py-2">
                {probe.error}. Confirm your phone and laptop are on the same Wi-Fi and Space backend is running.
              </p>
            )}
          </div>
        )}

        {/* Glossy Frutiger Vista/Aero Main Auth Window */}
        <div
          className="frutiger-card rounded-3xl overflow-hidden shadow-2xl"
          style={{ background: 'var(--app-panel)' }}
        >
          {/* Classic 2000s Window Title Strip */}
          <div className="frutiger-glass-header px-4 py-2.5 border-b border-[var(--app-border)] flex items-center justify-between">
            <div className="flex items-center gap-2">
              <img src="/logo.png" alt="Space" className="w-6 h-6 rounded-md object-contain" />
              <span className="text-xs font-extrabold tracking-wide text-[var(--text-primary)]">
                Space · Good chats. Your kind of space.
              </span>
            </div>
            <div className="flex items-center gap-1">
              <span className="w-2.5 h-2.5 rounded-full bg-emerald-400 border border-emerald-600/30" />
              <span className="w-2.5 h-2.5 rounded-full bg-amber-400 border border-amber-600/30" />
              <span className="w-2.5 h-2.5 rounded-full bg-sky-400 border border-sky-600/30" />
            </div>
          </div>

          <div className="p-5 space-y-4">
            <div className="text-center space-y-1">
              <div className="w-16 h-16 mx-auto rounded-2xl frutiger-card p-2 flex items-center justify-center aero-shimmer shadow-lg">
                <img src="/logo.png" alt="Space" className="w-full h-full object-contain" />
              </div>
              <h1 className="text-2xl font-black tracking-tight text-[var(--text-primary)] pt-1">
                {authMode === 'signin'
                  ? 'Welcome back to Space'
                  : authMode === 'register'
                    ? 'Join Space'
                    : 'Recover Account'}
              </h1>
              <p className="text-xs font-medium text-[var(--text-secondary)]">
                E2EE messages, voice channels, Spaces & synced themes — zero paywalls.
              </p>
            </div>

            {authMode !== 'forgot' && (
              <div className="grid grid-cols-2 gap-2 p-1 rounded-2xl bg-[var(--app-surface)] border border-[var(--app-border)]">
                <button
                  type="button"
                  onClick={() => {
                    setAuthMode('signin');
                    setError('');
                  }}
                  className={`py-2.5 rounded-xl text-xs font-extrabold transition-all ${
                    authMode === 'signin'
                      ? 'frutiger-gloss-pill'
                      : 'text-[var(--text-secondary)]'
                  }`}
                >
                  Sign In
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setAuthMode('register');
                    setError('');
                  }}
                  className={`py-2.5 rounded-xl text-xs font-extrabold transition-all ${
                    authMode === 'register'
                      ? 'frutiger-gloss-pill'
                      : 'text-[var(--text-secondary)]'
                  }`}
                >
                  Create Account
                </button>
              </div>
            )}

            <form onSubmit={handleSubmit} className="space-y-3">
              {error && (
                <div className="flex items-start gap-2 rounded-2xl bg-rose-500/15 border border-rose-500/35 px-3 py-2.5 text-xs font-semibold text-rose-500">
                  <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
                  <span>{error}</span>
                </div>
              )}
              {notice && (
                <div className="flex items-start gap-2 rounded-2xl bg-emerald-500/15 border border-emerald-500/35 px-3 py-2.5 text-xs font-semibold text-emerald-500">
                  <CheckCircle2 className="w-4 h-4 shrink-0 mt-0.5" />
                  <span>{notice}</span>
                </div>
              )}

              <div>
                <label className="block text-[11px] font-extrabold uppercase tracking-wider text-[var(--text-secondary)] mb-1">
                  {authMode === 'register' ? 'Real Email Address' : 'Email or Username'}
                </label>
                <div className="relative flex items-center">
                  <Mail className="w-4 h-4 text-[var(--text-secondary)] absolute left-3.5 pointer-events-none" />
                  <input
                    type={authMode === 'register' ? 'email' : 'text'}
                    value={identifier}
                    onChange={(e) => setIdentifier(e.target.value)}
                    autoCapitalize="none"
                    autoCorrect="off"
                    placeholder={authMode === 'register' ? 'you@proton.me or you@gmail.com' : 'username or email'}
                    className="w-full rounded-2xl matte-input pl-10 pr-4 py-3 text-base"
                  />
                </div>
                {authMode === 'register' && emailStatus.message && (
                  <p className={`mt-1 text-xs font-semibold ${emailStatus.valid ? 'text-emerald-500' : 'text-rose-500'}`}>
                    {emailStatus.message}
                  </p>
                )}
              </div>

              {authMode === 'register' && (
                <div>
                  <label className="block text-[11px] font-extrabold uppercase tracking-wider text-[var(--text-secondary)] mb-1">
                    Username
                  </label>
                  <div className="relative flex items-center">
                    <User className="w-4 h-4 text-[var(--text-secondary)] absolute left-3.5 pointer-events-none" />
                    <input
                      type="text"
                      value={username}
                      onChange={(e) => setUsername(e.target.value)}
                      autoCapitalize="none"
                      autoCorrect="off"
                      placeholder="choose_a_handle"
                      className="w-full rounded-2xl matte-input pl-10 pr-4 py-3 text-base"
                    />
                  </div>
                  {usernameStatus.message && (
                    <p className={`mt-1 text-xs font-semibold ${usernameStatus.available ? 'text-emerald-500' : 'text-rose-500'}`}>
                      {usernameStatus.message}
                    </p>
                  )}
                </div>
              )}

              {authMode === 'forgot' && (
                <div>
                  <label className="block text-[11px] font-extrabold uppercase tracking-wider text-[var(--text-secondary)] mb-1">
                    E2EE Recovery Key
                  </label>
                  <div className="relative flex items-center">
                    <KeyRound className="w-4 h-4 text-[var(--text-secondary)] absolute left-3.5 pointer-events-none" />
                    <input
                      type="text"
                      value={recoveryKeyInput}
                      onChange={(e) => setRecoveryKeyInput(e.target.value)}
                      disabled={recoveryVerified}
                      placeholder="XXXX-XXXX-XXXX-XXXX-..."
                      className="w-full rounded-2xl matte-input pl-10 pr-4 py-3 text-base disabled:opacity-60"
                    />
                  </div>
                </div>
              )}

              {(authMode !== 'forgot' || recoveryVerified) && (
                <div>
                  <label className="block text-[11px] font-extrabold uppercase tracking-wider text-[var(--text-secondary)] mb-1">
                    {authMode === 'forgot' ? 'New Password' : 'Password'}
                  </label>
                  <div className="relative flex items-center">
                    <Lock className="w-4 h-4 text-[var(--text-secondary)] absolute left-3.5 pointer-events-none" />
                    <input
                      type={showPassword ? 'text' : 'password'}
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      placeholder="Enter password"
                      className="w-full rounded-2xl matte-input pl-10 pr-12 py-3 text-base"
                    />
                    <button
                      type="button"
                      onClick={() => setShowPassword((v) => !v)}
                      className="absolute right-3 p-2 text-[var(--text-secondary)]"
                      aria-label="Toggle password visibility"
                    >
                      {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                    </button>
                  </div>
                </div>
              )}

              {(authMode === 'register' || (authMode === 'forgot' && recoveryVerified)) && (
                <div>
                  <label className="block text-[11px] font-extrabold uppercase tracking-wider text-[var(--text-secondary)] mb-1">
                    Confirm Password
                  </label>
                  <div className="relative flex items-center">
                    <ShieldCheck className="w-4 h-4 text-[var(--text-secondary)] absolute left-3.5 pointer-events-none" />
                    <input
                      type={showPassword ? 'text' : 'password'}
                      value={confirmPassword}
                      onChange={(e) => setConfirmPassword(e.target.value)}
                      placeholder="Repeat password"
                      className="w-full rounded-2xl matte-input pl-10 pr-4 py-3 text-base"
                    />
                  </div>
                </div>
              )}

              {authMode === 'register' && pwnedState.isPwned && (
                <div className="rounded-2xl bg-amber-500/15 border border-amber-500/40 p-3 space-y-2 text-xs text-[var(--text-primary)]">
                  <div className="flex items-start gap-2">
                    <ShieldAlert className="w-4 h-4 text-amber-500 shrink-0 mt-0.5" />
                    <p>
                      Exposed in <strong>{pwnedState.breachCount.toLocaleString()}</strong> known data breaches.
                      Choose a safer password or confirm below (Space bears no blame for breach reuse, though we will still help if compromised).
                    </p>
                  </div>
                  <label className="flex items-center gap-2 font-bold">
                    <input
                      type="checkbox"
                      checked={ignoreBreachWarning}
                      onChange={(e) => setIgnoreBreachWarning(e.target.checked)}
                      className="w-4 h-4 rounded"
                    />
                    <span>I understand — continue anyway</span>
                  </label>
                </div>
              )}

              <button
                type="submit"
                disabled={isLoading}
                className="w-full py-3.5 rounded-full aqua-button frutiger-gloss-pill text-sm font-extrabold disabled:opacity-60"
              >
                {isLoading
                  ? 'Connecting...'
                  : authMode === 'signin'
                    ? 'Sign In to Space'
                    : authMode === 'register'
                      ? 'Create Space Account'
                      : recoveryVerified
                        ? 'Reset Password'
                        : 'Verify Recovery Key'}
              </button>

              <div className="flex items-center justify-between pt-2 text-xs">
                {authMode === 'signin' ? (
                  <button
                    type="button"
                    onClick={() => {
                      setAuthMode('forgot');
                      setRecoveryVerified(false);
                      setError('');
                      setNotice('');
                    }}
                    className="text-[var(--app-accent)] font-bold"
                  >
                    Forgot password?
                  </button>
                ) : (
                  <button
                    type="button"
                    onClick={() => {
                      setAuthMode('signin');
                      setRecoveryVerified(false);
                      setError('');
                      setNotice('');
                    }}
                    className="text-[var(--app-accent)] font-bold"
                  >
                    Back to Sign In
                  </button>
                )}

                <button
                  type="button"
                  onClick={() => setShowSupport(true)}
                  className="flex items-center gap-1 text-[var(--text-secondary)] font-bold"
                >
                  <HelpCircle className="w-3.5 h-3.5" />
                  <span>Support & Tickets</span>
                </button>
              </div>
            </form>
          </div>
        </div>
      </div>

      <p className="text-center text-[11px] font-semibold text-[var(--text-secondary)] pt-4 relative z-10">
        Space Mobile • Frutiger Edition • Synced E2EE & Shared Database
      </p>

      {showSupport && <MobileSupportSheet onClose={() => setShowSupport(false)} />}
    </div>
  );
}
