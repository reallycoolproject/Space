import { useState, useEffect, useRef, useCallback, useMemo } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { ChevronLeft, Users, Hash, Info, MessageCircle, Image as ImageIcon, Sliders, X, Bell, BellOff, Phone, Video, PhoneOff, PhoneIncoming, Volume2, Play, Square, Upload, Trash2, Music, Sparkles, Pin, Star } from 'lucide-react';
import { API_BASE } from '../../config';
import { encryptText, encryptMessagePayload, encryptGroupMessagePayload } from '../../utils/crypto';
import { cacheSentMessageMemory, getSentMessageMemory, saveSentMessageToDB, getLocalPublicKey } from '../../utils/db';
import { NOTIFICATION_SOUNDS, RINGTONE_OPTIONS, getFriendCustomSounds, setFriendCustomSounds, playNotificationSound, playRingtone, stopRingtone, getCustomUserSounds, saveCustomUserSound, deleteCustomUserSound, type CustomUploadedSound } from '../../utils/soundEffects';
import type { Message } from '../../types/chat';
import type { User, ActiveContext } from '../../types/chat';
import type { Socket } from 'socket.io-client';
import { MessageItem } from './MessageItem';
import { ChatInput } from './ChatInput';
import { GroupInfoModal } from './GroupInfoModal';
import { GroupMemberSidebar } from './GroupMemberSidebar';
import { ImagePreviewModal } from './ImagePreviewModal';
import { DeleteMessageModal, ForwardMessageModal } from './CustomModals';
import { useAuth } from '../../contexts/AuthContext';
import { useThemeCustomization } from '../../contexts/ThemeContext';
import { ImageCropModal, type CropResult } from '../common/ImageCropModal';
import { useCallOptional } from '../../calls/CallContext';
import type { CallMedia } from '../../calls/types';
import { PinnedPanel, type PinnedPanelItem } from '../common/PinnedPanel';
import { getSavedMessages, removeSavedMessage, saveMessage, type SavedMessageItem } from '../../utils/pins';
import { uploadFileToServer } from '../../utils/upload';
import { getCachedSpaceAssets, setCachedSpaceAssets } from '../../utils/spaceAssetsCache';

const isEncryptedEnvelope = (content: string) => {
  try {
    const parsed = JSON.parse(content);
    return parsed?.e2ee === true || parsed?.v === 2 || parsed?.v === 3;
  } catch {
    return false;
  }
};


interface ChatWindowProps {
  activeContext: ActiveContext;
  setActiveContext: (context: ActiveContext) => void;
  user: any;
  friends: User[];
  nicknames?: Record<string, string>;
  privateKey?: CryptoKey | null;
  socket?: Socket | null;
  onViewProfile?: (profile: any) => void;
  onMessagesChange?: (messages: any[], roomId: string) => void;
  isMobile: boolean;
  spaces?: any[];
  acceptedUsers?: string[];
  initialMessageId?: string;
}

export function ChatWindow({
  activeContext, setActiveContext, user, friends, nicknames, privateKey, socket, onViewProfile, onMessagesChange, isMobile, spaces = [], initialMessageId
}: ChatWindowProps) {
  const { isPrivateKeyReady, keyInitializationError, retryKeyInitialization, logout, token } = useAuth();
  const [messages, setMessages] = useState<Message[]>([]);
  const [savedItems, setSavedItems] = useState<SavedMessageItem[]>([]);
  const [privatePinnedIds, setPrivatePinnedIds] = useState<Set<string>>(new Set());
  const [starredIds, setStarredIds] = useState<Set<string>>(new Set());
  const [pinsPanelOpen, setPinsPanelOpen] = useState(false);
  const [starsPanelOpen, setStarsPanelOpen] = useState(false);
  const jumpTargetRef = useRef('');
  const jumpScrollTimerRef = useRef<number | null>(null);
  const [showGifPicker, setShowGifPicker] = useState(false);
  const [customSpaceEmojis, setCustomSpaceEmojis] = useState<Array<{ id: string; name: string; url: string; spaceId: string; spaceName: string }>>([]);
  const [customSpaceStickers, setCustomSpaceStickers] = useState<Array<{ id: string; name: string; url: string; associatedEmoji?: string; spaceId: string; spaceName: string }>>([]);
  const [customSpaceAssetError, setCustomSpaceAssetError] = useState('');

  useEffect(() => {
    if (!token) return;
    let controller = new AbortController();
    const fetchFresh = () => {
      controller.abort();
      controller = new AbortController();
      void fetch(`${API_BASE}/api/spaces/assets/available`, {
        headers: { Authorization: `Bearer ${token}` },
        signal: controller.signal
      }).then(async response => {
        const data = await response.json();
        if (!response.ok || !data.ok) throw new Error(data.message || 'Could not load Space assets.');
        const emojis = data.emojis || [];
        const stickers = data.stickers || [];
        setCachedSpaceAssets(emojis, stickers);
        setCustomSpaceEmojis(emojis);
        setCustomSpaceStickers(stickers);
        setCustomSpaceAssetError('');
      }).catch(error => {
        if (error instanceof DOMException && error.name === 'AbortError') return;
        console.error('Could not load Space assets', error);
        setCustomSpaceAssetError(error instanceof Error ? error.message : 'Could not load Space assets.');
      });
    };

    const cached = getCachedSpaceAssets();
    if (cached) {
      setCustomSpaceEmojis(cached.emojis);
      setCustomSpaceStickers(cached.stickers);
    } else {
      fetchFresh();
    }

    window.addEventListener('space-assets-updated', fetchFresh);
    return () => {
      controller.abort();
      window.removeEventListener('space-assets-updated', fetchFresh);
    };
  }, [token]);

  // Modals & Reply
  const [deleteMessage, setDeleteMessage] = useState<Message | null>(null);
  const [forwardMessage, setForwardMessage] = useState<{ message: Message, text: string } | null>(null);
  const [replyingTo, setReplyingTo] = useState<{ message: Message, text: string } | null>(null);
  const [previewImage, setPreviewImage] = useState<{ url: string, message: Message } | null>(null);

  // Group Chat State
  const [showMembersSidebar, setShowMembersSidebar] = useState(false);
  const [showGroupInfoModal, setShowGroupInfoModal] = useState(false);
  const [groupMembers, setGroupMembers] = useState<any[]>([]);
  const [allowMemberAdds, setAllowMemberAdds] = useState(false);
  const [allowMemberEditInfo, setAllowMemberEditInfo] = useState(false);
  const [groupDescription, setGroupDescription] = useState('');
  const [groupPublicKeys, setGroupPublicKeys] = useState<Record<string, string>>({});
  const [groupSecurityMessage, setGroupSecurityMessage] = useState('');
  const [groupKeyStatus, setGroupKeyStatus] = useState<'checking' | 'ready' | 'blocked' | 'error' | null>(null);
  const [isRefreshingGroupKeys, setIsRefreshingGroupKeys] = useState(false);
  const [isRetryingKeySetup, setIsRetryingKeySetup] = useState(false);
  const [currentUserRole, setCurrentUserRole] = useState<'Owner' | 'Admin' | 'Member'>('Member');
  const [groupCreatedBy, setGroupCreatedBy] = useState<string>('');
  const [groupCreatedByUsername, setGroupCreatedByUsername] = useState<string>('');
  const [groupCreatedByAvatar, setGroupCreatedByAvatar] = useState<string>('');
  const [groupCreatedAt, setGroupCreatedAt] = useState<Date | undefined>(undefined);

  // Uploading state
  const [uploadingMessages, setUploadingMessages] = useState<Set<string>>(new Set());

  // Typing & Online Status
  const [typingUsers, setTypingUsers] = useState<Record<string, { username: string; timestamp: number }>>({});
  const readQueuedRef = useRef<Set<string>>(new Set());
  const dmRecipientKeyCacheRef = useRef<Map<string, string>>(new Map());

  useEffect(() => {
    setTypingUsers({});
  }, [activeContext.id]);
  
  // One-time message request state
  const [pendingMessageRequest, setPendingMessageRequest] = useState<any>(null);
  const [messageRequestError, setMessageRequestError] = useState<string | null>(null);

  // Theme & Chat Wallpaper
  const { getWallpaper, setWallpaper, chatStyles, setChatStyle, clearChatStyles } = useThemeCustomization();
  const [showWallpaperModal, setShowWallpaperModal] = useState(false);
  const [showChatAppearance, setShowChatAppearance] = useState(false);
  const [isConversationMuted, setIsConversationMuted] = useState(false);
  const [friendSound, setFriendSound] = useState('crystal');
  const [friendRingtone, setFriendRingtone] = useState('aero-bubble');
  const [isPlayingRingtonePreview, setIsPlayingRingtonePreview] = useState(false);
  const [customSoundsList, setCustomSoundsList] = useState<CustomUploadedSound[]>(() => getCustomUserSounds());
  const [showUploadAudio, setShowUploadAudio] = useState(false);
  const [uploadAudioName, setUploadAudioName] = useState('');
  const [uploadAudioType, setUploadAudioType] = useState<'notification' | 'ringtone'>('notification');
  const [uploadAudioError, setUploadAudioError] = useState<string | null>(null);
  const audioFileInputRef = useRef<HTMLInputElement | null>(null);

  const refreshCustomSounds = () => {
    setCustomSoundsList(getCustomUserSounds());
  };

  const handleAudioFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploadAudioError(null);

    if (file.size > 8 * 1024 * 1024) {
      setUploadAudioError('Audio file is too large (max 8MB).');
      return;
    }

    const reader = new FileReader();
    reader.onload = (event) => {
      const dataUrl = event.target?.result as string;
      if (!dataUrl) return;
      const soundName = uploadAudioName.trim() || file.name.replace(/\.[^/.]+$/, "");
      const newSound = saveCustomUserSound(soundName, uploadAudioType, dataUrl);
      refreshCustomSounds();
      if (uploadAudioType === 'notification') {
        setFriendSound(newSound.id);
        if (activeContext.id) setFriendCustomSounds(activeContext.id, newSound.id, friendRingtone);
      } else {
        setFriendRingtone(newSound.id);
        if (activeContext.id) setFriendCustomSounds(activeContext.id, friendSound, newSound.id);
      }
      setShowUploadAudio(false);
      setUploadAudioName('');
      if (audioFileInputRef.current) audioFileInputRef.current.value = '';
    };
    reader.readAsDataURL(file);
  };

  useEffect(() => {
    if (activeContext.id && activeContext.type === 'dms') {
      const sounds = getFriendCustomSounds(activeContext.id);
      setFriendSound(sounds.soundId);
      setFriendRingtone(sounds.ringtoneId);
    }
  }, [activeContext.id, activeContext.type]);
  const activeWallpaper = getWallpaper(activeContext.id ? String(activeContext.id) : undefined);

  const call = useCallOptional();
  const [roomCall, setRoomCall] = useState<any>(null);

  const currentRoomId = useMemo(() => {
    if (activeContext.type === 'dms' && activeContext.id && user?.userId) {
      return [user.userId, activeContext.id].sort().join('_');
    }
    return activeContext.id ? String(activeContext.id) : '';
  }, [activeContext.type, activeContext.id, user?.userId]);

  const isSelfDm = activeContext.type === 'dms' && Boolean(user?.userId) && activeContext.id === user?.userId;
  const savedRoomLabel = isSelfDm
    ? 'Saved Messages'
    : activeContext.name || (activeContext.type === 'dms' ? 'Direct message' : 'Group chat');

  const refreshSavedMessages = useCallback(async () => {
    if (!currentRoomId) {
      setSavedItems([]);
      setPrivatePinnedIds(new Set());
      setStarredIds(new Set());
      return;
    }
    try {
      const roomItems = await getSavedMessages(undefined, currentRoomId);
      const allStars = isSelfDm ? await getSavedMessages('star') : [];
      const merged = isSelfDm
        ? [...roomItems.filter(item => item.kind === 'pin'), ...allStars.filter(item => !roomItems.some(roomItem => roomItem.id === item.id))]
        : roomItems;
      setSavedItems(merged);
      setPrivatePinnedIds(new Set(roomItems.filter(item => item.kind === 'pin').map(item => item.messageId)));
      setStarredIds(new Set((isSelfDm ? allStars : roomItems.filter(item => item.kind === 'star')).map(item => item.messageId)));
    } catch (caught) {
      console.error('Could not load saved messages', caught);
    }
  }, [currentRoomId, isSelfDm]);

  useEffect(() => {
    void refreshSavedMessages();
  }, [refreshSavedMessages]);

  useEffect(() => {
    if (!socket) return;
    const handleSaved = () => { void refreshSavedMessages(); };
    socket.on('saved:messages-updated', handleSaved);
    return () => { socket.off('saved:messages-updated', handleSaved); };
  }, [refreshSavedMessages, socket]);

  useEffect(() => {
    if (!currentRoomId || (activeContext.type === 'dms' && activeContext.id === user?.userId)) {
      setRoomCall(null);
      return;
    }
    let active = true;
    const loadRoomCall = async () => {
      try {
        const res = await fetch(`${API_BASE}/api/calls/room/${encodeURIComponent(currentRoomId)}`, {
          headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
        });
        const data = await res.json();
        if (active && data.ok) {
          setRoomCall(data.call || null);
        }
      } catch {
        // silent
      }
    };
    void loadRoomCall();

    if (!socket) return;
    const handleCallStarted = (payload: any) => {
      if (payload?.call?.roomId === currentRoomId) setRoomCall(payload.call);
    };
    const handleCallUpdated = (payload: any) => {
      if (payload?.call?.roomId === currentRoomId) setRoomCall(payload.call);
    };
    const handleCallEnded = (payload: any) => {
      if (payload?.callId === roomCall?.id || payload?.call?.roomId === currentRoomId) setRoomCall(null);
    };

    socket.on('call:started', handleCallStarted);
    socket.on('call:updated', handleCallUpdated);
    socket.on('call:ended', handleCallEnded);

    return () => {
      active = false;
      socket.off('call:started', handleCallStarted);
      socket.off('call:updated', handleCallUpdated);
      socket.off('call:ended', handleCallEnded);
    };
  }, [currentRoomId, activeContext.type, activeContext.id, user?.userId, socket, roomCall?.id]);

  useEffect(() => {
    const muteKey = activeContext.id
      ? `space_muted_${activeContext.type === 'dms' ? 'dm' : 'group'}_${activeContext.id}`
      : '';
    setIsConversationMuted(Boolean(muteKey && localStorage.getItem(muteKey) === 'true'));
  }, [activeContext.id, activeContext.type]);

  // Fetch online status of friend when opening DM
  useEffect(() => {
    if (activeContext.type === 'dms' && activeContext.id && user?.userId) {
      // Check if friend is online via socket
      if (socket) {
        socket.emit('check_online_status', { userId: activeContext.id });
      }
    }
  }, [activeContext, socket, user]);

  // Memoize messages list to prevent unnecessary re-renders
  const memoizedMessages = useMemo(() => messages, [messages]);

  // Memoize typing users to prevent unnecessary re-renders
  const memoizedTypingUsers = useMemo(() => typingUsers, [typingUsers]);

  const messagesEndRef = useRef<HTMLDivElement>(null);
  const activeContextRef = useRef(activeContext);
  const groupKeyRequestRef = useRef(0);
  useEffect(() => { activeContextRef.current = activeContext; }, [activeContext]);

  // Optimize scroll to bottom with requestAnimationFrame
  const scrollToBottom = useCallback(() => {
    requestAnimationFrame(() => {
      if (messageContainerRef.current) {
        messageContainerRef.current.scrollTo({
          top: messageContainerRef.current.scrollHeight,
          behavior: 'smooth'
        });
      }
    });
  }, []);

  // Scroll to bottom when messages change, unless we're jumping to a saved message.
  useEffect(() => {
    if (jumpTargetRef.current) return;
    scrollToBottom();
  }, [memoizedMessages.length, scrollToBottom]);

  useEffect(() => () => {
    if (jumpScrollTimerRef.current) window.clearTimeout(jumpScrollTimerRef.current);
  }, []);

  // Notify parent of messages changes for reporting
  useEffect(() => {
    if (onMessagesChange) {
      const isDms = activeContext.type === 'dms';
      const roomId = isDms && user?.userId && activeContext.id 
        ? [user.userId, activeContext.id].sort().join('_') 
        : (activeContext.id || '');
      if (roomId) {
        onMessagesChange(messages, roomId);
      }
    }
  }, [messages, activeContext, user?.userId, onMessagesChange]);

  // Load Messages & Setup Room
  useEffect(() => {
    if (socket && activeContext.id && user?.userId && isPrivateKeyReady) {
      const isDms = activeContext.type === 'dms';
      const roomId = isDms ? [user.userId, activeContext.id].sort().join('_') : String(activeContext.id);

      setMessages(prev => prev.filter(message => message.roomId === roomId));
      const joinRoom = () => socket.emit('join_room', { roomId });
      joinRoom();
      socket.on('connect', joinRoom);

      // Load messages (anchored around a saved message when jumping)
      const anchorId = initialMessageId || '';
      fetch(`${API_BASE}/api/messages/${roomId}${anchorId ? `?around=${encodeURIComponent(anchorId)}` : ''}`, {
        headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
      })
      .then(res => res.json())
      .then(data => {
        console.log('Messages response:', data);
        if (data.ok) {
          setMessages(prev => {
            const mergedMessages = new Map<string, Message>();
            data.messages.forEach((message: Message) => mergedMessages.set(message.clientMsgId || message.id, message));
            prev.forEach(message => {
              const key = message.clientMsgId || message.id;
              if (!mergedMessages.has(key)) mergedMessages.set(key, message);
            });
            return Array.from(mergedMessages.values()).sort((left, right) => new Date(left.timestamp).getTime() - new Date(right.timestamp).getTime());
          });
          if (anchorId && data.messages.some((message: Message) => message.id === anchorId)) {
            jumpTargetRef.current = anchorId;
            if (jumpScrollTimerRef.current) window.clearTimeout(jumpScrollTimerRef.current);
            jumpScrollTimerRef.current = window.setTimeout(() => {
              document.getElementById(`message-${anchorId}`)?.scrollIntoView({ behavior: 'smooth', block: 'center' });
              jumpScrollTimerRef.current = window.setTimeout(() => { jumpTargetRef.current = ''; }, 800);
            }, 180);
          }
        }
      })
      .catch(console.error);

      // Load pending message requests for DMs
      if (isDms) {
        fetch(`${API_BASE}/api/auth/messages/requests`, {
          headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
        })
        .then(res => res.json())
        .then(data => {
          if (data.ok && data.requests) {
            // Find request for this specific user
            const requestForUser = data.requests.find((r: any) => 
              r.senderId === activeContext.id || r.recipientUserId === activeContext.id
            );
            if (requestForUser && requestForUser.status === 'pending') {
              setPendingMessageRequest(requestForUser);
            } else {
              setPendingMessageRequest(null);
            }
          }
        })
        .catch(console.error);
      }

      if (!isDms) {
        const groupKeyRequestId = ++groupKeyRequestRef.current;
        setGroupKeyStatus('checking');
        fetch(`${API_BASE}/api/groups/${activeContext.id}`, {
          headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
        })
        .then(res => res.json())
        .then(data => {
          if (groupKeyRequestId !== groupKeyRequestRef.current) return;
          if (data.ok && data.group) {
            // Backend already populates member details, use them directly
            // Only fallback to friends list if backend didn't provide details
            const membersWithDetails = data.group.members.map((m: any) => {
              // If backend already provided details, use them
              if (m.username && m.displayName) {
                return { ...m, nickname: data.group.nicknames?.[m.userId] || '' };
              }
              // Otherwise fallback to friends list
              const friend = friends.find(f => f.userId === m.userId);
              const isMe = m.userId === user.userId;
              return {
                ...m,
                username: isMe ? user.username : (friend?.username || 'Unknown'),
                displayName: isMe ? user.displayName : friend?.displayName,
                avatar: isMe ? user.avatar : friend?.avatar,
                nickname: data.group.nicknames?.[m.userId] || ''
              };
            });
            setGroupMembers(membersWithDetails);
            setAllowMemberAdds(data.group.allowMemberAdds === true);
            setAllowMemberEditInfo(data.group.allowMemberEditInfo === true);
            setGroupDescription(data.group.description || '');
            setGroupPublicKeys(Object.fromEntries(membersWithDetails.filter((member: any) => member.publicKey).map((member: any) => [member.userId, member.publicKey])));
            const membersMissingKeys = membersWithDetails.filter((member: any) => !member.userId || !member.publicKey);
            setGroupKeyStatus(membersMissingKeys.length ? 'blocked' : 'ready');
            setGroupSecurityMessage(membersMissingKeys.length
              ? `Waiting for keys from ${membersMissingKeys.map((member: any) => member.displayName || member.username || member.userId).join(', ')}. Those members need to sign in once to publish an encryption key.`
              : '');
            const myRole = data.group.members.find((m: any) => m.userId === user.userId)?.role || 'Member';
            console.log('My role:', myRole);
            setCurrentUserRole(myRole);
            setGroupCreatedBy(data.group.createdBy);
            setGroupCreatedAt(data.group.createdAt);

            // Find owner details for display
            const owner = data.group.members.find((m: any) => m.role === 'Owner');
            console.log('Owner member:', owner);
            if (owner) {
              setGroupCreatedByUsername(owner.username || owner.displayName || owner.userId);
              setGroupCreatedByAvatar(owner.avatar || '');
            }
          }
        })
        .catch(error => {
          if (groupKeyRequestId !== groupKeyRequestRef.current) return;
          console.error('Failed to load group encryption keys:', error);
          setGroupKeyStatus('error');
          setGroupSecurityMessage('Could not load group members or encryption keys. Check your connection and try again.');
        });
      } else {
        setAllowMemberAdds(false);
        setAllowMemberEditInfo(false);
        setGroupDescription('');
        groupKeyRequestRef.current += 1;
        setGroupMembers([]);
        setGroupPublicKeys({});
        setGroupSecurityMessage('');
        setGroupKeyStatus(null);
        setGroupCreatedBy('');
        setGroupCreatedByUsername('');
        setGroupCreatedByAvatar('');
        setGroupCreatedAt(undefined);
      }

      return () => {
        groupKeyRequestRef.current += 1;
        socket.off('connect', joinRoom);
      };
    } else {
      groupKeyRequestRef.current += 1;
      setMessages([]);
      setGroupMembers([]);
      setAllowMemberAdds(false);
      setAllowMemberEditInfo(false);
      setGroupDescription('');
      setGroupPublicKeys({});
      setGroupSecurityMessage('');
      setGroupKeyStatus(null);
    }
  }, [activeContext, socket, user?.userId, isPrivateKeyReady, initialMessageId]);

  useEffect(() => {
    if (!user?.userId || !activeContext.id || messages.length === 0 || localStorage.getItem('readReceipts') === 'false') return;
    messages
      .filter(message => message.senderId !== user.userId && !message.readBy?.includes(user.userId) && !String(message.id).startsWith('temp-'))
      .forEach(message => {
        if (readQueuedRef.current.has(message.id)) return;
        readQueuedRef.current.add(message.id);
        fetch(`${API_BASE}/api/messages/${message.id}/read`, {
          method: 'POST',
          headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
        }).catch(() => undefined);
      });
  }, [messages, activeContext.id, user?.userId]);

  // Socket Listeners
  useEffect(() => {
    if (!socket) return;
    
    const reconnectRoom = () => {
      const currentContext = activeContextRef.current;
      if (!currentContext.id || !user?.userId) return;
      const roomId = currentContext.type === 'dms'
        ? [user.userId, currentContext.id].sort().join('_')
        : String(currentContext.id);
      socket.emit('join_room', { roomId });
    };
    socket.on('connect', reconnectRoom);
    
    const handleReceive = (message: Message) => {
      console.log('Received message via socket:', message);
      const currentContext = activeContextRef.current;
      let activeRoomId = 'dms';

      if (currentContext.type === 'dms' && currentContext.id && user?.userId) {
        activeRoomId = [user.userId, currentContext.id].sort().join('_');
      } else if (currentContext.type === 'space' && currentContext.id) {
        activeRoomId = currentContext.id;
      }

      console.log('Message roomId:', message.roomId, 'Active roomId:', activeRoomId);

      if (!message.roomId || message.roomId === activeRoomId) {
        setMessages(prev => {
          // If we already appended an optimistic message, update its DB ID.
          if (message.clientMsgId) {
            const existingOpt = prev.find(m => m.clientMsgId === message.clientMsgId);
            if (existingOpt) {
              return prev.map(m => m.clientMsgId === message.clientMsgId ? { ...m, ...message, id: message.id } : m);
            }
          }
          if (prev.some(m => m.id === message.id)) return prev;

          // Mark as delivered for current user if not sender
          if (message.senderId !== user?.userId && message.id) {
            fetch(`${API_BASE}/api/messages/${message.id}/delivered`, {
              method: 'POST',
              headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
            }).catch(console.error);
          }

          return [...prev, message];
        });
      }
    };

    const handleEdited = (data: { id: string, content: string }) => {
      console.log('Message edited:', data);
      setMessages(prev => prev.map(m => m.id === data.id ? { ...m, content: data.content } : m));
    };

    const handleDeleted = (data: { id: string }) => {
      console.log('Message deleted:', data);
      setMessages(prev => prev.filter(m => m.id !== data.id));
    };

    const handleTypingIndicator = (data: { userId: string; username: string; isTyping: boolean }) => {
      if (data.userId === user?.userId) return; // Don't show own typing status
      setTypingUsers(prev => {
        if (data.isTyping) {
          return { ...prev, [data.userId]: { username: data.username, timestamp: Date.now() } };
        } else {
          const { [data.userId]: _, ...rest } = prev;
          return rest;
        }
      });
    };

    const handleReacted = (data: { messageId: string; reactions: any[] }) => {
      setMessages(prev => prev.map(m => m.id === data.messageId ? { ...m, reactions: data.reactions } : m));
    };

    const handleDelivered = (data: { messageId: string; deliveredTo: string[] }) => {
      setMessages(prev => prev.map(m => m.id === data.messageId ? { ...m, deliveredTo: data.deliveredTo } : m));
    };

    const handleRead = (data: { messageId: string; readBy: string[] }) => {
      setMessages(prev => prev.map(m => m.id === data.messageId ? { ...m, readBy: data.readBy } : m));
    };

    const handleKeyUpdated = (data: { userId?: string; id?: string; username?: string; publicKey: string }) => {
      if (data?.publicKey) {
        if (data.userId) {
          dmRecipientKeyCacheRef.current.set(data.userId, data.publicKey);
          setGroupPublicKeys(prev => ({ ...prev, [data.userId!]: data.publicKey }));
        }
        if (data.id) {
          dmRecipientKeyCacheRef.current.set(data.id, data.publicKey);
          setGroupPublicKeys(prev => ({ ...prev, [data.id!]: data.publicKey }));
        }
        if (data.username) {
          dmRecipientKeyCacheRef.current.set(data.username, data.publicKey);
        }
      }
    };

    socket.on('message:receive', handleReceive);
    socket.on('message:edited', handleEdited);
    socket.on('message:deleted', handleDeleted);
    socket.on('typing:indicator', handleTypingIndicator);
    socket.on('message:reacted', handleReacted);
    socket.on('message:delivered', handleDelivered);
    socket.on('message:read', handleRead);
    socket.on('user:public_key_updated', handleKeyUpdated);

    return () => {
      socket.off('connect', reconnectRoom);
      socket.off('message:receive', handleReceive);
      socket.off('message:edited', handleEdited);
      socket.off('message:deleted', handleDeleted);
      socket.off('typing:indicator', handleTypingIndicator);
      socket.off('message:reacted', handleReacted);
      socket.off('message:delivered', handleDelivered);
      socket.off('message:read', handleRead);
      socket.off('user:public_key_updated', handleKeyUpdated);
    };
  }, [socket, user]);

  const messageContainerRef = useRef<HTMLDivElement>(null);

  // Cleanup typing indicators after 3 seconds of inactivity
  useEffect(() => {
    const interval = setInterval(() => {
      const now = Date.now();
      setTypingUsers(prev => {
        const cleaned: Record<string, { username: string; timestamp: number }> = {};
        Object.entries(prev).forEach(([userId, data]) => {
          if (now - data.timestamp < 3000) {
            cleaned[userId] = data;
          }
        });
        return cleaned;
      });
    }, 1000);
    return () => clearInterval(interval);
  }, []);

  useEffect(() => {
    if (messageContainerRef.current) {
      messageContainerRef.current.scrollTop = messageContainerRef.current.scrollHeight;
    }
  }, [messages.length]);

  const getGroupKeyRecipients = async () => {
    if (!activeContext.id) throw new Error('No group is selected.');
    if (user?.publicKey) {
      const keyResponse = await fetch(`${API_BASE}/api/auth/user/public-key`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('token')}` },
        body: JSON.stringify({ publicKey: user.publicKey })
      });
      const keyData = await keyResponse.json();
      if (!keyResponse.ok || !keyData.ok) throw new Error(keyData.message || 'Could not register your encryption key.');
    }

    const response = await fetch(`${API_BASE}/api/groups/${activeContext.id}`, {
      headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
    });
    const data = await response.json();
    if (!response.ok || !data.ok || !data.group) throw new Error(data.message || 'Could not check group encryption keys.');

    const members = data.group.members || [];
    const keys: Record<string, string> = {};
    members.forEach((member: any) => {
      if (member.userId && member.publicKey) keys[member.userId] = member.publicKey;
    });
    const missingMembers = members.filter((member: any) => !member.userId || !keys[member.userId]);
    setGroupMembers(members);
    setGroupPublicKeys(keys);
    setGroupKeyStatus(missingMembers.length ? 'blocked' : 'ready');
    setGroupSecurityMessage(missingMembers.length
      ? `Waiting for keys from ${missingMembers.map((member: any) => member.displayName || member.username || member.userId).join(', ')}. Those members need to sign in once to publish an encryption key.`
      : '');
    return { members, keys, missingMembers };
  };

  // Send Logic
  const handleSendMessage = async (inputMessage: string, attachments: any[]) => {
    if (!inputMessage.trim() && attachments.length === 0) return;
    if (!socket || !user) return;

    let recipientPubKey = '';
    if (activeContext.type === 'dms' && activeContext.id) {
      if (activeContext.id === user?.userId) {
        recipientPubKey = user?.publicKey || getLocalPublicKey(user.userId) || '';
      } else {
        const cachedKey = dmRecipientKeyCacheRef.current.get(activeContext.id);
        if (cachedKey) recipientPubKey = cachedKey;
        try {
          const res = await fetch(`${API_BASE}/api/auth/user/${activeContext.id}/public-key`, {
            headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
          });
          const data = await res.json();
          if (data.ok && data.publicKey) {
            recipientPubKey = data.publicKey;
            dmRecipientKeyCacheRef.current.set(activeContext.id, data.publicKey);
          }
        } catch (e) { console.error(e) }
      }
    }
    
    try {
      const clientMsgId = Date.now().toString() + Math.random().toString();
      let attachmentPayloads: Array<{ mediaType: string; mediaUrl: string; fileName: string; fileSize: number }> = [];
      try {
        attachmentPayloads = await Promise.all(attachments.map(async (att) => {
          const uploaded = await uploadFileToServer(att.file);
          return {
            mediaType: att.type,
            mediaUrl: uploaded.url,
            fileName: uploaded.file.name,
            fileSize: uploaded.file.size
          };
        }));
      } catch (uploadError) {
        console.error('Upload failed', uploadError);
        window.alert(uploadError instanceof Error ? uploadError.message : 'Upload failed. Please try again.');
        return;
      }
      const payload = JSON.stringify({
        text: inputMessage,
        replyTo: replyingTo ? { id: replyingTo.message.id, senderName: replyingTo.message.senderName, text: replyingTo.text } : undefined,
        attachments: attachmentPayloads
      });

      let encryptedContent = payload;
      if (activeContext.type === 'space' && privateKey) {
        const { members, keys, missingMembers } = await getGroupKeyRecipients();
        if (members.length === 0 || missingMembers.length > 0) {
          setGroupKeyStatus('blocked');
          setGroupSecurityMessage(`Message held for privacy. Missing keys: ${missingMembers.map((member: any) => member.displayName || member.username || member.userId).join(', ') || 'group membership is still loading'}.`);
          return;
        }
        try {
          encryptedContent = await encryptGroupMessagePayload(payload, keys);
        } catch (e) {
          console.error('Group encryption failed', e);
          setGroupKeyStatus('error');
          setGroupSecurityMessage('Encryption failed. Please try again.');
          return;
        }
      } else if (recipientPubKey && (user?.publicKey || getLocalPublicKey(user.userId)) && privateKey) {
        try {
          const senderKey = user?.publicKey || getLocalPublicKey(user.userId)!;
          const dualCipher = await encryptMessagePayload(payload, senderKey, recipientPubKey);
          encryptedContent = JSON.stringify({ e2ee: true, r: dualCipher.ciphertextForRecipient, s: dualCipher.ciphertextForSender });
        } catch (e) {
          console.error('Dual encryption failed, falling back to single encryption:', e);
          try {
            const forRecipient = await encryptText(payload, recipientPubKey);
            encryptedContent = forRecipient;
          } catch {
            encryptedContent = payload;
          }
        }
      } else if (recipientPubKey && privateKey) {
        try {
          const forRecipient = await encryptText(payload, recipientPubKey);
          encryptedContent = forRecipient;
        } catch (e) {
          encryptedContent = payload;
        }
      }

      if (!isEncryptedEnvelope(encryptedContent)) {
        console.error('Message blocked: no recipient encryption key is available');
        return;
      }

      let roomId = 'dms';
      if (activeContext.type === 'dms' && activeContext.id && user?.userId) {
        roomId = [user.userId, activeContext.id].sort().join('_');
      } else if (activeContext.type === 'space' && activeContext.id) {
        roomId = activeContext.id;
      }

      const replyToId = replyingTo?.message?.id;
      const newMessage: Message = {
        id: clientMsgId, // temporary
        clientMsgId,
        roomId,
        senderId: user?.userId || '',
        senderName: user?.username || 'Unknown',
        content: encryptedContent,
        timestamp: new Date(),
        replyTo: replyToId
      };

      // Mark as uploading if has attachments
      const hasAttachments = attachments.length > 0;
      if (hasAttachments) {
        setUploadingMessages(prev => new Set(prev).add(clientMsgId));
      }

      // Save locally FIRST using clientMsgId and memory cache so `MessageItem` decrypts instantly
      cacheSentMessageMemory(clientMsgId, payload);
      saveSentMessageToDB(user.userId, clientMsgId, payload);

      setMessages(prev => [...prev, newMessage]);
      setReplyingTo(null);

      try {
        const res = await fetch(`${API_BASE}/api/messages`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('token')}` },
          body: JSON.stringify({ roomId, content: encryptedContent, clientMsgId, replyTo: replyToId })
        });
        const data = await res.json();
        if (data.ok && data.message) {
          cacheSentMessageMemory(data.message.id, payload);
          saveSentMessageToDB(user.userId, data.message.id, payload);
        } else {
          setMessages(prev => {
            const withoutFailed = prev.filter(message => message.id !== clientMsgId && message.clientMsgId !== clientMsgId);
            if (!data.systemMessage || withoutFailed.some(message => message.id === data.systemMessage.id)) return withoutFailed;
            return [...withoutFailed, data.systemMessage];
          });
        }
      } catch (err) {
        console.error('Failed to post message', err);
        setMessages(prev => prev.filter(message => message.id !== clientMsgId && message.clientMsgId !== clientMsgId));
      } finally {
        // Remove from uploading state
        setUploadingMessages(prev => {
          const newSet = new Set(prev);
          newSet.delete(clientMsgId);
          return newSet;
        });
      }
    } catch (e) {
      console.error('Encryption failed', e);
    }
  };

  useEffect(() => {
    const handleNoteReply = (e: Event) => {
      const detail = (e as CustomEvent).detail;
      if (detail && detail.replyText && detail.targetUser) {
        const notePreview = detail.note?.text || detail.note?.emoji || 'status note';
        const formatted = `Replying to note: "${detail.note?.emoji ? detail.note.emoji + ' ' : ''}${notePreview}"\n\n${detail.replyText}`;
        void handleSendMessage(formatted, []);
      }
    };
    window.addEventListener('space:reply-to-note', handleNoteReply);
    return () => window.removeEventListener('space:reply-to-note', handleNoteReply);
  }, [user, activeContext, socket]);

  const sendMediaMessage = async (media: {
    mediaUrl: string;
    mediaType: string;
    text?: string;
    fileName?: string;
    fileSize?: number;
    stickerMaker?: { userId?: string; username?: string };
    durationMs?: number;
    waveform?: number[];
    voiceMessage?: boolean;
  }) => {
    if (!socket || !user) return;
    const payload = JSON.stringify({ text: '', ...media });

    let recipientPubKey = '';
    if (activeContext.type === 'dms' && activeContext.id) {
      if (activeContext.id === user?.userId) {
        recipientPubKey = user?.publicKey || getLocalPublicKey(user.userId) || '';
      } else {
        const cachedKey = dmRecipientKeyCacheRef.current.get(activeContext.id);
        if (cachedKey) recipientPubKey = cachedKey;
        try {
          const res = await fetch(`${API_BASE}/api/auth/user/${activeContext.id}/public-key`, {
            headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
          });
          const data = await res.json();
          if (data.ok && data.publicKey) {
            recipientPubKey = data.publicKey;
            dmRecipientKeyCacheRef.current.set(activeContext.id, data.publicKey);
          }
        } catch (e) { console.error(e) }
      }
    }

    let encryptedContent = payload;
    if (activeContext.type === 'space' && privateKey) {
      let groupKeys: Record<string, string>;
      try {
        const { members, keys, missingMembers } = await getGroupKeyRecipients();
        if (members.length === 0 || missingMembers.length > 0) {
          setGroupKeyStatus('blocked');
          setGroupSecurityMessage(`Media held for privacy. Missing keys: ${missingMembers.map((member: any) => member.displayName || member.username || member.userId).join(', ') || 'group membership is still loading'}.`);
          return;
        }
        groupKeys = keys;
      } catch (error) {
        setGroupKeyStatus('error');
        setGroupSecurityMessage(error instanceof Error ? error.message : 'Could not check group encryption keys.');
        return;
      }
      try {
        encryptedContent = await encryptGroupMessagePayload(payload, groupKeys);
      } catch (e) {
        console.error('Group media encryption failed', e);
        setGroupKeyStatus('error');
        setGroupSecurityMessage('Media encryption failed. Please try again.');
        return;
      }
    } else if (recipientPubKey && (user?.publicKey || getLocalPublicKey(user.userId)) && privateKey) {
      try {
        const senderKey = user?.publicKey || getLocalPublicKey(user.userId)!;
        const dualCipher = await encryptMessagePayload(payload, senderKey, recipientPubKey);
        encryptedContent = JSON.stringify({ e2ee: true, r: dualCipher.ciphertextForRecipient, s: dualCipher.ciphertextForSender });
      } catch (e) {
        console.error('Dual encryption failed, falling back to single encryption:', e);
        const forRecipient = await encryptText(payload, recipientPubKey);
        encryptedContent = forRecipient;
      }
    } else if (recipientPubKey && privateKey) {
      try {
        const forRecipient = await encryptText(payload, recipientPubKey);
        encryptedContent = forRecipient;
      } catch (e) {
        console.error('Single encryption failed:', e);
        encryptedContent = payload;
      }
    } else {
      console.warn('Encryption prerequisites not met:', { hasRecipientKey: !!recipientPubKey, hasSenderKey: !!user?.publicKey, hasPrivateKey: !!privateKey });
    }

    if (!isEncryptedEnvelope(encryptedContent)) {
      console.error('Media message blocked: no recipient encryption key is available');
      return;
    }

    try {
      const roomId = activeContext.type === 'dms' && activeContext.id && user?.userId
        ? [user.userId, activeContext.id].sort().join('_')
        : (activeContext.id || 'dms');

      const clientMsgId = Date.now().toString() + Math.random().toString();
      const newMessage: Message = {
        id: clientMsgId,
        clientMsgId,
        roomId,
        senderId: user?.userId || '',
        senderName: user?.username || 'Unknown',
        content: encryptedContent,
        timestamp: new Date()
      };

      // Mark as uploading for stickers/media
      setUploadingMessages(prev => new Set(prev).add(clientMsgId));

      cacheSentMessageMemory(clientMsgId, payload);
      saveSentMessageToDB(user.userId, clientMsgId, payload);

      setMessages(prev => [...prev, newMessage]);

      try {
        const res = await fetch(`${API_BASE}/api/messages`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('token')}` },
          body: JSON.stringify({ roomId, content: encryptedContent, clientMsgId })
        });
        const data = await res.json();
        if (data.ok && data.message) {
          cacheSentMessageMemory(data.message.id, payload);
          saveSentMessageToDB(user.userId, data.message.id, payload);
        }
      } catch (err) {
        console.error('Failed to post media message', err);
      } finally {
        // Remove from uploading state
        setUploadingMessages(prev => {
          const newSet = new Set(prev);
          newSet.delete(clientMsgId);
          return newSet;
        });
      }
    } catch (e) {
      console.error('Send media failed', e);
    }
  };

  const handleSendVoiceMessage = async (payload: { audioBlob: Blob; audioBase64: string; durationMs: number; waveform: number[] }) => {
    await sendMediaMessage({
      mediaUrl: payload.audioBase64,
      mediaType: 'audio',
      voiceMessage: true,
      durationMs: payload.durationMs,
      waveform: payload.waveform,
      fileName: `voice_${Date.now()}.webm`,
      fileSize: Math.round((payload.audioBase64.length * 3) / 4)
    });
  };

  // Actions
  const handleEditMessage = useCallback(async (message: Message, newText: string) => {
    try {
      if (activeContext.type !== 'dms' || !activeContext.id) return;
      let recipientPubKey = '';
      if (activeContext.id === user?.userId) {
        recipientPubKey = user?.publicKey || getLocalPublicKey(user.userId) || '';
      } else {
        const cachedKey = dmRecipientKeyCacheRef.current.get(activeContext.id);
        if (cachedKey) recipientPubKey = cachedKey;
        try {
          const res = await fetch(`${API_BASE}/api/auth/user/${activeContext.id}/public-key`, {
            headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
          });
          const data = await res.json();
          if (data.ok && data.publicKey) {
            recipientPubKey = data.publicKey;
            dmRecipientKeyCacheRef.current.set(activeContext.id, data.publicKey);
          }
        } catch (e) { console.error(e); }
      }
      if (!recipientPubKey) return;

      const payload = JSON.stringify({ text: newText });
      let encryptedContent = '';
      const senderKey = user?.publicKey || (user?.userId ? getLocalPublicKey(user.userId) : null);
      if (senderKey && privateKey) {
        try {
          const dualCipher = await encryptMessagePayload(payload, senderKey, recipientPubKey);
          encryptedContent = JSON.stringify({ e2ee: true, r: dualCipher.ciphertextForRecipient, s: dualCipher.ciphertextForSender });
        } catch {
          encryptedContent = await encryptText(payload, recipientPubKey);
        }
      } else {
        encryptedContent = await encryptText(payload, recipientPubKey);
      }
      
      const updateRes = await fetch(`${API_BASE}/api/messages/${message.id}`, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('token')}` },
        body: JSON.stringify({ content: encryptedContent })
      });
      const updateData = await updateRes.json();
      if (updateData.ok && user) {
        saveSentMessageToDB(user.userId, message.id, payload);
      }
    } catch (e) { console.error(e); }
  }, [activeContext, user, privateKey]);

  const handleDeleteConfirm = useCallback(async (forEveryone: boolean, targetMsg?: Message) => {
    const msg = targetMsg || deleteMessage;
    if (!msg) return;
    try {
      if (forEveryone) {
        await fetch(`${API_BASE}/api/messages/${msg.id}`, {
          method: 'DELETE',
          headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
        });
        setMessages(prev => prev.filter(m => m.id !== msg.id));
      } else {
        // Local delete for me
        setMessages(prev => prev.filter(m => m.id !== msg.id));
      }
    } catch (e) { console.error(e); }
    setDeleteMessage(null);
  }, [deleteMessage]);

  const handleDeleteMsg = useCallback((msg: Message, bypassConfirm = false) => {
    if (bypassConfirm) {
      void handleDeleteConfirm(true, msg);
    } else {
      setDeleteMessage(msg);
    }
  }, [handleDeleteConfirm]);
  const handleForwardMsg = useCallback((msg: Message, txt: string) => setForwardMessage({ message: msg, text: txt }), []);
  const handleReplyMsg = useCallback((msg: Message, text: string) => setReplyingTo({ message: msg, text }), []);
  const handleImageClick = useCallback((url: string, msg: Message) => setPreviewImage({ url, message: msg }), []);

  const handleReactMessage = useCallback(async (messageId: string, emoji: string) => {
    try {
      const res = await fetch(`${API_BASE}/api/messages/${messageId}/react`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('token')}` },
        body: JSON.stringify({ emoji })
      });
      const data = await res.json();
      if (data.ok) {
        setMessages(prev => prev.map(m => m.id === messageId ? { ...m, reactions: data.reactions } : m));
      }
    } catch (e) {
      console.error('Failed to react to message', e);
    }
  }, []);

  const handleSaveSticker = useCallback((url: string, maker?: { userId?: string; username?: string }) => {
    const saved = JSON.parse(localStorage.getItem('custom-stickers') || '[]');
    const normalized = saved.map((sticker: any) => typeof sticker === 'string' ? { url: sticker } : sticker);
    if (!normalized.some((sticker: any) => sticker.url === url)) {
      normalized.push({ url, makerId: maker?.userId, makerUsername: maker?.username });
      localStorage.setItem('custom-stickers', JSON.stringify(normalized));
      window.dispatchEvent(new Event('saved-stickers-updated'));
    }
  }, []);

  const getSenderAvatar = useCallback((senderId: string) => {
    if (senderId === user?.userId) return user?.avatar;
    if (activeContext.type === 'space') return groupMembers.find(member => member.userId === senderId)?.avatar;
    return friends.find(friend => friend.userId === senderId)?.avatar;
  }, [activeContext.type, friends, groupMembers, user?.avatar, user?.userId]);

  const getSenderBadges = useCallback((senderId: string) => {
    if (senderId === user?.userId) return user?.badges;
    if (activeContext.type === 'space') return groupMembers.find(member => member.userId === senderId)?.badges;
    return friends.find(friend => friend.userId === senderId)?.badges;
  }, [activeContext.type, friends, groupMembers, user?.badges, user?.userId]);

  const getSenderMemberNumber = useCallback((senderId: string) => {
    if (senderId === user?.userId) return user?.memberNumber;
    if (activeContext.type === 'space') return groupMembers.find(member => member.userId === senderId)?.memberNumber;
    return friends.find(friend => friend.userId === senderId)?.memberNumber;
  }, [activeContext.type, friends, groupMembers, user?.memberNumber, user?.userId]);

  const refreshGroupKeys = useCallback(async (announceReady = false) => {
    if (activeContext.type !== 'space' || !activeContext.id) return;
    const groupKeyRequestId = ++groupKeyRequestRef.current;
    setIsRefreshingGroupKeys(true);
    setGroupKeyStatus('checking');
    if (announceReady) {
      setGroupSecurityMessage('Checking encryption keys for all group members...');
    }
    try {
      if (user?.publicKey) {
        const keyResponse = await fetch(`${API_BASE}/api/auth/user/public-key`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('token')}` },
          body: JSON.stringify({ publicKey: user.publicKey })
        });
        const keyData = await keyResponse.json();
        if (!keyResponse.ok || !keyData.ok) throw new Error(keyData.message || 'Could not register your encryption key.');
      }
      if (groupKeyRequestId !== groupKeyRequestRef.current) return;
      const response = await fetch(`${API_BASE}/api/groups/${activeContext.id}`, {
        headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
      });
      const data = await response.json();
      if (!response.ok || !data.ok || !data.group) throw new Error(data.message || 'Could not refresh member keys.');
      if (groupKeyRequestId !== groupKeyRequestRef.current) return;
      {
        const members = data.group.members.map((member: any) => ({
          ...member,
          nickname: data.group.nicknames?.[member.userId] || ''
        }));
        setGroupMembers(members);
        setCurrentUserRole(members.find((member: any) => member.userId === user?.userId)?.role || 'Member');
        setAllowMemberAdds(data.group.allowMemberAdds === true);
        setAllowMemberEditInfo(data.group.allowMemberEditInfo === true);
        setGroupDescription(data.group.description || '');
        
        // Get public keys from members who have them
        const keys: Record<string, string> = {};
        members.forEach((member: any) => {
          if (member.publicKey && member.userId) {
            keys[member.userId] = member.publicKey;
          }
        });
        
        setGroupPublicKeys(keys);
        
        // Update security message based on key availability
        const membersWithoutKeys = members.filter((member: any) => !member.publicKey).length;
        if (membersWithoutKeys === 0) {
          setGroupKeyStatus('ready');
          setGroupSecurityMessage(announceReady ? `Encryption ready. All ${members.length} members have keys.` : '');
        } else {
          const missingNames = members.filter((member: any) => !member.publicKey).map((member: any) => member.displayName || member.username || member.userId);
          setGroupKeyStatus('blocked');
          setGroupSecurityMessage(`Waiting for keys from ${missingNames.join(', ')}. Those members need to sign in once to publish an encryption key.`);
        }
      }
    } catch (e) {
      if (groupKeyRequestId !== groupKeyRequestRef.current) return;
      console.error('Failed to refresh group keys:', e);
      setGroupKeyStatus('error');
      setGroupSecurityMessage(e instanceof Error ? e.message : 'Failed to refresh keys. Please try again.');
    } finally {
      if (groupKeyRequestId === groupKeyRequestRef.current) setIsRefreshingGroupKeys(false);
    }
  }, [activeContext.id, activeContext.type, user?.publicKey, user?.userId]);

  useEffect(() => {
    if (!socket || activeContext.type !== 'space' || !activeContext.id) return;
    const handleMembersUpdated = (event: { groupId: string }) => {
      if (event.groupId === activeContext.id) void refreshGroupKeys(false);
    };
    const handleSettingsUpdated = (event: { groupId: string; allowMemberAdds: boolean; allowMemberEditInfo?: boolean; name?: string; description?: string }) => {
      if (event.groupId !== activeContext.id) return;
      setAllowMemberAdds(event.allowMemberAdds);
      if (event.allowMemberEditInfo !== undefined) setAllowMemberEditInfo(event.allowMemberEditInfo);
      if (event.description !== undefined) setGroupDescription(event.description);
      if (event.name !== undefined && event.name !== activeContext.name) setActiveContext({ ...activeContext, name: event.name });
    };
    socket.on('group:members-updated', handleMembersUpdated);
    socket.on('group:settings-updated', handleSettingsUpdated);
    return () => {
      socket.off('group:members-updated', handleMembersUpdated);
      socket.off('group:settings-updated', handleSettingsUpdated);
    };
  }, [socket, activeContext.id, activeContext.type, refreshGroupKeys]);

  if (!activeContext.id && activeContext.type === 'dms') {
    return (
      <div className="flex-1 flex flex-col items-center justify-center p-6 sm:p-10 text-center relative h-full bg-[var(--app-bg)]">
        <div className="w-12 h-12 rounded-xl bg-[var(--app-surface)] border border-[var(--app-border)] flex items-center justify-center mb-5">
          <MessageCircle className="w-5 h-5 text-[var(--app-accent)]" />
        </div>
        <h2 className="text-xl font-semibold text-[var(--text-primary)] mb-2">Your conversations</h2>
        <p className="text-sm text-[var(--text-secondary)] max-w-md mb-6">
          Choose a recent message or start a conversation with a friend.
        </p>
        {friends.length > 0 ? (
          <div className="w-full max-w-md divide-y divide-[var(--app-border)] border-y border-[var(--app-border)] text-left">
            {friends.slice(0, 4).map(friend => (
              <button key={friend.userId} onClick={() => setActiveContext({ type: 'dms', id: friend.userId })} className="w-full flex items-center gap-3 px-3 py-2.5 hover:bg-[var(--app-surface-hover)]">
                <span className="w-9 h-9 rounded-full bg-[var(--app-accent)]/15 text-[var(--app-accent)] flex items-center justify-center font-semibold overflow-hidden">
                  {friend.avatar ? <img src={friend.avatar} alt="" className="w-full h-full object-cover" /> : friend.username[0].toUpperCase()}
                </span>
                <span className="min-w-0 flex-1">
                  <span className="block truncate text-sm font-medium text-[var(--text-primary)]">{nicknames?.[friend.userId] || friend.displayName || friend.username}</span>
                  <span className="block text-xs text-[var(--text-secondary)]">@{friend.username}</span>
                </span>
                <MessageCircle className="w-4 h-4 text-[var(--text-secondary)]" />
              </button>
            ))}
          </div>
        ) : (
          <p className="text-xs text-[var(--text-secondary)]">Add friends to start a direct message.</p>
        )}
      </div>
    );
  }
  // Key loading gatekeeper - prevent decryption before private key is ready
  if (!isPrivateKeyReady && activeContext.id) {
    const needsPasswordRecovery = Boolean(keyInitializationError && (keyInitializationError.includes('Sign out and sign in') || keyInitializationError.includes('Check your password')));
    return (
      <div className="flex-1 flex flex-col items-center justify-center p-6 text-center relative h-full" aria-live="polite">
        <div className="w-12 h-12 rounded-xl bg-[var(--app-surface)] border border-[var(--app-border)] flex items-center justify-center mb-4">
          <MessageCircle className="w-5 h-5 text-[var(--app-accent)]" />
        </div>
        <h2 className="text-lg font-semibold text-[var(--text-primary)] mb-2">{keyInitializationError ? 'Secure setup needs attention' : 'Setting up encryption'}</h2>
        <p className="text-sm text-[var(--text-secondary)] mb-5 max-w-md">
          {keyInitializationError || 'Loading your device key and confirming its public key with Space.'}
        </p>
        {keyInitializationError && (
          <button
            type="button"
            onClick={async () => {
              if (needsPasswordRecovery) {
                logout();
                return;
              }
              setIsRetryingKeySetup(true);
              await retryKeyInitialization();
              setIsRetryingKeySetup(false);
            }}
            disabled={isRetryingKeySetup}
            className="rounded-md bg-[var(--app-accent)] px-4 py-2 text-sm font-semibold text-[#10201d] disabled:opacity-60"
          >
            {isRetryingKeySetup ? 'Retrying...' : needsPasswordRecovery ? 'Return to sign in' : 'Retry secure setup'}
          </button>
        )}
      </div>
    );
  }

  const isDms = activeContext.type === 'dms';
  const isSavedMessages = isDms && activeContext.id === user?.userId;
  const friend = isDms && !isSavedMessages ? friends.find(f => f.userId === activeContext.id) : null;
  const displayName = friend ? (nicknames?.[friend.userId] || friend.displayName || friend.username) : null;
  const chatTitle = isSavedMessages
    ? 'Saved Messages'
    : isDms
    ? (displayName || 'Conversation')
    : (activeContext.name || spaces?.find(s => s.id === activeContext.id)?.name || 'Space');

  // Check if this is a one-time message conversation
  const isOneTimeMessage = isDms && !isSavedMessages && activeContext.id && 
    localStorage.getItem(`oneTimeMessage_${activeContext.id}`) === 'true';

  const savedStars = savedItems.filter(item => item.kind === 'star');
  const savedPins = savedItems.filter(item => item.kind === 'pin');

  const togglePrivatePin = async (message: Message, text: string) => {
    const existing = privatePinnedIds.has(message.id);
    try {
      if (existing) {
        await removeSavedMessage(message.id, 'pin');
        setPrivatePinnedIds(previous => {
          const next = new Set(previous);
          next.delete(message.id);
          return next;
        });
      } else {
        await saveMessage('pin', { messageId: message.id, preview: text, roomLabel: savedRoomLabel });
        setPrivatePinnedIds(previous => new Set(previous).add(message.id));
      }
      void refreshSavedMessages();
    } catch (caught) {
      console.error('Could not update private pin', caught);
    }
  };

  const toggleStarMessage = async (message: Message, text: string) => {
    const existing = starredIds.has(message.id);
    try {
      if (existing) {
        await removeSavedMessage(message.id, 'star');
        setStarredIds(previous => {
          const next = new Set(previous);
          next.delete(message.id);
          return next;
        });
        setSavedItems(previous => previous.filter(item => !(item.messageId === message.id && item.kind === 'star')));
      } else {
        await saveMessage('star', { messageId: message.id, preview: text, roomLabel: savedRoomLabel });
        setStarredIds(previous => new Set(previous).add(message.id));
      }
      void refreshSavedMessages();
    } catch (caught) {
      console.error('Could not update star', caught);
    }
  };

  const jumpToSavedMessage = async (messageId: string) => {
    setPinsPanelOpen(false);
    setStarsPanelOpen(false);
    const scroll = () => document.getElementById(`message-${messageId}`)?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    if (messages.some(message => message.id === messageId)) {
      requestAnimationFrame(scroll);
      return;
    }
    if (!currentRoomId) return;
    try {
      const response = await fetch(`${API_BASE}/api/messages/${encodeURIComponent(currentRoomId)}?around=${encodeURIComponent(messageId)}`, {
        headers: { Authorization: `Bearer ${localStorage.getItem('token') || ''}` }
      });
      const data = await response.json();
      if (!response.ok || !data.ok) throw new Error(data.message || 'Could not load that message.');
      setMessages(data.messages || []);
      setTimeout(scroll, 220);
    } catch (caught) {
      console.error('Could not jump to saved message', caught);
    }
  };

  return (
    <div className="view-enter h-full w-full min-w-0 max-w-full flex flex-col bg-transparent text-[var(--text-primary)] overflow-hidden font-sans" data-chat-room={activeContext.id || 'saved-messages'}>
      {/* Chat Header */}
      <div className="min-h-16 px-3 sm:px-6 flex items-center justify-between border-b border-[var(--app-border)] bg-[var(--app-panel)] shrink-0 z-20">
        <div className="flex items-center gap-2 sm:gap-3 min-w-0 flex-1 overflow-hidden">
          {isMobile && (
            <button
              type="button"
              onClick={() => setActiveContext({ type: 'dms' })}
              aria-label="Back to conversations"
              className="w-9 h-9 rounded-xl flex items-center justify-center text-[var(--text-secondary)] hover:bg-[var(--app-surface-hover)] hover:text-[var(--text-primary)] active:scale-90 transition-all shrink-0 -ml-1 touch-manipulation"
            >
              <ChevronLeft className="w-6 h-6" />
            </button>
          )}
          <div className="flex items-center gap-3 cursor-pointer hover:opacity-80 transition-opacity min-w-0 flex-1 overflow-hidden" onClick={() => {
            if (isSavedMessages) {
              // Don't open profile for saved messages
            } else if (isDms && friend && onViewProfile) {
              onViewProfile(friend);
            } else if (!isDms) {
              setShowGroupInfoModal(true);
            }
          }}>
            {isSavedMessages ? (
              <div className="w-9 h-9 shrink-0 rounded-full bg-[var(--app-accent)]/20 flex items-center justify-center shadow-sm">
                <MessageCircle className="w-4.5 h-4.5 text-[var(--app-accent)]" />
              </div>
            ) : isDms && friend ? (
              <div className="relative shrink-0">
                <div className="w-9 h-9 rounded-full bg-gradient-to-br from-[var(--app-accent)] to-[var(--app-accent-hover)] flex items-center justify-center text-white text-sm font-bold shadow-sm overflow-hidden">
                  {friend.avatar ? <img src={friend.avatar} alt="" className="w-full h-full object-cover" /> : friend.username[0].toUpperCase()}
                </div>
              </div>
            ) : (
              <div className="w-9 h-9 shrink-0 rounded-full bg-[var(--app-accent)]/20 flex items-center justify-center shadow-sm">
                <Hash className="w-4.5 h-4.5 text-[var(--app-accent)]" />
              </div>
            )}
            <div className="min-w-0 flex-1 overflow-hidden">
              <h2 className="text-[var(--text-primary)] font-semibold text-sm truncate">{chatTitle}</h2>
              <p className="text-[11px] text-[var(--text-secondary)] truncate">{isDms ? 'Direct message · End-to-end encrypted' : `${groupMembers.length} members · End-to-end encrypted`}</p>
            </div>
          </div>
        </div>
        <div className="flex items-center gap-1 shrink-0">
          {activeContext.id && !isSavedMessages && (
            <>
              <button
                type="button"
                onClick={() => {
                  if (call) call.startCall(currentRoomId, 'audio');
                }}
                disabled={Boolean(call?.activeCall)}
                title="Start Voice Call"
                aria-label="Start Voice Call"
                className="w-9 h-9 rounded-lg flex items-center justify-center text-[var(--text-secondary)] hover:bg-[var(--app-surface-hover)] hover:text-emerald-400 transition-colors disabled:opacity-40"
              >
                <Phone className="w-4 h-4" />
              </button>
              <button
                type="button"
                onClick={() => {
                  if (call) call.startCall(currentRoomId, 'video');
                }}
                disabled={Boolean(call?.activeCall)}
                title="Start Video Call"
                aria-label="Start Video Call"
                className="w-9 h-9 rounded-lg flex items-center justify-center text-[var(--text-secondary)] hover:bg-[var(--app-surface-hover)] hover:text-indigo-400 transition-colors disabled:opacity-40"
              >
                <Video className="w-4 h-4" />
              </button>
            </>
          )}
          {!isDms && (
            <button onClick={() => setShowMembersSidebar(value => !value)} title="Members" aria-label="Toggle member list" className={`w-9 h-9 rounded-lg flex items-center justify-center ${showMembersSidebar ? 'bg-[var(--app-surface-hover)] text-[var(--app-accent)]' : 'text-[var(--text-secondary)] hover:bg-[var(--app-surface-hover)] hover:text-[var(--text-primary)]'}`}>
              <Users className="w-4 h-4" />
            </button>
          )}
          {activeContext.id && !isSavedMessages && (
            <button
              type="button"
              onClick={() => {
                const next = !isConversationMuted;
                setIsConversationMuted(next);
                localStorage.setItem(`space_muted_${isDms ? 'dm' : 'group'}_${activeContext.id}`, String(next));
              }}
              title={isConversationMuted ? 'Unmute conversation notifications' : 'Mute conversation notifications'}
              aria-label={isConversationMuted ? 'Unmute conversation notifications' : 'Mute conversation notifications'}
              aria-pressed={isConversationMuted}
              className="w-9 h-9 rounded-lg flex items-center justify-center text-[var(--text-secondary)] hover:bg-[var(--app-surface-hover)] hover:text-[var(--text-primary)]"
            >
              {isConversationMuted ? <BellOff className="w-4 h-4" /> : <Bell className="w-4 h-4" />}
            </button>
          )}
          {activeContext.id && (
            <button
              type="button"
              onClick={() => setPinsPanelOpen(true)}
              title="Private pinned messages"
              aria-label="Open private pinned messages"
              className="relative w-9 h-9 rounded-lg flex items-center justify-center text-[var(--text-secondary)] hover:bg-[var(--app-surface-hover)] hover:text-[var(--app-accent)] transition-colors"
            >
              <Pin className="w-4 h-4" />
              {savedPins.length > 0 && <span className="absolute right-0.5 top-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-[var(--app-accent)] px-1 text-[9px] font-black text-white">{savedPins.length > 9 ? '9+' : savedPins.length}</span>}
            </button>
          )}
          <button
            type="button"
            onClick={() => setStarsPanelOpen(true)}
            title={isSavedMessages ? 'Starred messages folder' : 'Starred in this conversation'}
            aria-label={isSavedMessages ? 'Open starred messages folder' : 'Open starred messages'}
            className="relative w-9 h-9 rounded-lg flex items-center justify-center text-[var(--text-secondary)] hover:bg-[var(--app-surface-hover)] hover:text-amber-300 transition-colors"
          >
            <Star className={`w-4 h-4 ${savedStars.length ? 'fill-current text-amber-300' : ''}`} />
            {savedStars.length > 0 && <span className="absolute right-0.5 top-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-amber-400 px-1 text-[9px] font-black text-black">{savedStars.length > 9 ? '9+' : savedStars.length}</span>}
          </button>
          <button
            onClick={() => setShowWallpaperModal(true)}
            title="Chat wallpaper & background"
            aria-label="Chat wallpaper"
            className="w-9 h-9 rounded-lg flex items-center justify-center text-[var(--text-secondary)] hover:bg-[var(--app-surface-hover)] hover:text-[var(--text-primary)] transition-colors"
          >
            <ImageIcon className="w-4 h-4" />
          </button>
          {isDms && !isSavedMessages && (
            <button
              onClick={() => setShowChatAppearance(true)}
              title="Personalize this conversation"
              aria-label="Personalize this conversation"
              className="w-9 h-9 rounded-lg flex items-center justify-center text-[var(--text-secondary)] hover:bg-[var(--app-surface-hover)] hover:text-[var(--text-primary)] transition-colors"
            >
              <Sliders className="w-4 h-4" />
            </button>
          )}
          <button onClick={() => isDms && friend ? onViewProfile?.(friend) : setShowGroupInfoModal(true)} title={isDms ? 'View profile' : 'Space details'} aria-label={isDms ? 'View profile' : 'Space details'} className="w-9 h-9 rounded-lg flex items-center justify-center text-[var(--text-secondary)] hover:bg-[var(--app-surface-hover)] hover:text-[var(--text-primary)]">
            <Info className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* Active Call Banner */}
      {roomCall && roomCall.status !== 'ended' && (
        <div className="w-full min-w-0 max-w-full overflow-hidden bg-gradient-to-r from-emerald-600/30 via-emerald-500/20 to-emerald-600/30 border-b border-emerald-500/40 px-4 py-2.5 flex items-center justify-between text-xs font-medium text-emerald-200 backdrop-blur-md shrink-0 z-10 shadow-inner">
          <div className="flex items-center gap-2 min-w-0 flex-1 truncate">
            <span className="w-2.5 h-2.5 rounded-full bg-emerald-400 animate-pulse shadow-[0_0_8px_#34d399] shrink-0" />
            <span className="font-bold text-emerald-100 truncate">{roomCall.kind === 'group' ? 'Group Call in Progress' : 'Call in Progress'}</span>
            <span className="text-emerald-300/80 shrink-0">({roomCall.participants?.length || 1} participant{roomCall.participants?.length === 1 ? '' : 's'})</span>
          </div>
          <div className="flex items-center gap-2 shrink-0">
            {call?.activeCall?.id === roomCall.id ? (
              <button
                type="button"
                onClick={() => call?.expandCall()}
                className="px-3 py-1 rounded-lg bg-emerald-500/30 hover:bg-emerald-500/50 text-emerald-100 border border-emerald-400/40 font-bold transition shadow-sm"
              >
                View Call
              </button>
            ) : (
              <button
                type="button"
                onClick={() => call?.joinRoomCall(roomCall.id)}
                className="px-3 py-1 rounded-lg bg-emerald-500 hover:bg-emerald-400 text-slate-900 font-bold transition shadow-md"
              >
                Join Call
              </button>
            )}
          </div>
        </div>
      )}

      {/* One-Time Message Banner */}
      {isOneTimeMessage && (
        <div className="w-full min-w-0 max-w-full overflow-hidden bg-[var(--app-accent)]/10 border-b border-[var(--app-accent)]/30 px-4 py-2 shrink-0">
          <div className="flex items-center gap-2 text-sm min-w-0 truncate">
            <Info className="w-4 h-4 text-[var(--app-accent)] shrink-0" />
            <p className="text-[var(--app-accent)] truncate">
              This is a one-time message conversation. You can send one message every 3 days.
            </p>
          </div>
        </div>
      )}

      {/* Pending Message Request Banner */}
      {pendingMessageRequest && (
        <div className="w-full min-w-0 max-w-full overflow-hidden bg-[var(--app-accent)]/10 border-b border-[var(--app-accent)]/30 px-4 py-3 shrink-0">
          <div className="flex items-center justify-between gap-4 min-w-0 max-w-full">
            <div className="flex items-center gap-2 text-sm min-w-0 flex-1 truncate">
              <MessageCircle className="w-4 h-4 text-[var(--app-accent)] shrink-0" />
              <p className="text-[var(--app-accent)] truncate">
                {pendingMessageRequest.senderId === user?.userId 
                  ? 'You sent a one-time message request. Waiting for response.' 
                  : 'You have a pending one-time message request.'}
              </p>
            </div>
            {pendingMessageRequest.senderId !== user?.userId && (
              <div className="flex gap-2 shrink-0">
                <button
                  onClick={async () => {
                    try {
                      const roomId = [user?.userId, pendingMessageRequest.senderId].sort().join('_');
                      const response = await fetch(`${API_BASE}/api/auth/conversations/${roomId}/decline`, {
                        method: 'POST',
                        headers: {
                          'Content-Type': 'application/json',
                          Authorization: `Bearer ${localStorage.getItem('token')}`
                        },
                        body: JSON.stringify({ blockUser: false })
                      });
                      const data = await response.json();
                      if (data.ok) {
                        setPendingMessageRequest(null);
                        setActiveContext({ type: 'dms', id: undefined });
                      }
                    } catch (e) {
                      console.error('Failed to decline request:', e);
                    }
                  }}
                  className="px-3 py-1.5 bg-red-500 hover:bg-red-600 text-white rounded-lg text-sm font-medium transition-colors"
                >
                  Decline
                </button>
                <button
                  onClick={async () => {
                    try {
                      const response = await fetch(`${API_BASE}/api/auth/messages/request/action`, {
                        method: 'POST',
                        headers: {
                          'Content-Type': 'application/json',
                          Authorization: `Bearer ${localStorage.getItem('token')}`
                        },
                        body: JSON.stringify({ requestId: pendingMessageRequest.id, action: 'accept' })
                      });
                      const data = await response.json();
                      if (!response.ok || !data.ok) throw new Error(data.message || 'Could not accept this request.');
                      setMessageRequestError(null);
                      setPendingMessageRequest(null);
                      const roomId = [user?.userId, pendingMessageRequest.senderId].sort().join('_');
                      fetch(`${API_BASE}/api/messages/${roomId}`, {
                        headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
                      })
                      .then(res => res.json())
                      .then(data => {
                        if (data.ok) setMessages(data.messages);
                      })
                      .catch(console.error);
                    } catch (e) {
                      console.error('Failed to accept request:', e);
                      setMessageRequestError(e instanceof Error ? e.message : 'Could not accept this request.');
                    }
                  }}
                  className="px-3 py-1.5 bg-[var(--app-accent)] hover:bg-[var(--app-accent-hover)] text-white rounded-lg text-sm font-medium transition-colors"
                >
                  Accept
                </button>
              </div>
            )}
            {messageRequestError && <p className="mt-2 text-xs text-red-400">{messageRequestError}</p>}
          </div>
        </div>
      )}

      <div className="flex-1 flex overflow-hidden min-h-0 min-w-0 max-w-full w-full bg-[var(--app-bg)] relative z-10 border-0 border-l border-[var(--app-border)]">
        {/* Chat Wallpaper Background Layer */}
        {activeWallpaper && (
          <div className="absolute inset-0 pointer-events-none overflow-hidden z-0">
            <div 
              className="w-full h-full bg-cover bg-center transition-all duration-300"
              style={{
                backgroundImage: `url(${activeWallpaper.url})`,
                filter: `blur(${activeWallpaper.blur || 0}px)`,
                transform: `scale(${activeWallpaper.zoom || 1}) translate(${activeWallpaper.panX || 0}%, ${activeWallpaper.panY || 0}%)`,
                opacity: 1 - ((activeWallpaper.dim || 0) / 100),
              }}
            />
            {activeWallpaper.texture && (
              <div 
                className="absolute inset-0 bg-repeat opacity-20 pointer-events-none"
                style={{
                  backgroundImage: 'radial-gradient(circle, rgba(255,255,255,0.4) 1px, transparent 1px)',
                  backgroundSize: '16px 16px'
                }}
              />
            )}
          </div>
        )}

        <div className="flex-1 flex flex-col min-w-0 min-h-0 overflow-hidden relative z-10">
          {/* Message Stream */}
          <div ref={messageContainerRef} className={`flex-1 overflow-y-auto overflow-x-hidden min-h-0 min-w-0 max-w-full relative z-0 bg-transparent ${isMobile ? 'px-2 py-3 space-y-1 no-scrollbar' : 'px-4 py-6 space-y-1 custom-scrollbar'}`}>
            {memoizedMessages.map((message) => (
              <MessageItem
                key={message.id}
                message={message}
                customEmojis={customSpaceEmojis}
                isMine={message.senderId === user?.userId}
                painterRole={isDms ? (message.senderId === user?.userId ? 'dm-own-bubble' : 'dm-other-bubble') : (message.senderId === user?.userId ? 'group-own-bubble' : 'group-other-bubble')}
                privateKey={privateKey || null}
                onDelete={handleDeleteMsg}
                onForward={handleForwardMsg}
                onReply={handleReplyMsg}
                onEdit={handleEditMessage}
                onImageClick={handleImageClick}
                onPinPrivate={togglePrivatePin}
                onStar={toggleStarMessage}
                isPrivatePinned={privatePinnedIds.has(message.id)}
                isStarred={starredIds.has(message.id)}
                onReact={handleReactMessage}
                onSaveSticker={handleSaveSticker}
                onUnblockUser={async (targetUserId) => {
                  const response = await fetch(`${API_BASE}/api/auth/friends/unblock`, {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('token')}` },
                    body: JSON.stringify({ targetUserId })
                  });
                  const data = await response.json();
                  if (!response.ok || !data.ok) throw new Error(data.message || 'Could not unblock this user.');
                  window.alert('User unblocked. You are no longer blocked, but you will need to become friends again before sending DMs.');
                }}
                onReportUser={async (targetUserId) => {
                  const response = await fetch(`${API_BASE}/api/v1/reports`, {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('token')}` },
                    body: JSON.stringify({ reportedUserId: targetUserId, reason: 'Unwanted contact', details: 'Reported from a blocked direct message.' })
                  });
                  const data = await response.json();
                  if (!response.ok || !data.ok) throw new Error(data.message || 'Could not submit this report.');
                }}
                senderAvatar={getSenderAvatar(message.senderId)}
                senderBadges={getSenderBadges(message.senderId)}
                senderMemberNumber={getSenderMemberNumber(message.senderId)}
                currentUserId={user?.userId}
                isUploading={uploadingMessages.has(message.id) || uploadingMessages.has(message.clientMsgId || '')}
                onProfileClick={async (userId, username) => {
                  if (onViewProfile) {
                    if (userId === user?.userId) return onViewProfile(user);
                    // Try to find in friends first
                    const f = friends.find(f => f.userId === userId);
                    if (f) return onViewProfile(f);
                    const member = groupMembers.find(groupMember => groupMember.userId === userId);
                    if (member) return onViewProfile(member);
                    // If not in friends, fetch it
                    try {
                      const res = await fetch(`${API_BASE}/api/auth/search?q=${encodeURIComponent(username || message.senderName)}`, { headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }});
                      const data = await res.json();
                      if (data.ok && data.users.length) onViewProfile(data.users[0]);
                    } catch (error) {
                      console.error('Failed to load profile:', error);
                    }
                  }
                }}
              />
            ))}
            {groupSecurityMessage && groupKeyStatus !== 'ready' && activeContext.type === 'space' && (
              <div className={`mx-3 mb-3 rounded-lg border px-3 py-2 text-xs ${groupKeyStatus === 'checking' ? 'border-[var(--app-accent)]/30 bg-[var(--app-accent)]/10 text-[var(--text-primary)]' : 'border-red-500/30 bg-red-500/10 text-red-200'}`} role="status" aria-live="polite">
                <div className="flex items-center justify-between gap-3">
                  <span>{groupSecurityMessage}</span>
                  <button type="button" onClick={() => void refreshGroupKeys(true)} disabled={isRefreshingGroupKeys} className="shrink-0 rounded-md border border-current/30 px-2 py-1 font-semibold hover:bg-white/10 disabled:opacity-50">
                    {isRefreshingGroupKeys ? 'Checking...' : 'Check keys again'}
                  </button>
                </div>
              </div>
            )}
            {memoizedMessages.length === 0 && (
              <div className="min-h-[280px] h-full text-center text-[var(--text-secondary)] flex flex-col items-center justify-center px-6">
                <div className="w-12 h-12 mb-4 rounded-xl bg-[var(--app-surface)] border border-[var(--app-border)] flex items-center justify-center">
                  <MessageCircle className="w-5 h-5 text-[var(--app-accent)]" />
                </div>
                <p className="text-base font-semibold text-[var(--text-primary)]">No messages yet</p>
                <p className="text-sm mt-1">Send an encrypted message to start the conversation.</p>
              </div>
            )}
            <div ref={messagesEndRef} />
      </div>

      {/* Typing Indicator Bar */}
      {Object.keys(memoizedTypingUsers).length > 0 && (
        <div className="px-4 py-1.5 flex items-center gap-2 text-xs text-[var(--text-secondary)] bg-[var(--app-panel)] border-t border-[var(--app-border)]/50">
          <div className="flex gap-1 items-center">
            <span className="w-1.5 h-1.5 bg-[var(--app-accent)] rounded-full animate-bounce" style={{ animationDelay: '0ms' }}></span>
            <span className="w-1.5 h-1.5 bg-[var(--app-accent)] rounded-full animate-bounce" style={{ animationDelay: '150ms' }}></span>
            <span className="w-1.5 h-1.5 bg-[var(--app-accent)] rounded-full animate-bounce" style={{ animationDelay: '300ms' }}></span>
          </div>
          <span className="font-medium truncate">
            {Object.values(memoizedTypingUsers).map(t => t.username).slice(0, 3).join(', ')}
            {Object.keys(memoizedTypingUsers).length > 3 ? ` and ${Object.keys(memoizedTypingUsers).length - 3} others` : ''}
            {' '}
            {Object.keys(memoizedTypingUsers).length === 1 ? 'is typing...' : 'are typing...'}
          </span>
        </div>
      )}

      {/* Input Area */}
      <ChatInput
        onSendMessage={handleSendMessage}
        onSendVoiceMessage={handleSendVoiceMessage}
        showGifPicker={showGifPicker}
        setShowGifPicker={setShowGifPicker}
        onGifSelect={(url) => { console.log('GIF select callback:', url); sendMediaMessage({ mediaUrl: url, mediaType: 'gif' }); setShowGifPicker(false); }}
        onStickerSelect={(sticker) => { sendMediaMessage({ text: sticker.name || sticker.associatedEmoji || 'Sticker', mediaUrl: sticker.url, mediaType: 'sticker', spaceId: sticker.spaceId, spaceName: sticker.spaceName, stickerMaker: { userId: sticker.makerId, username: sticker.makerUsername } } as any); setShowGifPicker(false); }}
        customEmojis={customSpaceEmojis}
        customStickers={customSpaceStickers}
        customAssetsError={customSpaceAssetError}
        stickerMaker={{ userId: user?.userId || '', username: user?.username || '' }}
        disabled={activeContext.type === 'request'}
        replyingTo={replyingTo ? replyingTo.message : null}
        replyingToText={replyingTo ? replyingTo.text : ''}
        setReplyingTo={(val) => setReplyingTo(val ? { message: val, text: '' } : null)}
        socket={socket}
        roomId={activeContext.type === 'dms' && activeContext.id && user?.userId ? [user.userId, activeContext.id].sort().join('_') : activeContext.id || 'dms'}
      />
      </div>

      <AnimatePresence>
        {showMembersSidebar && !isDms && (
          <GroupMemberSidebar
            members={groupMembers}
            currentUserRole={currentUserRole}
            currentUserId={user?.userId || ''}
            onClose={() => setShowMembersSidebar(false)}
            onViewProfile={onViewProfile}
            onKickMember={async (userId) => {
              try {
                const response = await fetch(`${API_BASE}/api/groups/${activeContext.id}/kick`, {
                  method: 'POST',
                  headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('token')}` },
                  body: JSON.stringify({ targetUserId: userId })
                });
                const data = await response.json();
                if (!response.ok || !data.ok) throw new Error(data.message || 'Could not remove this member.');
                setGroupMembers(prev => prev.filter(m => m.userId !== userId));
              } catch (error) {
                throw error instanceof Error ? error : new Error('Could not remove this member.');
              }
            }}
            onUpdateRole={async (userId, newRole) => {
              try {
                const response = await fetch(`${API_BASE}/api/groups/${activeContext.id}/roles`, {
                  method: 'PATCH',
                  headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('token')}` },
                  body: JSON.stringify({ targetUserId: userId, newRole })
                });
                const data = await response.json();
                if (!response.ok || !data.ok) throw new Error(data.message || 'Could not update this member role.');
                setGroupMembers(prev => prev.map(m => {
                  if (m.userId === userId) return { ...m, role: newRole };
                  if (newRole === 'Owner' && m.userId === user?.userId) return { ...m, role: 'Admin' };
                  return m;
                }));
                if (newRole === 'Owner') setCurrentUserRole('Admin');
              } catch (error) {
                throw error instanceof Error ? error : new Error('Could not update this member role.');
              }
            }}
            onSetNickname={async (userId, nickname) => {
              const response = await fetch(`${API_BASE}/api/groups/${activeContext.id}/nickname`, {
                method: 'PATCH',
                headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
                body: JSON.stringify({ targetUserId: userId, nickname })
              });
              const data = await response.json();
              if (!response.ok || !data.ok) throw new Error(data.message || 'Could not save this nickname.');
              setGroupMembers(prev => prev.map(member => member.userId === userId
                ? { ...member, nickname: nickname.trim() }
                : member
              ));
            }}
          />
        )}
      </AnimatePresence>
      </div>

      {/* Modals */}
      <DeleteMessageModal 
        isOpen={!!deleteMessage} 
        onClose={() => setDeleteMessage(null)}
        isMine={deleteMessage?.senderId === user?.userId}
        onConfirm={handleDeleteConfirm}
        messagePreview={deleteMessage ? getSentMessageMemory(deleteMessage.id) || undefined : undefined}
      />
      
      <ForwardMessageModal 
        isOpen={!!forwardMessage}
        onClose={() => setForwardMessage(null)}
        friends={friends}
        messageText={forwardMessage?.text || ''}
      />
      {previewImage && (
        <ImagePreviewModal
          isOpen={true}
          onClose={() => setPreviewImage(null)}
          imageUrl={previewImage.url}
          message={previewImage.message}
          onForward={() => {
            const txt = previewImage.url;
            setForwardMessage({ message: previewImage.message, text: txt });
            setPreviewImage(null);
          }}
          onJumpToMessage={() => {
            document.getElementById(`message-${previewImage.message.id}`)?.scrollIntoView({ behavior: 'smooth', block: 'center' });
            setPreviewImage(null);
          }}
        />
      )}

      <GroupInfoModal
        isOpen={showGroupInfoModal}
        onClose={() => setShowGroupInfoModal(false)}
        groupName={activeContext.name || 'Group Chat'}
        groupDescription={groupDescription}
        groupId={activeContext.id || ''}
        createdBy={groupCreatedBy}
        createdByAvatar={groupCreatedByAvatar}
        createdByUsername={groupCreatedByUsername}
        createdByUserId={groupCreatedBy}
        createdAt={groupCreatedAt}
        memberCount={groupMembers.length}
        currentMemberIds={groupMembers.map(member => member.userId)}
        currentUserRole={currentUserRole}
        allowMemberAdds={allowMemberAdds}
        allowMemberEditInfo={allowMemberEditInfo}
        friends={friends}
        onAddMembers={async (memberIds) => {
          const response = await fetch(`${API_BASE}/api/groups/${activeContext.id}/invite`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('token')}` },
            body: JSON.stringify({ memberIds })
          });
          const data = await response.json();
          if (!response.ok || !data.ok) throw new Error(data.message || 'Could not add friends to this group.');
          await refreshGroupKeys(false);
        }}
        onSetAllowMemberAdds={async (allow) => {
          const response = await fetch(`${API_BASE}/api/groups/${activeContext.id}/settings`, {
            method: 'PATCH',
            headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('token')}` },
            body: JSON.stringify({ allowMemberAdds: allow })
          });
          const data = await response.json();
          if (!response.ok || !data.ok) throw new Error(data.message || 'Could not update group invite permissions.');
          setAllowMemberAdds(data.allowMemberAdds);
        }}
        onSetAllowMemberEditInfo={async (allow) => {
          const response = await fetch(`${API_BASE}/api/groups/${activeContext.id}/settings`, {
            method: 'PATCH',
            headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
            body: JSON.stringify({ allowMemberEditInfo: allow })
          });
          const data = await response.json();
          if (!response.ok || !data.ok) throw new Error(data.message || 'Could not update group permissions.');
          setAllowMemberEditInfo(data.allowMemberEditInfo);
        }}
        onUpdateGroupDetails={async details => {
          const response = await fetch(`${API_BASE}/api/groups/${activeContext.id}/settings`, {
            method: 'PATCH',
            headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
            body: JSON.stringify(details)
          });
          const data = await response.json();
          if (!response.ok || !data.ok) throw new Error(data.message || 'Could not update group details.');
          setGroupDescription(data.description || '');
          setActiveContext({ ...activeContext, name: data.name });
        }}
        onShowMembers={() => setShowMembersSidebar(true)}
        onViewProfile={(userId) => {
          const ownerMember = groupMembers.find(m => m.userId === userId);
          if (ownerMember && onViewProfile) onViewProfile(ownerMember);
        }}
        onLeaveGroup={async () => {
            const response = await fetch(`${API_BASE}/api/groups/${activeContext.id}/leave`, {
              method: 'POST',
              headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('token')}` }
            });
            const data = await response.json();
            if (!response.ok || !data.ok) throw new Error(data.message || 'Could not leave this group.');
            setActiveContext({ type: 'dms' });
        }}
        onReportGroup={async () => {
          if (!groupCreatedBy) return;
          const details = window.prompt(`Describe the group owner's behavior you want to report in ${activeContext.name || 'this group'}:`);
          if (!details?.trim()) return;
          try {
            const response = await fetch(`${API_BASE}/api/v1/reports`, {
              method: 'POST',
              headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('token')}` },
              body: JSON.stringify({
                reportedUserId: groupCreatedBy,
                reason: 'Group owner conduct',
                details: `Group: ${activeContext.name || activeContext.id}\n${details.trim()}`
              })
            });
            const data = await response.json();
            if (!data.ok) throw new Error(data.message || 'Report could not be submitted.');
            setShowGroupInfoModal(false);
            window.alert('Report submitted. Thank you for helping keep Space safe.');
          } catch (error) {
            window.alert(error instanceof Error ? error.message : 'Report could not be submitted.');
          }
        }}
      />

      {/* Chat Wallpaper Cropper Modal */}
      {showChatAppearance && activeContext.id && (
        <div className="fixed inset-0 z-[130] flex items-center justify-center bg-black/60 p-4" onClick={() => setShowChatAppearance(false)}>
          <section
            role="dialog"
            aria-modal="true"
            aria-labelledby="dm-appearance-title"
            className="w-full max-w-md max-h-[85vh] overflow-y-auto space-y-5 rounded-2xl border border-[var(--app-border)] bg-[var(--app-panel)] p-5 text-[var(--text-primary)] shadow-2xl scrollbar-thin scrollbar-thumb-[var(--app-accent)]/50 scrollbar-track-black/20"
            style={{
              scrollbarWidth: 'thin',
              scrollbarColor: 'var(--app-accent) rgba(0,0,0,0.2)'
            }}
            onClick={event => event.stopPropagation()}
          >
            <header className="flex items-start justify-between gap-3">
              <div>
                <h2 id="dm-appearance-title" className="text-base font-bold">This conversation only</h2>
                <p className="mt-1 text-xs text-[var(--text-secondary)]">Customize sound notifications, ringtones, and bubble styles for this conversation.</p>
              </div>
              <button type="button" onClick={() => setShowChatAppearance(false)} aria-label="Close conversation appearance" className="rounded-lg p-2 hover:bg-[var(--app-surface-hover)]">
                <X className="h-4 w-4" />
              </button>
            </header>

            {/* Custom Friend Audio (Chime & Bubbly Y2K Ringtone + Custom Uploads) */}
            {activeContext.type === 'dms' && (
              <div className="space-y-3.5 rounded-xl border border-[var(--app-border)] bg-[var(--app-surface)] p-4">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2">
                    <Volume2 className="h-4 w-4 text-[var(--app-accent)]" />
                    <h3 className="text-sm font-semibold">Custom Friend Audio</h3>
                  </div>
                  <button
                    type="button"
                    onClick={() => setShowUploadAudio(prev => !prev)}
                    className={`inline-flex items-center gap-1.5 text-xs font-bold px-3 py-1.5 rounded-lg border transition-all shadow-xs cursor-pointer ${
                      showUploadAudio 
                        ? 'border-transparent bg-[var(--app-accent)] text-white hover:brightness-110' 
                        : 'border-[var(--app-border)] bg-[var(--app-surface-hover)] text-[var(--text-primary)] hover:border-[var(--app-accent)] hover:text-[var(--app-accent)]'
                    }`}
                  >
                    <Upload className="w-3.5 h-3.5" />
                    {showUploadAudio ? 'Close Upload' : 'Upload Sound / Ringtone'}
                  </button>
                </div>

                <p className="text-xs text-[var(--text-secondary)] leading-relaxed">
                  Assign custom notification chimes or real bubbly Y2K ringtones specifically to this friend.
                </p>

                {/* Upload Panel */}
                {showUploadAudio && (
                  <div className="p-3.5 rounded-xl border border-[var(--app-border)] bg-[var(--app-surface-hover)] backdrop-blur-md space-y-3 animate-in fade-in">
                    <div className="flex items-center justify-between">
                      <span className="text-xs font-bold text-[var(--text-primary)] flex items-center gap-1.5">
                        <Music className="w-3.5 h-3.5 text-[var(--app-accent)]" /> Upload Audio File
                      </span>
                      <span className="text-[10px] text-[var(--text-secondary)]">MP3, WAV, OGG, M4A</span>
                    </div>

                    <div className="flex items-center gap-2">
                      <label className="text-xs font-medium text-[var(--text-secondary)] shrink-0">Type:</label>
                      <button
                        type="button"
                        onClick={() => setUploadAudioType('notification')}
                        className={`px-2.5 py-1 rounded-lg text-xs font-semibold transition-all border ${uploadAudioType === 'notification' ? 'bg-[var(--app-accent)] text-white border-transparent shadow-xs' : 'bg-[var(--app-surface)] text-[var(--text-secondary)] border-[var(--app-border)] hover:text-[var(--text-primary)]'}`}
                      >
                        Notification Chime
                      </button>
                      <button
                        type="button"
                        onClick={() => setUploadAudioType('ringtone')}
                        className={`px-2.5 py-1 rounded-lg text-xs font-semibold transition-all border ${uploadAudioType === 'ringtone' ? 'bg-[var(--app-accent)] text-white border-transparent shadow-xs' : 'bg-[var(--app-surface)] text-[var(--text-secondary)] border-[var(--app-border)] hover:text-[var(--text-primary)]'}`}
                      >
                        Call Ringtone
                      </button>
                    </div>

                    <input
                      type="text"
                      value={uploadAudioName}
                      onChange={e => setUploadAudioName(e.target.value)}
                      placeholder="Give it a name (e.g. My Favorite Song, Cute Chime)..."
                      className="w-full px-3 py-1.5 rounded-lg text-xs bg-[var(--app-surface)] border border-[var(--app-border)] text-[var(--text-primary)] placeholder-[var(--text-secondary)]/60 focus:outline-none focus:border-[var(--app-accent)]"
                    />

                    <div className="flex items-center gap-2">
                      <input
                        ref={audioFileInputRef}
                        type="file"
                        accept="audio/*,.mp3,.wav,.ogg,.m4a,.aac"
                        onChange={handleAudioFileChange}
                        className="hidden"
                      />
                      <button
                        type="button"
                        onClick={() => audioFileInputRef.current?.click()}
                        className="flex-1 py-1.5 rounded-lg border border-transparent bg-[var(--app-accent)] text-white text-xs font-bold hover:brightness-110 transition-all flex items-center justify-center gap-1.5 shadow-md cursor-pointer"
                      >
                        <Upload className="w-3.5 h-3.5" /> Choose Audio File &amp; Save
                      </button>
                    </div>

                    {uploadAudioError && (
                      <p className="text-[11px] text-red-400 font-medium">{uploadAudioError}</p>
                    )}
                  </div>
                )}

                {/* Custom Notification Sound */}
                <div className="space-y-1.5">
                  <label className="block text-xs font-medium text-[var(--text-secondary)]">Message Notification Sound</label>
                  <div className="flex items-center gap-2">
                    <select
                      value={friendSound}
                      onChange={e => {
                        const newSound = e.target.value;
                        setFriendSound(newSound);
                        setFriendCustomSounds(activeContext.id!, newSound, friendRingtone);
                      }}
                      className="flex-1 rounded-lg border border-[var(--border-input)] bg-[var(--bg-input)] px-2.5 py-1.5 text-xs text-[var(--text-input)]"
                    >
                      <optgroup label="Default Notification Sounds">
                        {NOTIFICATION_SOUNDS.map(sound => (
                          <option key={sound.id} value={sound.id}>
                            {sound.name}
                          </option>
                        ))}
                      </optgroup>
                      {customSoundsList.filter(s => s.type === 'notification').length > 0 && (
                        <optgroup label="Your Uploaded Sounds">
                          {customSoundsList.filter(s => s.type === 'notification').map(sound => (
                            <option key={sound.id} value={sound.id}>
                              🎵 {sound.name}
                            </option>
                          ))}
                        </optgroup>
                      )}
                    </select>
                    <button
                      type="button"
                      onClick={() => playNotificationSound(friendSound)}
                      className="rounded-lg border border-[var(--app-border)] bg-[var(--app-panel)] px-2.5 py-1.5 text-xs font-semibold hover:bg-[var(--app-surface-hover)] flex items-center gap-1 shadow-xs shrink-0"
                      title="Preview sound"
                    >
                      <Play className="h-3 w-3" /> Play
                    </button>
                  </div>
                </div>

                {/* Custom Ringtone */}
                <div className="space-y-1.5 pt-2 border-t border-[var(--app-border)]/60">
                  <label className="block text-xs font-medium text-[var(--text-secondary)]">Incoming Call Ringtone</label>
                  <div className="flex items-center gap-2">
                    <select
                      value={friendRingtone}
                      onChange={e => {
                        const newRing = e.target.value;
                        setFriendRingtone(newRing);
                        setFriendCustomSounds(activeContext.id!, friendSound, newRing);
                      }}
                      className="flex-1 rounded-lg border border-[var(--border-input)] bg-[var(--bg-input)] px-2.5 py-1.5 text-xs text-[var(--text-input)]"
                    >
                      <optgroup label="Bubbly Y2K Ringtones">
                        {RINGTONE_OPTIONS.map(ring => (
                          <option key={ring.id} value={ring.id}>
                            {ring.name}
                          </option>
                        ))}
                      </optgroup>
                      {customSoundsList.filter(s => s.type === 'ringtone').length > 0 && (
                        <optgroup label="Your Uploaded Ringtones">
                          {customSoundsList.filter(s => s.type === 'ringtone').map(ring => (
                            <option key={ring.id} value={ring.id}>
                              🎶 {ring.name}
                            </option>
                          ))}
                        </optgroup>
                      )}
                    </select>
                    <button
                      type="button"
                      onClick={() => {
                        if (isPlayingRingtonePreview) {
                          stopRingtone();
                          setIsPlayingRingtonePreview(false);
                        } else {
                          playRingtone(friendRingtone);
                          setIsPlayingRingtonePreview(true);
                          setTimeout(() => setIsPlayingRingtonePreview(false), 3500);
                        }
                      }}
                      className="rounded-lg border border-[var(--app-border)] bg-[var(--app-panel)] px-2.5 py-1.5 text-xs font-semibold hover:bg-[var(--app-surface-hover)] flex items-center gap-1 shadow-xs shrink-0"
                      title="Preview ringtone"
                    >
                      {isPlayingRingtonePreview ? <Square className="h-3 w-3 text-red-400" /> : <Play className="h-3 w-3" />}
                      {isPlayingRingtonePreview ? 'Stop' : 'Play'}
                    </button>
                  </div>
                </div>

                {/* Manage Uploaded Sounds List */}
                {customSoundsList.length > 0 && (
                  <div className="pt-2 border-t border-[var(--app-border)]/60 space-y-1.5">
                    <span className="text-[11px] font-semibold text-[var(--text-secondary)] block">Manage Your Uploads</span>
                    <div className="space-y-1 max-h-28 overflow-y-auto pr-1">
                      {customSoundsList.map(item => (
                        <div key={item.id} className="flex items-center justify-between p-1.5 rounded-lg bg-[var(--app-panel)] border border-[var(--app-border)] text-xs">
                          <span className="truncate max-w-[190px] font-medium text-[var(--text-primary)]">
                            {item.type === 'ringtone' ? '🎶' : '🎵'} {item.name}
                          </span>
                          <div className="flex items-center gap-1">
                            <button
                              type="button"
                              onClick={() => {
                                if (item.type === 'ringtone') {
                                  playRingtone(item.id);
                                  setTimeout(stopRingtone, 3000);
                                } else {
                                  playNotificationSound(item.id);
                                }
                              }}
                              className="p-1 hover:text-[var(--app-accent)]"
                              title="Play"
                            >
                              <Play className="w-3 h-3" />
                            </button>
                            <button
                              type="button"
                              onClick={() => {
                                deleteCustomUserSound(item.id);
                                refreshCustomSounds();
                              }}
                              className="p-1 text-red-400 hover:text-red-300"
                              title="Delete sound"
                            >
                              <Trash2 className="w-3 h-3" />
                            </button>
                          </div>
                        </div>
                      ))}
                    </div>
                  </div>
                )}
              </div>
            )}
            {(['dm-other-bubble', 'dm-own-bubble'] as const).map((role, index) => {
              const style = chatStyles[activeContext.id!]?.[role] || {};
              const label = index === 0 ? 'Their messages' : 'Your messages';
              const fallback = index === 0 ? '#334155' : '#0288d1';
              return (
                <div key={role} className="space-y-3 rounded-xl border border-[var(--app-border)] bg-[var(--app-surface)] p-4">
                  <h3 className="text-sm font-semibold">{label}</h3>
                  <label className="flex items-center justify-between gap-3 text-xs">
                    <span>Bubble color</span>
                    <input
                      type="color"
                      aria-label={`${label} bubble color`}
                      value={style.backgroundColor?.startsWith('#') ? style.backgroundColor : fallback}
                      onChange={event => setChatStyle(activeContext.id!, role, { ...style, backgroundColor: event.target.value, backgroundGradient: '' })}
                      className="h-8 w-10 cursor-pointer rounded border border-[var(--app-border)] bg-transparent"
                    />
                  </label>
                  <label className="flex items-center justify-between gap-3 text-xs">
                    <span>Text color</span>
                    <input
                      type="color"
                      aria-label={`${label} text color`}
                      value={style.textColor?.startsWith('#') ? style.textColor : '#ffffff'}
                      onChange={event => setChatStyle(activeContext.id!, role, { ...style, textColor: event.target.value })}
                      className="h-8 w-10 cursor-pointer rounded border border-[var(--app-border)] bg-transparent"
                    />
                  </label>
                  <label className="flex items-center justify-between gap-3 text-xs">
                    <span>Bubble gradient</span>
                    <select
                      value={style.backgroundGradient || ''}
                      onChange={event => setChatStyle(activeContext.id!, role, { ...style, backgroundGradient: event.target.value, backgroundColor: '' })}
                      className="max-w-48 rounded-lg border border-[var(--border-input)] bg-[var(--bg-input)] px-2 py-1.5 text-xs text-[var(--text-input)]"
                    >
                      <option value="">Solid color</option>
                      <option value="linear-gradient(135deg, #ff7e5f, #feb47b)">Warm sunset</option>
                      <option value="linear-gradient(135deg, #2193b0, #6dd5ed)">Ocean</option>
                      <option value="linear-gradient(135deg, #7f00ff, #e100ff)">Violet</option>
                      <option value="linear-gradient(135deg, var(--app-accent), var(--app-accent-hover))">Current accent</option>
                    </select>
                  </label>
                  <label className="flex items-center gap-3 text-xs">
                    <span className="w-24 shrink-0">Roundness</span>
                    <input
                      type="range"
                      min="0"
                      max="32"
                      value={parseInt(style.borderRadius || '16px', 10)}
                      onChange={event => setChatStyle(activeContext.id!, role, { ...style, borderRadius: `${event.target.value}px` })}
                      className="min-w-0 flex-1 accent-[var(--app-accent)]"
                    />
                    <span className="w-10 text-right text-[var(--text-secondary)]">{parseInt(style.borderRadius || '16px', 10)}px</span>
                  </label>
                </div>
              );
            })}
            <label className="flex items-center justify-between gap-3 text-xs">
              <span>Wallpaper</span>
              <button type="button" onClick={() => { setShowChatAppearance(false); setShowWallpaperModal(true); }} className="rounded-lg bg-[var(--app-accent)] px-3 py-2 font-semibold text-white">
                Customize wallpaper
              </button>
            </label>
            <footer className="flex justify-between border-t border-[var(--app-border)] pt-4">
              <button type="button" onClick={() => clearChatStyles(activeContext.id!)} className="text-xs font-semibold text-rose-500 hover:underline">Reset conversation styles</button>
              <button type="button" onClick={() => setShowChatAppearance(false)} className="rounded-lg bg-[var(--app-surface-hover)] px-4 py-2 text-xs font-semibold">Done</button>
            </footer>
          </section>
        </div>
      )}
      <ImageCropModal
        isOpen={showWallpaperModal}
        onClose={() => setShowWallpaperModal(false)}
        mode="wallpaper"
        initialImage={activeWallpaper?.url || ''}
        targetTitle={`Wallpaper for ${chatTitle}`}
        onApply={(result: CropResult) => {
          if (activeContext.id) {
            setWallpaper(String(activeContext.id), {
              url: result.url,
              zoom: result.zoom,
              panX: result.panX,
              panY: result.panY,
              dim: result.dim || 0,
              blur: result.blur || 0,
              texture: !!result.texture
            });
          }
        }}
      />

      <PinnedPanel
        open={pinsPanelOpen}
        onClose={() => setPinsPanelOpen(false)}
        title="Private pins"
        subtitle={chatTitle}
        mode="pin"
        items={savedPins.map(item => ({
          id: item.id,
          messageId: item.messageId,
          preview: item.preview,
          senderName: item.senderName,
          timestamp: item.createdAt,
          canRemove: true
        }))}
        emptyTitle="No private pins yet"
        emptyText="Pin any message just for yourself. Nobody else can see your private pins."
        onJump={item => void jumpToSavedMessage(item.messageId)}
        onRemove={item => {
          void removeSavedMessage(item.messageId, 'pin').then(() => {
            setPrivatePinnedIds(previous => {
              const next = new Set(previous);
              next.delete(item.messageId);
              return next;
            });
            setSavedItems(previous => previous.filter(entry => !(entry.messageId === item.messageId && entry.kind === 'pin')));
          }).catch(caught => console.error('Could not remove private pin', caught));
        }}
      />

      <PinnedPanel
        open={starsPanelOpen}
        onClose={() => setStarsPanelOpen(false)}
        title={isSavedMessages ? 'Starred Messages' : 'Starred in this conversation'}
        subtitle={isSavedMessages ? 'Saved Messages folder' : chatTitle}
        mode="star"
        items={savedStars.map(item => ({
          id: item.id,
          messageId: item.messageId,
          preview: item.preview,
          senderName: item.senderName,
          timestamp: item.createdAt,
          roomLabel: isSavedMessages ? item.roomLabel : undefined,
          canRemove: true
        }))}
        emptyTitle={isSavedMessages ? 'Your starred folder is empty' : 'No starred messages here'}
        emptyText="Star messages from DMs, groups, and Spaces to collect them in Saved Messages."
        onJump={item => {
          if (isSavedMessages && item.roomLabel) {
            window.dispatchEvent(new CustomEvent('space:open-saved-message', { detail: savedStars.find(entry => entry.messageId === item.messageId) }));
            setStarsPanelOpen(false);
            return;
          }
          void jumpToSavedMessage(item.messageId);
        }}
        onRemove={item => {
          void removeSavedMessage(item.messageId, 'star').then(() => {
            setStarredIds(previous => {
              const next = new Set(previous);
              next.delete(item.messageId);
              return next;
            });
            setSavedItems(previous => previous.filter(entry => !(entry.messageId === item.messageId && entry.kind === 'star')));
          }).catch(caught => console.error('Could not remove star', caught));
        }}
      />
    </div>
  );
}
