import express from "express";
import helmet from "helmet";
import { config } from "./config.js";
import authRoutes from "./routes/auth.js";
import rewardRoutes from "./routes/rewards.js";
import bountyRoutes from "./routes/bounties.js";
import userRoutes from "./routes/users.js";
import eventsRouter from "./routes/events.js";
import historyRoutes from "./routes/history.js";
import notificationRoutes from "./routes/notifications.js";
import pushRoutes from "./routes/push.js";
import ticketRoutes from "./routes/tickets.js";
import storeItemRoutes from "./routes/storeItems.js";
import wheelRoutes from "./routes/wheel.js";
import templateRoutes from "./routes/templates.js";
import appRoutes from "./routes/app.js";
import joinRoutes from "./routes/join.js";
import serverInviteRoutes from "./routes/serverInvites.js";
import { migrateInlineMedia } from "./services/mediaService.js";
import { trustNearestProxy } from "./lib/clientAddress.js";
import { rootStatus } from "./lib/apiVersion.js";
import { startDeadlineMonitoring } from "./services/deadlineMonitor.js";
import { startRecurrenceMonitoring } from "./services/recurrenceMonitor.js";

const app = express();
app.set("trust proxy", trustNearestProxy);

process.on("uncaughtException", (err) => {
  console.error("UNCAUGHT EXCEPTION:", err);
});

process.on("unhandledRejection", (reason) => {
  console.error("UNHANDLED REJECTION:", reason);
});

app.use(helmet());
// No CORS: the only client is the Android app, which sends no Origin, so browsers on other
// sites can't call the API.
// JSON bodies are small now (images are uploaded raw to POST /media); 2 MB leaves room for
// template imports.
app.use(express.json({ limit: '2mb' }));
app.use(appRoutes);
app.use("/auth", authRoutes);
app.use(rewardRoutes);
app.use(bountyRoutes);
app.use(userRoutes);
app.use("/events", eventsRouter);
app.use(historyRoutes);
app.use(notificationRoutes);
app.use("/push", pushRoutes);
app.use(ticketRoutes);
app.use(storeItemRoutes);
app.use(wheelRoutes);
app.use("/templates", templateRoutes);
app.use(joinRoutes);
app.use(serverInviteRoutes);

app.get("/", (_req, res) => {
    res.json(rootStatus());
});

app.listen(config.port, () => {
    console.log(`BribeBank API running on port ${config.port}`);
    
    // Start deadline monitoring service
    startDeadlineMonitoring();
    startRecurrenceMonitoring();

    // Move 1.x inline base64 images to media files (no-op once done).
    migrateInlineMedia().catch((err) => console.error("[media] inline migration failed:", err));
});
