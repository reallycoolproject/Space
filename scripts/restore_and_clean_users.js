const mongoose = require('../backend/node_modules/mongoose');
const bcrypt = require('../backend/node_modules/bcryptjs');
const dotenv = require('../backend/node_modules/dotenv');
dotenv.config({ path: 'backend/.env' });

async function run() {
  console.log('Connecting to MongoDB...');
  await mongoose.connect(process.env.MONGODB_URI);
  console.log('Connected.');

  const db = mongoose.connection.db;
  const usersCol = db.collection('users');
  const authCol = db.collection('authcredentials');
  const messagesCol = db.collection('messages');
  const convosCol = db.collection('conversations');

  // 1. Password hashes
  const wowPasswordHash = await bcrypt.hash('wowwow12', 12);
  const dimaPasswordHash = await bcrypt.hash('wowwow12', 12);

  // 2. Restore / Ensure 'wow'
  const wowDoc = {
    _id: new mongoose.Types.ObjectId('6a9dee8fd330a35c199b199c'),
    userId: '487394563821015040',
    username: 'wow',
    email: 'ss@gmail.com',
    provider: 'local',
    displayName: 'wow',
    status: 'active',
    hasCompletedOnboarding: true,
    contacts: ['475851971417477120', '476870071164211200'],
    pendingRequests: [],
    blockedUsers: [],
    encryptedPrivateKey: 'yhfukXIsY3QRcH8bDbe1Lca/9DgYBuYXs71aeV2dTaSwhCRQgQ9URoGhbampYWOoiSnDPJFvDfC9KXKCWFy1sQpfcSD9tU0ZVJcqIg18C3dJkjGMDHj8ZdVK4xqJ4mCnoITGzPnR8BOEOehqwjl6Hcx93TNsKq2OgNrXFoy5qA2cL1wHSx9K83A3u52NwH5JV12gxEfxjqbTyiZsjp1IBpd63Wi4s7F2Kolq382jkRYHwyBFdQbVr2sIr7bzltMK4P+7SY0uuTxvS2PTzKTlWReJ7cLRFvByQ5IwU9fjKlnU5XiaXUvALBQvVY6yc3OK3KbS/6E+KYxD6JD8z3BB0NerTVnpmKLElKBZB+DkemgvnQenix+I4hWjj9IB3dhZcEwbT6PiM9T9jAAtEPH+hWuCfAYit9eRtK0JfSAmRS01imbLoD1XrU6OLqiasPUi47WgODSkKSCKov9JsFqDcEJIpbD702jGMBlXLeBtyx7KkHly98g3UHxu7NznFahnWLa2zYnxGEkZrKmaSPjqW9nHL36/+ObjkCOrc5WDIrwLdX1trm79zb37C3YxxqigSQG5Cp5pG5ZiEGXCFh0ke0peX6WJ+zLk18bIfrvbcFHZFdMUWA1o/qN6oam2Qhfo7qBnkNzyVnFOdl911F2wfTx4Kr2oOjIs+NSBYy2lvjUyFGoW/ki42wQUIRHNP4vqyIYEf/NfTW1Q5Qy6icWWLE29reyuAw7N/p1sYN61bSEDfuAEZcsqWxpL4yHbp9ufBv82ZswtNT8TAYeJYt0/kghr/1/Ytk1KJlq2kfs6iJYzF027Pn+hkTCVv6EnqYpCQmt6VnhGdFtT/gpqg8pRvTfRmqigusFyZ6GINocSRl500v3tFbprdmSYy6HJK0b4z7EU9vLe0o/8qQJYWce7CPy3e3cPSkZTS11TlbbWe7CSTZw/DvLR1qKg5zIN55G5RG7aGpqhF+K+rgaHhvI7O5uLBCnoUHYcQwr39QiFxVeRyGhqD4vsYYimkGMUTMrLy0p+CYcqsL9lA/Pm0aQ0A0ApHjgfUe+BM8ZZZfSiW8AIMTG9H43okYrVIuDWb38XRy6k11hdBhVbpDgtB6sisK6vCcQwcK2qlJ64pi3Jpm9M2j4I1abGNI7cJbDPAfp9teznjyRQYjZVCfwoWuzeHJYXeZRPmG3hOtEnK883JQpz/5ruP9GL7E+80AUZSQdZeC1mjtspM5lKLCftUE35kQn8u2AvzAn1ZVWBZgFTI4IC59NtCvi8lVcU+7WRR/Ji+b4Lwz0WgHkdUGdF+WPsnEuaq7C8wgRJ9b4m2sA5p829GoN4+tBAyEGhMfx9T40UyJF2tBkcCUmvloO8sTpI9o6h16aCV8FQ5OR8HKW2nCAdwPcd7hlSGuUg0yxUYPMi0jc5Cbye4SQCqfvePz84rTKqUSjE8BGOsjCA6CWCEJGBvDcH6iwr7nqEtOEeozA491kvOAzM+P59yeZdscJFXkDiy6nnq04j44ZerqFjNXotjhR2Je1ueCbaB5hsdJQac0e60hUnQSYLoFY7sxM4cPBQLNNRGYNjbw46BSOB6lF3m16Y1LyAdhiIRctgRJIb98VgC/kAQQST836GdogIKDbdqyHySWpBdqNfpT8sug76FlYlJZh4sAyfuYWW',
    publicKey: 'MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA20ODBW0bt3DO0E6pcMAhr9FcgjFhx5kF9gPwa8G0CYEWbMqIgykrspDkm0Di83jYNkLnsIyJbGwIWt0W5ZwnW4gdR6OAPhZCDAWJDnuRdNuNxYg9MdthUbevNXLiBdSuKg+ua/Jw/NW96IabIAmwICYx8Yzs/S6N84bsIsrDcaH6xT+oQZk6zpYWdBML1H8T9vEeT5VuOAkWAlyae5LdTjNpveKSQlOt11jJn79rp6pe0eY+tweIMqL31RUDaWz7gbE7DcswK6eCP/Qc1Z1vGelIGqWXoXh0ukP8LMboAhvoQHLAS+1GPER3vCOv0uUMbURldoakutXi33GN9JcdWQIDAQAB',
    keySalt: '91db791e16223171a25e307f98f7a306',
    badges: [{ id: 'og', name: 'OG', description: '#8 OG', icon: '/badges/og.png', memberNumber: 8 }],
    memberNumber: 8,
    createdAt: new Date('2026-09-07T01:51:59Z'),
    updatedAt: new Date()
  };

  await usersCol.replaceOne(
    { _id: wowDoc._id },
    wowDoc,
    { upsert: true }
  );
  await authCol.updateOne(
    { userId: wowDoc._id },
    { $set: { userId: wowDoc._id, provider: 'local', passwordHash: wowPasswordHash, username: 'wow' } },
    { upsert: true }
  );
  console.log('Restored wow user (ss@gmail.com) with password wowwow12');

  // 3. Restore / Ensure 'dxamm5'
  const dimaDoc = {
    _id: new mongoose.Types.ObjectId('6a77a4ddba7ec980fb106212'),
    userId: '476870071164211200',
    username: 'dxamm5',
    email: 'dima.karim@elev.vasterholm.se',
    provider: 'local',
    displayName: 'Dima',
    status: 'active',
    hasCompletedOnboarding: true,
    contacts: ['475851971417477120', '487394563821015040'],
    pendingRequests: [],
    blockedUsers: [],
    badges: [{ id: 'og', name: 'OG', description: '#7 OG', icon: '/badges/og.png', memberNumber: 7 }],
    memberNumber: 7,
    createdAt: new Date('2026-08-09T00:51:25Z'),
    updatedAt: new Date()
  };

  await usersCol.replaceOne(
    { _id: dimaDoc._id },
    dimaDoc,
    { upsert: true }
  );
  await authCol.updateOne(
    { userId: dimaDoc._id },
    { $set: { userId: dimaDoc._id, provider: 'local', passwordHash: dimaPasswordHash, username: 'dxamm5' } },
    { upsert: true }
  );
  console.log('Restored dxamm5 user (dima.karim@elev.vasterholm.se) with password wowwow12');

  // 4. Update 'soly'
  // Keep soly, remove fake avatar, remove fake notes, connect to dxamm5 and wow
  await usersCol.updateOne(
    { username: 'soly' },
    {
      $set: {
        contacts: ['487394563821015040', '476870071164211200'],
        displayName: 'Soly'
      },
      $unset: {
        avatar: '',
        note: '',
        customActivity: '',
        bio: ''
      }
    }
  );
  console.log('Cleaned soly profile (removed fake avatar, bio, note, connected with wow & dxamm5)');

  // 5. Remove fake avatars from wow and dxamm5 as well
  await usersCol.updateMany(
    { username: { $in: ['wow', 'dxamm5'] } },
    {
      $unset: {
        avatar: '',
        note: '',
        customActivity: '',
        bio: ''
      }
    }
  );
  console.log('Removed fake avatars & notes from wow and dxamm5');

  // 6. Ensure fake users (marcus, fuck, etc.) are permanently removed
  await usersCol.deleteMany({ username: { $in: ['marcus', 'fuck', 'solyy'] } });
  await authCol.deleteMany({ username: { $in: ['marcus', 'fuck', 'solyy'] } });
  await messagesCol.deleteMany({
    roomId: { $regex: /499820218529484800|475852164263186432/ }
  });
  console.log('Removed marcus and other fake demo users');

  // 7. Verify all remaining users
  const allUsers = await usersCol.find({}).project({ username: 1, email: 1, displayName: 1, avatar: 1, note: 1, contacts: 1 }).toArray();
  console.log('\n--- ACTIVE USERS IN DATABASE ---');
  allUsers.forEach(u => {
    console.log(`- ${u.username} (${u.email}) [displayName: ${u.displayName}] avatar: ${u.avatar || 'NONE (clean)'} note: ${u.note || 'NONE'} contacts: ${u.contacts?.length || 0}`);
  });

  await mongoose.disconnect();
  console.log('Done!');
}

run().catch(err => {
  console.error(err);
  process.exit(1);
});
