import { Suspense, lazy, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { io, type Socket } from 'socket.io-client';
import {
  Activity,
  Bell,
  ChevronRight,
  Edit3,
  Folder,
  FolderPlus,
  HelpCircle,
  Home,
  Lock,
  LogOut,
  MessageCircle,
  MessageSquarePlus,
  Music,
  Palette,
  Phone,
  Plus,
  RefreshCw,
  Search,
  Send,
  Settings,
  ShieldCheck,
  Sparkles,
  Star,
  Trash2,
  UserPlus,
  Users,
  Video,
  Wifi,
  X,
} from 'lucide-react';
import { useAuth } from '../contexts/AuthContext';
import { useThemeCustomization } from '../contexts/ThemeContext';
import {
  API_BASE,
  SOCKET_URL,
  discoverSpaceServersOnWifi,
  probeSpaceServer,
  setApiBaseUrl,
  type BackendProbeResult,
} from '../config';
import type { ActiveContext, User } from '../types/chat';
import { decryptText } from '../utils/crypto';
import { getFriendCustomSounds, playNotificationSound } from '../utils/soundEffects';
import { setCachedSpaceAssets } from '../utils/spaceAssetsCache';
import { getSavedMessages, removeSavedMessage, type SavedMessageItem } from '../utils/pins';
import { ChatWindow } from '../components/chat/ChatWindow';
import { ActiveNowPanel } from '../components/common/ActiveNowPanel';
import { UserBadgesList } from '../components/common/ProfileBadge';
import { DetailedReportModal } from '../components/DetailedReportModal';
import { NoteModal, type NoteData } from '../components/NoteModal';
import { useCall } from '../calls/CallContext';
import type { SettingsTab } from '../components/SettingsModal';
import { MobileSupportSheet } from './MobileSupportSheet';
import { useHorizontalSwipe, useViewportMetrics } from '../hooks/useViewportAndSwipe';

const SettingsModal = lazy(() => import('../components/SettingsModal'));
const SpaceView = lazy(() =>
  import('../components/spaces/SpaceView').then((m) => ({ default: m.SpaceView }))
);
const GroupChatCreationModal = lazy(() =>
  import('../components/chat/GroupChatCreationModal').then((m) => ({
    default: m.GroupChatCreationModal,
  }))
);
const UserProfileModal = lazy(() =>
  import('../components/UserProfileModal').then((m) => ({ default: m.UserProfileModal }))
);
const PinnedPanel = lazy(() =>
  import('../components/common/PinnedPanel').then((m) => ({ default: m.PinnedPanel }))
);

type BottomTab = 'home' | 'friends' | 'notifications' | 'you';
type FriendsSubTab = 'online' | 'all' | 'pending' | 'active' | 'blocked';

interface SpaceFolder {
  id: string;
  name: string;
  color: string;
  spaceIds: string[];
}

const FOLDER_COLORS = ['#0288d1', '#76c442', '#e91e8c', '#ffab40', '#ef5350', '#00e5cc', '#9b59b6', '#388bfd'];
const SPACE_CATEGORIES = ['Gaming', 'Music', 'Education', 'Science', 'Entertainment', 'Technology', 'Art & Design', 'Other'];
const ALL_THEME_CHIPS = [
  { id: 'frutiger-aero', label: 'Aero' },
  { id: 'frutiger-metro', label: 'Metro' },
  { id: 'frutiger-eco', label: 'Eco' },
  { id: 'frutiger-aqua', label: 'Aqua' },
  { id: 'frutiger-glacier', label: 'Glacier' },
  { id: 'frutiger-solar', label: 'Solar' },
  { id: 'frutiger-technozen', label: 'Techno-Zen' },
  { id: 'frutiger-aurora', label: 'Aurora' },
  { id: 'y2k', label: 'Y2K' },
  { id: 'vaporwave', label: 'Vaporwave' },
  { id: 'vector-bloom', label: 'Vector Bloom' },
  { id: 'superflat-pop', label: 'Superflat' },
  { id: 'emo-rawr', label: 'Emo Rawr' },
  { id: 'cyber-goth', label: 'Cyber Goth' },
  { id: 'scene-queen', label: 'Scene' },
  { id: 'dormant', label: 'Dormant' },
];

const formatConversationTime = (value: string | Date) => {
  const date = new Date(value);
  const today = new Date();
  const isSameDay =
    date.getFullYear() === today.getFullYear() &&
    date.getMonth() === today.getMonth() &&
    date.getDate() === today.getDate();
  if (isSameDay) return date.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
  const daysAgo = Math.floor(
    (new Date(today.getFullYear(), today.getMonth(), today.getDate()).getTime() -
      new Date(date.getFullYear(), date.getMonth(), date.getDate()).getTime()) /
      86400000
  );
  if (daysAgo === 1) return 'Yesterday';
  if (daysAgo < 7) return date.toLocaleDateString([], { weekday: 'short' });
  return date.toLocaleDateString([], { month: 'short', day: 'numeric' });
};

const parseInviteCode = (input: string) => {
  const value = input.trim();
  if (!value) return '';
  try {
    const url = new URL(value);
    const queryCode = url.searchParams.get('invite');
    if (queryCode) return queryCode.trim();
    return url.pathname.split('/').filter(Boolean).at(-1) || '';
  } catch {
    const queryMatch = /[?&]invite=([^&#]+)/i.exec(value);
    if (queryMatch) return decodeURIComponent(queryMatch[1]).trim();
    return value.replace(/^(?:invite|code):\s*/i, '').trim();
  }
};

export function MobileShell() {
  const { user, setUser, privateKey, keyInitializationError, isAuthenticated, token, logout } = useAuth();
  const { currentTheme, transitionToTheme } = useThemeCustomization();
  const { startCall } = useCall();
  const viewport = useViewportMetrics();

  const [bottomTab, setBottomTab] = useState<BottomTab>('home');
  const [friendsSubTab, setFriendsSubTab] = useState<FriendsSubTab>('online');
  const [notifFilter, setNotifFilter] = useState<'all' | 'mentions'>('all');
  const [activeContext, setActiveContext] = useState<ActiveContext>({ type: 'dms' });
  const [socket, setSocket] = useState<Socket | null>(null);

  const [onlineUsers, setOnlineUsers] = useState<User[]>([]);
  const [friends, setFriends] = useState<User[]>([]);
  const [conversations, setConversations] = useState<any[]>([]);
  const [groupChats, setGroupChats] = useState<any[]>([]);
  const [communitySpaces, setCommunitySpaces] = useState<any[]>([]);
  const [nicknames, setNicknames] = useState<Record<string, string>>({});
  const [friendRequests, setFriendRequests] = useState<any[]>([]);
  const [messageRequests, setMessageRequests] = useState<any[]>([]);
  const [blockedUsers, setBlockedUsers] = useState<string[]>([]);
  const [blockedUserProfiles, setBlockedUserProfiles] = useState<User[]>([]);
  const [activityUsers, setActivityUsers] = useState<any[]>([]);
  const [notifications, setNotifications] = useState<any[]>([]);
  const [acceptedUsers, setAcceptedUsers] = useState<string[]>([]);
  const [starredMessages, setStarredMessages] = useState<SavedMessageItem[]>([]);

  // Search
  const [dmSearch, setDmSearch] = useState('');
  const [friendSearchQuery, setFriendSearchQuery] = useState('');
  const [friendSearchResults, setFriendSearchResults] = useState<User[]>([]);
  const [isSearchingFriends, setIsSearchingFriends] = useState(false);

  // Modals / Sheets
  const [settingsModal, setSettingsModal] = useState<{ open: boolean; tab?: SettingsTab }>({ open: false });
  const [selectedProfile, setSelectedProfile] = useState<any | null>(null);
  const [isGroupModalOpen, setIsGroupModalOpen] = useState(false);
  const [showSavedPanel, setShowSavedPanel] = useState(false);
  const [showSupportSheet, setShowSupportSheet] = useState(false);
  const [reportedUserId, setReportedUserId] = useState<string | null>(null);
  const [showServerSheet, setShowServerSheet] = useState(false);
  const [isNoteModalOpen, setIsNoteModalOpen] = useState(false);
  const [oneTimeModal, setOneTimeModal] = useState<{ userId: string; username: string } | null>(null);
  const [oneTimeText, setOneTimeText] = useState('');
  const [customActivityInput, setCustomActivityInput] = useState(user?.customActivity || '');

  // Space Entry (Create / Join / Discover)
  const [showSpaceSheet, setShowSpaceSheet] = useState(false);
  const [spaceSheetTab, setSpaceSheetTab] = useState<'create' | 'join' | 'explore'>('explore');
  const [newSpaceName, setNewSpaceName] = useState('');
  const [newSpaceDesc, setNewSpaceDesc] = useState('');
  const [newSpaceCategory, setNewSpaceCategory] = useState('Gaming');
  const [newSpaceIsPublic, setNewSpaceIsPublic] = useState(false);
  const [newSpaceIcon, setNewSpaceIcon] = useState<File | null>(null);
  const [inviteCodeInput, setInviteCodeInput] = useState('');
  const [spaceActionBusy, setSpaceActionBusy] = useState(false);
  const [spaceActionError, setSpaceActionError] = useState('');
  const [publicSpaces, setPublicSpaces] = useState<any[]>([]);
  const [previewSpace, setPreviewSpace] = useState<any | null>(null);
  const [exploreQuery, setExploreQuery] = useState('');
  const [exploreCategory, setExploreCategory] = useState('');

  // Space Folders (Create + Edit + Delete)
  const foldersKey = `space_folders_${user?.userId || 'guest'}`;
  const [spaceFolders, setSpaceFolders] = useState<SpaceFolder[]>(() => {
    try {
      const raw = localStorage.getItem(`space_folders_${user?.userId || 'guest'}`);
      return raw ? JSON.parse(raw) : [];
    } catch {
      return [];
    }
  });
  const [expandedFolders, setExpandedFolders] = useState<Record<string, boolean>>({});
  const [showFolderEditor, setShowFolderEditor] = useState(false);
  const [editingFolderId, setEditingFolderId] = useState<string | null>(null);
  const [folderName, setFolderName] = useState('');
  const [folderColor, setFolderColor] = useState(FOLDER_COLORS[0]);
  const [folderSpaceIds, setFolderSpaceIds] = useState<string[]>([]);

  // Server probe sheet
  const [serverProbe, setServerProbe] = useState<BackendProbeResult | null>(null);
  const [serverUrlInput, setServerUrlInput] = useState(API_BASE || 'http://192.168.1.8:3000');
  const [scanningLan, setScanningLan] = useState(false);

  // Toast
  const [toast, setToast] = useState<{ message: string; type: 'success' | 'error' | 'info' } | null>(null);
  const showToast = useCallback((message: string, type: 'success' | 'error' | 'info' = 'info') => {
    setToast({ message, type });
    window.setTimeout(() => setToast(null), 3200);
  }, []);

  const privateKeyRef = useRef<CryptoKey | null>(privateKey);
  useEffect(() => {
    privateKeyRef.current = privateKey;
  }, [privateKey]);

  const decryptConversationList = useCallback(
    async (rawList: any[], key: CryptoKey | null) =>
      Promise.all(
        rawList.map(async (conv: any) => {
          const last = conv.lastMessage;
          if (!last?.content) return conv;
          if (last.isSystemMessage) {
            return { ...conv, lastMessage: { ...last, preview: last.content } };
          }
          let preview = last.senderId === user?.userId ? 'You sent a message' : 'Encrypted message';
          if (key) {
            try {
              let plaintext = '';
              try {
                plaintext = await decryptText(last.content, key, user?.userId);
              } catch {
                const env = JSON.parse(last.content);
                const candidate = last.senderId === user?.userId ? env.s || env.r : env.r || env.s;
                if (candidate) plaintext = await decryptText(candidate, key, user?.userId);
              }
              if (plaintext) {
                const payload = JSON.parse(plaintext);
                if (typeof payload.text === 'string' && payload.text.trim()) preview = payload.text.trim();
                else if (payload.mediaType === 'image') preview = 'Photo';
                else if (payload.mediaType === 'video') preview = 'Video';
                else if (payload.mediaType === 'audio') preview = 'Voice message';
                else if (payload.mediaType === 'gif') preview = 'GIF';
                else if (payload.mediaType === 'sticker') preview = 'Sticker';
                else if (payload.fileName) preview = payload.fileName;
                else preview = 'Attachment';
              }
            } catch {
              // keep encrypted fallback preview
            }
          }
          return { ...conv, lastMessage: { ...last, preview } };
        })
      ),
    [user?.userId]
  );

  const loadConversations = useCallback(async () => {
    const authToken = localStorage.getItem('token') || token;
    if (!authToken) return;
    try {
      const res = await fetch(`${API_BASE}/api/auth/conversations`, {
        headers: { Authorization: `Bearer ${authToken}` },
      });
      const data = await res.json();
      if (data.ok) {
        const list = await decryptConversationList(data.conversations || [], privateKeyRef.current);
        setConversations(list);
      }
    } catch {}
  }, [decryptConversationList, token]);

  const loadFriends = useCallback(async () => {
    const authToken = localStorage.getItem('token') || token;
    if (!authToken) return;
    try {
      const res = await fetch(`${API_BASE}/api/auth/friends`, {
        headers: { Authorization: `Bearer ${authToken}` },
      });
      const data = await res.json();
      if (data.ok) setFriends(data.friends || []);
    } catch {}
  }, [token]);

  const loadGroupChats = useCallback(async () => {
    const authToken = localStorage.getItem('token') || token;
    if (!authToken) return;
    try {
      const res = await fetch(`${API_BASE}/api/groups/me`, {
        headers: { Authorization: `Bearer ${authToken}` },
      });
      const data = await res.json();
      if (data.ok) setGroupChats(data.groups || []);
    } catch {}
  }, [token]);

  const loadCommunitySpaces = useCallback(async () => {
    const authToken = localStorage.getItem('token') || token;
    if (!authToken) return;
    try {
      const res = await fetch(`${API_BASE}/api/spaces/me`, {
        headers: { Authorization: `Bearer ${authToken}` },
      });
      const data = await res.json();
      if (data.ok) setCommunitySpaces(data.spaces || []);
    } catch {}
  }, [token]);

  const loadActivityFeed = useCallback(async () => {
    const authToken = localStorage.getItem('token') || token;
    if (!authToken) return;
    try {
      const res = await fetch(`${API_BASE}/api/auth/notes/activity`, {
        headers: { Authorization: `Bearer ${authToken}` },
      });
      const data = await res.json();
      if (data.ok && Array.isArray(data.users)) setActivityUsers(data.users);
    } catch {}
  }, [token]);

  const loadBootstrap = useCallback(async () => {
    const authToken = localStorage.getItem('token') || token;
    if (!authToken) return;
    try {
      const res = await fetch(`${API_BASE}/api/auth/bootstrap`, {
        headers: { Authorization: `Bearer ${authToken}` },
      });
      const data = await res.json();
      if (!res.ok || !data.ok) throw new Error('Bootstrap error');

      if (Array.isArray(data.onlineUsers)) setOnlineUsers(data.onlineUsers);
      if (Array.isArray(data.friends)) setFriends(data.friends);
      if (Array.isArray(data.groups)) setGroupChats(data.groups);
      if (Array.isArray(data.spaces)) setCommunitySpaces(data.spaces);
      if (Array.isArray(data.pendingRequests)) setFriendRequests(data.pendingRequests);
      if (Array.isArray(data.messageRequests)) setMessageRequests(data.messageRequests);
      if (Array.isArray(data.activityUsers)) setActivityUsers(data.activityUsers);
      if (Array.isArray(data.starredMessages)) setStarredMessages(data.starredMessages);
      if (data.availableAssets) {
        setCachedSpaceAssets(data.availableAssets.emojis || [], data.availableAssets.stickers || []);
      }
      if (Array.isArray(data.blockedUsers)) {
        setBlockedUserProfiles(data.blockedUsers);
        setBlockedUsers(data.blockedUsers.map((b: User) => b.userId));
      }
      if (data.me?.nicknames) {
        const map: Record<string, string> = {};
        data.me.nicknames.forEach((n: any) => {
          map[n.userId] = n.nickname;
        });
        setNicknames(map);
      }
      if (data.me?.oneTimeMessageAcceptedUsers) {
        setAcceptedUsers(data.me.oneTimeMessageAcceptedUsers);
      }
      if (Array.isArray(data.notifications)) {
        setNotifications(data.notifications);
      }
      if (Array.isArray(data.conversations)) {
        const list = await decryptConversationList(data.conversations, privateKeyRef.current);
        setConversations(list);
      }
    } catch {
      void loadFriends();
      void loadConversations();
      void loadGroupChats();
      void loadCommunitySpaces();
      void loadActivityFeed();
    }
  }, [decryptConversationList, loadActivityFeed, loadCommunitySpaces, loadConversations, loadFriends, loadGroupChats, token]);

  useEffect(() => {
    if (!privateKey) return;
    setConversations((prev) => {
      if (prev.length === 0) return prev;
      void decryptConversationList(prev, privateKey).then(setConversations);
      return prev;
    });
  }, [privateKey, decryptConversationList]);

  useEffect(() => {
    if (!isAuthenticated || !user?.userId || !token) return;

    const newSocket = io(SOCKET_URL, { auth: { token } });
    setSocket(newSocket);
    void loadBootstrap();

    newSocket.on('user:online', (u: User) =>
      setOnlineUsers((prev) => (prev.some((x) => x.userId === u.userId) ? prev : [...prev, u]))
    );
    newSocket.on('user:offline', (offlineId: string) =>
      setOnlineUsers((prev) => prev.filter((x) => x.userId !== offlineId))
    );
    newSocket.on('message:receive', () => void loadConversations());
    newSocket.on('conversation:message', () => void loadConversations());
    newSocket.on('message:edited', () => void loadConversations());
    newSocket.on('notification:new', (notif: any) => {
      if (notif.senderId === user.userId) return;
      setNotifications((prev) => [notif, ...prev.filter((i) => i.id !== notif.id)].slice(0, 100));
      if ((user as any).status !== 'dnd' && localStorage.getItem('soundEnabled') !== 'false') {
        const customSounds = getFriendCustomSounds(notif.senderId);
        playNotificationSound(customSounds.soundId);
      }
    });
    newSocket.on('message_request_received', (reqData: any) => {
      setMessageRequests((prev) => [...prev.filter((r) => r.id !== reqData.id), reqData]);
      showToast('New one-time message request received');
    });
    newSocket.on('one_time_accepted', () => void loadConversations());
    newSocket.on('friend_request_received', (reqUser: any) => {
      setFriendRequests((prev) => [...prev.filter((x) => x.userId !== reqUser.userId), reqUser]);
      showToast(`Friend request from ${reqUser.displayName || reqUser.username}`);
    });
    newSocket.on('friend_request_accepted', (d: any) => {
      void loadFriends();
      setFriendRequests((prev) => prev.filter((x) => x.userId !== d.userId));
    });
    newSocket.on('friend_request_declined', (d: any) => {
      setFriendRequests((prev) => prev.filter((x) => x.userId !== d.userId));
    });
    newSocket.on('friend_status_changed', (d: any) => {
      setFriends((prev) => prev.map((f) => (f.userId === d.userId ? { ...f, status: d.status } : f)));
      setOnlineUsers((prev) => prev.map((u) => (u.userId === d.userId ? { ...u, status: d.status } : u)));
    });
    newSocket.on('user_activity_changed', (d: any) => {
      setFriends((prev) => prev.map((f) => (f.userId === d.userId ? { ...f, customActivity: d.customActivity } : f)));
      setOnlineUsers((prev) => prev.map((u) => (u.userId === d.userId ? { ...u, customActivity: d.customActivity } : u)));
    });
    newSocket.on('user_note_updated', () => void loadActivityFeed());
    newSocket.on('user:profile-updated', (d: any) => {
      setFriends((prev) => prev.map((f) => (f.userId === d.userId ? { ...f, ...d } : f)));
      setOnlineUsers((prev) => prev.map((u) => (u.userId === d.userId ? { ...u, ...d } : u)));
      if (user.userId === d.userId) setUser((prev: any) => (prev ? { ...prev, ...d } : prev));
    });
    newSocket.on('group:created', () => void loadGroupChats());
    newSocket.on('group:settings-updated', () => void loadGroupChats());
    newSocket.on('group:members-updated', () => void loadGroupChats());
    newSocket.on('group:member-added', () => void loadGroupChats());
    newSocket.on('group:member-removed', (d: any) => {
      setGroupChats((prev) => prev.filter((g) => String(g._id) !== d.groupId));
      setActiveContext((cur) => (cur.type === 'space' && cur.id === d.groupId ? { type: 'dms' } : cur));
    });
    newSocket.on('space:member-removed', (d: any) => {
      setCommunitySpaces((prev) => prev.filter((s) => String(s._id) !== d.spaceId));
      setActiveContext((cur) => (cur.type === 'server' && cur.id === d.spaceId ? { type: 'dms' } : cur));
    });
    newSocket.on('space:deleted', (d: any) => {
      setCommunitySpaces((prev) => prev.filter((s) => String(s._id) !== d.spaceId));
      setActiveContext((cur) => (cur.type === 'server' && cur.id === d.spaceId ? { type: 'dms' } : cur));
    });

    return () => {
      newSocket.disconnect();
    };
  }, [isAuthenticated, user?.userId, token, loadActivityFeed, loadBootstrap, loadConversations, loadFriends, loadGroupChats, setUser, showToast]);

  useEffect(() => {
    try {
      localStorage.setItem(foldersKey, JSON.stringify(spaceFolders));
    } catch {}
  }, [foldersKey, spaceFolders]);

  useEffect(() => {
    const q = friendSearchQuery.trim();
    if (q.length < 2) {
      setFriendSearchResults([]);
      return;
    }
    const timer = window.setTimeout(async () => {
      setIsSearchingFriends(true);
      try {
        const res = await fetch(`${API_BASE}/api/auth/search?q=${encodeURIComponent(q)}`, {
          headers: { Authorization: `Bearer ${token}` },
        });
        const data = await res.json();
        if (data.ok) setFriendSearchResults(data.users || []);
      } catch {
        setFriendSearchResults([]);
      } finally {
        setIsSearchingFriends(false);
      }
    }, 300);
    return () => window.clearTimeout(timer);
  }, [friendSearchQuery, token]);

  const loadPublicSpaces = async (q = '', category = '') => {
    setSpaceActionError('');
    try {
      const params = new URLSearchParams();
      if (q.trim()) params.set('q', q.trim());
      if (category) params.set('category', category);
      const res = await fetch(`${API_BASE}/api/spaces/explore${params.size ? `?${params}` : ''}`, {
        headers: { Authorization: `Bearer ${token}` },
      });
      const data = await res.json();
      if (data.ok) setPublicSpaces(data.spaces || []);
    } catch {
      setSpaceActionError('Could not load public Spaces.');
    }
  };

  useEffect(() => {
    if (showSpaceSheet && spaceSheetTab === 'explore') {
      void loadPublicSpaces(exploreQuery, exploreCategory);
    }
  }, [showSpaceSheet, spaceSheetTab, exploreCategory]);

  const handleSaveRichNote = async (noteData: NoteData) => {
    try {
      const durationMap: Record<NoteData['duration'], string> = {
        '1day': '1day',
        '3days': '1day',
        '1week': '1day',
        manual: 'manual',
      };
      const textWithSong = noteData.song
        ? `${noteData.text ? `${noteData.text} · ` : ''}🎵 ${noteData.song.name} — ${noteData.song.artist}`
        : noteData.text;
      const res = await fetch(`${API_BASE}/api/auth/user/note`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
        body: JSON.stringify({
          text: textWithSong,
          duration: durationMap[noteData.duration] || '1day',
          gif: noteData.gif,
        }),
      });
      const data = await res.json();
      if (!res.ok || !data.ok) throw new Error(data.message || 'Could not save note');
      setUser({ ...user, note: data.note });
      setIsNoteModalOpen(false);
      void loadActivityFeed();
      showToast('Note updated!', 'success');
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Failed to save note', 'error');
    }
  };

  const handleUpdateCustomActivity = async () => {
    try {
      const res = await fetch(`${API_BASE}/api/auth/activity`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
        body: JSON.stringify({ customActivity: customActivityInput.trim() }),
      });
      const data = await res.json();
      if (!res.ok || !data.ok) throw new Error(data.message || 'Failed');
      setUser({ ...user, customActivity: customActivityInput.trim() });
      showToast('Activity status updated', 'success');
    } catch {
      showToast('Could not update activity', 'error');
    }
  };

  const handleSendOneTimeSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!oneTimeModal || !oneTimeText.trim()) return;
    try {
      const res = await fetch(`${API_BASE}/api/auth/messages/request`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
        body: JSON.stringify({ recipientUserId: oneTimeModal.userId, content: oneTimeText.trim() }),
      });
      const data = await res.json();
      if (!res.ok || !data.ok) throw new Error(data.message || 'Could not send request');
      showToast('One-time message sent!', 'success');
      setOneTimeModal(null);
      setOneTimeText('');
      setActiveContext({ type: 'dms', id: oneTimeModal.userId, name: oneTimeModal.username });
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Failed to send request', 'error');
    }
  };

  const handleCreateSpace = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newSpaceName.trim()) return;
    setSpaceActionBusy(true);
    setSpaceActionError('');
    try {
      const res = await fetch(`${API_BASE}/api/spaces`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
        body: JSON.stringify({
          name: newSpaceName.trim(),
          description: newSpaceDesc.trim(),
          scope: 'community',
          isPublic: newSpaceIsPublic,
          category: newSpaceCategory,
        }),
      });
      const data = await res.json();
      if (!res.ok || !data.ok) throw new Error(data.message || 'Could not create Space.');
      if (newSpaceIcon) {
        const form = new FormData();
        form.append('kind', 'icon');
        form.append('file', newSpaceIcon);
        const iconRes = await fetch(`${API_BASE}/api/spaces/${data.space._id}/assets/upload`, {
          method: 'POST',
          headers: { Authorization: `Bearer ${token}` },
          body: form,
        });
        const iconData = await iconRes.json().catch(() => ({}));
        if (iconRes.ok && iconData.icon) data.space.icon = iconData.icon;
      }
      setCommunitySpaces((prev) => [...prev, data.space]);
      setActiveContext({ type: 'server', id: String(data.space._id), name: data.space.name });
      setNewSpaceName('');
      setNewSpaceDesc('');
      setNewSpaceIcon(null);
      setShowSpaceSheet(false);
    } catch (err) {
      setSpaceActionError(err instanceof Error ? err.message : 'Failed to create Space.');
    } finally {
      setSpaceActionBusy(false);
    }
  };

  const handleJoinByInvite = async (e: React.FormEvent) => {
    e.preventDefault();
    const code = parseInviteCode(inviteCodeInput);
    if (!code) {
      setSpaceActionError('Paste an invite link or code.');
      return;
    }
    setSpaceActionBusy(true);
    setSpaceActionError('');
    try {
      const res = await fetch(`${API_BASE}/api/spaces/join/${encodeURIComponent(code)}`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${token}` },
      });
      const data = await res.json();
      if (!res.ok || !data.ok) throw new Error(data.message || 'Invalid or expired invite.');
      setCommunitySpaces((prev) =>
        prev.some((s) => String(s._id) === String(data.space._id)) ? prev : [...prev, data.space]
      );
      setActiveContext({ type: 'server', id: String(data.space._id), name: data.space.name });
      setInviteCodeInput('');
      setShowSpaceSheet(false);
    } catch (err) {
      setSpaceActionError(err instanceof Error ? err.message : 'Could not join Space.');
    } finally {
      setSpaceActionBusy(false);
    }
  };

  const handleJoinPublicSpace = async (spaceId: string) => {
    setSpaceActionBusy(true);
    try {
      const res = await fetch(`${API_BASE}/api/spaces/${encodeURIComponent(spaceId)}/join-public`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${token}` },
      });
      const data = await res.json();
      if (!res.ok || !data.ok) throw new Error(data.message || 'Could not join Space.');
      setCommunitySpaces((prev) =>
        prev.some((s) => String(s._id) === String(data.space._id)) ? prev : [...prev, data.space]
      );
      setActiveContext({ type: 'server', id: String(data.space._id), name: data.space.name });
      setPreviewSpace(null);
      setShowSpaceSheet(false);
    } catch (err) {
      setSpaceActionError(err instanceof Error ? err.message : 'Could not join Space.');
    } finally {
      setSpaceActionBusy(false);
    }
  };

  const handlePreviewPublicSpace = async (spaceId: string) => {
    try {
      const res = await fetch(`${API_BASE}/api/spaces/explore/${encodeURIComponent(spaceId)}`, {
        headers: { Authorization: `Bearer ${token}` },
      });
      const data = await res.json();
      if (data.ok && data.space) setPreviewSpace(data.space);
    } catch {}
  };

  const handleCreateGroup = async (name: string, memberIds: string[]) => {
    try {
      const res = await fetch(`${API_BASE}/api/groups/create`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
        body: JSON.stringify({ name, memberIds }),
      });
      const data = await res.json();
      if (!res.ok || !data.ok) throw new Error(data.message || 'Could not create group.');
      setGroupChats((prev) => [data.group, ...prev]);
      setIsGroupModalOpen(false);
      setActiveContext({ type: 'space', id: String(data.group._id), name: data.group.name });
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Could not create group.', 'error');
    }
  };

  const updatePresence = async (status: 'active' | 'inactive' | 'dnd' | 'offline') => {
    if (!user) return;
    try {
      const res = await fetch(`${API_BASE}/api/auth/status`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
        body: JSON.stringify({ status }),
      });
      const data = await res.json();
      if (data.ok) setUser({ ...user, status });
    } catch {
      showToast('Could not update status', 'error');
    }
  };

  const onlineUserIds = useMemo(() => new Set(onlineUsers.map((u) => u.userId)), [onlineUsers]);
  const onlineFriends = useMemo(() => friends.filter((f) => onlineUserIds.has(f.userId)), [friends, onlineUserIds]);
  const unreadNotifCount = useMemo(() => notifications.filter((n) => !n.readAt).length, [notifications]);

  const isInsideChatOrSpace =
    (activeContext.type === 'dms' && Boolean(activeContext.id)) ||
    (activeContext.type === 'space' && Boolean(activeContext.id)) ||
    (activeContext.type === 'server' && Boolean(activeContext.id));

  // Discord-Mobile Gesture: Swipe RIGHT inside DM / Group chat to go back to DMs & Servers
  const { dragOffsetX, swipeHandlers: chatSwipeHandlers } = useHorizontalSwipe({
    disabled: !(activeContext.type === 'dms' || activeContext.type === 'space') || !activeContext.id,
    onSwipeRight: () => setActiveContext({ type: 'dms' }),
  });

  const folderedSpaceIdSet = useMemo(() => {
    const ids = new Set<string>();
    spaceFolders.forEach((f) => f.spaceIds.forEach((id) => ids.add(id)));
    return ids;
  }, [spaceFolders]);

  const unfolderedSpaces = useMemo(
    () => communitySpaces.filter((s) => !folderedSpaceIdSet.has(String(s._id))),
    [communitySpaces, folderedSpaceIdSet]
  );

  const combinedHomeFeed = useMemo(() => {
    const q = dmSearch.trim().toLowerCase();
    const dmItems = conversations.map((c) => {
      const peer = c.otherUser || c.user || {};
      const display = nicknames[peer.userId] || peer.displayName || peer.username || 'Conversation';
      return {
        kind: 'dm' as const,
        id: peer.userId,
        name: display,
        avatar: peer.avatar,
        online: onlineUserIds.has(peer.userId),
        status: peer.status,
        preview: c.lastMessage?.preview || 'Tap to message',
        time: c.lastMessage?.timestamp || c.updatedAt || Date.now(),
        unread: c.unreadCount || 0,
      };
    });
    const grpItems = groupChats.map((g) => ({
      kind: 'group' as const,
      id: String(g._id),
      name: g.name || 'Group Chat',
      avatar: g.icon || '',
      online: false,
      status: 'active',
      preview: `${(g.members || []).length} members`,
      time: g.updatedAt || g.createdAt || Date.now(),
      unread: 0,
    }));
    const merged = [...dmItems, ...grpItems].sort(
      (a, b) => new Date(b.time).getTime() - new Date(a.time).getTime()
    );
    if (!q) return merged;
    return merged.filter((item) => item.name.toLowerCase().includes(q));
  }, [conversations, dmSearch, groupChats, nicknames, onlineUserIds]);

  const filteredNotifications = useMemo(
    () => (notifFilter === 'mentions' ? notifications.filter((n) => n.type === 'mention') : notifications),
    [notifFilter, notifications]
  );

  const openFriendCall = (friend: User, media: 'audio' | 'video') => {
    if (!user?.userId) return;
    const roomId = [user.userId, friend.userId].sort().join('_');
    startCall(roomId, media, [friend.userId]);
  };

  if (!user) return null;

  return (
    <div className="dashboard-shell frutiger-shell-bg h-[100dvh] w-full flex flex-col overflow-hidden mobile-safe-top">
      {toast && (
        <div
          className={`fixed top-12 left-4 right-4 z-[200] rounded-2xl px-4 py-3 text-xs font-extrabold shadow-xl border ${
            toast.type === 'error'
              ? 'frutiger-btn-danger text-white'
              : toast.type === 'success'
                ? 'frutiger-btn-success text-white'
                : 'frutiger-card text-[var(--text-primary)]'
          }`}
        >
          {toast.message}
        </div>
      )}

      {isInsideChatOrSpace ? (
        <div
          {...(activeContext.type !== 'server' ? chatSwipeHandlers : {})}
          className="flex-1 min-h-0 flex flex-col overflow-hidden transition-transform duration-150"
          style={dragOffsetX > 0 ? { transform: `translateX(${dragOffsetX}px)` } : undefined}
        >
          {activeContext.type === 'server' && activeContext.id ? (
            <Suspense
              fallback={
                <div className="flex-1 flex items-center justify-center text-sm font-bold text-[var(--text-secondary)]">
                  Opening Space...
                </div>
              }
            >
              <SpaceView
                spaceId={activeContext.id}
                initialChannelId={activeContext.channelId}
                user={user}
                privateKey={privateKey}
                socket={socket}
                friends={friends}
                onOpenProfile={(profile: any) => setSelectedProfile(profile)}
                onExit={() => setActiveContext({ type: 'dms' })}
              />
            </Suspense>
          ) : (
            <ChatWindow
              activeContext={activeContext}
              setActiveContext={setActiveContext}
              user={user}
              friends={friends}
              nicknames={nicknames}
              privateKey={privateKey}
              socket={socket}
              onViewProfile={(profile: any) => setSelectedProfile(profile)}
              isMobile={true}
              spaces={groupChats}
              acceptedUsers={acceptedUsers}
            />
          )}
        </div>
      ) : (
        <>
          <div className="flex-1 min-h-0 flex flex-col overflow-hidden">
            {/* TAB 1: HOME (SPACE RAIL + FRUTIGER DMs/NOTES/REQUESTS) */}
            {bottomTab === 'home' && (
              <div className="flex-1 min-h-0 flex overflow-hidden">
                <aside
                  style={{ width: `${viewport.railWidth}px` }}
                  className="frutiger-rail-surface shrink-0 border-r border-[var(--app-border)] flex flex-col items-center py-3 gap-2.5 overflow-y-auto no-scrollbar"
                >
                  <button
                    type="button"
                    onClick={() => setActiveContext({ type: 'dms' })}
                    className="w-12 h-12 rounded-2xl aqua-button frutiger-gloss-pill flex items-center justify-center shadow-md"
                    aria-label="Direct Messages"
                  >
                    <MessageCircle className="w-5 h-5" />
                  </button>

                  <div className="w-8 h-[1px] bg-[var(--app-border)]" />

                  {spaceFolders.map((folder) => {
                    const isOpen = Boolean(expandedFolders[folder.id]);
                    const folderSpaces = communitySpaces.filter((s) => folder.spaceIds.includes(String(s._id)));
                    return (
                      <div key={folder.id} className="flex flex-col items-center gap-1.5">
                        <div className="relative">
                          <button
                            type="button"
                            onClick={() => setExpandedFolders((prev) => ({ ...prev, [folder.id]: !isOpen }))}
                            onContextMenu={(e) => {
                              e.preventDefault();
                              setEditingFolderId(folder.id);
                              setFolderName(folder.name);
                              setFolderColor(folder.color);
                              setFolderSpaceIds(folder.spaceIds);
                              setShowFolderEditor(true);
                            }}
                            className="w-12 h-12 rounded-2xl border border-[var(--app-border)] flex items-center justify-center shadow-sm"
                            style={{ background: `${folder.color}2a`, color: folder.color }}
                            title={folder.name}
                          >
                            <Folder className="w-5 h-5" />
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              setEditingFolderId(folder.id);
                              setFolderName(folder.name);
                              setFolderColor(folder.color);
                              setFolderSpaceIds(folder.spaceIds);
                              setShowFolderEditor(true);
                            }}
                            aria-label="Edit Folder"
                            className="absolute -bottom-1 -right-1 w-4 h-4 rounded-full bg-[var(--app-panel)] border border-[var(--app-border)] flex items-center justify-center text-[var(--text-primary)]"
                          >
                            <Edit3 className="w-2.5 h-2.5" />
                          </button>
                        </div>
                        {isOpen &&
                          folderSpaces.map((sp) => (
                            <button
                              key={sp._id}
                              type="button"
                              onClick={() => setActiveContext({ type: 'server', id: String(sp._id), name: sp.name })}
                              className="metro-tile w-11 h-11 rounded-2xl overflow-hidden frutiger-card flex items-center justify-center text-sm font-extrabold text-[var(--text-primary)]"
                            >
                              {sp.icon ? <img src={sp.icon} alt="" className="w-full h-full object-cover" /> : (sp.name?.[0] || 'S').toUpperCase()}
                            </button>
                          ))}
                      </div>
                    );
                  })}

                  {unfolderedSpaces.map((sp) => (
                    <button
                      key={sp._id}
                      type="button"
                      onClick={() => setActiveContext({ type: 'server', id: String(sp._id), name: sp.name })}
                      className="metro-tile w-12 h-12 rounded-2xl overflow-hidden frutiger-card flex items-center justify-center text-sm font-extrabold text-[var(--text-primary)] shrink-0"
                      title={sp.name}
                    >
                      {sp.icon ? <img src={sp.icon} alt="" className="w-full h-full object-cover" /> : (sp.name?.[0] || 'S').toUpperCase()}
                    </button>
                  ))}

                  <button
                    type="button"
                    onClick={() => {
                      setSpaceSheetTab('explore');
                      setShowSpaceSheet(true);
                    }}
                    className="w-12 h-12 rounded-2xl frutiger-btn-success text-white flex items-center justify-center shrink-0"
                    aria-label="Add or Discover Space"
                  >
                    <Plus className="w-5 h-5" />
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      setEditingFolderId(null);
                      setFolderName('');
                      setFolderColor(FOLDER_COLORS[0]);
                      setFolderSpaceIds([]);
                      setShowFolderEditor(true);
                    }}
                    className="w-11 h-11 rounded-2xl frutiger-card text-[var(--text-secondary)] flex items-center justify-center shrink-0"
                    aria-label="New Space Folder"
                  >
                    <FolderPlus className="w-4 h-4" />
                  </button>
                </aside>

                <div className="flex-1 min-w-0 flex flex-col overflow-hidden">
                  <header className="frutiger-glass-header px-3.5 py-2.5 flex items-center justify-between border-b border-[var(--app-border)] shrink-0">
                    <div className="flex items-center gap-2 min-w-0">
                      <img src="/logo.png" alt="" className="w-6 h-6 rounded-lg object-contain shrink-0" />
                      <h1 className="text-lg font-black tracking-tight text-[var(--text-primary)] truncate">Messages</h1>
                    </div>
                    <div className="flex items-center gap-1.5 shrink-0">
                      <button
                        type="button"
                        onClick={() => setIsGroupModalOpen(true)}
                        className="p-2 rounded-full frutiger-card text-[var(--text-primary)]"
                        aria-label="New Group Chat"
                      >
                        <MessageSquarePlus className="w-4 h-4" />
                      </button>
                      <button
                        type="button"
                        onClick={() => setShowSavedPanel(true)}
                        className="p-2 rounded-full frutiger-card text-amber-500"
                        aria-label="Saved Messages"
                      >
                        <Star className="w-4 h-4" />
                      </button>
                      <button
                        type="button"
                        onClick={() => setSettingsModal({ open: true, tab: 'appearance' })}
                        className="p-2 rounded-full frutiger-card text-[var(--app-accent)]"
                        aria-label="Themes"
                      >
                        <Palette className="w-4 h-4" />
                      </button>
                    </div>
                  </header>

                  {/* E2EE Cross-Device Sync Alert Banner */}
                  {keyInitializationError && (
                    <button
                      type="button"
                      onClick={() => setSettingsModal({ open: true, tab: 'privacy' })}
                      className="mx-3 mt-2.5 rounded-2xl bg-amber-500/15 border border-amber-500/40 px-3 py-2 flex items-center gap-2 text-left"
                    >
                      <Lock className="w-4 h-4 text-amber-500 shrink-0" />
                      <div className="min-w-0 flex-1">
                        <p className="text-xs font-extrabold text-[var(--text-primary)]">Sync Encrypted Chats</p>
                        <p className="text-[11px] text-[var(--text-secondary)] truncate">{keyInitializationError}</p>
                      </div>
                      <ChevronRight className="w-4 h-4 text-[var(--text-secondary)] shrink-0" />
                    </button>
                  )}

                  {/* Search Input */}
                  <div className="px-3.5 py-2 shrink-0">
                    <div className="flex items-center gap-2 rounded-2xl matte-input px-3 py-2">
                      <Search className="w-4 h-4 text-[var(--text-secondary)] shrink-0" />
                      <input
                        type="text"
                        value={dmSearch}
                        onChange={(e) => setDmSearch(e.target.value)}
                        placeholder="Search messages & groups..."
                        className="w-full bg-transparent text-sm text-[var(--text-input)] outline-none"
                      />
                    </div>
                  </div>

                  {/* Story Strip: Your Rich Note + Online Friends */}
                  <div
                    data-no-swipe="true"
                    className="px-3.5 py-2 flex items-center gap-3 overflow-x-auto no-scrollbar border-b border-[var(--app-border)]/50 shrink-0"
                  >
                    <button
                      type="button"
                      onClick={() => setIsNoteModalOpen(true)}
                      className="flex flex-col items-center gap-1 shrink-0 w-16"
                    >
                      <div className="relative">
                        <div className="w-12 h-12 rounded-full overflow-hidden frutiger-gloss-pill flex items-center justify-center font-extrabold border-2 border-white/60">
                          {user.avatar ? (
                            <img src={user.avatar} alt="" className="w-full h-full object-cover" />
                          ) : (
                            (user.displayName || user.username)?.[0]?.toUpperCase()
                          )}
                        </div>
                        <span className="absolute -bottom-0.5 -right-0.5 w-4 h-4 rounded-full bg-emerald-500 text-white text-[10px] font-bold flex items-center justify-center border border-white">
                          +
                        </span>
                      </div>
                      <span className="text-[11px] font-bold truncate w-full text-center text-[var(--text-secondary)]">
                        {(user as any).note?.text ? (user as any).note.text : 'Set Note'}
                      </span>
                    </button>

                    {onlineFriends.map((friend) => (
                      <button
                        key={friend.userId}
                        type="button"
                        onClick={() =>
                          setActiveContext({
                            type: 'dms',
                            id: friend.userId,
                            name: nicknames[friend.userId] || friend.displayName || friend.username,
                          })
                        }
                        className="flex flex-col items-center gap-1 shrink-0 w-16"
                      >
                        <div className="relative">
                          <div className="w-12 h-12 rounded-full overflow-hidden frutiger-card flex items-center justify-center font-bold text-[var(--text-primary)]">
                            {friend.avatar ? (
                              <img src={friend.avatar} alt="" className="w-full h-full object-cover" />
                            ) : (
                              (friend.displayName || friend.username)?.[0]?.toUpperCase()
                            )}
                          </div>
                          <span className="absolute bottom-0 right-0 w-3.5 h-3.5 rounded-full bg-emerald-500 border-2 border-[var(--app-bg)]" />
                        </div>
                        <span className="text-[11px] font-bold truncate w-full text-center text-[var(--text-primary)]">
                          {nicknames[friend.userId] || friend.displayName || friend.username}
                        </span>
                      </button>
                    ))}
                  </div>

                  {/* Conversation & Message Requests Feed */}
                  <div className="flex-1 overflow-y-auto p-3 space-y-2">
                    {messageRequests.length > 0 && (
                      <div className="frutiger-card rounded-2xl p-3 space-y-2 border border-[var(--app-accent)]/40">
                        <p className="text-xs font-extrabold text-[var(--app-accent)]">
                          {messageRequests.length} One-Time Message Request(s)
                        </p>
                        {messageRequests.map((req) => (
                          <div key={req.id} className="rounded-xl bg-[var(--app-panel)] border border-[var(--app-border)] p-2.5 space-y-2">
                            <p className="text-xs font-bold text-[var(--text-primary)]">
                              @{req.senderUsername || req.senderName || 'Someone'}
                            </p>
                            <p className="text-xs text-[var(--text-secondary)]">{req.content}</p>
                            <div className="flex gap-2">
                              <button
                                type="button"
                                onClick={async () => {
                                  await fetch(`${API_BASE}/api/auth/messages/request/action`, {
                                    method: 'POST',
                                    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
                                    body: JSON.stringify({ requestId: req.id, action: 'accept' }),
                                  });
                                  setMessageRequests((prev) => prev.filter((r) => r.id !== req.id));
                                  setAcceptedUsers((prev) => [...prev, req.senderId]);
                                  void loadConversations();
                                  setActiveContext({ type: 'dms', id: req.senderId });
                                }}
                                className="flex-1 py-1.5 rounded-full frutiger-btn-success text-white text-xs font-bold"
                              >
                                Accept
                              </button>
                              <button
                                type="button"
                                onClick={async () => {
                                  await fetch(`${API_BASE}/api/auth/messages/request/action`, {
                                    method: 'POST',
                                    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
                                    body: JSON.stringify({ requestId: req.id, action: 'reject' }),
                                  });
                                  setMessageRequests((prev) => prev.filter((r) => r.id !== req.id));
                                }}
                                className="flex-1 py-1.5 rounded-full frutiger-btn-light text-[var(--text-primary)] text-xs font-bold"
                              >
                                Decline
                              </button>
                            </div>
                          </div>
                        ))}
                      </div>
                    )}

                    {/* Saved Messages / Note-to-Self Shortcut */}
                    <button
                      type="button"
                      onClick={() =>
                        setActiveContext({
                          type: 'dms',
                          id: user.userId,
                          name: 'Saved Messages',
                        })
                      }
                      className="w-full frutiger-card rounded-2xl px-3 py-2.5 flex items-center gap-3 text-left"
                    >
                      <div className="w-11 h-11 rounded-full aqua-button frutiger-gloss-pill flex items-center justify-center shrink-0">
                        <Star className="w-5 h-5" />
                      </div>
                      <div className="min-w-0 flex-1">
                        <p className="text-sm font-extrabold text-[var(--text-primary)]">Saved Messages</p>
                        <p className="text-xs text-[var(--text-secondary)] truncate">Personal encrypted cloud notes & stars</p>
                      </div>
                    </button>

                    {combinedHomeFeed.length === 0 ? (
                      <div className="text-center px-6 py-10 space-y-3">
                        <MessageCircle className="w-10 h-10 mx-auto text-[var(--text-secondary)] opacity-50" />
                        <p className="text-sm font-bold text-[var(--text-secondary)]">No conversations yet</p>
                        <button
                          type="button"
                          onClick={() => setBottomTab('friends')}
                          className="px-5 py-2.5 rounded-full aqua-button frutiger-gloss-pill text-xs font-extrabold"
                        >
                          Add Friends or Start a Chat
                        </button>
                      </div>
                    ) : (
                      combinedHomeFeed.map((item) => (
                        <button
                          key={`${item.kind}_${item.id}`}
                          type="button"
                          onClick={() =>
                            setActiveContext({
                              type: item.kind === 'dm' ? 'dms' : 'space',
                              id: item.id,
                              name: item.name,
                            })
                          }
                          className="w-full frutiger-card rounded-2xl px-3 py-3 flex items-center gap-3 text-left"
                        >
                          <div className="relative shrink-0">
                            <div className="w-12 h-12 rounded-full overflow-hidden bg-[var(--app-panel)] border border-[var(--app-border)] flex items-center justify-center font-extrabold text-base text-[var(--text-primary)]">
                              {item.avatar ? (
                                <img src={item.avatar} alt="" className="w-full h-full object-cover" />
                              ) : (
                                (item.name?.[0] || '?').toUpperCase()
                              )}
                            </div>
                            {item.kind === 'dm' && item.online && (
                              <span className="absolute bottom-0 right-0 w-3.5 h-3.5 rounded-full bg-emerald-500 border-2 border-[var(--app-panel)]" />
                            )}
                          </div>
                          <div className="flex-1 min-w-0">
                            <div className="flex items-center justify-between gap-2">
                              <span className="font-extrabold text-sm text-[var(--text-primary)] truncate">{item.name}</span>
                              <span className="text-[11px] font-semibold text-[var(--text-secondary)] shrink-0">
                                {formatConversationTime(item.time)}
                              </span>
                            </div>
                            <p className="text-xs text-[var(--text-secondary)] truncate mt-0.5">{item.preview}</p>
                          </div>
                          {item.unread > 0 && (
                            <span className="min-w-5 h-5 px-1.5 rounded-full frutiger-gloss-pill text-[11px] font-extrabold flex items-center justify-center">
                              {item.unread}
                            </span>
                          )}
                        </button>
                      ))
                    )}
                  </div>
                </div>
              </div>
            )}

            {/* TAB 2: FRIENDS & ACTIVE NOW */}
            {bottomTab === 'friends' && (
              <div className="flex-1 min-h-0 flex flex-col overflow-hidden">
                <header className="frutiger-glass-header px-4 py-3 border-b border-[var(--app-border)] flex items-center justify-between shrink-0">
                  <h1 className="text-xl font-black text-[var(--text-primary)]">Friends</h1>
                  <span className="text-xs font-bold text-[var(--text-secondary)]">
                    {onlineFriends.length} online • {friends.length} total
                  </span>
                </header>

                <div className="px-4 pt-3 pb-2 space-y-2 shrink-0">
                  <div className="flex items-center gap-2 rounded-2xl matte-input px-3 py-2">
                    <UserPlus className="w-4 h-4 text-[var(--app-accent)] shrink-0" />
                    <input
                      type="text"
                      value={friendSearchQuery}
                      onChange={(e) => setFriendSearchQuery(e.target.value)}
                      placeholder="Find users by username..."
                      className="w-full bg-transparent text-sm text-[var(--text-input)] outline-none"
                    />
                    {friendSearchQuery && (
                      <button type="button" onClick={() => setFriendSearchQuery('')}>
                        <X className="w-4 h-4 text-[var(--text-secondary)]" />
                      </button>
                    )}
                  </div>

                  {friendSearchQuery.trim().length >= 2 && (
                    <div className="frutiger-card rounded-2xl p-2 space-y-1.5 max-h-60 overflow-y-auto">
                      {isSearchingFriends ? (
                        <p className="text-xs text-[var(--text-secondary)] p-2">Searching...</p>
                      ) : friendSearchResults.length === 0 ? (
                        <p className="text-xs text-[var(--text-secondary)] p-2">No users found.</p>
                      ) : (
                        friendSearchResults.map((u) => (
                          <div key={u.userId} className="flex items-center justify-between gap-2 p-2 rounded-xl bg-[var(--app-panel)] border border-[var(--app-border)]">
                            <button
                              type="button"
                              onClick={() => setSelectedProfile(u)}
                              className="flex items-center gap-2.5 min-w-0 text-left flex-1"
                            >
                              <div className="w-9 h-9 rounded-full overflow-hidden bg-[var(--app-surface)] flex items-center justify-center font-bold text-[var(--text-primary)] shrink-0">
                                {u.avatar ? <img src={u.avatar} alt="" className="w-full h-full object-cover" /> : u.username[0]?.toUpperCase()}
                              </div>
                              <div className="min-w-0">
                                <p className="text-sm font-bold text-[var(--text-primary)] truncate">{u.displayName || u.username}</p>
                                <p className="text-[11px] text-[var(--text-secondary)] truncate">@{u.username}</p>
                              </div>
                            </button>
                            <div className="flex items-center gap-1.5 shrink-0">
                              <button
                                type="button"
                                onClick={() => {
                                  setOneTimeModal({ userId: u.userId, username: u.displayName || u.username });
                                  setOneTimeText('');
                                }}
                                className="px-2.5 py-1.5 rounded-full frutiger-btn-light text-[var(--text-primary)] text-[11px] font-bold"
                                title="Send One-Time Message"
                              >
                                Ping
                              </button>
                              <button
                                type="button"
                                onClick={async () => {
                                  const res = await fetch(`${API_BASE}/api/auth/friends/request`, {
                                    method: 'POST',
                                    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
                                    body: JSON.stringify({ userId: u.userId }),
                                  });
                                  const data = await res.json();
                                  showToast(data.ok ? 'Friend request sent!' : data.message || 'Failed', data.ok ? 'success' : 'error');
                                }}
                                className="px-3 py-1.5 rounded-full frutiger-gloss-pill text-xs font-bold"
                              >
                                Add
                              </button>
                            </div>
                          </div>
                        ))
                      )}
                    </div>
                  )}

                  <div data-no-swipe="true" className="flex gap-2 overflow-x-auto no-scrollbar py-1">
                    {(
                      [
                        ['online', `Online (${onlineFriends.length})`],
                        ['all', `All (${friends.length})`],
                        ['pending', `Pending (${friendRequests.length})`],
                        ['active', 'Active & Notes'],
                        ['blocked', `Blocked (${blockedUserProfiles.length})`],
                      ] as const
                    ).map(([id, label]) => (
                      <button
                        key={id}
                        type="button"
                        onClick={() => setFriendsSubTab(id)}
                        className={`shrink-0 px-3.5 py-1.5 rounded-full text-xs font-extrabold border ${
                          friendsSubTab === id
                            ? 'frutiger-gloss-pill'
                            : 'frutiger-card text-[var(--text-secondary)]'
                        }`}
                      >
                        {label}
                      </button>
                    ))}
                  </div>
                </div>

                <div className="flex-1 overflow-y-auto px-4 pb-4 space-y-2">
                  {(friendsSubTab === 'online' || friendsSubTab === 'all') &&
                    (friendsSubTab === 'online' ? onlineFriends : friends).map((friend) => (
                      <div key={friend.userId} className="frutiger-card flex items-center justify-between gap-2 rounded-2xl p-3">
                        <button
                          type="button"
                          onClick={() => setSelectedProfile(friend)}
                          className="flex items-center gap-3 min-w-0 flex-1 text-left"
                        >
                          <div className="relative shrink-0">
                            <div className="w-11 h-11 rounded-full overflow-hidden bg-[var(--app-panel)] border border-[var(--app-border)] flex items-center justify-center font-bold text-[var(--text-primary)]">
                              {friend.avatar ? (
                                <img src={friend.avatar} alt="" className="w-full h-full object-cover" />
                              ) : (
                                (friend.displayName || friend.username)?.[0]?.toUpperCase()
                              )}
                            </div>
                            {onlineUserIds.has(friend.userId) && (
                              <span className="absolute bottom-0 right-0 w-3 h-3 rounded-full bg-emerald-500 border-2 border-[var(--app-panel)]" />
                            )}
                          </div>
                          <div className="min-w-0">
                            <p className="font-extrabold text-sm text-[var(--text-primary)] truncate">
                              {nicknames[friend.userId] || friend.displayName || friend.username}
                            </p>
                            <p className="text-[11px] text-[var(--text-secondary)] truncate">
                              {friend.customActivity || `@${friend.username}`}
                            </p>
                          </div>
                        </button>
                        <div className="flex items-center gap-1.5 shrink-0">
                          <button
                            type="button"
                            onClick={() =>
                              setActiveContext({
                                type: 'dms',
                                id: friend.userId,
                                name: nicknames[friend.userId] || friend.displayName || friend.username,
                              })
                            }
                            className="p-2.5 rounded-xl frutiger-card text-[var(--text-primary)]"
                            aria-label="Message"
                          >
                            <MessageCircle className="w-4 h-4" />
                          </button>
                          <button
                            type="button"
                            onClick={() => openFriendCall(friend, 'audio')}
                            className="p-2.5 rounded-xl frutiger-btn-success text-white"
                            aria-label="Voice Call"
                          >
                            <Phone className="w-4 h-4" />
                          </button>
                          <button
                            type="button"
                            onClick={() => openFriendCall(friend, 'video')}
                            className="p-2.5 rounded-xl frutiger-gloss-pill"
                            aria-label="Video Call"
                          >
                            <Video className="w-4 h-4" />
                          </button>
                        </div>
                      </div>
                    ))}

                  {friendsSubTab === 'pending' &&
                    (friendRequests.length === 0 ? (
                      <p className="text-center text-sm font-semibold text-[var(--text-secondary)] py-10">
                        No pending friend requests.
                      </p>
                    ) : (
                      friendRequests.map((req) => (
                        <div key={req.userId} className="frutiger-card flex items-center justify-between rounded-2xl p-3">
                          <div className="flex items-center gap-3 min-w-0">
                            <div className="w-10 h-10 rounded-full bg-[var(--app-panel)] border border-[var(--app-border)] flex items-center justify-center font-bold text-[var(--text-primary)]">
                              {(req.displayName || req.username)?.[0]?.toUpperCase()}
                            </div>
                            <div className="min-w-0">
                              <p className="text-sm font-bold text-[var(--text-primary)] truncate">{req.displayName || req.username}</p>
                              <p className="text-[11px] text-[var(--text-secondary)]">@{req.username}</p>
                            </div>
                          </div>
                          <div className="flex items-center gap-2">
                            <button
                              type="button"
                              onClick={async () => {
                                await fetch(`${API_BASE}/api/auth/friends/accept`, {
                                  method: 'POST',
                                  headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
                                  body: JSON.stringify({ userId: req.userId }),
                                });
                                setFriendRequests((prev) => prev.filter((x) => x.userId !== req.userId));
                                void loadFriends();
                              }}
                              className="px-3 py-2 rounded-full frutiger-btn-success text-white text-xs font-bold"
                            >
                              Accept
                            </button>
                            <button
                              type="button"
                              onClick={async () => {
                                await fetch(`${API_BASE}/api/auth/friends/reject`, {
                                  method: 'POST',
                                  headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
                                  body: JSON.stringify({ requesterUserId: req.userId }),
                                });
                                setFriendRequests((prev) => prev.filter((x) => x.userId !== req.userId));
                              }}
                              className="px-3 py-2 rounded-full frutiger-btn-light text-[var(--text-primary)] text-xs font-bold"
                            >
                              Decline
                            </button>
                          </div>
                        </div>
                      ))
                    ))}

                  {friendsSubTab === 'active' && (
                    <ActiveNowPanel
                      activeUsers={activityUsers}
                      onlineFriends={onlineFriends}
                      currentUser={user}
                      currentUserId={user.userId}
                      fullWidth
                      onViewProfile={(u) => setSelectedProfile(u)}
                      onMessageUser={(id, name) => setActiveContext({ type: 'dms', id, name })}
                      onOpenSetNote={() => setIsNoteModalOpen(true)}
                    />
                  )}

                  {friendsSubTab === 'blocked' &&
                    (blockedUserProfiles.length === 0 ? (
                      <p className="text-center text-sm font-semibold text-[var(--text-secondary)] py-10">No blocked users.</p>
                    ) : (
                      blockedUserProfiles.map((b) => (
                        <div key={b.userId} className="frutiger-card flex items-center justify-between rounded-2xl p-3">
                          <div>
                            <p className="text-sm font-bold text-[var(--text-primary)]">{b.displayName || b.username}</p>
                            <p className="text-[11px] text-[var(--text-secondary)]">@{b.username}</p>
                          </div>
                          <button
                            type="button"
                            onClick={async () => {
                              const res = await fetch(`${API_BASE}/api/auth/friends/unblock`, {
                                method: 'POST',
                                headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
                                body: JSON.stringify({ targetUserId: b.userId }),
                              });
                              if (res.ok) {
                                setBlockedUsers((prev) => prev.filter((id) => id !== b.userId));
                                setBlockedUserProfiles((prev) => prev.filter((x) => x.userId !== b.userId));
                                showToast('User unblocked', 'success');
                              }
                            }}
                            className="px-3 py-2 rounded-full frutiger-btn-light text-[var(--text-primary)] text-xs font-bold"
                          >
                            Unblock
                          </button>
                        </div>
                      ))
                    ))}
                </div>
              </div>
            )}

            {/* TAB 3: NOTIFICATIONS */}
            {bottomTab === 'notifications' && (
              <div className="flex-1 min-h-0 flex flex-col overflow-hidden">
                <header className="frutiger-glass-header px-4 py-3 border-b border-[var(--app-border)] flex items-center justify-between shrink-0">
                  <h1 className="text-xl font-black text-[var(--text-primary)]">Notifications</h1>
                  {notifications.length > 0 && (
                    <button
                      type="button"
                      onClick={async () => {
                        await fetch(`${API_BASE}/api/notifications/read-all`, {
                          method: 'PATCH',
                          headers: { Authorization: `Bearer ${token}` },
                        }).catch(() => {});
                        setNotifications((prev) =>
                          prev.map((n) => ({ ...n, readAt: n.readAt || new Date().toISOString() }))
                        );
                      }}
                      className="text-xs font-extrabold text-[var(--app-accent)]"
                    >
                      Mark all read
                    </button>
                  )}
                </header>

                <div className="px-4 pt-3 flex gap-2 shrink-0">
                  {(['all', 'mentions'] as const).map((tabId) => (
                    <button
                      key={tabId}
                      type="button"
                      onClick={() => setNotifFilter(tabId)}
                      className={`px-4 py-1.5 rounded-full text-xs font-extrabold border ${
                        notifFilter === tabId ? 'frutiger-gloss-pill' : 'frutiger-card text-[var(--text-secondary)]'
                      }`}
                    >
                      {tabId === 'all' ? 'All Alerts' : 'Mentions'}
                    </button>
                  ))}
                </div>

                <div className="flex-1 overflow-y-auto p-4 space-y-2.5">
                  {filteredNotifications.length === 0 ? (
                    <div className="text-center py-16 space-y-2 text-[var(--text-secondary)]">
                      <Bell className="w-10 h-10 mx-auto opacity-45" />
                      <p className="text-sm font-bold">You're all caught up!</p>
                    </div>
                  ) : (
                    filteredNotifications.map((n) => (
                      <button
                        key={n.id}
                        type="button"
                        onClick={() => {
                          void fetch(`${API_BASE}/api/notifications/${encodeURIComponent(n.id)}/read`, {
                            method: 'PATCH',
                            headers: { Authorization: `Bearer ${token}` },
                          }).catch(() => {});
                          setNotifications((prev) =>
                            prev.map((x) => (x.id === n.id ? { ...x, readAt: new Date().toISOString() } : x))
                          );
                          const targetId = n.groupName
                            ? n.roomId
                            : n.senderId || String(n.roomId || '').split('_').find((id: string) => id !== user.userId);
                          if (targetId) {
                            setActiveContext({
                              type: n.groupName ? 'space' : 'dms',
                              id: targetId,
                              name: n.groupName || n.senderName,
                            });
                          }
                        }}
                        className={`w-full text-left frutiger-card rounded-2xl p-3.5 space-y-1 ${
                          !n.readAt ? 'border-[var(--app-accent)]' : ''
                        }`}
                      >
                        <div className="flex items-center justify-between gap-2">
                          <span className="font-extrabold text-sm text-[var(--text-primary)] truncate">
                            {n.groupName ? `${n.senderName} in ${n.groupName}` : n.senderName}
                          </span>
                          {!n.readAt && <span className="w-2.5 h-2.5 rounded-full bg-[var(--app-accent)] shrink-0" />}
                        </div>
                        <p className="text-xs text-[var(--text-secondary)]">
                          {n.type === 'mention' ? 'Mentioned you' : 'Sent a message'}
                        </p>
                      </button>
                    ))
                  )}
                </div>
              </div>
            )}

            {/* TAB 4: YOU (PROFILE, THEMES, NOTES, ACTIVITY & ALL SETTINGS) */}
            {bottomTab === 'you' && (
              <div className="flex-1 min-h-0 overflow-y-auto p-4 space-y-4">
                <div className="frutiger-card rounded-3xl overflow-hidden">
                  <div
                    className="h-24 w-full"
                    style={{
                      background: user.banner
                        ? `url(${user.banner}) center/cover`
                        : `linear-gradient(${user.themeGradient?.angle ?? 135}deg, ${user.themeGradient?.color1 || '#0288d1'}, ${user.themeGradient?.color2 || '#76c442'})`,
                    }}
                  />
                  <div className="px-4 pb-4 -mt-9 flex flex-col gap-3">
                    <div className="flex items-end justify-between gap-2">
                      <button
                        type="button"
                        onClick={() => setSelectedProfile(user)}
                        className="w-18 h-18 w-[72px] h-[72px] rounded-full border-4 border-[var(--app-panel)] overflow-hidden frutiger-gloss-pill flex items-center justify-center text-xl font-black shadow-lg"
                      >
                        {user.avatar ? (
                          <img src={user.avatar} alt="" className="w-full h-full object-cover" />
                        ) : (
                          (user.displayName || user.username)?.[0]?.toUpperCase()
                        )}
                      </button>
                      <div className="flex gap-2">
                        <button
                          type="button"
                          onClick={() => setIsNoteModalOpen(true)}
                          className="px-3 py-2 rounded-full frutiger-btn-light text-[var(--text-primary)] text-xs font-extrabold"
                        >
                          {(user as any).note?.text ? 'Edit Note' : '+ Note'}
                        </button>
                        <button
                          type="button"
                          onClick={() => setSettingsModal({ open: true, tab: 'profile' })}
                          className="px-3.5 py-2 rounded-full frutiger-gloss-pill text-xs font-extrabold"
                        >
                          Edit Profile
                        </button>
                      </div>
                    </div>

                    <div>
                      <div className="flex items-center gap-2 flex-wrap">
                        <h2 className="text-lg font-black text-[var(--text-primary)]">{user.displayName || user.username}</h2>
                        {user.badges && <UserBadgesList badges={user.badges} memberNumber={user.memberNumber} />}
                      </div>
                      <p className="text-xs font-semibold text-[var(--text-secondary)]">@{user.username}</p>
                      {user.bio && <p className="text-xs text-[var(--text-primary)] mt-1.5">{user.bio}</p>}
                    </div>

                    {/* Presence Switcher */}
                    <div className="grid grid-cols-4 gap-1.5">
                      {(
                        [
                          ['active', 'Online', 'bg-emerald-500'],
                          ['inactive', 'Idle', 'bg-amber-400'],
                          ['dnd', 'DND', 'bg-rose-500'],
                          ['offline', 'Invisible', 'bg-slate-400'],
                        ] as const
                      ).map(([val, label, dotClass]) => (
                        <button
                          key={val}
                          type="button"
                          onClick={() => void updatePresence(val)}
                          className={`flex items-center justify-center gap-1.5 py-2 rounded-xl text-[11px] font-extrabold border ${
                            (user.status || 'active') === val
                              ? 'frutiger-gloss-pill'
                              : 'bg-[var(--app-panel)] border-[var(--app-border)] text-[var(--text-secondary)]'
                          }`}
                        >
                          <span className={`w-2 h-2 rounded-full ${dotClass}`} />
                          <span>{label}</span>
                        </button>
                      ))}
                    </div>

                    {/* Custom Activity Input */}
                    <div className="flex gap-2 pt-1">
                      <div className="relative flex-1 flex items-center">
                        <Activity className="w-3.5 h-3.5 text-[var(--app-accent)] absolute left-3 pointer-events-none" />
                        <input
                          type="text"
                          value={customActivityInput}
                          onChange={(e) => setCustomActivityInput(e.target.value)}
                          placeholder="Playing, listening, or custom activity..."
                          className="w-full rounded-xl matte-input pl-8 pr-3 py-2 text-sm"
                        />
                      </div>
                      <button
                        type="button"
                        onClick={() => void handleUpdateCustomActivity()}
                        className="px-3.5 py-2 rounded-xl frutiger-gloss-pill text-xs font-bold shrink-0"
                      >
                        Set
                      </button>
                    </div>
                  </div>
                </div>

                {/* 16 Frutiger & Y2K Themes Quick Carousel */}
                <div className="frutiger-card rounded-3xl p-3.5 space-y-2.5">
                  <div className="flex items-center justify-between">
                    <div className="flex items-center gap-2">
                      <Sparkles className="w-4 h-4 text-[var(--app-accent)]" />
                      <span className="text-sm font-extrabold text-[var(--text-primary)]">Theme & Painter</span>
                    </div>
                    <button
                      type="button"
                      onClick={() => setSettingsModal({ open: true, tab: 'theme-studio' })}
                      className="text-xs font-extrabold text-[var(--app-accent)]"
                    >
                      Open Studio →
                    </button>
                  </div>
                  <div data-no-swipe="true" className="flex gap-2 overflow-x-auto no-scrollbar pb-1">
                    {ALL_THEME_CHIPS.map((t) => (
                      <button
                        key={t.id}
                        type="button"
                        onClick={() => transitionToTheme(t.id)}
                        className={`shrink-0 px-3 py-1.5 rounded-full text-xs font-bold border ${
                          currentTheme === t.id
                            ? 'frutiger-gloss-pill'
                            : 'bg-[var(--app-panel)] border-[var(--app-border)] text-[var(--text-primary)]'
                        }`}
                      >
                        {t.label}
                      </button>
                    ))}
                  </div>
                </div>

                {/* Settings List */}
                <div className="frutiger-card rounded-3xl divide-y divide-[var(--app-border)] overflow-hidden">
                  {[
                    {
                      icon: <Palette className="w-4 h-4 text-[var(--app-accent)]" />,
                      label: 'Appearance & All 16 Themes',
                      sub: 'Frutiger Aero, Metro, Eco, Aqua, Theme Studio',
                      onClick: () => setSettingsModal({ open: true, tab: 'appearance' }),
                    },
                    {
                      icon: <ShieldCheck className="w-4 h-4 text-emerald-500" />,
                      label: 'Privacy & Cross-Device E2EE Sync',
                      sub: privateKey ? 'Unlocked • Transfer key & backup' : 'Sync chats from browser/device',
                      onClick: () => setSettingsModal({ open: true, tab: 'privacy' }),
                    },
                    {
                      icon: <Bell className="w-4 h-4 text-amber-500" />,
                      label: 'Notifications & Custom Sounds',
                      sub: 'Ringtones, sound effects & alerts',
                      onClick: () => setSettingsModal({ open: true, tab: 'notifications' }),
                    },
                    {
                      icon: <Music className="w-4 h-4 text-pink-500" />,
                      label: 'Set Rich Status Note & Song',
                      sub: 'Text, GIF, iTunes/Spotify track preview',
                      onClick: () => setIsNoteModalOpen(true),
                    },
                    {
                      icon: <Star className="w-4 h-4 text-amber-500" />,
                      label: 'Saved & Starred Messages',
                      sub: `${starredMessages.length} saved`,
                      onClick: () => setShowSavedPanel(true),
                    },
                    {
                      icon: <HelpCircle className="w-4 h-4 text-purple-500" />,
                      label: 'Support & My Tickets',
                      sub: 'Submit or track support tickets',
                      onClick: () => setShowSupportSheet(true),
                    },
                    {
                      icon: <Wifi className="w-4 h-4 text-emerald-500" />,
                      label: 'Wi-Fi Server & Diagnostics',
                      sub: API_BASE || 'Auto',
                      onClick: () => {
                        setServerUrlInput(API_BASE);
                        setShowServerSheet(true);
                        void probeSpaceServer(API_BASE).then(setServerProbe);
                      },
                    },
                  ].map((row) => (
                    <button
                      key={row.label}
                      type="button"
                      onClick={row.onClick}
                      className="w-full px-4 py-3.5 flex items-center justify-between gap-3 text-left active:bg-[var(--app-surface-hover)]"
                    >
                      <div className="flex items-center gap-3 min-w-0">
                        <div className="w-9 h-9 rounded-xl bg-[var(--app-panel)] border border-[var(--app-border)] flex items-center justify-center shrink-0">
                          {row.icon}
                        </div>
                        <div className="min-w-0">
                          <p className="text-sm font-extrabold text-[var(--text-primary)] truncate">{row.label}</p>
                          <p className="text-[11px] text-[var(--text-secondary)] truncate">{row.sub}</p>
                        </div>
                      </div>
                      <ChevronRight className="w-4 h-4 text-[var(--text-secondary)] shrink-0" />
                    </button>
                  ))}
                </div>

                <button
                  type="button"
                  onClick={logout}
                  className="w-full flex items-center justify-center gap-2 py-3.5 rounded-full frutiger-btn-danger text-white font-extrabold text-sm"
                >
                  <LogOut className="w-4 h-4" />
                  <span>Log Out</span>
                </button>
              </div>
            )}
          </div>

          {/* FRUTIGER GLOSSY DISCORD-MOBILE BOTTOM BAR */}
          {!viewport.keyboardOpen && (
            <nav
              aria-label="Mobile Navigation"
              className="frutiger-glass-header shrink-0 border-t border-[var(--app-border)] px-2 pt-1.5 mobile-safe-bottom-bar grid grid-cols-4"
            >
              {(
                [
                  ['home', 'Home', Home, 0],
                  ['friends', 'Friends', Users, friendRequests.length],
                  ['notifications', 'Alerts', Bell, unreadNotifCount],
                  ['you', 'You', Settings, 0],
                ] as const
              ).map(([id, label, Icon, badge]) => {
                const active = bottomTab === id;
                return (
                  <button
                    key={id}
                    type="button"
                    onClick={() => setBottomTab(id)}
                    className={`flex flex-col items-center justify-center gap-0.5 py-1.5 rounded-2xl relative ${
                      active ? 'text-[var(--app-accent)]' : 'text-[var(--text-secondary)]'
                    }`}
                  >
                    <div className={`relative px-3 py-1 rounded-full ${active ? 'frutiger-gloss-pill' : ''}`}>
                      <Icon className="w-5 h-5" />
                      {badge > 0 && (
                        <span className="absolute -top-1 -right-1 min-w-4 h-4 px-1 rounded-full bg-rose-500 text-white text-[10px] font-extrabold flex items-center justify-center">
                          {badge > 9 ? '9+' : badge}
                        </span>
                      )}
                    </div>
                    <span className="text-[11px] font-extrabold">{label}</span>
                  </button>
                );
              })}
            </nav>
          )}
        </>
      )}

      {/* ONE-TIME MESSAGE COMPOSER MODAL */}
      {oneTimeModal && (
        <div className="fixed inset-0 z-[130] bg-black/65 flex items-end justify-center" onClick={() => setOneTimeModal(null)}>
          <form
            onSubmit={handleSendOneTimeSubmit}
            onClick={(e) => e.stopPropagation()}
            className="w-full frutiger-card rounded-t-3xl p-4 space-y-3 mobile-safe-bottom-bar"
            style={{ background: 'var(--app-panel)' }}
          >
            <div className="flex items-center justify-between">
              <h3 className="text-base font-extrabold text-[var(--text-primary)]">
                Message Request to {oneTimeModal.username}
              </h3>
              <button type="button" onClick={() => setOneTimeModal(null)}>
                <X className="w-5 h-5 text-[var(--text-secondary)]" />
              </button>
            </div>
            <textarea
              rows={3}
              value={oneTimeText}
              onChange={(e) => setOneTimeText(e.target.value)}
              placeholder="Write your one-time message..."
              className="w-full rounded-2xl matte-input p-3 text-base"
            />
            <button type="submit" className="w-full flex items-center justify-center gap-2 py-3 rounded-full aqua-button frutiger-gloss-pill text-sm font-extrabold">
              <Send className="w-4 h-4" />
              <span>Send Request</span>
            </button>
          </form>
        </div>
      )}

      {/* SPACE CREATE / JOIN / DISCOVER SHEET */}
      {showSpaceSheet && (
        <div className="fixed inset-0 z-[110] bg-black/65 flex flex-col justify-end" onClick={() => setShowSpaceSheet(false)}>
          <div
            onClick={(e) => e.stopPropagation()}
            className="rounded-t-3xl border-t border-[var(--app-border)] max-h-[90dvh] flex flex-col mobile-safe-bottom-bar"
            style={{ background: 'var(--app-panel)', backdropFilter: 'var(--app-panel-backdrop)' }}
          >
            <div className="frutiger-glass-header px-4 py-3.5 border-b border-[var(--app-border)] rounded-t-3xl flex items-center justify-between">
              <h3 className="text-base font-black text-[var(--text-primary)]">Spaces Hub</h3>
              <button type="button" onClick={() => setShowSpaceSheet(false)} className="p-2 rounded-full frutiger-card">
                <X className="w-4 h-4 text-[var(--text-primary)]" />
              </button>
            </div>

            <div className="grid grid-cols-3 gap-1.5 px-4 pt-3">
              {(
                [
                  ['explore', 'Discover'],
                  ['create', 'Create'],
                  ['join', 'Join Link'],
                ] as const
              ).map(([tabId, label]) => (
                <button
                  key={tabId}
                  type="button"
                  onClick={() => {
                    setSpaceSheetTab(tabId);
                    setSpaceActionError('');
                    setPreviewSpace(null);
                  }}
                  className={`py-2 rounded-full text-xs font-extrabold border ${
                    spaceSheetTab === tabId ? 'frutiger-gloss-pill' : 'frutiger-card text-[var(--text-secondary)]'
                  }`}
                >
                  {label}
                </button>
              ))}
            </div>

            <div className="p-4 overflow-y-auto space-y-3">
              {spaceActionError && (
                <p className="rounded-xl bg-rose-500/15 border border-rose-500/35 p-2.5 text-xs font-semibold text-rose-500">
                  {spaceActionError}
                </p>
              )}

              {spaceSheetTab === 'explore' && previewSpace && (
                <div className="frutiger-card rounded-2xl p-4 space-y-3">
                  <div className="flex items-center justify-between">
                    <h4 className="font-black text-base text-[var(--text-primary)]">{previewSpace.name}</h4>
                    <button type="button" onClick={() => setPreviewSpace(null)} className="text-xs font-bold text-[var(--app-accent)]">
                      ← Back
                    </button>
                  </div>
                  {previewSpace.description && <p className="text-xs text-[var(--text-secondary)]">{previewSpace.description}</p>}
                  <div className="space-y-1">
                    <p className="text-[11px] font-extrabold uppercase text-[var(--text-secondary)]">Channels</p>
                    {(previewSpace.channels || []).map((ch: any) => (
                      <div key={ch.id} className="text-xs font-semibold text-[var(--text-primary)] px-2.5 py-1.5 rounded-lg bg-[var(--app-panel)] border border-[var(--app-border)]">
                        # {ch.name}
                      </div>
                    ))}
                  </div>
                  <button
                    type="button"
                    disabled={spaceActionBusy}
                    onClick={() => void handleJoinPublicSpace(previewSpace.id)}
                    className="w-full py-3 rounded-full frutiger-btn-success text-white font-extrabold text-sm"
                  >
                    Join {previewSpace.name}
                  </button>
                </div>
              )}

              {spaceSheetTab === 'explore' && !previewSpace && (
                <>
                  <div className="flex gap-2">
                    <input
                      type="text"
                      value={exploreQuery}
                      onChange={(e) => setExploreQuery(e.target.value)}
                      placeholder="Search public Spaces..."
                      className="flex-1 rounded-xl matte-input px-3 py-2 text-sm"
                    />
                    <button
                      type="button"
                      onClick={() => void loadPublicSpaces(exploreQuery, exploreCategory)}
                      className="px-3.5 rounded-xl frutiger-gloss-pill text-xs font-bold"
                    >
                      Search
                    </button>
                  </div>
                  <div data-no-swipe="true" className="flex gap-1.5 overflow-x-auto no-scrollbar pb-1">
                    <button
                      type="button"
                      onClick={() => setExploreCategory('')}
                      className={`shrink-0 px-3 py-1 rounded-full text-xs font-bold border ${
                        !exploreCategory ? 'frutiger-gloss-pill' : 'frutiger-card text-[var(--text-secondary)]'
                      }`}
                    >
                      All
                    </button>
                    {SPACE_CATEGORIES.map((cat) => (
                      <button
                        key={cat}
                        type="button"
                        onClick={() => setExploreCategory(cat)}
                        className={`shrink-0 px-3 py-1 rounded-full text-xs font-bold border ${
                          exploreCategory === cat ? 'frutiger-gloss-pill' : 'frutiger-card text-[var(--text-secondary)]'
                        }`}
                      >
                        {cat}
                      </button>
                    ))}
                  </div>
                  <div className="space-y-2">
                    {publicSpaces.map((sp) => (
                      <div key={sp.id} className="frutiger-card rounded-2xl p-3 flex items-center justify-between gap-2">
                        <div className="min-w-0 flex-1">
                          <p className="font-extrabold text-sm text-[var(--text-primary)] truncate">{sp.name}</p>
                          <p className="text-[11px] text-[var(--text-secondary)] truncate">{sp.description || sp.category}</p>
                          <p className="text-[11px] text-[var(--text-secondary)] opacity-75 mt-0.5">{sp.memberCount} members</p>
                        </div>
                        <div className="flex items-center gap-1.5 shrink-0">
                          <button
                            type="button"
                            onClick={() => void handlePreviewPublicSpace(sp.id)}
                            className="px-3 py-2 rounded-full frutiger-btn-light text-[var(--text-primary)] text-xs font-bold"
                          >
                            Preview
                          </button>
                          <button
                            type="button"
                            disabled={spaceActionBusy}
                            onClick={() => void handleJoinPublicSpace(sp.id)}
                            className="px-3.5 py-2 rounded-full frutiger-btn-success text-white text-xs font-bold"
                          >
                            Join
                          </button>
                        </div>
                      </div>
                    ))}
                  </div>
                </>
              )}

              {spaceSheetTab === 'create' && (
                <form onSubmit={handleCreateSpace} className="space-y-3">
                  <input
                    type="text"
                    value={newSpaceName}
                    onChange={(e) => setNewSpaceName(e.target.value)}
                    placeholder="Space Name"
                    className="w-full rounded-2xl matte-input px-3.5 py-3 text-base"
                  />
                  <textarea
                    rows={2}
                    value={newSpaceDesc}
                    onChange={(e) => setNewSpaceDesc(e.target.value)}
                    placeholder="Description (optional)"
                    className="w-full rounded-2xl matte-input px-3.5 py-3 text-base"
                  />
                  <select
                    value={newSpaceCategory}
                    onChange={(e) => setNewSpaceCategory(e.target.value)}
                    className="w-full rounded-2xl matte-input px-3.5 py-3 text-base"
                  >
                    {SPACE_CATEGORIES.map((c) => (
                      <option key={c} value={c}>
                        {c}
                      </option>
                    ))}
                  </select>
                  <label className="flex items-center gap-2 text-xs font-bold text-[var(--text-primary)]">
                    <input
                      type="checkbox"
                      checked={newSpaceIsPublic}
                      onChange={(e) => setNewSpaceIsPublic(e.target.checked)}
                      className="w-4 h-4"
                    />
                    <span>List in Public Space Discovery</span>
                  </label>
                  <label className="block rounded-2xl border border-dashed border-[var(--app-border)] p-3 text-center text-xs font-bold text-[var(--text-primary)]">
                    {newSpaceIcon ? newSpaceIcon.name : 'Choose Space Icon (optional)'}
                    <input
                      type="file"
                      accept="image/*"
                      className="hidden"
                      onChange={(e) => setNewSpaceIcon(e.target.files?.[0] || null)}
                    />
                  </label>
                  <button
                    type="submit"
                    disabled={spaceActionBusy}
                    className="w-full py-3.5 rounded-full aqua-button frutiger-gloss-pill text-sm font-extrabold"
                  >
                    {spaceActionBusy ? 'Creating...' : 'Create Space'}
                  </button>
                </form>
              )}

              {spaceSheetTab === 'join' && (
                <form onSubmit={handleJoinByInvite} className="space-y-3">
                  <input
                    type="text"
                    value={inviteCodeInput}
                    onChange={(e) => setInviteCodeInput(e.target.value)}
                    placeholder="Paste invite link or code"
                    className="w-full rounded-2xl matte-input px-3.5 py-3 text-base"
                  />
                  <button
                    type="submit"
                    disabled={spaceActionBusy}
                    className="w-full py-3.5 rounded-full aqua-button frutiger-gloss-pill text-sm font-extrabold"
                  >
                    {spaceActionBusy ? 'Joining...' : 'Join Space'}
                  </button>
                </form>
              )}
            </div>
          </div>
        </div>
      )}

      {/* SPACE FOLDER CREATE / EDIT / DELETE SHEET */}
      {showFolderEditor && (
        <div className="fixed inset-0 z-[110] bg-black/65 flex flex-col justify-end" onClick={() => setShowFolderEditor(false)}>
          <div
            onClick={(e) => e.stopPropagation()}
            className="rounded-t-3xl border-t border-[var(--app-border)] p-4 space-y-3 mobile-safe-bottom-bar"
            style={{ background: 'var(--app-panel)', backdropFilter: 'var(--app-panel-backdrop)' }}
          >
            <div className="flex items-center justify-between">
              <h3 className="text-base font-extrabold text-[var(--text-primary)]">
                {editingFolderId ? 'Edit Space Folder' : 'New Space Folder'}
              </h3>
              <button type="button" onClick={() => setShowFolderEditor(false)}>
                <X className="w-5 h-5 text-[var(--text-secondary)]" />
              </button>
            </div>
            <input
              type="text"
              value={folderName}
              onChange={(e) => setFolderName(e.target.value)}
              placeholder="Folder name"
              className="w-full rounded-2xl matte-input px-3.5 py-2.5 text-base"
            />
            <div className="flex gap-2">
              {FOLDER_COLORS.map((c) => (
                <button
                  key={c}
                  type="button"
                  onClick={() => setFolderColor(c)}
                  className={`w-7 h-7 rounded-full border-2 ${folderColor === c ? 'border-[var(--text-primary)] scale-110' : 'border-transparent'}`}
                  style={{ background: c }}
                />
              ))}
            </div>
            <div className="max-h-40 overflow-y-auto space-y-1.5">
              {communitySpaces.map((sp) => {
                const sid = String(sp._id);
                const checked = folderSpaceIds.includes(sid);
                return (
                  <label key={sid} className="flex items-center gap-2.5 p-2 rounded-xl frutiger-card text-sm text-[var(--text-primary)]">
                    <input
                      type="checkbox"
                      checked={checked}
                      onChange={() =>
                        setFolderSpaceIds((prev) =>
                          prev.includes(sid) ? prev.filter((x) => x !== sid) : [...prev, sid]
                        )
                      }
                    />
                    <span className="truncate font-semibold">{sp.name}</span>
                  </label>
                );
              })}
            </div>
            <div className="flex gap-2">
              {editingFolderId && (
                <button
                  type="button"
                  onClick={() => {
                    setSpaceFolders((prev) => prev.filter((f) => f.id !== editingFolderId));
                    setShowFolderEditor(false);
                  }}
                  className="px-4 py-3 rounded-full frutiger-btn-danger text-white font-bold text-sm flex items-center gap-1"
                >
                  <Trash2 className="w-4 h-4" />
                  <span>Delete</span>
                </button>
              )}
              <button
                type="button"
                onClick={() => {
                  if (!folderName.trim()) return;
                  if (editingFolderId) {
                    setSpaceFolders((prev) =>
                      prev.map((f) =>
                        f.id === editingFolderId
                          ? { ...f, name: folderName.trim(), color: folderColor, spaceIds: folderSpaceIds }
                          : f
                      )
                    );
                  } else {
                    setSpaceFolders((prev) => [
                      ...prev,
                      { id: `folder_${Date.now()}`, name: folderName.trim(), color: folderColor, spaceIds: folderSpaceIds },
                    ]);
                  }
                  setShowFolderEditor(false);
                }}
                className="flex-1 py-3 rounded-full aqua-button frutiger-gloss-pill font-extrabold text-sm"
              >
                {editingFolderId ? 'Save Folder' : 'Create Folder'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* WI-FI SERVER DIAGNOSTICS SHEET */}
      {showServerSheet && (
        <div className="fixed inset-0 z-[120] bg-black/65 flex flex-col justify-end" onClick={() => setShowServerSheet(false)}>
          <div
            onClick={(e) => e.stopPropagation()}
            className="rounded-t-3xl border-t border-[var(--app-border)] p-4 space-y-3 mobile-safe-bottom-bar"
            style={{ background: 'var(--app-panel)', backdropFilter: 'var(--app-panel-backdrop)' }}
          >
            <div className="flex items-center justify-between">
              <h3 className="text-base font-extrabold text-[var(--text-primary)]">Wi-Fi Server Connection</h3>
              <button type="button" onClick={() => setShowServerSheet(false)}>
                <X className="w-5 h-5 text-[var(--text-secondary)]" />
              </button>
            </div>
            {serverProbe && (
              <div
                className={`rounded-2xl p-3 text-xs font-bold border ${
                  serverProbe.ok
                    ? 'bg-emerald-500/15 border-emerald-500/35 text-emerald-500'
                    : 'bg-rose-500/15 border-rose-500/35 text-rose-500'
                }`}
              >
                {serverProbe.ok
                  ? `Connected to ${serverProbe.url} (${serverProbe.latencyMs}ms)`
                  : `Cannot reach ${serverProbe.url}: ${serverProbe.error}`}
              </div>
            )}
            <div className="flex gap-2">
              <input
                type="url"
                value={serverUrlInput}
                onChange={(e) => setServerUrlInput(e.target.value)}
                className="flex-1 rounded-2xl matte-input px-3 py-2.5 text-sm"
              />
              <button
                type="button"
                onClick={() => setApiBaseUrl(serverUrlInput, true)}
                className="px-4 rounded-2xl frutiger-gloss-pill text-xs font-bold"
              >
                Save
              </button>
            </div>
            <button
              type="button"
              disabled={scanningLan}
              onClick={async () => {
                setScanningLan(true);
                const found = await discoverSpaceServersOnWifi([serverUrlInput]);
                setScanningLan(false);
                if (found.length > 0) {
                  setServerProbe(found[0]);
                  setServerUrlInput(found[0].url);
                  if (found[0].url !== API_BASE) setApiBaseUrl(found[0].url, true);
                } else {
                  showToast('No Space backend found on Wi-Fi port 3000', 'error');
                }
              }}
              className="w-full flex items-center justify-center gap-2 py-3 rounded-full frutiger-btn-success text-white text-xs font-bold"
            >
              <RefreshCw className={`w-4 h-4 ${scanningLan ? 'animate-spin' : ''}`} />
              <span>Auto-Find Laptop on Wi-Fi</span>
            </button>
          </div>
        </div>
      )}

      {/* RICH NOTE MODAL */}
      <NoteModal
        isOpen={isNoteModalOpen}
        onClose={() => setIsNoteModalOpen(false)}
        onSave={handleSaveRichNote}
        existingNote={
          (user as any).note
            ? { text: (user as any).note.text || '', gif: (user as any).note.gif, duration: '1day' }
            : undefined
        }
      />

      {/* MODALS & SHARED FEATURES */}
      {settingsModal.open && (
        <Suspense fallback={null}>
          <SettingsModal
            isOpen={settingsModal.open}
            initialTab={settingsModal.tab}
            onClose={() => setSettingsModal({ open: false })}
            user={user}
            token={token || undefined}
            onProfileUpdate={(updated) => setUser(updated)}
          />
        </Suspense>
      )}

      {selectedProfile && (
        <Suspense fallback={null}>
          <UserProfileModal
            selectedProfile={selectedProfile}
            onClose={() => setSelectedProfile(null)}
            isFriend={friends.some((f) => f.userId === selectedProfile.userId)}
            onMessageUser={(id) => {
              setSelectedProfile(null);
              setActiveContext({ type: 'dms', id, name: selectedProfile.displayName || selectedProfile.username });
            }}
            onSendOneTimeMessage={(userId, username) => {
              setSelectedProfile(null);
              setOneTimeModal({ userId, username });
              setOneTimeText('');
            }}
            onAddFriend={async (userId) => {
              await fetch(`${API_BASE}/api/auth/friends/request`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
                body: JSON.stringify({ userId }),
              });
              showToast('Friend request sent', 'success');
            }}
            onRemoveFriend={async (userId) => {
              await fetch(`${API_BASE}/api/auth/friends/remove`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
                body: JSON.stringify({ friendUserId: userId }),
              });
              void loadFriends();
              setSelectedProfile(null);
            }}
            onBlock={async (userId) => {
              await fetch(`${API_BASE}/api/auth/friends/block`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
                body: JSON.stringify({ targetUserId: userId }),
              });
              setBlockedUsers((prev) => (prev.includes(userId) ? prev : [...prev, userId]));
              setSelectedProfile(null);
            }}
            onReport={(userId) => {
              setSelectedProfile(null);
              setReportedUserId(userId);
            }}
            onOpenSavedMessages={() => setShowSavedPanel(true)}
            onNicknameSaved={() => void loadBootstrap()}
          />
        </Suspense>
      )}

      {isGroupModalOpen && (
        <Suspense fallback={null}>
          <GroupChatCreationModal
            isOpen={isGroupModalOpen}
            friends={friends}
            onClose={() => setIsGroupModalOpen(false)}
            onCreate={(name, memberIds) => void handleCreateGroup(name, memberIds)}
          />
        </Suspense>
      )}

      {showSavedPanel && (
        <Suspense fallback={null}>
          <PinnedPanel
            open={showSavedPanel}
            onClose={() => setShowSavedPanel(false)}
            title="Saved & Starred Messages"
            mode="star"
            items={starredMessages.map((item) => ({
              id: item.messageId,
              messageId: item.messageId,
              preview: item.preview || 'Saved message',
              senderName: item.senderName,
              timestamp: item.createdAt,
              roomLabel: item.roomId,
              canRemove: true,
            }))}
            onJump={(item) => {
              setShowSavedPanel(false);
              if (item.roomLabel) {
                if (item.roomLabel.startsWith('space:')) {
                  const [, sId, cId] = item.roomLabel.split(':');
                  if (sId) setActiveContext({ type: 'server', id: sId, channelId: cId });
                } else if (item.roomLabel.includes('_')) {
                  const peer = item.roomLabel.split('_').find((p) => p !== user.userId);
                  if (peer) setActiveContext({ type: 'dms', id: peer });
                } else {
                  setActiveContext({ type: 'space', id: item.roomLabel });
                }
              }
            }}
            onRemove={async (item) => {
              await removeSavedMessage(item.messageId, 'star');
              setStarredMessages(await getSavedMessages('star'));
            }}
          />
        </Suspense>
      )}

      {showSupportSheet && <MobileSupportSheet onClose={() => setShowSupportSheet(false)} />}

      <DetailedReportModal
        reportedUserId={reportedUserId}
        currentUserId={user.userId}
        chatTranscript={[]}
        onClose={() => setReportedUserId(null)}
      />
    </div>
  );
}
