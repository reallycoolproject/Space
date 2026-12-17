const mongoose = require('../backend/node_modules/mongoose');
const dotenv = require('../backend/node_modules/dotenv');
dotenv.config({ path: 'backend/.env' });

async function run() {
  console.log('--- Connecting to MongoDB ---');
  await mongoose.connect(process.env.MONGODB_URI);
  console.log('Connected to MongoDB successfully');

  const User = mongoose.model('User', new mongoose.Schema({}, { strict: false }));
  const Message = mongoose.model('Message', new mongoose.Schema({}, { strict: false }));
  const Conversation = mongoose.model('Conversation', new mongoose.Schema({}, { strict: false }));
  const AuthCredential = mongoose.model('AuthCredential', new mongoose.Schema({}, { strict: false }));
  const Space = mongoose.model('Space', new mongoose.Schema({}, { strict: false }));

  // 1. Rename and clean up user 'fuck' -> 'marcus'
  const fuckUser = await User.findOne({ username: 'fuck' });
  if (fuckUser) {
    console.log('Found user fuck, renaming to marcus...');
    fuckUser.username = 'marcus';
    fuckUser.displayName = 'Marcus Chen';
    fuckUser.email = 'marcus@spaceapp.io';
    fuckUser.bio = 'Core Engine & Real-Time Sync @ Space ⚡';
    fuckUser.avatar = 'https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?auto=format&fit=crop&w=256&q=80';
    fuckUser.status = 'active';
    await fuckUser.save();

    await AuthCredential.updateOne({ username: 'fuck' }, { $set: { username: 'marcus' } });
    console.log('Updated marcus successfully');
  }

  // 2. Update 'soly'
  const soly = await User.findOne({ username: 'soly' });
  if (soly) {
    console.log('Updating soly profile...');
    soly.displayName = 'Soly';
    soly.bio = 'Building Space 🚀 Private, expressive modern communication.';
    soly.avatar = 'https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=256&q=80';
    soly.status = 'active';
    soly.note = {
      text: 'Space 2.0 Beta is live! Testing real-time sync & notes',
      emoji: '🚀',
      duration: '1day',
      createdAt: new Date(),
      expiresAt: new Date(Date.now() + 86400000),
      reactions: []
    };
    await soly.save();
    console.log('Updated soly');
  }

  // 3. Update 'wow' -> 'Elena Vance'
  const wow = await User.findOne({ username: 'wow' });
  if (wow) {
    console.log('Updating wow profile...');
    wow.displayName = 'Elena Vance';
    wow.bio = 'Design Lead & Creative Director 🎨 Frutiger Aero enthusiast';
    wow.avatar = 'https://images.unsplash.com/photo-1494790108377-be9c29b29330?auto=format&fit=crop&w=256&q=80';
    wow.status = 'active';
    wow.note = {
      text: 'Designing the new Aero glass stage 🎨',
      emoji: '✨',
      duration: '1day',
      createdAt: new Date(),
      expiresAt: new Date(Date.now() + 86400000),
      reactions: []
    };
    await wow.save();
    console.log('Updated wow');
  }

  // 4. Update 'dxamm5' -> 'Dima K.'
  const dima = await User.findOne({ username: 'dxamm5' });
  if (dima) {
    dima.displayName = 'Dima K.';
    dima.bio = 'Audio Engine & WebRTC Core 🎧';
    dima.avatar = 'https://images.unsplash.com/photo-1500648767791-00dcc994a43e?auto=format&fit=crop&w=256&q=80';
    dima.status = 'active';
    await dima.save();
  }

  // 5. Update 'solyy' -> 'Maya Lin'
  const maya = await User.findOne({ username: 'solyy' });
  if (maya) {
    maya.displayName = 'Maya Lin';
    maya.bio = 'Community & Experience Lead 💬';
    maya.avatar = 'https://images.unsplash.com/photo-1438761681033-6461ffad8d80?auto=format&fit=crop&w=256&q=80';
    maya.status = 'active';
    await maya.save();
  }

  // Mutual contacts
  const marcus = await User.findOne({ username: 'marcus' });
  const demoUserIds = [
    soly?.userId,
    wow?.userId,
    marcus?.userId,
    dima?.userId,
    maya?.userId
  ].filter(Boolean);

  if (soly) {
    soly.contacts = demoUserIds.filter(id => id !== soly.userId);
    await soly.save();
  }
  if (wow) {
    wow.contacts = demoUserIds.filter(id => id !== wow.userId);
    await wow.save();
  }

  // Remove throwaway junk users
  await User.deleteMany({ username: { $in: ['dasdasd', 'sjs', 'sol', 'soll'] } });

  // 6. Clean and seed messages in the Soly <-> Elena (wow) DM
  if (soly && wow) {
    const roomId = [soly.userId, wow.userId].sort().join('_');
    console.log('Cleaning messages for DM room:', roomId);
    await Message.deleteMany({ roomId });

    const now = Date.now();
    const demoMessages = [
      {
        roomId,
        senderId: wow.userId,
        senderName: wow.displayName || 'Elena Vance',
        content: JSON.stringify({ text: 'Hey Soly! Just checked out the new Frutiger Aero design update—the glass panels and responsiveness look incredible 🌟' }),
        createdAt: new Date(now - 14 * 60 * 1000),
        reactions: []
      },
      {
        roomId,
        senderId: soly.userId,
        senderName: soly.displayName || 'Soly',
        content: JSON.stringify({ text: 'Thanks Elena! The team just finished integrating the E2EE encryption and the note reaction system. Everything updates synchronously without page refreshes.' }),
        createdAt: new Date(now - 10 * 60 * 1000),
        reactions: []
      },
      {
        roomId,
        senderId: wow.userId,
        senderName: wow.displayName || 'Elena Vance',
        content: JSON.stringify({ text: "Love the 'Your Activity' separation at the top too. It makes personal notes so much cleaner compared to Discord." }),
        createdAt: new Date(now - 6 * 60 * 1000),
        reactions: []
      },
      {
        roomId,
        senderId: soly.userId,
        senderName: soly.displayName || 'Soly',
        content: JSON.stringify({ text: 'Exactly! And the uncropped GIFs + custom space emojis in reactions make conversations feel super alive.' }),
        createdAt: new Date(now - 3 * 60 * 1000),
        reactions: [{ emoji: '🔥', userId: wow.userId, username: 'wow' }]
      },
      {
        roomId,
        senderId: wow.userId,
        senderName: wow.displayName || 'Elena Vance',
        content: JSON.stringify({ text: "Ready for the YC submission video! Let's show off the voice stage and theme customization next 🚀" }),
        createdAt: new Date(now - 1 * 60 * 1000),
        reactions: [
          { emoji: '🚀', userId: soly.userId, username: 'soly' },
          { emoji: '❤️', userId: wow.userId, username: 'wow' }
        ]
      }
    ];

    await Message.insertMany(demoMessages);
    console.log('Inserted pristine demo messages');

    // Update conversation entry
    await Conversation.findOneAndUpdate(
      { roomId },
      {
        $set: {
          roomId,
          participants: [soly.userId, wow.userId],
          status: 'accepted',
          isOneTimeMessage: false,
          initiatedBy: soly.userId,
          updatedAt: new Date()
        }
      },
      { upsert: true }
    );
  }

  // 7. Add mutual note reactions in Active Now
  if (soly && wow) {
    // Soly reacted to wow's note with ❤️
    if (wow.note) {
      wow.note.reactions = [
        {
          userId: soly.userId,
          username: 'soly',
          displayName: 'Soly',
          avatar: soly.avatar,
          emoji: '❤️',
          createdAt: new Date()
        }
      ];
      await User.updateOne({ userId: wow.userId }, { $set: { 'note.reactions': wow.note.reactions } });
    }

    // Wow reacted to soly's note with 🚀
    if (soly.note) {
      soly.note.reactions = [
        {
          userId: wow.userId,
          username: 'wow',
          displayName: 'Elena Vance',
          avatar: wow.avatar,
          emoji: '🚀',
          createdAt: new Date()
        }
      ];
      await User.updateOne({ userId: soly.userId }, { $set: { 'note.reactions': soly.note.reactions } });
    }
    console.log('Set mutual note reactions');
  }

  // 8. Populate a clean demo Space with custom emojis
  let space = await Space.findOne({ name: 'Space Community' });
  if (!space) {
    console.log('Creating demo Space: Space Community...');
    space = new Space({
      name: 'Space Community',
      icon: 'https://images.unsplash.com/photo-1451187580459-43490279c0fa?auto=format&fit=crop&w=128&q=80',
      description: 'The official home of Space creators and explorers 🌌',
      isPublic: true,
      ownerId: soly?.userId || '475851971417477120',
      members: demoUserIds.map(uid => ({
        userId: uid,
        roleIds: [],
        temporaryRoleAssignments: [],
        nickname: '',
        joinedAt: new Date()
      })),
      channels: [
        { id: 'ch_announcements', name: 'announcements', type: 'announcement', topic: 'Important updates & releases', categoryId: '', position: 0, slowmodeSeconds: 0, nsfw: false, forumTags: [], permissionOverwrites: [] },
        { id: 'ch_general', name: 'general', type: 'text', topic: 'General conversations & vibes', categoryId: '', position: 1, slowmodeSeconds: 0, nsfw: false, forumTags: [], permissionOverwrites: [] },
        { id: 'ch_design', name: 'design-showcase', type: 'text', topic: 'Frutiger Aero mockups & UI ideas', categoryId: '', position: 2, slowmodeSeconds: 0, nsfw: false, forumTags: [], permissionOverwrites: [] },
        { id: 'ch_lounge', name: 'Voice Lounge', type: 'voice', topic: 'Chill and talk', categoryId: '', position: 3, slowmodeSeconds: 0, nsfw: false, forumTags: [], permissionOverwrites: [] }
      ],
      emojis: [
        { id: 'em_sparkle', name: 'sparkle', url: 'https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/72x72/2728.png', creatorId: soly?.userId || '', createdAt: new Date() },
        { id: 'em_rocket', name: 'rocket', url: 'https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/72x72/1f680.png', creatorId: soly?.userId || '', createdAt: new Date() },
        { id: 'em_heart', name: 'heart_bubble', url: 'https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/72x72/1f496.png', creatorId: soly?.userId || '', createdAt: new Date() },
        { id: 'em_flame', name: 'fire_aero', url: 'https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/72x72/1f525.png', creatorId: soly?.userId || '', createdAt: new Date() }
      ],
      stickers: []
    });
    await space.save();
    console.log('Created Space Community successfully');
  } else {
    // Ensure demo emojis are present
    space.emojis = [
      { id: 'em_sparkle', name: 'sparkle', url: 'https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/72x72/2728.png', creatorId: soly?.userId || '', createdAt: new Date() },
      { id: 'em_rocket', name: 'rocket', url: 'https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/72x72/1f680.png', creatorId: soly?.userId || '', createdAt: new Date() },
      { id: 'em_heart', name: 'heart_bubble', url: 'https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/72x72/1f496.png', creatorId: soly?.userId || '', createdAt: new Date() },
      { id: 'em_flame', name: 'fire_aero', url: 'https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/72x72/1f525.png', creatorId: soly?.userId || '', createdAt: new Date() }
    ];
    // Ensure all demo members are in the space
    for (const uid of demoUserIds) {
      if (!space.members.some(m => m.userId === uid)) {
        space.members.push({
          userId: uid,
          roleIds: [],
          temporaryRoleAssignments: [],
          nickname: '',
          joinedAt: new Date()
        });
      }
    }
    await space.save();
    console.log('Updated Space Community with demo assets and members');
  }

  await mongoose.disconnect();
  console.log('--- ALL DEMO PREPARATION COMPLETE ---');
}

run().catch(err => {
  console.error('Preparation error:', err);
  process.exit(1);
});
