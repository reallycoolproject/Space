const mongoose = require('../backend/node_modules/mongoose');
const dotenv = require('../backend/node_modules/dotenv');
dotenv.config({ path: 'backend/.env' });

async function cleanup() {
  console.log('Connecting to MongoDB...');
  await mongoose.connect(process.env.MONGODB_URI);
  console.log('Connected.');

  const db = mongoose.connection.db;
  const usersCol = db.collection('users');
  const authCol = db.collection('authcredentials');
  const messagesCol = db.collection('messages');
  const convosCol = db.collection('conversations');
  const spacesCol = db.collection('spaces');

  // 1. Clear all status notes on all users
  const notesRes = await usersCol.updateMany({}, { $unset: { note: '' } });
  console.log(`Cleared status notes on all users (modified: ${notesRes.modifiedCount})`);

  // 2. Identify fake/demo accounts to remove
  // Target: demo accounts (marcus, wow, solyy, dxamm5) and automated test accounts
  const fakeUserFilter = {
    $or: [
      { username: { $in: ['marcus', 'wow', 'solyy', 'dxamm5', 'fuck', 'dasdasd', 'sjs', 'sol', 'soll'] } },
      { username: { $regex: /^(user\d+|frutiger\d+|nikouser\d+|test_ack|pwn_ack|safe_user|conn_test|alice_|bob_)/i } }
    ]
  };

  const fakeUsers = await usersCol.find(fakeUserFilter).toArray();
  const fakeUserIds = fakeUsers.map(u => u.userId).filter(Boolean);
  const fakeObjectIds = fakeUsers.map(u => u._id).filter(Boolean);
  const fakeUsernames = fakeUsers.map(u => u.username);

  console.log(`Found ${fakeUsers.length} fake/demo users to remove:`, fakeUsernames);

  if (fakeUserIds.length > 0) {
    // Remove auth credentials
    const authRes = await authCol.deleteMany({
      $or: [
        { userId: { $in: fakeObjectIds } },
        { username: { $in: fakeUsernames } }
      ]
    });
    console.log(`Removed auth credentials (deleted: ${authRes.deletedCount})`);

    // Remove messages involving fake users or demo rooms
    const msgRes = await messagesCol.deleteMany({
      $or: [
        { senderId: { $in: fakeUserIds } },
        { roomId: { $regex: new RegExp(fakeUserIds.join('|')) } }
      ]
    });
    console.log(`Removed fake/demo messages (deleted: ${msgRes.deletedCount})`);

    // Remove conversations involving fake users
    const convoRes = await convosCol.deleteMany({
      participants: { $in: fakeUserIds }
    });
    console.log(`Removed fake conversations (deleted: ${convoRes.deletedCount})`);

    // Remove fake users from any space members
    await spacesCol.updateMany(
      {},
      { $pull: { members: { userId: { $in: fakeUserIds } } } }
    );

    // Delete fake users from users collection
    const delRes = await usersCol.deleteMany({ _id: { $in: fakeObjectIds } });
    console.log(`Deleted fake users (deleted: ${delRes.deletedCount})`);
  }

  // 3. Reset soly (the real user account)
  const solyRes = await usersCol.updateOne(
    { username: 'soly' },
    {
      $set: {
        contacts: [],
        pendingRequests: [],
        customActivity: null
      },
      $unset: { note: '' }
    }
  );
  console.log(`Reset soly contacts and activity: ${solyRes.modifiedCount > 0 ? 'SUCCESS' : 'NO CHANGE'}`);

  // 4. Verify remaining users
  const remaining = await usersCol.find({}).project({ username: 1, email: 1, displayName: 1, note: 1, contacts: 1 }).toArray();
  console.log('\n--- REMAINING USERS IN DATABASE ---');
  remaining.forEach(u => {
    console.log(`- ${u.username} (${u.email}) [displayName: ${u.displayName}] contacts: ${u.contacts ? u.contacts.length : 0} note: ${u.note || 'NONE'}`);
  });

  await mongoose.disconnect();
  console.log('\nCleanup finished successfully.');
}

cleanup().catch(err => {
  console.error('Cleanup error:', err);
  process.exit(1);
});
