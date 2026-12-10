import { useEffect } from 'react';
import { AuthProvider, useAuth } from './contexts/AuthContext';
import { ThemeProvider } from './contexts/ThemeContext';
import { CallProvider } from './calls/CallContext';
import { CallOverlay } from './calls/CallOverlay';
import { ErrorBoundary } from './components/ErrorBoundary';
import OnboardingModal from './components/OnboardingModal';
import { MobileAuthScreen } from './screens/MobileAuthScreen';
import { MobileShell } from './screens/MobileShell';
import { API_BASE } from './config';

function MobileRootView() {
  const { user, token, isAuthenticated, isLoading, setUser, verifyToken } = useAuth();

  useEffect(() => {
    void verifyToken();
  }, [verifyToken]);

  const handleOnboardingComplete = async (displayName: string, avatar?: string) => {
    const res = await fetch(`${API_BASE}/api/auth/onboarding/complete`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token || localStorage.getItem('token')}`,
      },
      body: JSON.stringify({ displayName, avatar }),
    });
    const data = await res.json();
    if (!res.ok || !data.ok) {
      throw new Error(data.message || 'Could not complete onboarding');
    }
    setUser(data.user);
  };

  if (isLoading) {
    return (
      <div className="dashboard-shell frutiger-shell-bg h-[100dvh] w-full flex flex-col items-center justify-center gap-4">
        <div className="w-16 h-16 rounded-2xl frutiger-card p-2 aero-shimmer shadow-xl flex items-center justify-center">
          <img src="/logo.png" alt="Space" className="w-full h-full object-contain" />
        </div>
        <div className="flex items-center gap-2 text-sm font-extrabold text-[var(--text-primary)]">
          <span className="w-2.5 h-2.5 rounded-full bg-[var(--app-accent)] animate-pulse" />
          <span>Connecting to Space...</span>
        </div>
      </div>
    );
  }

  if (!isAuthenticated || !user) {
    return <MobileAuthScreen />;
  }

  if (!user.hasCompletedOnboarding) {
    return (
      <div className="dashboard-shell frutiger-shell-bg h-[100dvh] w-full flex items-center justify-center p-4 mobile-safe-top mobile-safe-bottom-bar">
        <OnboardingModal isOpen={true} onComplete={handleOnboardingComplete} />
      </div>
    );
  }

  return (
    <CallProvider>
      <MobileShell />
      <CallOverlay />
    </CallProvider>
  );
}

export default function App() {
  return (
    <ErrorBoundary>
      <ThemeProvider>
        <AuthProvider>
          <MobileRootView />
        </AuthProvider>
      </ThemeProvider>
    </ErrorBoundary>
  );
}
