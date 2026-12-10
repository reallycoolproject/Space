import { Suspense, lazy, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { io, type Socket } from 'socket.io-client';
import {
  Bell,
  Folder,
  FolderPlus,
  HelpCircle,
  Home,
  LogOut,
  MessageCircle,
  MessageSquarePlus,
  Palette,
  Phone,
  Plus,
  RefreshCw,
  Search,
  Settings,
  ShieldCheck,
  Star,
  UserPlus,
  Users,
  Video,
  Wifi,
  X,
  ChevronRight,
} from 'lucide-react';
import { useAuth } from '../contexts/AuthContext';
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
import { useCall } from '../calls/CallContext';
import type { SettingsTab } from '../components/SettingsModal';
import { MobileSupportSheet } from './MobileSupportSheet';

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

const FOLDER_COLORS = ['#5865f2', '#eb459e', '#23a55a', '#f0b232', '#ed4245', '#00b0f4', '#9b59b6', '#e67e22'];
const SPACE_CATEGORIES = ['Gaming', 'Music', 'Education', 'Science', 'Entertainment', 'Technology', 'Art & Design', 'Other'];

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
  const { user, setUser, privateKey, isAuthenticated, token, logout } = useAuth();
  const { startCall } = useCall();

  const [bottomTab, setBottomTab] = useState<BottomTab>('home');
  const [friendsSubTab, setFriendsSubTab] = useState<FriendsSubTab>('online');
  const [activeContext, setActiveContext] = useState<ActiveContext>({ type: 'dms' });
  const [socket, setSocket] = useState<Socket | null>(null);

  const [onlineUsers, setOnlineUsers] = useState<User[]>([]);
  const [friends, setFriends] = useState<User[]>([]);
  const [conversations, setConversations] = useState<any[]>([]);
  const [groupChats, setGroupChats] = useState<any[]>([]);
  const [communitySpaces, setCommunitySpaces] = useState<any[]>([]);
  const [nicknames, setNicknames] = useState<Record<string, string>>({});
  const [friendRequests, setFriendRequests] = useState<any[]>([]);
  const [_messageRequests, setMessageRequests] = useState<any[]>([]);
  const [_blockedUsers, setBlockedUsers] = useState<string[]>([]);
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
  const [exploreQuery, setExploreQuery] = useState('');
  const [exploreCategory, setExploreCategory] = useState('');

  // Space Folders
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
    window.setTimeout(() => setToast(null), 3000);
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
    }
  }, [decryptConversationList, loadCommunitySpaces, loadConversations, loadFriends, loadGroupChats, token]);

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
  }, [isAuthenticated, user?.userId, token, loadBootstrap, loadConversations, loadFriends, loadGroupChats, setUser, showToast]);

  // Persist folders
  useEffect(() => {
    try {
      localStorage.setItem(foldersKey, JSON.stringify(spaceFolders));
    } catch {}
  }, [foldersKey, spaceFolders]);

  // Search friends API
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
      setShowSpaceSheet(false);
    } catch (err) {
      setSpaceActionError(err instanceof Error ? err.message : 'Could not join Space.');
    } finally {
      setSpaceActionBusy(false);
    }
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

  const unreadNotifCount = useMemo(
    () => notifications.filter((n) => !n.readAt).length,
    [notifications]
  );

  const isInsideChatOrSpace =
    (activeContext.type === 'dms' && Boolean(activeContext.id)) ||
    (activeContext.type === 'space' && Boolean(activeContext.id)) ||
    (activeContext.type === 'server' && Boolean(activeContext.id));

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

  const openFriendCall = (friend: User, media: 'audio' | 'video') => {
    if (!user?.userId) return;
    const roomId = [user.userId, friend.userId].sort().join('_');
    startCall(roomId, media, [friend.userId]);
  };

  if (!user) return null;

  return (
    <div
      className="h-[100dvh] w-full flex flex-col overflow-hidden mobile-safe-top"
      style={{ background: 'var(--app-bg, #0e1531)', color: 'var(--text-primary, #f8fafc)' }}
    >
      {/* Toast Banner */}
      {toast && (
        <div
          className={`fixed top-12 left-4 right-4 z-[200] rounded-2xl px-4 py-3 text-xs font-bold shadow-xl border backdrop-blur-md ${
            toast.type === 'error'
              ? 'bg-rose-600/90 border-rose-300/40 text-white'
              : toast.type === 'success'
                ? 'bg-emerald-600/90 border-emerald-300/40 text-white'
                : 'bg-slate-900/95 border-white/20 text-white'
          }`}
        >
          {toast.message}
        </div>
      )}

      {/* FULL-SCREEN ACTIVE CHAT OR SPACE */}
      {isInsideChatOrSpace ? (
        <div className="flex-1 min-h-0 flex flex-col overflow-hidden">
          {activeContext.type === 'server' && activeContext.id ? (
            <Suspense
              fallback={<div className="flex-1 flex items-center justify-center text-sm opacity-60">Opening Space...</div>}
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
          {/* DISCORD MOBILE 4-TAB SHELL CONTENT */}
          <div className="flex-1 min-h-0 flex flex-col overflow-hidden">
            {/* TAB 1: HOME (SPACE RAIL + DMs/GROUPS/NOTES) */}
            {bottomTab === 'home' && (
              <div className="flex-1 min-h-0 flex overflow-hidden">
                {/* Left Vertical Space Rail */}
                <aside className="w-[68px] shrink-0 border-r border-[var(--app-border)] bg-black/25 flex flex-col items-center py-3 gap-2.5 overflow-y-auto no-scrollbar">
                  <button
                    type="button"
                    onClick={() => setActiveContext({ type: 'dms' })}
                    className="w-12 h-12 rounded-2xl bg-[var(--app-accent,#2962ff)] text-white flex items-center justify-center shadow-md active:scale-95"
                    aria-label="Direct Messages"
                  >
                    <MessageCircle className="w-5 h-5" />
                  </button>

                  <div className="w-8 h-[1px] bg-white/15" />

                  {/* Space Folders */}
                  {spaceFolders.map((folder) => {
                    const isOpen = Boolean(expandedFolders[folder.id]);
                    const folderSpaces = communitySpaces.filter((s) => folder.spaceIds.includes(String(s._id)));
                    return (
                      <div key={folder.id} className="flex flex-col items-center gap-1.5">
                        <button
                          type="button"
                          onClick={() =>
                            setExpandedFolders((prev) => ({ ...prev, [folder.id]: !isOpen }))
                          }
                          className="w-12 h-12 rounded-2xl border border-white/15 flex items-center justify-center shadow-sm active:scale-95"
                          style={{ background: `${folder.color}33`, color: folder.color }}
                          title={folder.name}
                        >
                          <Folder className="w-5 h-5" />
                        </button>
                        {isOpen &&
                          folderSpaces.map((sp) => (
                            <button
                              key={sp._id}
                              type="button"
                              onClick={() =>
                                setActiveContext({ type: 'server', id: String(sp._id), name: sp.name })
                              }
                              className="w-11 h-11 rounded-2xl overflow-hidden bg-white/10 border border-white/15 flex items-center justify-center text-sm font-bold active:scale-95"
                            >
                              {sp.icon ? (
                                <img src={sp.icon} alt="" className="w-full h-full object-cover" />
                              ) : (
                                (sp.name?.[0] || 'S').toUpperCase()
                              )}
                            </button>
                          ))}
                      </div>
                    );
                  })}

                  {/* Unfoldered Spaces */}
                  {unfolderedSpaces.map((sp) => (
                    <button
                      key={sp._id}
                      type="button"
                      onClick={() =>
                        setActiveContext({ type: 'server', id: String(sp._id), name: sp.name })
                      }
                      className="w-12 h-12 rounded-2xl overflow-hidden bg-white/10 border border-white/15 flex items-center justify-center text-sm font-bold shrink-0 active:scale-95"
                      title={sp.name}
                    >
                      {sp.icon ? (
                        <img src={sp.icon} alt="" className="w-full h-full object-cover" />
                      ) : (
                        (sp.name?.[0] || 'S').toUpperCase()
                      )}
                    </button>
                  ))}

                  <button
                    type="button"
                    onClick={() => {
                      setSpaceSheetTab('explore');
                      setShowSpaceSheet(true);
                    }}
                    className="w-12 h-12 rounded-2xl bg-emerald-500/20 border border-emerald-400/30 text-emerald-300 flex items-center justify-center shrink-0 active:scale-95"
                    aria-label="Add or Discover Space"
                  >
                    <Plus className="w-5 h-5" />
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      setFolderName('');
                      setFolderSpaceIds([]);
                      setShowFolderEditor(true);
                    }}
                    className="w-11 h-11 rounded-2xl bg-white/5 border border-white/10 text-white/60 flex items-center justify-center shrink-0 active:scale-95"
                    aria-label="New Space Folder"
                  >
                    <FolderPlus className="w-4 h-4" />
                  </button>
                </aside>

                {/* Right Column: Messages, Online Notes & Conversations */}
                <div className="flex-1 min-w-0 flex flex-col overflow-hidden">
                  <header className="px-4 pt-3 pb-2.5 flex items-center justify-between border-b border-[var(--app-border)]">
                    <h1 className="text-xl font-extrabold tracking-tight">Messages</h1>
                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() => setIsGroupModalOpen(true)}
                        className="p-2.5 rounded-full bg-white/10 active:scale-95"
                        aria-label="New Group Chat"
                      >
                        <MessageSquarePlus className="w-4 h-4" />
                      </button>
                      <button
                        type="button"
                        onClick={() => setShowSavedPanel(true)}
                        className="p-2.5 rounded-full bg-white/10 active:scale-95"
                        aria-label="Saved Messages"
                      >
                        <Star className="w-4 h-4 text-amber-300" />
                      </button>
                    </div>
                  </header>

                  {/* Search Input */}
                  <div className="px-4 py-2">
                    <div className="flex items-center gap-2 rounded-2xl bg-white/10 border border-white/10 px-3 py-2">
                      <Search className="w-4 h-4 text-white/50 shrink-0" />
                      <input
                        type="text"
                        value={dmSearch}
                        onChange={(e) => setDmSearch(e.target.value)}
                        placeholder="Search messages & groups..."
                        className="w-full bg-transparent text-sm outline-none placeholder:text-white/45"
                      />
                    </div>
                  </div>

                  {/* Story Strip: Your Note + Online Friends */}
                  <div className="px-4 py-2 flex items-center gap-3 overflow-x-auto no-scrollbar border-b border-white/5 shrink-0">
                    <button
                      type="button"
                      onClick={() => setSelectedProfile(user)}
                      className="flex flex-col items-center gap-1 shrink-0 w-16"
                    >
                      <div className="relative w-13 h-13">
                        <div className="w-12 h-12 rounded-full overflow-hidden bg-[var(--app-accent,#2962ff)] flex items-center justify-center font-bold text-white border-2 border-dashed border-white/40">
                          {user.avatar ? (
                            <img src={user.avatar} alt="" className="w-full h-full object-cover" />
                          ) : (
                            (user.displayName || user.username)?.[0]?.toUpperCase()
                          )}
                        </div>
                        <span className="absolute -bottom-0.5 -right-0.5 w-4 h-4 rounded-full bg-emerald-500 text-white text-[10px] font-bold flex items-center justify-center border border-black">
                          +
                        </span>
                      </div>
                      <span className="text-[11px] font-medium truncate w-full text-center text-white/75">
                        Your Note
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
                          <div className="w-12 h-12 rounded-full overflow-hidden bg-white/15 flex items-center justify-center font-bold border border-white/20">
                            {friend.avatar ? (
                              <img src={friend.avatar} alt="" className="w-full h-full object-cover" />
                            ) : (
                              (friend.displayName || friend.username)?.[0]?.toUpperCase()
                            )}
                          </div>
                          <span className="absolute bottom-0 right-0 w-3.5 h-3.5 rounded-full bg-emerald-400 border-2 border-[#0e1531]" />
                        </div>
                        <span className="text-[11px] font-medium truncate w-full text-center text-white/85">
                          {nicknames[friend.userId] || friend.displayName || friend.username}
                        </span>
                      </button>
                    ))}
                  </div>

                  {/* Conversation & Group Rows */}
                  <div className="flex-1 overflow-y-auto divide-y divide-white/5">
                    {combinedHomeFeed.length === 0 ? (
                      <div className="flex flex-col items-center justify-center text-center px-6 py-14 space-y-3">
                        <MessageCircle className="w-10 h-10 text-white/30" />
                        <p className="text-sm font-semibold text-white/70">No conversations yet</p>
                        <button
                          type="button"
                          onClick={() => setBottomTab('friends')}
                          className="px-4 py-2.5 rounded-2xl bg-[var(--app-accent,#2962ff)] text-white text-xs font-bold"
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
                          className="w-full px-4 py-3 flex items-center gap-3 text-left active:bg-white/10"
                        >
                          <div className="relative shrink-0">
                            <div className="w-12 h-12 rounded-full overflow-hidden bg-white/15 flex items-center justify-center font-bold text-base">
                              {item.avatar ? (
                                <img src={item.avatar} alt="" className="w-full h-full object-cover" />
                              ) : (
                                (item.name?.[0] || '?').toUpperCase()
                              )}
                            </div>
                            {item.kind === 'dm' && item.online && (
                              <span className="absolute bottom-0 right-0 w-3.5 h-3.5 rounded-full bg-emerald-400 border-2 border-[#0e1531]" />
                            )}
                          </div>
                          <div className="flex-1 min-w-0">
                            <div className="flex items-center justify-between gap-2">
                              <span className="font-bold text-sm truncate">{item.name}</span>
                              <span className="text-[11px] text-white/45 shrink-0">
                                {formatConversationTime(item.time)}
                              </span>
                            </div>
                            <p className="text-xs text-white/60 truncate mt-0.5">{item.preview}</p>
                          </div>
                          {item.unread > 0 && (
                            <span className="min-w-5 h-5 px-1.5 rounded-full bg-[var(--app-accent,#2962ff)] text-white text-[11px] font-bold flex items-center justify-center">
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
                <header className="px-4 pt-3 pb-2.5 border-b border-[var(--app-border)] flex items-center justify-between">
                  <h1 className="text-xl font-extrabold">Friends</h1>
                  <span className="text-xs font-semibold text-white/60">
                    {onlineFriends.length} online • {friends.length} total
                  </span>
                </header>

                {/* Add Friend Search */}
                <div className="px-4 pt-3 pb-2 space-y-2">
                  <div className="flex items-center gap-2 rounded-2xl bg-white/10 border border-white/15 px-3 py-2">
                    <UserPlus className="w-4 h-4 text-sky-400 shrink-0" />
                    <input
                      type="text"
                      value={friendSearchQuery}
                      onChange={(e) => setFriendSearchQuery(e.target.value)}
                      placeholder="Find users by username to add friend..."
                      className="w-full bg-transparent text-sm outline-none placeholder:text-white/45"
                    />
                    {friendSearchQuery && (
                      <button type="button" onClick={() => setFriendSearchQuery('')}>
                        <X className="w-4 h-4 text-white/60" />
                      </button>
                    )}
                  </div>

                  {friendSearchQuery.trim().length >= 2 && (
                    <div className="rounded-2xl border border-white/15 bg-black/40 p-2 space-y-1 max-h-56 overflow-y-auto">
                      {isSearchingFriends ? (
                        <p className="text-xs text-white/60 p-2">Searching...</p>
                      ) : friendSearchResults.length === 0 ? (
                        <p className="text-xs text-white/60 p-2">No users found.</p>
                      ) : (
                        friendSearchResults.map((u) => (
                          <div key={u.userId} className="flex items-center justify-between p-2 rounded-xl bg-white/5">
                            <div className="flex items-center gap-2.5 min-w-0">
                              <div className="w-9 h-9 rounded-full overflow-hidden bg-white/15 flex items-center justify-center font-bold shrink-0">
                                {u.avatar ? <img src={u.avatar} alt="" className="w-full h-full object-cover" /> : u.username[0]?.toUpperCase()}
                              </div>
                              <div className="min-w-0">
                                <p className="text-sm font-bold truncate">{u.displayName || u.username}</p>
                                <p className="text-[11px] text-white/55 truncate">@{u.username}</p>
                              </div>
                            </div>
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
                              className="px-3 py-1.5 rounded-xl bg-[var(--app-accent,#2962ff)] text-white text-xs font-bold"
                            >
                              Add
                            </button>
                          </div>
                        ))
                      )}
                    </div>
                  )}

                  {/* Sub-tab Pills */}
                  <div className="flex gap-2 overflow-x-auto no-scrollbar py-1">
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
                        className={`shrink-0 px-3.5 py-1.5 rounded-full text-xs font-bold border ${
                          friendsSubTab === id
                            ? 'bg-[var(--app-accent,#2962ff)] text-white border-transparent'
                            : 'bg-white/5 text-white/70 border-white/10'
                        }`}
                      >
                        {label}
                      </button>
                    ))}
                  </div>
                </div>

                {/* Sub-tab Body */}
                <div className="flex-1 overflow-y-auto px-4 pb-4 space-y-2">
                  {(friendsSubTab === 'online' || friendsSubTab === 'all') &&
                    (friendsSubTab === 'online' ? onlineFriends : friends).map((friend) => (
                      <div
                        key={friend.userId}
                        className="flex items-center justify-between gap-2 rounded-2xl border border-white/10 bg-white/5 p-3"
                      >
                        <button
                          type="button"
                          onClick={() => setSelectedProfile(friend)}
                          className="flex items-center gap-3 min-w-0 flex-1 text-left"
                        >
                          <div className="relative shrink-0">
                            <div className="w-11 h-11 rounded-full overflow-hidden bg-white/15 flex items-center justify-center font-bold">
                              {friend.avatar ? (
                                <img src={friend.avatar} alt="" className="w-full h-full object-cover" />
                              ) : (
                                (friend.displayName || friend.username)?.[0]?.toUpperCase()
                              )}
                            </div>
                            {onlineUserIds.has(friend.userId) && (
                              <span className="absolute bottom-0 right-0 w-3 h-3 rounded-full bg-emerald-400 border-2 border-[#0e1531]" />
                            )}
                          </div>
                          <div className="min-w-0">
                            <p className="font-bold text-sm truncate">
                              {nicknames[friend.userId] || friend.displayName || friend.username}
                            </p>
                            <p className="text-[11px] text-white/55 truncate">@{friend.username}</p>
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
                            className="p-2.5 rounded-xl bg-white/10"
                            aria-label="Message"
                          >
                            <MessageCircle className="w-4 h-4" />
                          </button>
                          <button
                            type="button"
                            onClick={() => openFriendCall(friend, 'audio')}
                            className="p-2.5 rounded-xl bg-emerald-500/20 text-emerald-300"
                            aria-label="Voice Call"
                          >
                            <Phone className="w-4 h-4" />
                          </button>
                          <button
                            type="button"
                            onClick={() => openFriendCall(friend, 'video')}
                            className="p-2.5 rounded-xl bg-sky-500/20 text-sky-300"
                            aria-label="Video Call"
                          >
                            <Video className="w-4 h-4" />
                          </button>
                        </div>
                      </div>
                    ))}

                  {friendsSubTab === 'pending' &&
                    (friendRequests.length === 0 ? (
                      <p className="text-center text-sm text-white/55 py-10">No pending friend requests.</p>
                    ) : (
                      friendRequests.map((req) => (
                        <div
                          key={req.userId}
                          className="flex items-center justify-between rounded-2xl border border-white/10 bg-white/5 p-3"
                        >
                          <div className="flex items-center gap-3 min-w-0">
                            <div className="w-10 h-10 rounded-full bg-white/15 flex items-center justify-center font-bold">
                              {(req.displayName || req.username)?.[0]?.toUpperCase()}
                            </div>
                            <div className="min-w-0">
                              <p className="text-sm font-bold truncate">{req.displayName || req.username}</p>
                              <p className="text-[11px] text-white/55">@{req.username}</p>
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
                              className="px-3 py-2 rounded-xl bg-emerald-500 text-white text-xs font-bold"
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
                              className="px-3 py-2 rounded-xl bg-white/10 text-white/80 text-xs font-bold"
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
                      onOpenSetNote={() => setSelectedProfile(user)}
                    />
                  )}

                  {friendsSubTab === 'blocked' &&
                    (blockedUserProfiles.length === 0 ? (
                      <p className="text-center text-sm text-white/55 py-10">No blocked users.</p>
                    ) : (
                      blockedUserProfiles.map((b) => (
                        <div
                          key={b.userId}
                          className="flex items-center justify-between rounded-2xl border border-white/10 bg-white/5 p-3"
                        >
                          <div>
                            <p className="text-sm font-bold">{b.displayName || b.username}</p>
                            <p className="text-[11px] text-white/55">@{b.username}</p>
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
                            className="px-3 py-2 rounded-xl bg-white/10 text-xs font-bold"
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
                <header className="px-4 pt-3 pb-2.5 border-b border-[var(--app-border)] flex items-center justify-between">
                  <h1 className="text-xl font-extrabold">Notifications</h1>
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
                      className="text-xs font-bold text-sky-400"
                    >
                      Mark all read
                    </button>
                  )}
                </header>

                <div className="flex-1 overflow-y-auto p-4 space-y-2.5">
                  {notifications.length === 0 ? (
                    <div className="text-center py-16 space-y-2 text-white/55">
                      <Bell className="w-10 h-10 mx-auto opacity-40" />
                      <p className="text-sm font-semibold">You're all caught up!</p>
                    </div>
                  ) : (
                    notifications.map((n) => (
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
                        className={`w-full text-left rounded-2xl border p-3.5 space-y-1 ${
                          n.readAt ? 'bg-white/5 border-white/10' : 'bg-sky-500/15 border-sky-400/35'
                        }`}
                      >
                        <div className="flex items-center justify-between gap-2">
                          <span className="font-bold text-sm truncate">
                            {n.groupName ? `${n.senderName} in ${n.groupName}` : n.senderName}
                          </span>
                          {!n.readAt && <span className="w-2.5 h-2.5 rounded-full bg-sky-400 shrink-0" />}
                        </div>
                        <p className="text-xs text-white/70">
                          {n.type === 'mention' ? 'Mentioned you' : 'Sent a message'}
                        </p>
                      </button>
                    ))
                  )}
                </div>
              </div>
            )}

            {/* TAB 4: YOU (PROFILE & SETTINGS HUB) */}
            {bottomTab === 'you' && (
              <div className="flex-1 min-h-0 overflow-y-auto p-4 space-y-4">
                {/* Profile Hero Card */}
                <div className="rounded-3xl border border-white/15 overflow-hidden bg-white/5">
                  <div
                    className="h-20 w-full"
                    style={{
                      background: user.banner
                        ? `url(${user.banner}) center/cover`
                        : `linear-gradient(${user.themeGradient?.angle ?? 135}deg, ${user.themeGradient?.color1 || '#0099ff'}, ${user.themeGradient?.color2 || '#7928ca'})`,
                    }}
                  />
                  <div className="px-4 pb-4 -mt-8 flex flex-col gap-3">
                    <div className="flex items-end justify-between">
                      <button
                        type="button"
                        onClick={() => setSelectedProfile(user)}
                        className="w-16 h-16 rounded-full border-4 border-[#0e1531] overflow-hidden bg-[var(--app-accent,#2962ff)] flex items-center justify-center text-xl font-bold"
                      >
                        {user.avatar ? (
                          <img src={user.avatar} alt="" className="w-full h-full object-cover" />
                        ) : (
                          (user.displayName || user.username)?.[0]?.toUpperCase()
                        )}
                      </button>
                      <button
                        type="button"
                        onClick={() => setSettingsModal({ open: true, tab: 'profile' })}
                        className="px-3.5 py-2 rounded-full bg-white/10 text-xs font-bold"
                      >
                        Edit Profile
                      </button>
                    </div>

                    <div>
                      <div className="flex items-center gap-2 flex-wrap">
                        <h2 className="text-lg font-extrabold">{user.displayName || user.username}</h2>
                        {user.badges && <UserBadgesList badges={user.badges} memberNumber={user.memberNumber} />}
                      </div>
                      <p className="text-xs text-white/60">@{user.username}</p>
                      {user.bio && <p className="text-xs text-white/80 mt-2">{user.bio}</p>}
                    </div>

                    {/* Presence Status Switcher */}
                    <div className="grid grid-cols-4 gap-1.5 pt-1">
                      {(
                        [
                          ['active', 'Online', 'bg-emerald-400'],
                          ['inactive', 'Idle', 'bg-amber-400'],
                          ['dnd', 'DND', 'bg-rose-500'],
                          ['offline', 'Invisible', 'bg-slate-400'],
                        ] as const
                      ).map(([val, label, dotClass]) => (
                        <button
                          key={val}
                          type="button"
                          onClick={() => void updatePresence(val)}
                          className={`flex items-center justify-center gap-1.5 py-2 rounded-xl text-[11px] font-bold border ${
                            (user.status || 'active') === val
                              ? 'bg-white/15 border-white/30 text-white'
                              : 'bg-black/20 border-white/10 text-white/60'
                          }`}
                        >
                          <span className={`w-2 h-2 rounded-full ${dotClass}`} />
                          <span>{label}</span>
                        </button>
                      ))}
                    </div>
                  </div>
                </div>

                {/* Settings List */}
                <div className="rounded-3xl border border-white/10 bg-white/5 divide-y divide-white/10 overflow-hidden">
                  {[
                    {
                      icon: <Palette className="w-4 h-4 text-sky-400" />,
                      label: 'Appearance & 16 Themes',
                      sub: 'Frutiger Aero, Metro, Cyber, Theme Studio',
                      onClick: () => setSettingsModal({ open: true, tab: 'appearance' }),
                    },
                    {
                      icon: <ShieldCheck className="w-4 h-4 text-emerald-400" />,
                      label: 'Privacy, Security & E2EE Recovery Key',
                      sub: 'Keys, blocked users & password',
                      onClick: () => setSettingsModal({ open: true, tab: 'privacy' }),
                    },
                    {
                      icon: <Bell className="w-4 h-4 text-amber-300" />,
                      label: 'Notifications & Custom Sounds',
                      sub: 'Ringtones, message alerts',
                      onClick: () => setSettingsModal({ open: true, tab: 'notifications' }),
                    },
                    {
                      icon: <Star className="w-4 h-4 text-amber-400" />,
                      label: 'Saved & Starred Messages',
                      sub: `${starredMessages.length} saved`,
                      onClick: () => setShowSavedPanel(true),
                    },
                    {
                      icon: <HelpCircle className="w-4 h-4 text-purple-300" />,
                      label: 'Support & My Tickets',
                      sub: 'Report issues or track tickets',
                      onClick: () => setShowSupportSheet(true),
                    },
                    {
                      icon: <Wifi className="w-4 h-4 text-emerald-400" />,
                      label: 'Wi-Fi Server Connection',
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
                      className="w-full px-4 py-3.5 flex items-center justify-between gap-3 text-left active:bg-white/10"
                    >
                      <div className="flex items-center gap-3 min-w-0">
                        <div className="w-9 h-9 rounded-xl bg-white/10 flex items-center justify-center shrink-0">
                          {row.icon}
                        </div>
                        <div className="min-w-0">
                          <p className="text-sm font-bold truncate">{row.label}</p>
                          <p className="text-[11px] text-white/55 truncate">{row.sub}</p>
                        </div>
                      </div>
                      <ChevronRight className="w-4 h-4 text-white/40 shrink-0" />
                    </button>
                  ))}
                </div>

                <button
                  type="button"
                  onClick={logout}
                  className="w-full flex items-center justify-center gap-2 py-3.5 rounded-2xl bg-rose-500/15 border border-rose-400/30 text-rose-300 font-bold text-sm active:scale-95"
                >
                  <LogOut className="w-4 h-4" />
                  <span>Log Out</span>
                </button>
              </div>
            )}
          </div>

          {/* DISCORD MOBILE BOTTOM NAVIGATION BAR */}
          <nav
            aria-label="Mobile Navigation"
            className="shrink-0 border-t border-[var(--app-border)] bg-black/40 backdrop-blur-xl px-2 pt-1.5 mobile-safe-bottom-bar grid grid-cols-4"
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
                    active ? 'text-[var(--app-accent,#38bdf8)]' : 'text-white/60'
                  }`}
                >
                  <div className="relative">
                    <Icon className="w-5 h-5" />
                    {badge > 0 && (
                      <span className="absolute -top-1.5 -right-2 min-w-4 h-4 px-1 rounded-full bg-rose-500 text-white text-[10px] font-bold flex items-center justify-center">
                        {badge > 9 ? '9+' : badge}
                      </span>
                    )}
                  </div>
                  <span className="text-[11px] font-bold">{label}</span>
                </button>
              );
            })}
          </nav>
        </>
      )}

      {/* SPACE CREATE / JOIN / DISCOVER SHEET */}
      {showSpaceSheet && (
        <div className="fixed inset-0 z-[110] bg-black/75 flex flex-col justify-end" onClick={() => setShowSpaceSheet(false)}>
          <div
            onClick={(e) => e.stopPropagation()}
            className="rounded-t-3xl border-t border-white/20 bg-[var(--app-panel,#111936)] max-h-[90dvh] flex flex-col mobile-safe-bottom-bar"
          >
            <div className="px-4 py-3.5 border-b border-white/10 flex items-center justify-between">
              <h3 className="text-base font-extrabold">Spaces</h3>
              <button type="button" onClick={() => setShowSpaceSheet(false)} className="p-2 rounded-full bg-white/10">
                <X className="w-4 h-4" />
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
                  }}
                  className={`py-2 rounded-xl text-xs font-bold ${
                    spaceSheetTab === tabId ? 'bg-[var(--app-accent,#2962ff)] text-white' : 'bg-white/10 text-white/70'
                  }`}
                >
                  {label}
                </button>
              ))}
            </div>

            <div className="p-4 overflow-y-auto space-y-3">
              {spaceActionError && (
                <p className="rounded-xl bg-rose-500/15 border border-rose-400/35 p-2.5 text-xs text-rose-200">
                  {spaceActionError}
                </p>
              )}

              {spaceSheetTab === 'explore' && (
                <>
                  <div className="flex gap-2">
                    <input
                      type="text"
                      value={exploreQuery}
                      onChange={(e) => setExploreQuery(e.target.value)}
                      placeholder="Search public Spaces..."
                      className="flex-1 rounded-xl bg-white/10 border border-white/15 px-3 py-2 text-sm outline-none"
                    />
                    <button
                      type="button"
                      onClick={() => void loadPublicSpaces(exploreQuery, exploreCategory)}
                      className="px-3.5 rounded-xl bg-[var(--app-accent,#2962ff)] text-white text-xs font-bold"
                    >
                      Search
                    </button>
                  </div>
                  <div className="flex gap-1.5 overflow-x-auto no-scrollbar pb-1">
                    <button
                      type="button"
                      onClick={() => setExploreCategory('')}
                      className={`shrink-0 px-3 py-1 rounded-full text-xs font-bold ${
                        !exploreCategory ? 'bg-white text-black' : 'bg-white/10 text-white/70'
                      }`}
                    >
                      All
                    </button>
                    {SPACE_CATEGORIES.map((cat) => (
                      <button
                        key={cat}
                        type="button"
                        onClick={() => setExploreCategory(cat)}
                        className={`shrink-0 px-3 py-1 rounded-full text-xs font-bold ${
                          exploreCategory === cat ? 'bg-white text-black' : 'bg-white/10 text-white/70'
                        }`}
                      >
                        {cat}
                      </button>
                    ))}
                  </div>
                  <div className="space-y-2">
                    {publicSpaces.map((sp) => (
                      <div key={sp.id} className="rounded-2xl border border-white/10 bg-white/5 p-3 flex items-center justify-between gap-3">
                        <div className="min-w-0">
                          <p className="font-bold text-sm truncate">{sp.name}</p>
                          <p className="text-[11px] text-white/60 truncate">{sp.description || sp.category}</p>
                          <p className="text-[11px] text-white/45 mt-0.5">{sp.memberCount} members</p>
                        </div>
                        <button
                          type="button"
                          disabled={spaceActionBusy}
                          onClick={() => void handleJoinPublicSpace(sp.id)}
                          className="px-3.5 py-2 rounded-xl bg-emerald-500 text-white text-xs font-bold shrink-0"
                        >
                          Join
                        </button>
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
                    className="w-full rounded-2xl bg-white/10 border border-white/15 px-3.5 py-3 text-base outline-none"
                  />
                  <textarea
                    rows={2}
                    value={newSpaceDesc}
                    onChange={(e) => setNewSpaceDesc(e.target.value)}
                    placeholder="Description (optional)"
                    className="w-full rounded-2xl bg-white/10 border border-white/15 px-3.5 py-3 text-base outline-none"
                  />
                  <select
                    value={newSpaceCategory}
                    onChange={(e) => setNewSpaceCategory(e.target.value)}
                    className="w-full rounded-2xl bg-white/10 border border-white/15 px-3.5 py-3 text-base outline-none"
                  >
                    {SPACE_CATEGORIES.map((c) => (
                      <option key={c} value={c} className="text-black">
                        {c}
                      </option>
                    ))}
                  </select>
                  <label className="flex items-center gap-2 text-xs font-semibold">
                    <input
                      type="checkbox"
                      checked={newSpaceIsPublic}
                      onChange={(e) => setNewSpaceIsPublic(e.target.checked)}
                      className="w-4 h-4"
                    />
                    <span>List in Public Space Discovery</span>
                  </label>
                  <label className="block rounded-2xl border border-dashed border-white/25 p-3 text-center text-xs font-semibold">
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
                    className="w-full py-3.5 rounded-2xl bg-[var(--app-accent,#2962ff)] text-white text-sm font-bold"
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
                    className="w-full rounded-2xl bg-white/10 border border-white/15 px-3.5 py-3 text-base outline-none"
                  />
                  <button
                    type="submit"
                    disabled={spaceActionBusy}
                    className="w-full py-3.5 rounded-2xl bg-[var(--app-accent,#2962ff)] text-white text-sm font-bold"
                  >
                    {spaceActionBusy ? 'Joining...' : 'Join Space'}
                  </button>
                </form>
              )}
            </div>
          </div>
        </div>
      )}

      {/* SPACE FOLDER SHEET */}
      {showFolderEditor && (
        <div className="fixed inset-0 z-[110] bg-black/75 flex flex-col justify-end" onClick={() => setShowFolderEditor(false)}>
          <div
            onClick={(e) => e.stopPropagation()}
            className="rounded-t-3xl border-t border-white/20 bg-[var(--app-panel,#111936)] p-4 space-y-3 mobile-safe-bottom-bar"
          >
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold">New Space Folder</h3>
              <button type="button" onClick={() => setShowFolderEditor(false)}>
                <X className="w-5 h-5" />
              </button>
            </div>
            <input
              type="text"
              value={folderName}
              onChange={(e) => setFolderName(e.target.value)}
              placeholder="Folder name"
              className="w-full rounded-2xl bg-white/10 border border-white/15 px-3.5 py-2.5 text-base outline-none"
            />
            <div className="flex gap-2">
              {FOLDER_COLORS.map((c) => (
                <button
                  key={c}
                  type="button"
                  onClick={() => setFolderColor(c)}
                  className={`w-7 h-7 rounded-full border-2 ${folderColor === c ? 'border-white scale-110' : 'border-transparent'}`}
                  style={{ background: c }}
                />
              ))}
            </div>
            <div className="max-h-40 overflow-y-auto space-y-1.5">
              {communitySpaces.map((sp) => {
                const sid = String(sp._id);
                const checked = folderSpaceIds.includes(sid);
                return (
                  <label key={sid} className="flex items-center gap-2.5 p-2 rounded-xl bg-white/5 text-sm">
                    <input
                      type="checkbox"
                      checked={checked}
                      onChange={() =>
                        setFolderSpaceIds((prev) =>
                          prev.includes(sid) ? prev.filter((x) => x !== sid) : [...prev, sid]
                        )
                      }
                    />
                    <span className="truncate">{sp.name}</span>
                  </label>
                );
              })}
            </div>
            <button
              type="button"
              onClick={() => {
                if (!folderName.trim()) return;
                setSpaceFolders((prev) => [
                  ...prev,
                  { id: `folder_${Date.now()}`, name: folderName.trim(), color: folderColor, spaceIds: folderSpaceIds },
                ]);
                setShowFolderEditor(false);
              }}
              className="w-full py-3 rounded-2xl bg-[var(--app-accent,#2962ff)] text-white font-bold text-sm"
            >
              Create Folder
            </button>
          </div>
        </div>
      )}

      {/* WI-FI SERVER DIAGNOSTICS SHEET */}
      {showServerSheet && (
        <div className="fixed inset-0 z-[120] bg-black/75 flex flex-col justify-end" onClick={() => setShowServerSheet(false)}>
          <div
            onClick={(e) => e.stopPropagation()}
            className="rounded-t-3xl border-t border-white/20 bg-[var(--app-panel,#111936)] p-4 space-y-3 mobile-safe-bottom-bar"
          >
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold">Wi-Fi Server Connection</h3>
              <button type="button" onClick={() => setShowServerSheet(false)}>
                <X className="w-5 h-5" />
              </button>
            </div>
            {serverProbe && (
              <div
                className={`rounded-2xl p-3 text-xs border ${
                  serverProbe.ok
                    ? 'bg-emerald-500/15 border-emerald-400/30 text-emerald-200'
                    : 'bg-rose-500/15 border-rose-400/30 text-rose-200'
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
                className="flex-1 rounded-2xl bg-white/10 border border-white/15 px-3 py-2.5 text-sm outline-none"
              />
              <button
                type="button"
                onClick={() => setApiBaseUrl(serverUrlInput, true)}
                className="px-4 rounded-2xl bg-[var(--app-accent,#2962ff)] text-white text-xs font-bold"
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
              className="w-full flex items-center justify-center gap-2 py-3 rounded-2xl bg-emerald-500/20 border border-emerald-400/30 text-emerald-300 text-xs font-bold"
            >
              <RefreshCw className={`w-4 h-4 ${scanningLan ? 'animate-spin' : ''}`} />
              <span>Auto-Find Laptop on Wi-Fi</span>
            </button>
          </div>
        </div>
      )}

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
