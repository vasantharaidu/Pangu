const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-907d30a6-e6e5-46c2-9219-9e53d1c984dd";
const db = getFirestore(undefined, DATABASE_ID);

function chunks(values, size) {
  const result = [];
  for (let i = 0; i < values.length; i += size) result.push(values.slice(i, i + size));
  return result;
}

exports.notifyGroupMembers = onDocumentCreated(
  { document: "groups/{groupId}/messages/{messageId}", database: DATABASE_ID },
  async (event) => {
    const message = event.data?.data();
    if (!message) return;

    const groupId = event.params.groupId;
    const senderId = message.senderId || "";
    const recipients = [...new Set(message.memberUids || [])].filter(
      (uid) => typeof uid === "string" && uid.length > 0 && uid !== senderId
    );
    if (recipients.length === 0) return;

    const groupSnapshot = await db.collection("groups").doc(groupId).get();
    const groupName = groupSnapshot.get("name") || "Pangu group";
    const title = `${groupName} update`;
    const body = String(message.body || "A group ledger was updated.").slice(0, 180);

    const tokenSnapshots = await Promise.all(
      recipients.map((uid) =>
        db.collection("users").doc(uid).collection("fcm_tokens").get()
      )
    );
    const tokenOwners = [];
    tokenSnapshots.forEach((snapshot, index) => {
      snapshot.forEach((doc) => {
        const token = doc.get("token");
        if (typeof token === "string" && token.length > 20) {
          tokenOwners.push({ token, ref: doc.ref });
        }
      });
    });
    if (tokenOwners.length === 0) return;

    const data = {
      title,
      body,
      groupId: String(groupId),
      messageId: String(event.params.messageId),
      type: String(message.type || "GROUP_UPDATE"),
    };

    for (const batch of chunks(tokenOwners, 500)) {
      const response = await getMessaging().sendEachForMulticast({
        tokens: batch.map((entry) => entry.token),
        notification: { title, body },
        data,
        android: {
          priority: "high",
          notification: { channelId: "pangu_group_updates" },
        },
      });
      const deletions = [];
      response.responses.forEach((result, index) => {
        if (
          !result.success &&
          ["messaging/registration-token-not-registered", "messaging/invalid-registration-token"].includes(
            result.error?.code
          )
        ) {
          deletions.push(batch[index].ref.delete());
        }
      });
      if (deletions.length) await Promise.all(deletions);
    }
  }
);
