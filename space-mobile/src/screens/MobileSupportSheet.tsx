import { useEffect, useState } from 'react';
import { ChevronLeft, Send, Ticket, Upload, CheckCircle2, AlertTriangle, Search } from 'lucide-react';
import { API_BASE } from '../config';
import { useAuth } from '../contexts/AuthContext';

interface MobileSupportSheetProps {
  onClose: () => void;
}

export function MobileSupportSheet({ onClose }: MobileSupportSheetProps) {
  const { user, token } = useAuth();
  const [tab, setTab] = useState<'new' | 'mine' | 'track'>(user ? 'new' : 'new');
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
    <div
      className="fixed inset-0 z-[120] flex flex-col mobile-safe-top mobile-safe-bottom-bar"
      style={{ background: 'var(--app-bg, #0e1531)', color: 'var(--text-primary, #fff)' }}
    >
      <header className="h-14 px-3 border-b border-white/10 flex items-center justify-between shrink-0 bg-black/25">
        <button
          type="button"
          onClick={onClose}
          className="flex items-center gap-1 px-2.5 py-2 rounded-xl text-sm font-semibold active:bg-white/10"
        >
          <ChevronLeft className="w-5 h-5" />
          <span>Back</span>
        </button>
        <div className="flex items-center gap-2 font-bold text-base">
          <Ticket className="w-4 h-4 text-sky-400" />
          <span>Support & Tickets</span>
        </div>
        <div className="w-16" />
      </header>

      <div className="flex gap-2 px-4 py-3 border-b border-white/10 shrink-0">
        {(['new', ...(user ? (['mine'] as const) : []), 'track'] as const).map((t) => (
          <button
            key={t}
            type="button"
            onClick={() => {
              setTab(t);
              setStatusMsg(null);
            }}
            className={`flex-1 py-2 rounded-full text-xs font-bold border ${
              tab === t
                ? 'bg-[var(--app-accent,#2962ff)] text-white border-transparent'
                : 'bg-white/5 text-white/70 border-white/10'
            }`}
          >
            {t === 'new' ? 'New Ticket' : t === 'mine' ? 'My Tickets' : 'Track ID'}
          </button>
        ))}
      </div>

      <div className="flex-1 overflow-y-auto p-4 space-y-4">
        {statusMsg && (
          <div
            className={`flex items-start gap-2 rounded-2xl p-3 text-xs border ${
              statusMsg.type === 'ok'
                ? 'bg-emerald-500/15 border-emerald-400/35 text-emerald-200'
                : 'bg-rose-500/15 border-rose-400/35 text-rose-200'
            }`}
          >
            {statusMsg.type === 'ok' ? (
              <CheckCircle2 className="w-4 h-4 shrink-0 mt-0.5 text-emerald-400" />
            ) : (
              <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5 text-rose-400" />
            )}
            <span>{statusMsg.text}</span>
          </div>
        )}

        {tab === 'new' && (
          <form onSubmit={handleSubmit} className="space-y-3.5">
            <div>
              <label className="block text-xs font-bold text-white/70 mb-1">Category</label>
              <select
                value={category}
                onChange={(e) => setCategory(e.target.value)}
                className="w-full rounded-2xl bg-white/10 border border-white/15 px-3.5 py-3 text-base text-white outline-none"
              >
                <option value="bug" className="text-black">Bug Report</option>
                <option value="account" className="text-black">Account Recovery / Hacked Help</option>
                <option value="safety" className="text-black">Trust & Safety</option>
                <option value="feedback" className="text-black">Feature Request</option>
              </select>
            </div>
            <div>
              <label className="block text-xs font-bold text-white/70 mb-1">Contact Email</label>
              <input
                type="email"
                value={contactEmail}
                onChange={(e) => setContactEmail(e.target.value)}
                placeholder="you@example.com"
                className="w-full rounded-2xl bg-white/10 border border-white/15 px-3.5 py-3 text-base text-white placeholder:text-white/40 outline-none"
              />
            </div>
            <div>
              <label className="block text-xs font-bold text-white/70 mb-1">Subject</label>
              <input
                type="text"
                value={subject}
                onChange={(e) => setSubject(e.target.value)}
                placeholder="Short summary"
                className="w-full rounded-2xl bg-white/10 border border-white/15 px-3.5 py-3 text-base text-white placeholder:text-white/40 outline-none"
              />
            </div>
            <div>
              <label className="block text-xs font-bold text-white/70 mb-1">Details</label>
              <textarea
                rows={4}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder="Describe what happened..."
                className="w-full rounded-2xl bg-white/10 border border-white/15 px-3.5 py-3 text-base text-white placeholder:text-white/40 outline-none"
              />
            </div>
            <label className="flex items-center justify-center gap-2 rounded-2xl border border-dashed border-white/25 bg-white/5 py-3 px-4 text-xs font-semibold text-white/80">
              <Upload className="w-4 h-4" />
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
              className="w-full flex items-center justify-center gap-2 py-3.5 rounded-2xl bg-[var(--app-accent,#2962ff)] text-white font-bold text-sm active:scale-95 disabled:opacity-60"
            >
              <Send className="w-4 h-4" />
              <span>{submitting ? 'Submitting...' : 'Submit Ticket'}</span>
            </button>
          </form>
        )}

        {tab === 'mine' && (
          <div className="space-y-3">
            {tickets.length === 0 ? (
              <p className="text-center text-sm text-white/55 py-10">No tickets submitted yet.</p>
            ) : (
              tickets.map((ticket) => (
                <div key={ticket._id} className="rounded-2xl border border-white/10 bg-white/5 p-3.5 space-y-1.5">
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-bold text-sm truncate">{ticket.subject}</span>
                    <span className="text-[11px] font-bold uppercase px-2 py-0.5 rounded-full bg-sky-500/20 text-sky-300">
                      {ticket.status || 'open'}
                    </span>
                  </div>
                  <p className="text-xs text-white/70 line-clamp-3">{ticket.description}</p>
                  <p className="text-[11px] text-white/45">ID: {ticket.ticketId || ticket._id}</p>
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
                className="flex-1 rounded-2xl bg-white/10 border border-white/15 px-3.5 py-3 text-base text-white placeholder:text-white/40 outline-none"
              />
              <button
                type="submit"
                className="px-4 rounded-2xl bg-[var(--app-accent,#2962ff)] text-white font-bold flex items-center gap-1"
              >
                <Search className="w-4 h-4" />
              </button>
            </form>
            {trackedTicket && (
              <div className="rounded-2xl border border-white/10 bg-white/5 p-4 space-y-2">
                <div className="flex items-center justify-between">
                  <h4 className="font-bold text-sm">{trackedTicket.subject}</h4>
                  <span className="text-xs px-2 py-0.5 rounded-full bg-emerald-500/20 text-emerald-300 font-bold uppercase">
                    {trackedTicket.status || 'open'}
                  </span>
                </div>
                <p className="text-xs text-white/75">{trackedTicket.description}</p>
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
