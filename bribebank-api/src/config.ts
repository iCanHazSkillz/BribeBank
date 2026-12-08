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
};
