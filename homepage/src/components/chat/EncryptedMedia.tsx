import { useEffect, useState } from 'react';
import { decryptMediaAttachment } from '../../utils/crypto';
import { VoiceMessagePlayer } from './VoiceMessagePlayer';

type Props = {
  url: string;
  mediaType: string;
  fileName?: string;
  keyBase64: string;
  ivBase64: string;
  durationMs?: number;
  waveform?: number[];
  isMine?: boolean;
}

export function EncryptedMedia({
  url,
  mediaType,
  fileName,
  keyBase64,
  ivBase64,
  durationMs,
  waveform,
  isMine,
}: Props) {
  const [objectUrl, setObjectUrl] = useState('');
  const [error, setError] = useState('');
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let active = true;
    let createdUrl = '';
    setObjectUrl('');
    setError('');
    void decryptMediaAttachment(url, keyBase64, ivBase64, mediaType)
      .then(blob => {
        if (!active) return;
        createdUrl = URL.createObjectURL(blob);
        setObjectUrl(createdUrl);
      })
      .catch(cause => {
        if (active) setError(cause instanceof Error ? cause.message : 'Could not decrypt this attachment.');
      });
    return () => {
      active = false;
      if (createdUrl) URL.revokeObjectURL(createdUrl);
    };
  }, [url, keyBase64, ivBase64, mediaType, attempt]);

  if (error) {
    return (
      <div role="status" className="mt-2 flex items-center gap-2 text-sm text-amber-400">
        <span>Couldn't decrypt this attachment.</span>
        <button type="button" onClick={() => setAttempt(value => value + 1)} className="underline">Retry</button>
      </div>
    );
  }
  if (!objectUrl) {
    return <p role="status" className="mt-2 text-xs text-[var(--text-secondary)]">Decrypting attachment…</p>;
  }
  if (mediaType.startsWith('audio/')) {
    return (
      <div className="mt-2 w-full max-w-[340px]">
        <VoiceMessagePlayer src={objectUrl} durationMs={durationMs} waveform={waveform} isMine={isMine} />
      </div>
    );
  }
  if (mediaType.startsWith('video/')) {
    return <video src={objectUrl} controls playsInline className="mt-2 max-h-80 max-w-full rounded-xl" />;
  }
  if (mediaType.startsWith('image/')) {
    return <img src={objectUrl} alt={fileName || 'Encrypted attachment'} className="mt-2 max-h-80 max-w-full rounded-xl object-contain" />;
  }
  return (
    <a href={objectUrl} download={fileName || 'attachment'} className="mt-2 inline-flex rounded-lg bg-[var(--bg-input)] px-3 py-2 text-sm text-[var(--text-primary)]">
      Download {fileName || 'attachment'}
    </a>
  );
}
