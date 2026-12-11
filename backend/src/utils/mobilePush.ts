import { cert, getApps, initializeApp } from 'firebase-admin/app';
import { getMessaging, type MulticastMessage } from 'firebase-admin/messaging';
import { PushDeviceToken } from '../models/PushDeviceToken';

let missingConfigurationLogged = false;

function getFirebaseMessaging() {
  const encoded = process.env.FIREBASE_SERVICE_ACCOUNT_BASE64;
  const raw = process.env.FIREBASE_SERVICE_ACCOUNT_JSON;
  if (!encoded && !raw) {
    if (!missingConfigurationLogged) {
      console.warn('Mobile push is disabled: configure FIREBASE_SERVICE_ACCOUNT_JSON or FIREBASE_SERVICE_ACCOUNT_BASE64.');
      missingConfigurationLogged = true;
    }
    return null;
  }

  try {
    const accountJson = encoded ? Buffer.from(encoded, 'base64').toString('utf8') : raw!;
    const account = JSON.parse(accountJson);
    const app = getApps().find(candidate => candidate.name === 'space-mobile-push') ??
      initializeApp({ credential: cert(account) }, 'space-mobile-push');
    return getMessaging(app);
  } catch (error) {
    console.error('Firebase mobile push configuration is invalid:', error);
    return null;
  }
}

export type MobilePushData = {
  kind: 'message' | 'friend_request' | 'call';
  title: string;
  body: string;
  roomId?: string;
  notificationId?: string;
  notificationType?: string;
  callId?: string;
  callerId?: string;
  media?: string;
};

export async function sendMobilePush(userId: string, data: MobilePushData): Promise<void> {
  const messaging = getFirebaseMessaging();
  if (!messaging) return;

  let devices: Array<{ token: string }>;
  try {
    devices = await PushDeviceToken.find({ userId }).select('token').lean();
  } catch (error) {
    console.error(`Could not load push devices for user ${userId}:`, error);
    return;
  }
  if (devices.length === 0) return;

  for (let offset = 0; offset < devices.length; offset += 500) {
    const chunk = devices.slice(offset, offset + 500);
    const message: MulticastMessage = {
      tokens: chunk.map(device => device.token),
      data: Object.fromEntries(
        Object.entries(data).filter((entry): entry is [string, string] => typeof entry[1] === 'string')
      ),
      android: { priority: 'high' },
    };
    try {
      const result = await messaging.sendEachForMulticast(message);
      const staleTokens = result.responses.flatMap((response, index) => {
        const code = response.error?.code;
        return code === 'messaging/registration-token-not-registered' ||
          code === 'messaging/invalid-registration-token'
          ? [chunk[index].token]
          : [];
      });
      if (staleTokens.length > 0) await PushDeviceToken.deleteMany({ token: { $in: staleTokens } });
      if (result.failureCount > staleTokens.length) {
        console.error(`Firebase push failed for ${result.failureCount - staleTokens.length} device(s) for user ${userId}.`);
      }
    } catch (error) {
      console.error(`Firebase push delivery failed for user ${userId}:`, error);
    }
  }
}
