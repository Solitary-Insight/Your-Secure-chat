const db = require("../db");

module.exports = {
  addOrUpdate(userId, socketId, cb) {
    db.run(
      `INSERT OR REPLACE INTO connected_users (user_id, socket_id) VALUES (?, ?)`,
      [userId, socketId],
      cb
    );
  },

  removeBySocket(socketId, cb) {
    db.run(
      `DELETE FROM connected_users WHERE socket_id = ?`,
      [socketId],
      cb
    );
  },

  getSocketByUser(userId, cb) {
    db.get(
      `SELECT socket_id FROM connected_users WHERE user_id = ?`,
      [userId],
      cb
    );
  }
};
