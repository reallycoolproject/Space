import mongoose from 'mongoose';
import dotenv from 'dotenv';
import path from 'path';

dotenv.config({ path: path.join(__dirname, '../../.env') });

async function cleanDatabase() {
  const mongoUri = process.env.MONGODB_URI || 'mongodb://127.0.0.1:27017/space';
  console.log('Connecting to MongoDB:', mongoUri);
  await mongoose.connect(mongoUri);
  console.log('MongoDB connected successfully.');

  const db = mongoose.connection.db;
  if (!db) {
    throw new Error('Database connection not established');
  }

  const collections = await db.collections();
  console.log(`Found ${collections.length} collections.`);

  const preserveCollections = ['users', 'authcredentials', 'sessions'];

  for (const col of collections) {
    const colName = col.collectionName.toLowerCase();
    if (preserveCollections.includes(colName)) {
      const count = await col.countDocuments();
      console.log(`PRESERVING collection: ${col.collectionName} (${count} documents intact)`);
    } else {
      const countBefore = await col.countDocuments();
      await col.deleteMany({});
      console.log(`CLEARED collection: ${col.collectionName} (deleted ${countBefore} documents)`);
    }
  }

  // Also clean any invalid message references or conversation references if stored on users
  // Check users count
  const usersCollection = db.collection('users');
  const userCount = await usersCollection.countDocuments();
  console.log(`Total users preserved: ${userCount}`);

  await mongoose.disconnect();
  console.log('Database cleanup completed successfully.');
  process.exit(0);
}

cleanDatabase().catch((err) => {
  console.error('Database cleanup failed:', err);
  process.exit(1);
});
