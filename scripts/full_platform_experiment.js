const http = require('http');
const ioClient = require('../homepage/node_modules/socket.io-client');
const mongoose = require('../backend/node_modules/mongoose');
const dotenv = require('../backend/node_modules/dotenv');
dotenv.config({ path: 'backend/.env' });

const BASE_URL = 'http://127.0.0.1:3000';
const results = {
  passed: [],
  failed: [],
  improvements: [],
  bugs: []
};

function pass(name, details = '') {
  results.passed.push({ name, details });
  console.log(`[PASS] ${name} ${details ? '(' + details + ')' : ''}`);
}

function fail(name, error) {
  results.failed.push({ name, error: typeof error === 'object' ? JSON.stringify(error) : String(error) });
  console.error(`[FAIL] ${name} -> ${typeof error === 'object' ? JSON.stringify(error) : error}`);
}

function request(method, path, data = null, token = null) {
  return new Promise((resolve, reject) => {
    const payload = data ? JSON.stringify(data) : null;
    const headers = {
      'Accept': 'application/json'
    };
    if (payload) {
      headers['Content-Type'] = 'application/json';
      headers['Content-Length'] = Buffer.byteLength(payload, 'utf8');
    }
    if (token) {
      headers['Authorization'] = `Bearer ${token}`;
    }

    const req = http.request({
      hostname: '127.0.0.1',
      port: 3000,
      path,
      method,
      headers
    }, res => {
      let body = '';
      res.on('data', chunk => body += chunk);
      res.on('end', () => {
        try {
          const json = body ? JSON.parse(body) : null;
          resolve({ status: res.statusCode, headers: res.headers, data: json, raw: body });
        } catch (e) {
          resolve({ status: res.statusCode, headers: res.headers, data: null, raw: body });
        }
      });
    });

    req.on('error', reject);
    if (payload) req.write(payload);
    req.end();
  });
}

async function runExperiment() {
  console.log('====================================================');
  console.log('       STARTING COMPREHENSIVE PLATFORM AUDIT        ');
  console.log('====================================================\n');

  const ts = Date.now().toString().slice(-6);
  const userA = {
    username: `alice_${ts}`,
    email: `alice_${ts}@test.io`,
    password: `Password123!_${ts}`,
    displayName: `Alice Walker`,
    token: null,
    userId: null,
    socket: null
  };
  const userB = {
    username: `bob_${ts}`,
    email: `bob_${ts}@test.io`,
    password: `Password123!_${ts}`,
    displayName: `Bob Builder`,
    token: null,
    userId: null,
    socket: null
  };

  let spaceId = null;
  let vipChanId = null;
  let groupId = null;
  let dmRoomId = null;

  try {
    // ----------------------------------------------------
    // PHASE 1: AUTHENTICATION & ONBOARDING
    // ----------------------------------------------------
    console.log('\n--- 1. Testing Registration, Login & Keys ---');
    
    // Register Alice
    const regA = await request('POST', '/api/auth/signup', {
      username: userA.username,
      email: userA.email,
      password: userA.password
    });
    if (regA.status === 201 && regA.data?.ok) {
      userA.token = regA.data.token;
      userA.userId = regA.data.user.userId;
      pass('Register User A (Alice)', `userId: ${userA.userId}`);
    } else {
      fail('Register User A', regA.raw);
    }

    // Register Bob
    const regB = await request('POST', '/api/auth/signup', {
      username: userB.username,
      email: userB.email,
      password: userB.password
    });
    if (regB.status === 201 && regB.data?.ok) {
      userB.token = regB.data.token;
      userB.userId = regB.data.user.userId;
      pass('Register User B (Bob)', `userId: ${userB.userId}`);
    } else {
      fail('Register User B', regB.raw);
    }

    // Duplicate Username Check
    const dupReg = await request('POST', '/api/auth/signup', {
      username: userA.username,
      email: `other_${ts}@test.io`,
      password: 'SomePassword123!'
    });
    if (dupReg.status === 400 || dupReg.status === 409) {
      pass('Duplicate Username Protection', `Status: ${dupReg.status}`);
    } else {
      fail('Duplicate Username Protection', `Unexpected status: ${dupReg.status}`);
    }

    // Login Alice
    const loginA = await request('POST', '/api/auth/login', {
      identifier: userA.username,
      password: userA.password
    });
    if (loginA.status === 200 && loginA.data?.ok && loginA.data.token) {
      pass('Login Alice with valid credentials', `Token issued`);
    } else {
      fail('Login Alice', loginA.raw);
    }

    // Login with Wrong Password
    const badLogin = await request('POST', '/api/auth/login', {
      identifier: userA.username,
      password: 'WrongPassword123!'
    });
    if (badLogin.status === 401 || badLogin.status === 400) {
      pass('Reject Invalid Password', `Status: ${badLogin.status}`);
    } else {
      fail('Reject Invalid Password', `Unexpected status: ${badLogin.status}`);
    }

    // Update Profile (Display Name, Bio, Avatar)
    const updateProf = await request('PATCH', '/api/auth/profile', {
      displayName: userA.displayName,
      bio: 'Exploring Space with E2EE encryption!',
      avatar: 'https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=256&q=80'
    }, userA.token);
    if (updateProf.status === 200 && updateProf.data?.user?.displayName === userA.displayName) {
      pass('Update Profile (PATCH /api/auth/profile)');
    } else {
      fail('Update Profile', updateProf.raw);
    }

    // Store E2EE Key Pair
    const dummyPublicKey = 'MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA123testPublicKey';
    const dummyEncryptedPrivateKey = 'dummyEncryptedPrivateKeyBlob==';
    const keyUpdate = await request('POST', '/api/auth/user/public-key', {
      publicKey: dummyPublicKey,
      encryptedPrivateKey: dummyEncryptedPrivateKey,
      keySalt: 'salt123456'
    }, userA.token);
    if (keyUpdate.status === 200 && keyUpdate.data?.ok) {
      pass('Store E2EE Public/Private Key Pair');
    } else {
      fail('Store E2EE Key Pair', keyUpdate.raw);
    }

    // Fetch Public Key of User A
    const pubKeyGet = await request('GET', `/api/auth/user/${userA.userId}/public-key`, null, userB.token);
    if (pubKeyGet.status === 200 && pubKeyGet.data?.publicKey === dummyPublicKey) {
      pass('Fetch User Public Key for E2EE Handshake');
    } else {
      fail('Fetch User Public Key', pubKeyGet.raw);
    }

    // ----------------------------------------------------
    // PHASE 2: FRIENDS & SOCIAL RELATIONSHIPS
    // ----------------------------------------------------
    console.log('\n--- 2. Testing Friends & Friend Requests ---');

    // Alice sends friend request to Bob
    const sendReq = await request('POST', '/api/auth/friends/request', {
      userId: userB.userId,
      note: 'Hey Bob, let us connect on Space!'
    }, userA.token);
    if (sendReq.status === 200 && sendReq.data?.ok) {
      pass('Send Friend Request Alice -> Bob');
    } else {
      fail('Send Friend Request', sendReq.raw);
    }

    // Duplicate Request Check
    const dupFriendReq = await request('POST', '/api/auth/friends/request', {
      userId: userB.userId
    }, userA.token);
    if (dupFriendReq.status === 400) {
      pass('Duplicate Friend Request Protection');
    } else {
      fail('Duplicate Friend Request Protection', `Unexpected status: ${dupFriendReq.status}`);
    }

    // Bob checks pending requests
    const getPending = await request('GET', '/api/auth/friends/pending', null, userB.token);
    const hasIncoming = (getPending.data?.requests || getPending.data?.incoming || []).some(r => r.userId === userA.userId);
    if (getPending.status === 200 && hasIncoming) {
      pass('Bob receives incoming friend request in pending list');
    } else {
      fail('Bob checks pending requests', getPending.raw);
    }

    // Bob accepts friend request
    const acceptReq = await request('POST', '/api/auth/friends/accept', {
      userId: userA.userId
    }, userB.token);
    if (acceptReq.status === 200 && acceptReq.data?.ok) {
      pass('Bob accepts Alice friend request');
    } else {
      fail('Accept Friend Request', acceptReq.raw);
    }

    // Verify mutual contacts in conversations list
    const convosA = await request('GET', '/api/auth/conversations', null, userA.token);
    const convosB = await request('GET', '/api/auth/conversations', null, userB.token);
    const aliceHasBob = convosA.data?.conversations?.some(c => c.otherUser?.userId === userB.userId);
    const bobHasAlice = convosB.data?.conversations?.some(c => c.otherUser?.userId === userA.userId);
    if (aliceHasBob && bobHasAlice) {
      pass('Mutual Contacts Verified in Conversations list');
    } else {
      fail('Mutual Contacts Verification', `Alice has Bob: ${aliceHasBob}, Bob has Alice: ${bobHasAlice}`);
    }

    // ----------------------------------------------------
    // PHASE 3: DIRECT MESSAGES & E2EE ENVELOPE
    // ----------------------------------------------------
    console.log('\n--- 3. Testing Direct Messaging & E2EE Encryption ---');
    dmRoomId = [userA.userId, userB.userId].sort().join('_');

    // Alice sends E2EE message to Bob
    const msg1Content = JSON.stringify({
      e2ee: true,
      text: 'Hey Bob, this is a fully encrypted E2EE message over Space!',
      v: 2
    });
    const sendMsg1 = await request('POST', '/api/messages', {
      roomId: dmRoomId,
      content: msg1Content
    }, userA.token);
    let msg1Id = null;
    if (sendMsg1.status === 201 && sendMsg1.data?.ok && sendMsg1.data.message?.id) {
      msg1Id = sendMsg1.data.message.id;
      pass('Alice sends E2EE Message to Bob', `msgId: ${msg1Id}`);
    } else {
      fail('Alice sends E2EE Message', sendMsg1.raw);
    }

    // Security Test: Unencrypted message rejected
    const unencryptedMsg = await request('POST', '/api/messages', {
      roomId: dmRoomId,
      content: 'Raw unencrypted plain text'
    }, userA.token);
    if (unencryptedMsg.status === 400 && unencryptedMsg.data?.message?.includes('encrypted')) {
      pass('Zero-Knowledge Security Check: Unencrypted message rejected by backend (400)');
    } else {
      fail('Unencrypted message rejection', `Expected 400, got: ${unencryptedMsg.status}`);
    }

    // Bob replies to Alice message
    const msg2Content = JSON.stringify({
      e2ee: true,
      text: 'Got your encrypted message Alice! E2EE verified.',
      v: 2
    });
    const sendReply = await request('POST', '/api/messages', {
      roomId: dmRoomId,
      content: msg2Content,
      replyTo: msg1Id
    }, userB.token);
    let msg2Id = null;
    if (sendReply.status === 201 && sendReply.data?.ok && sendReply.data.message?.replyTo === msg1Id) {
      msg2Id = sendReply.data.message.id;
      pass('Bob replies to Alice with replyTo reference');
    } else {
      fail('Bob replies to Alice message', sendReply.raw);
    }

    // Alice reacts to Bob message with 🚀
    const react1 = await request('POST', `/api/messages/${msg2Id}/react`, {
      emoji: '🚀'
    }, userA.token);
    if (react1.status === 200 && react1.data?.ok && react1.data.reactions?.some(r => r.emoji === '🚀')) {
      pass('Alice reacts with 🚀 to Bob message');
    } else {
      fail('Alice reacts to Bob message', react1.raw);
    }

    // Alice toggles off reaction
    const reactToggle = await request('POST', `/api/messages/${msg2Id}/react`, {
      emoji: '🚀'
    }, userA.token);
    if (reactToggle.status === 200 && reactToggle.data?.ok && !reactToggle.data.reactions?.some(r => r.emoji === '🚀' && r.userId === userA.userId)) {
      pass('Reaction toggles off cleanly');
    } else {
      fail('Reaction toggle off', reactToggle.raw);
    }

    // Pin message in private conversation (Bob saves/pins it)
    const pinMsg = await request('POST', '/api/pins/private', {
      messageId: msg1Id,
      kind: 'pin',
      roomId: dmRoomId
    }, userB.token);
    if (pinMsg.status === 201 && pinMsg.data?.ok) {
      pass('Pin message in DM room');
    } else {
      fail('Pin message', pinMsg.raw);
    }

    // Fetch pins for Bob
    const getPins = await request('GET', `/api/pins/private?kind=pin&roomId=${dmRoomId}`, null, userB.token);
    if (getPins.status === 200 && getPins.data?.items?.some(p => p.messageId === msg1Id)) {
      pass('Fetch pinned messages for user');
    } else {
      fail('Fetch pinned messages', getPins.raw);
    }

    // Unpin message
    const unpinMsg = await request('DELETE', `/api/pins/private/${msg1Id}?kind=pin`, null, userB.token);
    if (unpinMsg.status === 200 && unpinMsg.data?.ok) {
      pass('Unpin message in DM room');
    } else {
      fail('Unpin message', unpinMsg.raw);
    }

    // Alice edits her message (PUT /api/messages/:id)
    const editedContent = JSON.stringify({
      e2ee: true,
      text: 'Hey Bob, this is an EDITED encrypted message!',
      v: 2
    });
    const editMsg = await request('PUT', `/api/messages/${msg1Id}`, {
      content: editedContent
    }, userA.token);
    if (editMsg.status === 200 && editMsg.data?.ok) {
      pass('Alice edits message successfully (PUT /api/messages/:id)');
    } else {
      fail('Alice edits message', editMsg.raw);
    }

    // Delete message
    const delMsg = await request('DELETE', `/api/messages/${msg2Id}`, null, userB.token);
    if (delMsg.status === 200 && delMsg.data?.ok) {
      pass('Bob deletes his sent message (DELETE /api/messages/:id)');
    } else {
      fail('Bob deletes message', delMsg.raw);
    }

    // ----------------------------------------------------
    // PHASE 4: ACTIVE NOW & NOTE SYSTEM
    // ----------------------------------------------------
    console.log('\n--- 4. Testing Notes & Real-time Active Now ---');

    // Connect Bob socket to mark online
    userB.socket = ioClient.io(BASE_URL, {
      auth: { token: userB.token },
      transports: ['websocket']
    });

    await new Promise((resolve) => {
      userB.socket.on('connect', () => {
        pass('Bob Socket Connected & Online');
        resolve();
      });
      setTimeout(resolve, 2000);
    });

    // Bob creates a status note
    const createNote = await request('POST', '/api/auth/user/note', {
      text: 'Vibing to synthwave 🌌',
      emoji: '🎵',
      duration: '1day'
    }, userB.token);
    if (createNote.status === 200 && createNote.data?.ok) {
      pass('Bob creates status note with emoji 🎵');
    } else {
      fail('Bob creates status note', createNote.raw);
    }

    // Alice queries Active Now activity
    const getAct = await request('GET', '/api/auth/notes/activity', null, userA.token);
    const bobAct = getAct.data?.users?.find(u => u.userId === userB.userId);
    if (getAct.status === 200 && bobAct && bobAct.note?.text === 'Vibing to synthwave 🌌') {
      pass('Alice sees Bob in Active Now rail with status note');
    } else {
      fail('Alice sees Bob in Active Now', getAct.raw);
    }

    // Alice reacts to Bob's note
    const reactNote = await request('POST', `/api/auth/user/${userB.userId}/note/react`, {
      emoji: '🔥'
    }, userA.token);
    if (reactNote.status === 200 && reactNote.data?.ok) {
      pass('Alice reacts to Bob note with 🔥');
    } else {
      fail('Alice reacts to Bob note', reactNote.raw);
    }

    // ----------------------------------------------------
    // PHASE 5: SPACES, CHANNELS, ROLES & PERMISSIONS
    // ----------------------------------------------------
    console.log('\n--- 5. Testing Spaces, Channels & Permissions ---');

    // Alice creates Space
    const createSpace = await request('POST', '/api/spaces', {
      name: `Expedition_${ts}`,
      description: 'A community for modern web explorers.',
      isPublic: true,
      scope: 'community'
    }, userA.token);
    if (createSpace.status === 201 && createSpace.data?.ok) {
      spaceId = String(createSpace.data.space._id || createSpace.data.space.id);
      pass('Alice creates Space (Expedition)', `spaceId: ${spaceId}`);
    } else {
      fail('Alice creates Space', createSpace.raw);
    }

    // Bob joins Alice Space via join-public
    const joinBob = await request('POST', `/api/spaces/${spaceId}/join-public`, {}, userB.token);
    if (joinBob.status === 200 && joinBob.data?.ok) {
      pass('Bob joins Space via public join');
    } else {
      fail('Bob joins Space', joinBob.raw);
    }

    // Create a restricted announcement channel in Space
    const createChan = await request('POST', `/api/spaces/${spaceId}/channels`, {
      name: 'vip-announcements',
      type: 'announcement',
      topic: 'VIP alerts only'
    }, userA.token);
    if (createChan.status === 201 && createChan.data?.ok) {
      vipChanId = String(createChan.data.channel._id || createChan.data.channel.id);
      pass('Create Channel: vip-announcements', `channelId: ${vipChanId}`);
    } else {
      fail('Create Channel', createChan.raw);
    }

    // Create VIP role
    const createRole = await request('POST', `/api/spaces/${spaceId}/roles`, {
      name: 'VIP Member',
      color: '#FFD700',
      permissions: 104324163
    }, userA.token);
    let roleId = null;
    if (createRole.status === 201 && createRole.data?.ok) {
      roleId = String(createRole.data.role._id || createRole.data.role.id);
      pass('Create Space Role: VIP Member', `roleId: ${roleId}`);
    } else {
      fail('Create Space Role', createRole.raw);
    }

    // Deny SEND_MESSAGES to @everyone on vip-announcements
    const setOverwrite = await request('PATCH', `/api/spaces/${spaceId}/channels/${vipChanId}`, {
      permissionOverwrites: [
        { roleId: 'everyone', allow: 0, deny: 1 << 1 }
      ]
    }, userA.token);
    if (setOverwrite.status === 200 && setOverwrite.data?.ok) {
      pass('Set Overwrite: Deny SEND_MESSAGES to @everyone');
    } else {
      fail('Set Permission Overwrite', setOverwrite.raw);
    }

    // Bob (regular member without role) tries to post in vip-announcements -> 403 Forbidden
    const bobPostBlocked = await request('POST', '/api/messages', {
      roomId: `space:${spaceId}:${vipChanId}`,
      content: JSON.stringify({ e2ee: true, text: 'Bob trying to post in VIP channel', v: 2 })
    }, userB.token);
    if (bobPostBlocked.status === 403) {
      pass('Role Enforcement: Non-owner blocked by channel overwrite (403)');
    } else {
      fail('Role Enforcement: Non-owner block failed', `Expected 403, got: ${bobPostBlocked.status}`);
    }

    // Alice (Space Owner) posts in vip-announcements -> 201 (Owner Immunity!)
    const alicePostOwner = await request('POST', '/api/messages', {
      roomId: `space:${spaceId}:${vipChanId}`,
      content: JSON.stringify({ e2ee: true, text: 'Owner announcement: welcome everyone!', v: 2 })
    }, userA.token);
    if (alicePostOwner.status === 201 && alicePostOwner.data?.ok) {
      pass('Owner Immunity: Space Owner posts despite @everyone deny (201)');
    } else {
      fail('Owner Immunity: Owner post failed', alicePostOwner.raw);
    }

    // Assign VIP role to Bob
    const assignRole = await request('PUT', `/api/spaces/${spaceId}/members/${userB.userId}/roles`, {
      roleIds: [roleId]
    }, userA.token);
    if (assignRole.status === 200 && assignRole.data?.ok) {
      pass('Assign VIP Member role to Bob');
    } else {
      fail('Assign VIP Member role', assignRole.raw);
    }

    // Update overwrite to allow VIP role to send messages
    const updateOverwrite = await request('PATCH', `/api/spaces/${spaceId}/channels/${vipChanId}`, {
      permissionOverwrites: [
        { roleId: 'everyone', allow: 0, deny: 1 << 1 },
        { roleId: roleId, allow: 1 << 1, deny: 0 }
      ]
    }, userA.token);
    if (updateOverwrite.status === 200 && updateOverwrite.data?.ok) {
      pass('Allow VIP Role to SEND_MESSAGES in vip-announcements');
    } else {
      fail('Allow VIP Role overwrite', updateOverwrite.raw);
    }

    // Bob (now with VIP role) posts in vip-announcements -> 201 Allowed!
    const bobPostAllowed = await request('POST', '/api/messages', {
      roomId: `space:${spaceId}:${vipChanId}`,
      content: JSON.stringify({ e2ee: true, text: 'Bob posting as VIP member!', v: 2 })
    }, userB.token);
    if (bobPostAllowed.status === 201 && bobPostAllowed.data?.ok) {
      pass('Role Permission: Member with role allow can post successfully (201)');
    } else {
      fail('Role Permission: Member post failed', bobPostAllowed.raw);
    }

    // ----------------------------------------------------
    // PHASE 6: GROUP CHATS
    // ----------------------------------------------------
    console.log('\n--- 6. Testing Group Chats ---');

    // Alice creates group chat with Bob
    const createGroup = await request('POST', '/api/groups/create', {
      name: `Dev Sprint Group_${ts}`,
      memberIds: [userB.userId]
    }, userA.token);
    if ((createGroup.status === 200 || createGroup.status === 201) && createGroup.data?.ok) {
      groupId = String(createGroup.data.group?._id || createGroup.data.group?.id);
      pass('Create Group Chat with Alice & Bob', `groupId: ${groupId}`);
    } else {
      fail('Create Group Chat', createGroup.raw);
    }

    // Send E2EE message to group chat
    const sendGroupMsg = await request('POST', '/api/messages', {
      roomId: groupId,
      content: JSON.stringify({ e2ee: true, text: 'Hello everyone in Dev Sprint Group!', v: 2 })
    }, userA.token);
    if (sendGroupMsg.status === 201 && sendGroupMsg.data?.ok) {
      pass('Send E2EE message to Group Chat');
    } else {
      fail('Send Group Message', sendGroupMsg.raw);
    }

    // Update group details
    const updateGroup = await request('PATCH', `/api/groups/${groupId}/settings`, {
      name: `Dev Sprint Group Alpha_${ts}`,
      description: 'Sprint planning and discussion'
    }, userA.token);
    if (updateGroup.status === 200 && updateGroup.data?.ok) {
      pass('Update Group Chat Name & Description');
    } else {
      fail('Update Group Chat Details', updateGroup.raw);
    }

    // ----------------------------------------------------
    // PHASE 7: WEBRTC & VOICE SIGNALING
    // ----------------------------------------------------
    console.log('\n--- 7. Testing Voice/Video WebRTC Infrastructure ---');

    // Query ICE configuration (STUN/TURN)
    const iceReq = await request('GET', '/api/calls/ice', null, userA.token);
    if (iceReq.status === 200 && iceReq.data?.ok && iceReq.data.iceServers?.length > 0) {
      pass('Fetch ICE / STUN / TURN Server Configuration', `${iceReq.data.iceServers.length} servers configured`);
    } else {
      fail('Fetch ICE Configuration', iceReq.raw);
    }

    // Query Active Calls
    const activeCallsReq = await request('GET', '/api/calls/active', null, userA.token);
    if (activeCallsReq.status === 200 && activeCallsReq.data?.ok) {
      pass('Query Active & Incoming WebRTC Calls');
    } else {
      fail('Query Active Calls', activeCallsReq.raw);
    }

    // Query Space Voice Rooms
    const spaceVoiceReq = await request('GET', `/api/calls/spaces/${spaceId}/voice`, null, userA.token);
    if (spaceVoiceReq.status === 200 && spaceVoiceReq.data?.ok) {
      pass('Query Space Voice Lounges & Stages');
    } else {
      fail('Query Space Voice Rooms', spaceVoiceReq.raw);
    }

    // ----------------------------------------------------
    // CLEANUP TEST DATA
    // ----------------------------------------------------
    console.log('\n--- Cleaning up temporary test entities ---');
    if (userB.socket) userB.socket.disconnect();
    
    await mongoose.connect(process.env.MONGODB_URI);
    await mongoose.connection.collection('users').deleteMany({ username: { $in: [userA.username, userB.username] } });
    await mongoose.connection.collection('authcredentials').deleteMany({ username: { $in: [userA.username, userB.username] } });
    if (spaceId) {
      await mongoose.connection.collection('spaces').deleteOne({ _id: new mongoose.Types.ObjectId(spaceId) });
    }
    if (groupId) {
      await mongoose.connection.collection('groupchats').deleteOne({ _id: new mongoose.Types.ObjectId(groupId) });
    }
    await mongoose.connection.collection('messages').deleteMany({
      roomId: { $in: [dmRoomId, String(groupId), `space:${spaceId}:${vipChanId}`] }
    });
    await mongoose.connection.collection('savedmessages').deleteMany({
      roomId: dmRoomId
    });
    await mongoose.disconnect();
    pass('Cleaned up test users, rooms, and spaces from DB');

  } catch (err) {
    fail('Global Experiment Exception', err);
  }

  // ----------------------------------------------------
  // EXPERIMENT SUMMARY & FINDINGS
  // ----------------------------------------------------
  console.log('\n====================================================');
  console.log('              AUDIT RESULTS SUMMARY                 ');
  console.log('====================================================');
  console.log(`TOTAL PASSED TESTS: ${results.passed.length}`);
  console.log(`TOTAL FAILED TESTS: ${results.failed.length}`);

  if (results.failed.length > 0) {
    console.log('\n--- FAILURES ---');
    results.failed.forEach(f => console.log(`- ${f.name}: ${f.error}`));
  }
}

runExperiment().catch(console.error);
