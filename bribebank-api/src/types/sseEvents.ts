// shared SseEvent type (backend + frontend)

export type SseEvent =
  | {
      type: "CONNECTED";
      message: string;
      timestamp: number;
    }
  | {
      type: "CHILD_ACTION";
      familyId: string;
      subtype: "REWARD_CLAIMED" | "TASK_COMPLETED" | "TASK_UNSUBMITTED";
      id: string;          // assignment id
      userId: string;      // child id
      timestamp: number;
    }
  | {
      type: "TEMPLATE_UPDATE";
      familyId: string;
      target: "REWARD_TEMPLATE" | "BOUNTY_TEMPLATE";
      action: "CREATED" | "UPDATED" | "DELETED";
      timestamp: number;
    }
  | {
      type: "WALLET_UPDATE";
      familyId: string;
      reason: "REWARD_ASSIGNED" | "REWARD_APPROVED" | "REWARD_REJECTED" | "TASK_ASSIGNED" | "TASK_VERIFIED" | "TASK_DENIED" | "TASK_REJECTED" | "TASK_ACCEPTED" | "TASK_CANCELLED" | "TASK_RECURRING_PAUSED" | "TASK_RECURRING_RESUMED" | "TASK_RECURRING_STOPPED" | "EARNED_TICKETS" | "RECEIVED_TICKETS" | "WHEEL_UPDATED" | "WHEEL_RESET" | "WHEEL_SPIN" | "CONVERSION_RATE_UPDATED" | "FAMILY_MEMBERS_UPDATED" | "FAMILY_SETTINGS_UPDATED" | "GOAL_UPDATED";
      timestamp: number;
    }
  | {
      type: "TICKETS_GIVEN";
      familyId: string;
      userId: string;
      amount: number;
      newBalance: number;
      timestamp: number;
    }
  | {
      type: "STORE_ITEM_ADDED";
      familyId: string;
      itemId: string;
      timestamp: number;
    }
  | {
      type: "STORE_ITEM_UPDATED";
      familyId: string;
      itemId: string;
      timestamp: number;
    }
  | {
      type: "STORE_ITEM_DELETED";
      familyId: string;
      itemId: string;
      timestamp: number;
    }
  | {
      type: "STORE_PURCHASE";
      familyId: string;
      userId: string;
      itemId: string;
      assignmentId: string;
      newBalance: number;
      timestamp: number;
    }
  | {
      type: "GOAL_REACHED";
      familyId: string;
      userId: string;
      storeItemId: string;
      timestamp: number;
    };
