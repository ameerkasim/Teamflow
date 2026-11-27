const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { logger } = require("firebase-functions");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();

const DATABASE_ID = "ai-studio-android-teamflow-4c668978-1e7b-4016-9269-c916ec506d41";
const PUSH_ELIGIBLE_TYPES = new Set([
  "TASK_ASSIGNED",
  "SUBMISSION_APPROVED",
  "TASK_APPROVED",
]);
const INVALID_TOKEN_CODES = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-registration-token",
]);

function channelIdForType(type) {
  if (type === "TASK_ASSIGNED") return "teamflow_task_assignments";
  if (type === "SUBMISSION_APPROVED" || type === "TASK_APPROVED") return "teamflow_task_approvals";
  return "teamflow_alerts";
}

/**
 * Real-time FCM dispatcher triggered when a TeamFlow task assignment or
 * approval notification document is created in Firestore.
 */
exports.sendTeamFlowPushNotification = onDocumentCreated(
  {
    document: "teams/{teamId}/notifications/{notificationId}",
    database: DATABASE_ID,
    region: "us-central1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;

    const notif = snap.data() || {};
    const type = String(notif.type || "");
    if (!PUSH_ELIGIBLE_TYPES.has(type)) {
      return;
    }

    const recipientUid = String(notif.recipientUid || "").trim();
    const teamId = String(notif.teamId || event.params.teamId || "").trim();
    const notificationId = String(event.params.notificationId || "").trim();
    if (!recipientUid || !teamId) {
      logger.warn("Missing recipientUid or teamId on notification", { notificationId });
      return;
    }

    const db = getFirestore(DATABASE_ID);

    // Respect recipient's global notification preference
    const userSnap = await db.collection("users").doc(recipientUid).get();
    if (userSnap.exists && userSnap.get("notificationsEnabled") === false) {
      logger.info("Skipping FCM push; user disabled workspace alerts", { recipientUid, notificationId });
      return;
    }

    const tokenSnap = await db
      .collection("users")
      .doc(recipientUid)
      .collection("fcm_tokens")
      .where("notificationsEnabled", "==", true)
      .get();

    if (tokenSnap.empty) {
      logger.info("No active FCM device tokens found for recipient", { recipientUid, notificationId });
      return;
    }

    const tokenDocs = tokenSnap.docs.filter((d) => {
      const t = d.get("token");
      return typeof t === "string" && t.length > 0;
    });
    if (tokenDocs.length === 0) return;

    const title = String(notif.title || "TeamFlow Update");
    const body = String(notif.message || "You have a new workspace update.");
    const targetType = String(notif.targetType || "TASK");
    const taskId = String(notif.targetId || "");
    const actorName = String(notif.actorName || "TeamFlow");
    const channelId = channelIdForType(type);

    const tokens = tokenDocs.map((d) => String(d.get("token")));
    const message = {
      tokens,
      notification: {
        title,
        body,
      },
      data: {
        notificationId,
        teamId,
        taskId,
        type,
        targetType,
        title,
        body,
        actorName,
      },
      android: {
        priority: "high",
        notification: {
          channelId,
          tag: `teamflow_${notificationId}`,
          defaultSound: true,
        },
      },
    };

    const response = await getMessaging().sendEachForMulticast(message);
    logger.info("Dispatched FCM push notification", {
      notificationId,
      type,
      recipientUid,
      successCount: response.successCount,
      failureCount: response.failureCount,
    });

    // Clean up expired or unregistered tokens automatically
    const cleanupPromises = [];
    response.responses.forEach((res, idx) => {
      if (!res.success && res.error && INVALID_TOKEN_CODES.has(res.error.code)) {
        cleanupPromises.push(tokenDocs[idx].ref.delete());
      }
    });
    if (cleanupPromises.length > 0) {
      await Promise.allSettled(cleanupPromises);
    }
  }
);
