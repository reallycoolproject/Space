import mongoose, { Schema, Document } from 'mongoose';

export type SavedMessageKind = 'pin' | 'star';

export interface ISavedMessage extends Document {
  userId: string;
  messageId: string;
  roomId: string;
  kind: SavedMessageKind;
  preview: string;
  senderId: string;
  senderName: string;
  roomLabel: string;
  spaceId?: string;
  channelId?: string;
  threadId?: string;
  messageCreatedAt?: Date;
  createdAt: Date;
}

const savedMessageSchema = new Schema<ISavedMessage>({
  userId: { type: String, required: true, index: true },
  messageId: { type: String, required: true },
  roomId: { type: String, required: true, index: true },
  kind: { type: String, enum: ['pin', 'star'], required: true },
  preview: { type: String, default: '', maxlength: 400 },
  senderId: { type: String, required: true },
  senderName: { type: String, required: true },
  roomLabel: { type: String, default: 'Conversation', maxlength: 160 },
  spaceId: { type: String },
  channelId: { type: String },
  threadId: { type: String },
  messageCreatedAt: { type: Date },
  createdAt: { type: Date, default: Date.now }
});

savedMessageSchema.index({ userId: 1, messageId: 1, kind: 1 }, { unique: true });
savedMessageSchema.index({ userId: 1, kind: 1, createdAt: -1 });

export const SavedMessage = mongoose.model<ISavedMessage>('SavedMessage', savedMessageSchema);
