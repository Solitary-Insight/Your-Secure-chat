const db=require("../config/firebase.js")
function attachCallDeleteListener() {
    const callsRef = db.ref("chats/calls");
  
    callsRef.on("child_removed", async (snapshot) => {
      const call = snapshot.val();
      const callId = snapshot.key;
  
      console.log("❌ Call deleted:", callId, call);
  
      if (call && call.callerId && call.calleeId) {
        const updates = {};
        updates[`chats/users/${call.callerId}/callInfo`] = null;
        updates[`chats/users/${call.calleeId}/callInfo`] = null;
  
        try {
          await db.ref().update(updates);
          console.log("✅ Cleaned callInfo for caller and callee:", call.callerId, call.calleeId);
        } catch (err) {
          console.error("❌ Error cleaning callInfo:", err.message);
        }
      }
    });
  }

  module.exports=attachCallDeleteListener