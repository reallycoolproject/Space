import { API_BASE } from '../config'

export const FREE_UPLOAD_LIMIT_BYTES = 100 * 1024 * 1024

export function formatUploadSize(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB']
  const exponent = Math.min(units.length - 1, Math.floor(Math.log(bytes) / Math.log(1024)))
  const value = bytes / Math.pow(1024, exponent)
  return `${value >= 10 || exponent === 0 ? Math.round(value) : value.toFixed(1)} ${units[exponent]}`
}

function readAsDataUrl(file: File | Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onloadend = () => {
      if (typeof reader.result === 'string') resolve(reader.result)
      else reject(new Error('Could not read that file.'))
    }
    reader.onerror = () => reject(new Error('Could not read that file.'))
    reader.readAsDataURL(file)
  })
}

/**
 * Smart client-side compression for still images. Animated formats and SVGs are
 * passed through untouched. Compression only applies when it actually saves
 * bytes, so small or already-efficient images keep their original quality.
 */
export async function compressImageFile(file: File): Promise<File> {
  if (!file.type.startsWith('image/') || file.type === 'image/gif' || file.type === 'image/svg+xml') return file
  try {
    const bitmap = await createImageBitmap(file)
    const maxDimension = 2048
    const scale = Math.min(1, maxDimension / Math.max(bitmap.width, bitmap.height))
    const alreadySmall = scale === 1 && file.size <= 1.5 * 1024 * 1024
    if (alreadySmall) {
      bitmap.close()
      return file
    }
    const canvas = document.createElement('canvas')
    canvas.width = Math.max(1, Math.round(bitmap.width * scale))
    canvas.height = Math.max(1, Math.round(bitmap.height * scale))
    const context = canvas.getContext('2d')
    if (!context) {
      bitmap.close()
      return file
    }
    context.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
    bitmap.close()
    const blob = await new Promise<Blob | null>(resolve => canvas.toBlob(resolve, 'image/webp', 0.85))
    if (!blob || blob.size >= file.size) return file
    const baseName = file.name.replace(/\.[^.]+$/, '') || 'image'
    return new File([blob], `${baseName}.webp`, { type: 'image/webp' })
  } catch {
    return file
  }
}

export async function uploadFileToServer(file: File): Promise<{ url: string; file: File }> {
  if (file.size > FREE_UPLOAD_LIMIT_BYTES) {
    throw new Error(`"${file.name}" is ${formatUploadSize(file.size)}. The free limit is 100 MB per file.`)
  }
  const prepared = await compressImageFile(file)
  const dataUrl = await readAsDataUrl(prepared)
  const ext = (prepared.name.split('.').pop() || 'bin').toLowerCase().replace(/[^a-z0-9]/g, '').slice(0, 8) || 'bin'
  const response = await fetch(`${API_BASE}/api/upload`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${localStorage.getItem('token') || ''}`
    },
    body: JSON.stringify({ file: dataUrl, ext })
  })
  const data = await response.json().catch(() => ({}))
  if (!response.ok || !data.ok || !data.url) {
    throw new Error(data.message || 'Upload failed. Please try again.')
  }
  return { url: data.url as string, file: prepared }
}
