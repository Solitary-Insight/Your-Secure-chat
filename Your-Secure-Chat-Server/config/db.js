const sqlite3 = require("sqlite3").verbose();

const db = new sqlite3.Database("./users.db", (err) => {
  if (err) {
    console.error("❌ Database connection error:", err.message);
  } else {
    console.log("✅ Connected to SQLite database");
  }
});

// Create tables if not exists
db.serialize(() => {
  // Auth users
  db.run(`
    CREATE TABLE IF NOT EXISTS users (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      username TEXT UNIQUE NOT NULL,
      email TEXT,
      password TEXT NOT NULL
    )
  `);

  // Track active socket connections
  db.run(`
    CREATE TABLE IF NOT EXISTS connected_users (
      user_id TEXT PRIMARY KEY,
      socket_id TEXT NOT NULL,
      connected_at DATETIME DEFAULT CURRENT_TIMESTAMP
    )
  `);

  // Track room memberships
  db.run(`
    CREATE TABLE IF NOT EXISTS rooms (
      room_id TEXT NOT NULL,
      user_id TEXT NOT NULL,
      PRIMARY KEY (room_id, user_id)
    )
  `);
});

module.exports = db;
