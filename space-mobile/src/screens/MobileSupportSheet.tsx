import { useEffect, useState } from 'react';
import { ChevronLeft, Send, Ticket, Upload, CheckCircle2, AlertTriangle, Search } from 'lucide-react';
import { API_BASE } from '../config';
import { useAuth } from '../contexts/AuthContext';

interface MobileSupportSheetProps {
  onClose: () => void;
}

export function MobileSupportSheet({ onClose }: MobileSupportSheetProps) {
  const { user, token } = useAuth();
  const [tab, setTab] = useState<'new' | 'mine' | 'track'>('new');
  const [category, setCategory] = useState('bug');
  const [subject, setSubject] = useState('');
  const [description, setDescription] = useState('');
  const [contactEmail, setContactEmail] = useState(user?.email || '');
  const [files, setFiles] = useState<File[]>([]);
  const [submitting, setSubmitting] = useState(false);
  const [statusMsg, setStatusMsg] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);
  const [tickets, setTickets] = useState<any[]>([]);
  const [trackCode, setTrackCode] = useState('');
  const [trackedTicket, setTrackedTicket] = useState<any | null>(null);

  useEffect(() => {
    if (!user?.userId || !token || tab !== 'mine') return;
    fetch(`${API_BASE}/api/tickets/user/${encodeURIComponent(user.userId)}`, {
      headers: { Authorization: `Bearer ${token}` },
    })
      .then((r) => r.json())
      .then((data) => {
        if (data.ok && Array.isArray(data.tickets)) setTickets(data.tickets);
      })
      .catch(() => {});
  }, [tab, user?.userId, token]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!subject.trim() || !description.trim()) {
      setStatusMsg({ type: 'err', text: 'Please enter a subject and description.' });
      return;
    }
    setSubmitting(true);
    setStatusMsg(null);
    try {
      const form = new FormData();
      form.append('category', category);
      form.append('subject', subject.trim());
      form.append('description', description.trim());
      if (contactEmail.trim()) form.append('email', contactEmail.trim());
      if (user?.userId) form.append('userId', user.userId);
      if (user?.username) form.append('username', user.username);
      files.slice(0, 5).forEach((file) => form.append('media', file));

      const res = await fetch(`${API_BASE}/api/tickets`, {
        method: 'POST',
        headers: token ? { Authorization: `Bearer ${token}` } : undefined,
        body: form,
      });
      const data = await res.json();
      if (!res.ok || !data.ok) {
        setStatusMsg({ type: 'err', text: data.message || 'Could not submit ticket.' });
        return;
      }
      const createdId = data.ticket?.ticketId || data.ticket?._id || 'Submitted';
      setSubject('');
      setDescription('');
      setFiles([]);
      setStatusMsg({ type: 'ok', text: `Ticket created! Tracking ID: ${createdId}` });
    } catch (err) {
      setStatusMsg({ type: 'err', text: err instanceof Error ? err.message : 'Network error' });
    } finally {
      setSubmitting(false);
    }
  };

  const handleTrack = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!trackCode.trim()) return;
    setStatusMsg(null);
    try {
      const res = await fetch(`${API_BASE}/api/tickets/track`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ ticketId: trackCode.trim(), email: contactEmail.trim() || undefined }),
      });
      const data = await res.json();
      if (!res.ok || !data.ok) {
        setTrackedTicket(null);
        setStatusMsg({ type: 'err', text: data.message || 'Ticket not found.' });
        return;
      }
      setTrackedTicket(data.ticket || data.tickets?.[0] || null);
    } catch {
      setStatusMsg({ type: 'err', text: 'Failed to look up ticket.' });
    }
  };

  return (
    <div className="dashboard-shell frutiger-shell-bg fixed inset-0 z-[120] flex flex-col mobile-safe-top mobile-safe-bottom-bar">
      <header className="frutiger-glass-header h-14 px-3 border-b border-[var(--app-border)] flex items-center justify-between shrink-0">
        <button
          type="button"
          onClick={onClose}
          className="flex items-center gap-1 px-2.5 py-2 rounded-xl text-sm font-bold text-[var(--text-primary)]"
        >
          <ChevronLeft className="w-5 h-5" />
          <span>Back</span>
        </button>
        <div className="flex items-center gap-2 font-extrabold text-base text-[var(--text-primary)]">
          <Ticket className="w-4 h-4 text-[var(--app-accent)]" />
          <span>Support & Tickets</span>
        </div>
        <div className="w-16" />
      </header>

      <div className="flex gap-2 px-4 py-3 border-b border-[var(--app-border)] shrink-0">
        {(['new', ...(user ? (['mine'] as const) : []), 'track'] as const).map((t) => (
          <button
            key={t}
            type="button"
            onClick={() => {
              setTab(t);
              setStatusMsg(null);
            }}
            className={`flex-1 py-2 rounded-full text-xs font-extrabold border ${
              tab === t
                ? 'frutiger-gloss-pill'
                : 'frutiger-card text-[var(--text-secondary)]'
            }`}
          >
            {t === 'new' ? 'New Ticket' : t === 'mine' ? 'My Tickets' : 'Track ID'}
          </button>
        ))}
      </div>

      <div className="flex-1 overflow-y-auto p-4 space-y-4">
        {statusMsg && (
          <div
            className={`flex items-start gap-2 rounded-2xl p-3 text-xs font-semibold border ${
              statusMsg.type === 'ok'
                ? 'bg-emerald-500/15 border-emerald-500/35 text-emerald-500'
                : 'bg-rose-500/15 border-rose-500/35 text-rose-500'
            }`}
          >
            {statusMsg.type === 'ok' ? (
              <CheckCircle2 className="w-4 h-4 shrink-0 mt-0.5" />
            ) : (
              <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
            )}
            <span>{statusMsg.text}</span>
          </div>
        )}

        {tab === 'new' && (
          <form onSubmit={handleSubmit} className="frutiger-card rounded-3xl p-4 space-y-3.5">
            <div>
              <label className="block text-xs font-extrabold text-[var(--text-secondary)] mb-1">Category</label>
              <select
                value={category}
                onChange={(e) => setCategory(e.target.value)}
                className="w-full rounded-2xl matte-input px-3.5 py-3 text-base"
              >
                <option value="bug">Bug Report</option>
                <option value="account">Account Recovery / Hacked Help</option>
                <option value="safety">Trust & Safety</option>
                <option value="feedback">Feature Request</option>
              </select>
            </div>
            <div>
              <label className="block text-xs font-extrabold text-[var(--text-secondary)] mb-1">Contact Email</label>
              <input
                type="email"
                value={contactEmail}
                onChange={(e) => setContactEmail(e.target.value)}
                placeholder="you@example.com"
                className="w-full rounded-2xl matte-input px-3.5 py-3 text-base"
              />
            </div>
            <div>
              <label className="block text-xs font-extrabold text-[var(--text-secondary)] mb-1">Subject</label>
              <input
                type="text"
                value={subject}
                onChange={(e) => setSubject(e.target.value)}
                placeholder="Short summary"
                className="w-full rounded-2xl matte-input px-3.5 py-3 text-base"
              />
            </div>
            <div>
              <label className="block text-xs font-extrabold text-[var(--text-secondary)] mb-1">Details</label>
              <textarea
                rows={4}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder="Describe what happened..."
                className="w-full rounded-2xl matte-input px-3.5 py-3 text-base"
              />
            </div>
            <label className="flex items-center justify-center gap-2 rounded-2xl border border-dashed border-[var(--app-border)] bg-[var(--app-panel)] py-3 px-4 text-xs font-bold text-[var(--text-primary)]">
              <Upload className="w-4 h-4 text-[var(--app-accent)]" />
              <span>{files.length > 0 ? `${files.length} screenshot(s) selected` : 'Attach screenshots (up to 5)'}</span>
              <input
                type="file"
                multiple
                accept="image/*,video/*"
                className="hidden"
                onChange={(e) => setFiles(Array.from(e.target.files || []))}
              />
            </label>
            <button
              type="submit"
              disabled={submitting}
              className="w-full flex items-center justify-center gap-2 py-3.5 rounded-full aqua-button frutiger-gloss-pill font-extrabold text-sm disabled:opacity-60"
            >
              <Send className="w-4 h-4" />
              <span>{submitting ? 'Submitting...' : 'Submit Ticket'}</span>
            </button>
          </form>
        )}

        {tab === 'mine' && (
          <div className="space-y-3">
            {tickets.length === 0 ? (
              <p className="text-center text-sm font-semibold text-[var(--text-secondary)] py-10">No tickets submitted yet.</p>
            ) : (
              tickets.map((ticket) => (
                <div key={ticket._id} className="frutiger-card rounded-2xl p-3.5 space-y-1.5">
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-bold text-sm text-[var(--text-primary)] truncate">{ticket.subject}</span>
                    <span className="text-[11px] font-bold uppercase px-2.5 py-0.5 rounded-full bg-[var(--app-accent)]/15 text-[var(--app-accent)]">
                      {ticket.status || 'open'}
                    </span>
                  </div>
                  <p className="text-xs text-[var(--text-secondary)] line-clamp-3">{ticket.description}</p>
                  <p className="text-[11px] text-[var(--text-secondary)] opacity-75">ID: {ticket.ticketId || ticket._id}</p>
                </div>
              ))
            )}
          </div>
        )}

        {tab === 'track' && (
          <div className="space-y-4">
            <form onSubmit={handleTrack} className="flex gap-2">
              <input
                type="text"
                value={trackCode}
                onChange={(e) => setTrackCode(e.target.value)}
                placeholder="Enter Ticket ID"
                className="flex-1 rounded-2xl matte-input px-3.5 py-3 text-base"
              />
              <button
                type="submit"
                className="px-4 rounded-2xl frutiger-gloss-pill font-bold flex items-center gap-1"
              >
                <Search className="w-4 h-4" />
              </button>
            </form>
            {trackedTicket && (
              <div className="frutiger-card rounded-2xl p-4 space-y-2">
                <div className="flex items-center justify-between">
                  <h4 className="font-bold text-sm text-[var(--text-primary)]">{trackedTicket.subject}</h4>
                  <span className="text-xs px-2.5 py-0.5 rounded-full bg-emerald-500/20 text-emerald-500 font-bold uppercase">
                    {trackedTicket.status || 'open'}
                  </span>
                </div>
                <p className="text-xs text-[var(--text-secondary)]">{trackedTicket.description}</p>
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
