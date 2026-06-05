const db = require("../db");

module.exports = {
  addUser(roomId, userId, cb) {
    db.run(
      `INSERT OR IGNORE INTO rooms (room_id, user_id) VALUES (?, ?)`,
      [roomId, userId],
      cb
    );
  },

  removeUser(roomId, userId, cb) {
    db.run(
      `DELETE FROM rooms WHERE room_id = ? AND user_id = ?`,
      [roomId, userId],
      cb
    );
  },

  getUsers(roomId, cb) {
    db.all(
      `SELECT user_id FROM rooms WHERE room_id = ?`,
      [roomId],
      cb
    );
  }
};
