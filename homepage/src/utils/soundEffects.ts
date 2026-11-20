// Web Audio API Synthesizer for high-fidelity Y2K / Frutiger Aero notification chimes & ringtones

export type NotificationSoundId = 'crystal' | 'bubble' | 'sparkle' | 'arcade' | 'marimba';
export type RingtoneId = 'aero-bubble' | 'aqua-dreamwave' | 'cyber-euphoria' | 'bubbly-bounce' | 'vintage';

export interface SoundOption {
  id: string;
  name: string;
}

export const NOTIFICATION_SOUNDS: SoundOption[] = [
  { id: 'crystal', name: 'Crystal Chime' },
  { id: 'bubble', name: 'Bubble Pop' },
  { id: 'sparkle', name: 'Digital Sparkle' },
  { id: 'arcade', name: 'Arcade Ping' },
  { id: 'marimba', name: 'Marimba Echo' }
];

export const RINGTONE_OPTIONS: SoundOption[] = [
  { id: 'aero-bubble', name: 'Frutiger Bubble Melody' },
  { id: 'aqua-dreamwave', name: 'Aqua Dreamwave' },
  { id: 'cyber-euphoria', name: 'Cyber Euphoria' },
  { id: 'bubbly-bounce', name: 'Bubbly Bounce' },
  { id: 'vintage', name: 'Vintage Bell' }
];

export interface CustomUploadedSound {
  id: string;
  name: string;
  type: 'notification' | 'ringtone';
  dataUrl: string;
  createdAt: number;
}

const CUSTOM_SOUNDS_KEY = 'space_custom_user_sounds';

export function getCustomUserSounds(): CustomUploadedSound[] {
  try {
    const raw = localStorage.getItem(CUSTOM_SOUNDS_KEY);
    return raw ? JSON.parse(raw) : [];
  } catch {
    return [];
  }
}

export function saveCustomUserSound(name: string, type: 'notification' | 'ringtone', dataUrl: string): CustomUploadedSound {
  const sounds = getCustomUserSounds();
  const newSound: CustomUploadedSound = {
    id: `custom_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
    name: name.trim() || (type === 'ringtone' ? 'Custom Ringtone' : 'Custom Sound'),
    type,
    dataUrl,
    createdAt: Date.now()
  };
  sounds.unshift(newSound);
  try {
    localStorage.setItem(CUSTOM_SOUNDS_KEY, JSON.stringify(sounds));
  } catch (err) {
    console.warn('Could not save sound to localStorage:', err);
  }
  return newSound;
}

export function deleteCustomUserSound(id: string): void {
  const sounds = getCustomUserSounds().filter(s => s.id !== id);
  try {
    localStorage.setItem(CUSTOM_SOUNDS_KEY, JSON.stringify(sounds));
  } catch {}
}

let audioCtx: AudioContext | null = null;
let activeAudioElement: HTMLAudioElement | null = null;
let activeRingtoneStop: (() => void) | null = null;

function getAudioContext(): AudioContext {
  if (!audioCtx || audioCtx.state === 'closed') {
    const AudioCtxClass = window.AudioContext || (window as any).webkitAudioContext;
    audioCtx = new AudioCtxClass();
  }
  if (audioCtx.state === 'suspended') {
    void audioCtx.resume();
  }
  return audioCtx;
}

/**
 * Synthesizes and plays a notification sound cleanly via Web Audio API or custom uploaded audio.
 */
export function playNotificationSound(soundId: string = 'crystal'): void {
  try {
    // If it's a custom uploaded sound
    if (soundId.startsWith('custom_')) {
      const custom = getCustomUserSounds().find(s => s.id === soundId);
      if (custom && custom.dataUrl) {
        const audio = new Audio(custom.dataUrl);
        void audio.play().catch(e => console.warn('Custom notification playback failed:', e));
        return;
      }
    }

    const ctx = getAudioContext();
    const now = ctx.currentTime;

    switch (soundId) {
      case 'bubble': {
        // Resonant aquatic bubble pop
        const osc = ctx.createOscillator();
        const gain = ctx.createGain();
        osc.type = 'sine';
        osc.frequency.setValueAtTime(280, now);
        osc.frequency.exponentialRampToValueAtTime(950, now + 0.09);
        gain.gain.setValueAtTime(0.45, now);
        gain.gain.exponentialRampToValueAtTime(0.001, now + 0.2);
        osc.connect(gain);
        gain.connect(ctx.destination);
        osc.start(now);
        osc.stop(now + 0.21);
        break;
      }

      case 'sparkle': {
        // Y2K digital sparkle: rapid 4-note ascending crystal arpeggio
        const notes = [659.25, 880, 1174.66, 1760]; // E5, A5, D6, A6
        notes.forEach((freq, idx) => {
          const osc = ctx.createOscillator();
          const gain = ctx.createGain();
          const noteTime = now + idx * 0.045;
          osc.type = 'triangle';
          osc.frequency.setValueAtTime(freq, noteTime);
          gain.gain.setValueAtTime(0.28, noteTime);
          gain.gain.exponentialRampToValueAtTime(0.001, noteTime + 0.24);
          osc.connect(gain);
          gain.connect(ctx.destination);
          osc.start(noteTime);
          osc.stop(noteTime + 0.25);
        });
        break;
      }

      case 'arcade': {
        // 8-bit retro arcade blip
        const osc = ctx.createOscillator();
        const gain = ctx.createGain();
        osc.type = 'square';
        osc.frequency.setValueAtTime(440, now);
        osc.frequency.setValueAtTime(880, now + 0.06);
        gain.gain.setValueAtTime(0.18, now);
        gain.gain.exponentialRampToValueAtTime(0.001, now + 0.15);
        osc.connect(gain);
        gain.connect(ctx.destination);
        osc.start(now);
        osc.stop(now + 0.16);
        break;
      }

      case 'marimba': {
        // Warm organic double knock
        [0, 0.08].forEach((delay, i) => {
          const osc = ctx.createOscillator();
          const gain = ctx.createGain();
          const t = now + delay;
          osc.type = 'sine';
          osc.frequency.setValueAtTime(i === 0 ? 523.25 : 659.25, t); // C5 -> E5
          gain.gain.setValueAtTime(0.35, t);
          gain.gain.exponentialRampToValueAtTime(0.001, t + 0.25);
          osc.connect(gain);
          gain.connect(ctx.destination);
          osc.start(t);
          osc.stop(t + 0.26);
        });
        break;
      }

      case 'crystal':
      default: {
        // Frutiger Aero double bell chime (587Hz -> 880Hz) with rich shimmer
        const chime = (freq: number, start: number, dur: number) => {
          const osc1 = ctx.createOscillator();
          const osc2 = ctx.createOscillator();
          const gain = ctx.createGain();

          osc1.type = 'sine';
          osc1.frequency.setValueAtTime(freq, start);

          // Subtle overtone for glassiness
          osc2.type = 'triangle';
          osc2.frequency.setValueAtTime(freq * 2.75, start);

          gain.gain.setValueAtTime(0.32, start);
          gain.gain.exponentialRampToValueAtTime(0.001, start + dur);

          osc1.connect(gain);
          osc2.connect(gain);
          gain.connect(ctx.destination);

          osc1.start(start);
          osc2.start(start);
          osc1.stop(start + dur);
          osc2.stop(start + dur);
        };

        chime(587.33, now, 0.35);        // D5
        chime(880.00, now + 0.12, 0.55); // A5
        break;
      }
    }
  } catch (err) {
    console.warn('Web Audio playback failed:', err);
  }
}

export function stopRingtone(): void {
  if (activeAudioElement) {
    try {
      activeAudioElement.pause();
      activeAudioElement.currentTime = 0;
    } catch {}
    activeAudioElement = null;
  }
  if (activeRingtoneStop) {
    activeRingtoneStop();
    activeRingtoneStop = null;
  }
}

/**
 * Plays a loopable real bubbly Y2K ringtone or custom uploaded audio. Returns a stop function.
 */
export function playRingtone(ringtoneId: string = 'aero-bubble'): () => void {
  stopRingtone();

  // If it's a custom uploaded sound
  if (ringtoneId.startsWith('custom_')) {
    const custom = getCustomUserSounds().find(s => s.id === ringtoneId);
    if (custom && custom.dataUrl) {
      try {
        const audio = new Audio(custom.dataUrl);
        audio.loop = true;
        activeAudioElement = audio;
        void audio.play().catch(e => console.warn('Custom ringtone playback failed:', e));
        const stopCustom = () => {
          try {
            audio.pause();
            audio.currentTime = 0;
          } catch {}
          if (activeAudioElement === audio) activeAudioElement = null;
        };
        activeRingtoneStop = stopCustom;
        return stopCustom;
      } catch (err) {
        console.warn('Failed to play custom ringtone audio:', err);
      }
    }
  }

  let isPlaying = true;
  let intervalId: any = null;

  const playBeat = () => {
    if (!isPlaying) return;
    try {
      const ctx = getAudioContext();
      const now = ctx.currentTime;

      // Helper for musical bells
      const playTone = (freq: number, start: number, dur: number = 0.35, gainLevel: number = 0.22, type: OscillatorType = 'sine') => {
        const osc = ctx.createOscillator();
        const gain = ctx.createGain();
        osc.type = type;
        osc.frequency.setValueAtTime(freq, start);
        gain.gain.setValueAtTime(gainLevel, start);
        gain.gain.exponentialRampToValueAtTime(0.0001, start + dur);
        osc.connect(gain);
        gain.connect(ctx.destination);
        osc.start(start);
        osc.stop(start + dur);
      };

      // Helper for squishy bubbly water-pop
      const playBubble = (startFreq: number, endFreq: number, start: number, dur: number = 0.12) => {
        const osc = ctx.createOscillator();
        const gain = ctx.createGain();
        osc.type = 'sine';
        osc.frequency.setValueAtTime(startFreq, start);
        osc.frequency.exponentialRampToValueAtTime(endFreq, start + dur * 0.7);
        gain.gain.setValueAtTime(0.35, start);
        gain.gain.exponentialRampToValueAtTime(0.0001, start + dur);
        osc.connect(gain);
        gain.connect(ctx.destination);
        osc.start(start);
        osc.stop(start + dur);
      };

      switch (ringtoneId) {
        case 'aqua-dreamwave': {
          // Ethereal aquatic synth chime loop with marimba echoes
          const notes = [739.99, 880, 1108.73, 1318.51, 1108.73, 880]; // F#5, A5, C#6, E6, C#6, A5
          notes.forEach((freq, idx) => {
            const t = now + idx * 0.16;
            playTone(freq, t, 0.45, 0.24, 'sine');
            playTone(freq * 2, t, 0.3, 0.08, 'triangle'); // Glassy harmonic
            if (idx % 2 === 0) {
              playBubble(320, 850, t + 0.04, 0.14);
            }
          });
          // Low warm droplet bass
          playTone(220, now, 0.8, 0.28, 'sine');
          playTone(277.18, now + 0.48, 0.7, 0.25, 'sine');
          break;
        }

        case 'cyber-euphoria': {
          // Bouncy, upbeat Y2K cyber melody
          const melody = [587.33, 739.99, 880, 1174.66, 987.77, 880, 739.99, 880]; // D5, F#5, A5, D6, B5, A5, F#5, A5
          melody.forEach((freq, idx) => {
            const t = now + idx * 0.12;
            playTone(freq, t, 0.28, 0.2, 'triangle');
            playBubble(350, 1050, t, 0.08);
          });
          playTone(146.83, now, 0.5, 0.3, 'sine'); // D3 bass
          playTone(196.00, now + 0.48, 0.5, 0.3, 'sine'); // G3 bass
          break;
        }

        case 'bubbly-bounce': {
          // Playful squishy double-bubble cascade with sweet chime finish
          playBubble(260, 780, now, 0.12);
          playBubble(380, 1100, now + 0.08, 0.12);
          playBubble(300, 920, now + 0.28, 0.12);
          playBubble(440, 1300, now + 0.36, 0.12);

          const chimes = [659.25, 783.99, 987.77, 1318.51]; // E5, G5, B5, E6
          chimes.forEach((f, i) => {
            playTone(f, now + 0.5 + i * 0.13, 0.4, 0.22, 'sine');
          });
          break;
        }

        case 'vintage': {
          // Classic telephone double ring
          [0, 0.22].forEach(delay => {
            const t = now + delay;
            playTone(440, t, 0.18, 0.25, 'sine');
            playTone(480, t, 0.18, 0.25, 'sine');
          });
          break;
        }

        case 'aero-bubble':
        case 'drift':
        default: {
          // Frutiger Aero Bubbly Melody: 8-note musical melody with bouncy liquid bubbles & bass
          const melody = [
            523.25, // C5
            659.25, // E5
            783.99, // G5
            880.00, // A5
            1046.50,// C6
            880.00, // A5
            783.99, // G5
            659.25  // E5
          ];

          melody.forEach((freq, idx) => {
            const t = now + idx * 0.15;
            // Shimmering glassy bell
            playTone(freq, t, 0.35, 0.24, 'sine');
            playTone(freq * 2.02, t, 0.2, 0.07, 'triangle');

            // Bubbly pops on steps 0, 2, 4, 6
            if (idx === 0) {
              playBubble(280, 950, t, 0.11);
              playTone(130.81, t, 0.6, 0.32, 'sine'); // C3 bass
            } else if (idx === 2) {
              playBubble(360, 1100, t, 0.1);
              playTone(164.81, t, 0.5, 0.28, 'sine'); // E3 bass
            } else if (idx === 4) {
              playBubble(440, 1400, t, 0.12);
              playTone(196.00, t, 0.5, 0.28, 'sine'); // G3 bass
            } else if (idx === 6) {
              playBubble(340, 1050, t, 0.1);
            }
          });
          break;
        }
      }
    } catch (err) {
      console.warn('Ringtone playback error:', err);
    }
  };

  playBeat();
  intervalId = setInterval(playBeat, 2400);

  const stop = () => {
    isPlaying = false;
    if (intervalId) clearInterval(intervalId);
    if (activeRingtoneStop === stop) activeRingtoneStop = null;
  };

  activeRingtoneStop = stop;
  return stop;
}

/**
 * Manage friend-specific custom sound preferences in localStorage
 */
export function getFriendCustomSounds(friendUserId: string): { soundId: string; ringtoneId: string } {
  if (!friendUserId) return { soundId: 'crystal', ringtoneId: 'aero-bubble' };
  try {
    const raw = localStorage.getItem(`space_friend_sound_${friendUserId}`);
    if (raw) {
      const parsed = JSON.parse(raw);
      return {
        soundId: parsed.soundId || 'crystal',
        ringtoneId: parsed.ringtoneId || 'aero-bubble'
      };
    }
  } catch {}
  return { soundId: 'crystal', ringtoneId: 'aero-bubble' };
}

export function setFriendCustomSounds(friendUserId: string, soundId: string, ringtoneId: string): void {
  if (!friendUserId) return;
  try {
    localStorage.setItem(`space_friend_sound_${friendUserId}`, JSON.stringify({ soundId, ringtoneId }));
  } catch {}
}
