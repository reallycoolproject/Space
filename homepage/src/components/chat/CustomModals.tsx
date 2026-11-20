import { useState } from 'react';
import { motion } from 'framer-motion';
import { Search, X, Trash2, AlertTriangle, Zap } from 'lucide-react';
import type { User } from '../../types/chat';
import { encryptText } from '../../utils/crypto';
import { API_BASE } from '../../config';

interface DeleteModalProps {
  isOpen: boolean;
  onClose: () => void;
  onConfirm: (forEveryone: boolean) => void;
  isMine: boolean;
  messagePreview?: string;
}

export function DeleteMessageModal({ isOpen, onClose, onConfirm, isMine, messagePreview }: DeleteModalProps) {
  if (!isOpen) return null;
  return (
    <div className="fixed inset-0 z-[120] flex items-center justify-center bg-black/70 backdrop-blur-md p-4 animate-in fade-in duration-150">
      <motion.div 
        initial={{ opacity: 0, scale: 0.92, y: 10 }} 
        animate={{ opacity: 1, scale: 1, y: 0 }} 
        exit={{ opacity: 0, scale: 0.92, y: 10 }}
        transition={{ type: 'spring', damping: 25, stiffness: 350 }}
        className="relative w-full max-w-sm rounded-2xl overflow-hidden border border-white/20 shadow-2xl flex flex-col"
        style={{
          background: 'linear-gradient(135deg, rgba(30, 41, 59, 0.95) 0%, rgba(15, 23, 42, 0.98) 100%)',
          boxShadow: '0 25px 60px -15px rgba(0, 0, 0, 0.7), inset 0 1px 0 rgba(255, 255, 255, 0.35)'
        }}
      >
        {/* Y2K Window Gloss Header */}
        <div 
          className="h-9 px-3.5 flex items-center justify-between border-b border-white/10 select-none shrink-0"
          style={{
            background: 'linear-gradient(180deg, rgba(255, 255, 255, 0.18) 0%, rgba(255, 255, 255, 0.05) 50%, rgba(0, 0, 0, 0.1) 100%)',
            boxShadow: 'inset 0 1px 0 rgba(255, 255, 255, 0.4)'
          }}
        >
          <div className="flex items-center gap-2">
            <div className="flex items-center gap-1.5">
              <span className="w-2.5 h-2.5 rounded-full bg-red-500/80 border border-red-400/60 shadow-xs" />
              <span className="w-2.5 h-2.5 rounded-full bg-amber-500/80 border border-amber-400/60 shadow-xs" />
              <span className="w-2.5 h-2.5 rounded-full bg-emerald-500/80 border border-emerald-400/60 shadow-xs" />
            </div>
            <span className="text-[11px] font-bold text-white/90 tracking-wide uppercase ml-1 flex items-center gap-1.5">
              <Trash2 className="w-3 h-3 text-red-400" /> Confirm Deletion
            </span>
          </div>
          <button 
            type="button"
            onClick={onClose}
            className="w-5 h-5 rounded-full bg-white/10 hover:bg-white/20 text-white/70 hover:text-white flex items-center justify-center transition-colors text-xs"
          >
            <X className="w-3 h-3" />
          </button>
        </div>

        {/* Content Body */}
        <div className="p-5 flex flex-col gap-4 text-white">
          <div className="flex items-start gap-3.5">
            <div 
              className="w-10 h-10 rounded-xl flex items-center justify-center shrink-0 border border-red-500/30"
              style={{
                background: 'linear-gradient(135deg, rgba(239, 68, 68, 0.25) 0%, rgba(185, 28, 28, 0.15) 100%)',
                boxShadow: '0 4px 12px rgba(239, 68, 68, 0.25), inset 0 1px 0 rgba(255, 255, 255, 0.3)'
              }}
            >
              <AlertTriangle className="w-5 h-5 text-red-400" />
            </div>
            <div className="min-w-0 flex-1">
              <h3 className="font-bold text-sm text-white">Delete Message?</h3>
              <p className="text-xs text-slate-300 mt-1 leading-relaxed">
                Are you sure you want to delete this message? This action is permanent and cannot be undone.
              </p>
            </div>
          </div>

          {messagePreview && (
            <div className="p-2.5 rounded-xl bg-black/40 border border-white/10 text-xs text-slate-300 italic truncate max-h-16 overflow-hidden">
              "{messagePreview}"
            </div>
          )}

          {/* Shift + Click Hint Pill */}
          <div className="flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg bg-blue-500/10 border border-blue-400/20 text-[11px] text-blue-300">
            <Zap className="w-3.5 h-3.5 text-blue-400 shrink-0" />
            <span><strong className="text-white">Protip:</strong> Hold <kbd className="px-1 py-0.5 rounded bg-white/20 text-white text-[10px] font-mono font-bold">Shift</kbd> + click delete to bypass this confirmation.</span>
          </div>

          {/* Action Buttons */}
          <div className="flex flex-col gap-2 pt-1">
            {isMine && (
              <button 
                type="button"
                onClick={() => { onConfirm(true); onClose(); }} 
                className="w-full py-2.5 rounded-xl text-white text-xs font-bold transition-all frutiger-btn frutiger-btn-danger shadow-md active:scale-[0.98]"
              >
                Delete for Everyone
              </button>
            )}
            <button 
              type="button"
              onClick={() => { onConfirm(false); onClose(); }} 
              className="w-full py-2.5 rounded-xl text-white text-xs font-bold transition-all frutiger-btn frutiger-btn-secondary border border-white/20 active:scale-[0.98]"
            >
              {isMine ? 'Delete for Me Only' : 'Delete Message'}
            </button>
            <button 
              type="button"
              onClick={onClose} 
              className="w-full py-2 rounded-xl text-xs font-semibold text-slate-400 hover:text-white hover:bg-white/5 transition-colors"
            >
              Cancel
            </button>
          </div>
        </div>
      </motion.div>
    </div>
  );
}

interface ForwardModalProps {
  isOpen: boolean;
  onClose: () => void;
  friends: User[];
  messageText: string;
}

export function ForwardMessageModal({ isOpen, onClose, friends, messageText }: ForwardModalProps) {
  const [search, setSearch] = useState('');
  const [forwardingTo, setForwardingTo] = useState<string | null>(null);

  if (!isOpen) return null;

  const filtered = friends.filter(f => f.username.toLowerCase().includes(search.toLowerCase()) || f.displayName?.toLowerCase().includes(search.toLowerCase()));

  const handleForward = async (friend: User) => {
    setForwardingTo(friend.userId);
    try {
      const res = await fetch(`${API_BASE}/api/auth/user/${friend.userId}/public-key`, {
        headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
      });
      const data = await res.json();
      if (data.ok && data.publicKey) {
        let payload = messageText;
        try { JSON.parse(payload); } catch { payload = JSON.stringify({ text: messageText }); }
        const encrypted = await encryptText(payload, data.publicKey);
        const currentUserStr = localStorage.getItem('user');
        const currentUser = currentUserStr ? JSON.parse(currentUserStr) : null;
        
        const roomId = currentUser?.userId ? [currentUser.userId, friend.userId].sort().join('_') : 'dms';
        await fetch(`${API_BASE}/api/messages`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('token')}` },
          body: JSON.stringify({ roomId, content: encrypted })
        });
        // Close with success toast eventually
        onClose();
      }
    } catch (e) {
      console.error(e);
    }
    setForwardingTo(null);
  };

  return (
    <div className="fixed inset-0 z-[100] flex items-center justify-center bg-black/60 backdrop-blur-sm p-4">
      <motion.div initial={{ opacity: 0, scale: 0.95 }} animate={{ opacity: 1, scale: 1 }} exit={{ opacity: 0, scale: 0.95 }} className="bg-[var(--app-panel)] border border-[var(--app-border)] rounded-2xl shadow-2xl w-full max-w-sm overflow-hidden flex flex-col h-96">
        <div className="p-4 border-b border-[var(--app-border)] flex items-center justify-between">
          <h3 className="text-[var(--text-primary)] font-bold">Forward Message</h3>
          <button onClick={onClose} className="text-[var(--text-secondary)] hover:text-[var(--text-primary)] transition-colors"><X className="w-5 h-5" /></button>
        </div>
        <div className="p-4 border-b border-[var(--app-border)] relative">
          <Search className="w-4 h-4 absolute left-7 top-1/2 -translate-y-1/2 text-[var(--text-secondary)]" />
          <input type="text" value={search} onChange={e => setSearch(e.target.value)} placeholder="Search friends..." className="w-full bg-[var(--bg-input)] border border-[var(--app-border)] rounded-xl pl-10 pr-4 py-2.5 text-sm text-[var(--text-input)] focus:outline-none focus:border-[var(--app-accent)] transition-colors" />
        </div>
        <div className="flex-1 overflow-y-auto custom-scrollbar p-2">
          {filtered.map(f => (
            <div key={f.userId} className="flex items-center justify-between p-2 hover:bg-[var(--app-surface-hover)] rounded-xl transition-colors">
              <div className="flex items-center gap-3">
                <div className="w-10 h-10 rounded-full bg-[var(--app-accent)] flex items-center justify-center text-[#10201d] font-bold overflow-hidden">
                  {f.avatar ? <img src={f.avatar} className="w-full h-full object-cover" /> : f.username[0].toUpperCase()}
                </div>
                <div>
                  <div className="text-[var(--text-primary)] font-bold text-sm">{f.displayName || f.username}</div>
                  <div className="text-[var(--text-secondary)] text-xs">@{f.username}</div>
                </div>
              </div>
              <button 
                onClick={() => handleForward(f)}
                disabled={forwardingTo === f.userId}
                className="px-4 py-1.5 frutiger-btn frutiger-btn-primary disabled:opacity-50 text-white rounded-lg text-sm font-bold transition-all"
              >
                {forwardingTo === f.userId ? 'Sending...' : 'Send'}
              </button>
            </div>
          ))}
          {filtered.length === 0 && <div className="text-center p-4 text-[var(--text-secondary)] text-sm">No friends found.</div>}
        </div>
      </motion.div>
    </div>
  );
}
