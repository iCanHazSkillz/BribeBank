-- A redo keeps the photo the parent sent back until the task is approved.
ALTER TABLE "BountyAssignment" ADD COLUMN "previousPhotoUrl" TEXT;
