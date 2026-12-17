const mongoose = require('../backend/node_modules/mongoose');
const dotenv = require('../backend/node_modules/dotenv');
dotenv.config({ path: 'backend/.env' });

async function seedRoles() {
  await mongoose.connect(process.env.MONGODB_URI);
  const { SPACE_PERMISSIONS } = await import('../backend/dist/models/Space.js');

  const basePermissions = 
    SPACE_PERMISSIONS.VIEW_CHANNEL | 
    SPACE_PERMISSIONS.SEND_MESSAGES | 
    SPACE_PERMISSIONS.READ_MESSAGE_HISTORY | 
    SPACE_PERMISSIONS.ADD_REACTIONS | 
    SPACE_PERMISSIONS.ATTACH_FILES | 
    SPACE_PERMISSIONS.EMBED_LINKS | 
    SPACE_PERMISSIONS.CONNECT | 
    SPACE_PERMISSIONS.SPEAK | 
    SPACE_PERMISSIONS.CHANGE_NICKNAME | 
    SPACE_PERMISSIONS.CREATE_PUBLIC_THREADS | 
    SPACE_PERMISSIONS.SEND_MESSAGES_IN_THREADS |
    SPACE_PERMISSIONS.USE_EXTERNAL_EMOJIS |
    SPACE_PERMISSIONS.SEND_STICKERS;

  const allPermissions = Object.values(SPACE_PERMISSIONS).reduce((a, b) => a | b, 0);

  const roles = [
    {
      id: 'everyone',
      name: '@everyone',
      color: '#99aab5',
      permissions: basePermissions,
      position: 0,
      hoist: false,
      mentionable: false
    },
    {
      id: 'admin_role',
      name: 'Space Admin',
      color: '#5865F2',
      permissions: allPermissions,
      position: 1,
      hoist: true,
      mentionable: true
    }
  ];

  await mongoose.connection.collection('spaces').updateOne(
    { name: 'Space Community' },
    {
      $set: {
        roles: roles,
        ownerId: '475851971417477120'
      }
    }
  );

  console.log('Seeded roles successfully into Space Community');
  const space = await mongoose.connection.collection('spaces').findOne({ name: 'Space Community' });
  console.log('Roles now in Space Community:', space.roles.map(r => ({ name: r.name, permissions: r.permissions })));
  await mongoose.disconnect();
}
seedRoles().catch(console.error);
