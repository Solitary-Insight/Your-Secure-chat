const { addLiveUser, removeLiveUser, getLiveUsers } = require("../models/liveUsers");

function liveMonitorHandler(io) {
  io.on("connection", (socket) => {
    console.log("⚡ Monitor socket connected:", socket.id);
    let username = null;

    socket.on("online", ({ userName }) => {
      username = userName || "anonymous";
      addLiveUser(socket.id, username);

      console.log(`🟢 ${username} online`);
      getLiveUsers((users) => io.emit("live-users", users));
    });

    socket.on("disconnect",  () => {
      console.log("❌ Monitor socket disconnected:", socket.id);
      removeLiveUser(socket.id);
       getLiveUsers((users) =>{console.log('users', JSON.stringify(users, null, 2)); return  io.emit("live-users", users)});
    });
  });
}

module.exports = liveMonitorHandler;
