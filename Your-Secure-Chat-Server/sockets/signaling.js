const { updateLiveUserSdp } = require("../models/liveUsers");

function signalingHandler(io) {
  io.on("connection", (socket) => {
    console.log("📡 Signaling socket connected:", socket.id);

    socket.on("offer", ({ target, payload }) => {
      io.to(target).emit("offer", { from: socket.id, payload });
    });

    socket.on("answer", ({ target, payload }) => {
      io.to(target).emit("answer", { from: socket.id, payload });
    });

    socket.on("candidate", ({ target, payload }) => {
      io.to(target).emit("candidate", { from: socket.id, payload });
    });

    socket.on("sdp", ({ sdp }) => {
      updateLiveUserSdp(socket.id, sdp);
    });

    socket.on("disconnect", () => {
      console.log("❌ Signaling socket disconnected:", socket.id);
    });
  });
}

module.exports = signalingHandler;
