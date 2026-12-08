import { sendFcmToUser } from "./fcmService.js";

export type PushPayload = {
  title: string;
  body: string;
  tag?: string;
  type?: string;
  familyId?: string;
  [key: string]: any;
};

/**
 * Notification buttons the app may show for each push type. Each action maps to an
 * idempotent endpoint, so tapping twice (or acting in the app as well) is harmless.
 */
export const PUSH_ACTIONS: Record<string, string[]> = {
  TASK_ASSIGNED: ["GET_IT"],
  TASK_COMPLETED: ["APPROVE", "SEND_BACK"],
  REWARD_CLAIMED: ["APPROVE", "REJECT"],
  STORE_PURCHASE: ["APPROVE", "REJECT"],
};

/**
 * Buttons for a kid's task: take it, or (when no photo is needed) mark it done straight away.
 * An offered task is taken first; "DONE" on an offered task takes it and completes it.
 */
export function kidTaskActions(status: "OFFERED" | "IN_PROGRESS", requiresPhoto: boolean): string[] {
  const actions = status === "OFFERED" ? ["GET_IT"] : [];
  if (!requiresPhoto) actions.push("DONE");
  return actions;
}

/** The FCM data message for a push: type, target id and allowed actions, plus the text. */
export function fcmDataFor(payload: PushPayload): Record<string, unknown> {
  const type = payload.type ?? "GENERAL";
  return {
    type,
    title: payload.title,
    body: payload.body,
    tag: payload.tag,
    familyId: payload.familyId,
    targetId: payload.targetId ?? payload.assignmentId ?? payload.itemId ?? payload.templateId,
    actions: (Array.isArray(payload.actions) ? payload.actions : PUSH_ACTIONS[type] ?? []).join(","),
  };
}

/** Sends to the user's Android devices (FCM). Never throws. */
export async function sendPushToUser(userId: string, payload: PushPayload): Promise<void> {
  try {
    await sendFcmToUser(userId, fcmDataFor(payload));
  } catch (err) {
    console.error("[pushService] fcm error", err);
  }
}
