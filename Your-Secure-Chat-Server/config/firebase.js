// config/firebase.js
const admin = require("firebase-admin");
const path = require("path");

// Service account key JSON (download from Firebase console)
const serviceAccount = require(path.join(__dirname, "firebase_service_key.json"));

if (!admin.apps.length) {
  admin.initializeApp({
    credential: admin.credential.cert(serviceAccount),
    databaseURL: "https://the-insight-circle-default-rtdb.firebaseio.com", // 👈 replace with your RTDB URL
  });
}

const db = admin.database();
module.exports = db;
