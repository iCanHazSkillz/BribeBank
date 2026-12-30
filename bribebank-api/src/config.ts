import dotenv from "dotenv";
dotenv.config();

export const config = {
    port: process.env.PORT || 3001,
    jwtSecret: process.env.JWT_SECRET || "",
    databaseUrl: process.env.DATABASE_URL || "",
    /** Where uploaded photos and avatars are stored (one folder per family). */
    mediaDir: process.env.MEDIA_DIR || "./media",
    /** Firebase service account JSON for Android push; push to the app is off without it. */
    fcmServiceAccountFile: process.env.FCM_SERVICE_ACCOUNT_FILE || "",
    /** The parent who runs this server and can invite families; empty = the oldest family's owner. */
    serverOwnerUsername: (process.env.SERVER_OWNER_USERNAME || "").trim().toLowerCase(),
    /** Only let new families sign up with an invite from the server's owner. */
    inviteOnly: (process.env.INVITE_ONLY || "").trim().toLowerCase() === "true",
};
