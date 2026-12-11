import mongoose, { Document, Schema } from 'mongoose';

export interface IPushDeviceToken extends Document {
  userId: string;
  token: string;
  platform: 'android';
  updatedAt: Date;
}

const pushDeviceTokenSchema = new Schema<IPushDeviceToken>(
  {
    userId: { type: String, required: true, index: true },
    token: { type: String, required: true, unique: true },
    platform: { type: String, enum: ['android'], required: true, default: 'android' },
  },
  { timestamps: true }
);

export const PushDeviceToken = mongoose.model<IPushDeviceToken>('PushDeviceToken', pushDeviceTokenSchema);
