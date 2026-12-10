import { useState, useEffect, useCallback } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { API_BASE } from '../config';
import { UserPlus, UserMinus, UserX, Flag, X, Calendar, Link as LinkIcon, MoreVertical, Copy, Check, Users, Hash, Plus, Link2, ShieldCheck, ExternalLink, Edit3, Trash2, Palette, Sliders, Sparkles, Clock, Film, Smile, Image as ImageIcon } from 'lucide-react';
import EmojiPicker, { EmojiStyle, Theme } from 'emoji-picker-react';
import { FloatingNote } from './FloatingNote';
import { useAuth } from '../contexts/AuthContext';
import { UserBadgesList } from './common/ProfileBadge';
import { SpaceModeratorViewModal, type SpaceModerationDetails } from './spaces/SpaceModeratorViewModal';
import { KlipyGifModal } from './common/KlipyGifModal';
import { createPortal } from 'react-dom';
import { SPACE_GRADIENT_PRESETS } from './SettingsModal';

export interface UserNote {
  text?: string;
  emoji?: string;
  customEmoji?: {
    name: string;
    url: string;
    animated?: boolean;
    spaceId?: string;
    spaceName?: string;
  };
  gif?: string;
  duration?: '1hour' | '4hours' | '1day' | 'manual' | 'custom';
  customDurationMinutes?: number;
  createdAt?: string;
  expiresAt?: string;
}

interface UserProfileModalProps {
  selectedProfile: any;
  onClose: () => void;
  onAddFriend: (userId: string) => void;
  onRemoveFriend: (userId: string) => void;
  onBlock: (userId: string) => void;
  onReport: (userId: string) => void;
  onOpenSavedMessages?: () => void;
  isFriend?: boolean;
  onNicknameSaved?: () => void;
  onMessageUser?: (userId: string) => void;
  onSendOneTimeMessage?: (userId: string, username: string) => void;
  canSendOneTimeMessage?: boolean;
  allowOneTimeMessages?: boolean;
  cooldownInfo?: { isOnCooldown: boolean; remainingTime?: number };
}

export function UserProfileModal({
  selectedProfile,
  onClose,
  onAddFriend,
  onRemoveFriend,
  onBlock,
  onReport,
  onOpenSavedMessages,
  isFriend = false,
  onNicknameSaved,
  onMessageUser,
  onSendOneTimeMessage,
  canSendOneTimeMessage = true,
  allowOneTimeMessages = true,
  cooldownInfo = { isOnCooldown: false }
}: UserProfileModalProps) {
  const { user, setUser } = useAuth();

  const [profileData, setProfileData] = useState<any>(selectedProfile);
  const [showMenu, setShowMenu] = useState(false);
  const [copied, setCopied] = useState(false);
  const [userNote, setUserNote] = useState<UserNote | null>(selectedProfile?.note || null);
  const [isEditingNote, setIsEditingNote] = useState(false);
  const [noteInput, setNoteInput] = useState('');
  const [noteEmoji, setNoteEmoji] = useState<string>('');
  const [noteCustomEmoji, setNoteCustomEmoji] = useState<any>(null);
  const [noteGif, setNoteGif] = useState<string>('');
  const [noteDuration, setNoteDuration] = useState<'1hour' | '4hours' | '1day' | 'manual' | 'custom'>('1day');
  const [customValue, setCustomValue] = useState<number>(2);
  const [customUnit, setCustomUnit] = useState<'hours' | 'days'>('hours');
  const [showEmojiPicker, setShowEmojiPicker] = useState(false);
  const [emojiPickerTab, setEmojiPickerTab] = useState<'standard' | 'space'>('standard');
  const [spaceEmojiSearch, setSpaceEmojiSearch] = useState('');
  const [showGifModal, setShowGifModal] = useState(false);
  const [availableCustomEmojis, setAvailableCustomEmojis] = useState<any[]>([]);
  const [isSavingNote, setIsSavingNote] = useState(false);
  const [isEditingProfile, setIsEditingProfile] = useState(false);
  const [editColor1, setEditColor1] = useState(selectedProfile?.themeGradient?.color1 || '#0099ff');
  const [editColor2, setEditColor2] = useState(selectedProfile?.themeGradient?.color2 || '#7928ca');
  const [editAngle, setEditAngle] = useState(selectedProfile?.themeGradient?.angle ?? 135);
  const [editDisplayName, setEditDisplayName] = useState(selectedProfile?.displayName || selectedProfile?.username || '');
  const [editBio, setEditBio] = useState(selectedProfile?.bio || '');
  const [editPronouns, setEditPronouns] = useState(selectedProfile?.pronouns || '');
  const [editBadges, setEditBadges] = useState<any[]>(selectedProfile?.badges || []);
  const [isSavingProfile, setIsSavingProfile] = useState(false);
  const [saveProfileError, setSaveProfileError] = useState<string | null>(null);
  const [activeTab, setActiveTab] = useState<'friends' | 'spaces'>('friends');
  const [mutualFriends, setMutualFriends] = useState<any[]>([]);
  const [mutualSpaces, setMutualSpaces] = useState<any[]>([]);
  const [selectedSpaceRoleIds, setSelectedSpaceRoleIds] = useState<string[]>(selectedProfile?.spaceRoleIds || []);
  const [spaceModerationDetails, setSpaceModerationDetails] = useState<any | null>(null);
  const [showSpaceModeratorView, setShowSpaceModeratorView] = useState(false);
  const [spaceModerationLoading, setSpaceModerationLoading] = useState(false);
  const [spaceModerationError, setSpaceModerationError] = useState<string | null>(null);
  const [isUpdatingSpaceMember, setIsUpdatingSpaceMember] = useState(false);

  useEffect(() => {
    fetch(`${API_BASE}/api/spaces/assets/available`, {
      headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
    })
      .then(res => res.json())
      .then(data => {
        if (data.ok && Array.isArray(data.emojis)) {
          setAvailableCustomEmojis(data.emojis);
        }
      })
      .catch(() => {});
  }, []);

  const loadSpaceModerationDetails = useCallback(async (isActive: () => boolean = () => true) => {
    setSpaceModerationLoading(true);
    setSpaceModerationError(null);
    try {
      const response = await fetch(`${API_BASE}/api/spaces/${selectedProfile.spaceId}/members/${selectedProfile.userId}/moderation`, {
        headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
      });
      const data = await response.json();
      if (!response.ok || !data.ok) throw new Error(data.message || 'Could not load Space member details.');
      if (isActive()) setSpaceModerationDetails(data.member);
    } catch (error) {
      console.error('Failed to load Space member moderation details:', error);
      if (isActive()) setSpaceModerationError(error instanceof Error ? error.message : 'Could not load member details.');
    } finally {
      if (isActive()) setSpaceModerationLoading(false);
    }
  }, [selectedProfile?.spaceId, selectedProfile?.userId]);

  useEffect(() => {
    setProfileData(selectedProfile);
    setUserNote(selectedProfile?.note || null);
    setSelectedSpaceRoleIds(selectedProfile?.spaceRoleIds || []);
    setSpaceModerationDetails(null);
    setSpaceModerationError(null);
    setShowSpaceModeratorView(false);
    setEditColor1(selectedProfile?.themeGradient?.color1 || '#0099ff');
    setEditColor2(selectedProfile?.themeGradient?.color2 || '#7928ca');
    setEditAngle(selectedProfile?.themeGradient?.angle ?? 135);
    setEditDisplayName(selectedProfile?.displayName || selectedProfile?.username || '');
    setEditBio(selectedProfile?.bio || '');
    setEditPronouns(selectedProfile?.pronouns || '');
    setEditBadges(selectedProfile?.badges || []);
    if (selectedProfile?.userId) {
      fetch(`${API_BASE}/api/auth/user/${selectedProfile.userId}/profile`, {
        headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
      })
        .then(res => res.json())
        .then(data => {
          if (data.ok && data.user) {
            setProfileData((prev: any) => ({ ...prev, ...data.user }));
            if (data.user.themeGradient) {
              setEditColor1(data.user.themeGradient.color1 || '#0099ff');
              setEditColor2(data.user.themeGradient.color2 || '#7928ca');
              setEditAngle(data.user.themeGradient.angle ?? 135);
            }
            if (data.user.badges) setEditBadges(data.user.badges);
            if (data.user.displayName) setEditDisplayName(data.user.displayName);
            if (data.user.bio) setEditBio(data.user.bio);
            if (data.user.pronouns) setEditPronouns(data.user.pronouns);
            if (data.user.note) setUserNote(data.user.note);
          }
        })
        .catch(err => console.error('Failed to load fresh user profile:', err));
    }
  }, [selectedProfile]);

  useEffect(() => {
    const permissions = selectedProfile?.spaceModerationPermissions;
    if (!selectedProfile?.spaceId || !selectedProfile?.userId ||
      !(permissions?.manageRoles || permissions?.moderateMembers || permissions?.kickMembers || permissions?.banMembers)) return;
    let active = true;
    void loadSpaceModerationDetails(() => active);
    return () => { active = false; };
  }, [selectedProfile?.spaceId, selectedProfile?.userId, selectedProfile?.spaceModerationPermissions, loadSpaceModerationDetails]);

  const updateSpaceMember = async (action: 'roles' | 'timeout' | 'kick' | 'ban', body?: Record<string, unknown>) => {
    const spaceId = selectedProfile?.spaceId;
    if (!spaceId) return;
    setIsUpdatingSpaceMember(true);
    try {
      const response = await fetch(`${API_BASE}/api/spaces/${spaceId}/members/${selectedProfile.userId}${action === 'roles' ? '/roles' : action === 'timeout' ? '/timeout' : `/${action}`}`, {
        method: action === 'roles' ? 'PUT' : action === 'timeout' ? 'PATCH' : 'POST',
        headers: { Authorization: `Bearer ${localStorage.getItem('token')}`, ...(body ? { 'Content-Type': 'application/json' } : {}) },
        ...(body ? { body: JSON.stringify(body) } : {})
      });
      const data = await response.json();
      if (!response.ok || !data.ok) throw new Error(data.message || `Could not ${action} this member.`);
      if (action === 'roles') {
        setSelectedSpaceRoleIds(data.roleIds);
        setProfileData((previous: any) => ({ ...previous, spaceRoleIds: data.roleIds }));
      }
      if (action === 'timeout') setSpaceModerationDetails((previous: any) => previous ? { ...previous, mutedUntil: data.mutedUntil } : previous);
      if (action === 'kick' || action === 'ban') onClose();
    } catch (error) {
      console.error(`Failed to ${action} Space member:`, error);
      window.alert(error instanceof Error ? error.message : `Could not ${action} this member.`);
    } finally {
      setIsUpdatingSpaceMember(false);
    }
  };

  const handleCopyProfile = () => {
    const profileUrl = `https://space.app/u/${selectedProfile.username}`;
    navigator.clipboard.writeText(profileUrl);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  const handleEditNote = (note: NoteData) => {
    setUserNote(note);
    saveNoteToBackend(note);
  };

  const handleDeleteNote = () => {
    setUserNote(null);
    deleteNoteFromBackend();
  };

  const saveNoteToBackend = async (note: NoteData) => {
    try {
      const response = await fetch(`${API_BASE}/api/auth/user/note`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Authorization': `Bearer ${localStorage.getItem('token')}`
        },
        body: JSON.stringify({
          text: note.text,
          song: note.song,
          gif: note.gif,
          duration: note.duration
        })
      });
      const data = await response.json();
      if (data.ok) {
        console.log('Note saved successfully');
      }
    } catch (error) {
      console.error('Failed to save note:', error);
    }
  };

  const deleteNoteFromBackend = async () => {
    try {
      const response = await fetch(`${API_BASE}/api/auth/user/note`, {
        method: 'DELETE',
        headers: {
          'Authorization': `Bearer ${localStorage.getItem('token')}`
        }
      });
      const data = await response.json();
      if (data.ok) {
        console.log('Note deleted successfully');
      }
    } catch (error) {
      console.error('Failed to delete note:', error);
    }
  };

  const handleSaveInlineNote = async () => {
    const trimmed = noteInput.trim();
    if (!trimmed && !noteEmoji && !noteCustomEmoji && !noteGif) return;

    let customDurationMinutes: number | undefined;
    if (noteDuration === 'custom') {
      const val = Math.max(1, Number(customValue) || 1);
      customDurationMinutes = customUnit === 'days' ? val * 24 * 60 : val * 60;
    }

    setIsSavingNote(true);
    try {
      const response = await fetch(`${API_BASE}/api/auth/user/note`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${localStorage.getItem('token')}`
        },
        body: JSON.stringify({
          text: trimmed,
          emoji: noteEmoji || undefined,
          customEmoji: noteCustomEmoji || undefined,
          gif: noteGif || undefined,
          duration: noteDuration,
          customDurationMinutes
        })
      });
      const data = await response.json();
      if (data.ok && data.note) {
        setProfileData((prev: any) => ({ ...prev, customActivity: trimmed, note: data.note }));
        setUserNote(data.note);
        if (setUser && user) {
          setUser({ ...user, customActivity: trimmed, note: data.note } as any);
        }
      }
      setIsEditingNote(false);
      setShowEmojiPicker(false);
      setShowGifModal(false);
    } catch (err) {
      console.error('Failed to save status note:', err);
    } finally {
      setIsSavingNote(false);
    }
  };

  const handleClearInlineNote = async () => {
    setIsSavingNote(true);
    try {
      await fetch(`${API_BASE}/api/auth/user/note`, {
        method: 'DELETE',
        headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
      });
      setProfileData((prev: any) => ({ ...prev, customActivity: '', note: null }));
      setUserNote(null);
      setNoteInput('');
      setNoteEmoji('');
      setNoteCustomEmoji(null);
      setNoteGif('');
      if (setUser && user) {
        setUser({ ...user, customActivity: '', note: null } as any);
      }
      setIsEditingNote(false);
      setShowEmojiPicker(false);
      setShowGifModal(false);
    } catch (err) {
      console.error('Failed to clear status note:', err);
    } finally {
      setIsSavingNote(false);
    }
  };

  const handleSaveProfileEdit = async () => {
    setIsSavingProfile(true);
    setSaveProfileError(null);
    try {
      const response = await fetch(`${API_BASE}/api/auth/profile`, {
        method: 'PATCH',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${localStorage.getItem('token')}`
        },
        body: JSON.stringify({
          displayName: editDisplayName,
          bio: editBio,
          pronouns: editPronouns,
          themeGradient: { color1: editColor1, color2: editColor2, angle: editAngle },
          badges: editBadges
        })
      });
      const data = await response.json();
      if (!response.ok || !data.ok) throw new Error(data.message || 'Failed to update profile.');
      if (data.user) {
        setProfileData((prev: any) => ({ ...prev, ...data.user }));
        if (setUser && user) {
          setUser({ ...user, ...data.user });
        }
      }
      setIsEditingProfile(false);
    } catch (caught) {
      setSaveProfileError(caught instanceof Error ? caught.message : 'Failed to update profile.');
    } finally {
      setIsSavingProfile(false);
    }
  };

  // Fetch mutual friends and spaces
  useEffect(() => {
    const fetchMutualData = async () => {
      try {
        const [friendsRes, spacesRes] = await Promise.all([
          fetch(`${API_BASE}/api/auth/user/${selectedProfile.userId}/mutual-friends`, {
            headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
          }),
          fetch(`${API_BASE}/api/auth/user/${selectedProfile.userId}/mutual-spaces`, {
            headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
          })
        ]);
        
        const friendsData = await friendsRes.json();
        const spacesData = await spacesRes.json();
        
        if (friendsData.ok) setMutualFriends(friendsData.friends || []);
        if (spacesData.ok) setMutualSpaces(spacesData.spaces || []);
      } catch (error) {
        console.error('Failed to fetch mutual data:', error);
      }
    };

    if (selectedProfile?.userId && user?.userId !== selectedProfile.userId) {
      fetchMutualData();
    }
  }, [selectedProfile, user?.userId]);

  // Fetch user's note on mount
  useEffect(() => {
    const fetchUserNote = async () => {
      try {
        const response = await fetch(`${API_BASE}/api/auth/user/${selectedProfile.userId}/note`, {
          headers: {
            'Authorization': `Bearer ${localStorage.getItem('token')}`
          }
        });
        const data = await response.json();
        if (data.ok && data.note) {
          setUserNote(data.note);
        }
      } catch (error) {
        console.error('Failed to fetch user note:', error);
      }
    };

    if (selectedProfile?.userId) {
      fetchUserNote();
    }
  }, [selectedProfile]);

  if (!selectedProfile) return null;

  const isOwnProfile = user?.userId === selectedProfile.userId;
  const rawStatus = (isOwnProfile ? (user as any)?.status : undefined) || profileData?.status || selectedProfile?.status || 'active';
  const userStatus = rawStatus === 'active' ? 'online' : rawStatus;
  const userBio = selectedProfile.bio || 'No bio yet';
  const userWebsite = selectedProfile.website || '';
  const rawCreated = profileData?.createdAt || selectedProfile?.createdAt || (isOwnProfile ? (user as any)?.createdAt : undefined) || profileData?.joinedAt || selectedProfile?.joinedAt;
  const joinedDate = rawCreated && !isNaN(new Date(rawCreated).getTime())
    ? new Date(rawCreated).toLocaleDateString('en-US', { day: 'numeric', month: 'long', year: 'numeric' })
    : 'Recently';
  const userPronouns = selectedProfile.pronouns || '';
  const spaceRolesForCard = Array.isArray(profileData.spaceAvailableRoles) && Array.isArray(profileData.spaceRoleIds)
    ? profileData.spaceAvailableRoles.filter((role: { id: string }) => profileData.spaceRoleIds.includes(role.id))
    : profileData.spaceRoles || [];

  // Identity Card Dual-Color Gradient (Chosen by profile owner)
  const cardColor1 = isEditingProfile ? editColor1 : (profileData.themeGradient?.color1 || selectedProfile.themeGradient?.color1 || '#0099ff');
  const cardColor2 = isEditingProfile ? editColor2 : (profileData.themeGradient?.color2 || selectedProfile.themeGradient?.color2 || '#7928ca');
  const cardAngle = isEditingProfile ? editAngle : (profileData.themeGradient?.angle ?? selectedProfile.themeGradient?.angle ?? 135);

  // Adaptive buttons, cards, containers and accents that dynamically match the user's custom gradient theme
  const adaptiveButtonStyle: React.CSSProperties = {
    background: `linear-gradient(${cardAngle}deg, ${cardColor1} 0%, ${cardColor2} 100%)`,
    boxShadow: `0 4px 16px ${cardColor1}60, inset 0 1px 0 rgba(255, 255, 255, 0.6), inset 0 -1px 0 rgba(0, 0, 0, 0.25)`,
    border: '1.5px solid rgba(255, 255, 255, 0.45)',
    color: '#ffffff'
  };

  const adaptiveSecondaryButtonStyle: React.CSSProperties = {
    background: `linear-gradient(${cardAngle}deg, ${cardColor1}30 0%, ${cardColor2}45 100%)`,
    boxShadow: `0 2px 10px ${cardColor1}30, inset 0 1px 0 rgba(255, 255, 255, 0.35)`,
    border: `1.5px solid ${cardColor1}70`,
    color: '#ffffff'
  };

  const adaptiveCardBoxStyle: React.CSSProperties = {
    background: `linear-gradient(${cardAngle}deg, ${cardColor1}22 0%, ${cardColor2}32 100%)`,
    border: `1.5px solid ${cardColor1}55`,
    boxShadow: `0 8px 30px ${cardColor1}25, inset 0 1px 0 rgba(255, 255, 255, 0.25)`,
    backdropFilter: 'blur(16px)'
  };

  const adaptiveInnerBoxStyle: React.CSSProperties = {
    background: `linear-gradient(${cardAngle}deg, ${cardColor1}30 0%, ${cardColor2}42 100%)`,
    border: `1px solid ${cardColor1}60`,
    backdropFilter: 'blur(12px)'
  };

  const currentNoteText = profileData?.customActivity || profileData?.note?.text || userNote?.text || '';

  // Banner: custom image/gif if uploaded, or a glossy crystal glass overlay
  const bannerStyle = (profileData.banner || selectedProfile.banner) 
    ? { backgroundImage: `url(${profileData.banner || selectedProfile.banner})`, backgroundSize: 'cover', backgroundPosition: 'center' }
    : { background: 'linear-gradient(180deg, rgba(255,255,255,0.2) 0%, rgba(0,0,0,0.35) 100%)' };

  return createPortal(
    <div className="fixed inset-0 z-[150] flex items-end justify-center bg-black/75 backdrop-blur-md p-0" onClick={onClose}>
      <motion.div
        initial={{ opacity: 0, y: 40 }}
        animate={{ opacity: 1, y: 0 }}
        exit={{ opacity: 0, y: 40 }}
        transition={{ type: 'spring', damping: 28, stiffness: 320 }}
        onClick={(e) => e.stopPropagation()}
        className="w-full h-[92dvh] max-h-[92dvh] rounded-t-3xl shadow-2xl relative border-t border-white/30 overflow-hidden flex flex-col mobile-safe-bottom-bar"
        style={{
          background: `linear-gradient(${cardAngle}deg, ${cardColor1} 0%, ${cardColor2} 100%)`,
          boxShadow: `0 -10px 40px rgba(0, 0, 0, 0.75), inset 0 1px 0 rgba(255, 255, 255, 0.5)`,
        }}
      >
        {/* Frutiger Aero Window Title Bar */}
        <div 
          className="h-10 px-4 flex items-center justify-between border-b border-white/20 select-none shrink-0 z-30"
          style={{
            background: 'linear-gradient(180deg, rgba(255, 255, 255, 0.35) 0%, rgba(255, 255, 255, 0.12) 50%, rgba(0, 0, 0, 0.15) 51%, rgba(255, 255, 255, 0.18) 100%)',
            boxShadow: 'inset 0 1px 0 rgba(255, 255, 255, 0.6)'
          }}
        >
          <div className="flex items-center gap-2.5">
            <div className="flex items-center gap-1.5">
              <span className="w-3 h-3 rounded-full bg-red-400 shadow-sm border border-red-500/40" />
              <span className="w-3 h-3 rounded-full bg-amber-400 shadow-sm border border-amber-500/40" />
              <span className="w-3 h-3 rounded-full bg-emerald-400 shadow-sm border border-emerald-500/40" />
            </div>
            <span 
              className="text-xs font-black tracking-wider uppercase text-white ml-2 drop-shadow-sm"
            >
              SPACE // IDENTITY CARD — @{profileData.username}
            </span>
          </div>

          <button
            onClick={onClose}
            aria-label="Close profile"
            className="w-7 h-7 rounded-full bg-black/30 hover:bg-black/50 text-white flex items-center justify-center transition-colors shadow-xs border border-white/20"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        </div>

        {/* Window Content Body */}
        <div className="flex-1 flex flex-col md:flex-row overflow-hidden min-h-0">
          {/* Left Column: Glass panel on top of the user's custom card gradient */}
          <div 
            className="w-full md:w-[340px] bg-slate-950/45 dark:bg-black/55 backdrop-blur-xl md:border-r border-b md:border-b-0 border-white/15 flex flex-col overflow-y-auto shrink-0 relative max-h-[44%] md:max-h-none text-white"
          >
            {/* Banner with glass reflection */}
            <div className="h-32 w-full relative overflow-hidden shrink-0" style={bannerStyle}>
              <div 
                className="absolute inset-0 pointer-events-none"
                style={{
                  background: 'linear-gradient(180deg, rgba(255,255,255,0.25) 0%, transparent 60%, rgba(0,0,0,0.3) 100%)',
                  boxShadow: 'inset 0 -1px 0 rgba(255,255,255,0.3)'
                }}
              />
            </div>

            {/* Avatar & Y2K Thought Bubble Section */}
            <div className="px-6 py-4">
              <div className="flex flex-col items-start gap-1">
                {/* Y2K Frutiger Aero Glossy Note Bubble */}
                {!isEditingNote && ((userNote?.text || userNote?.emoji || userNote?.customEmoji || userNote?.gif || profileData?.customActivity) || isOwnProfile) && (
                  <div className="relative mb-2 z-20">
                    <button
                      type="button"
                      onClick={() => {
                        if (isOwnProfile) {
                          setNoteInput(userNote?.text || profileData?.customActivity || '');
                          setNoteEmoji(userNote?.emoji || '');
                          setNoteCustomEmoji(userNote?.customEmoji || null);
                          setNoteGif(userNote?.gif || '');
                          setNoteDuration(userNote?.duration || '1day');
                          setIsEditingNote(true);
                        }
                      }}
                      title={isOwnProfile ? "Click to set or change your status note" : undefined}
                      className={`group relative max-w-[290px] text-left px-3.5 py-2 rounded-2xl transition-all select-none ${
                        isOwnProfile ? 'cursor-pointer hover:scale-[1.02] hover:shadow-lg' : 'cursor-default'
                      }`}
                      style={{
                        background: 'linear-gradient(180deg, rgba(255, 255, 255, 0.96) 0%, rgba(225, 245, 255, 0.92) 55%, rgba(190, 230, 255, 0.95) 100%)',
                        border: '1.5px solid rgba(255, 255, 255, 0.9)',
                        boxShadow: `0 4px 15px ${cardColor1}50, inset 0 1px 1px #ffffff`,
                        color: '#0f172a'
                      }}
                    >
                      <div className="flex items-center gap-1.5 min-w-0">
                        {userNote?.customEmoji ? (
                          <img src={userNote.customEmoji.url} alt={userNote.customEmoji.name} className="w-4 h-4 object-contain shrink-0" />
                        ) : userNote?.emoji ? (
                          <span className="text-base shrink-0 leading-none">{userNote.emoji}</span>
                        ) : (
                          <span className="text-xs shrink-0">💭</span>
                        )}
                        <span className="text-xs font-bold truncate">
                          {userNote?.text || profileData?.customActivity || (isOwnProfile ? "Share what's on your mind…" : '')}
                        </span>
                        {isOwnProfile && (
                          <span className="opacity-0 group-hover:opacity-100 transition-opacity text-[11px] text-blue-600 font-bold ml-1">
                            ✎
                          </span>
                        )}
                      </div>
                      {userNote?.gif && (
                        <div className="rounded-xl overflow-hidden max-h-48 w-full mt-1.5 border border-black/10 shadow-xs bg-black/5 flex items-center justify-center">
                          <img src={userNote.gif} alt="Note GIF" className="w-full max-h-48 object-contain rounded-xl" />
                        </div>
                      )}
                      {userNote?.expiresAt && (
                        <span className="text-[9px] text-slate-500 font-medium block mt-0.5">
                          Expires {new Date(userNote.expiresAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
                        </span>
                      )}
                      {/* Tail pointing down toward avatar */}
                      <div 
                        className="absolute -bottom-1.5 left-6 w-3 h-3 rotate-45"
                        style={{
                          background: 'rgba(190, 230, 255, 0.95)',
                          borderRight: '1.5px solid rgba(255, 255, 255, 0.9)',
                          borderBottom: '1.5px solid rgba(255, 255, 255, 0.9)'
                        }}
                      />
                    </button>
                  </div>
                )}

                {/* Inline Note Editor for Profile Owner */}
                {isEditingNote && isOwnProfile && (
                  <div 
                    className="p-3 rounded-2xl shadow-2xl border border-white/70 mb-2 w-full max-w-[310px] animate-in fade-in z-30"
                    style={{
                      background: 'linear-gradient(180deg, rgba(255, 255, 255, 0.98) 0%, rgba(228, 246, 255, 0.95) 100%)',
                      boxShadow: `0 8px 25px ${cardColor1}60`,
                      color: '#0f172a'
                    }}
                  >
                    <div className="flex items-center justify-between mb-2">
                      <span className="text-xs font-bold text-slate-800 flex items-center gap-1.5">
                        <span className="text-sm">💭</span> Set Status Note
                      </span>
                      <button
                        type="button"
                        onClick={() => {
                          setIsEditingNote(false);
                          setShowEmojiPicker(false);
                          setShowGifModal(false);
                        }}
                        className="text-slate-400 hover:text-slate-700 text-xs font-bold p-0.5"
                      >
                        ✕
                      </button>
                    </div>

                    {/* Emoji / GIF Quick Bar */}
                    <div className="flex items-center gap-1.5 mb-2 flex-wrap">
                      <button
                        type="button"
                        onClick={() => setShowEmojiPicker(!showEmojiPicker)}
                        className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-lg text-xs font-semibold border transition-all ${
                          noteEmoji || noteCustomEmoji 
                            ? 'bg-blue-50 border-blue-300 text-blue-700' 
                            : 'bg-white border-slate-200 text-slate-700 hover:bg-slate-50'
                        }`}
                      >
                        {noteCustomEmoji ? (
                          <img src={noteCustomEmoji.url} alt="" className="w-3.5 h-3.5 object-contain" />
                        ) : noteEmoji ? (
                          <span className="leading-none">{noteEmoji}</span>
                        ) : (
                          <Smile size={13} />
                        )}
                        <span>{noteCustomEmoji ? noteCustomEmoji.name : noteEmoji ? 'Emoji' : 'Add Emoji'}</span>
                      </button>

                      {(noteEmoji || noteCustomEmoji) && (
                        <button
                          type="button"
                          onClick={() => { setNoteEmoji(''); setNoteCustomEmoji(null); }}
                          title="Remove emoji"
                          className="text-[10px] text-slate-400 hover:text-red-500 font-bold px-1"
                        >
                          ✕
                        </button>
                      )}

                      <button
                        type="button"
                        onClick={() => setShowGifModal(true)}
                        className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-lg text-xs font-semibold border transition-all ${
                          noteGif 
                            ? 'bg-purple-50 border-purple-300 text-purple-700' 
                            : 'bg-white border-slate-200 text-slate-700 hover:bg-slate-50'
                        }`}
                      >
                        <Film size={13} />
                        <span>{noteGif ? 'GIF Added' : 'Attach GIF'}</span>
                      </button>

                      {noteGif && (
                        <button
                          type="button"
                          onClick={() => setNoteGif('')}
                          title="Remove GIF"
                          className="text-[10px] text-slate-400 hover:text-red-500 font-bold px-1"
                        >
                          ✕
                        </button>
                      )}
                    </div>

                    {/* Emoji Drawer with ALL Standard Emojis & Space Emojis */}
                    {showEmojiPicker && (
                      <div className="mb-2 p-2.5 bg-white/95 backdrop-blur-md rounded-2xl border border-slate-200 shadow-xl max-w-[310px]">
                        {/* Tab Selector */}
                        <div className="flex items-center gap-1 mb-2 bg-slate-100 p-1 rounded-xl">
                          <button
                            type="button"
                            onClick={() => setEmojiPickerTab('standard')}
                            className={`flex-1 py-1 rounded-lg text-xs font-bold transition-all ${
                              emojiPickerTab === 'standard'
                                ? 'bg-white text-slate-900 shadow-xs'
                                : 'text-slate-500 hover:text-slate-800'
                            }`}
                          >
                            All Emojis
                          </button>
                          <button
                            type="button"
                            onClick={() => setEmojiPickerTab('space')}
                            className={`flex-1 py-1 rounded-lg text-xs font-bold transition-all flex items-center justify-center gap-1 ${
                              emojiPickerTab === 'space'
                                ? 'bg-white text-slate-900 shadow-xs'
                                : 'text-slate-500 hover:text-slate-800'
                            }`}
                          >
                            <span>Space Emojis</span>
                            {availableCustomEmojis.length > 0 && (
                              <span className="text-[10px] bg-slate-200 px-1.5 py-0.2 rounded-full font-bold">
                                {availableCustomEmojis.length}
                              </span>
                            )}
                          </button>
                        </div>

                        {/* Tab 1: All Standard Emojis */}
                        {emojiPickerTab === 'standard' && (
                          <div className="overflow-hidden rounded-xl border border-slate-100">
                            <EmojiPicker
                              onEmojiClick={(emojiData) => {
                                setNoteEmoji(emojiData.emoji);
                                setNoteCustomEmoji(null);
                                setShowEmojiPicker(false);
                              }}
                              autoFocusSearch={false}
                              theme={Theme.LIGHT}
                              emojiStyle={EmojiStyle.NATIVE}
                              searchPlaceHolder="Search all emojis..."
                              width="100%"
                              height={260}
                              lazyLoadEmojis={true}
                            />
                          </div>
                        )}

                        {/* Tab 2: Space Emojis */}
                        {emojiPickerTab === 'space' && (
                          <div className="space-y-2">
                            <input
                              type="text"
                              value={spaceEmojiSearch}
                              onChange={(e) => setSpaceEmojiSearch(e.target.value)}
                              placeholder="Search space emojis..."
                              className="w-full px-2.5 py-1.5 bg-slate-100 border border-slate-200 rounded-lg text-xs font-medium text-slate-800 outline-none placeholder:text-slate-400 focus:bg-white"
                            />
                            <div className="flex flex-wrap gap-1 max-h-52 overflow-y-auto custom-scrollbar p-1">
                              {availableCustomEmojis
                                .filter(asset => !spaceEmojiSearch.trim() || asset.name.toLowerCase().includes(spaceEmojiSearch.toLowerCase()) || (asset.spaceName && asset.spaceName.toLowerCase().includes(spaceEmojiSearch.toLowerCase())))
                                .map((asset: any) => (
                                  <button
                                    key={asset.id}
                                    type="button"
                                    onClick={() => {
                                      setNoteCustomEmoji({
                                        name: asset.name,
                                        url: asset.url,
                                        animated: asset.animated
                                      });
                                      setNoteEmoji('');
                                      setShowEmojiPicker(false);
                                    }}
                                    title={`:${asset.name}:`}
                                    className="w-8 h-8 p-1 flex items-center justify-center rounded-lg hover:bg-slate-100 transition-transform hover:scale-125"
                                  >
                                    <img src={asset.url} alt={asset.name} className="w-6 h-6 object-contain pointer-events-none select-none" />
                                  </button>
                                ))}

                              {availableCustomEmojis.length === 0 && (
                                <p className="text-center text-xs text-slate-400 py-6 w-full">
                                  No custom emojis found in your spaces.
                                </p>
                              )}
                            </div>
                          </div>
                        )}
                      </div>
                    )}

                    {/* GIF Preview in editor */}
                    {noteGif && (
                      <div className="relative mb-2 rounded-xl overflow-hidden border border-purple-200 max-h-36 bg-black/5 flex items-center justify-center">
                        <img src={noteGif} alt="Attached GIF" className="w-full max-h-36 object-contain rounded-xl" />
                        <button
                          type="button"
                          onClick={() => setNoteGif('')}
                          className="absolute top-1.5 right-1.5 w-5 h-5 rounded-full bg-black/60 text-white flex items-center justify-center text-xs hover:bg-black"
                        >
                          ✕
                        </button>
                      </div>
                    )}

                    {/* Text Input */}
                    <input
                      type="text"
                      value={noteInput}
                      onChange={e => setNoteInput(e.target.value)}
                      placeholder="What's on your mind?…"
                      maxLength={150}
                      autoFocus
                      onKeyDown={e => {
                        if (e.key === 'Enter') handleSaveInlineNote();
                        if (e.key === 'Escape') setIsEditingNote(false);
                      }}
                      className="w-full px-3 py-1.5 rounded-xl border border-blue-200 bg-white text-xs text-slate-900 outline-none focus:ring-2 focus:ring-blue-400 font-medium mb-2.5"
                    />

                    {/* Duration Picker */}
                    <div className="mb-3 bg-white/70 p-2 rounded-xl border border-blue-100">
                      <div className="text-[10px] font-bold text-slate-600 flex items-center gap-1 mb-1.5">
                        <Clock size={11} /> Clear status after
                      </div>
                      <div className="grid grid-cols-2 gap-1 mb-1.5">
                        {[
                          { id: '1hour', label: '1 Hour' },
                          { id: '4hours', label: '4 Hours' },
                          { id: '1day', label: '24 Hours' },
                          { id: 'manual', label: 'Don\'t clear' }
                        ].map(preset => (
                          <button
                            key={preset.id}
                            type="button"
                            onClick={() => setNoteDuration(preset.id as any)}
                            className={`px-2 py-1 rounded-lg text-[11px] font-semibold border transition-all ${
                              noteDuration === preset.id
                                ? 'bg-blue-500 text-white border-blue-600 shadow-xs'
                                : 'bg-white text-slate-600 border-slate-200 hover:bg-slate-50'
                            }`}
                          >
                            {preset.label}
                          </button>
                        ))}
                      </div>

                      {/* Custom Duration Toggle */}
                      <button
                        type="button"
                        onClick={() => setNoteDuration('custom')}
                        className={`w-full px-2 py-1 rounded-lg text-[11px] font-semibold border transition-all text-center mb-1 ${
                          noteDuration === 'custom'
                            ? 'bg-blue-500 text-white border-blue-600 shadow-xs'
                            : 'bg-white text-slate-600 border-slate-200 hover:bg-slate-50'
                        }`}
                      >
                        Custom duration…
                      </button>

                      {noteDuration === 'custom' && (
                        <div className="flex items-center gap-1.5 mt-1.5 animate-in fade-in">
                          <input
                            type="number"
                            min={1}
                            max={customUnit === 'days' ? 365 : 8760}
                            value={customValue}
                            onChange={e => setCustomValue(Math.max(1, parseInt(e.target.value) || 1))}
                            className="w-16 px-2 py-1 rounded-lg border border-blue-200 bg-white text-xs font-bold text-slate-800 text-center"
                          />
                          <select
                            value={customUnit}
                            onChange={e => setCustomUnit(e.target.value as any)}
                            className="flex-1 px-2 py-1 rounded-lg border border-blue-200 bg-white text-xs font-semibold text-slate-700"
                          >
                            <option value="hours">Hours</option>
                            <option value="days">Days</option>
                          </select>
                        </div>
                      )}
                    </div>

                    {/* Bottom Actions */}
                    <div className="flex items-center justify-between gap-1.5">
                      {(userNote?.text || userNote?.emoji || userNote?.customEmoji || userNote?.gif || profileData?.customActivity) ? (
                        <button
                          type="button"
                          onClick={handleClearInlineNote}
                          className="px-2.5 py-1 rounded-lg text-[11px] font-bold text-red-500 hover:bg-red-50 transition-colors"
                        >
                          Clear
                        </button>
                      ) : <span className="text-[10px] text-slate-400">{noteInput.length}/150</span>}
                      <button
                        type="button"
                        disabled={isSavingNote || (!noteInput.trim() && !noteEmoji && !noteCustomEmoji && !noteGif)}
                        onClick={handleSaveInlineNote}
                        className="px-4 py-1.5 rounded-lg text-xs font-bold text-white bg-gradient-to-r from-blue-500 to-indigo-600 shadow-md hover:brightness-110 transition-all disabled:opacity-50"
                      >
                        {isSavingNote ? 'Saving…' : 'Save'}
                      </button>
                    </div>
                  </div>
                )}

                {/* Avatar */}
                <div className="relative shrink-0">
                  <div className="w-20 h-20 rounded-full bg-slate-900 border-4 border-white/80 overflow-hidden shadow-2xl">
                    {selectedProfile.avatar ? (
                      <img src={selectedProfile.avatar} className="w-full h-full object-cover" />
                    ) : (
                      <div className="w-full h-full bg-gradient-to-br from-cyan-400 to-blue-600 flex items-center justify-center text-white text-2xl font-bold">
                        {selectedProfile.username[0].toUpperCase()}
                      </div>
                    )}
                  </div>
                  <div className={`absolute bottom-1 right-1 w-4 h-4 rounded-full border-2 border-slate-900 z-20 ${
                    userStatus === 'active' || userStatus === 'online' ? 'bg-green-500' : 
                    userStatus === 'inactive' ? 'bg-amber-400' : 
                    userStatus === 'dnd' ? 'bg-red-500' : 'bg-zinc-400'
                  }`} />
                </div>
              </div>

              {/* Identity Info */}
              <div className="mt-4">
                <div className="flex items-center justify-between gap-2 mb-1">
                  <div className="flex items-center gap-2 min-w-0 flex-1">
                    <h2 className="text-xl font-bold text-white truncate drop-shadow-sm">
                      {profileData.displayName || profileData.username}
                    </h2>
                  </div>
                  <div className="shrink-0 flex items-center gap-1.5">
                    <UserBadgesList 
                      badges={profileData.badges} 
                      memberNumber={profileData.memberNumber} 
                      size="lg" 
                    />
                  </div>
                </div>
                <div className="flex items-center gap-2 mb-2 flex-wrap">
                  <p className="text-sm text-white/70">@{profileData.username}</p>
                  {userPronouns && (
                    <span className="px-2 py-0.5 bg-white/15 rounded-full text-xs text-white border border-white/20 font-medium">
                      {userPronouns}
                    </span>
                  )}
                </div>

              {spaceRolesForCard.length > 0 && (
                <section className="mb-4 rounded-xl border border-[var(--app-border)] bg-[var(--app-panel)] p-3">
                  <div className="mb-2 flex items-center justify-between">
                    <p className="flex items-center gap-1.5 text-[10px] font-bold uppercase tracking-wide text-[var(--text-secondary)]">
                      <Hash className="h-3 w-3" /> Roles in {profileData.spaceName || 'this Space'}
                    </p>
                    {profileData.spaceModerationPermissions?.manageRoles && (
                      <button
                        type="button"
                        onClick={() => setShowSpaceModeratorView(true)}
                        className="inline-flex items-center gap-1 rounded-md bg-[var(--app-accent)]/20 px-2 py-0.5 text-[10px] font-bold text-[var(--app-accent)] hover:bg-[var(--app-accent)] hover:text-white transition-all shadow-xs cursor-pointer"
                        title="Manage Roles"
                      >
                        <Plus size={11} /> Manage
                      </button>
                    )}
                  </div>
                  <div className="flex flex-wrap gap-1.5">
                    {spaceRolesForCard.map((role: { id: string; name: string; color: string }) => (
                      <span key={role.id} className="rounded-full border px-2.5 py-1 text-[11px] font-semibold" style={{ color: role.color, borderColor: `${role.color}66`, backgroundColor: `${role.color}18` }}>
                        {role.name}
                      </span>
                    ))}
                  </div>
                </section>
              )}
              {profileData.spaceId && (
                <section className="mb-4 rounded-xl border border-[var(--app-border)] bg-[var(--app-panel)] p-3">
                  <p className="text-[10px] font-bold uppercase tracking-wide text-[var(--text-secondary)]">Space membership</p>
                  <p className="mt-1 text-xs">Joined {profileData.spaceJoinedAt ? new Date(profileData.spaceJoinedAt).toLocaleDateString() : 'date unavailable'}</p>
                </section>
              )}
              {profileData.spaceId && profileData.spaceModerationPermissions && (
                <section className="mb-4 rounded-xl border border-[var(--app-border)] bg-[var(--app-panel)] p-3">
                  <p className="text-[10px] font-bold uppercase tracking-wide text-[var(--text-secondary)]">Space moderation</p>
                  <button type="button" onClick={() => setShowSpaceModeratorView(true)} className="mt-2 rounded-lg border border-[var(--app-border)] px-3 py-2 text-xs font-semibold hover:bg-[var(--app-surface)]">Open moderator view</button>
                </section>
              )}
              {profileData.spaceId && profileData.spaceModerationPermissions && !profileData.spaceModerationPermissions.isOwner && (
                <section className="mb-4 space-y-3 rounded-xl border border-[var(--app-border)] bg-[var(--app-panel)] p-3">
                  <h3 className="text-xs font-bold uppercase tracking-wide">Space moderation</h3>
                  {profileData.spaceModerationPermissions.manageRoles && Array.isArray(profileData.spaceAvailableRoles) && profileData.spaceAvailableRoles.length > 0 && (
                    <div className="space-y-2">
                      <p className="text-[11px] font-semibold text-[var(--text-secondary)]">Assign roles</p>
                      <div className="flex flex-wrap gap-1.5">
                        {profileData.spaceAvailableRoles.map((role: { id: string; name: string; color: string }) => {
                          const checked = selectedSpaceRoleIds.includes(role.id);
                          return <button key={role.id} type="button" role="switch" aria-checked={checked} disabled={isUpdatingSpaceMember} onClick={() => setSelectedSpaceRoleIds(current => checked ? current.filter(id => id !== role.id) : [...current, role.id])} className={`rounded-full border px-2.5 py-1 text-[10px] font-semibold ${checked ? 'bg-[var(--app-surface)]' : 'opacity-65'}`} style={{ color: role.color, borderColor: `${role.color}66` }}>{role.name}</button>;
                        })}
                      </div>
                      <button type="button" disabled={isUpdatingSpaceMember} onClick={() => void updateSpaceMember('roles', { roleIds: selectedSpaceRoleIds })} className="rounded-lg bg-[var(--app-accent)] px-3 py-2 text-xs font-semibold text-white disabled:opacity-50">Save roles</button>
                    </div>
                  )}
                  {profileData.spaceModerationPermissions.moderateMembers && <div>
                    <p className="mb-2 text-[11px] font-semibold text-[var(--text-secondary)]">Timeout</p>
                    <div className="flex flex-wrap gap-1.5">
                      {([['10m', 10], ['1h', 60], ['1d', 1440], ['1w', 10080]] as const).map(([label, durationMinutes]) => <button key={label} type="button" disabled={isUpdatingSpaceMember} onClick={() => void updateSpaceMember('timeout', { durationMinutes })} className="rounded-lg border border-[var(--app-border)] px-2.5 py-1.5 text-[10px] hover:bg-[var(--app-surface)] disabled:opacity-50">{label}</button>)}
                      {spaceModerationDetails?.mutedUntil && <button type="button" disabled={isUpdatingSpaceMember} onClick={() => void updateSpaceMember('timeout', { durationMinutes: 0 })} className="rounded-lg border border-[var(--app-border)] px-2.5 py-1.5 text-[10px] text-[var(--app-accent)]">Remove timeout</button>}
                    </div>
                  </div>}
                  <div className="flex flex-wrap gap-2 border-t border-[var(--app-border)] pt-3">
                    {profileData.spaceModerationPermissions.kickMembers && <button type="button" disabled={isUpdatingSpaceMember} onClick={() => { if (window.confirm(`Remove ${profileData.displayName || profileData.username} from ${profileData.spaceName}?`)) void updateSpaceMember('kick'); }} className="rounded-lg border border-orange-400/30 px-3 py-2 text-xs font-semibold text-orange-300">Kick</button>}
                    {profileData.spaceModerationPermissions.banMembers && <button type="button" disabled={isUpdatingSpaceMember} onClick={() => { if (window.confirm(`Ban ${profileData.displayName || profileData.username} from ${profileData.spaceName}?`)) void updateSpaceMember('ban', { reason: 'Banned by a Space moderator.' }); }} className="rounded-lg border border-red-400/30 px-3 py-2 text-xs font-semibold text-red-300">Ban</button>}
                  </div>
                </section>
              )}

              {/* Action Buttons */}
              <div className="flex gap-2">
                {isOwnProfile ? (
                  <div className="flex gap-2 w-full">
                    <button
                      type="button"
                      onClick={() => {
                        setIsEditingProfile(true);
                        setEditColor1(profileData.themeGradient?.color1 || '#0099ff');
                        setEditColor2(profileData.themeGradient?.color2 || '#7928ca');
                        setEditAngle(profileData.themeGradient?.angle ?? 135);
                        setEditDisplayName(profileData.displayName || profileData.username || '');
                        setEditBio(profileData.bio || '');
                        setEditPronouns(profileData.pronouns || '');
                        setEditBadges(profileData.badges || []);
                      }}
                      className="flex-1 py-2 frutiger-btn text-white rounded-xl text-sm font-bold transition-all hover:brightness-105 active:scale-[0.98] flex items-center justify-center gap-1.5 shadow-md"
                      style={adaptiveButtonStyle}
                    >
                      <Edit3 className="w-4 h-4" />
                      Edit Profile
                    </button>
                    {onOpenSavedMessages && (
                      <button
                        type="button"
                        onClick={() => onOpenSavedMessages()}
                        className="flex-1 py-2 frutiger-btn text-white rounded-xl text-sm font-bold transition-all hover:brightness-105 active:scale-[0.98] shadow-sm"
                        style={adaptiveSecondaryButtonStyle}
                      >
                        Saved Messages
                      </button>
                    )}
                  </div>
                ) : (
                  <>
                    {isFriend ? (
                      <button
                        onClick={() => onMessageUser && onMessageUser(selectedProfile.userId)}
                        className="flex-1 py-2 frutiger-btn text-white rounded text-sm font-bold transition-all hover:brightness-105 active:scale-[0.98]"
                        style={adaptiveButtonStyle}
                      >
                        Message
                      </button>
                    ) : (
                      <>
                        {allowOneTimeMessages && canSendOneTimeMessage ? (
                          <button
                            onClick={() => onSendOneTimeMessage && onSendOneTimeMessage(selectedProfile.userId, selectedProfile.username)}
                            className="flex-1 py-2 frutiger-btn text-white rounded text-sm font-bold transition-all hover:brightness-105 active:scale-[0.98]"
                            style={adaptiveButtonStyle}
                          >
                            Send One-Time Message
                          </button>
                        ) : allowOneTimeMessages ? (
                          <button
                            disabled
                            className="flex-1 py-2 bg-[var(--app-surface)] text-[var(--text-secondary)] rounded text-sm font-medium cursor-not-allowed"
                            title={cooldownInfo.isOnCooldown && cooldownInfo.remainingTime 
                              ? `Cooldown active: ${Math.ceil(cooldownInfo.remainingTime / (1000 * 60 * 60 * 24))} days remaining` 
                              : 'You can send one message every 3 days'}
                          >
                            {cooldownInfo.isOnCooldown && cooldownInfo.remainingTime 
                              ? `Cooldown: ${Math.ceil(cooldownInfo.remainingTime / (1000 * 60 * 60 * 24))}d` 
                              : 'Cooldown Active'}
                          </button>
                        ) : (
                          <button
                            disabled
                            className="flex-1 py-2 bg-[var(--app-surface)] text-[var(--text-secondary)] rounded text-sm font-medium cursor-not-allowed"
                            title="This user has disabled one-time messages"
                          >
                            One-Time Messages Disabled
                          </button>
                        )}
                      </>
                    )}
                    {isFriend ? (
                      <button
                        onClick={() => onRemoveFriend(selectedProfile.userId)}
                        className="px-3 py-2 frutiger-btn frutiger-btn-danger text-white rounded text-sm font-bold transition-all hover:brightness-105"
                      >
                        <UserMinus className="w-4 h-4" />
                      </button>
                    ) : (
                      <button
                        onClick={() => onAddFriend(selectedProfile.userId)}
                        className="px-3 py-2 frutiger-btn text-white rounded text-sm font-bold transition-all hover:brightness-105 active:scale-[0.98]"
                        style={adaptiveButtonStyle}
                      >
                        <UserPlus className="w-4 h-4" />
                      </button>
                    )}
                    <div className="relative">
                      <button
                        onClick={() => setShowMenu(!showMenu)}
                        className="px-3 py-2 frutiger-btn frutiger-btn-secondary text-[var(--text-secondary)] rounded transition-all"
                        title="More options"
                      >
                        <MoreVertical className="w-4 h-4" />
                      </button>

                      {/* Dropdown Menu */}
                      <AnimatePresence>
                        {showMenu && !isOwnProfile && (
                          <motion.div
                            initial={{ opacity: 0, scale: 0.95, y: -6 }}
                            animate={{ opacity: 1, scale: 1, y: 0 }}
                            exit={{ opacity: 0, scale: 0.95, y: -6 }}
                            className="absolute top-full right-0 mt-1.5 bg-[var(--app-panel)]/95 backdrop-blur-xl border border-[var(--app-border)] rounded-xl shadow-2xl p-1.5 z-30 min-w-[200px] space-y-1.5"
                          >
                            <button
                              onClick={() => { handleCopyProfile(); setTimeout(() => setShowMenu(false), 800); }}
                              className="w-full px-3 py-2 flex items-center gap-2.5 text-xs font-bold rounded-lg text-[var(--text-primary)] hover:bg-[var(--app-surface-hover)] transition-all frutiger-btn frutiger-btn-secondary justify-start"
                            >
                              {copied ? <Check className="w-4 h-4 text-green-400" /> : <Copy className="w-4 h-4 text-[var(--app-accent)]" />}
                              {copied ? 'Copied Link!' : 'Copy Profile Link'}
                            </button>
                            <button
                              onClick={() => { onBlock(selectedProfile.userId); setShowMenu(false); }}
                              className="w-full px-3 py-2 flex items-center gap-2.5 text-xs font-bold rounded-lg text-white transition-all frutiger-btn frutiger-btn-danger justify-start"
                            >
                              <UserX className="w-4 h-4" />
                              Block User
                            </button>
                            <button
                              onClick={() => { onReport(selectedProfile.userId); setShowMenu(false); }}
                              className="w-full px-3 py-2 flex items-center gap-2.5 text-xs font-bold rounded-lg text-white transition-all frutiger-btn justify-start"
                              style={{ background: 'linear-gradient(180deg, #ff9800 0%, #e65100 100%)', boxShadow: 'inset 0 1px 0 rgba(255,255,255,0.4), 0 2px 6px rgba(230,81,0,0.35)' }}
                            >
                              <Flag className="w-4 h-4" />
                              Report User
                            </button>
                          </motion.div>
                        )}
                      </AnimatePresence>
                    </div>
                  </>
                )}
              </div>
            </div>

            {/* About Me / Bio Section */}
            <div className="mt-6 pt-6 border-t border-[var(--app-border)]">
              <h3 className="text-xs font-bold text-[var(--text-secondary)] uppercase tracking-wider mb-3">About Me</h3>
              <p className="text-sm text-[var(--text-primary)] whitespace-pre-wrap">{userBio}</p>
              
              {userWebsite && (
                <a href={userWebsite} target="_blank" rel="noopener noreferrer" className="flex items-center gap-2 mt-3 text-sm text-[var(--app-accent)] hover:underline">
                  <LinkIcon className="w-4 h-4" />
                  {userWebsite}
                </a>
              )}
            </div>

            {/* Account Meta */}
            <div className="mt-6 pt-6 border-t border-[var(--app-border)]">
              <div className="flex items-center gap-2 text-sm text-[var(--text-secondary)]">
                <Calendar className="w-4 h-4" />
                <span>Member since {joinedDate}</span>
              </div>
            </div>
          </div>
        </div>

        {/* Right Column: Mutual Friends/Spaces or Own Profile Showcase */}
        {isOwnProfile ? (
          isEditingProfile ? (
            <div className="flex-1 flex flex-col p-6 overflow-y-auto space-y-6 bg-[var(--app-panel)]/60 text-white">
              <div className="flex items-center justify-between border-b border-white/10 pb-4">
                <div>
                  <h3 className="font-bold text-lg text-white flex items-center gap-2">
                    <Edit3 className="w-5 h-5 text-cyan-400" /> Edit Profile &amp; Identity Card
                  </h3>
                  <p className="text-xs text-white/70">
                    Customize your dual gradient colors and manage which badges appear on your profile.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setIsEditingProfile(false)}
                  className="px-3 py-1.5 rounded-lg text-xs font-semibold text-white transition-all shadow-xs" style={adaptiveSecondaryButtonStyle}
                >
                  Cancel
                </button>
              </div>

              {/* 1. Identity Card Dual Gradient */}
              <div className="p-4 rounded-2xl space-y-4 text-white" style={adaptiveCardBoxStyle}>
                <div>
                  <h4 className="text-xs font-bold uppercase tracking-wider text-white/90 flex items-center gap-1.5 mb-1">
                    <Palette className="w-4 h-4 text-cyan-400" /> Double Gradient Colors
                  </h4>
                  <p className="text-xs text-white/60">
                    Your chosen colors style your identity card across Space for all users to see.
                  </p>
                </div>

                {/* Presets */}
                <div>
                  <span className="text-[11px] font-semibold text-white/70 block mb-2">Aesthetic Presets</span>
                  <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
                    {SPACE_GRADIENT_PRESETS.map((preset) => (
                      <button
                        key={preset.name}
                        type="button"
                        onClick={() => {
                          setEditColor1(preset.color1);
                          setEditColor2(preset.color2);
                          setEditAngle(preset.angle);
                        }}
                        className={`p-2 rounded-xl text-left border transition-all flex items-center gap-2 ${
                          editColor1.toLowerCase() === preset.color1.toLowerCase() &&
                          editColor2.toLowerCase() === preset.color2.toLowerCase()
                            ? 'border-cyan-400 ring-2 ring-cyan-400/40 bg-white/10'
                            : 'border-white/10 hover:border-white/30 bg-white/5'
                        }`}
                      >
                        <div
                          className="w-5 h-5 rounded-lg shrink-0 shadow-sm border border-white/30"
                          style={{ background: `linear-gradient(${preset.angle}deg, ${preset.color1}, ${preset.color2})` }}
                        />
                        <span className="text-xs font-semibold text-white truncate">
                          {preset.name}
                        </span>
                      </button>
                    ))}
                  </div>
                </div>

                {/* Pickers */}
                <div className="flex gap-4 pt-2 border-t border-white/10">
                  <div className="flex-1">
                    <label className="block text-xs text-white/70 mb-1">Color 1 (Primary)</label>
                    <div className="flex gap-2">
                      <input
                        type="color"
                        value={editColor1}
                        onChange={e => setEditColor1(e.target.value)}
                        className="w-9 h-9 rounded-lg cursor-pointer border border-white/20 bg-transparent"
                      />
                      <input
                        type="text"
                        value={editColor1}
                        onChange={e => setEditColor1(e.target.value)}
                        className="flex-1 px-3 py-1.5 rounded-lg text-xs font-mono bg-black/40 border border-white/20 text-white"
                      />
                    </div>
                  </div>
                  <div className="flex-1">
                    <label className="block text-xs text-white/70 mb-1">Color 2 (Secondary)</label>
                    <div className="flex gap-2">
                      <input
                        type="color"
                        value={editColor2}
                        onChange={e => setEditColor2(e.target.value)}
                        className="w-9 h-9 rounded-lg cursor-pointer border border-white/20 bg-transparent"
                      />
                      <input
                        type="text"
                        value={editColor2}
                        onChange={e => setEditColor2(e.target.value)}
                        className="flex-1 px-3 py-1.5 rounded-lg text-xs font-mono bg-black/40 border border-white/20 text-white"
                      />
                    </div>
                  </div>
                </div>

                <div>
                  <div className="flex items-center justify-between text-xs text-white/70 mb-1">
                    <span>Gradient Angle</span>
                    <span className="font-mono">{editAngle}°</span>
                  </div>
                  <input
                    type="range"
                    min="0"
                    max="360"
                    value={editAngle}
                    onChange={e => setEditAngle(Number(e.target.value))}
                    className="w-full cursor-pointer h-2 rounded-lg" style={{ accentColor: editColor1 }}
                  />
                </div>
              </div>

              {/* 2. Profile Badges (View and Remove) */}
              <div className="p-4 rounded-2xl space-y-3 text-white" style={adaptiveCardBoxStyle}>
                <div className="flex items-center justify-between">
                  <h4 className="text-xs font-bold uppercase tracking-wider text-white/90 flex items-center gap-1.5">
                    <Sparkles className="w-4 h-4 text-amber-400" /> Your Profile Badges ({editBadges.length})
                  </h4>
                </div>
                <p className="text-xs text-white/60">
                  You can see all of your earned badges here. Click &quot;Remove&quot; on any badge to remove it from displaying on your profile.
                </p>

                {editBadges.length === 0 ? (
                  <p className="text-xs text-white/50 italic py-2">No active badges on your profile.</p>
                ) : (
                  <div className="space-y-2">
                    {editBadges.map((badge: any, index: number) => (
                      <div
                        key={badge.id || badge.name || index}
                        className="flex items-center justify-between p-2.5 rounded-xl bg-white/5 border border-white/10"
                      >
                        <div className="flex items-center gap-2.5 min-w-0">
                          {badge.icon ? (
                            <img src={badge.icon} alt="" className="w-7 h-7 object-contain rounded-md" />
                          ) : (
                            <span className="w-7 h-7 rounded-md bg-amber-400/20 border border-amber-400/40 flex items-center justify-center text-xs font-bold text-amber-300">
                              ★
                            </span>
                          )}
                          <div className="min-w-0">
                            <p className="text-xs font-bold text-white truncate">{badge.name}</p>
                            {badge.description && (
                              <p className="text-[11px] text-white/60 truncate">{badge.description}</p>
                            )}
                          </div>
                        </div>
                        <button
                          type="button"
                          onClick={() => setEditBadges(prev => prev.filter((_, idx) => idx !== index))}
                          className="px-2.5 py-1 rounded-lg bg-red-500/20 hover:bg-red-500/30 border border-red-500/30 text-red-300 text-xs font-semibold flex items-center gap-1 transition-colors"
                          title="Remove badge from profile"
                        >
                          <Trash2 className="w-3.5 h-3.5" /> Remove
                        </button>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              {/* 3. Display Name, Pronouns & Bio */}
              <div className="p-4 rounded-2xl space-y-3 text-white" style={adaptiveCardBoxStyle}>
                <h4 className="text-xs font-bold uppercase tracking-wider text-white/90">
                  Profile Details
                </h4>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div>
                    <label className="block text-xs text-white/70 mb-1">Display Name</label>
                    <input
                      type="text"
                      value={editDisplayName}
                      onChange={e => setEditDisplayName(e.target.value)}
                      className="w-full px-3 py-1.5 rounded-lg text-xs bg-black/40 border border-white/20 text-white"
                    />
                  </div>
                  <div>
                    <label className="block text-xs text-white/70 mb-1">Pronouns</label>
                    <input
                      type="text"
                      value={editPronouns}
                      onChange={e => setEditPronouns(e.target.value)}
                      placeholder="e.g. he/him, they/them"
                      className="w-full px-3 py-1.5 rounded-lg text-xs bg-black/40 border border-white/20 text-white"
                    />
                  </div>
                </div>
                <div>
                  <label className="block text-xs text-white/70 mb-1">Bio / About Me</label>
                  <textarea
                    rows={2}
                    value={editBio}
                    onChange={e => setEditBio(e.target.value)}
                    maxLength={300}
                    className="w-full px-3 py-1.5 rounded-lg text-xs bg-black/40 border border-white/20 text-white resize-none"
                  />
                </div>
              </div>

              {saveProfileError && (
                <div className="p-2.5 rounded-xl bg-red-500/20 border border-red-500/40 text-red-300 text-xs font-medium">
                  {saveProfileError}
                </div>
              )}

              {/* Save & Cancel */}
              <div className="flex items-center justify-end gap-3 pt-2">
                <button
                  type="button"
                  onClick={() => setIsEditingProfile(false)}
                  className="px-4 py-2 rounded-xl text-xs font-bold text-white transition-all shadow-xs" style={adaptiveSecondaryButtonStyle}
                >
                  Cancel
                </button>
                <button
                  type="button"
                  disabled={isSavingProfile}
                  onClick={handleSaveProfileEdit}
                  className="px-5 py-2 rounded-xl text-xs font-bold text-white frutiger-btn flex items-center gap-1.5 shadow-lg disabled:opacity-50"
                  style={adaptiveButtonStyle}
                >
                  {isSavingProfile ? 'Saving…' : 'Save Changes'}
                </button>
              </div>
            </div>
          ) : (
            <div className="flex-1 flex flex-col p-6 overflow-y-auto space-y-5 bg-[var(--app-panel)]/50">
              <div className="p-5 rounded-2xl shadow-md space-y-3 text-white" style={adaptiveCardBoxStyle}>
                <div className="flex items-center justify-between">
                  <div>
                    <h3 className="font-bold text-base text-white">Your Community Identity</h3>
                    <p className="text-xs text-white/70">Member #{profileData.memberNumber || user?.memberNumber || '1'} of the Space Network</p>
                  </div>
                  {((profileData.badges && profileData.badges.length > 0) || (profileData.memberNumber && profileData.memberNumber <= 100)) && (
                    <UserBadgesList 
                      badges={profileData.badges} 
                      memberNumber={profileData.memberNumber} 
                      size="xl" 
                    />
                  )}
                </div>
                <p className="text-xs text-white/70 leading-relaxed">
                  Your badges are proudly displayed on your profile. The OG Badge is exclusive to the first 100 members of Space.
                </p>
              </div>
            </div>
          )
        ) : (
          <div className="flex-1 flex flex-col">
            {/* Navigation Tabs */}
            <div 
              className="h-12 px-6 flex items-center gap-4 border-b shrink-0"
              style={{
                borderColor: `${cardColor1}40`,
                background: `linear-gradient(${cardAngle}deg, ${cardColor1}20 0%, ${cardColor2}30 100%)`,
                boxShadow: 'inset 0 1px 0 rgba(255,255,255,0.3)'
              }}
            >
              <button
                onClick={() => setActiveTab('friends')}
                style={activeTab === 'friends' ? adaptiveButtonStyle : adaptiveSecondaryButtonStyle}
                className={`flex items-center gap-2 px-3 py-1.5 rounded-xl text-xs font-bold transition-all ${
                  activeTab === 'friends' 
                    ? 'frutiger-btn text-white shadow-xs' 
                    : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-[var(--app-surface-hover)]'
                }`}
              >
                <Users className="w-4 h-4" />
                Mutual Friends
                <span className="px-1.5 py-0.5 bg-black/20 rounded-full text-[10px]">({mutualFriends.length})</span>
              </button>
              <button
                onClick={() => setActiveTab('spaces')}
                style={activeTab === 'spaces' ? adaptiveButtonStyle : adaptiveSecondaryButtonStyle}
                className={`flex items-center gap-2 px-3 py-1.5 rounded-xl text-xs font-bold transition-all ${
                  activeTab === 'spaces' 
                    ? 'frutiger-btn text-white shadow-xs' 
                    : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-[var(--app-surface-hover)]'
                }`}
              >
                <Hash className="w-4 h-4" />
                Mutual Spaces
                <span className="px-1.5 py-0.5 bg-black/20 rounded-full text-[10px]">({mutualSpaces.length})</span>
              </button>
            </div>

            {/* Content */}
            <div className="flex-1 overflow-y-auto p-6">
              {activeTab === 'friends' ? (
                <div className="grid grid-cols-2 gap-3">
                  {mutualFriends.map((friend) => (
                    <button
                      key={friend.userId}
                      onClick={() => onMessageUser && onMessageUser(friend.userId)}
                      className="flex items-center gap-3 p-3 rounded-xl border transition-all text-left text-white" style={adaptiveCardBoxStyle}
                    >
                      <div className="relative shrink-0">
                        <div className="w-10 h-10 rounded-full bg-gradient-to-br from-[var(--app-accent)] to-[var(--app-accent-hover)] flex items-center justify-center text-white text-sm font-bold overflow-hidden">
                          {friend.avatar ? <img src={friend.avatar} className="w-full h-full object-cover" /> : friend.username[0].toUpperCase()}
                        </div>
                        <div className={`absolute -bottom-0.5 -right-0.5 w-2.5 h-2.5 rounded-full border-2 border-[var(--app-surface)] ${
                          friend.status === 'active' ? 'bg-green-500' : 
                          friend.status === 'inactive' ? 'bg-amber-400' : 
                          friend.status === 'dnd' ? 'bg-red-500' : 'bg-zinc-400'
                        }`} />
                      </div>
                      <div className="flex-1 min-w-0">
                        <p className="text-sm font-medium text-[var(--text-primary)] truncate">{friend.displayName || friend.username}</p>
                        <p className="text-xs text-[var(--text-secondary)]">
                          {friend.status === 'active' ? 'Online' : friend.status === 'inactive' ? 'Idle' : friend.status === 'dnd' ? 'Do Not Disturb' : 'Offline'}
                        </p>
                      </div>
                    </button>
                  ))}
                  {mutualFriends.length === 0 && (
                    <p className="col-span-2 text-center text-[var(--text-secondary)] text-sm py-8">No mutual friends</p>
                  )}
                </div>
              ) : (
                <div className="space-y-2">
                  {mutualSpaces.map((space) => (
                    <div key={space.id} className="flex items-center gap-3 p-3 rounded-xl border text-white" style={adaptiveCardBoxStyle}>
                      <div className="w-10 h-10 rounded-lg bg-[var(--app-accent)]/20 flex items-center justify-center">
                        <Hash className="w-5 h-5 text-[var(--app-accent)]" />
                      </div>
                      <div className="flex-1">
                        <p className="text-sm font-medium text-[var(--text-primary)]">{space.name}</p>
                        <p className="text-xs text-[var(--text-secondary)]">{space.memberCount || 0} members</p>
                      </div>
                    </div>
                  ))}
                  {mutualSpaces.length === 0 && (
                    <p className="text-center text-[var(--text-secondary)] text-sm py-8">No mutual spaces</p>
                  )}
                </div>
              )}
            </div>
          </div>
        )}
        </div>
      </motion.div>
      {showSpaceModeratorView && <SpaceModeratorViewModal
        displayName={profileData.displayName || profileData.username}
        details={spaceModerationDetails as SpaceModerationDetails | null}
        loading={spaceModerationLoading}
        error={spaceModerationError}
        onRefresh={() => void loadSpaceModerationDetails()}
        onClose={() => setShowSpaceModeratorView(false)}
      />}

      <KlipyGifModal
        isOpen={showGifModal}
        onClose={() => setShowGifModal(false)}
        onSelectGif={(url) => {
          setNoteGif(url);
          setShowGifModal(false);
        }}
        title="Choose Note GIF"
      />
    </div>,
    document.body
  );
}
