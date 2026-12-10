import React, { useState, useEffect } from 'react';
import { Radio, Music, Gamepad2, MessageCircle, Sparkles, Clock, Smile, MessageSquare, Send, X, Users, Heart } from 'lucide-react';
import { ConnectionIcon } from '../connections/ConnectionIcons';
import { API_BASE } from '../../config';
import { getCachedSpaceAssets, setCachedSpaceAssets } from '../../utils/spaceAssetsCache';

export interface NoteReactionItem {
  userId: string;
  username: string;
  displayName?: string;
  avatar?: string;
  emoji?: string;
  customEmoji?: {
    name: string;
    url: string;
    animated?: boolean;
  };
  createdAt?: string | Date;
}

export interface ActiveUserItem {
  userId: string;
  username: string;
  displayName?: string;
  avatar?: string;
  status?: 'active' | 'inactive' | 'dnd' | string;
  online?: boolean;
  connections?: any[];
  customActivity?: string;
  note?: {
    text?: string;
    emoji?: string;
    customEmoji?: {
      name: string;
      url: string;
      animated?: boolean;
    };
    gif?: string;
    expiresAt?: string;
    createdAt?: string;
    reactions?: NoteReactionItem[];
    myReaction?: NoteReactionItem | null;
  };
}

interface ActiveNowPanelProps {
  activeUsers: ActiveUserItem[];
  onlineFriends?: any[];
  currentUser?: any;
  currentUserId?: string;
  fullWidth?: boolean;
  onViewProfile: (user: any) => void;
  onMessageUser?: (userId: string, name?: string) => void;
  onReplyToNote?: (targetUser: ActiveUserItem, note: any, replyText: string) => void;
  onOpenSetNote?: () => void;
}

const DEFAULT_NOTE_EMOJIS = [
  '❤️', '🔥', '😂', '✨', '👍', '🥺', '🎉', '😍', 
  '💀', '💯', '👏', '👀', '🥳', '😎', '💖', '⭐', 
  '😭', '🙌', '🚀', '😴', '💫', '🎶', '👾', '🌈'
];

export function ActiveNowPanel({
  activeUsers,
  onlineFriends = [],
  currentUser,
  currentUserId,
  fullWidth = false,
  onViewProfile,
  onMessageUser,
  onReplyToNote,
  onOpenSetNote
}: ActiveNowPanelProps) {
  // Merge active users and online friends with activity
  const itemsMap = new Map<string, ActiveUserItem>();

  for (const item of activeUsers) {
    if (item?.userId) itemsMap.set(item.userId, item);
  }

  for (const friend of onlineFriends) {
    if (!friend?.userId) continue;
    const existing = itemsMap.get(friend.userId);
    if (!existing) {
      if (friend.note?.text || friend.note?.emoji || friend.note?.gif || friend.customActivity || (friend.connections && friend.connections.length > 0)) {
        itemsMap.set(friend.userId, {
          userId: friend.userId,
          username: friend.username,
          displayName: friend.displayName || friend.username,
          avatar: friend.avatar,
          status: friend.status || 'active',
          online: true,
          connections: friend.connections,
          customActivity: friend.customActivity,
          note: friend.note
        });
      }
    } else {
      if (!existing.connections && friend.connections) {
        existing.connections = friend.connections;
      }
    }
  }

  // Ensure current user is in map if current user has note or activity
  if (currentUser?.userId && !itemsMap.has(currentUser.userId)) {
    if (currentUser.note?.text || currentUser.note?.emoji || currentUser.note?.gif || currentUser.customActivity || (currentUser.connections && currentUser.connections.length > 0)) {
      itemsMap.set(currentUser.userId, {
        userId: currentUser.userId,
        username: currentUser.username,
        displayName: currentUser.displayName || currentUser.username,
        avatar: currentUser.avatar,
        status: currentUser.status || 'active',
        online: true,
        connections: currentUser.connections,
        customActivity: currentUser.customActivity,
        note: currentUser.note
      });
    }
  }

  const items = Array.from(itemsMap.values());
  const myUserId = currentUserId || currentUser?.userId;

  // Separate current user's activity from other users
  const myActivity = items.find(u => u.userId === myUserId) || (currentUser ? {
    userId: currentUser.userId,
    username: currentUser.username,
    displayName: currentUser.displayName || currentUser.username,
    avatar: currentUser.avatar,
    status: currentUser.status || 'active',
    online: true,
    connections: currentUser.connections,
    customActivity: currentUser.customActivity,
    note: currentUser.note
  } : null);

  const otherUsers = items.filter(u => u.userId !== myUserId);

  // Reaction picker state
  const [activePickerUserId, setActivePickerUserId] = useState<string | null>(null);
  const [spaceEmojis, setSpaceEmojis] = useState<any[]>([]);
  const [emojiTab, setEmojiTab] = useState<'default' | 'space'>('default');
  const [emojiSearch, setEmojiSearch] = useState('');

  // Inline reply state per user
  const [replyOpenUserId, setReplyOpenUserId] = useState<string | null>(null);
  const [replyInput, setReplyInput] = useState<Record<string, string>>({});

  // Reactions modal for note owner
  const [showReactionsModal, setShowReactionsModal] = useState(false);
  const [reactionsModalUser, setReactionsModalUser] = useState<ActiveUserItem | null>(null);

  // Load available custom space emojis from shared cache or fetch once
  useEffect(() => {
    const cached = getCachedSpaceAssets();
    if (cached) {
      setSpaceEmojis(cached.emojis);
      return;
    }
    fetch(`${API_BASE}/api/spaces/assets/available`, {
      headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
    })
      .then(res => res.json())
      .then(data => {
        if (data.ok && Array.isArray(data.emojis)) {
          setCachedSpaceAssets(data.emojis, data.stickers || []);
          setSpaceEmojis(data.emojis);
        }
      })
      .catch(() => {});
  }, []);

  const handleReactToNote = async (targetUserId: string, reaction: { emoji?: string; customEmoji?: any }) => {
    try {
      const response = await fetch(`${API_BASE}/api/auth/user/${targetUserId}/note/react`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${localStorage.getItem('token')}`
        },
        body: JSON.stringify(reaction)
      });
      const data = await response.json();
      if (data.ok) {
        // Update local item note
        const target = itemsMap.get(targetUserId);
        if (target && target.note) {
          target.note.myReaction = data.myReaction;
          if (target.userId === myUserId) {
            target.note.reactions = data.reactions || target.note.reactions || [];
          }
        }
      }
    } catch (e) {
      console.error('Failed to react to note:', e);
    } finally {
      setActivePickerUserId(null);
    }
  };

  const handleSendReply = (user: ActiveUserItem) => {
    const text = (replyInput[user.userId] || '').trim();
    if (!text) return;
    if (onReplyToNote) {
      onReplyToNote(user, user.note, text);
    } else if (onMessageUser) {
      onMessageUser(user.userId, user.displayName || user.username);
    }
    setReplyInput(prev => ({ ...prev, [user.userId]: '' }));
    setReplyOpenUserId(null);
  };

  const myHasNote = Boolean(myActivity?.note?.text || myActivity?.note?.emoji || myActivity?.note?.customEmoji || myActivity?.note?.gif);
  const myHasActivity = myHasNote || Boolean(myActivity?.customActivity || (myActivity?.connections && myActivity.connections.length > 0));

  return (
    <aside 
      className={`${fullWidth ? 'w-full flex-1' : 'w-[320px] xl:w-[350px] shrink-0 border-l'} border-[var(--app-border)] bg-[var(--app-panel)] flex flex-col h-full overflow-hidden select-none`}
      style={{
        backdropFilter: 'var(--app-panel-backdrop, blur(20px))'
      }}
    >
      {/* Header */}
      <div className="h-12 px-4 flex items-center justify-between border-b border-[var(--app-border)] bg-[var(--app-surface)] shrink-0">
        <h3 className="font-extrabold text-base text-[var(--text-primary)] tracking-wide flex items-center gap-2">
          <span>Active Now</span>
          {otherUsers.length > 0 && (
            <span className="text-[10px] px-1.5 py-0.5 rounded-full bg-[var(--app-accent)]/20 text-[var(--app-accent)] font-bold">
              {otherUsers.length}
            </span>
          )}
        </h3>
      </div>

      {/* Cards List */}
      <div className="flex-1 overflow-y-auto p-3 space-y-4 custom-scrollbar">
        {/* ============================================================
            SECTION 1: YOUR ACTIVITY (Current User separated from others)
            ============================================================ */}
        <section className="space-y-2">
          <div className="flex items-center justify-between px-1">
            <h4 className="text-[11px] font-black uppercase tracking-wider text-[var(--app-accent)] flex items-center gap-1.5">
              <Sparkles size={13} className="text-[var(--app-accent)]" />
              <span>Your Activity</span>
            </h4>
            {onOpenSetNote && (
              <button
                type="button"
                onClick={onOpenSetNote}
                className="text-[10px] font-bold text-[var(--text-secondary)] hover:text-[var(--app-accent)] transition-colors cursor-pointer"
              >
                {myHasNote ? 'Edit Note' : '+ Set Note'}
              </button>
            )}
          </div>

          {myActivity && myHasActivity ? (
            <article
              className="rounded-2xl border-2 border-[var(--app-accent)]/40 bg-[var(--app-surface)] p-3 transition-all shadow-sm relative overflow-hidden"
              style={{
                boxShadow: '0 2px 10px rgba(0,0,0,0.08), inset 0 1px 1px rgba(255, 255, 255, 0.25)'
              }}
            >
              {/* Top Accent Strip */}
              <div className="absolute top-0 left-0 right-0 h-1 bg-gradient-to-r from-[var(--app-accent)] to-[var(--app-accent-secondary,var(--app-accent))] opacity-80" />

              {/* User Header */}
              <div className="flex items-center gap-2.5 mb-2.5 mt-0.5">
                <div className="relative shrink-0">
                  <div className="w-9 h-9 rounded-full bg-gradient-to-br from-[var(--app-accent)] to-[var(--app-accent-hover)] flex items-center justify-center font-bold text-white text-xs overflow-hidden shadow-xs">
                    {myActivity.avatar ? (
                      <img src={myActivity.avatar} alt="" className="w-full h-full object-cover" />
                    ) : (
                      (myActivity.username?.[0] || 'U').toUpperCase()
                    )}
                  </div>
                  <span
                    className={`absolute -bottom-0.5 -right-0.5 w-3 h-3 rounded-full border-2 border-[var(--app-surface)] ${
                      myActivity.status === 'dnd' ? 'bg-red-500' :
                      myActivity.status === 'inactive' ? 'bg-amber-400' : 'bg-emerald-500'
                    }`}
                  />
                </div>

                <div className="min-w-0 flex-1">
                  <h4 className="text-xs font-bold text-[var(--text-primary)] truncate">
                    {myActivity.displayName || myActivity.username} (You)
                  </h4>
                  <p className="text-[11px] text-[var(--text-secondary)] truncate">
                    {myHasNote ? 'Your current status note' : myActivity.customActivity || 'Active'}
                  </p>
                </div>
              </div>

              {/* Your Note Box */}
              {myHasNote && (
                <div 
                  onClick={() => {
                    setReactionsModalUser(myActivity);
                    setShowReactionsModal(true);
                  }}
                  className="rounded-xl border border-[var(--app-border)] bg-[var(--app-panel)] p-2.5 mb-1.5 transition-all cursor-pointer hover:border-[var(--app-accent)]/50 group/note"
                  style={{
                    boxShadow: 'inset 0 1px 1px rgba(255, 255, 255, 0.15)'
                  }}
                  title="Click to view reactions on your note"
                >
                  <div className="flex items-start gap-1.5 min-w-0">
                    {myActivity.note?.customEmoji ? (
                      <img src={myActivity.note.customEmoji.url} alt={myActivity.note.customEmoji.name} className="w-4 h-4 object-contain shrink-0 mt-0.5" />
                    ) : myActivity.note?.emoji ? (
                      <span className="text-sm shrink-0 leading-none mt-0.5">{myActivity.note.emoji}</span>
                    ) : (
                      <span className="text-xs shrink-0 mt-0.5">💭</span>
                    )}
                    <p className="text-xs font-semibold text-[var(--text-primary)] break-words flex-1 leading-snug">
                      {myActivity.note?.text || 'Status note'}
                    </p>
                  </div>

                  {/* Full uncropped GIF */}
                  {myActivity.note?.gif && (
                    <div className="rounded-lg overflow-hidden w-full mt-2 border border-[var(--app-border)] bg-black/10 flex items-center justify-center">
                      <img src={myActivity.note.gif} alt="Note GIF" className="w-full h-auto max-h-60 object-contain rounded-lg" />
                    </div>
                  )}

                  {/* Expiry and Reactions Count */}
                  <div className="mt-2 pt-2 border-t border-[var(--app-border)]/50 flex items-center justify-between text-[10px]">
                    {myActivity.note?.expiresAt ? (
                      <span className="text-[var(--text-secondary)] flex items-center gap-1 font-medium">
                        <Clock size={10} />
                        Expires {new Date(myActivity.note.expiresAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
                      </span>
                    ) : (
                      <span className="text-[var(--text-secondary)] font-medium">Persistent note</span>
                    )}

                    {/* Clickable reactions indicator */}
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        setReactionsModalUser(myActivity);
                        setShowReactionsModal(true);
                      }}
                      className="inline-flex items-center gap-1 font-bold text-[var(--app-accent)] hover:underline cursor-pointer"
                    >
                      <Heart size={11} className="fill-[var(--app-accent)]" />
                      <span>
                        {myActivity.note?.reactions && myActivity.note.reactions.length > 0
                          ? `${myActivity.note.reactions.length} reaction${myActivity.note.reactions.length === 1 ? '' : 's'}`
                          : 'Reactions'}
                      </span>
                    </button>
                  </div>
                </div>
              )}
            </article>
          ) : (
            <div 
              onClick={onOpenSetNote}
              className="rounded-2xl border border-dashed border-[var(--app-border)] bg-[var(--app-surface)]/50 p-3 text-center cursor-pointer hover:border-[var(--app-accent)]/60 hover:bg-[var(--app-surface)] transition-all group"
            >
              <div className="w-8 h-8 rounded-xl bg-[var(--app-accent)]/10 text-[var(--app-accent)] flex items-center justify-center mx-auto mb-1.5 group-hover:scale-105 transition-transform">
                <Sparkles size={14} />
              </div>
              <p className="text-xs font-bold text-[var(--text-primary)] mb-0.5">Share Your Activity</p>
              <p className="text-[11px] text-[var(--text-secondary)] leading-relaxed">
                Add an emoji, GIF, or note to show friends what you are up to!
              </p>
            </div>
          )}
        </section>

        {/* Separator Line */}
        <hr className="border-[var(--app-border)]/60 my-2" />

        {/* ============================================================
            SECTION 2: ACTIVE NOW (Friends' activities - no self duplicates)
            ============================================================ */}
        <section className="space-y-3">
          <div className="flex items-center justify-between px-1">
            <h4 className="text-[11px] font-black uppercase tracking-wider text-[var(--text-secondary)] flex items-center gap-1.5">
              <Radio size={13} className="text-emerald-400" />
              <span>Friends Active Now</span>
              {otherUsers.length > 0 && (
                <span className="text-[10px] px-1.5 py-0.2 rounded-full bg-[var(--app-surface)] border border-[var(--app-border)] text-[var(--text-primary)] font-bold">
                  {otherUsers.length}
                </span>
              )}
            </h4>
          </div>

          {otherUsers.map((user) => {
            const spotifyConn = user.connections?.find((c: any) => c.provider === 'spotify');
            const xboxConn = user.connections?.find((c: any) => c.provider === 'xbox');
            const robloxConn = user.connections?.find((c: any) => c.provider === 'roblox');
            const steamConn = user.connections?.find((c: any) => c.provider === 'steam');
            const hasNote = Boolean(user.note?.text || user.note?.emoji || user.note?.customEmoji || user.note?.gif);
            const isPickerOpen = activePickerUserId === user.userId;
            const isReplyOpen = replyOpenUserId === user.userId;

            return (
              <article
                key={user.userId}
                className="group rounded-2xl border border-[var(--app-border)] bg-[var(--app-surface)] p-3 hover:bg-[var(--app-surface-hover)] hover:border-[var(--app-accent)]/40 transition-all shadow-xs hover:shadow-md relative"
                style={{
                  boxShadow: '0 2px 8px rgba(0,0,0,0.06), inset 0 1px 1px rgba(255, 255, 255, 0.25)'
                }}
              >
                {/* Card User Header */}
                <div 
                  onClick={() => onViewProfile(user)}
                  className="flex items-center gap-2.5 mb-2.5 cursor-pointer"
                >
                  <div className="relative shrink-0">
                    <div className="w-9 h-9 rounded-full bg-gradient-to-br from-[var(--app-accent)] to-[var(--app-accent-hover)] flex items-center justify-center font-bold text-white text-xs overflow-hidden shadow-xs">
                      {user.avatar ? (
                        <img src={user.avatar} alt="" className="w-full h-full object-cover" />
                      ) : (
                        user.username[0]?.toUpperCase()
                      )}
                    </div>
                    <span
                      className={`absolute -bottom-0.5 -right-0.5 w-3 h-3 rounded-full border-2 border-[var(--app-surface)] ${
                        user.status === 'dnd' ? 'bg-red-500' :
                        user.status === 'inactive' ? 'bg-amber-400' : 'bg-emerald-500'
                      }`}
                    />
                  </div>

                  <div className="min-w-0 flex-1">
                    <h4 className="text-xs font-bold text-[var(--text-primary)] truncate group-hover:text-[var(--app-accent)] transition-colors">
                      {user.displayName || user.username}
                    </h4>
                    <p className="text-[11px] text-[var(--text-secondary)] truncate">
                      {spotifyConn ? 'Listening to Spotify' :
                       robloxConn ? 'Playing Roblox' :
                       xboxConn ? 'Playing on Xbox' :
                       steamConn ? 'Playing on Steam' :
                       hasNote ? (user.note?.text ? 'Shared a note' : 'Status Note') :
                       user.customActivity || (user.status === 'dnd' ? 'Do Not Disturb' : user.status === 'inactive' ? 'Idle' : 'Active')}
                    </p>
                  </div>

                  {spotifyConn && (
                    <div className="text-emerald-400 shrink-0" title="Spotify">
                      <Music size={14} />
                    </div>
                  )}
                  {robloxConn && (
                    <div className="text-[var(--text-secondary)] group-hover:text-red-500 shrink-0" title="Roblox">
                      <ConnectionIcon provider="roblox" size={14} />
                    </div>
                  )}
                  {xboxConn && !robloxConn && (
                    <div className="text-green-500 shrink-0" title="Xbox">
                      <Gamepad2 size={14} />
                    </div>
                  )}
                  {steamConn && !xboxConn && !robloxConn && (
                    <div className="text-blue-400 shrink-0" title="Steam">
                      <ConnectionIcon provider="steam" size={14} />
                    </div>
                  )}
                </div>

                {/* Status Note Box */}
                {hasNote && (
                  <div 
                    className="rounded-xl border border-[var(--app-border)] bg-[var(--app-panel)] p-2.5 mb-2 transition-all"
                    style={{
                      boxShadow: 'inset 0 1px 1px rgba(255, 255, 255, 0.15)'
                    }}
                  >
                    <div className="flex items-start gap-1.5 min-w-0">
                      {user.note?.customEmoji ? (
                        <img src={user.note.customEmoji.url} alt={user.note.customEmoji.name} className="w-4 h-4 object-contain shrink-0 mt-0.5" />
                      ) : user.note?.emoji ? (
                        <span className="text-sm shrink-0 leading-none mt-0.5">{user.note.emoji}</span>
                      ) : (
                        <span className="text-xs shrink-0 mt-0.5">💭</span>
                      )}
                      <p className="text-xs font-semibold text-[var(--text-primary)] break-words flex-1 leading-snug">
                        {user.note?.text || 'Status note'}
                      </p>
                    </div>

                    {/* Attached Animated GIF (Uncropped Full View) */}
                    {user.note?.gif && (
                      <div className="rounded-lg overflow-hidden w-full mt-2 border border-[var(--app-border)] bg-black/10 flex items-center justify-center">
                        <img src={user.note.gif} alt="Note GIF" className="w-full h-auto max-h-60 object-contain rounded-lg" />
                      </div>
                    )}

                    {/* Expiry Time */}
                    {user.note?.expiresAt && (
                      <div className="mt-1.5 flex items-center gap-1 text-[10px] text-[var(--text-secondary)] font-medium">
                        <Clock size={10} />
                        <span>Expires {new Date(user.note.expiresAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</span>
                      </div>
                    )}

                    {/* NOTE ACTIONS: React & Reply Bar */}
                    <div className="mt-2 pt-2 border-t border-[var(--app-border)]/50 flex items-center justify-between gap-1.5">
                      {/* React Button & Active Reaction Pill */}
                      <div className="flex items-center gap-1.5 flex-wrap">
                        {user.note?.myReaction ? (
                          <button
                            type="button"
                            onClick={() => handleReactToNote(user.userId, {
                              emoji: user.note?.myReaction?.emoji,
                              customEmoji: user.note?.myReaction?.customEmoji
                            })}
                            className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full border border-[var(--app-accent)] bg-[var(--app-accent)]/15 text-xs text-[var(--app-accent)] font-bold hover:bg-rose-500/20 hover:border-rose-400 hover:text-rose-400 transition-colors shadow-xs cursor-pointer"
                            title="Click to remove your reaction"
                          >
                            {user.note.myReaction.customEmoji ? (
                              <img src={user.note.myReaction.customEmoji.url} alt="" className="w-3.5 h-3.5 object-contain" />
                            ) : (
                              <span>{user.note.myReaction.emoji}</span>
                            )}
                            <span className="text-[10px]">You reacted</span>
                          </button>
                        ) : null}

                        <button
                          type="button"
                          onClick={() => setActivePickerUserId(isPickerOpen ? null : user.userId)}
                          className="inline-flex items-center gap-1 text-[11px] font-semibold px-2 py-1 rounded-md text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-[var(--app-surface-hover)] transition-colors cursor-pointer"
                          title="React to note"
                        >
                          <Smile size={13} />
                          <span>React</span>
                        </button>
                      </div>

                      {/* Reply Button */}
                      <button
                        type="button"
                        onClick={() => setReplyOpenUserId(isReplyOpen ? null : user.userId)}
                        className={`inline-flex items-center gap-1 text-[11px] font-semibold px-2 py-1 rounded-md transition-colors cursor-pointer ${
                          isReplyOpen 
                            ? 'bg-[var(--app-accent)] text-white shadow-xs' 
                            : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-[var(--app-surface-hover)]'
                        }`}
                        title="Reply to note"
                      >
                        <MessageSquare size={13} />
                        <span>Reply</span>
                      </button>
                    </div>

                    {/* Emoji Reaction Popover */}
                    {isPickerOpen && (
                      <div className="mt-2.5 p-2 rounded-xl border border-[var(--app-border)] bg-[var(--app-surface)] shadow-xl z-20 space-y-2 animate-in fade-in zoom-in-95">
                        <div className="flex items-center justify-between border-b border-[var(--app-border)] pb-1.5">
                          <div className="flex items-center gap-1">
                            <button
                              type="button"
                              onClick={() => setEmojiTab('default')}
                              className={`px-2 py-0.5 rounded-md text-[10px] font-bold transition-all ${
                                emojiTab === 'default'
                                  ? 'bg-[var(--app-accent)] text-white'
                                  : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
                              }`}
                            >
                              Standard
                            </button>
                            <button
                              type="button"
                              onClick={() => setEmojiTab('space')}
                              className={`px-2 py-0.5 rounded-md text-[10px] font-bold transition-all flex items-center gap-1 ${
                                emojiTab === 'space'
                                  ? 'bg-[var(--app-accent)] text-white'
                                  : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
                              }`}
                            >
                              <span>Space Emojis</span>
                              {spaceEmojis.length > 0 && (
                                <span className="text-[9px] opacity-80">({spaceEmojis.length})</span>
                              )}
                            </button>
                          </div>
                          <button
                            type="button"
                            onClick={() => setActivePickerUserId(null)}
                            className="p-1 rounded text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                          >
                            <X size={12} />
                          </button>
                        </div>

                        {emojiTab === 'default' ? (
                          <div className="grid grid-cols-8 gap-1 p-1 max-h-36 overflow-y-auto custom-scrollbar">
                            {DEFAULT_NOTE_EMOJIS.map(emoji => (
                              <button
                                key={emoji}
                                type="button"
                                onClick={() => handleReactToNote(user.userId, { emoji })}
                                className="w-7 h-7 flex items-center justify-center text-base rounded-md hover:bg-[var(--app-surface-hover)] hover:scale-120 transition-all cursor-pointer"
                              >
                                {emoji}
                              </button>
                            ))}
                          </div>
                        ) : (
                          <div className="space-y-1.5">
                            <input
                              type="text"
                              value={emojiSearch}
                              onChange={e => setEmojiSearch(e.target.value)}
                              placeholder="Search custom server emojis..."
                              className="w-full px-2 py-1 text-xs rounded-md bg-[var(--app-panel)] border border-[var(--app-border)] text-[var(--text-primary)] focus:outline-none focus:border-[var(--app-accent)]"
                            />
                            <div className="grid grid-cols-6 gap-1 p-1 max-h-36 overflow-y-auto custom-scrollbar">
                              {spaceEmojis
                                .filter(e => !emojiSearch.trim() || e.name?.toLowerCase().includes(emojiSearch.toLowerCase()))
                                .map((custom) => (
                                  <button
                                    key={custom.id || custom.name}
                                    type="button"
                                    onClick={() => handleReactToNote(user.userId, {
                                      customEmoji: {
                                        name: custom.name,
                                        url: custom.url,
                                        animated: custom.animated
                                      }
                                    })}
                                    className="w-8 h-8 flex items-center justify-center p-1 rounded-md hover:bg-[var(--app-surface-hover)] hover:scale-115 transition-all cursor-pointer"
                                    title={custom.name}
                                  >
                                    <img src={custom.url} alt={custom.name} className="w-6 h-6 object-contain" />
                                  </button>
                                ))}
                              {spaceEmojis.length === 0 && (
                                <p className="col-span-6 text-center text-[10px] text-[var(--text-secondary)] py-3">
                                  No custom emojis found in your spaces.
                                </p>
                              )}
                            </div>
                          </div>
                        )}
                      </div>
                    )}

                    {/* Inline Reply Box */}
                    {isReplyOpen && (
                      <div className="mt-2.5 pt-2 border-t border-[var(--app-border)]/60 flex items-center gap-1.5 animate-in fade-in">
                        <input
                          type="text"
                          value={replyInput[user.userId] || ''}
                          onChange={e => setReplyInput(prev => ({ ...prev, [user.userId]: e.target.value }))}
                          onKeyDown={e => {
                            if (e.key === 'Enter') handleSendReply(user);
                            if (e.key === 'Escape') setReplyOpenUserId(null);
                          }}
                          placeholder={`Reply to ${user.displayName || user.username}'s note...`}
                          className="flex-1 px-2.5 py-1 text-xs rounded-lg bg-[var(--app-surface)] border border-[var(--app-border)] text-[var(--text-primary)] focus:outline-none focus:border-[var(--app-accent)]"
                          autoFocus
                        />
                        <button
                          type="button"
                          onClick={() => handleSendReply(user)}
                          disabled={!replyInput[user.userId]?.trim()}
                          className="p-1.5 rounded-lg bg-[var(--app-accent)] text-white hover:brightness-110 disabled:opacity-40 transition-all cursor-pointer shrink-0"
                          title="Send reply to direct message"
                        >
                          <Send size={12} />
                        </button>
                      </div>
                    )}
                  </div>
                )}

                {/* Spotify Activity Box (if Spotify connection and no note) */}
                {!hasNote && spotifyConn && (
                  <div className="rounded-xl border border-[var(--app-border)] bg-[var(--app-panel)] p-2.5 flex items-center gap-2.5">
                    <div className="w-9 h-9 rounded-lg bg-emerald-500/20 text-emerald-400 flex items-center justify-center shrink-0">
                      <Music size={18} />
                    </div>
                    <div className="min-w-0 flex-1">
                      <p className="text-xs font-bold text-[var(--text-primary)] truncate">
                        {spotifyConn.metadata?.song || spotifyConn.displayName || spotifyConn.username || 'Spotify'}
                      </p>
                      <p className="text-[10px] text-[var(--text-secondary)] truncate">
                        {spotifyConn.metadata?.artist || 'Connected Account'}
                      </p>
                    </div>
                  </div>
                )}

                {/* Roblox Activity Box */}
                {!hasNote && !spotifyConn && robloxConn && (
                  <div className="rounded-xl border border-[var(--app-border)] bg-[var(--app-panel)] p-2.5 flex items-center gap-2.5">
                    <div className="w-9 h-9 rounded-lg bg-red-500/10 text-red-500 flex items-center justify-center shrink-0">
                      <ConnectionIcon provider="roblox" size={20} />
                    </div>
                    <div className="min-w-0 flex-1">
                      <p className="text-xs font-bold text-[var(--text-primary)] truncate">
                        {robloxConn.displayName || robloxConn.username || 'ROBLOX'}
                      </p>
                      <p className="text-[10px] text-[var(--text-secondary)] truncate">1 Person</p>
                    </div>
                  </div>
                )}

                {/* Xbox Activity Box (if Xbox connection and no note/roblox) */}
                {!hasNote && !spotifyConn && !robloxConn && xboxConn && (
                  <div className="rounded-xl border border-[var(--app-border)] bg-[var(--app-panel)] p-2.5 flex items-center gap-2.5">
                    <div className="w-9 h-9 rounded-lg bg-green-500/20 text-green-400 flex items-center justify-center shrink-0">
                      <Gamepad2 size={18} />
                    </div>
                    <div className="min-w-0 flex-1">
                      <p className="text-xs font-bold text-[var(--text-primary)] truncate">
                        {xboxConn.displayName || xboxConn.username || 'Xbox Live'}
                      </p>
                      <p className="text-[10px] text-[var(--text-secondary)] truncate">Connected Gaming Profile</p>
                    </div>
                  </div>
                )}

                {/* Steam Activity Box */}
                {!hasNote && !spotifyConn && !robloxConn && !xboxConn && steamConn && (
                  <div className="rounded-xl border border-[var(--app-border)] bg-[var(--app-panel)] p-2.5 flex items-center gap-2.5">
                    <div className="w-9 h-9 rounded-lg bg-blue-500/20 text-blue-400 flex items-center justify-center shrink-0">
                      <ConnectionIcon provider="steam" size={20} />
                    </div>
                    <div className="min-w-0 flex-1">
                      <p className="text-xs font-bold text-[var(--text-primary)] truncate">
                        {steamConn.displayName || steamConn.username || 'Steam'}
                      </p>
                      <p className="text-[10px] text-[var(--text-secondary)] truncate">Steam Gaming Profile</p>
                    </div>
                  </div>
                )}

                {/* Custom Activity Box if no connection */}
                {!hasNote && !spotifyConn && !robloxConn && !xboxConn && !steamConn && user.customActivity && (
                  <div className="rounded-xl border border-[var(--app-border)] bg-[var(--app-panel)] p-2.5 flex items-center gap-2">
                    <span className="text-xs shrink-0">🎮</span>
                    <p className="text-xs font-semibold text-[var(--text-primary)] truncate">{user.customActivity}</p>
                  </div>
                )}

                {/* Quick Action Footer */}
                {onMessageUser && (
                  <div className="mt-2 pt-2 border-t border-[var(--app-border)]/50 flex items-center justify-between">
                    <span 
                      onClick={() => onViewProfile(user)}
                      className="text-[10px] text-[var(--text-secondary)] font-medium hover:underline cursor-pointer"
                    >
                      View profile
                    </span>
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        onMessageUser(user.userId, user.displayName || user.username);
                      }}
                      className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md text-[10px] font-bold text-[var(--text-secondary)] hover:text-white hover:bg-[var(--app-accent)] transition-all cursor-pointer"
                      title="Send message in DM"
                    >
                      <MessageCircle size={12} />
                      <span>Message</span>
                    </button>
                  </div>
                )}
              </article>
            );
          })}

          {otherUsers.length === 0 && (
            <div className="py-8 px-4 text-center">
              <div className="w-10 h-10 rounded-2xl border border-[var(--app-border)] bg-[var(--app-surface)] flex items-center justify-center mx-auto mb-2 shadow-xs">
                <Radio size={18} className="text-[var(--text-secondary)] opacity-50" />
              </div>
              <h4 className="text-xs font-bold text-[var(--text-primary)] mb-1">
                No Friends Active Yet
              </h4>
              <p className="text-[11px] text-[var(--text-secondary)] leading-relaxed max-w-[200px] mx-auto">
                When friends set notes or connect their Spotify, Steam or Roblox, they will show up here!
              </p>
            </div>
          )}
        </section>
      </div>

      {/* ============================================================
          REACTIONS MODAL (For Note Author to see who reacted & what emoji)
          ============================================================ */}
      {showReactionsModal && reactionsModalUser && (
        <div 
          className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm animate-in fade-in"
          onClick={() => setShowReactionsModal(false)}
        >
          <div 
            onClick={e => e.stopPropagation()}
            className="w-full max-w-sm rounded-2xl border border-[var(--app-border)] bg-[var(--app-panel)] p-4 shadow-2xl space-y-3.5 select-text"
            style={{ backdropFilter: 'blur(20px)' }}
          >
            <div className="flex items-center justify-between border-b border-[var(--app-border)] pb-2.5">
              <div className="flex items-center gap-2">
                <Heart size={16} className="text-rose-400 fill-rose-400" />
                <h3 className="font-extrabold text-sm text-[var(--text-primary)]">
                  Note Reactions ({reactionsModalUser.note?.reactions?.length || 0})
                </h3>
              </div>
              <button
                type="button"
                onClick={() => setShowReactionsModal(false)}
                className="p-1 rounded-lg text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-[var(--app-surface-hover)]"
              >
                <X size={16} />
              </button>
            </div>

            {/* Note Snippet */}
            <div className="rounded-xl border border-[var(--app-border)] bg-[var(--app-surface)] p-2.5 flex items-center gap-2">
              {reactionsModalUser.note?.customEmoji ? (
                <img src={reactionsModalUser.note.customEmoji.url} alt="" className="w-5 h-5 object-contain shrink-0" />
              ) : reactionsModalUser.note?.emoji ? (
                <span className="text-base shrink-0 leading-none">{reactionsModalUser.note.emoji}</span>
              ) : (
                <span className="text-sm shrink-0">💭</span>
              )}
              <p className="text-xs font-semibold text-[var(--text-primary)] truncate flex-1">
                {reactionsModalUser.note?.text || 'Status note'}
              </p>
            </div>

            {/* List of reactions */}
            <div className="max-h-64 overflow-y-auto custom-scrollbar space-y-2">
              {reactionsModalUser.note?.reactions && reactionsModalUser.note.reactions.length > 0 ? (
                reactionsModalUser.note.reactions.map((r, idx) => (
                  <div
                    key={`${r.userId}-${idx}`}
                    className="flex items-center justify-between p-2 rounded-xl border border-[var(--app-border)] bg-[var(--app-surface)]/80 hover:bg-[var(--app-surface-hover)] transition-colors"
                  >
                    <div className="flex items-center gap-2.5 min-w-0">
                      <div className="w-8 h-8 rounded-full bg-gradient-to-br from-[var(--app-accent)] to-[var(--app-accent-hover)] flex items-center justify-center font-bold text-white text-xs overflow-hidden shrink-0">
                        {r.avatar ? (
                          <img src={r.avatar} alt="" className="w-full h-full object-cover" />
                        ) : (
                          (r.username?.[0] || 'U').toUpperCase()
                        )}
                      </div>
                      <div className="min-w-0">
                        <p className="text-xs font-bold text-[var(--text-primary)] truncate">
                          {r.displayName || r.username}
                        </p>
                        <p className="text-[10px] text-[var(--text-secondary)] truncate">
                          @{r.username}
                        </p>
                      </div>
                    </div>

                    <div className="flex items-center gap-1.5 shrink-0 pl-2">
                      {r.customEmoji ? (
                        <div className="w-7 h-7 rounded-lg bg-[var(--app-panel)] border border-[var(--app-border)] flex items-center justify-center p-1">
                          <img src={r.customEmoji.url} alt={r.customEmoji.name} className="w-full h-full object-contain" />
                        </div>
                      ) : (
                        <span className="text-lg leading-none">{r.emoji}</span>
                      )}
                    </div>
                  </div>
                ))
              ) : (
                <div className="text-center py-6 text-[var(--text-secondary)]">
                  <Users size={24} className="mx-auto mb-1.5 opacity-40" />
                  <p className="text-xs font-bold text-[var(--text-primary)]">No reactions yet</p>
                  <p className="text-[11px] max-w-[200px] mx-auto mt-0.5">
                    When your friends view your note and react to it, they will appear here!
                  </p>
                </div>
              )}
            </div>
          </div>
        </div>
      )}
    </aside>
  );
}
