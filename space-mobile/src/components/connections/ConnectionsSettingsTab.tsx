import React, { useEffect, useState } from 'react';
import { API_BASE } from '../../config';
import type { IUserConnection, IUserActivity, ProviderMeta } from '../../types/connections';
import { ConnectionIcon, getProviderColor } from './ConnectionIcons';
import { RichPresenceCard } from './RichPresenceCard';
import {
  Check, X, RefreshCw, Trash2, ExternalLink, ShieldCheck, Gamepad2,
  Sparkles, Eye, EyeOff, Radio, Trophy, Star, Link2, Loader2
} from 'lucide-react';

interface ConnectionsSettingsTabProps {
  token: string | null;
  currentUser: any;
  onUserUpdated?: (user: any) => void;
}

export function ConnectionsSettingsTab({ token, currentUser, onUserUpdated }: ConnectionsSettingsTabProps) {
  const [connections, setConnections] = useState<IUserConnection[]>(currentUser?.connections || []);
  const [activity, setActivity] = useState<IUserActivity | null>(currentUser?.activity || null);
  const [providers, setProviders] = useState<Record<string, ProviderMeta>>({});
  const [loading, setLoading] = useState(false);
  const [syncingId, setSyncingId] = useState<string | null>(null);
  const [connecting, setConnecting] = useState(false);
  const [showOnProfile, setShowOnProfile] = useState(true);
  const [showPresence, setShowPresence] = useState(true);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; message: string } | null>(null);

  const xbox = connections.find(connection => connection.provider === 'xbox') || null;
  const provider = providers.xbox || {
    id: 'xbox',
    name: 'Xbox',
    category: 'gaming',
    description: 'Show your verified Xbox gamertag, avatar, gamerscore, and Xbox Live presence.',
    color: '#107C10',
    supportsRichPresence: true,
    urlTemplate: '',
    badgeLabel: 'Xbox Player'
  };

  const notify = (type: 'success' | 'error', message: string) => {
    setFeedback({ type, message });
    setTimeout(() => setFeedback(null), 5000);
  };

  const loadConnections = async () => {
    if (!token) return;
    setLoading(true);
    try {
      const response = await fetch(`${API_BASE}/api/connections`, {
        headers: { Authorization: `Bearer ${token}` }
      });
      const data = await response.json();
      if (data.ok) {
        setConnections(data.connections || []);
        setActivity(data.activity || null);
        setProviders(data.providers || {});
      }
    } catch (error) {
      console.error('Failed to load connections:', error);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void loadConnections();
  }, [token]);

  const handleConnect = async () => {
    if (!token || connecting) return;
    setConnecting(true);
    try {
      const response = await fetch(`${API_BASE}/api/connections/connect`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
        body: JSON.stringify({ provider: 'xbox', visibleOnProfile: showOnProfile, displayRichPresence: showPresence })
      });
      const data = await response.json();
      if (!response.ok || !data.ok) throw new Error(data.message || 'Could not connect Xbox.');
      notify('success', data.message || 'Xbox connected!');
      await loadConnections();
      if (onUserUpdated && currentUser) {
        onUserUpdated({
          ...currentUser,
          connections: [...(currentUser.connections || []).filter((connection: any) => connection.provider !== 'xbox'), data.connection],
          activity: data.activity || currentUser.activity
        });
      }
    } catch (error) {
      notify('error', error instanceof Error ? error.message : 'Could not connect Xbox.');
    } finally {
      setConnecting(false);
    }
  };

  const handleToggle = async (connection: IUserConnection, field: 'visibleOnProfile' | 'displayRichPresence') => {
    if (!token) return;
    const nextValue = !connection[field];
    setConnections(previous => previous.map(item => item.id === connection.id ? { ...item, [field]: nextValue } : item));
    try {
      const response = await fetch(`${API_BASE}/api/connections/${connection.id}`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
        body: JSON.stringify({ [field]: nextValue })
      });
      const data = await response.json();
      if (!response.ok || !data.ok) throw new Error(data.message || 'Could not update that setting.');
      if (data.activity !== undefined) setActivity(data.activity);
      if (onUserUpdated && currentUser) {
        onUserUpdated({
          ...currentUser,
          connections: (currentUser.connections || []).map((item: any) => item.id === connection.id ? { ...item, [field]: nextValue } : item),
          activity: data.activity !== undefined ? data.activity : currentUser.activity
        });
      }
    } catch (error) {
      setConnections(previous => previous.map(item => item.id === connection.id ? { ...item, [field]: !nextValue } : item));
      notify('error', error instanceof Error ? error.message : 'Could not update that setting.');
    }
  };

  const handleSync = async (connection: IUserConnection) => {
    if (!token || syncingId) return;
    setSyncingId(connection.id);
    try {
      const response = await fetch(`${API_BASE}/api/connections/sync/${connection.id}`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${token}` }
      });
      const data = await response.json();
      if (!response.ok || !data.ok) throw new Error(data.message || 'Could not sync Xbox.');
      notify('success', data.message || 'Xbox synced!');
      await loadConnections();
    } catch (error) {
      notify('error', error instanceof Error ? error.message : 'Could not sync Xbox.');
    } finally {
      setSyncingId(null);
    }
  };

  const handleDisconnect = async (connection: IUserConnection) => {
    if (!token) return;
    if (!window.confirm(`Disconnect ${connection.displayName || connection.username} from Xbox?`)) return;
    try {
      const response = await fetch(`${API_BASE}/api/connections/${connection.id}`, {
        method: 'DELETE',
        headers: { Authorization: `Bearer ${token}` }
      });
      const data = await response.json();
      if (!response.ok || !data.ok) throw new Error(data.message || 'Could not disconnect Xbox.');
      setConnections(previous => previous.filter(item => item.id !== connection.id));
      setActivity(data.activity || null);
      notify('success', 'Xbox disconnected.');
      if (onUserUpdated && currentUser) {
        onUserUpdated({
          ...currentUser,
          connections: (currentUser.connections || []).filter((item: any) => item.id !== connection.id),
          activity: data.activity || null
        });
      }
    } catch (error) {
      notify('error', error instanceof Error ? error.message : 'Could not disconnect Xbox.');
    }
  };

  const metadata = xbox?.metadata || {};

  return (
    <div className="space-y-5">
      <header className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h3 className="flex items-center gap-2 text-lg font-bold text-[var(--text-primary)]">
            <Link2 className="h-5 w-5 text-[var(--app-accent)]" /> Connections
          </h3>
          <p className="mt-1 max-w-xl text-sm text-[var(--text-secondary)]">
            One integration, done properly. Link Xbox to show your real gamertag, avatar, gamerscore, and Xbox Live presence.
          </p>
        </div>
        <span className="inline-flex items-center gap-1.5 rounded-full border border-emerald-500/30 bg-emerald-500/10 px-3 py-1 text-[11px] font-bold text-emerald-400">
          <ShieldCheck className="h-3.5 w-3.5" /> Xbox only · verified via xbl.io
        </span>
      </header>

      {feedback && (
        <div className={`flex items-center gap-2 rounded-xl border px-3 py-2 text-xs font-semibold ${feedback.type === 'success' ? 'border-emerald-500/30 bg-emerald-500/10 text-emerald-400' : 'border-rose-500/30 bg-rose-500/10 text-rose-400'}`}>
          {feedback.type === 'success' ? <Check className="h-4 w-4" /> : <X className="h-4 w-4" />}
          <span className="flex-1">{feedback.message}</span>
          <button type="button" onClick={() => setFeedback(null)} aria-label="Dismiss message" className="opacity-70 hover:opacity-100"><X className="h-3.5 w-3.5" /></button>
        </div>
      )}

      {!xbox ? (
        <section className="relative overflow-hidden rounded-2xl border border-[var(--app-border)] bg-[var(--app-panel)] p-5">
          <div className="pointer-events-none absolute -right-16 -top-16 h-48 w-48 rounded-full bg-[#107C10]/20 blur-3xl" />
          <div className="relative flex flex-col gap-5 sm:flex-row sm:items-center">
            <div className="flex h-16 w-16 shrink-0 items-center justify-center rounded-2xl text-white shadow-lg" style={{ background: 'linear-gradient(135deg, #107C10, #0b5a0b)' }}>
              <Gamepad2 className="h-9 w-9" />
            </div>
            <div className="min-w-0 flex-1">
              <div className="flex flex-wrap items-center gap-2">
                <h4 className="text-base font-bold text-[var(--text-primary)]">Xbox</h4>
                <span className="rounded-full bg-[#107C10]/15 px-2 py-0.5 text-[10px] font-black uppercase tracking-wide text-[#4ade80]">Ready to link</span>
              </div>
              <p className="mt-1 text-sm text-[var(--text-secondary)]">{provider.description}</p>
              <div className="mt-4 flex flex-col gap-2">
                <button type="button" onClick={() => setShowOnProfile(value => !value)} className="flex items-center gap-2 text-left text-xs font-semibold text-[var(--text-secondary)]">
                  {showOnProfile ? <Eye className="h-4 w-4 text-[var(--app-accent)]" /> : <EyeOff className="h-4 w-4" />}
                  {showOnProfile ? 'Show Xbox on my profile' : 'Keep Xbox hidden from my profile'}
                </button>
                <button type="button" onClick={() => setShowPresence(value => !value)} className="flex items-center gap-2 text-left text-xs font-semibold text-[var(--text-secondary)]">
                  {showPresence ? <Radio className="h-4 w-4 text-emerald-400" /> : <Radio className="h-4 w-4 opacity-40" />}
                  {showPresence ? 'Display Xbox Live presence' : 'Hide Xbox Live presence'}
                </button>
              </div>
            </div>
            <button
              type="button"
              onClick={handleConnect}
              disabled={connecting || !token}
              className="inline-flex shrink-0 items-center justify-center gap-2 rounded-xl bg-[#107C10] px-5 py-3 text-sm font-bold text-white shadow-lg shadow-[#107C10]/25 transition-all hover:brightness-110 disabled:opacity-50"
            >
              {connecting ? <Loader2 className="h-4 w-4 animate-spin" /> : <Sparkles className="h-4 w-4" />}
              {connecting ? 'Verifying…' : 'Connect Xbox'}
            </button>
          </div>
          <p className="relative mt-4 border-t border-[var(--app-border)] pt-3 text-[11px] leading-relaxed text-[var(--text-secondary)]">
            Verification is handled server-side with a private X-Authorization key. Your key never touches the browser, and the only data stored is your public Xbox profile.
          </p>
        </section>
      ) : (
        <section className="overflow-hidden rounded-2xl border border-[var(--app-border)] bg-[var(--app-panel)]">
          <div className="relative p-5" style={{ background: `linear-gradient(135deg, ${getProviderColor('xbox')}22, transparent 65%)` }}>
            <div className="flex flex-wrap items-start gap-4">
              <div className="relative h-20 w-20 shrink-0 overflow-hidden rounded-2xl border-2 border-[#107C10]/40 bg-[var(--app-surface)]">
                {xbox.avatarUrl
                  ? <img src={xbox.avatarUrl} alt="" className="h-full w-full object-cover" />
                  : <div className="flex h-full w-full items-center justify-center text-[#4ade80]"><Gamepad2 className="h-10 w-10" /></div>}
              </div>
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center gap-2">
                  <h4 className="truncate text-lg font-bold text-[var(--text-primary)]">{xbox.displayName || xbox.username}</h4>
                  <span className="inline-flex items-center gap-1 rounded-full bg-[#107C10]/20 px-2 py-0.5 text-[10px] font-black text-[#4ade80]"><Check className="h-3 w-3" /> Verified</span>
                </div>
                <p className="mt-0.5 text-xs font-semibold text-[var(--text-secondary)]">Xbox gamertag · {xbox.username}</p>
                <div className="mt-3 flex flex-wrap gap-2">
                  <span className="inline-flex items-center gap-1.5 rounded-lg bg-[var(--app-surface)] px-2.5 py-1 text-[11px] font-bold text-[var(--text-primary)]"><Trophy className="h-3.5 w-3.5 text-amber-400" /> {(metadata.gamerscore || '0')} G</span>
                  <span className="inline-flex items-center gap-1.5 rounded-lg bg-[var(--app-surface)] px-2.5 py-1 text-[11px] font-bold text-[var(--text-primary)]"><Star className="h-3.5 w-3.5 text-[#4ade80]" /> {metadata.accountTier || 'Xbox Live'}</span>
                  {metadata.tenureLevel && metadata.tenureLevel !== '0' && <span className="inline-flex items-center gap-1.5 rounded-lg bg-[var(--app-surface)] px-2.5 py-1 text-[11px] font-bold text-[var(--text-primary)]">Tenure {metadata.tenureLevel}</span>}
                  {metadata.reputation && <span className="inline-flex items-center gap-1.5 rounded-lg bg-[var(--app-surface)] px-2.5 py-1 text-[11px] font-bold text-[var(--text-primary)]">Rep {metadata.reputation}</span>}
                </div>
              </div>
              <div className="flex shrink-0 items-center gap-2">
                {xbox.profileUrl && (
                  <a href={xbox.profileUrl} target="_blank" rel="noreferrer" title="Open Xbox profile" aria-label="Open Xbox profile" className="rounded-xl border border-[var(--app-border)] bg-[var(--app-surface)] p-2 text-[var(--text-secondary)] transition-colors hover:text-[var(--text-primary)]">
                    <ExternalLink className="h-4 w-4" />
                  </a>
                )}
                <button type="button" onClick={() => handleSync(xbox)} disabled={Boolean(syncingId)} title="Sync Xbox" aria-label="Sync Xbox" className="rounded-xl border border-[var(--app-border)] bg-[var(--app-surface)] p-2 text-[var(--text-secondary)] transition-colors hover:text-[var(--app-accent)] disabled:opacity-50">
                  <RefreshCw className={`h-4 w-4 ${syncingId === xbox.id ? 'animate-spin' : ''}`} />
                </button>
                <button type="button" onClick={() => handleDisconnect(xbox)} title="Disconnect Xbox" aria-label="Disconnect Xbox" className="rounded-xl border border-[var(--app-border)] bg-[var(--app-surface)] p-2 text-[var(--text-secondary)] transition-colors hover:text-rose-400">
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            </div>
          </div>

          <div className="grid gap-2 border-t border-[var(--app-border)] p-4 sm:grid-cols-2">
            <button type="button" onClick={() => handleToggle(xbox, 'visibleOnProfile')} className="flex items-center justify-between gap-3 rounded-xl bg-[var(--app-surface)] px-3 py-2.5 text-left">
              <span className="flex items-center gap-2 text-xs font-semibold text-[var(--text-primary)]">
                {xbox.visibleOnProfile ? <Eye className="h-4 w-4 text-[var(--app-accent)]" /> : <EyeOff className="h-4 w-4 text-[var(--text-secondary)]" />}
                Show on profile
              </span>
              <span className={`relative h-5 w-9 shrink-0 rounded-full transition-colors ${xbox.visibleOnProfile ? 'bg-[var(--app-accent)]' : 'bg-[var(--app-border)]'}`}>
                <span className={`absolute top-0.5 h-4 w-4 rounded-full bg-white transition-all ${xbox.visibleOnProfile ? 'left-[18px]' : 'left-[2px]'}`} />
              </span>
            </button>
            <button type="button" onClick={() => handleToggle(xbox, 'displayRichPresence')} className="flex items-center justify-between gap-3 rounded-xl bg-[var(--app-surface)] px-3 py-2.5 text-left">
              <span className="flex items-center gap-2 text-xs font-semibold text-[var(--text-primary)]">
                <Radio className={`h-4 w-4 ${xbox.displayRichPresence ? 'text-emerald-400' : 'text-[var(--text-secondary)]'}`} />
                Xbox Live presence
              </span>
              <span className={`relative h-5 w-9 shrink-0 rounded-full transition-colors ${xbox.displayRichPresence ? 'bg-emerald-500' : 'bg-[var(--app-border)]'}`}>
                <span className={`absolute top-0.5 h-4 w-4 rounded-full bg-white transition-all ${xbox.displayRichPresence ? 'left-[18px]' : 'left-[2px]'}`} />
              </span>
            </button>
          </div>

          {metadata.bio && <p className="border-t border-[var(--app-border)] px-4 py-3 text-xs italic text-[var(--text-secondary)]">“{metadata.bio}”</p>}
          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-[var(--app-border)] px-4 py-3 text-[11px] text-[var(--text-secondary)]">
            <span>{loading ? 'Refreshing…' : `Connected ${new Date(xbox.connectedAt).toLocaleDateString()}`}{xbox.lastSyncedAt ? ` · synced ${new Date(xbox.lastSyncedAt).toLocaleTimeString()}` : ''}</span>
            <span className="inline-flex items-center gap-1"><ShieldCheck className="h-3 w-3" /> Powered by xbl.io</span>
          </div>
        </section>
      )}

      {activity && activity.provider === 'xbox' && (
        <section className="space-y-2">
          <h4 className="flex items-center gap-2 text-xs font-bold uppercase tracking-wide text-[var(--text-secondary)]"><Radio className="h-3.5 w-3.5 text-emerald-400" /> Live presence preview</h4>
          <RichPresenceCard activity={activity} />
        </section>
      )}

      <div className="rounded-xl border border-[var(--app-border)] bg-[var(--app-surface)] p-4">
        <p className="flex items-center gap-2 text-xs font-bold text-[var(--text-primary)]"><ShieldCheck className="h-4 w-4 text-[var(--app-accent)]" /> Privacy first</p>
        <p className="mt-1 text-[11px] leading-relaxed text-[var(--text-secondary)]">
          Xbox is the only connection Space supports. You can hide it from your profile or turn off presence at any time, and disconnecting removes the stored profile immediately.
        </p>
      </div>
    </div>
  );
}
