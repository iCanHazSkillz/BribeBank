import dotenv from "dotenv";
dotenv.config();

export const config = {
    port: process.env.PORT || 3001,
    jwtSecret: process.env.JWT_SECRET || "",
    databaseUrl: process.env.DATABASE_URL || "",
    webauthnRpId: process.env.WEBAUTHN_RP_ID || "localhost",
    webauthnOrigin: process.env.WEBAUTHN_ORIGIN || "http://localhost:5173",
    webauthnRpName: process.env.WEBAUTHN_RP_NAME || "BribeBank",
    corsAllowedOrigins: process.env.CORS_ALLOWED_ORIGINS || "",
    /** Where uploaded photos and avatars are stored (one folder per family). */
    mediaDir: process.env.MEDIA_DIR || "./media",
    /** Firebase service account JSON for Android push; push to the app is off without it. */
    fcmServiceAccountFile: process.env.FCM_SERVICE_ACCOUNT_FILE || "",
    /** Android app package names, comma-separated (for passkeys and assetlinks.json). */
    androidPackages: process.env.ANDROID_APP_PACKAGES || "com.homeflixlab.bribebank",
    /** SHA-256 fingerprints of the app's signing certificates (`AB:CD:…`), comma-separated. */
    androidCertSha256: process.env.ANDROID_APP_CERT_SHA256 || "",
};
