import jwt from 'jsonwebtoken';

export type UserRole = 'user' | 'moderator' | 'admin';

export interface TokenUser {
  id: string;
  userId: string;
  username: string;
  provider: string;
  role: UserRole;
}

export const getJwtSecret = () => {
  const secret = process.env.JWT_SECRET;
  if (!secret || secret.length < 32) {
    throw new Error('JWT_SECRET must be configured with at least 32 characters');
  }
  return secret;
};

export const signUserToken = (user: Omit<TokenUser, 'role'> & { role: UserRole }) => jwt.sign(
  {
    id: user.id,
    userId: user.userId,
    username: user.username,
    provider: user.provider,
    role: user.role,
    tokenType: 'access'
  },
  getJwtSecret(),
  { expiresIn: '7d' }
);

export const signRefreshToken = (user: Omit<TokenUser, 'role'> & { role: UserRole }) => jwt.sign(
  {
    id: user.id,
    userId: user.userId,
    username: user.username,
    provider: user.provider,
    role: user.role,
    tokenType: 'refresh'
  },
  getJwtSecret(),
  { expiresIn: '30d' }
);

export const verifyUserToken = (token: string) => {
  const payload = jwt.verify(token, getJwtSecret()) as TokenUser & { tokenType?: string };
  if (payload.tokenType === 'refresh') {
    throw new Error('Refresh token cannot be used as access token');
  }
  return payload as TokenUser;
};

export const verifyRefreshToken = (token: string) => {
  const payload = jwt.verify(token, getJwtSecret()) as TokenUser & { tokenType?: string };
  if (payload.tokenType && payload.tokenType !== 'refresh') {
    throw new Error('Invalid refresh token type');
  }
  return payload as TokenUser;
};
