const mongoose = require('../backend/node_modules/mongoose');
const dotenv = require('../backend/node_modules/dotenv');
dotenv.config({ path: 'backend/.env' });

async function run() {
  console.log('--- Connecting to MongoDB ---');
  await mongoose.connect(process.env.MONGODB_URI);
  console.log('Connected to MongoDB successfully');

  const usersCol = mongoose.connection.collection('users');
  const spacesCol = mongoose.connection.collection('spaces');
  const convosCol = mongoose.connection.collection('conversations');

  const now = new Date();
  const oneDayLater = new Date(Date.now() + 86400000);

  // 1. Soly
  console.log('Updating Soly...');
  await usersCol.updateOne(
    { userId: '475851971417477120' },
    {
      $set: {
        displayName: 'Soly',
        bio: 'Building Space 🚀 Private, expressive modern communication.',
        avatar: 'https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=256&q=80',
        status: 'active',
        contacts: ['487394563821015040', '499820218529484800', '476870071164211200', '475852164263186432'],
        note: {
          text: 'Space 2.0 Beta is live! Testing real-time sync & notes',
          emoji: '🚀',
          duration: '1day',
          createdAt: now,
          expiresAt: oneDayLater,
          reactions: [
            {
              userId: '487394563821015040',
              username: 'wow',
              displayName: 'Elena Vance',
              avatar: 'https://images.unsplash.com/photo-1494790108377-be9c29b29330?auto=format&fit=crop&w=256&q=80',
              emoji: '🚀',
              createdAt: now
            }
          ]
        }
      }
    }
  );

  // 2. Elena Vance (wow)
  console.log('Updating Elena Vance (wow)...');
  await usersCol.updateOne(
    { userId: '487394563821015040' },
    {
      $set: {
        displayName: 'Elena Vance',
        bio: 'Design Lead & Creative Director 🎨 Frutiger Aero enthusiast',
        avatar: 'https://images.unsplash.com/photo-1494790108377-be9c29b29330?auto=format&fit=crop&w=256&q=80',
        status: 'active',
        contacts: ['475851971417477120', '499820218529484800', '476870071164211200', '475852164263186432'],
        note: {
          text: 'Designing the new Aero glass stage 🎨',
          emoji: '✨',
          duration: '1day',
          createdAt: now,
          expiresAt: oneDayLater,
          reactions: [
            {
              userId: '475851971417477120',
              username: 'soly',
              displayName: 'Soly',
              avatar: 'https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=256&q=80',
              emoji: '❤️',
              createdAt: now
            }
          ]
        }
      }
    }
  );

  // 3. Marcus Chen (formerly fuck)
  console.log('Updating Marcus Chen...');
  await usersCol.updateOne(
    { userId: '499820218529484800' },
    {
      $set: {
        username: 'marcus',
        displayName: 'Marcus Chen',
        email: 'marcus@spaceapp.io',
        bio: 'Core Engine & Real-Time Sync @ Space ⚡',
        avatar: 'https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?auto=format&fit=crop&w=256&q=80',
        status: 'active',
        contacts: ['475851971417477120', '487394563821015040'],
        note: {
          text: 'Sub-millisecond E2EE latency achieved ⚡',
          emoji: '⚡',
          duration: '1day',
          createdAt: now,
          expiresAt: oneDayLater,
          reactions: []
        }
      }
    }
  );

  // 4. Dima K. (dxamm5)
  console.log('Updating Dima K....');
  await usersCol.updateOne(
    { userId: '476870071164211200' },
    {
      $set: {
        displayName: 'Dima K.',
        bio: 'Audio Engine & WebRTC Core 🎧',
        avatar: 'https://images.unsplash.com/photo-1500648767791-00dcc994a43e?auto=format&fit=crop&w=256&q=80',
        status: 'active',
        contacts: ['475851971417477120']
      }
    }
  );

  // 5. Maya Lin (solyy)
  console.log('Updating Maya Lin...');
  await usersCol.updateOne(
    { userId: '475852164263186432' },
    {
      $set: {
        displayName: 'Maya Lin',
        bio: 'Community & Experience Lead 💬',
        avatar: 'https://images.unsplash.com/photo-1438761681033-6461ffad8d80?auto=format&fit=crop&w=256&q=80',
        status: 'active',
        contacts: ['475851971417477120']
      }
    }
  );

  // 6. Clean up spaces
  console.log('Cleaning up spaces...');
  await spacesCol.deleteOne({ name: 'who' });

  const demoMembers = [
    { userId: '475851971417477120', roleIds: [], temporaryRoleAssignments: [], nickname: '', joinedAt: now },
    { userId: '487394563821015040', roleIds: [], temporaryRoleAssignments: [], nickname: '', joinedAt: now },
    { userId: '499820218529484800', roleIds: [], temporaryRoleAssignments: [], nickname: '', joinedAt: now },
    { userId: '476870071164211200', roleIds: [], temporaryRoleAssignments: [], nickname: '', joinedAt: now },
    { userId: '475852164263186432', roleIds: [], temporaryRoleAssignments: [], nickname: '', joinedAt: now }
  ];

  await spacesCol.updateOne(
    { name: 'Space Community' },
    {
      $set: {
        members: demoMembers,
        icon: 'https://images.unsplash.com/photo-1451187580459-43490279c0fa?auto=format&fit=crop&w=128&q=80',
        description: 'The official home of Space creators and explorers 🌌',
        isPublic: true,
        emojis: [
          { id: 'em_sparkle', name: 'sparkle', url: 'https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/72x72/2728.png', creatorId: '475851971417477120', createdAt: now },
          { id: 'em_rocket', name: 'rocket', url: 'https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/72x72/1f680.png', creatorId: '475851971417477120', createdAt: now },
          { id: 'em_heart', name: 'heart_bubble', url: 'https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/72x72/1f496.png', creatorId: '475851971417477120', createdAt: now },
          { id: 'em_flame', name: 'fire_aero', url: 'https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/72x72/1f525.png', creatorId: '475851971417477120', createdAt: now }
        ]
      }
    }
  );

  // 7. Verify Conversations
  const dmRoomId = '475851971417477120_487394563821015040';
  await convosCol.updateOne(
    { roomId: dmRoomId },
    {
      $set: {
        participants: ['475851971417477120', '487394563821015040'],
        status: 'accepted',
        isOneTimeMessage: false,
        initiatedBy: '475851971417477120',
        updatedAt: now
      }
    },
    { upsert: true }
  );

  console.log('Direct update complete! Verifying updated documents...');
  const updatedUsers = await usersCol.find({
    userId: { $in: ['475851971417477120', '487394563821015040', '499820218529484800', '476870071164211200', '475852164263186432'] }
  }).toArray();

  updatedUsers.forEach(u => {
    console.log(`[USER] ${u.username} (${u.userId}) -> displayName: "${u.displayName}", avatar: "${u.avatar ? 'YES' : 'NO'}", note: "${u.note?.text}"`);
  });

  await mongoose.disconnect();
  console.log('--- DONE ---');
}

run().catch(err => {
  console.error('Update failed:', err);
  process.exit(1);
});
