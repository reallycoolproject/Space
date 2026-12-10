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
} from 'lucide-react';
import {
  API_BASE,
  discoverSpaceServersOnWifi,
  probeSpaceServer,
  setApiBaseUrl,
  type BackendProbeResult,
} from '../config';
import { useAuth } from '../contexts/AuthContext';
import { MobileSupportSheet } from './MobileSupportSheet';

type AuthMode = 'signin' | 'register' | 'forgot';

export function MobileAuthScreen() {
  const { login } = useAuth();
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

  // Live Rust server connection state
  const [probe, setProbe] = useState<BackendProbeResult | null>(null);
  const [isProbing, setIsProbing] = useState(true);
  const [isScanningWifi, setIsScanningWifi] = useState(false);
  const [discoveredServers, setDiscoveredServers] = useState<BackendProbeResult[]>([]);
  const [showServerPanel, setShowServerPanel] = useState(false);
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

      // Auto-discover on Wi-Fi once per session if default IP changed (e.g. laptop DHCP lease changed)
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

  // Username check on signup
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

  // Email DNS validation on signup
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

  // HaveIBeenPwned password check on signup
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
      setError(`Could not connect to ${API_BASE || 'server'} (${detail}). Check your Wi-Fi connection below.`);
      setShowServerPanel(true);
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div
      className="min-h-[100dvh] w-full flex flex-col justify-between overflow-y-auto px-5 py-6 mobile-safe-top mobile-safe-bottom-bar"
      style={{
        background: 'radial-gradient(circle at top right, rgba(41, 98, 255, 0.28), transparent 48%), var(--app-bg, #0e1531)',
        color: 'var(--text-primary, #f8fafc)',
      }}
    >
      <div className="w-full max-w-md mx-auto flex flex-col gap-5">
        {/* Live Rust Server Status Pill */}
        <div className="rounded-2xl border border-white/15 bg-black/30 backdrop-blur-md p-3">
          <button
            type="button"
            onClick={() => setShowServerPanel((v) => !v)}
            className="w-full flex items-center justify-between gap-2 text-left"
          >
            <div className="flex items-center gap-2.5 min-w-0">
              <span
                className={`h-2.5 w-2.5 rounded-full shrink-0 ${
                  isProbing || isScanningWifi
                    ? 'bg-amber-400 animate-pulse'
                    : probe?.ok
                      ? 'bg-emerald-400 shadow-[0_0_8px_#34d399]'
                      : 'bg-rose-500'
                }`}
              />
              <div className="min-w-0">
                <p className="text-xs font-bold truncate">
                  {isScanningWifi
                    ? 'Scanning Wi-Fi for Space laptop server...'
                    : isProbing
                      ? 'Checking server connection...'
                      : probe?.ok
                        ? `Connected • ${probe.latencyMs}ms`
                        : 'Server unreachable on Wi-Fi'}
                </p>
                <p className="text-[11px] text-white/60 truncate">{API_BASE}</p>
              </div>
            </div>
            <div className="flex items-center gap-1.5 text-white/70 shrink-0">
              {probe?.ok ? <Wifi className="w-4 h-4 text-emerald-400" /> : <WifiOff className="w-4 h-4 text-rose-400" />}
              {showServerPanel ? <ChevronUp className="w-4 h-4" /> : <ChevronDown className="w-4 h-4" />}
            </div>
          </button>

          {showServerPanel && (
            <div className="mt-3 pt-3 border-t border-white/10 space-y-2.5">
              <div className="flex gap-2">
                <input
                  type="url"
                  value={customUrl}
                  onChange={(e) => setCustomUrl(e.target.value)}
                  placeholder="http://192.168.1.8:3000"
                  className="flex-1 min-w-0 rounded-xl bg-white/10 border border-white/15 px-3 py-2 text-sm text-white placeholder:text-white/40 outline-none focus:border-sky-400"
                />
                <button
                  type="button"
                  onClick={async () => {
                    const res = await handleTestServer(customUrl);
                    if (res.ok && customUrl.trim().replace(/\/$/, '') !== API_BASE) {
                      setApiBaseUrl(customUrl, true);
                    }
                  }}
                  className="px-3.5 py-2 rounded-xl bg-sky-500 text-white text-xs font-bold shrink-0 active:scale-95"
                >
                  Save & Test
                </button>
              </div>

              <div className="flex flex-wrap gap-2">
                <button
                  type="button"
                  onClick={() => void handleScanWifi()}
                  disabled={isScanningWifi}
                  className="flex items-center gap-1.5 px-3 py-2 rounded-xl bg-emerald-500/20 border border-emerald-400/30 text-emerald-300 text-xs font-semibold active:scale-95 disabled:opacity-50"
                >
                  <RefreshCw className={`w-3.5 h-3.5 ${isScanningWifi ? 'animate-spin' : ''}`} />
                  Auto-Find on Wi-Fi
                </button>
                <button
                  type="button"
                  onClick={() => setApiBaseUrl('http://127.0.0.1:3000', true)}
                  className="px-3 py-2 rounded-xl bg-white/10 text-white/80 text-xs font-semibold"
                >
                  USB (127.0.0.1:3000)
                </button>
              </div>

              {discoveredServers.length > 0 && (
                <div className="space-y-1">
                  <p className="text-[11px] font-semibold text-white/60">Found on Wi-Fi:</p>
                  {discoveredServers.map((srv) => (
                    <button
                      key={srv.url}
                      type="button"
                      onClick={() => setApiBaseUrl(srv.url, true)}
                      className="w-full flex items-center justify-between px-3 py-2 rounded-xl bg-emerald-500/15 border border-emerald-400/30 text-xs text-emerald-200"
                    >
                      <span>{srv.url}</span>
                      <span>{srv.latencyMs}ms</span>
                    </button>
                  ))}
                </div>
              )}

              {probe && !probe.ok && probe.error && (
                <p className="text-[11px] text-rose-300 bg-rose-500/10 border border-rose-500/20 rounded-xl px-2.5 py-2">
                  {probe.error}. Make sure your phone and laptop are on the same Wi-Fi and Space backend is running on port 3000.
                </p>
              )}
            </div>
          )}
        </div>

        {/* App Brand Header */}
        <div className="flex flex-col items-center text-center pt-2">
          <div className="w-16 h-16 rounded-2xl overflow-hidden shadow-xl border border-white/20 bg-white/10 flex items-center justify-center mb-3">
            <img src="/logo.png" alt="Space" className="w-full h-full object-contain p-1.5" />
          </div>
          <h1 className="text-2xl font-extrabold tracking-tight">Welcome to Space</h1>
          <p className="text-sm text-white/70 mt-1">
            {authMode === 'signin'
              ? 'Sign in to your account & E2EE chats'
              : authMode === 'register'
                ? 'Create your account — free, E2EE, zero paywalls'
                : 'Reset password using your E2EE Recovery Key'}
          </p>
        </div>

        {/* Mode Switcher */}
        {authMode !== 'forgot' && (
          <div className="grid grid-cols-2 gap-1.5 p-1 rounded-2xl bg-black/30 border border-white/10">
            <button
              type="button"
              onClick={() => {
                setAuthMode('signin');
                setError('');
              }}
              className={`py-2.5 rounded-xl text-sm font-bold transition-all ${
                authMode === 'signin' ? 'bg-[var(--app-accent,#2962ff)] text-white shadow' : 'text-white/70'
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
              className={`py-2.5 rounded-xl text-sm font-bold transition-all ${
                authMode === 'register' ? 'bg-[var(--app-accent,#2962ff)] text-white shadow' : 'text-white/70'
              }`}
            >
              Create Account
            </button>
          </div>
        )}

        {/* Auth Form */}
        <form onSubmit={handleSubmit} className="space-y-3.5">
          {error && (
            <div className="flex items-start gap-2 rounded-2xl bg-rose-500/15 border border-rose-400/35 px-3.5 py-3 text-xs text-rose-200">
              <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5 text-rose-400" />
              <span>{error}</span>
            </div>
          )}
          {notice && (
            <div className="flex items-start gap-2 rounded-2xl bg-emerald-500/15 border border-emerald-400/35 px-3.5 py-3 text-xs text-emerald-200">
              <CheckCircle2 className="w-4 h-4 shrink-0 mt-0.5 text-emerald-400" />
              <span>{notice}</span>
            </div>
          )}

          <div>
            <label className="block text-xs font-bold uppercase tracking-wider text-white/65 mb-1.5">
              {authMode === 'register' ? 'Real Email Address' : 'Email or Username'}
            </label>
            <div className="relative flex items-center">
              <Mail className="w-4 h-4 text-white/50 absolute left-3.5 pointer-events-none" />
              <input
                type={authMode === 'register' ? 'email' : 'text'}
                value={identifier}
                onChange={(e) => setIdentifier(e.target.value)}
                autoCapitalize="none"
                autoCorrect="off"
                placeholder={authMode === 'register' ? 'you@proton.me or you@gmail.com' : 'username or email'}
                className="w-full rounded-2xl bg-white/10 border border-white/15 pl-10 pr-4 py-3.5 text-base text-white placeholder:text-white/40 outline-none focus:border-sky-400"
              />
            </div>
            {authMode === 'register' && emailStatus.message && (
              <p className={`mt-1 text-xs ${emailStatus.valid ? 'text-emerald-300' : 'text-rose-300'}`}>
                {emailStatus.message}
              </p>
            )}
          </div>

          {authMode === 'register' && (
            <div>
              <label className="block text-xs font-bold uppercase tracking-wider text-white/65 mb-1.5">Username</label>
              <div className="relative flex items-center">
                <User className="w-4 h-4 text-white/50 absolute left-3.5 pointer-events-none" />
                <input
                  type="text"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  autoCapitalize="none"
                  autoCorrect="off"
                  placeholder="choose_a_handle"
                  className="w-full rounded-2xl bg-white/10 border border-white/15 pl-10 pr-4 py-3.5 text-base text-white placeholder:text-white/40 outline-none focus:border-sky-400"
                />
              </div>
              {usernameStatus.message && (
                <p className={`mt-1 text-xs ${usernameStatus.available ? 'text-emerald-300' : 'text-rose-300'}`}>
                  {usernameStatus.message}
                </p>
              )}
            </div>
          )}

          {authMode === 'forgot' && (
            <div>
              <label className="block text-xs font-bold uppercase tracking-wider text-white/65 mb-1.5">
                E2EE Recovery Key
              </label>
              <div className="relative flex items-center">
                <KeyRound className="w-4 h-4 text-white/50 absolute left-3.5 pointer-events-none" />
                <input
                  type="text"
                  value={recoveryKeyInput}
                  onChange={(e) => setRecoveryKeyInput(e.target.value)}
                  disabled={recoveryVerified}
                  placeholder="XXXX-XXXX-XXXX-XXXX-..."
                  className="w-full rounded-2xl bg-white/10 border border-white/15 pl-10 pr-4 py-3.5 text-base text-white placeholder:text-white/40 outline-none focus:border-sky-400 disabled:opacity-60"
                />
              </div>
            </div>
          )}

          {(authMode !== 'forgot' || recoveryVerified) && (
            <div>
              <label className="block text-xs font-bold uppercase tracking-wider text-white/65 mb-1.5">
                {authMode === 'forgot' ? 'New Password' : 'Password'}
              </label>
              <div className="relative flex items-center">
                <Lock className="w-4 h-4 text-white/50 absolute left-3.5 pointer-events-none" />
                <input
                  type={showPassword ? 'text' : 'password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Enter password"
                  className="w-full rounded-2xl bg-white/10 border border-white/15 pl-10 pr-12 py-3.5 text-base text-white placeholder:text-white/40 outline-none focus:border-sky-400"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((v) => !v)}
                  className="absolute right-3 p-2 text-white/60"
                  aria-label="Toggle password visibility"
                >
                  {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                </button>
              </div>
            </div>
          )}

          {(authMode === 'register' || (authMode === 'forgot' && recoveryVerified)) && (
            <div>
              <label className="block text-xs font-bold uppercase tracking-wider text-white/65 mb-1.5">
                Confirm Password
              </label>
              <div className="relative flex items-center">
                <ShieldCheck className="w-4 h-4 text-white/50 absolute left-3.5 pointer-events-none" />
                <input
                  type={showPassword ? 'text' : 'password'}
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  placeholder="Repeat password"
                  className="w-full rounded-2xl bg-white/10 border border-white/15 pl-10 pr-4 py-3.5 text-base text-white placeholder:text-white/40 outline-none focus:border-sky-400"
                />
              </div>
            </div>
          )}

          {authMode === 'register' && pwnedState.isPwned && (
            <div className="rounded-2xl bg-amber-500/15 border border-amber-400/40 p-3 space-y-2 text-xs text-amber-100">
              <div className="flex items-start gap-2">
                <ShieldAlert className="w-4 h-4 text-amber-300 shrink-0 mt-0.5" />
                <p>
                  This password appeared in <strong>{pwnedState.breachCount.toLocaleString()}</strong> known data breaches.
                  We strongly recommend choosing a safer password. If you continue anyway, Space bears no blame for breach reuse (though we will still help if your account is compromised).
                </p>
              </div>
              <label className="flex items-center gap-2 font-semibold text-amber-200">
                <input
                  type="checkbox"
                  checked={ignoreBreachWarning}
                  onChange={(e) => setIgnoreBreachWarning(e.target.checked)}
                  className="w-4 h-4 rounded"
                />
                <span>I understand the risk — continue with this password anyway</span>
              </label>
            </div>
          )}

          <button
            type="submit"
            disabled={isLoading}
            className="w-full py-4 rounded-2xl bg-[var(--app-accent,#2962ff)] text-white text-base font-extrabold shadow-lg active:scale-[0.98] disabled:opacity-60"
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

          <div className="flex items-center justify-between pt-1 text-xs">
            {authMode === 'signin' ? (
              <button
                type="button"
                onClick={() => {
                  setAuthMode('forgot');
                  setRecoveryVerified(false);
                  setError('');
                  setNotice('');
                }}
                className="text-sky-300 font-semibold"
              >
                Forgot password? (Recovery Key)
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
                className="text-sky-300 font-semibold"
              >
                Back to Sign In
              </button>
            )}

            <button
              type="button"
              onClick={() => setShowSupport(true)}
              className="flex items-center gap-1 text-white/70 font-semibold"
            >
              <HelpCircle className="w-3.5 h-3.5" />
              <span>Support / Tickets</span>
            </button>
          </div>
        </form>
      </div>

      <p className="text-center text-[11px] text-white/45 pt-4">
        Space Mobile • Rust + Tauri Android • Connected to Shared MongoDB
      </p>

      {showSupport && <MobileSupportSheet onClose={() => setShowSupport(false)} />}
    </div>
  );
}
