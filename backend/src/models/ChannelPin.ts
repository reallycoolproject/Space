import mongoose, { Schema, Document } from 'mongoose';

export interface IChannelPin extends Document {
  roomId: string;
  spaceId: string;
  channelId: string;
  threadId?: string;
  messageId: string;
  pinnedBy: string;
  pinnedByName: string;
  preview: string;
  senderId: string;
  senderName: string;
  messageCreatedAt?: Date;
  createdAt: Date;
}

const channelPinSchema = new Schema<IChannelPin>({
  roomId: { type: String, required: true, index: true },
  spaceId: { type: String, required: true, index: true },
  channelId: { type: String, required: true, index: true },
  threadId: { type: String },
  messageId: { type: String, required: true },
  pinnedBy: { type: String, required: true },
  pinnedByName: { type: String, required: true },
  preview: { type: String, default: '', maxlength: 400 },
  senderId: { type: String, required: true },
  senderName: { type: String, required: true },
  messageCreatedAt: { type: Date },
  createdAt: { type: Date, default: Date.now }
});

channelPinSchema.index({ roomId: 1, messageId: 1 }, { unique: true });

export const ChannelPin = mongoose.model<IChannelPin>('ChannelPin', channelPinSchema);
