-- 2.0: the web app is gone, and with it web push and passkeys (the Android app uses FCM and
-- fingerprint sign-in with device tokens).
DROP TABLE IF EXISTS "PushSubscription";
DROP TABLE IF EXISTS "PasskeyCredential";
DROP TABLE IF EXISTS "AuthChallenge";
DROP TYPE IF EXISTS "AuthChallengeType";
