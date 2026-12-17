const ioClient = require('../homepage/node_modules/socket.io-client');
const jwt = require('../backend/node_modules/jsonwebtoken');
const dotenv = require('../backend/node_modules/dotenv');
dotenv.config({ path: 'backend/.env' });

const secret = process.env.JWT_SECRET;

function generateToken(id, userId, username) {
  return jwt.sign(
    {
      id,
      userId,
      username,
      provider: 'local',
      role: 'user'
    },
    secret,
    { expiresIn: '7d' }
  );
}

const users = [
  {
    name: 'Elena Vance',
    id: '6a9dee8fd330a35c199b199c',
    userId: '487394563821015040',
    username: 'wow'
  },
  {
    name: 'Marcus Chen',
    id: '6acb22da87867196a0d014cb',
    userId: '499820218529484800',
    username: 'marcus'
  }
];

const sockets = [];

users.forEach(u => {
  const token = generateToken(u.id, u.userId, u.username);
  const socket = ioClient.io('http://localhost:3000', {
    auth: { token },
    reconnection: true,
    reconnectionDelay: 2000
  });

  socket.on('connect', () => {
    console.log(`[ONLINE] ${u.name} (@${u.username}) connected as online.`);
  });

  socket.on('disconnect', () => {
    console.log(`[OFFLINE] ${u.name} disconnected.`);
  });

  sockets.push(socket);
});

console.log('Demo online keeper is active for Elena Vance and Marcus Chen.');

// Keep process running
process.stdin.resume();
