const db = require("../config/db");

// Add or update a live user
function addLiveUser(id, name) {
  const query = `
    INSERT INTO live_users (id, name)
    VALUES (?, ?)
    ON CONFLICT(id) DO UPDATE SET name = excluded.name, connected_at = CURRENT_TIMESTAMP
  `;
  db.run(query, [id, name], (err) => {
    if (err) console.error("❌ addLiveUser:", err.message);
  });
}

// Remove a live user
function removeLiveUser(id) {
  db.run("DELETE FROM live_users WHERE id = ?", [id], (err) => {
    if (err) console.error("❌ removeLiveUser:", err.message);
  });
}

// Update SDP (optional)
function updateLiveUserSdp(id, sdp) {
  db.run("UPDATE live_users SET sdp = ? WHERE id = ?", [sdp, id], (err) => {
    if (err) console.error("❌ updateLiveUserSdp:", err.message);
  });
}

// Get all live users
function getLiveUsers(callback) {
  db.all("SELECT * FROM live_users", [], (err, rows) => {
    if (err) {
      console.error("❌ getLiveUsers:", err.message);
      callback([]);
    } else {
      callback(rows);
    }
  });
}

module.exports = { addLiveUser, removeLiveUser, updateLiveUserSdp, getLiveUsers };
