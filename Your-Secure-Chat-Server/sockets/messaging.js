const { randomUUID } = require("crypto");
const connectedUsers = require("../config/db/connectedUsers");
const rooms = require("../config/db/rooms");
const { setData, updateData, pushData, removeData, createKey } = require("../config/firebaseHelper");
// Map<messageId, { timeout: Timeout, socketId: string, message: Object }>
const pendingMessages = new Map();

module.exports = (io) => {
  io.on("connection", (socket) => {
    console.log("⚡ New socket connected:", socket.id);

    // User joins with their ID
    socket.on("join", ({ userId }) => {
      if (!userId) return;
      connectedUsers.addOrUpdate(userId, socket.id, (err) => {
        if (err) console.error("❌ DB error join:", err.message);
        else console.log(`✅ User ${userId} connected with socket ${socket.id}`);
      });
    });

    // Join a room
    socket.on("join-room", ({ roomId, userId }) => {
      if (!roomId || !userId) return;
      socket.join(roomId);
      rooms.addUser(roomId, userId, (err) => {
        if (err) console.error("❌ DB error join-room:", err.message);
        else console.log(`✅ User ${userId} joined room ${roomId}`);
      });
    });

    // Send a message
    socket.on("send-message", ({id, roomId, sender, to, text, timestamp, isEncrypted, isDecrypted,call_key,message_type }) => {
      if (!roomId || !sender || !to || !text) return;

      const message = { id, roomId, sender, to, text, timestamp,message_type, isEncrypted, isDecrypted,call_key };
      console.log('send-message_type', message_type)
      connectedUsers.getSocketByUser(to, (err, row) => {
        if (err) {
          console.error("❌ DB error send-message:", err.message);
          return;
        }

        if (row && row.socket_id) {
          io.to(row.socket_id).emit("receive-message", message);
          console.log(`📩 Message delivered to ${to}`);

          // Save to pending
          const timeout = setTimeout(() => {
            handleUnacknowledgedMessage(message, row.socket_id,call_key);
          }, 3000);

          pendingMessages.set(id, { timeout, socketId: row.socket_id, message });
        } else {
            handleUnacknowledgedMessage(message,null,call_key);

          console.log(`❌ User ${to} not connected. Message from ${sender}: "${text}"`);
        }
      });
    });

    // Acknowledge message
    socket.on("ack-message", ({ id }) => {
      if (pendingMessages.has(id)) {
        const { timeout } = pendingMessages.get(id);
        clearTimeout(timeout);
        pendingMessages.delete(id);
        console.log(`✅ Ack received for message ${id}`);
      }
    });

    // Handle disconnect
    socket.on("disconnect", () => {
      connectedUsers.removeBySocket(socket.id, (err) => {
        if (err) console.error("❌ DB error disconnect:", err.message);
        else console.log(`🛑 Socket ${socket.id} disconnected`);
      });
    });
  });
};

// Handle unacknowledged messages
async function handleUnacknowledgedMessage(message, socketId) {
  console.log(`⚠️ Unacknowledged message ${message.id} from ${message.sender} → ${message.to}`);
  try {

    const key=createKey("chats/calls")
    message.call_key=key
// Push (auto-ID)
const msgKey = await pushData(`chats/rooms/${message.roomId}/messages`, 
    message
);
  console.log("Message Pushed in Firbase : ", msgKey);
  
  pendingMessages.delete(message.id);
    
  } catch (error) {
    console.log('error', JSON.stringify(error, null, 2))
  }
  // Remove from map

  // Mark user disconnected
  connectedUsers.removeBySocket(socketId, (err) => {
    if (err) console.error("❌ Error marking user disconnected:", err.message);
    else console.log(`🚪 User ${message.to} marked disconnected due to no ACK`);
  });
}
