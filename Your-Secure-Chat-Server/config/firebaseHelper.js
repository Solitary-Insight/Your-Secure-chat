// firebaseHelper.js
const db = require("./firebase");

/**
 * Write/overwrite data at a reference
 * @param {string} path - database path, e.g. "/messages/room123/msg1"
 * @param {Object} data - object to store
 * @returns {Promise<void>}
 */
function setData(path, data) {
  return db.ref(path).set(data);
}

/**
 * Update specific fields at a reference
 * @param {string} path - database path
 * @param {Object} updates - partial object to merge
 * @returns {Promise<void>}
 */
function updateData(path, updates) {
  return db.ref(path).update(updates);
}

/**
 * Push (auto-generate unique key) under a path
 * @param {string} path - database path
 * @param {Object} data - object to push
 * @returns {Promise<string>} - returns the generated key
 */
async function pushData(path, data) {
  const ref = db.ref(path).push();
  await ref.set(data);
  return ref.key;
}

/**
 * Remove data from a reference
 * @param {string} path - database path
 * @returns {Promise<void>}
 */
function removeData(path) {
  return db.ref(path).remove();
}

function createKey(path) {
  return db.ref(path).push().key;
}

module.exports = {
  setData,
  updateData,
  pushData,
  removeData,
  createKey
};
