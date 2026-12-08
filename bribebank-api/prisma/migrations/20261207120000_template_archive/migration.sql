-- Archived library templates: hidden from the library, kept for what was already given.
ALTER TABLE "Bounty" ADD COLUMN "archivedAt" TIMESTAMP(3);
ALTER TABLE "Reward" ADD COLUMN "archivedAt" TIMESTAMP(3);
