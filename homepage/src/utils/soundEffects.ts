// Web Audio API Synthesizer for high-fidelity Y2K / Frutiger Aero notification chimes & ringtones

export type NotificationSoundId = 'crystal' | 'bubble' | 'sparkle' | 'arcade' | 'marimba';
export type RingtoneId = 'drift' | 'pulse' | 'cosmic' | 'vintage';

export interface SoundOption {
  id: string;
  name: string;
  description: string;
}

export const NOTIFICATION_SOUNDS: SoundOption[] = [
  { id: 'crystal', name: 'Crystal Chime (Default)', description: 'Bright Frutiger Aero glassy bell tone' },
  { id: 'bubble', name: 'Bubble Pop', description: 'Aquatic resonant water droplet' },
  { id: 'sparkle', name: 'Digital Sparkle', description: 'Y2K synth chime arpeggio' },
  { id: 'arcade', name: 'Arcade Ping', description: 'Retro 8-bit crisp blip' },
  { id: 'marimba', name: 'Marimba Echo', description: 'Warm organic acoustic double ping' }
];

export const RINGTONE_OPTIONS: SoundOption[] = [
  { id: 'drift', name: 'Frutiger Drift (Default)', description: 'Calm rhythmic ambient aero melody' },
  { id: 'pulse', name: 'Metro Pulse', description: 'Upbeat electronic phone trill' },
  { id: 'cosmic', name: 'Cosmic Radiance', description: 'Gentle celestial chime loop' },
  { id: 'vintage', name: 'Vintage Bell', description: 'Warm classic analog telephone ring' }
];

let audioCtx: AudioContext | null = null;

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
 * Synthesizes and plays a notification sound cleanly via Web Audio API.
 * Never fails due to missing files or network latency.
 */
export function playNotificationSound(soundId: string = 'crystal'): void {
  try {
    const ctx = getAudioContext();
    const now = ctx.currentTime;

    switch (soundId) {
      case 'bubble': {
        // Aquatic pop: pitch sweep upward then quick decay
        const osc = ctx.createOscillator();
        const gain = ctx.createGain();
        osc.type = 'sine';
        osc.frequency.setValueAtTime(320, now);
        osc.frequency.exponentialRampToValueAtTime(880, now + 0.08);
        gain.gain.setValueAtTime(0.4, now);
        gain.gain.exponentialRampToValueAtTime(0.001, now + 0.18);
        osc.connect(gain);
        gain.connect(ctx.destination);
        osc.start(now);
        osc.stop(now + 0.19);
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
          gain.gain.setValueAtTime(0.25, noteTime);
          gain.gain.exponentialRampToValueAtTime(0.001, noteTime + 0.22);
          osc.connect(gain);
          gain.connect(ctx.destination);
          osc.start(noteTime);
          osc.stop(noteTime + 0.23);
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

          gain.gain.setValueAtTime(0.3, start);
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

let activeRingtoneStop: (() => void) | null = null;

export function stopRingtone(): void {
  if (activeRingtoneStop) {
    activeRingtoneStop();
    activeRingtoneStop = null;
  }
}

/**
 * Plays a loopable ringtone. Returns a stop function to cancel.
 */
export function playRingtone(ringtoneId: string = 'drift'): () => void {
  stopRingtone();
  let isPlaying = true;
  let intervalId: any = null;

  const playBeat = () => {
    if (!isPlaying) return;
    try {
      const ctx = getAudioContext();
      const now = ctx.currentTime;

      switch (ringtoneId) {
        case 'pulse': {
          // Upbeat trill
          const freqs = [587.33, 783.99, 880, 1046.5];
          freqs.forEach((f, i) => {
            const osc = ctx.createOscillator();
            const gain = ctx.createGain();
            const t = now + i * 0.1;
            osc.type = 'square';
            osc.frequency.setValueAtTime(f, t);
            gain.gain.setValueAtTime(0.12, t);
            gain.gain.exponentialRampToValueAtTime(0.001, t + 0.12);
            osc.connect(gain);
            gain.connect(ctx.destination);
            osc.start(t);
            osc.stop(t + 0.13);
          });
          break;
        }

        case 'cosmic': {
          // Ethereal chord
          const chord = [440, 554.37, 659.25, 830.61]; // A major 7
          chord.forEach(f => {
            const osc = ctx.createOscillator();
            const gain = ctx.createGain();
            osc.type = 'sine';
            osc.frequency.setValueAtTime(f, now);
            gain.gain.setValueAtTime(0.15, now);
            gain.gain.exponentialRampToValueAtTime(0.001, now + 1.2);
            osc.connect(gain);
            gain.connect(ctx.destination);
            osc.start(now);
            osc.stop(now + 1.25);
          });
          break;
        }

        case 'vintage': {
          // Classic telephone double ring
          [0, 0.2].forEach(delay => {
            const osc1 = ctx.createOscillator();
            const osc2 = ctx.createOscillator();
            const gain = ctx.createGain();
            const t = now + delay;
            osc1.type = 'sine';
            osc1.frequency.setValueAtTime(440, t);
            osc2.type = 'sine';
            osc2.frequency.setValueAtTime(480, t);
            gain.gain.setValueAtTime(0.2, t);
            gain.gain.exponentialRampToValueAtTime(0.001, t + 0.18);
            osc1.connect(gain);
            osc2.connect(gain);
            gain.connect(ctx.destination);
            osc1.start(t);
            osc2.start(t);
            osc1.stop(t + 0.19);
            osc2.stop(t + 0.19);
          });
          break;
        }

        case 'drift':
        default: {
          // Frutiger Aero melody
          const sequence = [523.25, 659.25, 783.99, 1046.5]; // C5, E5, G5, C6
          sequence.forEach((f, i) => {
            const osc = ctx.createOscillator();
            const gain = ctx.createGain();
            const t = now + i * 0.14;
            osc.type = 'sine';
            osc.frequency.setValueAtTime(f, t);
            gain.gain.setValueAtTime(0.22, t);
            gain.gain.exponentialRampToValueAtTime(0.001, t + 0.35);
            osc.connect(gain);
            gain.connect(ctx.destination);
            osc.start(t);
            osc.stop(t + 0.36);
          });
          break;
        }
      }
    } catch (err) {
      console.warn('Ringtone playback error:', err);
    }
  };

  playBeat();
  intervalId = setInterval(playBeat, 2000);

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
  if (!friendUserId) return { soundId: 'crystal', ringtoneId: 'drift' };
  try {
    const raw = localStorage.getItem(`space_friend_sound_${friendUserId}`);
    if (raw) {
      const parsed = JSON.parse(raw);
      return {
        soundId: parsed.soundId || 'crystal',
        ringtoneId: parsed.ringtoneId || 'drift'
      };
    }
  } catch {}
  return { soundId: 'crystal', ringtoneId: 'drift' };
}

export function setFriendCustomSounds(friendUserId: string, soundId: string, ringtoneId: string): void {
  if (!friendUserId) return;
  try {
    localStorage.setItem(`space_friend_sound_${friendUserId}`, JSON.stringify({ soundId, ringtoneId }));
  } catch {}
}
