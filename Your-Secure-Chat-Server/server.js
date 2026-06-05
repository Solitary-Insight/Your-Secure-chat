const express = require("express");
const bodyParser = require("body-parser");
const http = require("http");
const { Server } = require("socket.io");
const path = require('path');
const multer = require('multer');

const storage = multer.diskStorage({
  destination: (req, file, cb) => {
    cb(null, 'uploads/'); 
  },
  filename: (req, file, cb) => {
    // Save with unique name: timestamp + original name
    cb(null, Date.now() + '-' + file.originalname);
  }
});


const upload = multer({ storage: storage });

// 2. Make the "uploads" folder public so Android can access: http://IP:3000/uploads/filename.jpg

const authRoutes = require("./routes/authRoutes");
const liveMonitorHandler = require("./sockets/liveMonitor");
const signalingHandler = require("./sockets/signaling");
const MessagingHandler = require("./sockets/messaging");
const { getLiveUsers } = require("./models/liveUsers");
const  attachCallDeleteListener  = require("./utils/autoCallRemove");

const PORT = process.env.PORT || 3000;
const app = express();
attachCallDeleteListener()
app.use('/uploads', express.static(path.join(__dirname, 'uploads')));

app.use(bodyParser.json());
app.use("/auth", authRoutes);
app.post("/auth/upload", upload.single('file'), (req, res) => {
  if (!req.file) {
      return res.status(400).json({ success: false, message: "No file uploaded" });
  }
  
  // Construct the URL that the Android app will use
  // We return just the filename or the relative path
  const fileUrl = `/uploads/${req.file.filename}`;
  
  res.json({
      success: true,
      url: fileUrl // Example: /uploads/1708512345-image.jpg
  });
});

app.get("/", (_, res) => res.send("✅ Server running"));
app.get("/live-users", (_, res) => {
  getLiveUsers((rows) => res.json(rows));
});

const server = http.createServer(app);

// Two namespaces (or socket servers)
const ioMonitor = new Server(server, { cors: { origin: "*" }, path: "/monitor" });
const ioSignal = new Server(server, { cors: { origin: "*" }, path: "/signal" });
const ioMessaging = new Server(server, { cors: { origin: "*" }, path: "/messaging" });

// Attach handlers

liveMonitorHandler(ioMonitor);
signalingHandler(ioSignal);
MessagingHandler(ioMessaging)

server.listen(PORT, '0.0.0.0', () => {
  console.log(`🚀 Server running on all interfaces at port ${PORT}`);
  console.log(`🏠 Local: http://localhost:${PORT}`);
  console.log(`🌐 Network: http://YOUR_PC_IP:${PORT}`);
});
