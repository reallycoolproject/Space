import { AnimatePresence, motion } from 'framer-motion';
import { ArrowUpRight, Pin, Star, Trash2, Users, X } from 'lucide-react';

export interface PinnedPanelItem {
  id: string;
  messageId: string;
  preview: string;
  senderName: string;
  pinnedByName?: string;
  timestamp?: string;
  roomLabel?: string;
  canRemove?: boolean;
}

interface PinnedPanelProps {
  open: boolean;
  onClose: () => void;
  title: string;
  subtitle?: string;
  items: PinnedPanelItem[];
  mode?: 'pin' | 'star';
  emptyTitle?: string;
  emptyText?: string;
  onJump: (item: PinnedPanelItem) => void;
  onRemove?: (item: PinnedPanelItem) => void;
}

const formatWhen = (value?: string) => {
  if (!value) return '';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '';
  return date.toLocaleString([], { month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' });
};

export function PinnedPanel({
  open,
  onClose,
  title,
  subtitle,
  items,
  mode = 'pin',
  emptyTitle = 'Nothing pinned yet',
  emptyText = 'Pin a message and it will appear here for everyone in this channel.',
  onJump,
  onRemove
}: PinnedPanelProps) {
  const Icon = mode === 'star' ? Star : Pin;
  const pinners = Array.from(new Set(items.map(item => item.pinnedByName).filter(Boolean))) as string[];

  return (
    <AnimatePresence>
      {open && (
        <motion.div
          className="fixed inset-0 z-[170] flex justify-end bg-black/45 backdrop-blur-[2px]"
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: 0.18 }}
          onClick={onClose}
          role="presentation"
        >
          <motion.aside
            role="dialog"
            aria-modal="true"
            aria-label={title}
            className="pinned-panel-in flex h-full w-full max-w-md flex-col border-l border-[var(--app-border)] bg-[var(--app-panel)] shadow-2xl"
            initial={{ x: 36, opacity: 0.6 }}
            animate={{ x: 0, opacity: 1 }}
            exit={{ x: 36, opacity: 0 }}
            transition={{ type: 'spring', stiffness: 380, damping: 34 }}
            onClick={event => event.stopPropagation()}
          >
            <header className="shrink-0 border-b border-[var(--app-border)] px-5 pb-4 pt-5">
              <div className="flex items-start justify-between gap-3">
                <div className="min-w-0">
                  <div className="flex items-center gap-2">
                    <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-[var(--app-accent)]/15 text-[var(--app-accent)]">
                      <Icon size={18} className={mode === 'star' ? 'fill-current' : ''} />
                    </span>
                    <div>
                      <h2 className="truncate text-base font-bold text-[var(--text-primary)]">{title}</h2>
                      <p className="text-[11px] text-[var(--text-secondary)]">{items.length} {items.length === 1 ? 'message' : 'messages'}{subtitle ? ` · ${subtitle}` : ''}</p>
                    </div>
                  </div>
                </div>
                <button type="button" onClick={onClose} aria-label="Close panel" className="rounded-lg p-2 text-[var(--text-secondary)] transition-colors hover:bg-[var(--app-surface-hover)] hover:text-[var(--text-primary)]">
                  <X size={18} />
                </button>
              </div>
              {pinners.length > 0 && (
                <div className="mt-3 flex items-center gap-2 overflow-x-auto no-scrollbar">
                  <Users size={13} className="shrink-0 text-[var(--text-secondary)]" />
                  {pinners.slice(0, 6).map(name => (
                    <span key={name} className="inline-flex shrink-0 items-center gap-1 rounded-full border border-[var(--app-border)] bg-[var(--app-surface)] px-2 py-0.5 text-[10px] font-semibold text-[var(--text-secondary)]">
                      <span className="flex h-4 w-4 items-center justify-center rounded-full bg-[var(--app-accent)]/20 text-[8px] font-black text-[var(--app-accent)]">{name[0]?.toUpperCase()}</span>
                      {name}
                    </span>
                  ))}
                  {pinners.length > 6 && <span className="text-[10px] text-[var(--text-secondary)]">+{pinners.length - 6}</span>}
                </div>
              )}
            </header>

            <div className="min-h-0 flex-1 space-y-2 overflow-y-auto p-3 custom-scrollbar">
              {items.length === 0 ? (
                <div className="flex h-full flex-col items-center justify-center px-8 text-center">
                  <span className="mb-3 flex h-14 w-14 items-center justify-center rounded-2xl border border-dashed border-[var(--app-border)] bg-[var(--app-surface)] text-[var(--text-secondary)]">
                    <Icon size={22} />
                  </span>
                  <p className="text-sm font-bold text-[var(--text-primary)]">{emptyTitle}</p>
                  <p className="mt-1 text-xs leading-relaxed text-[var(--text-secondary)]">{emptyText}</p>
                </div>
              ) : items.map(item => (
                <article key={item.id} className="group relative rounded-xl border border-[var(--app-border)] bg-[var(--app-surface)] p-3 transition-colors hover:border-[var(--app-accent)]/50 hover:bg-[var(--app-surface-hover)]">
                  <button type="button" onClick={() => onJump(item)} className="block w-full text-left">
                    <div className="flex items-center justify-between gap-2">
                      <p className="truncate text-xs font-bold text-[var(--text-primary)]">{item.senderName}</p>
                      <span className="shrink-0 text-[10px] text-[var(--text-secondary)]">{formatWhen(item.timestamp)}</span>
                    </div>
                    {item.roomLabel && <p className="mt-0.5 truncate text-[10px] font-semibold uppercase tracking-wide text-[var(--app-accent)]">{item.roomLabel}</p>}
                    <p className="mt-1.5 line-clamp-3 whitespace-pre-wrap break-words text-xs leading-relaxed text-[var(--text-secondary)]">{item.preview || 'Attachment'}</p>
                    <div className="mt-2 flex items-center justify-between gap-2">
                      <span className="truncate text-[10px] text-[var(--text-secondary)]">
                        {mode === 'pin' && item.pinnedByName ? `Pinned by ${item.pinnedByName}` : mode === 'star' ? 'Saved to your starred messages' : ''}
                      </span>
                      <span className="inline-flex items-center gap-1 text-[10px] font-bold text-[var(--app-accent)] opacity-0 transition-opacity group-hover:opacity-100">
                        Jump <ArrowUpRight size={11} />
                      </span>
                    </div>
                  </button>
                  {item.canRemove && onRemove && (
                    <button
                      type="button"
                      onClick={() => onRemove(item)}
                      title={mode === 'star' ? 'Remove star' : 'Unpin'}
                      aria-label={mode === 'star' ? 'Remove star' : 'Unpin'}
                      className="absolute -right-1.5 -top-1.5 rounded-full border border-[var(--app-border)] bg-[var(--app-panel)] p-1.5 text-[var(--text-secondary)] opacity-0 shadow-md transition-all hover:border-red-400/50 hover:text-red-400 group-hover:opacity-100"
                    >
                      <Trash2 size={12} />
                    </button>
                  )}
                </article>
              ))}
            </div>

            <footer className="shrink-0 border-t border-[var(--app-border)] px-5 py-3 text-[10px] text-[var(--text-secondary)]">
              {mode === 'star' ? 'Only you can see your starred messages.' : 'Everyone with access to this channel can view pinned messages.'}
            </footer>
          </motion.aside>
        </motion.div>
      )}
    </AnimatePresence>
  );
}
